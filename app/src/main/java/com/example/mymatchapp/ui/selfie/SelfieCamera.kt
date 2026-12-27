package com.example.mymatchapp.ui.selfie

import android.os.SystemClock
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.webrtc.*
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Flux local uniquement. Aucun micro, pair WebRTC, fichier ou image réseau. */
internal class SelfieCamera(
    private val view: SurfaceViewRenderer,
    private val sample: (Pose?, String?) -> Unit,
    private val failure: () -> Unit,
    private val portrait: ((Pose, LivePortrait) -> Unit)? = null,
    private val wantsPortrait: () -> Boolean = { false },
) : CapturerObserver, CameraVideoCapturer.CameraEventsHandler {
    @Volatile private var stopped = false
    private var egl: EglBase? = null
    private var helper: SurfaceTextureHelper? = null
    private var camera: CameraVideoCapturer? = null
    private val busy = AtomicBoolean()
    private var last = 0L
    private val detector = lazy {
        FaceDetection.getClient(FaceDetectorOptions.Builder()
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking().build())
    }

    fun start() {
        val context = view.context.applicationContext
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(context)
            .createInitializationOptions())
        val base = EglBase.create()
        egl = base
        view.init(base.eglBaseContext, null)
        view.setMirror(true)
        view.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT)
        val devices = Camera2Enumerator(context)
        val front = devices.deviceNames.firstOrNull { devices.isFrontFacing(it) } ?: error("Front camera")
        val capturer = checkNotNull(devices.createCapturer(front, this))
        camera = capturer
        helper = SurfaceTextureHelper.create("Selfie", base.eglBaseContext)
        capturer.initialize(checkNotNull(helper), context, this)
        capturer.startCapture(640, 480, 15)
    }

    fun close() {
        stopped = true
        runCatching { camera?.stopCapture() }
        runCatching { camera?.dispose() }
        runCatching { helper?.dispose() }
        if (detector.isInitialized()) detector.value.close()
        if (egl != null) view.release()
        egl?.release()
    }

    private fun failed() { view.post { if (!stopped) failure() } }
    override fun onCameraError(errorDescription: String) = failed()
    override fun onCameraDisconnected() = failed()
    override fun onCameraFreezed(errorDescription: String) = failed()
    override fun onCameraOpening(cameraName: String) = Unit
    override fun onCameraClosed() = Unit
    override fun onFirstFrameAvailable() = Unit
    override fun onCapturerStarted(success: Boolean) { if (!success) failed() }
    override fun onCapturerStopped() = Unit

    override fun onFrameCaptured(frame: VideoFrame) {
        if (stopped) return
        view.onFrame(frame)
        val now = SystemClock.elapsedRealtime()
        if (now - last < 80 || !busy.compareAndSet(false, true)) return
        last = now
        try {
            val w = frame.rotatedWidth
            val h = frame.rotatedHeight
            val raw = input(frame)
            val image = InputImage.fromByteArray(raw.pixels, raw.w, raw.h, raw.rotation, InputImage.IMAGE_FORMAT_NV21)
            detector.value.process(image).addOnCompleteListener { task ->
                busy.set(false)
                if (stopped) return@addOnCompleteListener
                if (!task.isSuccessful) return@addOnCompleteListener failed()
                val faces = task.result
                val face = faces.singleOrNull()
                val box = face?.boundingBox
                val track = face?.trackingId
                when {
                    faces.size > 1 -> sample(null, AppText.get(R.string.camera_stay_alone))
                    face == null || box == null || track == null -> sample(null, AppText.get(R.string.camera_face_light))
                    box.width() < w * .27 || abs(box.centerX() - w / 2) > w * .24 ||
                        abs(box.centerY() - h / 2) > h * .25 -> sample(null, AppText.get(R.string.camera_center))
                    else -> {
                        val left = face.leftEyeOpenProbability ?: -1f
                        val right = face.rightEyeOpenProbability ?: -1f
                        val eyes = if (minOf(left, right) < 0f) -1f else if (maxOf(left, right) < .25f) maxOf(left, right)
                            else if (minOf(left, right) > .65f) minOf(left, right) else .5f
                        val pose = Pose(track, face.headEulerAngleY, eyes, face.smilingProbability ?: -1f)
                        sample(pose, null)
                        if (wantsPortrait() && abs(pose.yaw) < 10 && eyes > .65f && pose.smile in 0f..0.55f)
                            portrait?.invoke(pose, raw)
                    }
                }
            }
        } catch (_: Exception) { failed() }
    }

    private fun input(frame: VideoFrame): LivePortrait {
        val buffer = checkNotNull(frame.buffer.toI420())
        try {
            val w = buffer.width
            val h = buffer.height
            val bytes = ByteArray(w * h * 3 / 2)
            val y = buffer.dataY
            val u = buffer.dataU
            val v = buffer.dataV
            for (row in 0 until h) {
                y.position(row * buffer.strideY)
                y.get(bytes, row * w, w)
            }
            var i = w * h
            for (row in 0 until h / 2) for (col in 0 until w / 2) {
                bytes[i++] = v.get(row * buffer.strideV + col)
                bytes[i++] = u.get(row * buffer.strideU + col)
            }
            return LivePortrait(bytes, w, h, frame.rotation)
        } finally { buffer.release() }
    }
}
