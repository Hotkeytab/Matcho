package com.example.mymatchapp.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.api.Me
import com.example.mymatchapp.ui.auth.ActionState
import com.example.mymatchapp.ui.auth.flag
import com.example.mymatchapp.ui.components.AuroraBackground
import com.example.mymatchapp.ui.components.GlassCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.components.MatchoTextField
import com.example.mymatchapp.ui.components.MemberAvatar
import com.example.mymatchapp.ui.components.MatchoWordmark
import com.example.mymatchapp.ui.components.MessageBanner
import com.example.mymatchapp.ui.components.staggeredEnter
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoPink
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import androidx.compose.material.icons.rounded.Cake
import com.example.mymatchapp.ui.theme.SuccessGreen

@Composable
fun HomeScreen(
    me: Me,
    action: ActionState,
    onSendCode: () -> Unit,
    onConfirmCode: (String) -> Unit,
    onRefresh: () -> Unit,
    onStartVideo: () -> Unit,
    onOpenNotifications: () -> Unit,
    modifier: Modifier = Modifier,
    unreadNotices: Long = 0,
    balance: Int? = null,
    onOpenAccount: () -> Unit = {},
) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .widthIn(max = 520.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TopBar(me, balance ?: me.coins, unreadNotices, onOpenNotifications, Modifier.staggeredEnter(0))
            Spacer(Modifier.size(8.dp))
            LaunchOrb(enabled = me.videoAllowed, onClick = onStartVideo, modifier = Modifier.staggeredEnter(1))
            Text(
                if (me.videoAllowed) "Touche pour rencontrer quelqu'un" else "Débloque la vidéo pour commencer",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggeredEnter(2),
            )
            Text(
                "Swipe pour passer à la personne suivante. Un like réciproque, et c'est un match.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.staggeredEnter(3),
            )
            MessageBanner(action.error, action.info)
            AnimatedVisibility(
                visible = !me.videoAllowed,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
                modifier = Modifier.staggeredEnter(4),
            ) {
                UnlockCard(me, action, onSendCode, onConfirmCode, onRefresh, onOpenAccount)
            }
        }
    }
}

// --- Barre du haut ------------------------------------------------------------------------------

@Composable
private fun TopBar(me: Me, coins: Int, unreadNotices: Long, onOpenNotifications: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MemberAvatar(me.username, me.photoUrl, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Salut ${me.username} ${me.country?.let(::flag).orEmpty()}", style = MaterialTheme.typography.titleLarge, maxLines = 1)
            MatchoWordmark(style = MaterialTheme.typography.labelLarge)
        }
        Surface(shape = CircleShape, color = MatchoAmber.copy(alpha = 0.16f)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Toll, contentDescription = null, tint = MatchoAmber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("$coins", style = MaterialTheme.typography.labelLarge, color = MatchoAmber)
            }
        }
        IconButton(onClick = onOpenNotifications) {
            BadgedBox(badge = {
                if (unreadNotices > 0) Badge { Text(if (unreadNotices > 99) "99+" else unreadNotices.toString()) }
            }) {
                Icon(Icons.Rounded.Notifications, contentDescription = "Notifications")
            }
        }
    }
}

/** Avatar à initiale entouré d'un anneau dégradé. */
@Composable
fun Avatar(name: String, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .border(2.5.dp, MatchoGradients.brand(), CircleShape)
            .padding(4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1).uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(brush = MatchoGradients.brand()),
        )
    }
}

// --- Orbe de lancement ------------------------------------------------------------------------

/**
 * Gros bouton circulaire : forme « cookie » Material Expressive en rotation, ondes qui se propagent,
 * ressort à l'appui et retour haptique. Version verrouillée grisée si la vidéo n'est pas autorisée.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LaunchOrb(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "orb")
    val wave = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "wave")
    val rotation = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(14_000, easing = LinearEasing)), label = "spin")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.9f else 1f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "orbPress",
    )
    val haptics = LocalHapticFeedback.current
    val shape = MaterialShapes.Cookie12Sided.toShape()
    val muted = MaterialTheme.colorScheme.surfaceContainerHighest

    Box(modifier.size(280.dp), contentAlignment = Alignment.Center) {
        if (enabled) {
            // Trois ondes décalées, dessinées en phase de dessin uniquement (pas de recomposition).
            Canvas(Modifier.fillMaxSize()) {
                repeat(3) { i ->
                    val p = (wave.value + i / 3f) % 1f
                    drawCircle(
                        color = MatchoPink.copy(alpha = (1f - p) * 0.45f),
                        radius = size.minDimension / 2f * (0.55f + 0.45f * p),
                        style = Stroke(width = 3.dp.toPx()),
                    )
                }
            }
        }
        Box(
            Modifier
                .size(190.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }
                .clickable(interaction, indication = null, enabled = enabled, role = Role.Button) {
                    haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                    onClick()
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { rotationZ = if (enabled) rotation.value else 0f }
                    .clip(shape)
                    .background(if (enabled) MatchoGradients.brand() else Brush.linearGradient(listOf(muted, muted)))
            )
            AnimatedContent(
                targetState = enabled,
                transitionSpec = { scaleIn() + fadeIn() togetherWith scaleOut() + fadeOut() },
                label = "orbIcon",
            ) { on ->
                Icon(
                    if (on) Icons.Rounded.Videocam else Icons.Rounded.Lock,
                    contentDescription = if (on) "Lancer une rencontre vidéo" else "Vidéo verrouillée",
                    tint = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(72.dp),
                )
            }
        }
    }
}

// --- Carte de déblocage ---------------------------------------------------------------------------

@Composable
private fun UnlockCard(
    me: Me,
    action: ActionState,
    onSendCode: () -> Unit,
    onConfirmCode: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenAccount: () -> Unit,
) {
    val code = rememberTextFieldState()
    val adult = (me.age ?: 0) >= 18
    GlassCard(Modifier.fillMaxWidth()) {
        Text("Débloque la vidéo", style = MaterialTheme.typography.titleLarge)
        CheckRow(done = me.emailVerified, label = "Adresse e-mail confirmée")
        AnimatedVisibility(!me.emailVerified, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Nous envoyons un code à ${me.email ?: "ton adresse"}. Il est valable 10 minutes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(onClick = onSendCode, enabled = !action.busy) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Envoyer le code")
                }
                MatchoTextField(
                    code, "Code reçu par e-mail", leadingIcon = Icons.Rounded.Key, imeAction = ImeAction.Done,
                    supportingText = "Copie le code depuis l'e-mail puis colle-le ici.",
                    onImeAction = { if (code.text.isNotBlank()) onConfirmCode(code.text.toString().trim()) },
                )
                GradientButton(
                    text = "Confirmer mon adresse",
                    icon = Icons.Rounded.MarkEmailRead,
                    onClick = { onConfirmCode(code.text.toString().trim()) },
                    enabled = code.text.isNotBlank(),
                    loading = action.busy,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        CheckRow(
            done = adult,
            label = if (adult) "18 ans déclarés" else "18 ans requis (date de naissance déclarée)",
        )
        if (me.dateOfBirth == null) {
            FilledTonalButton(onClick = onOpenAccount) {
                Icon(Icons.Rounded.Cake, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Déclarer ma date de naissance")
            }
        }
        TextButton(onClick = onRefresh, enabled = !action.busy, modifier = Modifier.align(Alignment.End)) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Actualiser mon statut")
        }
    }
}

@Composable
private fun CheckRow(done: Boolean, label: String) {
    val pop = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    Row(verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(
            targetState = done,
            transitionSpec = { scaleIn(pop) togetherWith scaleOut() },
            label = "check",
        ) { ok ->
            Icon(
                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (ok) SuccessGreen else MaterialTheme.colorScheme.outline,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Preview(showSystemUi = true)
@Composable
private fun HomeLockedPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            HomeScreen(
                me = Me(id = 1, username = "maher", email = "maher@example.org", age = 25, coins = 40, country = "TN"),
                action = ActionState(), onSendCode = {}, onConfirmCode = {}, onRefresh = {}, onStartVideo = {}, onOpenNotifications = {}, unreadNotices = 3,
            )
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun HomeReadyPreview() {
    MyMatchappTheme(darkTheme = true) {
        Box {
            AuroraBackground()
            HomeScreen(
                me = Me(id = 1, username = "maher", emailVerified = true, age = 25, coins = 40, videoAllowed = true),
                action = ActionState(), onSendCode = {}, onConfirmCode = {}, onRefresh = {}, onStartVideo = {}, onOpenNotifications = {}, unreadNotices = 3,
            )
        }
    }
}
