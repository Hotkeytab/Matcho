package com.example.mymatchapp.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * Prépare une photo choisie dans le sélecteur système : côté long limité à 1600 px (comme le serveur),
 * réencodage JPEG adaptatif (300 ko maximum), ce qui supprime les métadonnées EXIF (GPS compris).
 */
object PhotoCompressor {
    private const val MAX_SIDE = 1600

    suspend fun jpeg(context: Context, uri: Uri): ByteArray? = withContext(Dispatchers.Default) {
        runCatching { decode(context, uri) }.getOrNull()?.let { bitmap ->
            val out = ByteArrayOutputStream()
            var image = bitmap
            for (quality in listOf(85, 76, 68, 68, 68, 68, 68)) {
                out.reset()
                if (!image.compress(Bitmap.CompressFormat.JPEG, quality, out)) return@withContext null
                if (out.size() <= 300_000) return@withContext out.toByteArray()
                if (quality == 68) image = Bitmap.createScaledBitmap(image,
                    (image.width * 3 / 4).coerceAtLeast(1), (image.height * 3 / 4).coerceAtLeast(1), true)
            }
            null
        }
    }

    private fun decode(context: Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder applique l'orientation EXIF.
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val side = maxOf(info.size.width, info.size.height)
                if (side > MAX_SIDE) {
                    val ratio = MAX_SIDE.toFloat() / side
                    decoder.setTargetSize((info.size.width * ratio).toInt(), (info.size.height * ratio).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_SIDE) sample *= 2
        return resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}
