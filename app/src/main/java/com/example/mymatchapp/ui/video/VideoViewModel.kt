package com.example.mymatchapp.ui.video

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.mymatchapp.MatchoApplication
import com.example.mymatchapp.data.api.ApiJson
import com.example.mymatchapp.data.api.MatchoApi
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.data.api.Tokens
import com.example.mymatchapp.data.auth.SessionManager
import com.example.mymatchapp.data.video.IceCandidateDto
import com.example.mymatchapp.data.video.IceServerDto
import com.example.mymatchapp.data.video.RtcEngine
import com.example.mymatchapp.data.video.RtcEvent
import com.example.mymatchapp.data.video.Signal
import com.example.mymatchapp.data.video.SocketEvent
import com.example.mymatchapp.data.video.VideoCommand
import com.example.mymatchapp.data.video.VideoEvent
import com.example.mymatchapp.data.video.VideoSocket
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import org.webrtc.PeerConnection
import org.webrtc.VideoTrack
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

enum class VideoPhase {
    /** Ouverture de la socket. */
    Connecting,
    /** WAITING : recherche d'un partenaire. */
    Searching,
    /** MATCHED : négociation WebRTC en cours. */
    Matched,
    /** Média du partenaire reçu. */
    InCall,
    /** Erreur bloquante (socket fermée, refus du serveur). */
    Failed,
}

data class VideoUiState(
    val phase: VideoPhase = VideoPhase.Connecting,
    val room: String? = null,
    val peer: MemberCard? = null,
    val liked: Boolean = false,
    /** Non nul pendant l'animation « C'est un match ! ». */
    val celebration: MemberCard? = null,
    val micOn: Boolean = true,
    val cameraOn: Boolean = true,
    val frontCamera: Boolean = true,
    val notice: String? = null,
    val error: String? = null,
    /** Appel nominatif entre amis (pas de swipe ni de like). */
    val direct: Boolean = false,
    /** Appel direct terminé (raccroché par l'un ou l'autre) : l'écran se ferme. */
    val ended: Boolean = false,
)

/**
 * Orchestration d'une session de rencontres aléatoires : socket de signalisation + WebRTC.
 *
 * Règles du backend respectées :
 * - JOIN après ouverture ; attendre MATCHED avant de créer la PeerConnection ;
 * - l'initiateur envoie OFFER, l'autre répond ANSWER ; candidats distants en attente tant que
 *   la description distante manque ;
 * - tout signal d'une ancienne salle est ignoré ; ENDED ferme la connexion et vide les candidats ;
 * - le JWT est renouvelé sur la même socket (REFRESH), jamais en HTTP pendant la session.
 */
class VideoViewModel(
    app: Application,
    private val api: MatchoApi,
    private val session: SessionManager,
    /** Salle d'un appel entre amis (ATTACH) ; null = rencontres aléatoires (JOIN). */
    private val directRoom: String? = null,
    directPeer: MemberCard? = null,
) : ViewModel() {

    private val rtc = RtcEngine(app)
    val eglContext get() = rtc.eglBase.eglBaseContext
    val localVideo: StateFlow<VideoTrack?> = rtc.localVideo
    val remoteVideo: StateFlow<VideoTrack?> = rtc.remoteVideo

    private val _state = MutableStateFlow(VideoUiState(direct = directRoom != null, peer = directPeer))
    val state: StateFlow<VideoUiState> = _state.asStateFlow()

    /** Toutes les opérations WebRTC/signalisation sont sérialisées sur un seul thread. */
    private val signaling = Executors.newSingleThreadExecutor { Thread(it, "MatchoSignaling") }.asCoroutineDispatcher()

    /** Sans délai de lecture : le serveur peut rester silencieux entre deux PONG. */
    private val wsHttp: OkHttpClient = api.http.newBuilder().readTimeout(0, TimeUnit.MILLISECONDS).build()

    private var socket: VideoSocket? = null
    private var iceServers: List<IceServerDto> = emptyList()
    private var pendingRefresh: CompletableDeferred<Tokens>? = null
    private var refreshJob: Job? = null
    private var nextRequested = false
    private var leaving = false
    private var started = false

    init {
        viewModelScope.launch(signaling) {
            rtc.events.collect { event ->
                when (event) {
                    is RtcEvent.LocalCandidate -> currentRoom()?.let { room ->
                        socket?.send(VideoCommand.signal(room, Signal(Signal.ICE, ApiJson.encodeToString(IceCandidateDto.serializer(), event.candidate))))
                    }
                    is RtcEvent.State -> onPeerState(event.state)
                }
            }
        }
    }

    /** À appeler une fois les permissions caméra/micro accordées. */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch(signaling) {
            try {
                withContext(Dispatchers.Main) { rtc.startLocalMedia() }
            } catch (_: Exception) {
                fail("Impossible d'ouvrir la caméra.")
                return@launch
            }
            connect()
        }
    }

    fun retry() {
        viewModelScope.launch(signaling) {
            socket?.close()
            socket = null
            rtc.closePeer()
            _state.update { it.copy(phase = VideoPhase.Connecting, error = null, room = null, peer = null) }
            connect()
        }
    }

    private suspend fun connect() {
        leaving = false
        // Appel HTTP préalable : récupère les serveurs ICE et renouvelle le JWT s'il a expiré,
        // AVANT d'ouvrir la socket (ensuite, plus aucun refresh HTTP pendant la session).
        iceServers = try {
            api.iceServers().iceServers
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            fail(e.toUserMessage())
            return
        }
        val jwt = api.currentJwt() ?: return fail("Session expirée, reconnecte-toi.")
        val ws = VideoSocket(wsHttp, api.webSocketUrl("/ws/video"), viewModelScope)
        socket = ws
        ws.connect(jwt)
        viewModelScope.launch(signaling) {
            ws.incoming.collect { event ->
                if (socket !== ws) return@collect // ancienne socket
                when (event) {
                    SocketEvent.Opened -> {
                        ws.send(if (directRoom != null) VideoCommand.attach(directRoom) else VideoCommand.Join)
                        scheduleRefresh()
                    }
                    is SocketEvent.Frame -> onFrame(event.event)
                    is SocketEvent.Closed -> onSocketClosed(event)
                }
            }
        }
    }

    // --- Trames serveur -----------------------------------------------------------------------

    private suspend fun onFrame(e: VideoEvent) {
        when (e.type) {
            "WAITING" -> {
                nextRequested = false
                rtc.closePeer()
                _state.update { it.copy(phase = VideoPhase.Searching, room = null, peer = null, liked = false, notice = null) }
            }

            "MATCHED" -> onMatched(e)
            "SIGNAL" -> onSignal(e)

            "ENDED" -> {
                if (e.room != null && e.room != currentRoom()) return
                if (directRoom != null) return endDirect()
                rtc.closePeer()
                _state.update { it.copy(phase = VideoPhase.Searching, room = null, peer = null, liked = false) }
                // L'auteur d'un NEXT reçoit ensuite WAITING/MATCHED ; le partenaire doit relancer JOIN.
                if (!nextRequested && !leaving) socket?.send(VideoCommand.Join)
            }

            "REFRESHED" -> e.tokens?.let { pendingRefresh?.complete(it) }
            "PONG" -> Unit

            "ERROR_409" -> {
                if (directRoom != null) return fail("Cet appel est terminé ou déjà ouvert sur un autre appareil.")
                // Salle obsolète : on repart proprement en recherche.
                rtc.closePeer()
                _state.update { it.copy(phase = VideoPhase.Searching, room = null, peer = null) }
                socket?.send(VideoCommand.Join)
            }

            "ERROR_429" -> {
                _state.update { it.copy(notice = "Beaucoup de monde en ce moment… on réessaie.") }
                delay(3.seconds)
                if (currentRoom() == null && !leaving) socket?.send(VideoCommand.Join)
            }

            "ERROR_401" -> pendingRefresh?.completeExceptionally(IllegalStateException("refresh refusé"))
            "ERROR_400" -> Unit
        }
    }

    private suspend fun onMatched(e: VideoEvent) {
        val match = e.match ?: return
        nextRequested = false
        _state.update {
            it.copy(
                phase = VideoPhase.Matched, room = match.room, liked = false, notice = null,
                // Appel direct : on garde la fiche de l'ami connue à l'avance si MATCHED n'en contient pas.
                peer = e.peer ?: it.peer.takeIf { directRoom != null },
            )
        }
        if (e.peer == null) {
            viewModelScope.launch {
                runCatching { api.member(match.peer) }.onSuccess { card ->
                    _state.update { s -> if (s.room == match.room) s.copy(peer = card) else s }
                }
            }
        }
        try {
            rtc.openPeer(iceServers)
            if (match.initiator) {
                val sdp = rtc.createOffer()
                if (currentRoom() == match.room) socket?.send(VideoCommand.signal(match.room, Signal(Signal.OFFER, sdp)))
            }
        } catch (ex: Exception) {
            if (ex is CancellationException) throw ex
            skip()
        }
    }

    private suspend fun onSignal(e: VideoEvent) {
        val room = currentRoom() ?: return
        if (e.room != room) return // signal d'une ancienne salle
        val signal = e.signal ?: return
        try {
            when (signal.kind) {
                Signal.OFFER -> {
                    val answer = rtc.acceptOffer(signal.data)
                    if (currentRoom() == room) socket?.send(VideoCommand.signal(room, Signal(Signal.ANSWER, answer)))
                }
                Signal.ANSWER -> rtc.acceptAnswer(signal.data)
                Signal.ICE -> rtc.addRemoteCandidate(ApiJson.decodeFromString(IceCandidateDto.serializer(), signal.data))
            }
        } catch (ex: Exception) {
            if (ex is CancellationException) throw ex
            skip() // négociation cassée : on passe au suivant
        }
    }

    private fun onPeerState(state: PeerConnection.PeerConnectionState) {
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTED ->
                _state.update { if (it.room != null) it.copy(phase = VideoPhase.InCall) else it }
            PeerConnection.PeerConnectionState.FAILED ->
                if (directRoom != null) {
                    fail("La connexion avec ton ami a été perdue.")
                } else if (currentRoom() != null) {
                    _state.update { it.copy(notice = "Connexion perdue, au suivant !") }
                    skip()
                }
            else -> Unit
        }
    }

    private fun onSocketClosed(event: SocketEvent.Closed) {
        refreshJob?.cancel()
        pendingRefresh?.completeExceptionally(IllegalStateException("socket fermée"))
        rtc.closePeer()
        socket = null
        if (leaving) return
        val message = when (event.code) {
            401, 403 -> "La vidéo n'est pas autorisée pour ce compte."
            409 -> "Une autre session vidéo est déjà ouverte sur ce compte."
            else -> "Connexion au serveur perdue."
        }
        fail(message)
    }

    // --- Actions utilisateur --------------------------------------------------------------------

    /** Appel direct : raccrocher ferme la salle pour les deux. */
    private fun endDirect() {
        leave()
        _state.update { it.copy(ended = true, room = null) }
    }

    fun hangUp() {
        viewModelScope.launch(signaling) { endDirect() }
    }

    /** Swipe : rencontre suivante. */
    fun skip() {
        if (directRoom != null) return
        viewModelScope.launch(signaling) {
            val room = currentRoom() ?: return@launch
            nextRequested = true
            rtc.closePeer()
            _state.update { it.copy(phase = VideoPhase.Searching, room = null, peer = null, liked = false) }
            socket?.send(VideoCommand.next(room))
        }
    }

    fun report(reason: String) {
        viewModelScope.launch(signaling) {
            val room = currentRoom() ?: return@launch
            socket?.send(VideoCommand.report(room, reason.take(255)))
            _state.update { it.copy(notice = "Merci, signalement envoyé. Vous ne vous recroiserez plus.") }
        }
    }

    /** Like secret ; si réciproque, le serveur répond friend=true : c'est un match. */
    fun like() {
        val current = _state.value
        val room = current.room ?: return
        if (current.liked || current.peer?.friend == true) return
        _state.update { it.copy(liked = true) }
        viewModelScope.launch {
            try {
                val encounter = api.likeEncounter(room)
                // Match = amitié créée PAR ce like (l'autre avait déjà liké). friend=true alors qu'on était
                // déjà amis avant la rencontre n'est pas un match.
                val wasFriend = current.peer?.friend == true
                if (encounter.friend && !wasFriend) {
                    _state.update { it.copy(celebration = current.peer, peer = it.peer?.copy(friend = true)) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { if (it.room == room) it.copy(liked = false, notice = e.toUserMessage()) else it }
            }
        }
    }

    fun dismissCelebration() = _state.update { it.copy(celebration = null) }

    fun toggleMic() {
        val on = !_state.value.micOn
        rtc.setMicrophoneEnabled(on)
        _state.update { it.copy(micOn = on) }
    }

    fun toggleCamera() {
        val on = !_state.value.cameraOn
        rtc.setCameraEnabled(on)
        _state.update { it.copy(cameraOn = on) }
    }

    fun switchCamera() = rtc.switchCamera { front -> _state.update { it.copy(frontCamera = front) } }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    /** Quitte proprement (LEAVE) avant de fermer l'écran. */
    fun leave() {
        leaving = true
        refreshJob?.cancel()
        socket?.send(VideoCommand.Leave)
        socket?.close()
        socket = null
        rtc.closePeer()
    }

    // --- Renouvellement du JWT sur la socket -------------------------------------------------------

    private fun scheduleRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch(signaling) {
            while (true) {
                val expiry = session.tokens.value?.expiresAtMillis() ?: return@launch
                // Une minute avant l'expiration (au moins 5 s d'attente pour éviter une boucle serrée).
                val wait = (expiry - System.currentTimeMillis() - 60_000).coerceAtLeast(5_000)
                delay(wait.milliseconds)
                val ws = socket ?: return@launch
                try {
                    session.rotate { current ->
                        val deferred = CompletableDeferred<Tokens>()
                        pendingRefresh = deferred
                        if (!ws.send(VideoCommand.refresh(current.refreshToken))) error("socket fermée")
                        withTimeout(10.seconds) { deferred.await() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Échec : le serveur fermera la socket à l'expiration ; onSocketClosed gère l'affichage.
                    return@launch
                } finally {
                    pendingRefresh = null
                }
            }
        }
    }

    // --- Utilitaires ---------------------------------------------------------------------------

    private fun currentRoom(): String? = _state.value.room

    private fun fail(message: String) {
        rtc.closePeer()
        _state.update { it.copy(phase = VideoPhase.Failed, error = message, room = null, peer = null) }
    }

    override fun onCleared() {
        leave()
        rtc.release()
        signaling.close()
    }

    companion object {
        fun factory(directRoom: String? = null, directPeer: MemberCard? = null): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                VideoViewModel(app, app.api, app.session, directRoom, directPeer)
            }
        }
    }
}
