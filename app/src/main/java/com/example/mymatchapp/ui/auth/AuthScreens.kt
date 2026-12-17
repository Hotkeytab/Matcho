package com.example.mymatchapp.ui.auth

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
import com.example.mymatchapp.data.api.RegisterRequest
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
) {
    var screen by rememberSaveable { mutableStateOf(AuthScreen.Login) }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    SharedTransitionLayout(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = {
                (fadeIn(effects) + scaleIn(spatial, initialScale = 0.92f)) togetherWith
                    (fadeOut(effects) + scaleOut(spatial, targetScale = 1.04f))
            },
            label = "auth",
        ) { current ->
            CompositionLocalProvider(LocalSharedScopes provides SharedScopes(this@SharedTransitionLayout, this)) {
                when (current) {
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
) {
    val username = rememberTextFieldState()
    // Mot de passe : remember (pas rememberSaveable) pour ne jamais l'écrire dans l'état sauvegardé.
    val password = remember { TextFieldState() }
    val canSubmit = !action.busy && username.text.isNotBlank() && password.text.isNotEmpty()
    val submit = { if (canSubmit) onLogin(username.text.toString(), password.text.toString()) }

    AuthColumn(modifier) {
        MatchoMark(Modifier.sharedBrand("mark").staggeredEnter(0))
        MatchoWordmark(Modifier.sharedBrand("wordmark").staggeredEnter(1))
        Text(
            "Une rencontre vidéo, en un swipe.",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.staggeredEnter(2),
        )
        Spacer(Modifier.height(8.dp))
        GlassCard(Modifier.fillMaxWidth().staggeredEnter(3)) {
            Text("Content de te revoir", style = MaterialTheme.typography.headlineSmall)
            MatchoTextField(username, "Nom d'utilisateur", leadingIcon = Icons.Rounded.Person)
            MatchoPasswordField(
                password, "Mot de passe",
                leadingIcon = Icons.Rounded.Lock,
                imeAction = ImeAction.Go,
                onImeAction = submit,
            )
            MessageBanner(action.error, action.info)
            GradientButton(
                text = "Se connecter",
                onClick = submit,
                enabled = canSubmit,
                loading = action.busy,
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = onForgot, enabled = !action.busy, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text("Mot de passe oublié ?")
            }
        }
        TextButton(onClick = onGoToRegister, enabled = !action.busy, modifier = Modifier.staggeredEnter(4)) {
            Text("Nouveau sur Matcho ? ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Créer un compte", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

private enum class AuthScreen { Login, Register, Forgot }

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
            Text("Mot de passe oublié", style = MaterialTheme.typography.headlineSmall)
            Text(
                if (!codeSent) "Indique l'adresse e-mail de ton compte : nous y envoyons un code valable 10 minutes."
                else "Colle le code reçu par e-mail et choisis un nouveau mot de passe.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MatchoTextField(
                email, "Adresse e-mail",
                leadingIcon = Icons.Rounded.Email,
                keyboardType = KeyboardType.Email,
                imeAction = if (codeSent) ImeAction.Next else ImeAction.Send,
                onImeAction = { if (!codeSent && emailValid) onForgot(email.text.toString()) { codeSent = true } },
                readOnly = codeSent,
            )
            AnimatedVisibility(codeSent) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MatchoTextField(code, "Code reçu par e-mail", leadingIcon = Icons.Rounded.Key)
                    MatchoPasswordField(
                        password, "Nouveau mot de passe",
                        leadingIcon = Icons.Rounded.Lock,
                        imeAction = ImeAction.Next,
                        isError = password.text.isNotEmpty() && !passwordValid,
                        supportingText = "12 caractères minimum",
                    )
                    MatchoPasswordField(
                        repeat, "Confirmer le mot de passe",
                        leadingIcon = Icons.Rounded.Lock,
                        isError = repeat.text.isNotEmpty() && !matches,
                        supportingText = if (repeat.text.isNotEmpty() && !matches) "Les mots de passe diffèrent" else null,
                    )
                }
            }
            MessageBanner(action.error, action.info)
            if (!codeSent) {
                GradientButton(
                    text = "Recevoir un code",
                    onClick = { onForgot(email.text.toString()) { codeSent = true } },
                    enabled = emailValid && !action.busy,
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                GradientButton(
                    text = "Changer le mot de passe",
                    onClick = { onReset(email.text.toString(), code.text.toString(), password.text.toString()) },
                    enabled = code.text.isNotBlank() && passwordValid && matches && !action.busy,
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    onClick = { onForgot(email.text.toString()) {} },
                    enabled = !action.busy,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) { Text("Renvoyer un code") }
            }
        }
        TextButton(onClick = onExit, enabled = !action.busy, modifier = Modifier.staggeredEnter(2)) {
            Text("Retour à la connexion")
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
