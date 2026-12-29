package com.example.mymatchapp.ui.auth

import androidx.compose.ui.res.stringResource
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.R
import com.example.mymatchapp.data.api.GoogleProfileNeeded
import com.example.mymatchapp.data.api.GoogleSignup
import com.example.mymatchapp.data.auth.GoogleSignIn
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Lance la fenêtre Google et transmet le jeton. Annulation silencieuse, échec affiché dans la bannière.
 * Renvoie l'action du bouton et l'état « fenêtre ouverte ».
 */
@Composable
internal fun rememberGoogleLauncher(onToken: (String) -> Unit, onError: (String) -> Unit): Pair<() -> Unit, Boolean> {
    val context = LocalActivity.current ?: LocalContext.current
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    val launch: () -> Unit = {
        if (!opening) {
            opening = true
            scope.launch {
                when (val result = GoogleSignIn.request(context)) {
                    is GoogleSignIn.Result.Token -> onToken(result.idToken)
                    is GoogleSignIn.Result.Failed -> onError(result.message)
                    GoogleSignIn.Result.Cancelled -> Unit
                }
                opening = false
            }
        }
    }
    return launch to opening
}

/** Bouton « Continuer avec Google » aux couleurs de la marque Google (clair ou sombre selon le thème). */
@Composable
internal fun GoogleButton(onClick: () -> Unit, enabled: Boolean, loading: Boolean, modifier: Modifier = Modifier) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    OutlinedButton(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.heightIn(min = 52.dp).semantics { role = Role.Button },
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, if (dark) Color(0xFF8E918F) else Color(0xFF747775)),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (dark) Color(0xFF131314) else Color.White,
            contentColor = if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F),
            disabledContainerColor = if (dark) Color(0xFF131314) else Color.White,
            disabledContentColor = (if (dark) Color(0xFFE3E3E3) else Color(0xFF1F1F1F)).copy(alpha = 0.5f),
        ),
    ) {
        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
            if (loading) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Image(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Text(stringResource(R.string.login_google), style = MaterialTheme.typography.labelLarge)
    }
}

/** Séparateur « ou » entre Google et le formulaire classique. */
@Composable
internal fun OrDivider(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(Modifier.weight(1f))
        Text(stringResource(R.string.login_or), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalDivider(Modifier.weight(1f))
    }
}

/**
 * Nouveau membre Google : pseudo, prénom et nom (préremplis par Google, modifiables), genre, date de
 * naissance et pays. Pas de mot de passe ni de code e-mail (adresse confirmée par Google).
 */
@Composable
fun GoogleProfileScreen(
    needed: GoogleProfileNeeded,
    action: ActionState,
    onCreate: (GoogleSignup) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val username = rememberTextFieldState()
    val firstName = rememberTextFieldState(needed.firstName.orEmpty())
    val lastName = rememberTextFieldState(needed.lastName.orEmpty())
    var gender by rememberSaveable { mutableStateOf("") }
    var birthMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var country by rememberSaveable { mutableStateOf(Locale.getDefault().country.takeIf { it.length == 2 } ?: "TN") }
    val badUsername = username.text.isNotEmpty() && !USERNAME.matches(username.text)
    val valid = USERNAME.matches(username.text) && firstName.text.isNotBlank() && lastName.text.isNotBlank() &&
        gender.isNotEmpty() && birthMillis?.let(::isAdult) == true && country.length == 2
    BackHandler(enabled = !action.busy, onBack = onCancel)

    AuthColumn(modifier) {
        SmallBrandHeader()
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                needed.firstName?.let { stringResource(R.string.google_welcome_named, it) } ?: stringResource(R.string.google_welcome),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                stringResource(R.string.google_connected_as, needed.email),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            MatchoTextField(
                username, stringResource(R.string.register_username), leadingIcon = Icons.Rounded.Person, isError = badUsername,
                supportingText = if (badUsername) stringResource(R.string.register_username_rule) else stringResource(R.string.register_username_visible),
            )
            MatchoTextField(firstName, stringResource(R.string.register_first_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words)
            MatchoTextField(
                lastName, stringResource(R.string.register_last_name), leadingIcon = Icons.Rounded.Badge, capitalization = KeyboardCapitalization.Words,
                supportingText = stringResource(R.string.register_step_identity_hint),
            )
            GenderPicker(gender) { gender = it }
            DetailsStep(birthMillis, { birthMillis = it }, country) { country = it }
            MessageBanner(action.error, action.info)
            GradientButton(
                text = stringResource(R.string.register_create),
                icon = Icons.Rounded.Celebration,
                enabled = valid,
                loading = action.busy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val birth = birthMillis ?: return@GradientButton
                    onCreate(
                        GoogleSignup(
                            username = username.text.trim().toString(),
                            gender = gender,
                            dateOfBirth = isoDate(birth),
                            country = country,
                            firstName = firstName.text.trim().toString(),
                            lastName = lastName.text.trim().toString(),
                        )
                    )
                },
            )
        }
        TextButton(onClick = onCancel, enabled = !action.busy) { Text(stringResource(R.string.action_cancel)) }
    }
}

@Preview(showBackground = true)
@Composable
private fun GoogleProfilePreview() {
    MyMatchappTheme {
        GoogleProfileScreen(GoogleProfileNeeded("lina@gmail.com", "Lina", "Ben Ali"), ActionState(), {}, {})
    }
}
