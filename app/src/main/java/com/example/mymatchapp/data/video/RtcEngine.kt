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
import org.webrtc.CapturerObserver
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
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
    data class LocalCandidate(val room: String, val candidate: IceCandidateDto) : RtcEvent
    data class State(val room: String, val state: PeerConnection.PeerConnectionState) : RtcEvent
}

/** Le rendu ne reçoit jamais la piste vidéo distante brute. */
class RemoteFeed(val room: String) : VideoSink {
    private var target: VideoSink? = null
    @Synchronized fun attach(sink: VideoSink) { target = sink }
    @Synchronized fun detach(sink: VideoSink) { if (target === sink) target = null }
    @Synchronized override fun onFrame(frame: VideoFrame) { target?.onFrame(frame) }
}

internal data class RemoteCheck(val room: String, val verdict: Verdict)

/**
 * Média local (caméra + micro, créés une fois pour toute la session vidéo) et une PeerConnection
 * par rencontre. Les candidats distants reçus avant la description distante sont mis en attente.
 * Aucun flux ne passe par le serveur Spring : seuls SDP et candidats transitent par la signalisation.
 */
class RtcEngine(private val context: Context, private val randomMatch: Boolean) {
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

    private val _remoteVideo = MutableStateFlow<RemoteFeed?>(null)
    val remoteVideo = _remoteVideo.asStateFlow()
    private val safety = if (randomMatch) FrameSafety(context.applicationContext) else null
    private val localStatus = MutableStateFlow(Verdict.Checking)
    internal val localCheck = localStatus.asStateFlow()
    private val remoteStatus = MutableStateFlow<RemoteCheck?>(null)
    internal val remoteCheck = remoteStatus.asStateFlow()
    @Volatile private var localFilter: FrameSafety.Filter? = null
    private var remoteFilter: FrameSafety.Filter? = null
    @Volatile private var remoteAudio: AudioTrack? = null
    @Volatile private var allowed = !randomMatch
    private var micWanted = true

    internal fun pauseChecks() {
        localFilter?.stop()
        localFilter = null
        localStatus.value = Verdict.Checking
    }

    internal fun checkCamera() {
        val source = videoSource ?: return
        pauseChecks()
        localFilter = safety?.Filter(true, VideoSink { source.capturerObserver.onFrameCaptured(it) }) {
            localStatus.value = it
        }
    }

    fun allowSound(value: Boolean) {
        allowed = value
        remoteAudio?.setEnabled(value)
        localAudio?.setEnabled(value && micWanted)
    }

    private val _events = MutableSharedFlow<RtcEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<RtcEvent> = _events.asSharedFlow()

    private var peer: PeerConnection? = null
    @Volatile internal var qualityMonitor: QualityMonitor? = null
        private set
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

    /**
     * Démarre le micro et, si [camera], la caméra frontale. Appel vocal ([camera] faux) : la piste vidéo
     * existe déjà (pas de renégociation pour passer en vidéo) mais aucune caméra n'est ouverte et seule
     * la permission RECORD_AUDIO est nécessaire. Son sur le haut-parleur en vidéo, sur l'écouteur en vocal.
     */
    fun startLocalMedia(camera: Boolean = true) {
        if (_localVideo.value != null) return
        val source = factory.createVideoSource(false)
        videoSource = source
        if (camera) startCapture()
        _localVideo.value = factory.createVideoTrack("matcho-video", source).also { it.setEnabled(camera) }

        audioSource = factory.createAudioSource(MediaConstraints())
        localAudio = factory.createAudioTrack("matcho-audio", audioSource)
        localAudio?.setEnabled(allowed)

        previousAudioMode = audioManager.mode
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        setSpeaker(camera)
    }

    /** Vrai une fois la caméra ouverte (toujours en vidéo ; en vocal, après « Activer la caméra »). */
    val cameraStarted: Boolean get() = capturer != null

    /** Ouvre la caméra frontale (permission CAMERA nécessaire). À appeler sur le fil principal. */
    fun startCapture() {
        if (capturer != null) return
        val source = videoSource ?: error("Média local non démarré")
        val enumerator = Camera2Enumerator(context)
        val name = enumerator.deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: enumerator.deviceNames.firstOrNull()
            ?: error("Aucune caméra disponible")
        frontCamera = enumerator.isFrontFacing(name)
        val cam = enumerator.createCapturer(name, null)
        val helper = SurfaceTextureHelper.create("MatchoCapture", eglBase.eglBaseContext)
        checkCamera()
        val observer = source.capturerObserver
        cam.initialize(helper, context, if (!randomMatch) observer else object : CapturerObserver {
            override fun onCapturerStarted(success: Boolean) = observer.onCapturerStarted(success)
            override fun onCapturerStopped() = observer.onCapturerStopped()
            override fun onFrameCaptured(frame: VideoFrame) {
                localFilter?.onFrame(frame)
            }
        })
        cam.startCapture(1280, 720, 30)
        capturer = cam
        textureHelper = helper
    }

    /** Haut-parleur (vrai) ou écouteur du téléphone (faux). */
    fun setSpeaker(on: Boolean) {
        @Suppress("DEPRECATION")
        audioManager.isSpeakerphoneOn = on
    }

    fun setMicrophoneEnabled(enabled: Boolean) {
        micWanted = enabled
        localAudio?.setEnabled(enabled && allowed)
    }

    fun setCameraEnabled(enabled: Boolean) {
        if (randomMatch) {
            if (enabled) checkCamera() else pauseChecks()
        }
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
    fun openPeer(room: String, iceServers: List<IceServerDto>) {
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
        val feed = RemoteFeed(room)
        _remoteVideo.value = feed
        val filter = safety?.Filter(false, feed) { remoteStatus.value = RemoteCheck(room, it) }
        remoteFilter = filter
        val connection = factory.createPeerConnection(config, observer(feed, filter ?: feed)) ?: error("PeerConnection indisponible")
        val sender = _localVideo.value?.let { connection.addTrack(it, listOf("matcho")) }
        qualityMonitor = sender?.let { QualityMonitor(connection, it) }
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
        remoteFilter?.stop()
        remoteFilter = null
        remoteStatus.value = null
        remoteAudio = null
        if (randomMatch) allowSound(false)
        qualityMonitor?.close()
        qualityMonitor = null
        peer?.dispose()
        peer = null
    }

    /** Libère tout (fin de session vidéo). */
    fun release() {
        closePeer()
        pauseChecks()
        safety?.close()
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

    private fun observer(feed: RemoteFeed, input: VideoSink) = object : PeerConnection.Observer {
        override fun onIceCandidate(candidate: IceCandidate) {
            _events.tryEmit(RtcEvent.LocalCandidate(feed.room, IceCandidateDto(candidate.sdpMid, candidate.sdpMLineIndex, candidate.sdp)))
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
            _events.tryEmit(RtcEvent.State(feed.room, newState))
        }

        override fun onTrack(transceiver: RtpTransceiver) {
            if (_remoteVideo.value !== feed) return
            when (val track = transceiver.receiver.track()) {
                is VideoTrack -> track.addSink(input)
                is AudioTrack -> {
                    remoteAudio = track
                    track.setEnabled(allowed)
                }
            }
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
internal suspend fun PeerConnection.awaitCreate(offer: Boolean): SessionDescription =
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

internal suspend fun PeerConnection.awaitSetLocal(sdp: SessionDescription) = suspendCancellableCoroutine { cont ->
    setLocalDescription(object : NoopSdp() {
        override fun onSetSuccess() = cont.resume(Unit)
        override fun onSetFailure(error: String?) = cont.resumeWithException(IllegalStateException(error))
    }, sdp)
}

internal suspend fun PeerConnection.awaitSetRemote(sdp: SessionDescription) = suspendCancellableCoroutine { cont ->
    setRemoteDescription(object : NoopSdp() {
        override fun onSetSuccess() = cont.resume(Unit)
        override fun onSetFailure(error: String?) = cont.resumeWithException(IllegalStateException(error))
    }, sdp)
}
