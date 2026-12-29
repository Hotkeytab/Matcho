package com.example.mymatchapp.ui.astral

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mymatchapp.R
import kotlin.math.*

internal val AstralSession.canPlay: Boolean
    get() = moments && !paused && !panel && sky?.state?.let { !it.hidden && it.mode != 2 } == true

internal data class MomentScene(val icon: String, val mood: String, val title: Int = 0, val peer: Long? = null)

/** Une seule horloge, arrêtée à la disparition de la scène. */
@Composable
internal fun Moment(scene: MomentScene, modifier: Modifier = Modifier, duration: Int = 2900,
                    pets: Pair<Int, Int>? = null, content: @Composable ColumnScope.() -> Unit = {}) {
    val clock = remember(scene) { Animatable(0f) }
    LaunchedEffect(clock) { clock.animateTo(1f, tween(duration, easing = LinearEasing)) }
    Surface(modifier.graphicsLayer {
        val t = clock.value
        alpha = min(t * 9, (1 - t) * 9).coerceIn(0f, 1f)
        translationY = -22.dp.toPx() * (1 - alpha)
        scaleX = .85f + .15f * alpha + .05f * sin(min(1f,t * 5) * PI).toFloat()
        scaleY = scaleX
    }, shape = RoundedCornerShape(26.dp), tonalElevation = 6.dp, shadowElevation = 5.dp) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(154.dp, 58.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val t = clock.value
                    val colors = listOf(Color(0xFFFF326A), Color(0xFFFFA032), Color(0xFFAB67EF))
                    if (scene.title == R.string.moments_voice) {
                        for (i in -9..9) {
                            val x = center.x + i * 7.dp.toPx()
                            val h = (4 + 12 * abs(sin(27*t + i))).dp.toPx()
                            drawLine(colors[abs(i)%3], Offset(x,center.y-h),Offset(x,center.y+h),3.dp.toPx())
                        }
                    } else {
                        repeat(18) { i ->
                            val f = (t * 2 + i % 3 / 3f) % 1f
                            val angle = i * 2.4f
                            val p = center + Offset(cos(angle)*size.width*.48f,sin(angle)*size.height*.48f)*f
                            drawCircle(colors[i%3], (1-f)*3.dp.toPx(), p)
                        }
                    }
                }
                for (side in listOf(-1,1)) {
                    val motion = Modifier.graphicsLayer {
                        val t = clock.value
                        val k = (1 - t * 5).coerceAtLeast(0f)
                        translationX = side * (44 + 32*k).dp.toPx()
                        translationY = -abs(sin(t * 16 + side)) * 6.dp.toPx()
                        rotationZ = side * 12 * cos(13*t)
                    }
                    if (pets != null) Familiar(if (side < 0) pets.first else pets.second,
                        motion.size(42.dp), mood = scene.mood)
                    else if (scene.title == R.string.moments_first || scene.icon == "✍️") {
                        Text(if (scene.icon == "✍️") "✏️" else "⭐", motion.graphicsLayer {
                            translationX = -side * min(1f,clock.value*4) * 44.dp.toPx()
                            alpha = (1-clock.value*3).coerceIn(0f,1f)
                        }, fontSize = 21.sp)
                    }
                }
                Text(scene.icon, Modifier.graphicsLayer {
                    val t = clock.value
                    if (scene.icon == "⚽") {
                        translationX = 34.dp.toPx() * cos(t*16)
                        translationY = -16.dp.toPx() * abs(sin(t*16))
                        rotationZ = t * 720
                    } else {
                        rotationY = 22*sin(t*16)
                        rotationZ = 9*cos(t*17)
                    }
                    val beat = max(0f, sin(t*26))
                    scaleX = (.94f + .24f*beat*beat) * min(1f, t*6)
                    scaleY = scaleX
                }, fontSize = 26.sp)
            }
            if (scene.title != 0) Text(stringResource(scene.title), style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}
