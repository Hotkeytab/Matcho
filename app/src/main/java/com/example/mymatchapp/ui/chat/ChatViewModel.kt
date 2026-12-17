package com.example.mymatchapp.ui.chat

import android.app.Application
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.media.PhotoCompressor
import com.example.mymatchapp.data.media.VoiceRecorder
import com.example.mymatchapp.data.social.DirectMessage
import com.example.mymatchapp.data.social.GiftOffer
import com.example.mymatchapp.data.social.LiveEvent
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
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/** Message affiché : [pending] tant que le serveur ne l'a pas confirmé, [failed] si l'envoi a échoué. */
data class ChatItem(
    val message: DirectMessage,
    val pending: Boolean = false,
    val failed: Boolean = false,
    /** Contenu local (aperçu de photo ou vocal) avant confirmation. */
    val localBytes: ByteArray? = null,
) {
    override fun equals(other: Any?) = other is ChatItem && other.message == message && other.pending == pending && other.failed == failed
    override fun hashCode() = message.hashCode() * 31 + pending.hashCode() * 7 + failed.hashCode()
}

data class ReceivedGift(val messageId: Long, val gift: String)

data class VoicePlayback(val messageId: Long, val progress: Float = 0f, val loading: Boolean = true)

data class ChatUiState(
    val peer: MemberCard? = null,
    /** Du plus récent au plus ancien (liste inversée à l'affichage). */
    val items: List<ChatItem> = emptyList(),
    val loading: Boolean = true,
    val loadingOlder: Boolean = false,
    val endReached: Boolean = false,
    val canWrite: Boolean = true,
    val recording: Boolean = false,
    val gifts: List<GiftOffer> = emptyList(),
    val balance: Int? = null,
    val playback: VoicePlayback? = null,
    /** Cadeau dont l'animation plein écran se joue. */
    val celebratingGift: String? = null,
    /** Cadeaux reçus pas encore vus, du plus ancien au plus récent : joués l'un après l'autre. */
    val receivedGifts: List<ReceivedGift> = emptyList(),
    val error: String? = null,
)

class ChatViewModel(
    private val app: Application,
    private val api: MatchoApi,
    private val hub: SocialHub,
    val peerId: Long,
) : ViewModel() {

    private val _state = MutableStateFlow(ChatUiState(peer = hub.members.value[peerId]))
    val state: StateFlow<ChatUiState> = _state.asStateFlow()

    val recorder = VoiceRecorder()
    private var recordJob: Job? = null
    private var player: MediaPlayer? = null
    private var playerFile: File? = null
    private var playJob: Job? = null
    private var localIds = -1L
    /** Cadeaux reçus déjà mis en file (évite de rejouer après un rechargement). */
    private val celebrated = HashSet<Long>()

    val myId: Long get() = hub.myId

    /** Vrai seulement quand l'écran est affiché et l'app au premier plan : condition pour marquer « lu ». */
    @Volatile private var visible = false
    private var refreshJob: Job? = null

    /** Appelé par l'écran (onResume / onPause). */
    fun setVisible(value: Boolean) {
        visible = value
        refreshJob?.cancel()
        if (value) {
            hub.openConversation = peerId
            // Recharge (et marque lu) à chaque réapparition, puis toutes les 10 s pour suivre le « Vu »
            // de mes messages (le serveur ne prévient pas l'expéditeur d'une lecture).
            refreshJob = viewModelScope.launch {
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
        viewModelScope.launch { loadLatest(initial = true) }
        viewModelScope.launch {
            hub.members.collect { map -> map[peerId]?.let { card -> _state.update { it.copy(peer = card) } } }
        }
        viewModelScope.launch {
            hub.balance.collect { b -> _state.update { it.copy(balance = b) } }
        }
        viewModelScope.launch {
            hub.events.collect { if (it == LiveEvent.Message || it == LiveEvent.Translation || it == LiveEvent.Ready) loadLatest() }
        }
        viewModelScope.launch {
            runCatching { api.gifts().sortedBy { it.coins } }.onSuccess { g -> _state.update { it.copy(gifts = g) } }
            if (hub.members.value[peerId] == null) runCatching { hub.cards(listOf(peerId), force = true) }
        }
    }

    // --- Historique ------------------------------------------------------------------------------

    private suspend fun loadLatest(initial: Boolean = false) {
        try {
            val latest = api.history(peerId)
            _state.update { s ->
                val confirmedIds = latest.map { it.id }.toSet()
                val older = s.items.filter { !it.pending && !it.failed && it.message.id !in confirmedIds && it.message.id < (latest.lastOrNull()?.id ?: 0) }
                val local = s.items.filter { it.pending || it.failed }
                s.copy(
                    items = local + latest.map { ChatItem(it) } + older,
                    loading = false,
                    endReached = if (initial) latest.size < PAGE else s.endReached,
                )
            }
            if (visible) queueReceivedGifts(latest)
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
                val page = api.history(peerId, before = oldest)
                _state.update { it.copy(items = it.items + page.map(::ChatItem), loadingOlder = false, endReached = page.size < PAGE) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loadingOlder = false, error = e.toUserMessage()) }
            }
        }
    }

    /** Cadeaux de l'autre encore non lus (reçus hors de la conversation ou à l'instant) : en file, dans l'ordre d'envoi. */
    private fun queueReceivedGifts(latest: List<DirectMessage>) {
        val fresh = latest
            .filter { it.kind == DirectMessage.GIFT && it.sender == peerId && it.readAt == null && celebrated.add(it.id) }
            .sortedBy { it.id }
            .map { ReceivedGift(it.id, it.body) }
        if (fresh.isNotEmpty()) _state.update { it.copy(receivedGifts = it.receivedGifts + fresh) }
    }

    /** Animation du cadeau reçu terminée : passe au suivant. */
    fun nextReceivedGift() = _state.update { it.copy(receivedGifts = it.receivedGifts.drop(1)) }

    private suspend fun markRead(latest: List<DirectMessage>) {
        if (!visible) return
        val through = latest.filter { it.sender == peerId && it.readAt == null }.maxOfOrNull { it.id }
        if (through != null) runCatching { api.markRead(peerId, through) }.onFailure { return }
        // Badge « Messages » : remis à zéro tout de suite, et protégé contre un rechargement concurrent.
        hub.markInboxRead(peerId, through = latest.maxOfOrNull { it.id } ?: 0)
    }

    // --- Envois ----------------------------------------------------------------------------------

    fun sendText(text: String) {
        val body = text.trim().take(2_000)
        if (body.isEmpty()) return
        send(placeholder(DirectMessage.TEXT, body)) { api.sendText(peerId, body) }
    }

    fun sendPhoto(uri: Uri) {
        viewModelScope.launch {
            // Un GIF choisi dans la galerie part tel quel (animé), sans recompression JPEG.
            if (isGif(uri)) return@launch sendGifNow(uri)
            val jpeg = PhotoCompressor.jpeg(app, uri)
            if (jpeg == null) {
                _state.update { it.copy(error = "Impossible de lire cette photo.") }
                return@launch
            }
            send(placeholder(DirectMessage.PHOTO, "", jpeg)) {
                api.sendMedia(peerId, DirectMessage.PHOTO, jpeg, "image/jpeg", "photo.jpg")
            }
        }
    }

    /** GIF venant du clavier (Gboard…) ou de la galerie. Les autres images partent en photo. */
    fun sendGif(uri: Uri) {
        viewModelScope.launch { if (isGif(uri)) sendGifNow(uri) else sendPhoto(uri) }
    }

    private suspend fun isGif(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        app.contentResolver.getType(uri) == "image/gif" || runCatching {
            app.contentResolver.openInputStream(uri)?.use { input ->
                val head = ByteArray(6)
                input.read(head) == 6 && String(head, Charsets.US_ASCII).startsWith("GIF8")
            } ?: false
        }.getOrDefault(false)
    }

    private suspend fun sendGifNow(uri: Uri) {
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
            _state.update { it.copy(error = "GIF illisible ou trop lourd (6 Mo maximum).") }
            return
        }
        send(placeholder(DirectMessage.GIF, "", bytes)) {
            api.sendMedia(peerId, DirectMessage.GIF, bytes, "image/gif", "anim.gif")
        }
    }

    fun startRecording() {
        if (recordJob?.isActive == true) return
        stopPlayback()
        _state.update { it.copy(recording = true) }
        recordJob = viewModelScope.launch {
            val wav = recorder.record()
            _state.update { it.copy(recording = false) }
            if (wav != null) {
                send(placeholder(DirectMessage.VOICE, "", wav)) {
                    api.sendMedia(peerId, DirectMessage.VOICE, wav, "audio/wav", "voice.wav")
                }
            }
        }
    }

    /** Relâché : envoie. */
    fun finishRecording() = recorder.stop()

    /** Glissé pour annuler. */
    fun cancelRecording() {
        recordJob?.cancel()
        _state.update { it.copy(recording = false) }
    }

    fun sendGift(gift: GiftOffer) {
        val balance = _state.value.balance
        if (balance != null && balance < gift.coins) {
            _state.update { it.copy(error = "Il te faut ${gift.coins} jetons pour ce cadeau.") }
            return
        }
        // Même clé pour toute reprise du même envoi (idempotence côté serveur).
        val key = UUID.randomUUID().toString()
        _state.update { it.copy(celebratingGift = gift.id) }
        send(placeholder(DirectMessage.GIFT, gift.id)) {
            api.sendGift(peerId, gift.id, key).also { runCatching { hub.refreshWallet() } }
        }
    }

    fun dismissGift() = _state.update { it.copy(celebratingGift = null) }

    fun retry(item: ChatItem) {
        _state.update { s -> s.copy(items = s.items.filter { it.message.id != item.message.id }) }
        when (item.message.kind) {
            DirectMessage.TEXT -> sendText(item.message.body)
            DirectMessage.PHOTO -> item.localBytes?.let { bytes ->
                send(placeholder(DirectMessage.PHOTO, "", bytes)) { api.sendMedia(peerId, DirectMessage.PHOTO, bytes, "image/jpeg", "photo.jpg") }
            }
            DirectMessage.GIF -> item.localBytes?.let { bytes ->
                send(placeholder(DirectMessage.GIF, "", bytes)) { api.sendMedia(peerId, DirectMessage.GIF, bytes, "image/gif", "anim.gif") }
            }
            DirectMessage.VOICE -> item.localBytes?.let { bytes ->
                send(placeholder(DirectMessage.VOICE, "", bytes)) { api.sendMedia(peerId, DirectMessage.VOICE, bytes, "audio/wav", "voice.wav") }
            }
        }
    }

    private fun placeholder(kind: String, body: String, bytes: ByteArray? = null) = ChatItem(
        DirectMessage(id = localIds--, sender = myId, recipient = peerId, body = body, kind = kind),
        pending = true,
        localBytes = bytes,
    )

    private fun send(item: ChatItem, call: suspend () -> DirectMessage) {
        _state.update { it.copy(items = listOf(item) + it.items, error = null) }
        viewModelScope.launch {
            try {
                val sent = call()
                _state.update { s ->
                    // distinctBy : le rechargement SSE a pu insérer la version serveur entre-temps.
                    s.copy(
                        items = s.items
                            .map { if (it.message.id == item.message.id) ChatItem(sent, localBytes = item.localBytes) else it }
                            .distinctBy { it.message.id },
                    )
                }
                hub.onSent(sent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = when ((e as? ApiException)?.code) {
                    403 -> "Vous n'êtes plus en contact : impossible d'envoyer."
                    409 -> "Solde de jetons insuffisant."
                    413 -> "Fichier trop lourd (6 Mo maximum)."
                    415 -> "Format non pris en charge."
                    else -> e.toUserMessage()
                }
                _state.update { s ->
                    s.copy(
                        items = s.items.map { if (it.message.id == item.message.id) it.copy(pending = false, failed = true) else it },
                        error = message,
                        canWrite = (e as? ApiException)?.code != 403,
                        celebratingGift = null,
                    )
                }
            }
        }
    }

    fun clearError() = _state.update { it.copy(error = null) }

    // --- Lecture des vocaux -------------------------------------------------------------------------

    fun togglePlayback(item: ChatItem) {
        val current = _state.value.playback
        stopPlayback()
        if (current?.messageId == item.message.id) return
        val id = item.message.id
        _state.update { it.copy(playback = VoicePlayback(id)) }
        playJob = viewModelScope.launch {
            try {
                val bytes = item.localBytes ?: api.bytes(item.message.body)
                // MediaPlayer lit un fichier : copie temporaire privée, supprimée à l'arrêt.
                val file = withContext(Dispatchers.IO) {
                    File.createTempFile("voice", ".wav", app.cacheDir).apply { writeBytes(bytes) }
                }
                playerFile = file
                val mp = MediaPlayer().apply {
                    setDataSource(file.absolutePath)
                    prepare()
                    setOnCompletionListener { stopPlayback() }
                    start()
                }
                player = mp
                while (isActive && player === mp) {
                    val progress = runCatching { mp.currentPosition.toFloat() / mp.duration.coerceAtLeast(1) }.getOrDefault(0f)
                    _state.update { s -> if (s.playback?.messageId == id) s.copy(playback = VoicePlayback(id, progress, loading = false)) else s }
                    delay(50.milliseconds)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                stopPlayback()
                _state.update { it.copy(error = "Lecture impossible.") }
            }
        }
    }

    private fun stopPlayback() {
        playJob?.cancel()
        playJob = null
        player?.runCatching { stop(); release() }
        player = null
        playerFile?.delete()
        playerFile = null
        _state.update { it.copy(playback = null) }
    }

    override fun onCleared() {
        if (hub.openConversation == peerId) hub.openConversation = null
        recordJob?.cancel()
        stopPlayback()
    }

    companion object {
        private const val PAGE = 50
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
