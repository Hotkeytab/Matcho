package com.example.mymatchapp.data.video

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.webrtc.VideoFrame
import org.webrtc.VideoSink
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal enum class Verdict { Checking, Dark, FaceMissing, Clear, Sensitive, Unavailable }

/** Décision sur l'image courante uniquement. Jamais de réutilisation d'un feu vert précédent. */
internal fun classify(scores: FloatArray, brightness: Int): Verdict {
    if (scores.size != 5 || scores.any { it !in 0f..1f } || scores.sum() !in .98f..1.02f) {
        return Verdict.Unavailable
    }
    // Pendant le réglage de l'exposition, une image sombre ne doit pas déclencher une alerte.
    if (brightness < 32) return Verdict.Dark
    // MobileNetV2 NSFW : dessin, hentai, neutre, pornographie, suggestif.
    // Seuil de précaution à calibrer sur appareils, jamais une preuve pour sanctionner un compte.
    if (scores[1] + scores[3] + scores[4] >= .7f) return Verdict.Sensitive
    return Verdict.Clear
}

/** Ne jamais transmettre un doute. La caméra locale peut se rétablir sans relancer la salle. */
internal class FrameGate(private val local: Boolean) {
    var status = Verdict.Checking
        private set
    private var clearFrames = 0
    val terminal get() = status == Verdict.Unavailable || (!local && status == Verdict.Sensitive)

    fun accept(result: Verdict): Boolean {
        if (terminal) return false
        if (result != Verdict.Clear) {
            clearFrames = 0
            status = result
            return false
        }
        // Après un refus ou au démarrage, trois validations consécutives sont nécessaires.
        if (clearFrames < 3) clearFrames++
        if (clearFrames < 3) {
            status = Verdict.Checking
            return false
        }
        status = Verdict.Clear
        return true
    }
}

private const val SIDE = 224

/** Un seul interpréteur et un seul thread par session. Pas de stockage ni d'envoi à un service IA. */
internal class FrameSafety(private val context: Context) {
    private val worker = Executors.newSingleThreadExecutor { Thread(it, "MatchoSafety") }
    private val interpreter = lazy {
        val model = context.assets.openFd("safety.tflite").use { asset ->
            FileInputStream(asset.fileDescriptor).channel.use {
                it.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.declaredLength)
            }
        }
        Interpreter(model, Interpreter.Options().setNumThreads(2)).apply {
            check(getInputTensor(0).shape().contentEquals(intArrayOf(1, SIDE, SIDE, 3)))
            check(getOutputTensor(0).shape().contentEquals(intArrayOf(1, 5)))
            check(getInputTensor(0).dataType() == DataType.FLOAT32 && getOutputTensor(0).dataType() == DataType.FLOAT32)
        }
    }
    private val faces = lazy {
        FaceDetection.getClient(FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setMinFaceSize(.15f).build())
    }
    private val rgb = ByteBuffer.allocateDirect(SIDE * SIDE * 3 * 4).order(ByteOrder.nativeOrder())
    private val scores = arrayOf(FloatArray(5))
    private val pixels = IntArray(SIDE * SIDE)

    /** Instance dédiée aux photos, jamais partagée avec les filtres vidéo. */
    fun checkStill(photo: Bitmap): Verdict {
        val image = Bitmap.createScaledBitmap(photo, SIDE, SIDE, true)
        try {
            image.getPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
            rgb.clear()
            var light = 0
            for (pixel in pixels) {
                val r = android.graphics.Color.red(pixel)
                val g = android.graphics.Color.green(pixel)
                val b = android.graphics.Color.blue(pixel)
                light += (r + 2 * g + b) / 4
                rgb.putFloat(r / 255f).putFloat(g / 255f).putFloat(b / 255f)
            }
            rgb.rewind()
            interpreter.value.run(rgb, scores)
            return classify(scores[0], light / pixels.size)
        } finally {
            if (image !== photo) image.recycle()
        }
    }

    private fun inspect(frame: VideoFrame, needFace: Boolean): Verdict {
        val original = frame.buffer
        val small = original.cropAndScale(0, 0, original.width, original.height, SIDE, SIDE)
        val yuv = try { small.toI420() ?: return Verdict.Unavailable } finally { small.release() }
        var light = 0
        try {
            val y = yuv.dataY
            val u = yuv.dataU
            val v = yuv.dataV
            rgb.clear()
            for (row in 0 until SIDE) for (col in 0 until SIDE) {
                val x = when (frame.rotation) {
                    90 -> row
                    180 -> SIDE - 1 - col
                    270 -> SIDE - 1 - row
                    else -> col
                }
                val line = when (frame.rotation) {
                    90 -> SIDE - 1 - col
                    180 -> SIDE - 1 - row
                    270 -> col
                    else -> row
                }
                val luma = y[line * yuv.strideY + x].toInt() and 255
                light += luma
                val c = 298 * (luma - 16)
                val d = (u[line / 2 * yuv.strideU + x / 2].toInt() and 255) - 128
                val e = (v[line / 2 * yuv.strideV + x / 2].toInt() and 255) - 128
                val red = ((c + 409 * e + 128) shr 8).coerceIn(0, 255)
                val green = ((c - 100 * d - 208 * e + 128) shr 8).coerceIn(0, 255)
                val blue = ((c + 516 * d + 128) shr 8).coerceIn(0, 255)
                rgb.putFloat(red / 255f).putFloat(green / 255f).putFloat(blue / 255f)
                if (needFace) pixels[row * SIDE + col] = (255 shl 24) or (red shl 16) or (green shl 8) or blue
            }
        } finally {
            yuv.release()
        }
        rgb.rewind()
        interpreter.value.run(rgb, scores)
        val result = classify(scores[0], light / pixels.size)
        if (!needFace || result != Verdict.Clear) return result
        // Rétablir les proportions du visage que le carré du classifieur a déformées.
        val square = Bitmap.createBitmap(pixels, SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val ratio = frame.rotatedWidth.toFloat() / frame.rotatedHeight.coerceAtLeast(1)
        val image = Bitmap.createScaledBitmap(square, (SIDE * ratio.coerceIn(1f, 2f)).toInt(),
            (SIDE / ratio.coerceIn(.5f, 1f)).toInt(), true)
        val detected = Tasks.await(faces.value.process(InputImage.fromBitmap(image, 0)), 4, TimeUnit.SECONDS)
        return if (detected.any { it.boundingBox.width() >= 40 && kotlin.math.abs(it.headEulerAngleY) < 45f })
            Verdict.Clear else Verdict.FaceMissing
    }

    /** Au plus une image en cours par flux. Les images en excès sont abandonnées avant le rendu. */
    inner class Filter(
        private val local: Boolean,
        private val output: VideoSink,
        private val onChange: (Verdict) -> Unit,
    ) : VideoSink {
        private val busy = AtomicBoolean()
        private val gate = FrameGate(local)
        @Volatile private var closed = false

        override fun onFrame(frame: VideoFrame) {
            if (closed || !busy.compareAndSet(false, true)) return
            frame.retain()
            try {
                worker.execute {
                    try {
                        if (closed) return@execute
                        val result = try {
                            inspect(frame, local && gate.status != Verdict.Clear)
                        } catch (_: Exception) {
                            Verdict.Unavailable
                        } catch (_: LinkageError) {
                            Verdict.Unavailable
                        }
                        deliver(result, frame)
                    } finally {
                        frame.release()
                        busy.set(false)
                    }
                }
            } catch (_: java.util.concurrent.RejectedExecutionException) {
                frame.release()
                busy.set(false)
            }
        }

        @Synchronized private fun deliver(result: Verdict, frame: VideoFrame) {
            if (closed) return
            val before = gate.status
            val accepted = gate.accept(result)
            if (gate.terminal) closed = true
            if (before != gate.status) onChange(gate.status)
            if (accepted) output.onFrame(frame)
        }

        @Synchronized fun stop() { closed = true }
    }

    fun close() {
        worker.execute {
            if (interpreter.isInitialized()) interpreter.value.close()
            if (faces.isInitialized()) faces.value.close()
            pixels.fill(0)
            rgb.clear()
            while (rgb.hasRemaining()) rgb.put(0)
        }
        worker.shutdown()
    }
}
