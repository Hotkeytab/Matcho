package com.example.mymatchapp

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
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
import com.example.mymatchapp.ui.auth.AdultGate
import com.example.mymatchapp.ui.auth.AuthFlow
import com.example.mymatchapp.ui.auth.isAdult
import com.example.mymatchapp.ui.auth.AuthViewModel
import com.example.mymatchapp.ui.auth.SessionState
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.LocalPrivateImages
import com.example.mymatchapp.ui.shell.MainShell
import com.example.mymatchapp.ui.tutorial.TutorialScreen
import com.example.mymatchapp.ui.tutorial.rememberTutorialCompletion
import com.example.mymatchapp.ui.theme.MyMatchappTheme

class MainActivity : ComponentActivity() {
    private val vm: AuthViewModel by lazy {
        androidx.lifecycle.ViewModelProvider(this, AuthViewModel.Factory)[AuthViewModel::class.java]
    }

    // Langue choisie dans l'appli sur Android 7 à 12 (Android 13+ : gérée par le système).
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(com.example.mymatchapp.ui.i18n.AppLanguage.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // L'écran de démarrage reste affiché tant que la session n'est pas résolue (jetons + /api/me)
        // et que le moteur 3D du compagnon n'a pas compilé ses shaders (8 s au plus).
        installSplashScreen().setKeepOnScreenCondition {
            vm.state.value is SessionState.Loading || !com.example.mymatchapp.ui.astral.Stage.settled
        }
        super.onCreate(savedInstanceState)
        // Démarre le moteur 3D du compagnon derrière l'écran de démarrage : son premier travail
        // GPU (compilation des shaders) a lieu avant que l'interface soit utilisable.
        com.example.mymatchapp.ui.astral.Stage.prepare(this)
        // Barre système transparente même en navigation à trois boutons : le fond continue jusqu'en bas
        // et la barre Matcho flotte au-dessus, sans bande blanche.
        enableEdgeToEdge(navigationBarStyle = androidx.activity.SystemBarStyle.auto(
            android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT))
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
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
        setIntent(intent)
        handleAlertIntent(intent)
    }

    /** Alerte touchée : ouvrir la conversation concernée (prise en charge par MainShell). */
    private fun handleAlertIntent(intent: Intent?) {
        val hub = (application as MatchoApplication).social
        AlertNotifier.consume(this, intent, hub.myId)?.let(hub::requestOpen)
    }

    // Présence : active seulement quand l'application est visible.
    override fun onStart() {
        super.onStart()
        (application as MatchoApplication).apply {
            social.setForeground(true)
            outbox.wake()
        }
    }

    override fun onStop() {
        (application as MatchoApplication).social.setForeground(false)
        super.onStop()
    }
}

/** Racine : fond aurore plein écran (sous les barres système) et contenu dans la zone sûre. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
// Le contenu suit l'état complet (state), la cible ne sert qu'à déclencher la transition par type d'écran.
@Suppress("UnusedContentLambdaTargetStateParameter")
@Composable
fun MatchoApp(vm: AuthViewModel = viewModel(factory = AuthViewModel.Factory)) {
    val state by vm.state.collectAsStateWithLifecycle()
    val action by vm.action.collectAsStateWithLifecycle()
    val google by vm.google.collectAsStateWithLifecycle()
    val returning = com.example.mymatchapp.ui.auth.rememberReturning(state is SessionState.SignedIn)
    val spatial = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.slowEffectsSpec<Float>()

    val signedIn = state as? SessionState.SignedIn
    val screen: Any = state::class
    val finishTutorial = rememberTutorialCompletion()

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

                SessionState.SignedOut -> if (finishTutorial != null) {
                    TutorialScreen(finishTutorial, safe)
                } else AuthFlow(
                    action = action,
                    onLogin = vm::login,
                    onRegister = vm::register,
                    onForgot = vm::forgotPassword,
                    onReset = vm::resetPassword,
                    onClearMessages = vm::clearMessages,
                    modifier = safe,
                    google = google,
                    onGoogleToken = vm::google,
                    onGoogleError = vm::googleFailed,
                    onGoogleSignup = vm::googleSignup,
                    onGoogleCancel = vm::cancelGoogle,
                    returning = returning,
                )

                is SessionState.Offline -> Box(safe) {
                    OfflineScreen(s.message, onRetry = vm::loadMe, onLogout = vm::logout)
                }

                // L'application connectée gère elle-même les marges système (vidéo bord à bord).
                // Réservé aux 18 ans et plus : sans majorité déclarée, ni onglets ni social (refusés par le serveur).
                is SessionState.SignedIn -> if (!s.me.isAdult()) AdultGate(
                    me = s.me,
                    action = action,
                    onRefreshMe = vm::loadMe,
                    onDelete = vm::deleteAccount,
                    onLogout = vm::logout,
                ) else MainShell(
                    me = s.me,
                    finishTutorial = finishTutorial,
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
                Text(stringResource(R.string.offline_title), style = MaterialTheme.typography.headlineSmall)
                Text(message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                GradientButton(stringResource(R.string.action_retry), onRetry, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh)
                TextButton(onClick = onLogout) { Text(stringResource(R.string.action_logout)) }
            }
        }
    }
}
