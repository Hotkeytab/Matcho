package com.example.mymatchapp.ui.auth

import com.example.mymatchapp.ui.i18n.LanguagePicker
import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.GoogleSignup
import com.example.mymatchapp.data.api.RegisterRequest
import com.example.mymatchapp.data.auth.GoogleSignIn
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoMark
import com.example.mymatchapp.ui.components.MatchoPasswordField
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MatchoWordmark
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MyMatchappTheme

// --- Transitions partagées entre connexion et inscription ------------------------------------

@OptIn(ExperimentalSharedTransitionApi::class)
private class SharedScopes(val shared: SharedTransitionScope, val visibility: AnimatedVisibilityScope)

@OptIn(ExperimentalSharedTransitionApi::class)
private val LocalSharedScopes = staticCompositionLocalOf<SharedScopes?> { null }

/** Le logo « vole » d'un écran à l'autre (élément partagé). Sans portée (preview), modificateur neutre. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Modifier.sharedBrand(key: String): Modifier {
    val scopes = LocalSharedScopes.current ?: return this
    return with(scopes.shared) {
        this@sharedBrand.sharedElement(rememberSharedContentState(key), animatedVisibilityScope = scopes.visibility)
    }
}

/** Parcours non connecté : connexion ⇄ inscription, avec logo partagé et transitions expressives. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AuthFlow(
    action: ActionState,
    onLogin: (String, String) -> Unit,
    onRegister: (RegisterRequest) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
    onForgot: (email: String, onSent: () -> Unit) -> Unit = { _, _ -> },
    onReset: (email: String, code: String, password: String, onDone: () -> Unit) -> Unit = { _, _, _, _ -> },
    /** Nouveau membre Google en cours d'inscription, sinon null. */
    google: GooglePending? = null,
    onGoogleToken: (String) -> Unit = {},
    onGoogleError: (String) -> Unit = {},
    onGoogleSignup: (GoogleSignup) -> Unit = {},
    onGoogleCancel: () -> Unit = {},
    /** Déjà connecté au moins une fois sur ce téléphone : « Content de te revoir ». */
    returning: Boolean = true,
) {
    var screen by rememberSaveable { mutableStateOf(AuthScreen.Login) }
    // Dernier profil Google demandé, gardé pendant l'animation de sortie.
    var lastGoogle by remember { mutableStateOf(google) }
    if (google != null) lastGoogle = google
    val (launchGoogle, googleOpening) = rememberGoogleLauncher(onGoogleToken, onGoogleError)
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    SharedTransitionLayout(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = if (google != null) AuthScreen.Google else screen,
            transitionSpec = {
                (fadeIn(effects) + scaleIn(spatial, initialScale = 0.92f)) togetherWith
                    (fadeOut(effects) + scaleOut(spatial, targetScale = 1.04f))
            },
            label = "auth",
        ) { current ->
            CompositionLocalProvider(LocalSharedScopes provides SharedScopes(this@SharedTransitionLayout, this)) {
                when (current) {
                    AuthScreen.Google -> lastGoogle?.let { pending ->
                        GoogleProfileScreen(
                            needed = pending.needed,
                            action = action,
                            onCreate = onGoogleSignup,
                            onCancel = onGoogleCancel,
                        )
                    }
                    AuthScreen.Register -> RegisterWizard(
                        action = action,
                        onRegister = onRegister,
                        onExit = { screen = AuthScreen.Login; onClearMessages() },
                    )
                    AuthScreen.Forgot -> ForgotPasswordScreen(
                        action = action,
                        onForgot = onForgot,
                        onReset = { email, code, password -> onReset(email, code, password) { screen = AuthScreen.Login } },
                        onExit = { screen = AuthScreen.Login; onClearMessages() },
                    )
                    AuthScreen.Login -> LoginScreen(
                        action = action,
                        onLogin = onLogin,
                        onGoToRegister = { screen = AuthScreen.Register; onClearMessages() },
                        onForgot = { screen = AuthScreen.Forgot; onClearMessages() },
                        onGoogle = if (GoogleSignIn.available) launchGoogle else null,
                        googleOpening = googleOpening,
                        returning = returning,
                    )
                }
            }
        }
    }
}

// --- Connexion ------------------------------------------------------------------------------

@Composable
fun LoginScreen(
    action: ActionState,
    onLogin: (username: String, password: String) -> Unit,
    onGoToRegister: () -> Unit,
    modifier: Modifier = Modifier,
    onForgot: () -> Unit = {},
    /** Null tant que Google n'est pas configuré : le bouton est alors masqué. */
    onGoogle: (() -> Unit)? = null,
    googleOpening: Boolean = false,
    returning: Boolean = true,
) {
    val username = rememberTextFieldState()
    // Mot de passe : remember (pas rememberSaveable) pour ne jamais l'écrire dans l'état sauvegardé.
    val password = remember { TextFieldState() }
    val canSubmit = !action.busy && username.text.isNotBlank() && password.text.isNotEmpty()
    val submit = { if (canSubmit) onLogin(username.text.toString(), password.text.toString()) }

    AuthColumn(modifier) {
        // Langue en haut, côté fin de ligne (à gauche en arabe) : visible dès l'ouverture.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { LanguagePicker() }
        MatchoMark(Modifier.sharedBrand("mark").staggeredEnter(0))
        MatchoWordmark(Modifier.sharedBrand("wordmark").staggeredEnter(1))
        Text(
            stringResource(R.string.login_tagline),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.staggeredEnter(2),
        )
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth().staggeredEnter(3)) {
            Text(if (returning) stringResource(R.string.login_title_returning) else stringResource(R.string.login_title_new), style = MaterialTheme.typography.headlineSmall)
            if (onGoogle != null) {
                // Premier choix : Google (connexion ou création de compte en un geste).
                GoogleButton(onGoogle, enabled = !action.busy, loading = googleOpening, modifier = Modifier.fillMaxWidth())
                OrDivider()
            }
            MatchoTextField(username, stringResource(R.string.login_username), leadingIcon = Icons.Rounded.Person)
            MatchoPasswordField(
                password, stringResource(R.string.login_password),
                leadingIcon = Icons.Rounded.Lock,
                imeAction = ImeAction.Go,
                onImeAction = submit,
            )
            MessageBanner(action.error, action.info)
            GradientButton(
                text = stringResource(R.string.login_submit),
                onClick = submit,
                enabled = canSubmit,
                loading = action.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onForgot, enabled = !action.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(stringResource(R.string.login_forgot))
            }
        }
        TextButton(onClick = onGoToRegister, enabled = !action.busy, modifier = Modifier.staggeredEnter(4)) {
            Text(stringResource(R.string.login_new_here), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(stringResource(R.string.login_create_account), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private enum class AuthScreen { Login, Register, Forgot, Google }

// --- Mot de passe oublié ------------------------------------------------------------------------

/** Étape 1 : adresse e-mail. Étape 2 : code reçu (collé) et nouveau mot de passe. */
@Composable
fun ForgotPasswordScreen(
    action: ActionState,
    onForgot: (email: String, onSent: () -> Unit) -> Unit,
    onReset: (email: String, code: String, password: String) -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val email = rememberTextFieldState()
    val code = rememberTextFieldState()
    // Secrets : jamais dans l'état sauvegardé.
    val password = remember { TextFieldState() }
    val repeat = remember { TextFieldState() }
    var codeSent by rememberSaveable { mutableStateOf(false) }
    val emailValid = EMAIL.matches(email.text.trim())
    val passwordValid = password.text.length >= 12 && password.text.toString().toByteArray(Charsets.UTF_8).size <= 72
    val matches = password.text.toString() == repeat.text.toString()

    BackHandler(onBack = onExit)
    AuthColumn(modifier) {
        SmallBrandHeader(Modifier.staggeredEnter(0))
        GlassCard(Modifier.fillMaxWidth().staggeredEnter(1)) {
            Text(stringResource(R.string.forgot_title), style = MaterialTheme.typography.headlineSmall)
            Text(
                if (!codeSent) stringResource(R.string.forgot_intro_email)
                else stringResource(R.string.forgot_intro_code),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MatchoTextField(
                email, stringResource(R.string.forgot_email),
                leadingIcon = Icons.Rounded.Email,
                keyboardType = KeyboardType.Email,
                imeAction = if (codeSent) ImeAction.Next else ImeAction.Send,
                onImeAction = { if (!codeSent && emailValid) onForgot(email.text.toString()) { codeSent = true } },
                readOnly = codeSent,
            )
            AnimatedVisibility(codeSent) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MatchoTextField(code, stringResource(R.string.forgot_code), leadingIcon = Icons.Rounded.Key)
                    MatchoPasswordField(
                        password, stringResource(R.string.forgot_new_password),
                        leadingIcon = Icons.Rounded.Lock,
                        imeAction = ImeAction.Next,
                        isError = password.text.isNotEmpty() && !passwordValid,
                        supportingText = stringResource(R.string.register_password_min),
                    )
                    MatchoPasswordField(
                        repeat, stringResource(R.string.forgot_confirm_password),
                        leadingIcon = Icons.Rounded.Lock,
                        isError = repeat.text.isNotEmpty() && !matches,
                        supportingText = if (repeat.text.isNotEmpty() && !matches) stringResource(R.string.forgot_passwords_differ) else null,
                    )
                }
            }
            MessageBanner(action.error, action.info)
            if (!codeSent) {
                GradientButton(
                    text = stringResource(R.string.forgot_send_code),
                    onClick = { onForgot(email.text.toString()) { codeSent = true } },
                    enabled = emailValid && !action.busy,
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                GradientButton(
                    text = stringResource(R.string.forgot_change_password),
                    onClick = { onReset(email.text.toString(), code.text.toString(), password.text.toString()) },
                    enabled = code.text.isNotBlank() && passwordValid && matches && !action.busy,
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { onForgot(email.text.toString()) {} },
                    enabled = !action.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text(stringResource(R.string.forgot_resend)) }
            }
        }
        TextButton(onClick = onExit, enabled = !action.busy, modifier = Modifier.staggeredEnter(2)) {
            Text(stringResource(R.string.forgot_back_to_login))
        }
    }
}

private val EMAIL = Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")

/** Colonne centrée, défilable, limitée en largeur (tablettes) et poussée par le clavier. */
@Composable
internal fun AuthColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) { content() }
    }
}

@Composable
internal fun SmallBrandHeader(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        MatchoMark(Modifier.sharedBrand("mark"), size = 56.dp)
        MatchoWordmark(Modifier.sharedBrand("wordmark"), style = MaterialTheme.typography.displaySmall)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun LoginPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            LoginScreen(ActionState(error = "Identifiant, mot de passe ou code incorrect."), { _, _ -> }, {})
        }
    }
}
