package com.example.mymatchapp.ui.chat

import androidx.compose.runtime.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import com.example.mymatchapp.R
import kotlin.math.*

internal enum class PetAction(val code: String, val label: Int, val icon: String, val mood: String) {
    Hug("hug", R.string.duo_hug, "🤗", "love"),
    Rose("rose", R.string.duo_rose, "🌹", "dream"),
    Tease("tease", R.string.duo_tease, "😜", "tease"),
    Miss("miss", R.string.duo_miss, "🥺", "miss"),
    Coffee("coffee", R.string.duo_coffee, "☕", "purr"),
    Tickle("tickle", R.string.duo_tickle, "🫧", "giggle")
}

/** Une scène du duo. Pour un jeu, [mine] indique qui l'a lancé et [seed] fixe l'issue, identique sur les deux écrans. */
internal data class Play(val mood: String, val icon: String = "", val mine: Boolean = true,
                         val both: Boolean = true, val duration: Int = 2550,
                         val game: DuoGame? = null, val seed: Int = 0,
                         /** Manche jouée par les deux joueurs : [seed] = mon coup × 100 + celui de l'ami. */
                         val duel: Boolean = false)

internal fun personality(sign: Int) = when (sign) {
    0 -> "boogie"
    1 -> "purr"
    2 -> "giggle"
    3 -> "love"
    4 -> "boss"
    5 -> "think"
    6 -> "dance"
    7 -> "hide"
    8 -> "hello"
    9 -> "like"
    10 -> "wow"
    else -> "dream"
}

internal fun collision(distance: Float, size: Float, speed: Float): Play? = when {
    distance > size * .82f -> null
    speed > size * 8 -> Play("dizzy", "💫")
    else -> Play("love", "💕")
}

/**
 * Manche où je dois choisir mon coup ([move] nul) ou où j'attends celui de l'ami. [invited] : c'est l'ami qui a lancé.
 * Le serveur garde le premier coup secret jusqu'au second ; sans réponse en 30 s la manche expire.
 */
internal data class Duel(val game: DuoGame, val invited: Boolean, val move: Int? = null,
                         /** Même longueur d'onde : numéro de la question posée par celui qui lance. */
                         val question: Int? = null,
                         val since: Long = android.os.SystemClock.uptimeMillis())

internal const val DUEL_MILLIS = 30_000L

@Stable
internal class DuoMotion {
    var duel by mutableStateOf<Duel?>(null)
    var play by mutableStateOf<Play?>(null)
    var sequence by mutableIntStateOf(0)
    var held by mutableStateOf<Boolean?>(null)
    var menu by mutableStateOf(false)
    var activity by mutableIntStateOf(0)
    fun start(value: Play) {
        play = value
        sequence++
    }
    fun touch() {
        activity++
        play = null
        menu = false
    }
    /** Toucher ma mascotte : clin d'œil et menu des interactions (la mascotte de l'ami n'est pas touchable). */
    fun tap(mine: Boolean = true) {
        touch()
        start(Play("wink", "✨", mine, false, 1100))
        menu = true
    }
}

/** Gestes sur ma mascotte uniquement : appui, appui long, caresse, chatouilles, tourbillon, lancer contre l'ami. */
internal fun Modifier.petTouch(motion: DuoMotion, bounds: Offset,
                               position: () -> Offset, other: () -> Offset, move: (Offset) -> Unit) =
    pointerInput(bounds, motion) {
        val mine = true
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            motion.touch()
            val initial = position()
            val sizePx = size.width.toFloat()
            val head = down.position.y < size.height * .57f
            var delta = Offset.Zero
            var travel = 0f
            var turns = 0
            var direction = 0f
            var dragging = false
            var velocity = 0f
            var last = down.uptimeMillis
            var held = false
            try {
                while (true) {
                    val remaining = viewConfiguration.longPressTimeoutMillis - (last - down.uptimeMillis)
                    val event = if (held || dragging) awaitPointerEvent() else
                        withTimeoutOrNull(remaining.coerceAtLeast(1L)) { awaitPointerEvent() }
                    if (event == null) {
                        held = true
                        motion.held = mine
                        continue
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (change.isConsumed) break
                    val step = change.positionChange()
                    change.consume()
                    if (!change.pressed) {
                        val hit = if (dragging) collision((position() - other()).getDistance(), sizePx,
                            if (change.uptimeMillis - last > 130) 0f else velocity) else null
                        when {
                            hit != null -> { move(initial); motion.start(hit) }
                            turns >= 3 && travel > sizePx * 3 -> { move(initial); motion.start(Play("dizzy","💫",mine,false)) }
                            turns >= 1 && travel > sizePx * .42f -> {
                                move(initial)
                                motion.start(if (head) Play("purr","💕",mine,false) else Play("giggle","😂",mine,false))
                            }
                            held -> motion.start(Play("love","💕",mine,false))
                            !dragging -> motion.tap(mine)
                        }
                        motion.activity++
                        break
                    }
                    velocity = step.getDistance() * 1000 / (change.uptimeMillis - last).coerceAtLeast(1)
                    last = change.uptimeMillis
                    delta += step
                    travel += step.getDistance()
                    val axis = if (abs(step.x) >= abs(step.y)) step.x else step.y
                    if (abs(axis) > 1f) {
                        if (direction * axis < 0) turns++
                        direction = axis
                    }
                    if (delta.getDistance() > viewConfiguration.touchSlop) dragging = true
                    if (dragging) {
                        val point = initial + delta
                        move(Offset(point.x.coerceIn(0f,bounds.x), point.y.coerceIn(0f,bounds.y)))
                    }
                }
            } finally { motion.held = null }
        }
    }

internal fun petPosition(origin: Offset, mine: Boolean, bounds: Offset, size: Float, play: Play?, t: Float): Offset {
    if (play?.game != null) return gamePosition(play, t, mine, origin, bounds, size)
    if (play == null || (!play.both && play.mine != mine)) return origin
    val direction = if (mine) 1 else -1
    val target = Offset(bounds.x / 2 + direction * size * .31f, bounds.y * .43f)
    val approach = min(1f, min(t * 3.5f, (1-t) * 4f)).coerceAtLeast(0f)
    val amount = when {
        !play.both -> 0f
        play.mood == "sleep" -> (t * 3).coerceAtMost(1f)
        play.mood in listOf("love","hello","dizzy","purr") -> approach
        else -> 0f
    }
    val bounce = when (play.mood) {
        "hello" -> -abs(sin(t * 24)) * size * .23f
        "dizzy" -> -abs(sin(t * 12)) * size * .32f
        "giggle" -> -abs(sin(t * 28)) * size * .2f
        else -> 0f
    }
    val run = if (play.mood == "giggle") direction * size * .65f * sin(t*6.28f) else 0f
    val result = origin + (target - origin) * amount + Offset(run, bounce)
    return Offset(result.x.coerceIn(0f,bounds.x), result.y.coerceIn(0f,bounds.y))
}
