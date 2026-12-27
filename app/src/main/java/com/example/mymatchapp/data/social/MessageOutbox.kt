package com.example.mymatchapp.data.social

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.net.ConnectivityManager
import android.net.Network
import com.example.mymatchapp.MatchoApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Appartient à l'application, jamais à une conversation éphémère. */
internal class MessageOutbox(private val app: MatchoApplication) {
    private val store = MessageStore(File(app.noBackupFilesDir, "messages-v1"))
    private val scope = app.appScope
    private val scheduler = app.getSystemService(JobScheduler::class.java)
    private val preparation = Mutex()
    private val sending = Mutex()
    private val reactionWrites = Mutex()
    private val owner get() = app.social.myId
    val revision = MutableStateFlow(0L)
    val confirmed = MutableSharedFlow<DirectMessage>(extraBufferCapacity = 32)

    private val reactionStore = ReactionStore(File(app.noBackupFilesDir, "reactions-v1"))
    /** Mes réactions pas encore confirmées par le serveur, par identifiant de message. */
    val pendingReactions = MutableStateFlow<Map<Long, QueuedReaction>>(emptyMap())
    /** Code HTTP du refus définitif, ou null en cas de succès. */
    val reacted = MutableSharedFlow<Pair<QueuedReaction, Int?>>(extraBufferCapacity = 32)

    init {
        scope.launch {
            app.session.tokens.map { it?.userId }.distinctUntilChanged().collect {
                reactionWrites.withLock { withContext(Dispatchers.IO) { reloadReactions(it ?: 0) } }
                if (it != null) wake() else scheduler.cancel(JOB_ID)
            }
        }
        app.getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) = wake()
            }
        )
    }

    /** Sérialiser la préparation aussi : un texte ne doit pas dépasser une photo en compression. */
    fun enqueue(account: Long, peer: Long, onError: (String) -> Unit, prepare: suspend () -> Draft?) {
        scope.launch(Dispatchers.Main.immediate) {
            preparation.withLock {
                if (account <= 0 || owner != account) return@withLock
                try {
                    val draft = prepare() ?: return@withLock
                    if (owner != account) return@withLock
                    withContext(Dispatchers.IO) { store.add(account, peer, draft) }
                    revision.update { it + 1 }
                    wake()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    onError(AppText.get(R.string.outbox_message_not_saved))
                }
            }
        }
    }

    /** Affichée tout de suite, enregistrée sur disque puis envoyée dès que le réseau le permet. */
    fun react(account: Long, peer: Long, messageId: Long, emoji: String, onError: (String) -> Unit) {
        if (account <= 0 || owner != account || messageId <= 0) return
        val entry = QueuedReaction(peer, messageId, emoji)
        // Prendre le verrou dans l’ordre des gestes avant de passer sur le pool IO.
        scope.launch(Dispatchers.Main.immediate) {
            reactionWrites.withLock {
                if (owner != account) return@withLock
                pendingReactions.update { it + (messageId to entry) }
                try {
                    withContext(Dispatchers.IO) { reactionStore.put(account, entry) }
                    wake()
                } catch (_: IOException) {
                    withContext(Dispatchers.IO) { reloadReactions(account) }
                    onError(AppText.get(R.string.outbox_reaction_not_saved))
                }
            }
        }
    }

    private fun reloadReactions(account: Long) {
        pendingReactions.value = if (account <= 0) emptyMap() else try {
            reactionStore.list(account).associateBy { it.messageId }
        } catch (_: IOException) {
            emptyMap()
        }
    }

    suspend fun pending(account: Long, peer: Long) = withContext(Dispatchers.IO) {
        store.list(account).filter { it.peer == peer }.asReversed()
    }

    suspend fun preview(entry: QueuedMessage) = withContext(Dispatchers.IO) {
        try { store.bytes(entry) } catch (_: IOException) { null }
    }

    /** Sérialiser avec les envois. En cas de refus réseau, la file reste intacte. */
    suspend fun clearConversation(account: Long, peer: Long, through: Long): Boolean {
        val pendingThrough = preparation.withLock {
            pending(account, peer).maxOfOrNull { it.sequence }
        }
        return sending.withLock {
            app.api.clearConversation(peer, through, account)
            if (owner == account) app.social.historyChanged(peer, through, through = true)
            try {
                withContext(Dispatchers.IO) {
                    if (pendingThrough != null) store.removeThrough(account, peer, pendingThrough)
                    reactionWrites.withLock {
                        reactionStore.list(account).filter { it.peer == peer && it.messageId <= through }
                            .forEach { reactionStore.confirm(account, it) }
                        if (owner == account) reloadReactions(account)
                    }
                }
                true
            } catch (_: IOException) {
                false
            } finally {
                revision.update { it + 1 }
            }
        }
    }

    fun resolve(account: Long, peer: Long, sequence: Long, discard: Boolean) {
        scope.launch(Dispatchers.IO) {
            sending.withLock {
                if (owner != account) return@withLock
                val entry = store.list(account).firstOrNull {
                    it.peer == peer && it.sequence == sequence && it.failure != 0
                } ?: return@withLock
                if (discard) store.remove(entry) else store.setFailure(entry, 0)
                revision.update { it + 1 }
            }
            wake()
        }
    }

    fun wake() {
        scope.launch(Dispatchers.IO) {
            if (owner <= 0) return@launch
            if (drain()) {
                // Android reprend le travail même si le processus a été libéré.
                if (scheduler.getPendingJob(JOB_ID) == null) {
                    val info = JobInfo.Builder(JOB_ID, ComponentName(app, SendMessagesJob::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setBackoffCriteria(15_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                        .build()
                    scheduler.schedule(info)
                }
            }
        }
    }

    suspend fun drain(): Boolean = withContext(Dispatchers.IO) {
        sending.withLock {
            val account = owner
            if (account <= 0) return@withLock false
            try {
                val active = { owner == account && !app.social.videoPaused }
                val retryMessages = flushMessages(store, account, active, ::send) { sent ->
                    if (sent != null && owner == account) {
                        app.social.onSent(sent)
                        confirmed.tryEmit(sent)
                        if (sent.kind == DirectMessage.GIFT) {
                            scope.launch { runCatching { app.social.refreshWallet() } }
                        }
                    }
                    revision.update { it + 1 }
                }
                val retryReactions = flushReactions(reactionStore, account, active,
                    { app.api.react(it.peer, it.messageId, it.emoji, account) }) { entry, failureCode ->
                    if (owner == account) {
                        // La conversation applique d'abord le résultat ; un nouveau choix fait pendant l'envoi reste en attente.
                        reacted.tryEmit(entry to failureCode)
                        pendingReactions.update { m -> if (m[entry.messageId] == entry) m - entry.messageId else m }
                    }
                }
                retryMessages || retryReactions
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
        }
    }

    private suspend fun send(entry: QueuedMessage): DirectMessage {
        val api = app.api
        val (mime, fileName) = when (entry.kind) {
            DirectMessage.TEXT -> return api.sendText(entry.peer, entry.body, entry.key, entry.owner, entry.replyTo)
            DirectMessage.GIFT -> return api.sendGift(entry.peer, entry.body, entry.key, entry.owner)
            DirectMessage.PHOTO, DirectMessage.ONCE -> "image/jpeg" to "photo.jpg"
            DirectMessage.GIF -> "image/gif" to "anim.gif"
            DirectMessage.VOICE -> "audio/wav" to "voice.wav"
            else -> throw com.example.mymatchapp.data.api.ApiException(415)
        }
        return api.sendMedia(entry.peer, entry.kind, store.bytes(entry), mime, fileName, entry.key, entry.owner, entry.replyTo)
    }

    private companion object { const val JOB_ID = 42501 }
}

class SendMessagesJob : JobService() {
    private var active: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as MatchoApplication
        active = app.appScope.launch(Dispatchers.Main) {
            val retry = app.outbox.drain()
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        active?.cancel()
        return true
    }
}
