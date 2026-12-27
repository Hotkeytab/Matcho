package com.example.mymatchapp.ui.video

import com.example.mymatchapp.ui.i18n.AppText
import com.example.mymatchapp.R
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
import com.example.mymatchapp.data.video.CallQuality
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
import com.example.mymatchapp.data.video.RemoteCheck
import com.example.mymatchapp.data.video.Verdict
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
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
    Protected,
}

data class VideoUiState(
    val phase: VideoPhase = VideoPhase.Connecting,
    val quality: CallQuality = CallQuality(),
    val room: String? = null,
    val peer: MemberCard? = null,
    val memberId: Long? = null,
    val safetyMessage: String? = null,
    val actionPending: Boolean = false,
    val reportSent: Boolean = false,
    val cameraHint: String? = null,
    val remoteDark: Boolean = false,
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
    /** Appel vocal : caméras éteintes au départ, son sur l'écouteur. */
    val voice: Boolean = false,
    val speakerOn: Boolean = true,
    /** Caméra de l'ami (signal CAMERA) ; éteinte → avatar à la place de la vidéo. */
    val peerCameraOn: Boolean = true,
)

internal fun VideoUiState.canReveal(
    connectedRoom: String?,
    arrivedRoom: String?,
    local: Verdict,
    remote: RemoteCheck?,
): Boolean {
    if (room == null || phase != VideoPhase.Matched || connectedRoom != room) return false
    return direct || (cameraOn && arrivedRoom == room && remote?.room == room &&
        remote.verdict == Verdict.Clear && local == Verdict.Clear)
}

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
    private val voice: Boolean = false,
) : ViewModel() {

    private val rtc = RtcEngine(app, randomMatch = directRoom == null)
    val eglContext get() = rtc.eglBase.eglBaseContext
    val localVideo: StateFlow<VideoTrack?> = rtc.localVideo
    val remoteVideo = rtc.remoteVideo

    private val _state = MutableStateFlow(VideoUiState(direct = directRoom != null, peer = directPeer, voice = voice,
        cameraOn = !voice, speakerOn = !voice, peerCameraOn = !voice))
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
    @Volatile private var leaving = false
    private var qualityJob: Job? = null
    private var connectedRoom: String? = null
    private var arrivedRoom: String? = null
    private var checkTimeout: Job? = null
    private var localAlertTimeout: Job? = null
    private var started = false

    init {
        if (directRoom == null) {
            viewModelScope.launch(signaling) {
                rtc.localCheck.collect { verdict ->
                    if (leaving) return@collect
                    localAlertTimeout?.cancel()
                    val hint = when (verdict) {
                        Verdict.FaceMissing -> AppText.get(R.string.video_face_missing)
                        Verdict.Dark -> AppText.get(R.string.video_dark)
                        Verdict.Checking -> AppText.get(R.string.video_checking)
                        Verdict.Sensitive -> {
                            // Le filtre a déjà écarté l'image. Laisser le temps de se repositionner.
                            localAlertTimeout = viewModelScope.launch(signaling) {
                                delay(8.seconds)
                                if (!leaving && rtc.localCheck.value == Verdict.Sensitive) {
                                    stopForSafety(AppText.get(R.string.video_still_sensitive))
                                }
                            }
                            AppText.get(R.string.video_paused_rechecking)
                        }
                        Verdict.Unavailable -> return@collect stopForSafety(AppText.get(R.string.video_analysis_unavailable))
                        Verdict.Clear -> null
                    }
                    if (_state.value.phase == VideoPhase.InCall && _state.value.cameraOn) {
                        rtc.allowSound(verdict == Verdict.Clear)
                    }
                    _state.update { it.copy(cameraHint = hint) }
                    revealIfReady()
                }
            }
            viewModelScope.launch(signaling) {
                rtc.remoteCheck.collect { check ->
                    if (check == null || leaving || check.room != currentRoom()) return@collect
                    when (check.verdict) {
                        Verdict.Sensitive -> protect(check.room, AppText.get(R.string.video_sensitive_stopped))
                        Verdict.Unavailable -> stopForSafety(AppText.get(R.string.video_analysis_unavailable))
                        else -> {
                            _state.update { it.copy(remoteDark = check.verdict == Verdict.Dark) }
                            revealIfReady()
                        }
                    }
                }
            }
        }
        viewModelScope.launch(signaling) {
            rtc.events.collect { event ->
                when (event) {
                    is RtcEvent.LocalCandidate -> currentRoom()?.takeIf { it == event.room }?.let { room ->
                        socket?.send(VideoCommand.signal(room, Signal(Signal.ICE, ApiJson.encodeToString(IceCandidateDto.serializer(), event.candidate))))
                    }
                    is RtcEvent.State -> if (event.room == currentRoom()) onPeerState(event.state)
                }
            }
        }
    }

    /** À appeler une fois les permissions caméra/micro accordées. */
    private var connectionAttempt: Job? = null

    fun start() {
        if (started) return
        started = true
        connectionAttempt = viewModelScope.launch(signaling) { connect() }
    }

    fun retry() {
        viewModelScope.launch(signaling) {
            if (_state.value.actionPending || _state.value.phase !in listOf(VideoPhase.Protected, VideoPhase.Failed)) return@launch
            leave()
            _state.update { VideoUiState(direct = directRoom != null, micOn = it.micOn, cameraOn = it.cameraOn, frontCamera = it.frontCamera,
                voice = voice, speakerOn = it.speakerOn, peerCameraOn = !voice) }
            connectionAttempt = viewModelScope.launch(signaling) { connect() }
        }
    }

    private suspend fun connect() {
        leaving = false
        try {
            if (rtc.localVideo.value == null) withContext(Dispatchers.Main) { rtc.startLocalMedia(camera = !voice) }
            else if (directRoom == null && _state.value.cameraOn) rtc.checkCamera()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return fail(if (voice) AppText.get(R.string.call_mic_failed) else AppText.get(R.string.call_camera_failed))
        }
        if (directRoom == null) {
            val verdict = withTimeoutOrNull(20.seconds) {
                rtc.localCheck.first { it == Verdict.Clear || it == Verdict.Unavailable }
            }
            if (leaving) return
            if (verdict != Verdict.Clear) {
                return stopForSafety(when (rtc.localCheck.value) {
                    Verdict.Unavailable -> AppText.get(R.string.video_analysis_unavailable)
                    Verdict.Dark -> AppText.get(R.string.video_too_dark_retry)
                    Verdict.FaceMissing -> AppText.get(R.string.video_face_missing_retry)
                    else -> AppText.get(R.string.video_check_failed)
                })
            }
        }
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
        if (leaving) return
        val jwt = api.currentJwt() ?: return fail(AppText.get(R.string.video_session_expired))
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
                if (directRoom != null) return fail(AppText.get(R.string.video_call_over_elsewhere))
                // Salle obsolète : on repart proprement en recherche.
                rtc.closePeer()
                _state.update { it.copy(phase = VideoPhase.Searching, room = null, peer = null) }
                socket?.send(VideoCommand.Join)
            }

            "ERROR_429" -> {
                _state.update { it.copy(notice = AppText.get(R.string.video_busy_retrying)) }
                delay(3.seconds)
                if (currentRoom() == null && !leaving) socket?.send(VideoCommand.Join)
            }

            "ERROR_401" -> pendingRefresh?.completeExceptionally(IllegalStateException("refresh refusé"))
            "ERROR_400" -> Unit
        }
    }

    private suspend fun onMatched(e: VideoEvent) {
        val match = e.match ?: return
        if (leaving) return
        connectedRoom = null
        arrivedRoom = null
        checkTimeout?.cancel()
        if (directRoom == null) {
            if (_state.value.cameraOn) rtc.checkCamera()
            checkTimeout = viewModelScope.launch(signaling) {
                delay(22.seconds)
                if (currentRoom() == match.room && _state.value.phase == VideoPhase.Matched) {
                    stopForSafety(AppText.get(R.string.video_camera_unverified))
                }
            }
        }
        nextRequested = false
        _state.update {
            it.copy(
                phase = VideoPhase.Matched, room = match.room, quality = CallQuality(), memberId = match.peer, remoteDark = false, celebration = null, liked = false, notice = null,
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
            rtc.openPeer(match.room, iceServers)
            // Appel entre amis : l'état de ma caméra part dès l'ouverture (le serveur le garde si l'ami n'est pas encore là).
            if (directRoom != null) sendCameraState()
            if (match.initiator) {
                val sdp = rtc.createOffer()
                if (currentRoom() == match.room) socket?.send(VideoCommand.signal(match.room, Signal(Signal.OFFER, sdp)))
            }
        } catch (ex: Exception) {
            if (ex is CancellationException) throw ex
            skip()
        }
    }

    fun reportCapture(room: String) {
        viewModelScope.launch(signaling) {
            if (leaving || currentRoom() != room || _state.value.phase != VideoPhase.InCall) return@launch
            if (socket?.send(VideoCommand.signal(room, Signal(Signal.CAPTURE, "1"))) != true) {
                _state.update { it.copy(notice = AppText.get(R.string.capture_report_failed)) }
            }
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
                Signal.CAPTURE -> if (!leaving && signal.data == "1") {
                    _state.update { it.copy(notice = AppText.get(R.string.video_partner_captured)) }
                }
                Signal.CAMERA -> _state.update { it.copy(peerCameraOn = signal.data == "on") }
                Signal.ICE -> rtc.addRemoteCandidate(ApiJson.decodeFromString(IceCandidateDto.serializer(), signal.data))
            }
        } catch (ex: Exception) {
            if (ex is CancellationException) throw ex
            skip() // négociation cassée : on passe au suivant
        }
    }

    private fun monitorQuality() {
        qualityJob?.cancel()
        val room = currentRoom() ?: return
        val monitor = rtc.qualityMonitor ?: return
        qualityJob = viewModelScope.launch(signaling) {
            while (currentRoom() == room && rtc.qualityMonitor === monitor && !leaving) {
                val quality = monitor.measure(_state.value.cameraOn)
                if (rtc.qualityMonitor !== monitor || currentRoom() != room || leaving) break
                _state.update { it.copy(quality = quality) }
                delay(2.seconds)
            }
        }
    }

    private fun onPeerState(state: PeerConnection.PeerConnectionState) {
        when (state) {
            PeerConnection.PeerConnectionState.CONNECTED -> {
                connectedRoom = currentRoom()
                monitorQuality()
                revealIfReady()
            }
            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                connectedRoom = null
                qualityJob?.cancel()
                _state.update { it.copy(quality = CallQuality(reconnecting = true)) }
            }
            PeerConnection.PeerConnectionState.FAILED ->
                if (directRoom != null) {
                    fail(AppText.get(R.string.video_friend_lost))
                } else if (currentRoom() != null) {
                    _state.update { it.copy(notice = AppText.get(R.string.video_lost_next)) }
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
            401, 403 -> AppText.get(R.string.video_not_allowed)
            409 -> AppText.get(R.string.video_other_session)
            else -> AppText.get(R.string.video_server_lost)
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

    fun arrived(room: String) {
        viewModelScope.launch(signaling) {
            if (room != currentRoom()) return@launch
            arrivedRoom = room
            revealIfReady()
        }
    }

    private fun revealIfReady() {
        if (leaving || !_state.value.canReveal(
                connectedRoom, arrivedRoom, rtc.localCheck.value, rtc.remoteCheck.value
            )) return
        checkTimeout?.cancel()
        rtc.allowSound(true)
        _state.update { it.copy(phase = VideoPhase.InCall, remoteDark = false) }
        if (directRoom != null) sendCameraState()
    }

    /** Appel entre amis : annonce si ma caméra est allumée (l'autre affiche sinon mon avatar). */
    private fun sendCameraState() {
        val room = currentRoom() ?: return
        socket?.send(VideoCommand.signal(room, Signal(Signal.CAMERA, if (_state.value.cameraOn) "on" else "off")))
    }

    private fun stopForSafety(message: String) {
        fail(message)
    }

    fun shield(room: String) {
        viewModelScope.launch(signaling) { protect(room, AppText.get(R.string.video_interrupted)) }
    }

    private fun protect(room: String, message: String) {
        if (leaving || directRoom != null || currentRoom() != room) return
        _state.update { it.copy(phase = VideoPhase.Protected, room = null, peer = null,
            safetyMessage = message, celebration = null, notice = null) }
        leave()
    }

    suspend fun report(reason: String) = withContext(signaling) {
        val state = _state.value
        val id = checkNotNull(state.memberId)
        check(state.phase == VideoPhase.Protected && !state.actionPending && !state.reportSent)
        _state.update { it.copy(actionPending = true) }
        try {
            api.reportMember(id, reason)
            _state.update { it.copy(reportSent = true, safetyMessage = AppText.get(R.string.video_report_sent)) }
        } finally {
            _state.update { it.copy(actionPending = false) }
        }
    }

    fun block() {
        viewModelScope.launch(signaling) {
            val state = _state.value
            val id = state.memberId ?: return@launch
            if (state.phase != VideoPhase.Protected || state.actionPending) return@launch
            _state.update { it.copy(actionPending = true) }
            try {
                api.block(id)
                _state.update { it.copy(actionPending = false, memberId = null, safetyMessage = AppText.get(R.string.video_person_blocked)) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(actionPending = false, safetyMessage = AppText.get(R.string.video_action_unconfirmed, e.toUserMessage())) }
            }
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
                if (currentRoom() == room && encounter.friend && !wasFriend) {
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
        viewModelScope.launch(signaling) { rtc.setMicrophoneEnabled(on) }
        _state.update { it.copy(micOn = on) }
    }

    fun toggleCamera() {
        val on = !_state.value.cameraOn
        viewModelScope.launch(signaling) {
            if (leaving) return@launch
            // Appel vocal : la caméra ne s'ouvre qu'à la première activation.
            if (on && !rtc.cameraStarted) {
                val opened = withContext(Dispatchers.Main) { runCatching { rtc.startCapture() }.isSuccess }
                if (!opened) {
                    _state.update { it.copy(notice = AppText.get(R.string.call_camera_failed)) }
                    return@launch
                }
            }
            rtc.setCameraEnabled(on)
            if (!on && _state.value.phase == VideoPhase.InCall) rtc.allowSound(true)
            // Passage en vidéo : haut-parleur, comme un appel vidéo.
            if (on && !_state.value.speakerOn) {
                rtc.setSpeaker(true)
                _state.update { it.copy(speakerOn = true) }
            }
            _state.update { it.copy(cameraOn = on) }
            if (directRoom != null && _state.value.phase == VideoPhase.InCall) sendCameraState()
            revealIfReady()
        }
    }

    fun switchCamera() = rtc.switchCamera { front -> _state.update { it.copy(frontCamera = front) } }

    fun clearNotice() = _state.update { it.copy(notice = null) }

    fun showNotice(text: String) = _state.update { it.copy(notice = text) }

    fun toggleSpeaker() {
        val on = !_state.value.speakerOn
        viewModelScope.launch(signaling) { if (!leaving) rtc.setSpeaker(on) }
        _state.update { it.copy(speakerOn = on) }
    }

    /** Quitte proprement (LEAVE) avant de fermer l'écran. */
    fun leave() {
        leaving = true
        qualityJob?.cancel()
        rtc.pauseChecks()
        connectionAttempt?.cancel()
        localAlertTimeout?.cancel()
        checkTimeout?.cancel()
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
        if (!leaving) leave()
        _state.update { it.copy(phase = VideoPhase.Failed, celebration = null, error = message, room = null, peer = null) }
    }

    override fun onCleared() {
        leave()
        rtc.release()
        signaling.close()
    }

    companion object {
        fun factory(directRoom: String? = null, directPeer: MemberCard? = null, voice: Boolean = false): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as MatchoApplication
                VideoViewModel(app, app.api, app.session, directRoom, directPeer, voice)
            }
        }
    }
}
