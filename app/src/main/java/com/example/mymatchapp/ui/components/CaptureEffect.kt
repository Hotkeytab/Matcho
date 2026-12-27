package com.example.mymatchapp.ui.components

import android.app.Activity
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleResumeEffect

/** Android signale uniquement l’événement. Aucune lecture des photos du téléphone. */
@Composable
internal fun CaptureEffect(enabled: Boolean, onCapture: () -> Unit) {
    if (enabled && Build.VERSION.SDK_INT >= 34) {
        LocalActivity.current?.let { ObserveCaptures(it, onCapture) }
    }
}

@RequiresApi(34)
@Composable
private fun ObserveCaptures(activity: Activity, onCapture: () -> Unit) {
    val latest by rememberUpdatedState(onCapture)
    LifecycleResumeEffect(activity) {
        var active = true
        val listener = Activity.ScreenCaptureCallback { if (active) latest() }
        try {
            activity.registerScreenCaptureCallback(activity.mainExecutor, listener)
        } catch (_: SecurityException) {
            active = false
        }
        onPauseOrDispose {
            if (active) {
                active = false
                runCatching { activity.unregisterScreenCaptureCallback(listener) }
            }
        }
    }
}
