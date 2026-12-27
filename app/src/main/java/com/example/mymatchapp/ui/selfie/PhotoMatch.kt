package com.example.mymatchapp.ui.selfie

import android.content.Context
import android.graphics.*
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.*
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
import java.util.concurrent.TimeUnit
import kotlin.math.*
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

internal class PhotoProblem(val explanation: String) : Exception()

/** Mesure locale expérimentale. Le seuil devra être calibré sur des paires consenties. */
internal fun similar(a: FloatArray, b: FloatArray): Boolean {
    if (a.size != 256 || b.size != 256) return false
    var dot = 0.0
    var aa = 0.0
    var bb = 0.0
    for (i in a.indices) {
        val x = a[i].toDouble()
        val y = b[i].toDouble()
        dot += x * y
        aa += x * x
        bb += y * y
    }
    val score = dot / sqrt(aa * bb)
    return score.isFinite() && score >= 0.45
}

internal class LivePortrait(val pixels: ByteArray, val w: Int, val h: Int, val rotation: Int) {
    // Transformer le NV21 dans le même sens que la détection, sans miroir ni fichier JPEG.
    fun bitmap(): Bitmap {
        val colors = IntArray(w * h)
        try {
            for (i in colors.indices) {
                val uv = w * h + (i / w / 2) * w + (i % w and -2)
                val y = ((pixels[i].toInt() and 255) - 16).coerceAtLeast(0) * 298
                val v = (pixels[uv].toInt() and 255) - 128
                val u = (pixels[uv + 1].toInt() and 255) - 128
                colors[i] = Color.rgb(((y + 409*v + 128) shr 8).coerceIn(0,255),
                    ((y - 100*u - 208*v + 128) shr 8).coerceIn(0,255),
                    ((y + 516*u + 128) shr 8).coerceIn(0,255))
            }
            val raw = Bitmap.createBitmap(colors, w, h, Bitmap.Config.ARGB_8888)
            if (rotation == 0) return raw
            return try {
                Bitmap.createBitmap(raw, 0, 0, w, h, Matrix().apply { setRotate(rotation.toFloat()) }, true)
            } finally { raw.recycle() }
        } finally {
            colors.fill(0)
            pixels.fill(0)
        }
    }
}

/** Utiliser hors du thread UI, pour une seule tentative. */
internal class PhotoMatch(context: Context) : Closeable {
    private val interpreter = context.assets.openFd("intel0095_float32.tflite").use { asset ->
        FileInputStream(asset.fileDescriptor).channel.use {
            val model = it.map(FileChannel.MapMode.READ_ONLY, asset.startOffset, asset.declaredLength)
            Interpreter(model, Interpreter.Options().setNumThreads(2))
        }
    }
    private val detector = lazy {
        FaceDetection.getClient(FaceDetectorOptions.Builder()
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE).build())
    }
    private var reference: FloatArray? = null

    fun prepare(bytes: ByteArray) {
        try {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            while (max(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 1600)
                options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
            options.inJustDecodeBounds = false
            val photo = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
                ?: throw PhotoProblem(AppText.get(R.string.photo_unreadable_pick_other))
            reference = extract(photo, AppText.get(R.string.photo_target_profile))
        } finally { bytes.fill(0) }
    }

    fun matches(portrait: LivePortrait): Boolean {
        val live = extract(portrait.bitmap(), AppText.get(R.string.photo_target_selfie))
        return try { similar(checkNotNull(reference), live) } finally { live.fill(0f) }
    }

    private fun extract(source: Bitmap, label: String): FloatArray {
        try {
            val faces = Tasks.await(detector.value.process(InputImage.fromBitmap(source, 0)), 6, TimeUnit.SECONDS)
            val face = faces.singleOrNull()
                ?: throw PhotoProblem(AppText.get(R.string.photo_one_face, label))
            if (face.boundingBox.width() < 110 || abs(face.headEulerAngleY) > 19 ||
                abs(face.headEulerAngleX) > 18 || abs(face.headEulerAngleZ) > 25)
                throw PhotoProblem(AppText.get(R.string.photo_big_face, label))
            val aligned = align(source, face)
            return try { encode(aligned) } finally { aligned.recycle() }
        } finally { source.recycle() }
    }

    // Ajustement de similitude sur les yeux, le nez et la bouche du gabarit Intel 0095.
    private fun align(source: Bitmap, face: Face): Bitmap {
        fun landmark(type: Int) = face.getLandmark(type)?.position
            ?: throw PhotoProblem(AppText.get(R.string.photo_clear_features))
        val eyes = listOf(landmark(FaceLandmark.LEFT_EYE), landmark(FaceLandmark.RIGHT_EYE)).sortedBy { it.x }
        val l = landmark(FaceLandmark.MOUTH_LEFT)
        val r = landmark(FaceLandmark.MOUTH_RIGHT)
        val src = eyes + landmark(FaceLandmark.NOSE_BASE) + PointF((l.x+r.x)/2, (l.y+r.y)/2)
        val dst = listOf(PointF(38.2946f,51.6963f), PointF(73.5318f,51.5014f),
            PointF(56.0252f,71.7366f), PointF(56.1396f,92.2848f))
        fun center(points: List<PointF>) = PointF(points.sumOf { it.x.toDouble() }.toFloat()/4,
            points.sumOf { it.y.toDouble() }.toFloat()/4)
        val p = center(src)
        val q = center(dst)
        var a = 0f
        var b = 0f
        var norm = 0f
        for (i in src.indices) {
            val x = src[i].x - p.x
            val y = src[i].y - p.y
            val u = dst[i].x - q.x
            val v = dst[i].y - q.y
            norm += x*x + y*y
            a += x*u + y*v
            b += x*v - y*u
        }
        require(norm > 1f)
        a /= norm
        b /= norm
        val sx = 128f/96
        val sy = 128f/112
        val matrix = Matrix().apply {
            setValues(floatArrayOf(sx*a, -sx*b, sx*(q.x-a*p.x+b*p.y-8),
                sy*b, sy*a, sy*(q.y-b*p.x-a*p.y), 0f,0f,1f))
        }
        return Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
    }

    internal fun encode(crop: Bitmap): FloatArray {
        val input = interpreter.getInputTensor(0)
        val output = interpreter.getOutputTensor(0)
        check(input.shape().contentEquals(intArrayOf(1,128,128,3)) && output.numElements() == 256)
        check(input.dataType() == DataType.FLOAT32 && output.dataType() == DataType.FLOAT32)
        val buffer = ByteBuffer.allocateDirect(input.numBytes()).order(ByteOrder.nativeOrder())
        val result = ByteBuffer.allocateDirect(output.numBytes()).order(ByteOrder.nativeOrder())
        val pixels = IntArray(128*128)
        try {
            crop.getPixels(pixels, 0, 128, 0, 0, 128, 128)
            for (color in pixels) {
                buffer.putFloat(Color.red(color)/127.5f - 1f)
                buffer.putFloat(Color.green(color)/127.5f - 1f)
                buffer.putFloat(Color.blue(color)/127.5f - 1f)
            }
            buffer.rewind()
            interpreter.run(buffer, result)
            result.rewind()
            return FloatArray(256) { result.float }
        } finally {
            pixels.fill(0)
            buffer.clear()
            while (buffer.hasRemaining()) buffer.putFloat(0f)
            result.clear()
            while (result.hasRemaining()) result.putFloat(0f)
        }
    }

    override fun close() {
        reference?.fill(0f)
        if (detector.isInitialized()) detector.value.close()
        interpreter.close()
    }
}
