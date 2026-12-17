package com.example.mymatchapp

import android.content.Intent
import android.os.Bundle
import com.example.mymatchapp.data.social.AlertNotifier
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.mymatchapp.ui.auth.AuthFlow
import com.example.mymatchapp.ui.auth.AuthViewModel
import com.example.mymatchapp.ui.auth.SessionState
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.LocalPrivateImages
import com.example.mymatchapp.ui.shell.MainShell
import com.example.mymatchapp.ui.theme.MyMatchappTheme

class MainActivity : ComponentActivity() {
    private val vm: AuthViewModel by lazy {
        androidx.lifecycle.ViewModelProvider(this, AuthViewModel.Factory)[AuthViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // L'écran de démarrage reste affiché tant que la session n'est pas résolue (jetons + /api/me).
        installSplashScreen().setKeepOnScreenCondition { vm.state.value is SessionState.Loading }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleAlertIntent(intent)
        setContent {
            MyMatchappTheme {
                CompositionLocalProvider(LocalPrivateImages provides (application as MatchoApplication).images) {
                    MatchoApp(vm)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleAlertIntent(intent)
    }

    /** Alerte touchée : ouvrir la conversation concernée (prise en charge par MainShell). */
    private fun handleAlertIntent(intent: Intent?) {
        val peer = intent?.getLongExtra(AlertNotifier.EXTRA_OPEN_CHAT, -1L) ?: -1L
        if (peer > 0) {
            (application as MatchoApplication).social.requestOpen(peer)
            intent?.removeExtra(AlertNotifier.EXTRA_OPEN_CHAT)
        }
    }

    // Présence : active seulement quand l'application est visible.
    override fun onStart() {
        super.onStart()
        (application as MatchoApplication).social.setForeground(true)
    }

    override fun onStop() {
        (application as MatchoApplication).social.setForeground(false)
        super.onStop()
    }
}

/** Racine : fond aurore plein écran (sous les barres système) et contenu dans la zone sûre. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MatchoApp(vm: AuthViewModel = viewModel(factory = AuthViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val action by vm.action.collectAsStateWithLifecycle()
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.slowEffectsSpec<Float>()

    val signedIn = state as? SessionState.SignedIn
    val screen: Any = state::class

    Box(Modifier.fillMaxSize()) {
        AuroraBackground(intensity = if (signedIn != null) 0.7f else 1f)
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                (fadeIn(effects) + scaleIn(spatial, initialScale = 0.9f)) togetherWith
                    (fadeOut(effects) + scaleOut(spatial, targetScale = 1.1f))
            },
            modifier = Modifier.fillMaxSize(),
            label = "screen",
        ) { _ ->
            val safe = Modifier.fillMaxSize().safeDrawingPadding()
            when (val s = state) {
                SessionState.Loading -> Box(safe, contentAlignment = Alignment.Center) {
                    LoadingIndicator(Modifier.padding(24.dp))
                }

                SessionState.SignedOut -> AuthFlow(
                    action = action,
                    onLogin = vm::login,
                    onRegister = vm::register,
                    onForgot = vm::forgotPassword,
                    onReset = vm::resetPassword,
                    onClearMessages = vm::clearMessages,
                    modifier = safe,
                )

                is SessionState.Offline -> Box(safe) {
                    OfflineScreen(s.message, onRetry = vm::loadMe, onLogout = vm::logout)
                }

                // L'application connectée gère elle-même les marges système (vidéo bord à bord).
                is SessionState.SignedIn -> MainShell(
                    me = s.me,
                    action = action,
                    onSendCode = vm::sendEmailCode,
                    onConfirmCode = vm::confirmEmail,
                    onRefreshMe = vm::loadMe,
                    onLogout = vm::logout,
                )
            }
        }
    }
}

@Composable
private fun OfflineScreen(message: String, onRetry: () -> Unit, onLogout: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        GlassCard(Modifier.fillMaxWidth()) {
            Column(
                Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Connexion perdue", style = MaterialTheme.typography.headlineSmall)
                Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GradientButton("Réessayer", onRetry, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh)
                TextButton(onClick = onLogout) { Text("Se déconnecter") }
            }
        }
    }
}
