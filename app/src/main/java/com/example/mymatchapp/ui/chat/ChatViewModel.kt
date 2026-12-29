package com.example.mymatchapp.ui.chat

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.media.PhotoCompressor
import com.example.mymatchapp.data.media.VoiceRecorder
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.TextPolicy
import com.example.mymatchapp.data.social.GiftOffer
import com.example.mymatchapp.data.social.LiveEvent
import com.example.mymatchapp.data.social.Reactions
import com.example.mymatchapp.data.social.effectiveReactions
import com.example.mymatchapp.data.social.SocialHub
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.media.MediaDataSource
import com.example.mymatchapp.data.social.Draft
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Message affiché : [pending] tant que le serveur ne l'a pas confirmé, [failed] si l'envoi a échoué. */
data class ChatItem(
    val message: DirectMessage,
    val pending: Boolean = false,
    val failed: Boolean = false,
    val failureCode: Int = 0,
    /** Contenu local (aperçu de photo ou vocal) avant confirmation. */
    val localBytes: ByteArray? = null,
) {
    val expiresMillis by lazy { com.example.mymatchapp.data.social.parseInstant(message.expiresAt) }
    override fun equals(other: Any?) = other is ChatItem && other.message == message && other.pending == pending && other.failed == failed && other.failureCode == failureCode
    override fun hashCode() = message.hashCode() * 31 + pending.hashCode() * 7 + failed.hashCode()
}

internal fun mergeMessages(local: List<ChatItem>, page: List<DirectMessage>, current: List<ChatItem>): List<ChatItem> {
    val server = (page.map { ChatItem(it) } + current.filter { it.message.id > 0 })
        .distinctBy { it.message.id }.sortedByDescending { it.message.id }
    val acknowledged = server.mapNotNull { it.message.clientId }.toHashSet()
    return local.filterNot { it.message.clientId in acknowledged } + server
}

/**
 * Fenêtre mémoire : au-delà de [max] messages serveur, retire les plus récents par blocs de [page].
 * Renvoie la liste allégée et, pour chaque bloc retiré (du plus récent au plus proche de la fenêtre),
 * le curseur `before` qui permet de le recharger tel quel. [keep] n'est jamais retiré.
 */
internal fun trimNewest(items: List<ChatItem>, max: Int, page: Int, keep: Long? = null): Pair<List<ChatItem>, List<Long>> {
    val server = items.filter { it.message.id > 0 }.sortedByDescending { it.message.id }
    if (server.size <= max) return items to emptyList()
    val cursors = mutableListOf<Long>()
    val dropped = HashSet<Long>()
    var remaining = server.size
    var offset = 0
    while (remaining > max) {
        val chunk = server.subList(offset, minOf(offset + page, server.size))
        if (chunk.isEmpty() || (keep != null && chunk.any { it.message.id == keep })) break
        cursors += chunk.first().message.id + 1
        chunk.forEach { dropped += it.message.id }
        offset += chunk.size
        remaining -= chunk.size
    }
    return items.filterNot { it.message.id in dropped } to cursors
}

/** Fenêtre mémoire en redescendant : ne garde que les [max] messages serveur les plus récents. */
internal fun trimOldest(items: List<ChatItem>, max: Int): Pair<List<ChatItem>, Boolean> {
    val server = items.filter { it.message.id > 0 }.sortedByDescending { it.message.id }
    if (server.size <= max) return items to false
    val dropped = server.drop(max).mapTo(HashSet()) { it.message.id }
    return items.filterNot { it.message.id in dropped } to true
}

data class ChatCelebration(val messageId: Long, val body: String, val compliment: Boolean, val mine: Boolean)

internal class CelebrationTracker {
    private var newest: Long? = null
    private val played = HashSet<Long>()

    fun collect(page: List<DirectMessage>, peer: Long): List<ChatCelebration> {
        val previous = newest
        newest = maxOf(previous ?: 0L, page.maxOfOrNull { it.id } ?: 0L)
        return page.sortedBy { it.id }.mapNotNull { message ->
            val compliment = message.kind == DirectMessage.COMPLIMENT
            val mine = message.sender != peer
            // Le premier chargement évite de rejouer mes anciens envois.
            val eligible = if (mine) compliment && previous != null && message.id > previous
                else (compliment || message.kind == DirectMessage.GIFT) && message.readAt == null
            if (eligible && played.add(message.id))
                ChatCelebration(message.id, message.body, compliment, mine)
            else null
        }
    }
}

sealed interface MessageChange {
    data class Edit(val text: String) : MessageChange
    data object ForMe : MessageChange
    data object ForEveryone : MessageChange
}

/** Visionneuse de photo à vue unique : [bytes] null tant que le chargement dure ou en cas d'[failure]. */
class OnceView(val messageId: Long, val bytes: ByteArray? = null, val failure: String? = null)

data class VoicePlayback(
    val messageId: Long, val progress: Float = 0f, val loading: Boolean = true,
    val paused: Boolean = false, val speed: Float = 1f, val durationMs: Int = 0,
    val bars: List<Float> = emptyList(),
)

internal class VoiceSource(private val bytes: ByteArray) : MediaDataSource() {
    override fun getSize() = bytes.size.toLong()
    override fun close() = Unit
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position !in 0L until bytes.size.toLong()) return -1
        val count = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }
}

data class ChatUiState(
    val peer: MemberCard? = null,
    /** Du plus récent au plus ancien (liste inversée à l'affichage). */
    val items: List<ChatItem> = emptyList(),
    val loading: Boolean = true,
    val loadingOlder: Boolean = false,
    val endReached: Boolean = false,
    /** Des messages plus récents ont été libérés de la mémoire : la fenêtre n'est pas au bas du fil. */
    val hasNewer: Boolean = false,
    val loadingNewer: Boolean = false,
    val canWrite: Boolean = true,
    val recording: Boolean = false,
    val recordingPaused: Boolean = false,
    val replyTo: Long? = null,
    val gifts: List<GiftOffer> = emptyList(),
    val balance: Int? = null,
    val playback: VoicePlayback? = null,
    /** Cadeau dont l'animation plein écran se joue. */
    val celebratingGift: String? = null,
    /** Cadeaux reçus pas encore vus, du plus ancien au plus récent : joués l'un après l'autre. */
    val celebrationQueue: List<ChatCelebration> = emptyList(),
    /** Mes réactions pas encore confirmées (`""` = retirée), par message : affichées tout de suite. */
    val myPendingReactions: Map<Long, String> = emptyMap(),
    val error: String? = null,
    /** Le contact est en train d'écrire (signal éphémère, jamais le texte). */
    val peerTyping: Boolean = false,
)

class ChatViewModel(
    private val app: Application,
    private val api: MatchoApi,
    private val hub: SocialHub,
    val peerId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState(peer = hub.members.value[peerId]))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    // Aucune reprise de la valeur en cache en cas de retrait ou d’échec.
    internal suspend fun sharedPet(): Int? = try {
        api.members(listOf(peerId)).firstOrNull { it.id == peerId && it.friend }?.pet
    } catch (cancel: kotlinx.coroutines.CancellationException) {
        throw cancel
    } catch (_: Exception) { null }

    internal val petSignals = hub.petSignals
    internal suspend fun sendGesture(action: String) {
        api.send("POST", "/api/astral/gestures/$peerId/$action", owner = myId)
    }

    val recorder = VoiceRecorder()
    private var recordJob: Job? = null
    private var player: MediaPlayer? = null
    private var speed = 1f
    private var playJob: Job? = null
    private val outbox = (app as MatchoApplication).outbox
    private val historyLock = Mutex()
    /** Curseurs `before` des blocs récents libérés ; le dernier est le plus proche de la fenêtre. */
    private val newerCursors = ArrayDeque<Long>()
    private val windowLock = Any()

    /** Applique [change] puis allège la fenêtre (sans effet de bord répétable, contrairement à update). */
    private fun editWindow(keep: Long? = null, change: (ChatUiState) -> ChatUiState) = synchronized(windowLock) {
        val next = change(_state.value)
        val (items, cursors) = trimNewest(next.items, MAX_WINDOW, PAGE, keep)
        // Les blocs retirés sont empilés du plus récent au plus proche : le dernier sera rechargé en premier.
        cursors.forEach(newerCursors::addLast)
        _state.value = next.copy(items = items, hasNewer = newerCursors.isNotEmpty())
    }
    /** Cadeaux reçus déjà mis en file (évite de rejouer après un rechargement). */
    private val celebrations = CelebrationTracker()

    val myId: Long = hub.myId
    fun serverTimeMillis(): Long? = api.serverTimeMillis()

    /** Vrai seulement quand l'écran est affiché et l'app au premier plan : condition pour marquer « lu ». */
    @Volatile private var visible = false
    private var refreshJob: Job? = null

    /** Appelé par l'écran (onResume / onPause). */
    fun setVisible(value: Boolean) {
        visible = value
        if (!value) {
            cancelRecording()
            stopPlayback()
        }
        refreshJob?.cancel()
        if (value) {
            removeExpired()
            hub.openConversation = peerId
            viewModelScope.launch { runCatching { hub.refreshFriends(refreshCards = false) } }
            // Recharge (et marque lu) à chaque réapparition, puis toutes les 10 s pour suivre le « Vu »
            // de mes messages (le serveur ne prévient pas l'expéditeur d'une lecture).
            refreshJob = viewModelScope.launch {
                syncWindow()
                while (isActive) {
                    loadLatest()
                    delay(REFRESH_MS.milliseconds)
                }
            }
        } else if (hub.openConversation == peerId) {
            hub.openConversation = null
        }
    }

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(2000L)
                if (visible) removeExpired()
            }
        }

        viewModelScope.launch {
            outbox.confirmed.collect { sent ->
                // Fenêtre remontée dans l'historique : le message envoyé apparaîtra au retour en bas du fil.
                if (sent.sender == myId && sent.recipient == peerId && !state.value.hasNewer) {
                    _state.update { state ->
                        val local = state.items.filter { it.message.id < 0 && it.message.clientId != sent.clientId }
                        state.copy(items = mergeMessages(local, listOf(sent), state.items), loading = false,
                            celebratingGift = if (sent.kind == DirectMessage.GIFT && visible) sent.body else state.celebratingGift)
                    }
                }
            }
        }
        viewModelScope.launch {
            outbox.revision.collectLatest {
                try {
                    val entries = outbox.pending(myId, peerId)
                    val previous = state.value.items.associateBy { it.message.clientId }
                    var remaining = 12 * 1024 * 1024
                    val local = entries.map { entry ->
                        val preview = if (remaining > 0 && entry.kind in MEDIA) {
                            previous[entry.key]?.localBytes ?: outbox.preview(entry)
                        } else null
                        remaining -= preview?.size ?: 0
                        ChatItem(entry.placeholder(), pending = entry.failure == 0,
                            failed = entry.failure != 0, failureCode = entry.failure, localBytes = preview)
                    }
                    _state.update { state ->
                        state.copy(items = mergeMessages(local, emptyList(), state.items),
                            loading = state.loading && local.isEmpty())
                    }
                } catch (_: java.io.IOException) {
                    _state.update { it.copy(error = AppText.get(R.string.chat_queue_unreadable)) }
                }
            }
        }
        viewModelScope.launch { loadLatest(initial = true) }
        viewModelScope.launch {
            hub.members.collect { map -> map[peerId]?.let { card -> _state.update { it.copy(peer = card) } } }
        }
        viewModelScope.launch {
            hub.typing.collect { map ->
                val typing = peerId in map
                if (typing != state.value.peerTyping) _state.update { it.copy(peerTyping = typing) }
            }
        }
        viewModelScope.launch {
            hub.balance.collect { b -> _state.update { it.copy(balance = b) } }
        }
        viewModelScope.launch {
            hub.events.collect {
                when (it) {
                    LiveEvent.Message, LiveEvent.Translation -> loadLatest()
                    LiveEvent.Reaction -> syncWindow()
                    LiveEvent.History, LiveEvent.Ready -> {
                        syncWindow()
                        loadLatest()
                    }
                    else -> Unit
                }
            }
        }
        viewModelScope.launch {
            outbox.pendingReactions.collect { all ->
                val mine = all.values.filter { it.peer == peerId }.associate { it.messageId to it.emoji }
                _state.update { it.copy(myPendingReactions = mine) }
            }
        }
        viewModelScope.launch {
            outbox.reacted.collect { (entry, failureCode) ->
                if (entry.peer != peerId) return@collect
                if (failureCode == null) {
                    // Confirmée : l'appliquer au message sans attendre le prochain rechargement.
                    _state.update { s ->
                        s.copy(items = s.items.map { item ->
                            if (item.message.id != entry.messageId) item
                            else item.copy(message = item.message.copy(
                                reactions = effectiveReactions(item.message.reactions, myId, entry.emoji)))
                        })
                    }
                } else {
                    val reason = when (failureCode) {
                        403 -> AppText.get(R.string.reaction_mutual_only_error)
                        404, 410 -> AppText.get(R.string.msg_unavailable)
                        400 -> AppText.get(R.string.reaction_unknown)
                        else -> AppText.get(R.string.reaction_refused, failureCode ?: 0)
                    }
                    _state.update { it.copy(error = reason) }
                    if (failureCode in listOf(403, 404, 410)) syncWindow()
                }
            }
        }
        viewModelScope.launch {
            runCatching { api.gifts().sortedBy { it.coins } }.onSuccess { g -> _state.update { it.copy(gifts = g) } }
            if (hub.members.value[peerId] == null) runCatching { hub.cards(listOf(peerId), force = true) }
        }
    }

    // --- Historique ------------------------------------------------------------------------------

    // La fenêtre peut couvrir plusieurs pages. Seuls les IDs demandés et absents
    // d’une réponse réussie peuvent être retirés, jamais les brouillons locaux.
    private fun removeExpired() {
        val now = serverTimeMillis() ?: System.currentTimeMillis()
        val expired = state.value.items.mapNotNull { item ->
            val end = item.expiresMillis
            item.message.id.takeIf { end != null && end <= now }
        }.toSet()
        if (expired.isEmpty()) return
        if (once.value?.messageId in expired) closeOnce()
        reconcile(expired, emptyList())
    }

    private suspend fun syncWindow() {
        if (!visible) return
        try {
            historyLock.withLock {
                val ids = state.value.items.map { it.message.id }.filter { it > 0 }
                if (ids.isNotEmpty()) {
                    val fresh = api.visibleMessages(peerId, ids, myId)
                    reconcile(ids.toSet(), fresh)
                    if (state.value.items.none { it.message.id > 0 }) {
                        newerCursors.clear()
                        _state.update { it.copy(hasNewer = false, endReached = false) }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Le prochain événement ready relancera la synchronisation.
        }
    }

    private fun reconcile(requested: Set<Long>, visibleMessages: List<DirectMessage>) {
        val fresh = visibleMessages.associateBy { it.id }
        val removed = (requested - fresh.keys) + visibleMessages.filter { it.kind == DirectMessage.WITHDRAWN }.map { it.id }
        if (state.value.playback?.messageId in removed) stopPlayback()
        if (state.value.replyTo in removed) selectReply(null)
        state.value.items.filter { it.message.id in removed && it.message.kind in MEDIA }.forEach {
            (app as MatchoApplication).images.invalidate(it.message.body)
        }
        _state.update { current ->
            current.copy(
                items = current.items.mapNotNull { item ->
                    val id = item.message.id
                    if (id !in requested) item else fresh[id]?.let { ChatItem(it) }
                },
                celebrationQueue = current.celebrationQueue.filterNot { it.messageId in removed },
            )
        }
    }

    suspend fun changeMessage(id: Long, change: MessageChange) {
        historyLock.withLock {
            val replacement = when (change) {
                is MessageChange.Edit -> api.editMessage(peerId, id, change.text, myId)
                MessageChange.ForMe, MessageChange.ForEveryone -> {
                    api.deleteMessage(peerId, id, change == MessageChange.ForEveryone, myId)
                    if (change == MessageChange.ForEveryone) {
                        state.value.items.firstOrNull { it.message.id == id }?.message?.copy(
                            kind = DirectMessage.WITHDRAWN, body = "", translation = null, language = null,
                            clientId = null, reactions = emptyList(), canReact = false,
                        )
                    } else null
                }
            }
            reconcile(setOf(id), listOfNotNull(replacement))
            hub.historyChanged(peerId, id, replacement)
        }
    }

    private suspend fun loadLatest(initial: Boolean = false) = historyLock.withLock {
        try {
            // Ne jamais retirer un envoi confirmé pendant la requête.
            val beforeRequest = state.value.items
            val latest = api.history(peerId)
            // En haut de l'historique, la fenêtre ne touche pas le bas du fil : ne pas y coller les derniers
            // messages (trou au milieu). Le bouton « ↓ » les recharge.
            if (!state.value.hasNewer) {
                val floor = if (latest.size < PAGE) 1L else latest.last().id
                val covered = beforeRequest.map { it.message.id }.filter { it >= floor }.toSet()
                reconcile(covered, latest)
                editWindow { s ->
                    s.copy(
                        items = mergeMessages(s.items.filter { it.message.id < 0 }, latest, s.items),
                        loading = false,
                        canWrite = latest.firstOrNull { it.kind != DirectMessage.WITHDRAWN }?.canReact ?: s.canWrite,
                        endReached = if (initial) latest.size < PAGE else s.endReached,
                    )
                }
            }
            if (visible) queueCelebrations(latest)
            markRead(latest)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(loading = false, error = if (initial) e.toUserMessage() else it.error) }
        }
    }

    fun loadOlder() {
        val s = _state.value
        if (s.loadingOlder || s.endReached || s.loading) return
        val oldest = s.items.lastOrNull { it.message.id > 0 }?.message?.id ?: return
        _state.update { it.copy(loadingOlder = true) }
        viewModelScope.launch {
            try {
                historyLock.withLock { appendOlder(oldest) }
                _state.update { it.copy(loadingOlder = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingOlder = false, error = e.toUserMessage()) }
            }
        }
    }

    private suspend fun appendOlder(before: Long): Boolean {
        val page = api.history(peerId, before = before)
        val more = page.size == PAGE && page.last().id < before
        editWindow { state ->
            state.copy(items = mergeMessages(state.items.filter { it.message.id < 0 }, page, state.items),
                endReached = !more)
        }
        return more
    }

    /** Redescente : recharge le bloc récent libéré le plus proche et libère les plus anciens. */
    fun loadNewer() {
        val s = _state.value
        if (s.loadingNewer || !s.hasNewer) return
        _state.update { it.copy(loadingNewer = true) }
        viewModelScope.launch {
            try {
                historyLock.withLock {
                    val cursor = synchronized(windowLock) { newerCursors.lastOrNull() } ?: return@withLock
                    val page = api.history(peerId, before = cursor)
                    synchronized(windowLock) {
                        newerCursors.removeLastOrNull()
                        val current = _state.value
                        val merged = mergeMessages(current.items.filter { it.message.id < 0 }, page, current.items)
                        val (items, trimmed) = trimOldest(merged, MAX_WINDOW)
                        _state.value = current.copy(items = items, hasNewer = newerCursors.isNotEmpty(),
                            endReached = current.endReached && !trimmed)
                    }
                }
                _state.update { it.copy(loadingNewer = false) }
                // Revenu au bas du fil : reprendre le suivi normal (nouveaux messages, « Vu »).
                if (!_state.value.hasNewer) loadLatest()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingNewer = false, error = e.toUserMessage()) }
            }
        }
    }

    /** Bouton « ↓ » ou envoi depuis le haut de l'historique : repart des derniers messages. */
    suspend fun jumpToLatest() {
        if (!_state.value.hasNewer) return
        try {
            historyLock.withLock {
                val latest = api.history(peerId)
                synchronized(windowLock) {
                    newerCursors.clear()
                    val current = _state.value
                    _state.value = current.copy(
                        items = mergeMessages(current.items.filter { it.message.id < 0 }, latest, emptyList()),
                        hasNewer = false,
                        endReached = latest.size < PAGE,
                    )
                }
            }
            loadLatest()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _state.update { it.copy(error = e.toUserMessage()) }
        }
    }

    /** Parcourir uniquement la conversation autorisée, jusqu'au message ou au dépassement de son ID. */
    suspend fun locate(id: Long): Boolean = historyLock.withLock {
        try {
            fun found() = state.value.items.any {
                it.message.id == id && (
                    (it.message.sender == peerId && it.message.recipient == myId) ||
                        (it.message.sender == myId && it.message.recipient == peerId)
                    )
            }
            if (!found()) {
                val latest = api.history(peerId)
                if (!state.value.hasNewer) {
                    editWindow { s -> s.copy(items = mergeMessages(s.items.filter { it.message.id < 0 }, latest, s.items),
                        loading = false) }
                }
                var cursor = latest.lastOrNull()?.id
                while (cursor != null && cursor > id && !found()) {
                    val before = cursor
                    val page = api.history(peerId, before = before)
                    val more = page.size == PAGE && page.last().id < before
                    // Recherche lointaine : la fenêtre reste bornée pendant la descente dans l'historique.
                    editWindow(keep = id) { s -> s.copy(items = mergeMessages(s.items.filter { it.message.id < 0 }, page, s.items),
                        endReached = s.endReached || !more) }
                    cursor = page.lastOrNull()?.id?.takeIf { more }
                }
            }
            val exists = found()
            if (!exists) _state.update { it.copy(error = AppText.get(R.string.msg_unavailable)) }
            exists
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _state.update { it.copy(error = AppText.get(R.string.chat_find_failed)) }
            false
        }
    }

    /** Cadeaux non lus et compliments : en file, dans l'ordre d'envoi. */
    private fun queueCelebrations(latest: List<DirectMessage>) {
        val fresh = celebrations.collect(latest, peerId)
        if (fresh.isNotEmpty()) _state.update { it.copy(celebrationQueue = it.celebrationQueue + fresh) }
    }

    /** Animation terminée : passe au suivant. */
    fun nextCelebration() = _state.update { it.copy(celebrationQueue = it.celebrationQueue.drop(1)) }

    private suspend fun markRead(latest: List<DirectMessage>) {
        if (!visible) return
        val through = latest.filter { it.sender == peerId && it.readAt == null }.maxOfOrNull { it.id }
        if (through != null) runCatching { api.markRead(peerId, through) }.onFailure { return }
        // Badge « Messages » : remis à zéro tout de suite, et protégé contre un rechargement concurrent.
        hub.markInboxRead(peerId, through = latest.maxOfOrNull { it.id } ?: 0)
    }

    // --- Envois ----------------------------------------------------------------------------------

    /** Frappe dans le champ (longueur seulement) : signalée au contact, au plus toutes les 3 s. */
    fun typed() {
        if (visible && state.value.canWrite) hub.typed(peerId)
    }

    fun sendText(text: String) {
        val body = text.trim().take(2_000)
        if (body.isEmpty()) return
        hub.typingDone(peerId)
        if (TextPolicy.sharesAccount(body)) {
            _state.update { it.copy(error = ACCOUNT_SHARING_WARNING) }
            return
        }
        enqueue { Draft(DirectMessage.TEXT, TextPolicy.mask(body)) }
    }

    fun selectReply(id: Long?) = _state.update { it.copy(replyTo = id) }

    private fun enqueue(prepare: suspend () -> Draft?) {
        val target = state.value.replyTo
        _state.update { it.copy(error = null) }
        if (target != null) selectReply(null)
        outbox.enqueue(myId, peerId, { message -> _state.update { it.copy(error = message) } }) prepareDraft@{
            val draft = prepare() ?: return@prepareDraft null
            if (draft.kind == DirectMessage.GIFT) draft else draft.copy(replyTo = target)
        }
    }

    fun sendPhoto(uri: Uri) = enqueue {
        if (isGif(uri)) return@enqueue readGif(uri)
        val jpeg = PhotoCompressor.jpeg(app, uri)
        if (jpeg == null) {
            _state.update { it.copy(error = AppText.get(R.string.chat_photo_unreadable)) }
            return@enqueue null
        }
        Draft(DirectMessage.PHOTO, "", jpeg)
    }

    fun sendGif(uri: Uri) = sendPhoto(uri)

    /**
     * Photo prise avec l'appareil photo : recompressée en JPEG puis le fichier temporaire est supprimé
     * (il ne reste que la copie privée de la file d'envoi).
     */
    fun sendCameraPhoto(file: java.io.File, uri: Uri) = enqueue {
        val jpeg = try { PhotoCompressor.jpeg(app, uri) } finally { file.delete() }
        if (jpeg == null) {
            _state.update { it.copy(error = AppText.get(R.string.chat_photo_unreadable)) }
            return@enqueue null
        }
        Draft(DirectMessage.PHOTO, "", jpeg)
    }

    /** Photo à vue unique : toujours recompressée en JPEG (un GIF perd son animation), jamais prévisualisée. */
    fun sendOncePhoto(uri: Uri) = enqueue {
        val jpeg = PhotoCompressor.jpeg(app, uri)
        if (jpeg == null) {
            _state.update { it.copy(error = AppText.get(R.string.chat_photo_unreadable)) }
            return@enqueue null
        }
        Draft(DirectMessage.ONCE, "", jpeg)
    }

    // --- Photo à vue unique ---------------------------------------------------------------------

    private val _once = MutableStateFlow<OnceView?>(null)
    /** Photo à vue unique en cours d'affichage : octets en mémoire seulement, jamais sur disque. */
    val once: StateFlow<OnceView?> = _once.asStateFlow()
    private var onceJob: Job? = null

    fun openOnce(item: ChatItem) {
        val message = item.message
        if (message.id <= 0 || message.sender == myId || !message.onceReady || _once.value != null) return
        _once.value = OnceView(message.id)
        onceJob = viewModelScope.launch {
            try {
                val bytes = api.openOnce(peerId, message.id, myId)
                if (_once.value?.messageId == message.id) _once.value = OnceView(message.id, bytes)
                markOnce(message.id, DirectMessage.ONCE_OPENED)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val code = (e as? com.example.mymatchapp.data.api.ApiException)?.code
                if (code == 410 || code == 404) markOnce(message.id, if (code == 410) DirectMessage.ONCE_OPENED else DirectMessage.ONCE_EXPIRED)
                if (_once.value?.messageId == message.id) {
                    _once.value = OnceView(message.id, failure = when (code) {
                        410, 404 -> AppText.get(R.string.once_already_seen)
                        else -> AppText.get(R.string.once_open_failed)
                    })
                }
            }
        }
    }

    /** Ferme la visionneuse et oublie les octets (appelé aussi quand l'écran passe en arrière-plan). */
    fun closeOnce() {
        onceJob?.cancel()
        onceJob = null
        _once.value?.bytes?.fill(0)
        _once.value = null
    }

    private fun markOnce(id: Long, state: String) = _state.update { s ->
        s.copy(items = s.items.map { if (it.message.id == id) it.copy(message = it.message.copy(once = state)) else it })
    }

    private suspend fun isGif(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        app.contentResolver.getType(uri) == "image/gif" || runCatching {
            app.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(6)
                input.read(head) == 6 && String(head, Charsets.US_ASCII).startsWith("GIF8")
            } ?: false
        }.getOrDefault(false)
    }

    private suspend fun readGif(uri: Uri): Draft? {
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        out.write(buffer, 0, n)
                        if (out.size() > MAX_GIF_BYTES) return@use null
                    }
                    out.toByteArray()
                }
            }.getOrNull()
        }
        if (bytes == null) {
            _state.update { it.copy(error = AppText.get(R.string.chat_gif_invalid)) }
            return null
        }
        return Draft(DirectMessage.GIF, "", bytes)
    }

    fun startRecording() {
        if (!visible || !state.value.canWrite || recordJob?.isCompleted == false) return
        stopPlayback()
        recorder.reset()
        _state.update { it.copy(recording = true, recordingPaused = false, error = null) }
        recordJob = viewModelScope.launch {
            try {
                val wav = recorder.record()
                if (wav == null) {
                    _state.update { it.copy(error = AppText.get(R.string.voice_too_short)) }
                } else if (visible && state.value.canWrite) {
                    enqueue { Draft(DirectMessage.VOICE, "", wav) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(error = AppText.get(R.string.voice_mic_unavailable)) }
            } finally {
                _state.update { it.copy(recording = false, recordingPaused = false) }
            }
        }
    }

    fun pauseRecording() {
        if (!state.value.recording) return
        recorder.togglePause()
        _state.update { it.copy(recordingPaused = recorder.paused) }
    }

    fun finishRecording() = recorder.stop()

    fun cancelRecording() {
        recordJob?.cancel()
        recorder.stop()
        _state.update { it.copy(recording = false, recordingPaused = false) }
    }

    fun sendGift(gift: GiftOffer) {
        val balance = _state.value.balance
        if (balance != null && balance < gift.coins) {
            _state.update { it.copy(error = AppText.plural(R.plurals.gift_need_tokens, gift.coins, gift.coins)) }
            return
        }
        enqueue { Draft(DirectMessage.GIFT, gift.id) }
    }

    fun refreshCompliments() {
        viewModelScope.launch { loadLatest() }
    }

    fun dismissGift() = _state.update { it.copy(celebratingGift = null) }

    /** Ma réaction actuelle à [message] (en attente comprise), ou null. */
    fun myReaction(message: DirectMessage, pending: Map<Long, String> = _state.value.myPendingReactions): String? =
        effectiveReactions(message.reactions, myId, pending[message.id]).firstOrNull { it.member == myId }?.emoji

    /** Même réaction une seconde fois = la retirer ; une autre = la remplacer. Fonctionne hors ligne. */
    fun react(item: ChatItem, code: String) {
        if (item.message.id <= 0 || code !in Reactions.codes) return
        val next = if (myReaction(item.message) == code) "" else code
        if (next.isNotEmpty() && !item.message.canReact) return
        outbox.react(myId, peerId, item.message.id, next) { message -> _state.update { it.copy(error = message) } }
    }

    fun retry(item: ChatItem) = outbox.resolve(myId, peerId, -item.message.id, discard = false)
    fun discard(item: ChatItem) = outbox.resolve(myId, peerId, -item.message.id, discard = true)

    fun clearError() = _state.update { it.copy(error = null) }

    // --- Lecture des vocaux -------------------------------------------------------------------------

    fun togglePlayback(item: ChatItem) {
        if (!visible || state.value.recording) return
        val current = state.value.playback
        val id = item.message.id
        if (current != null && current.messageId == id) {
            if (current.loading) return stopPlayback()
            val mp = player ?: return
            runCatching {
                if (current.paused) {
                    mp.playbackParams = mp.playbackParams.setSpeed(speed)
                    mp.start()
                } else mp.pause()
                _state.update { it.copy(playback = current.copy(paused = !current.paused)) }
            }.onFailure { playbackError() }
            return
        }
        stopPlayback()
        _state.update { it.copy(playback = VoicePlayback(id, speed = speed)) }
        playJob = viewModelScope.launch {
            try {
                val bytes = item.localBytes ?: api.bytes(item.message.body)
                val bars = withContext(Dispatchers.Default) { VoiceRecorder.waveform(bytes, 28) }
                val mp = MediaPlayer()
                player = mp
                mp.setOnErrorListener { source, _, _ ->
                    if (player === source) playbackError()
                    true
                }
                mp.setOnCompletionListener { if (player === it) stopPlayback() }
                mp.setOnPreparedListener { source ->
                    if (player === source) runCatching {
                        source.playbackParams = source.playbackParams.setSpeed(speed)
                        source.start()
                        val ready = VoicePlayback(id, loading = false, speed = speed, durationMs = source.duration, bars = bars)
                        _state.update { it.copy(playback = ready) }
                    }.onFailure { playbackError() }
                }
                mp.setDataSource(VoiceSource(bytes))
                mp.prepareAsync()
                while (isActive && player === mp) {
                    delay(100.milliseconds)
                    val active = state.value.playback ?: break
                    if (!active.loading && !active.paused && player === mp) {
                        val progress = (mp.currentPosition.toFloat() / active.durationMs.coerceAtLeast(1)).coerceIn(0f, 1f)
                        _state.update { it.copy(playback = active.copy(progress = progress)) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                playbackError()
            }
        }
    }

    fun cycleSpeed() {
        val active = state.value.playback ?: return
        val mp = player ?: return
        if (active.loading) return
        val next = when (speed) { 1f -> 1.5f; 1.5f -> 2f; else -> 1f }
        runCatching {
            if (!active.paused) mp.playbackParams = mp.playbackParams.setSpeed(next)
            speed = next
            _state.update { it.copy(playback = active.copy(speed = next)) }
        }.onFailure { playbackError() }
    }

    fun seekVoice(fraction: Float) {
        val active = state.value.playback ?: return
        if (active.loading) return
        val progress = fraction.coerceIn(0f, 1f)
        runCatching {
            player?.seekTo((active.durationMs * progress).toInt())
            _state.update { it.copy(playback = active.copy(progress = progress)) }
        }.onFailure { playbackError() }
    }

    private fun playbackError() {
        stopPlayback()
        _state.update { it.copy(error = AppText.get(R.string.voice_play_failed)) }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        val previous = player
        player = null
        previous?.release()
        _state.update { it.copy(playback = null) }
    }

    override fun onCleared() {
        if (hub.openConversation == peerId) hub.openConversation = null
        recordJob?.cancel()
        stopPlayback()
        closeOnce()
    }

    companion object {
        private val MEDIA = setOf(DirectMessage.PHOTO, DirectMessage.GIF, DirectMessage.VOICE)
        private const val PAGE = 50
        /** Messages serveur gardés en mémoire (6 pages) : la liste reste fluide quelle que soit la longueur du fil. */
        internal const val MAX_WINDOW = 300
        private const val REFRESH_MS = 10_000L
        /** Limite serveur des pièces jointes. */
        private const val MAX_GIF_BYTES = 6 * 1024 * 1024

        fun factory(peer: Long) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                return ChatViewModel(app, app.api, app.social, peer) as T
            }
        }
    }
}
