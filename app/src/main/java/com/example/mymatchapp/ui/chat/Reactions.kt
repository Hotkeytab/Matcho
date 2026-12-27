@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.example.mymatchapp.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.example.mymatchapp.data.social.Reaction
import com.example.mymatchapp.data.social.Reactions
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoEmber
import com.example.mymatchapp.ui.theme.accentText
import com.example.mymatchapp.ui.theme.incomingBubble
import com.example.mymatchapp.ui.theme.incomingBubbleBorder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Au-dessus de la bulle (en dessous s'il n'y a pas la place), calée du côté de l'auteur. */
private class ReactionBarPosition(private val mine: Boolean, private val gap: Int) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val start = if (mine) anchorBounds.right - popupContentSize.width else anchorBounds.left
        val x = start.coerceIn(0, maxOf(0, windowSize.width - popupContentSize.width))
        val above = anchorBounds.top - popupContentSize.height - gap
        val below = anchorBounds.bottom + gap
        val limit = (windowSize.height - popupContentSize.height).coerceAtLeast(0)
        val y = when {
            above >= 0 -> above.coerceAtMost(limit)
            below <= limit -> below
            else -> (anchorBounds.bottom - popupContentSize.height).coerceIn(0, limit)
        }
        return IntOffset(x, y)
    }
}

/**
 * Barre façon Messenger : les émojis jaillissent l'un après l'autre, ondulent doucement,
 * grossissent sous le doigt. Mon choix actuel est entouré ; le retoucher le retire.
 */
@Composable
fun ReactionBar(
    mine: Boolean,
    current: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    canReact: Boolean,
    actions: @Composable () -> Unit,
) {
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { 10.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(mine, gap) { ReactionBarPosition(mine, gap) },
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) {
        val appear = remember { Animatable(0f) }
        LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow)) }
        val wave = rememberInfiniteTransition(label = "wave")
        val phase by wave.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart), label = "phase")
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.incomingBubble,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.incomingBubbleBorder),
            shadowElevation = 10.dp,
            modifier = Modifier.graphicsLayer {
                val a = appear.value
                scaleX = 0.6f + 0.4f * a
                scaleY = 0.6f + 0.4f * a
                alpha = a.coerceIn(0f, 1f)
                transformOrigin = TransformOrigin(if (mine) 0.9f else 0.1f, 1f)
            },
        ) {
            Column(Modifier.width(300.dp).verticalScroll(rememberScrollState()).padding(bottom = 6.dp)) {
                if (canReact) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Reactions.codes.forEachIndexed { index, code ->
                            ReactionChoice(code, index, selected = code == current, phase = { phase }) { onPick(code) }
                        }
                    }
                } else {
                    Text(stringResource(R.string.reactions_mutual_only), modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                actions()
            }
        }
    }
}

@Composable
private fun ReactionChoice(code: String, index: Int, selected: Boolean, phase: () -> Float, onClick: () -> Unit) {
    val pop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(40L * index)
        pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val grow = remember { Animatable(1f) }
    LaunchedEffect(pressed) { grow.animateTo(if (pressed) 1.45f else 1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
    val accent = MaterialTheme.colorScheme.accentText
    Box(
        Modifier
            .size(48.dp)
            .semantics {
                contentDescription = Reactions.label(code)
                this.selected = selected
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(42.dp).background(accent.copy(alpha = 0.16f), CircleShape))
        Text(
            Reactions.glyph(code),
            fontSize = 28.sp,
            modifier = Modifier.graphicsLayer {
                val s = pop.value * grow.value
                scaleX = s
                scaleY = s
                // Montée à l'apparition, ondulation légère, puis bond sous le doigt.
                translationY = (1f - pop.value) * 16.dp.toPx() +
                    sin(phase() + index * 0.7f) * 1.5.dp.toPx() -
                    (grow.value - 1f) * 18.dp.toPx()
                transformOrigin = TransformOrigin(0.5f, 0.8f)
            },
        )
    }
}

/**
 * Pastille sous la bulle : jusqu'à trois émojis, puis le total. Rebondit à chaque changement.
 * Ma réaction pas encore envoyée (hors ligne) reste visible, en plus discret.
 */
@Composable
fun ReactionPill(
    reactions: List<Reaction>,
    myId: Long,
    peerName: String,
    pending: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = reactions.isNotEmpty(),
        enter = scaleIn(spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), initialScale = 0.2f) + fadeIn(),
        exit = scaleOut(targetScale = 0.2f) + fadeOut(),
        modifier = modifier,
    ) {
        val last = remember { mutableListOf<List<Reaction>>() }
        val shown = if (reactions.isEmpty()) last.firstOrNull().orEmpty() else reactions
        if (reactions.isNotEmpty()) { last.clear(); last += reactions }
        val bounce = remember { Animatable(1f) }
        val signature = shown.sortedBy { it.member }.joinToString { "${it.member}${it.emoji}" }
        val first = remember { booleanArrayOf(true) }
        LaunchedEffect(signature) {
            if (first[0]) { first[0] = false; return@LaunchedEffect }
            bounce.snapTo(0.55f)
            bounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
        }
        val glyphs = shown.groupingBy { it.emoji }.eachCount().entries
            .sortedByDescending { it.value }.take(3).joinToString("") { Reactions.glyph(it.key) }
        val you = stringResource(R.string.reactions_you)
        val pendingText = stringResource(R.string.reactions_pending)
        val description = stringResource(R.string.reactions_description, shown.joinToString(", ") { r ->
            val who = if (r.member == myId) you else peerName
            AppText.get(R.string.reactions_from, Reactions.label(r.emoji), who)
        } + if (pending) pendingText else "")
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.incomingBubble,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.incomingBubbleBorder),
            shadowElevation = 2.dp,
            modifier = Modifier
                .graphicsLayer {
                    scaleX = bounce.value
                    scaleY = bounce.value
                    alpha = if (pending) 0.75f else 1f
                }
                .semantics { contentDescription = description },
        ) {
            Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(glyphs, fontSize = 14.sp)
                if (shown.size > 1) {
                    Spacer(Modifier.width(3.dp))
                    Text(
                        shown.size.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** Remonte la pastille de [overlap] sur le bas de la bulle sans laisser de vide en dessous. */
fun Modifier.overlapAbove(overlap: androidx.compose.ui.unit.Dp) = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val shift = overlap.roundToPx().coerceAtMost(placeable.height)
    layout(placeable.width, placeable.height - shift) { placeable.place(0, -shift) }
}

private val BurstColors = listOf(MatchoRaspberryDeep, MatchoAmber, MatchoEmber, Color(0xFFFF7A59), Color(0xFFFF6A4D))

/**
 * Explosion de la réaction choisie : l'émoji jaillit en grossissant, une onde et des confettis
 * aux couleurs de Matcho partent en étoile, puis tout s'efface (900 ms, dessin seul).
 */
@Composable
fun ReactionBurst(code: String, nonce: Int, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(nonce) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(900, easing = LinearEasing))
        onDone()
    }
    val measurer = rememberTextMeasurer()
    val glyph = remember(code) { Reactions.glyph(code) }
    val layout = remember(glyph, measurer) { measurer.measure(glyph, TextStyle(fontSize = 30.sp)) }
    val seeds = remember(nonce) { List(14) { kotlin.random.Random(nonce * 31 + it).nextFloat() } }
    Canvas(modifier.size(1.dp)) {
        val t = progress.value
        val out = 1f - (1f - t) * (1f - t) * (1f - t)
        val center = Offset(size.width / 2, size.height / 2)
        // Onde.
        drawCircle(
            MatchoRaspberryDeep.copy(alpha = (1f - t) * 0.55f),
            radius = 8.dp.toPx() + 34.dp.toPx() * out,
            center = center,
            style = Stroke(width = 3.dp.toPx() * (1f - t) + 0.5f),
        )
        // Confettis.
        seeds.forEachIndexed { i, r ->
            val angle = (i / seeds.size.toFloat()) * 2 * PI.toFloat() + r * 0.4f
            val distance = (28.dp.toPx() + r * 26.dp.toPx()) * out
            val p = center + Offset(cos(angle) * distance, sin(angle) * distance - 10.dp.toPx() * t)
            val color = BurstColors[i % BurstColors.size].copy(alpha = (1f - t).coerceIn(0f, 1f))
            if (i % 3 == 0) {
                drawRect(color, topLeft = p - Offset(2.dp.toPx(), 2.dp.toPx()), size = androidx.compose.ui.geometry.Size(4.dp.toPx(), 4.dp.toPx()))
            } else {
                drawCircle(color, radius = (3.5f.dp.toPx()) * (1f - 0.5f * t), center = p)
            }
        }
        // Émoji : jaillit (×1,7), retombe à ×1,1 en montant, puis s'efface.
        val s = if (t < 0.3f) 0.3f + 1.4f * (t / 0.3f) else 1.7f - 0.6f * ((t - 0.3f) / 0.7f)
        val alpha = if (t < 0.7f) 1f else 1f - (t - 0.7f) / 0.3f
        val rise = -36.dp.toPx() * out
        translate(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f + rise) {
            scale(s, pivot = Offset(layout.size.width / 2f, layout.size.height / 2f)) {
                drawText(layout, alpha = alpha.coerceIn(0f, 1f))
            }
        }
    }
}

/** Qui a réagi (deux personnes au plus dans un fil privé). Toucher ma ligne retire ma réaction. */
@Composable
fun ReactionsSheet(
    reactions: List<Reaction>,
    myId: Long,
    peerName: String,
    onRemoveMine: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.reactions_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            reactions.sortedByDescending { it.member == myId }.forEach { r ->
                val mine = r.member == myId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .then(if (mine) Modifier.clickable(onClickLabel = stringResource(R.string.reactions_remove_mine), onClick = onRemoveMine) else Modifier)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(if (mine) stringResource(R.string.reactions_you_title) else peerName, style = MaterialTheme.typography.titleMedium)
                        if (mine) {
                            Text(stringResource(R.string.reactions_tap_remove), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Text(Reactions.glyph(r.emoji), fontSize = 28.sp)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
