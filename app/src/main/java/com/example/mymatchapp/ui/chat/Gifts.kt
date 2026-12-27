package com.example.mymatchapp.ui.chat

import com.example.mymatchapp.ui.theme.coinContainer
import com.example.mymatchapp.ui.theme.coin
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.background
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Tab
import androidx.compose.material3.TextButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.SheetValue
import com.example.mymatchapp.data.api.ApiException
import com.example.mymatchapp.ui.astral.compliments
import com.example.mymatchapp.ui.auth.toUserMessage
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.data.social.GiftOffer
import com.example.mymatchapp.ui.theme.LogoStyle
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.lettering
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

private val GiftViolet = Color(0xFF7B5CFF)

private val GiftCoral = Color(0xFFFF6A4D)

private val GiftPink = Color(0xFFFF2E7E)

fun giftLabel(id: String) = when (id) {
    "rose" -> AppText.get(R.string.gift_rose)
    "star" -> AppText.get(R.string.gift_star)
    "kiss" -> AppText.get(R.string.gift_kiss)
    "fire" -> AppText.get(R.string.gift_fire)
    "heart" -> AppText.get(R.string.gift_heart)
    "diamond" -> AppText.get(R.string.gift_diamond)
    "crown" -> AppText.get(R.string.gift_crown)
    "rocket" -> AppText.get(R.string.gift_rocket)
    else -> id.replaceFirstChar { it.uppercase() }
}

/**
 * Cadeau dessiné nativement (équivalent des SVG animés du serveur) :
 * étoile dorée scintillante ou cœur dégradé qui bat. [animated] = false pour les listes figées.
 */
@Composable
fun GiftVisual(id: String, size: Dp, modifier: Modifier = Modifier, animated: Boolean = true) {
    val live = animated && !LocalInspectionMode.current
    val transition = rememberInfiniteTransition(label = "gift")
    val pulse = transition.animateFloat(
        1f, 1.12f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse",
    )
    val spin = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "spin")
    val twinkle = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1_400, easing = LinearEasing)), label = "twinkle")
    val sway = transition.animateFloat(
        0f, 1f, infiniteRepeatable(tween(1_200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway",
    )
    val flicker = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Reverse), label = "flicker")

    Canvas(modifier.size(size)) {
        val scale = if (live) pulse.value else 1f
        when (id) {
            "star" -> {
                drawGlow(MatchoAmber, scale)
                rotate(if (live) spin.value / 8f - 22f else 0f) { drawStar(scale) }
                if (live) drawSparkles(twinkle.value)
            }
            "heart" -> {
                drawGlow(GiftPink, scale)
                drawHeart(scale)
                if (live) drawSparkles(twinkle.value, GiftPink)
            }
            "rose" -> {
                drawGlow(GiftPink, 1f)
                rotate(if (live) (sway.value - 0.5f) * 16f else 0f) { drawRose() }
            }
            "kiss" -> {
                drawGlow(GiftCoral, scale)
                drawKiss(scale)
                if (live) drawFloatingHeart(twinkle.value)
            }
            "fire" -> {
                drawGlow(Color(0xFFFF6D00), scale)
                drawFlame(if (live) flicker.value else 0.5f)
                if (live) drawSparkles(twinkle.value, MatchoAmber)
            }
            "diamond" -> {
                drawGlow(Color(0xFF4FC3F7), scale)
                rotate(if (live) (sway.value - 0.5f) * 12f else 0f) { drawDiamond(scale) }
                if (live) drawSparkles(twinkle.value)
            }
            "crown" -> {
                drawGlow(MatchoAmber, scale)
                drawCrown(if (live) (sway.value - 0.5f) * this.size.minDimension * 0.06f else 0f)
                if (live) drawSparkles(twinkle.value, MatchoAmber)
            }
            "rocket" -> {
                drawGlow(GiftViolet, scale)
                rotate(35f) { drawRocket(if (live) (flicker.value - 0.5f) * this.size.minDimension * 0.05f else 0f, if (live) flicker.value else 0.5f) }
            }
            else -> {
                drawGlow(GiftViolet, scale)
                drawCircle(MatchoGradients.brand(), radius = this.size.minDimension * 0.3f * scale)
            }
        }
    }
}

private fun DrawScope.drawGlow(color: Color, scale: Float) {
    drawCircle(
        Brush.radialGradient(listOf(color.copy(alpha = 0.45f), Color.Transparent), center, size.minDimension / 2f * scale),
        radius = size.minDimension / 2f * scale,
    )
}

private fun DrawScope.drawStar(scale: Float) {
    val outer = size.minDimension * 0.36f * scale
    val inner = outer * 0.46f
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outer else inner
        val a = -PI / 2 + i * PI / 5
        val p = Offset(center.x + (r * cos(a)).toFloat(), center.y + (r * sin(a)).toFloat())
        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
    }
    path.close()
    drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFE082), MatchoAmber, GiftCoral), Offset(0f, 0f), Offset(size.width, size.height)))
    // Reflet
    drawCircle(Color.White.copy(alpha = 0.55f), radius = outer * 0.12f, center = Offset(center.x - outer * 0.18f, center.y - outer * 0.22f))
}

private fun DrawScope.drawHeart(scale: Float) {
    val w = size.minDimension * 0.7f * scale
    val left = center.x - w / 2
    val top = center.y - w * 0.42f
    val path = Path().apply {
        moveTo(center.x, top + w * 0.28f)
        cubicTo(center.x, top, left, top, left, top + w * 0.32f)
        cubicTo(left, top + w * 0.6f, center.x, top + w * 0.78f, center.x, top + w * 0.92f)
        cubicTo(center.x, top + w * 0.78f, left + w, top + w * 0.6f, left + w, top + w * 0.32f)
        cubicTo(left + w, top, center.x, top, center.x, top + w * 0.28f)
        close()
    }
    drawPath(path, Brush.linearGradient(listOf(GiftCoral, GiftPink, GiftViolet), Offset(left, top), Offset(left + w, top + w)))
    drawCircle(Color.White.copy(alpha = 0.5f), radius = w * 0.07f, center = Offset(left + w * 0.27f, top + w * 0.25f))
}

private fun DrawScope.drawRose() {
    val m = size.minDimension
    // Tige et feuille
    drawLine(Color(0xFF3FAE6A), Offset(center.x, center.y), Offset(center.x, center.y + m * 0.42f), strokeWidth = m * 0.035f, cap = StrokeCap.Round)
    drawPath(
        Path().apply {
            moveTo(center.x, center.y + m * 0.25f)
            quadraticTo(center.x + m * 0.14f, center.y + m * 0.14f, center.x + m * 0.19f, center.y + m * 0.22f)
            quadraticTo(center.x + m * 0.09f, center.y + m * 0.31f, center.x, center.y + m * 0.27f)
            close()
        },
        Color(0xFF4CC27A),
    )
    val head = Offset(center.x, center.y - m * 0.08f)
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFF9DB8), GiftPink, Color(0xFFA3104A)), Offset(head.x - m * 0.05f, head.y - m * 0.06f), m * 0.26f),
        radius = m * 0.2f, center = head,
    )
    // Pétales enroulés
    drawArc(Color(0xFFFF6F9A), 200f, 140f, false, Offset(head.x - m * 0.13f, head.y - m * 0.13f), Size(m * 0.26f, m * 0.2f), style = Stroke(m * 0.03f, cap = StrokeCap.Round))
    drawArc(Color(0xFFC8145A), 20f, 160f, false, Offset(head.x - m * 0.08f, head.y - m * 0.06f), Size(m * 0.16f, m * 0.12f), style = Stroke(m * 0.025f, cap = StrokeCap.Round))
}

private fun DrawScope.drawKiss(scale: Float) {
    val w = size.minDimension * 0.6f * scale
    val l = center.x - w / 2
    val y = center.y
    val upper = Path().apply {
        moveTo(l, y)
        quadraticTo(l + w * 0.2f, y - w * 0.3f, center.x, y - w * 0.13f)
        quadraticTo(l + w * 0.8f, y - w * 0.3f, l + w, y)
        quadraticTo(center.x, y + w * 0.06f, l, y)
        close()
    }
    val lower = Path().apply {
        moveTo(l, y)
        quadraticTo(center.x, y + w * 0.06f, l + w, y)
        quadraticTo(center.x, y + w * 0.4f, l, y)
        close()
    }
    drawPath(upper, Brush.linearGradient(listOf(Color(0xFFFF7AA8), Color(0xFFD0105A)), Offset(l, y - w * 0.3f), Offset(l + w, y)))
    drawPath(lower, Color(0xFFE0236A))
    drawLine(Color(0xFFFFC1D6), Offset(center.x - w * 0.18f, y + w * 0.16f), Offset(center.x + w * 0.18f, y + w * 0.16f), strokeWidth = w * 0.03f, cap = StrokeCap.Round)
}

private fun DrawScope.drawFloatingHeart(t: Float) {
    val m = size.minDimension
    val s = m * 0.09f
    val x = center.x + m * 0.18f + t * m * 0.1f
    val y = center.y - m * 0.12f - t * m * 0.25f
    val path = Path().apply {
        moveTo(x, y + s * 0.3f)
        cubicTo(x, y, x - s, y, x - s, y + s * 0.35f)
        cubicTo(x - s, y + s * 0.7f, x, y + s, x, y + s * 1.1f)
        cubicTo(x, y + s, x + s, y + s * 0.7f, x + s, y + s * 0.35f)
        cubicTo(x + s, y, x, y, x, y + s * 0.3f)
        close()
    }
    drawPath(path, GiftPink.copy(alpha = 1f - t))
}

private fun DrawScope.drawFlame(flicker: Float) {
    val m = size.minDimension
    val h = m * (0.62f + flicker * 0.06f)
    val w = m * (0.46f - flicker * 0.03f)
    val base = center.y + m * 0.3f
    fun flame(hh: Float, ww: Float) = Path().apply {
        moveTo(center.x, base)
        cubicTo(center.x - ww * 0.75f, base, center.x - ww * 0.6f, base - hh * 0.55f, center.x - ww * 0.15f, base - hh * 0.75f)
        quadraticTo(center.x - ww * 0.05f, base - hh * 0.9f, center.x, base - hh)
        quadraticTo(center.x + ww * 0.55f, base - hh * 0.6f, center.x + ww * 0.45f, base - hh * 0.3f)
        cubicTo(center.x + ww * 0.75f, base - hh * 0.1f, center.x + ww * 0.4f, base, center.x, base)
        close()
    }
    drawPath(flame(h, w), Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF9100), Color(0xFFFF3D00)), base - h, base))
    drawPath(flame(h * 0.55f, w * 0.55f), Color(0xFFFFE082))
}

private fun DrawScope.drawDiamond(scale: Float) {
    val w = size.minDimension * 0.6f * scale
    val top = center.y - w * 0.38f
    val girdle = center.y - w * 0.12f
    val tip = center.y + w * 0.5f
    val path = Path().apply {
        moveTo(center.x - w * 0.28f, top)
        lineTo(center.x + w * 0.28f, top)
        lineTo(center.x + w * 0.5f, girdle)
        lineTo(center.x, tip)
        lineTo(center.x - w * 0.5f, girdle)
        close()
    }
    drawPath(path, Brush.linearGradient(listOf(Color(0xFFB3F0FF), Color(0xFF4FC3F7), GiftViolet), Offset(center.x - w / 2, top), Offset(center.x + w / 2, tip)))
    val facet = Color.White.copy(alpha = 0.7f)
    val stroke = w * 0.02f
    drawLine(facet, Offset(center.x - w * 0.5f, girdle), Offset(center.x + w * 0.5f, girdle), stroke)
    drawLine(facet, Offset(center.x - w * 0.14f, girdle), Offset(center.x, tip), stroke)
    drawLine(facet, Offset(center.x + w * 0.14f, girdle), Offset(center.x, tip), stroke)
    drawLine(facet, Offset(center.x - w * 0.14f, girdle), Offset(center.x, top), stroke)
    drawLine(facet, Offset(center.x + w * 0.14f, girdle), Offset(center.x, top), stroke)
}

private fun DrawScope.drawCrown(lift: Float) {
    val w = size.minDimension * 0.66f
    val l = center.x - w / 2
    val bottom = center.y + w * 0.22f + lift
    val path = Path().apply {
        moveTo(l + w * 0.06f, bottom)
        lineTo(l, bottom - w * 0.5f)
        lineTo(l + w * 0.28f, bottom - w * 0.28f)
        lineTo(center.x, bottom - w * 0.62f)
        lineTo(l + w * 0.72f, bottom - w * 0.28f)
        lineTo(l + w, bottom - w * 0.5f)
        lineTo(l + w * 0.94f, bottom)
        close()
    }
    drawPath(path, Brush.verticalGradient(listOf(Color(0xFFFFF176), Color(0xFFFFB300), Color(0xFFE65100)), bottom - w * 0.62f, bottom))
    drawRoundRect(Color(0xFFFFA000), Offset(l + w * 0.06f, bottom), Size(w * 0.88f, w * 0.12f), CornerRadius(w * 0.04f))
    drawCircle(GiftPink, w * 0.06f, Offset(center.x, bottom - w * 0.2f))
    drawCircle(GiftViolet, w * 0.045f, Offset(l + w * 0.24f, bottom - w * 0.12f))
    drawCircle(Color(0xFF4FC3F7), w * 0.045f, Offset(l + w * 0.76f, bottom - w * 0.12f))
}

private fun DrawScope.drawRocket(shake: Float, flame: Float) {
    val m = size.minDimension
    val cx = center.x
    val cy = center.y + shake
    // Flamme du réacteur
    drawPath(
        Path().apply {
            moveTo(cx - m * 0.06f, cy + m * 0.22f)
            quadraticTo(cx, cy + m * (0.38f + flame * 0.08f), cx + m * 0.06f, cy + m * 0.22f)
            close()
        },
        Brush.verticalGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF6D00)), cy + m * 0.22f, cy + m * 0.44f),
    )
    // Ailerons
    drawPath(Path().apply { moveTo(cx - m * 0.09f, cy + m * 0.06f); lineTo(cx - m * 0.19f, cy + m * 0.24f); lineTo(cx - m * 0.08f, cy + m * 0.21f); close() }, GiftPink)
    drawPath(Path().apply { moveTo(cx + m * 0.09f, cy + m * 0.06f); lineTo(cx + m * 0.19f, cy + m * 0.24f); lineTo(cx + m * 0.08f, cy + m * 0.21f); close() }, GiftPink)
    // Fuselage
    drawPath(
        Path().apply {
            moveTo(cx, cy - m * 0.36f)
            cubicTo(cx + m * 0.14f, cy - m * 0.22f, cx + m * 0.13f, cy + m * 0.05f, cx + m * 0.09f, cy + m * 0.22f)
            lineTo(cx - m * 0.09f, cy + m * 0.22f)
            cubicTo(cx - m * 0.13f, cy + m * 0.05f, cx - m * 0.14f, cy - m * 0.22f, cx, cy - m * 0.36f)
            close()
        },
        Brush.horizontalGradient(listOf(Color(0xFFE0E0FF), Color(0xFF9FA8DA)), cx - m * 0.13f, cx + m * 0.13f),
    )
    drawCircle(Color.White, m * 0.065f, Offset(cx, cy - m * 0.09f))
    drawCircle(GiftViolet, m * 0.045f, Offset(cx, cy - m * 0.09f))
}

private fun DrawScope.drawSparkles(t: Float, color: Color = Color.White) {
    repeat(6) { i ->
        val phase = (t + i / 6f) % 1f
        val angle = i * PI / 3 + 0.4
        val r = size.minDimension * (0.36f + 0.12f * phase)
        val p = Offset(center.x + (r * cos(angle)).toFloat(), center.y + (r * sin(angle)).toFloat())
        drawCircle(color.copy(alpha = (1f - phase) * 0.9f), radius = size.minDimension * 0.025f * (1f - phase), center = p)
    }
}

/** Feuille de choix d'un cadeau, avec le solde de jetons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GiftSheet(
    gifts: List<GiftOffer>,
    balance: Int?,
    peerName: String,
    onPick: (GiftOffer) -> Unit,
    onDismiss: () -> Unit,
    sendCompliment: (suspend (String) -> Unit)? = null,
    onComplimentSent: () -> Unit = {},
) {
    var showCompliments by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val sheet = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { !busy },
    )
    ModalBottomSheet(onDismissRequest = { if (!busy) onDismiss() }, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.gift_offer_to, peerName), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                CoinChip(balance)
            }
            Row(Modifier.fillMaxWidth()) {
                listOf(R.string.gift_tab, R.string.compliments_tab).forEachIndexed { index, title ->
                    val selected = showCompliments == (index == 1)
                    Tab(
                        selected = selected,
                        enabled = !busy,
                        onClick = { showCompliments = index == 1 },
                        modifier = Modifier.weight(1f).background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                            CircleShape,
                        ),
                        selectedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        text = { Text(stringResource(title)) },
                    )
                }
            }
            if (showCompliments) {
                val enabled = sendCompliment != null && !busy
                fun choose(key: String) {
                    if (busy || sendCompliment == null) return
                    busy = true
                    feedback = null
                    scope.launch {
                        try {
                            sendCompliment(key)
                            if (key == "remove") feedback = AppText.get(R.string.compliment_removed)
                            else {
                                onDismiss()
                                onComplimentSent()
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            feedback = when {
                                e is ApiException && e.code == 412 -> AppText.get(R.string.compliment_need_exchange)
                                e is ApiException && e.code == 429 && e.retrySeconds != null ->
                                    AppText.get(R.string.compliment_wait, (e.retrySeconds.coerceIn(1L, 3600L) + 59) / 60)
                                else -> e.toUserMessage()
                            }
                        } finally {
                            busy = false
                        }
                    }
                }
                Text(feedback ?: stringResource(if (sendCompliment == null) R.string.astral_unavailable
                    else R.string.compliment_body), style = MaterialTheme.typography.bodyMedium)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 3,
                ) {
                    compliments.forEach { (key, title) ->
                        val badge = emblem(key)
                        Surface(
                            onClick = { choose(key) }, enabled = enabled,
                            shape = RoundedCornerShape(20.dp),
                            color = badge.color.copy(alpha = .13f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(Modifier.padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Medallion(badge, Modifier.size(66.dp))
                                Text(stringResource(title), style = MaterialTheme.typography.labelLarge,
                                    textAlign = TextAlign.Center, minLines = 2)
                            }
                        }
                    }
                }
                TextButton(onClick = { choose("remove") }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.compliment_remove))
                }
            } else {
                if (gifts.isEmpty()) {
                    Text(stringResource(R.string.gift_catalog_unavailable), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    maxItemsInEachRow = 4,
                ) {
                    gifts.forEach { gift ->
                        val affordable = balance == null || balance >= gift.coins
                        Surface(
                            onClick = { onPick(gift) },
                            enabled = affordable,
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.weight(1f).graphicsLayer { alpha = if (affordable) 1f else 0.45f },
                        ) {
                            Column(Modifier.padding(vertical = 12.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                GiftVisual(gift.id, 60.dp)
                                Text(giftLabel(gift.id), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                Spacer(Modifier.height(4.dp))
                                CoinChip(gift.coins)
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.gift_tokens_note, peerName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun CoinChip(amount: Int?, modifier: Modifier = Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.coinContainer, modifier = modifier) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Toll, contentDescription = stringResource(R.string.tokens), tint = MaterialTheme.colorScheme.coin, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(amount?.toString() ?: "…", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.coin)
        }
    }
}

/** Couleur dominante de chaque cadeau (halo, rayons, onde de choc). */
private fun giftTint(id: String) = when (id) {
    "rose", "heart", "kiss" -> GiftPink
    "star", "crown" -> MatchoAmber
    "fire" -> Color(0xFFFF6D00)
    "diamond" -> Color(0xFF4FC3F7)
    "rocket" -> GiftViolet
    else -> GiftViolet
}

/**
 * Animation plein écran d'un cadeau (envoi, réception ou nouvel appui sur la bulle) :
 * fond teinté, rayons de lumière tournants, deux ondes de choc, cadeau en ressort qui flotte,
 * deux gerbes de confettis (cercles, étoiles, losanges) soumises à la gravité, légende qui glisse.
 */
@Composable
fun GiftCelebration(giftId: String, caption: String, onDone: () -> Unit) {
    Celebration(giftId, caption, null, onDone)
}

@Composable
internal fun ComplimentCelebration(key: String, mine: Boolean, peer: String, onDone: () -> Unit) {
    Celebration(key, complimentCaption(key, mine, peer), emblem(key), onDone)
}

@Composable
private fun Celebration(giftId: String, caption: String, badge: Emblem?, onDone: () -> Unit) {
    val inspection = LocalInspectionMode.current
    val tint = badge?.color ?: giftTint(giftId)
    val enter = remember { Animatable(if (inspection) 1f else 0f) }   // ressort du cadeau
    val burst = remember { Animatable(if (inspection) 0.45f else 0f) } // première gerbe
    val burst2 = remember { Animatable(if (inspection) 0.25f else 0f) } // seconde gerbe
    val rings = remember { Animatable(if (inspection) 0.5f else 0f) }
    val fade = remember { Animatable(1f) }                              // fondu de sortie
    val particles = remember {
        List(56) {
            Particle(
                angle = Random.nextFloat() * 2 * PI.toFloat(),
                speed = 0.45f + Random.nextFloat() * 0.75f,
                color = Random.nextInt(5),
                shape = Random.nextInt(3),
                size = 0.6f + Random.nextFloat() * 0.9f,
                spin = (Random.nextFloat() - 0.5f) * 1_080f,
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "celebration")
    val rays = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(9_000, easing = LinearEasing)), label = "rays")
    val float = transition.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(1_100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "float",
    )
    LaunchedEffect(giftId) {
        if (inspection) return@LaunchedEffect
        launch { enter.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 220f)) }
        launch { rings.animateTo(1f, tween(1_300, easing = FastOutSlowInEasing)) }
        launch { burst.animateTo(1f, tween(1_700, easing = LinearEasing)) }
        launch {
            delay(450.milliseconds)
            burst2.animateTo(1f, tween(1_700, easing = LinearEasing))
        }
        delay(2_600.milliseconds)
        fade.animateTo(0f, tween(320))
        onDone()
    }
    val colors = listOf(tint, GiftPink, MatchoAmber, GiftViolet, Color.White)
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fade.value }
            .background(Brush.radialGradient(listOf(tint.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.78f))))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDone),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val origin = Offset(center.x, center.y - size.minDimension * 0.08f)
            val reveal = enter.value.coerceIn(0f, 1f)
            // Rayons de lumière tournants
            rotate(rays.value, origin) {
                val r = size.maxDimension * 0.75f
                repeat(12) { i ->
                    val a0 = i * (2 * PI / 12)
                    val a1 = a0 + PI / 22
                    val ray = Path().apply {
                        moveTo(origin.x, origin.y)
                        lineTo(origin.x + (r * cos(a0)).toFloat(), origin.y + (r * sin(a0)).toFloat())
                        lineTo(origin.x + (r * cos(a1)).toFloat(), origin.y + (r * sin(a1)).toFloat())
                        close()
                    }
                    drawPath(ray, Brush.radialGradient(listOf(tint.copy(alpha = 0.32f * reveal), Color.Transparent), origin, r))
                }
            }
            // Halo central
            drawCircle(
                Brush.radialGradient(listOf(tint.copy(alpha = 0.6f * reveal), Color.Transparent), origin, size.minDimension * 0.42f),
                radius = size.minDimension * 0.42f, center = origin,
            )
            // Ondes de choc
            listOf(0f, 0.22f).forEach { delayFraction ->
                val p = ((rings.value - delayFraction) / (1f - delayFraction)).coerceIn(0f, 1f)
                if (p > 0f && p < 1f) {
                    drawCircle(
                        Color.White.copy(alpha = (1f - p) * 0.7f),
                        radius = size.minDimension * (0.12f + 0.5f * p),
                        center = origin,
                        style = Stroke(width = 10f * (1f - p) + 1f),
                    )
                }
            }
            // Confettis : deux gerbes, trajectoire balistique, rotation propre
            listOf(burst.value to 0, burst2.value to 1).forEach { (p, wave) ->
                if (p <= 0f || p >= 1f) return@forEach
                particles.forEachIndexed { index, particle ->
                    if (index % 2 != wave) return@forEachIndexed
                    val reach = size.minDimension * 0.62f * particle.speed
                    val travel = 1f - (1f - p) * (1f - p) // décélération
                    val gravity = size.minDimension * 0.35f * p * p
                    val pos = Offset(
                        origin.x + cos(particle.angle) * reach * travel,
                        origin.y + sin(particle.angle) * reach * travel + gravity,
                    )
                    val alpha = (1f - p).coerceIn(0f, 1f)
                    val color = colors[particle.color].copy(alpha = alpha)
                    val s = 9f * particle.size * (1f - p * 0.4f)
                    rotate(particle.spin * p, pos) {
                        when (particle.shape) {
                            0 -> drawCircle(color, s, pos)
                            1 -> drawPath(starPath(pos, s * 1.6f), color)
                            else -> drawRect(color, Offset(pos.x - s, pos.y - s * 0.45f), Size(s * 2f, s * 0.9f))
                        }
                    }
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            val motion = Modifier.graphicsLayer {
                scaleX = enter.value
                scaleY = enter.value
                rotationZ = (1f - enter.value.coerceIn(0f, 1f)) * -25f
                translationY = float.value * 10.dp.toPx() * enter.value.coerceIn(0f, 1f)
            }
            if (badge == null) GiftVisual(giftId, 230.dp, motion)
            else Medallion(badge, motion.size(210.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                caption,
                style = LogoStyle.copy(fontSize = MaterialTheme.typography.headlineMedium.fontSize, fontWeight = FontWeight.ExtraBold, brush = MaterialTheme.colorScheme.lettering),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp).graphicsLayer {
                    val t = enter.value.coerceIn(0f, 1f)
                    alpha = t
                    translationY = (1f - t) * 40.dp.toPx()
                },
            )
        }
    }
}

private fun starPath(c: Offset, r: Float) = Path().apply {
    for (i in 0 until 10) {
        val radius = if (i % 2 == 0) r else r * 0.45f
        val a = -PI / 2 + i * PI / 5
        val x = c.x + (radius * cos(a)).toFloat()
        val y = c.y + (radius * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private class Particle(val angle: Float, val speed: Float, val color: Int, val shape: Int, val size: Float, val spin: Float)

@Composable
fun GiftIcon(modifier: Modifier = Modifier) =
    Icon(Icons.Rounded.CardGiftcard, contentDescription = stringResource(R.string.gift_give), modifier = modifier)

@Preview
@Composable
private fun GiftsPreview() {
    MyMatchappTheme(darkTheme = true) {
        FlowRow(
            Modifier.background(MaterialTheme.colorScheme.background).padding(16.dp).clip(RoundedCornerShape(16.dp)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            maxItemsInEachRow = 4,
        ) {
            listOf("rose", "star", "kiss", "fire", "heart", "diamond", "crown", "rocket").forEach { GiftVisual(it, 72.dp) }
        }
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 640)
@Composable
private fun GiftCelebrationPreview() {
    MyMatchappTheme(darkTheme = true) {
        GiftCelebration("crown", "nour t'offre : Couronne !") {}
    }
}
