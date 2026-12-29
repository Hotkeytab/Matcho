package com.example.mymatchapp.ui.friends

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.astral.*
import kotlinx.coroutines.delay

/** Observe uniquement le défilement restant au bord de la liste. */
@Composable
internal fun PullGreeting(content: @Composable (Modifier) -> Unit) {
    val session = LocalSky.current
    val enabled = session?.canPlay == true
    val limit = with(LocalDensity.current) { 90.dp.toPx() }
    var pull by remember(enabled) { mutableFloatStateOf(0f) }
    var stars by remember(enabled) { mutableStateOf(false) }
    val connection = remember(limit, enabled, session) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0)
                    pull = (pull + available.y / limit).coerceAtMost(1f)
                return Offset.Zero
            }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0) pull = (pull + available.y / limit).coerceAtLeast(0f)
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull >= .9f) {
                    stars = true
                    session?.react("wow")
                }
                pull = 0f
                return Velocity.Zero
            }
        }
    }
    LaunchedEffect(stars) { if (stars) { delay(1500); stars = false } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        content(if (enabled) Modifier.nestedScroll(connection) else Modifier)
        if (pull > 0f) {
            Canvas(Modifier.size(4.dp, (62 * pull).dp)) {
                drawLine(Color(0xFFFF487B), Offset.Zero, Offset(0f,size.height), 3.dp.toPx())
            }
            Familiar(session?.sky?.state?.sign ?: 0, Modifier.offset(y = (54 * pull).dp).size(48.dp), mood = "wow")
        }
        if (stars) Moment(MomentScene("🌟","wow"), duration = 1500)
    }
}
