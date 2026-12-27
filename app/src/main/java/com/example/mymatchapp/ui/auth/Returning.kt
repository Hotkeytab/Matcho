package com.example.mymatchapp.ui.auth

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit

/**
 * Vrai si quelqu'un s'est déjà connecté sur ce téléphone (titre « Content de te revoir » au lieu de
 * « Bienvenue sur Winek »). Simple indicateur local, jamais envoyé au serveur ; une réinstallation
 * le remet à zéro.
 */
@Composable
internal fun rememberReturning(signedIn: Boolean): Boolean {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("matcho_auth_ui", Context.MODE_PRIVATE) }
    var returning by remember(prefs) { mutableStateOf(prefs.getBoolean(KEY, false)) }
    LaunchedEffect(signedIn) {
        if (signedIn && !returning) {
            prefs.edit { putBoolean(KEY, true) }
            returning = true
        }
    }
    return returning
}

private const val KEY = "signed_in_before"
