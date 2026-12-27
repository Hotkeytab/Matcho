package com.example.mymatchapp.ui.chat

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.example.mymatchapp.R

/** Trois points qui rebondissent l'un après l'autre (vague), comme les messageries. */
@Composable
internal fun TypingDots(color: Color, modifier: Modifier = Modifier, dot: Dp = 5.dp) {
    val wave = rememberInfiniteTransition(label = "typing")
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(dot * .6f), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { index ->
            val phase by wave.animateFloat(
                initialValue = 0f, targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    keyframes {
                        durationMillis = 1200
                        0f at 0
                        1f at 300 using FastOutSlowInEasing
                        0f at 600 using FastOutSlowInEasing
                        0f at 1200
                    },
                    initialStartOffset = StartOffset(index * 160),
                ),
                label = "dot$index",
            )
            Box(Modifier.size(dot).graphicsLayer {
                translationY = -phase * dot.toPx() * .9f
                alpha = .45f + .55f * phase
            }.background(color, CircleShape))
        }
    }
}

/** Sous-titre « écrit… » de la barre de conversation, annoncé poliment par TalkBack. */
@Composable
internal fun TypingLabel(modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val typing = stringResource(R.string.typing_description)
    Row(
        modifier.semantics(mergeDescendants = true) {
            contentDescription = typing
            liveRegion = LiveRegionMode.Polite
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.typing_label), style = MaterialTheme.typography.labelMedium, color = color)
        TypingDots(color, Modifier.padding(top = 2.dp), dot = 4.dp)
    }
}
