package com.example.mymatchapp.ui.components

import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.util.WeakHashMap

/**
 * Écran protégé (discussions, photos) : FLAG_SECURE sur la fenêtre de l'activité tant qu'il est affiché.
 * Captures et enregistrements d'écran donnent une image noire, l'aperçu des applis récentes est masqué
 * (comme les applis de streaming). Les boîtes de dialogue et menus ouverts par-dessus héritent du drapeau.
 * Une photo de l'écran prise avec un autre appareil reste possible.
 */
@Composable
fun SecureWindow(enabled: Boolean = true) {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window, enabled) {
        if (enabled) SecureWindows.acquire(window)
        onDispose { if (enabled) SecureWindows.release(window) }
    }
}

/** Compteur par fenêtre : deux écrans protégés affichés ensemble (transition) ne lèvent pas le drapeau trop tôt. */
internal object SecureWindows {
    private val counts = WeakHashMap<Window, Int>()

    fun acquire(window: Window) {
        val n = (counts[window] ?: 0) + 1
        counts[window] = n
        if (n == 1) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    fun release(window: Window) {
        val n = (counts[window] ?: return) - 1
        if (n <= 0) {
            counts.remove(window)
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            counts[window] = n
        }
    }
}
