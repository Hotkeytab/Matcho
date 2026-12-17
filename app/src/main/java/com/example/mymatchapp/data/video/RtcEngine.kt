package com.example.mymatchapp.data.video

import android.content.Context
import android.media.AudioManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import org.webrtc.audio.JavaAudioDeviceModule
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Événements de la PeerConnection courante, à relayer vers la signalisation. */
sealed interface RtcEvent {
    data class LocalCandidate(val candidate: IceCandidateDto) : RtcEvent
    data class State(val state: PeerConnection.PeerConnectionState) : RtcEvent
}

/**
 * Média local (caméra + micro, créés une fois pour toute la session vidéo) et une PeerConnection
 * par rencontre. Les candidats distants reçus avant la description distante sont mis en attente.
 * Aucun flux ne passe par le serveur Spring : seuls SDP et candidats transitent par la signalisation.
 */
class RtcEngine(private val context: Context) {
    val eglBase: EglBase = EglBase.create()

    private val factory: PeerConnectionFactory
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var previousAudioMode = AudioManager.MODE_NORMAL

    private var capturer: CameraVideoCapturer? = null
    private var textureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var audioSource: AudioSource? = null

    private val _localVideo = MutableStateFlow<VideoTrack?>(null)
    val localVideo: StateFlow<VideoTrack?> = _localVideo.asStateFlow()
    private var localAudio: AudioTrack? = null

    private val _remoteVideo = MutableStateFlow<VideoTrack?>(null)
    val remoteVideo: StateFlow<VideoTrack?> = _remoteVideo.asStateFlow()

    private val _events = MutableSharedFlow<RtcEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RtcEvent> = _events.asSharedFlow()

    private var peer: PeerConnection? = null
    private val pendingRemote = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false

    var frontCamera = true
        private set

    init {
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext).createInitializationOptions()
        )
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .setAudioDeviceModule(
                JavaAudioDeviceModule.builder(context.applicationContext)
                    .setUseHardwareAcousticEchoCanceler(true)
                    .setUseHardwareNoiseSuppressor(true)
                    .createAudioDeviceModule()
            )
            .createPeerConnectionFactory()
    }

    // --- Média local ----------------------------------------------------------------------------

    /** Démarre caméra frontale + micro. Nécessite les permissions CAMERA et RECORD_AUDIO. */
    fun startLocalMedia() {
        if (_localVideo.value != null) return
        val enumerator = Camera2Enumerator(context)
        val name = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: error("Aucune caméra disponible")
        frontCamera = enumerator.isFrontFacing(name)
        val cam = enumerator.createCapturer(name, null)
        val helper = SurfaceTextureHelper.create("MatchoCapture", eglBase.eglBaseContext)
        val source = factory.createVideoSource(false)
        cam.initialize(helper, context, source.capturerObserver)
        cam.startCapture(1280, 720, 30)
        capturer = cam
        textureHelper = helper
        videoSource = source
        _localVideo.value = factory.createVideoTrack("matcho-video", source)

        audioSource = factory.createAudioSource(MediaConstraints())
        localAudio = factory.createAudioTrack("matcho-audio", audioSource)

        previousAudioMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = true
    }

    fun setMicrophoneEnabled(enabled: Boolean) {
        localAudio?.setEnabled(enabled)
    }

    fun setCameraEnabled(enabled: Boolean) {
        _localVideo.value?.setEnabled(enabled)
    }

    fun switchCamera(onDone: (front: Boolean) -> Unit) {
        capturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) {
                frontCamera = isFrontCamera
                onDone(isFrontCamera)
            }

            override fun onCameraSwitchError(errorDescription: String?) = Unit
        })
    }

    // --- Connexion par rencontre -------------------------------------------------------------

    /** Crée la PeerConnection d'une nouvelle rencontre (ferme la précédente). */
    fun openPeer(iceServers: List<IceServerDto>) {
        closePeer()
        val servers = iceServers.map { s ->
            PeerConnection.IceServer.builder(s.urls)
                .apply {
                    s.username?.let { setUsername(it) }
                    s.credential?.let { setPassword(it) }
                }
                .createIceServer()
        }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val connection = factory.createPeerConnection(config, observer) ?: error("PeerConnection indisponible")
        _localVideo.value?.let { connection.addTrack(it, listOf("matcho")) }
        localAudio?.let { connection.addTrack(it, listOf("matcho")) }
        peer = connection
    }

    /** Initiateur : crée et pose l'offre, renvoie le SDP à envoyer. */
    suspend fun createOffer(): String {
        val pc = peer ?: error("Pas de rencontre")
        val offer = pc.awaitCreate(offer = true)
        pc.awaitSetLocal(offer)
        return offer.description
    }

    /** Partenaire : pose l'offre distante, crée et pose la réponse, renvoie le SDP à envoyer. */
    suspend fun acceptOffer(sdp: String): String {
        val pc = peer ?: error("Pas de rencontre")
        pc.awaitSetRemote(SessionDescription(SessionDescription.Type.OFFER, sdp))
        onRemoteDescriptionSet(pc)
        val answer = pc.awaitCreate(offer = false)
        pc.awaitSetLocal(answer)
        return answer.description
    }

    suspend fun acceptAnswer(sdp: String) {
        val pc = peer ?: return
        pc.awaitSetRemote(SessionDescription(SessionDescription.Type.ANSWER, sdp))
        onRemoteDescriptionSet(pc)
    }

    fun addRemoteCandidate(dto: IceCandidateDto) {
        val pc = peer ?: return
        val candidate = IceCandidate(dto.sdpMid, dto.sdpMLineIndex, dto.candidate)
        synchronized(pendingRemote) {
            if (!remoteDescriptionSet) {
                pendingRemote += candidate
                return
            }
        }
        pc.addIceCandidate(candidate)
    }

    private fun onRemoteDescriptionSet(pc: PeerConnection) {
        val queued = synchronized(pendingRemote) {
            remoteDescriptionSet = true
            pendingRemote.toList().also { pendingRemote.clear() }
        }
        queued.forEach { pc.addIceCandidate(it) }
    }

    /** Fin de rencontre (ENDED, NEXT) : ferme la connexion et vide les candidats en attente. */
    fun closePeer() {
        synchronized(pendingRemote) {
            pendingRemote.clear()
            remoteDescriptionSet = false
        }
        _remoteVideo.value = null
        peer?.dispose()
        peer = null
    }

    /** Libère tout (fin de session vidéo). */
    fun release() {
        closePeer()
        runCatching { capturer?.stopCapture() }
        capturer?.dispose()
        capturer = null
        _localVideo.value?.dispose()
        _localVideo.value = null
        localAudio?.dispose()
        localAudio = null
        videoSource?.dispose()
        audioSource?.dispose()
        textureHelper?.dispose()
        factory.dispose()
        eglBase.release()
        audioManager.mode = previousAudioMode
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = false
    }

    private val observer = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            _events.tryEmit(RtcEvent.LocalCandidate(IceCandidateDto(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)))
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            _events.tryEmit(RtcEvent.State(newState))
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            (transceiver.receiver.track() as? VideoTrack)?.let { _remoteVideo.value = it }
        }

        override fun onSignalingChange(state: PeerConnection.SignalingState) = Unit
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) = Unit
        override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState) = Unit
        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>) = Unit
        override fun onAddStream(stream: MediaStream) = Unit
        override fun onRemoveStream(stream: MediaStream) = Unit
        override fun onDataChannel(channel: DataChannel) = Unit
        override fun onRenegotiationNeeded() = Unit
        override fun onAddTrack(receiver: RtpReceiver, streams: Array<out MediaStream>) = Unit
    }
}

// --- Adaptateurs coroutines pour l'API à callbacks de WebRTC ------------------------------------

private open class NoopSdp : SdpObserver {
    override fun onCreateSuccess(sdp: SessionDescription) = Unit
    override fun onSetSuccess() = Unit
    override fun onCreateFailure(error: String?) = Unit
    override fun onSetFailure(error: String?) = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun PeerConnection.awaitCreate(offer: Boolean): SessionDescription =
    suspendCancellableCoroutine { cont ->
        val obs = object : NoopSdp() {
            override fun onCreateSuccess(sdp: SessionDescription) = cont.resume(sdp)
            override fun onCreateFailure(error: String?) = cont.resumeWithException(IllegalStateException(error))
        }
        val constraints = MediaConstraints().apply {
            mandatory += MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true")
            mandatory += MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true")
        }
        if (offer) createOffer(obs, constraints) else createAnswer(obs, constraints)
    }

private suspend fun PeerConnection.awaitSetLocal(sdp: SessionDescription) = suspendCancellableCoroutine { cont ->
    setLocalDescription(object : NoopSdp() {
        override fun onSetSuccess() = cont.resume(Unit)
        override fun onSetFailure(error: String?) = cont.resumeWithException(IllegalStateException(error))
    }, sdp)
}

private suspend fun PeerConnection.awaitSetRemote(sdp: SessionDescription) = suspendCancellableCoroutine { cont ->
    setRemoteDescription(object : NoopSdp() {
        override fun onSetSuccess() = cont.resume(Unit)
        override fun onSetFailure(error: String?) = cont.resumeWithException(IllegalStateException(error))
    }, sdp)
}
