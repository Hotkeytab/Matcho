package com.example.mymatchapp.ui.components

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Animatable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * GIF animé (API 28+ via [AnimatedImageDrawable], première image fixe en dessous).
 * Octets locaux ([localBytes], envoi en cours) ou privés ([path], JWT requis, gardés en mémoire).
 * Si [matchAspect], la taille suit les proportions du GIF (bornées entre 1:2 et 2:1).
 */
@Composable
fun AnimatedGif(
    path: String?,
    localBytes: ByteArray?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    matchAspect: Boolean = false,
    placeholder: @Composable () -> Unit = {},
) {
    val images = LocalPrivateImages.current
    val resources = LocalResources.current
    val drawable by produceState<Drawable?>(null, path, localBytes) {
        val bytes = localBytes ?: path?.let { images?.cachedBytes(it) ?: images?.bytes(it) }
        value = bytes?.let { decodeGif(it, resources) }
    }
    val ratio = drawable?.let { d ->
        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) (d.intrinsicWidth.toFloat() / d.intrinsicHeight).coerceIn(0.5f, 2f) else null
    } ?: 1f
    val sized = if (matchAspect) modifier.aspectRatio(ratio) else modifier
    Crossfade(drawable, sized, label = "gif") { d ->
        if (d != null) {
            GifCanvas(d, contentScale, Modifier.fillMaxSize().semantics { contentDescription?.let { this.contentDescription = it } })
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { placeholder() }
        }
    }
}

@Composable
private fun GifCanvas(drawable: Drawable, contentScale: ContentScale, modifier: Modifier) {
    // Rendu logiciel : chaque nouvelle image invalide le Canvas. En rendu matériel, l'animation tourne sur le RenderThread.
    val frame = remember(drawable) { mutableIntStateOf(0) }
    val callback = remember(drawable) {
        val handler = Handler(Looper.getMainLooper())
        object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) { frame.intValue++ }
            override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
                handler.postAtTime(what, `when`.coerceAtLeast(SystemClock.uptimeMillis()))
            }
            override fun unscheduleDrawable(who: Drawable, what: Runnable) = handler.removeCallbacks(what)
        }
    }
    DisposableEffect(drawable) {
        drawable.callback = callback // référence faible côté Drawable : gardée par remember
        if (Build.VERSION.SDK_INT >= 28 && drawable is AnimatedImageDrawable) drawable.repeatCount = AnimatedImageDrawable.REPEAT_INFINITE
        (drawable as? Animatable)?.start()
        onDispose {
            (drawable as? Animatable)?.stop()
            drawable.callback = null
        }
    }
    Canvas(modifier) {
        frame.intValue // relit l'état : redessin à chaque image
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: size.width.toInt()
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: size.height.toInt()
        val sx = size.width / w
        val sy = size.height / h
        val scale = if (contentScale == ContentScale.Fit) minOf(sx, sy) else maxOf(sx, sy)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.clipRect(0f, 0f, size.width, size.height)
            native.translate((size.width - w * scale) / 2f, (size.height - h * scale) / 2f)
            native.scale(scale, scale)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(native)
            native.restore()
        }
    }
}

private suspend fun decodeGif(bytes: ByteArray, resources: Resources): Drawable? = withContext(Dispatchers.Default) {
    runCatching {
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeDrawable(ImageDecoder.createSource(ByteBuffer.wrap(bytes)))
        } else {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { BitmapDrawable(resources, it) }
        }
    }.getOrNull()
}
