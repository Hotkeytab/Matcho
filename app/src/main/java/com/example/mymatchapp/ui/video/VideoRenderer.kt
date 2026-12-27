package com.example.mymatchapp.ui.video

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.mymatchapp.data.video.RemoteFeed
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Affiche une piste vidéo WebRTC dans un SurfaceViewRenderer (rendu GPU, remplissage plein cadre).
 * [overlay] : vignette posée au-dessus d'une autre surface vidéo (ordre Z média).
 */
@Composable
fun VideoRenderer(
    track: VideoTrack?,
    eglContext: EglBase.Context,
    modifier: Modifier = Modifier,
    mirror: Boolean = false,
    overlay: Boolean = false,
    feed: RemoteFeed? = null,
) {
    var renderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setZOrderMediaOverlay(overlay)
                renderer = this
            }
        },
        update = { it.setMirror(mirror) },
        onRelease = {
            renderer = null
            it.release()
        },
    )

    DisposableEffect(track, renderer, feed) {
        val view = renderer
        if (view != null) feed?.attach(view)
        if (track != null && view != null) runCatching { track.addSink(view) }
        onDispose {
            if (view != null) feed?.detach(view)
            if (track != null && view != null) runCatching { track.removeSink(view) }
            view?.clearImage()
        }
    }
}
