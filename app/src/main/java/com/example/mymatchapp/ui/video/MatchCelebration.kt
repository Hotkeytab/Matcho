package com.example.mymatchapp.ui.video

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mymatchapp.data.api.MemberCard
import com.example.mymatchapp.ui.components.GradientButton
import com.example.mymatchapp.ui.home.Avatar
import com.example.mymatchapp.ui.theme.LogoStyle
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoBlush
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoEmber
import com.example.mymatchapp.ui.theme.MyMatchappTheme
import kotlin.random.Random
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

private data class Confetti(val x: Float, val speed: Float, val size: Float, val sway: Float, val color: Color, val phase: Float)

/**
 * « C'est un match ! » : voile aurore, pluie de confettis, avatar du partenaire qui rebondit
 * dans un anneau dégradé avec un cœur battant.
 */
@Composable
fun MatchCelebration(peer: MemberCard, onContinue: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    val preview = LocalInspectionMode.current
    val entrance = remember { Animatable(if (preview) 1f else 0f) }
    val spring = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(peer.id) {
        if (preview) return@LaunchedEffect
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        entrance.snapTo(0f)
        entrance.animateTo(1f, spring)
    }
    val transition = rememberInfiniteTransition(label = "celebration")
    val fall = transition.animateFloat(0f, 1f, infiniteRepeatable(tween(4_000, easing = LinearEasing)), label = "fall")
    val beat = transition.animateFloat(1f, 1.18f, infiniteRepeatable(tween(520), RepeatMode.Reverse), label = "beat")
    val confetti = remember {
        val palette = listOf(MatchoRaspberryDeep, MatchoAmber, MatchoEmber, MatchoBlush, Color.White)
        List(70) {
            Confetti(
                x = Random.nextFloat(), speed = 0.6f + Random.nextFloat() * 0.8f, size = 4f + Random.nextFloat() * 7f,
                sway = Random.nextFloat() * 30f, color = palette.random(), phase = Random.nextFloat(),
            )
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xE61C0F24), Color(0xF24A2347), Color(0xE61C0F24))))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Canvas(Modifier.fillMaxSize()) {
            confetti.forEach { c ->
                val progress = (fall.value * c.speed + c.phase) % 1f
                val y = progress * (size.height + 40f) - 20f
                val x = c.x * size.width + kotlin.math.sin((progress * 6f + c.phase * 6f).toDouble()).toFloat() * c.sway
                drawCircle(c.color.copy(alpha = 0.9f), radius = c.size, center = Offset(x, y))
            }
        }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterVertically),
        ) {
            Text(
                stringResource(R.string.match_title),
                style = LogoStyle.copy(brush = Brush.linearGradient(MatchoGradients.Match)),
                textAlign = TextAlign.Center,
                modifier = Modifier.graphicsLayer {
                    val e = entrance.value
                    scaleX = 0.6f + 0.4f * e
                    scaleY = 0.6f + 0.4f * e
                    alpha = e.coerceIn(0f, 1f)
                },
            )
            Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.graphicsLayer {
                val e = entrance.value
                translationY = (1f - e) * 200f
                alpha = e.coerceIn(0f, 1f)
            }) {
                Avatar(peer.username, size = 140.dp)
                Box(
                    Modifier
                        .size(48.dp)
                        .graphicsLayer { scaleX = beat.value; scaleY = beat.value }
                        .background(MatchoGradients.brand(), androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Rounded.Favorite, null, tint = Color.White) }
            }
            Text(
                stringResource(R.string.match_body, peer.username),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Row(Modifier.fillMaxWidth()) {
                GradientButton(
                    text = stringResource(R.string.match_continue),
                    onClick = onContinue,
                    brush = Brush.linearGradient(MatchoGradients.Match),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Preview(showSystemUi = true)
@Composable
private fun CelebrationPreview() {
    MyMatchappTheme(darkTheme = true) {
        MatchCelebration(MemberCard(id = 2, username = "lina", age = 24), onContinue = {})
    }
}

// Les signes alternent feu, terre, air, eau. L’ordre ne change pas la célébration.
internal fun elementSymbol(first: Int, second: Int): String {
    val a = first.mod(4)
    val b = second.mod(4)
    return when (minOf(a,b)*4 + maxOf(a,b)) {
        0 -> "🎆"
        1 -> "🌋"
        2 -> "🔥"
        3 -> "💗"
        5 -> "🌿"
        6 -> "🌸"
        7 -> "🌱"
        10 -> "✨"
        11 -> "🌈"
        else -> "🫧"
    }
}
