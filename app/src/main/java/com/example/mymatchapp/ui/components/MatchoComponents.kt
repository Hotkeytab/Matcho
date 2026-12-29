package com.example.mymatchapp.ui.components

import com.example.mymatchapp.R
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.ui.theme.success
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.example.mymatchapp.ui.astral.canPlay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.theme.LogoStyle
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.lettering
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import com.example.mymatchapp.ui.theme.SuccessGreen
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

// --- Logo -----------------------------------------------------------------------------------

/** Pastille « cookie » Material Expressive en rotation lente, remplie du dégradé de marque. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MatchoMark(modifier: Modifier = Modifier, size: Dp = 88.dp) {
    val transition = rememberInfiniteTransition(label = "mark")
    val rotation = transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(18_000, easing = LinearEasing)), label = "rotation",
    )
    val pulse = transition.animateFloat(
        0.94f, 1.04f, infiniteRepeatable(tween(1_600), RepeatMode.Reverse), label = "pulse",
    )
    val shape = MaterialShapes.Cookie9Sided.toShape()
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer {
                    rotationZ = rotation.value
                    scaleX = pulse.value
                    scaleY = pulse.value
                }
                .clip(shape)
                .background(MatchoGradients.brand())
        )
        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.45f))
    }
}

/** Logo texte en dégradé de marque. */
@Composable
fun MatchoWordmark(modifier: Modifier = Modifier, style: TextStyle = LogoStyle) {
    val sky = com.example.mymatchapp.ui.astral.LocalSky.current
    val secret = if (sky?.canPlay == true) Modifier.pointerInput(sky) {
        var count = 0
        var last = 0L
        detectTapGestures {
            val now = android.os.SystemClock.uptimeMillis()
            count = if (now - last < 650) count + 1 else 1
            last = now
            if (count == 5) { sky.react("giggle"); count = 0 }
        }
    } else Modifier
    Text("winek", modifier = modifier.then(secret), style = style.copy(brush = MaterialTheme.colorScheme.lettering))
}

// --- Boutons --------------------------------------------------------------------------------

/**
 * Bouton principal : pilule en dégradé, rétrécit avec un ressort expressif à l'appui,
 * retour haptique, indicateur de chargement Material Expressive.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    icon: ImageVector? = null,
    brush: Brush = MatchoGradients.brand(),
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "press",
    )
    val alpha by animateFloatAsState(
        targetValue = if (enabled || loading) 1f else 0.38f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "alpha",
    )
    Box(
        modifier = modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .shadow(if (pressed) 1.dp else 6.dp, CircleShape, spotColor = MaterialTheme.colorScheme.primary)
            .clip(CircleShape)
            .background(brush)
            .border(1.25.dp, highlightEdge(), CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled && !loading,
                role = Role.Button,
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                onClick()
            }
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            LoadingIndicator(color = Color.White, modifier = Modifier.size(36.dp))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = Color.White)
                    Spacer(Modifier.width(10.dp))
                }
                Text(text, style = MaterialTheme.typography.labelLarge, color = Color.White)
            }
        }
    }
}

// --- Surfaces -------------------------------------------------------------------------------

/** Filet bicolore sur les surfaces, adapté aux thèmes clair et sombre. */
@Composable
internal fun surfaceEdge(): BorderStroke {
    val colors = MaterialTheme.colorScheme
    return BorderStroke(1.25.dp, Brush.linearGradient(listOf(
        colors.primary.copy(.60f), colors.outline.copy(.42f),
        colors.secondary.copy(.48f), colors.primary.copy(.56f),
    )))
}

internal fun highlightEdge() = Brush.verticalGradient(listOf(
    Color.White.copy(.66f), Color.White.copy(.12f), Color.Black.copy(.18f),
))

/** Carte translucide « verre » posée sur le fond aurore. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 24.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceContainer.copy(alpha = 0.94f),
        // Couleur translucide : contentColorFor() ne la reconnaît pas, on fixe le contenu explicitement.
        contentColor = colors.onSurface,
        border = surfaceEdge(),
        shadowElevation = 3.dp,
    ) {
        Column(
            Modifier.background(Brush.linearGradient(listOf(
                colors.primary.copy(.075f), Color.Transparent, colors.secondary.copy(.055f),
            ))).padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
    }
}

// --- Champs ---------------------------------------------------------------------------------

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
    unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(.78f),
)

/** Champ texte basé sur [TextFieldState] (API Compose moderne, sans VisualTransformation). */
@Composable
fun MatchoTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.None,
    imeAction: ImeAction = ImeAction.Next,
    onImeAction: (() -> Unit)? = null,
    inputTransformation: InputTransformation? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    readOnly: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        state = state,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        lineLimits = TextFieldLineLimits.SingleLine,
        readOnly = readOnly,
        isError = isError,
        shape = MaterialTheme.shapes.medium,
        inputTransformation = inputTransformation,
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = trailing,
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, capitalization = capitalization, imeAction = imeAction),
        onKeyboardAction = onImeAction?.let { action -> KeyboardActionHandler { action() } },
        colors = fieldColors(),
    )
}

/** Champ mot de passe sécurisé (copie interdite, masquage natif) avec bouton afficher/masquer. */
@Composable
fun MatchoPasswordField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    imeAction: ImeAction = ImeAction.Done,
    onImeAction: (() -> Unit)? = null,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    var revealed by remember { mutableStateOf(false) }
    OutlinedSecureTextField(
        state = state,
        label = { Text(label) },
        modifier = modifier.fillMaxWidth(),
        isError = isError,
        shape = MaterialTheme.shapes.medium,
        textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
        leadingIcon = leadingIcon?.let { { Icon(it, contentDescription = null) } },
        trailingIcon = {
            IconButton(onClick = { revealed = !revealed }) {
                Icon(
                    if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (revealed) stringResource(R.string.password_hide) else stringResource(R.string.password_show),
                )
            }
        },
        supportingText = supportingText?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        onKeyboardAction = onImeAction?.let { action -> KeyboardActionHandler { action() } },
        colors = fieldColors(),
    )
}

/**
 * Champ « sélecteur » (date, pays...) : même look que les champs texte, ouvre un dialogue au clic.
 * Pas de TextFieldState : la valeur vient entièrement de l'appelant.
 */
@Composable
fun PickerField(
    label: String,
    value: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (isError) colors.error else colors.onSurfaceVariant
    Column(modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            shape = MaterialTheme.shapes.medium,
            color = colors.surfaceContainerHigh.copy(alpha = 0.5f),
            border = if (isError) BorderStroke(1.dp, colors.error) else surfaceEdge(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, tint = accent)
                    Spacer(Modifier.width(14.dp))
                }
                Column {
                    Text(
                        label,
                        style = if (value == null) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.labelSmall,
                        color = accent,
                    )
                    if (value != null) Text(value, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
                }
            }
        }
        if (supportingText != null) {
            Text(
                supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = accent,
                modifier = Modifier.padding(start = 16.dp, top = 4.dp),
            )
        }
    }
}

// --- Messages -------------------------------------------------------------------------------

/** Bandeau d'erreur ou d'information, qui apparaît et disparaît en se dépliant. */
@Composable
fun MessageBanner(error: String?, info: String?, modifier: Modifier = Modifier) {
    val text = error ?: info
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = fadeIn() + expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
        exit = fadeOut() + shrinkVertically(MaterialTheme.motionScheme.fastSpatialSpec()),
    ) {
        // Conserve le dernier message pendant l'animation de sortie.
        val last = remember { mutableStateOf(text.orEmpty()) }
        if (text != null) last.value = text
        val isError = error != null
        val tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.success
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = tint.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, tint.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle, null, tint = tint)
                Spacer(Modifier.width(12.dp))
                Text(last.value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

// --- Animations d'entrée ----------------------------------------------------------------------

/** Apparition décalée (fondu + glissement vers le haut) pour les éléments d'une liste ou d'un formulaire. */
@Composable
fun Modifier.staggeredEnter(index: Int, stepMillis: Long = 55L): Modifier {
    // Previews et inspecteur : état final directement (les animations n'y tournent pas).
    if (LocalInspectionMode.current) return this
    val progress = remember { Animatable(0f) }
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(Unit) {
        delay(stepMillis.milliseconds * index)
        progress.animateTo(1f, spec)
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 48.dp.toPx()
    }
}

@Preview
@Composable
private fun ComponentsPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                MatchoMark()
                MatchoWordmark()
                GlassCard {
                    MatchoTextField(rememberTextFieldState("maher"), "Nom d'utilisateur")
                    MatchoPasswordField(rememberTextFieldState("secret-secret"), "Mot de passe")
                    MessageBanner(error = "Identifiant ou mot de passe incorrect.", info = null)
                    GradientButton("Se connecter", {}, Modifier.fillMaxWidth())
                }
            }
        }
    }
}
