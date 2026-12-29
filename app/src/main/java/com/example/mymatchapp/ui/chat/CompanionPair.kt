package com.example.mymatchapp.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.astral.Familiar
import com.example.mymatchapp.ui.astral.signs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

private fun Offset.pixels() = IntOffset(x.roundToInt(),y.roundToInt())

@Composable
internal fun CompanionPair(pets: Pair<Int,Int>, motion: DuoMotion, reading: Boolean,
                           send: (suspend (String) -> Unit)?, modifier: Modifier = Modifier) {
    val clock = remember { Animatable(0f) }
    val play = motion.play
    LaunchedEffect(motion.sequence, play) {
        clock.snapTo(0f)
        if (play != null) {
            clock.animateTo(1f, tween(play.duration, easing = LinearEasing))
            if (play.mood != "sleep") motion.play = null
        }
    }
    LaunchedEffect(reading) { if (reading) motion.menu = false }
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var sending by remember { mutableStateOf(false) }
    var floating by remember { mutableStateOf<Pair<String, Offset>?>(null) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val size = 68.dp
        val px = with(density) { size.toPx() }
        val bounds = Offset((constraints.maxWidth-px).coerceAtLeast(0f),
            (constraints.maxHeight-px).coerceAtLeast(0f))
        var mineX by rememberSaveable { mutableFloatStateOf(1f) }
        var mineY by rememberSaveable { mutableFloatStateOf(.23f) }
        var root by remember { mutableStateOf(Offset.Zero) }
        fun base(mine: Boolean) = if (mine) Offset(bounds.x*mineX,bounds.y*mineY)
            else Offset(0f,bounds.y*.23f) // L'ami reste à sa place : on ne le déplace pas.
        fun point(mine: Boolean) = petPosition(base(mine),mine,bounds,px,play,clock.value)
        fun drop(icon: String, p: Offset) {
            // Les emojis ne font réagir que ma mascotte : celle de l'ami ne reçoit pas de gestes locaux.
            val mine = true
            if ((p - point(mine) - Offset(px/2,px/2)).getDistance() < px*.85f) {
                motion.touch()
                motion.start(Play(when (icon) { "❤️" -> "love"; "😂" -> "haha"; "😴" -> "purr"; else -> "wow" },
                    icon,mine,false))
            }
        }
        Box(Modifier.matchParentSize().onGloballyPositioned { root = it.positionInRoot() })
        for (mine in listOf(false,true)) key(mine) {
            val sign = if (mine) pets.first else pets.second
            val label = stringResource(if (mine) R.string.duo_mine else R.string.duo_other) + " · " + signs[sign]
            val active = play?.takeIf { it.both || it.mine == mine }
            val gameMood by remember(play, mine) {
                derivedStateOf { play?.takeIf { it.game != null }?.let { gameMood(it, clock.value, mine) } }
            }
            val mood = gameMood ?: when {
                motion.held == mine -> "purr"
                active?.mood == "write" -> if (mine) "left" else "right"
                active?.mood == "throw" -> if (mine == active.mine) "plane" else "love"
                active?.mood == "hide" -> if (mine == active.mine) "like" else "hide"
                else -> active?.mood.orEmpty()
            }
            // Même créature 3D que la mascotte flottante (repli 2D géré par Familiar).
            // Seule ma mascotte se touche (menu, gestes, déplacement) ; celle de l'ami ne réagit à aucun toucher.
            val touch = if (mine) Modifier
                .semantics {
                    contentDescription = label
                    onClick { motion.tap(); true }
                }
                .petTouch(motion,bounds,{ base(true) },{ base(false) }) { p ->
                    mineX = p.x / max(1f,bounds.x)
                    mineY = p.y / max(1f,bounds.y)
                } else Modifier.semantics { contentDescription = label }
            Familiar(sign, Modifier.absoluteOffset { point(mine).pixels() }.size(size)
                .then(touch)
                .graphicsLayer {
                    val game = play?.takeIf { it.game != null }
                    alpha = (if (reading) .32f else 1f) * (game?.let { gameAlpha(it, clock.value, mine) } ?: 1f)
                    scaleX = if (reading) .68f else if (motion.held == mine) 1.16f else 1f
                    scaleY = scaleX
                    rotationZ = if (game != null) gameTilt(game, clock.value, mine) else when (mood) {
                        "haha" -> (if (mine) 65f else -65f)*sin(clock.value*PI).toFloat()
                        "dizzy" -> 26f*sin(clock.value*25)
                        else -> 0f
                    }
                }, mood = mood, gesture = motion.sequence)
        }
        if (play?.game != null && !reading) {
            // Accessoires du jeu (ballon, corde, bulles…) dessinés en une passe, sans recomposition par image.
            val measurer = rememberTextMeasurer()
            val style = TextStyle(fontSize = 23.sp)
            val layouts = remember(measurer) { mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>() }
            Canvas(Modifier.matchParentSize()) {
                for (prop in gameProps(play, clock.value, ::point, bounds, px)) {
                    if (prop.alpha <= 0f) continue
                    val layout = layouts.getOrPut(prop.icon) { measurer.measure(prop.icon, style) }
                    val half = Offset(layout.size.width / 2f, layout.size.height / 2f)
                    rotate(prop.rotation, prop.center) {
                        scale(prop.scale, prop.center) {
                            drawText(layout, topLeft = prop.center - half, alpha = prop.alpha.coerceIn(0f, 1f))
                        }
                    }
                }
            }
        }
        if (play != null && play.game == null && play.icon.isNotEmpty() && !reading) {
            Text(play.icon, Modifier.absoluteOffset {
                val t = clock.value
                val start = point(play.mine)
                val end = point(!play.mine)
                val fraction = when {
                    !play.both -> 0f
                    play.icon == "⚽" -> .5f-.5f*cos(t*18.85f)
                    play.mood in listOf("throw","dream","hide","plane") -> t
                    else -> .5f
                }
                val hop = if (play.icon == "⚽") abs(sin(t*18.85f)) else sin(t*PI).toFloat()
                (start + (end-start)*fraction + Offset(px*.32f,px*(.1f-.62f*hop))).pixels()
            }.graphicsLayer {
                alpha = if (play.mood == "sleep") 1f else min(1f,(1-clock.value)*5)
                rotationZ = if (play.icon == "⚽") clock.value*720 else 10*sin(clock.value*14)
            }, fontSize = 23.sp)
        }
        if (motion.menu) {
            BackHandler { motion.menu = false }
            DuoMenu(Modifier.align(Alignment.Center), send != null, sending, { motion.menu = false },
                drag = { emoji, position -> floating = emoji to (position-root) },
                games = remember { availableGames() },
                play = { game ->
                    val seed = kotlin.random.Random.nextInt(1000)
                    if (game.interactive) {
                        // Duel : chacun choisit son coup, rien n'est tiré au sort.
                        motion.menu = false
                        motion.duel = Duel(game, invited = false,
                            question = if (game == DuoGame.Wave) kotlin.random.Random.nextInt(WAVE_QUESTIONS) else null)
                    } else if (send == null) {
                        motion.touch()
                        motion.start(game.play(seed, mine = true))
                    } else if (!sending) {
                        sending = true
                        scope.launch {
                            try {
                                send(game.invitation(seed))
                                motion.touch()
                                motion.start(game.play(seed, mine = true))
                            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                            catch (e: Exception) { failure(context, e) }
                            finally { sending = false }
                        }
                    }
                },
                release = { floating?.let { drop(it.first,it.second) }; floating = null },
                cancel = { floating = null }) { action ->
                if (!sending && send != null) {
                    sending = true
                    scope.launch {
                        try {
                            send(action.code)
                            motion.touch()
                            motion.start(Play(action.mood,action.icon))
                        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (e: Exception) { failure(context, e) }
                        finally { sending = false }
                    }
                }
            }
            floating?.let { (icon,p) -> Text(icon,Modifier.absoluteOffset { p.pixels() },fontSize = 24.sp) }
        }
        motion.duel?.let { duel ->
            LaunchedEffect(duel) {
                if (duel.move != null) motion.start(Play("think", duel.game.icon, duration = 2600))
                delay((DUEL_MILLIS - (android.os.SystemClock.uptimeMillis() - duel.since)).coerceAtLeast(0L))
                if (motion.duel == duel) {
                    motion.duel = null
                    if (duel.move != null) android.widget.Toast.makeText(context, R.string.duo_duel_timeout,
                        android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            BackHandler { motion.duel = null }
            DuelCard(Modifier.align(Alignment.Center), duel, sending, { motion.duel = null }) { move ->
                if (send == null) {
                    // Sans partage : l'ami est remplacé par un choix au hasard, visible ici seulement.
                    val theirs = when (duel.game) {
                        DuoGame.Arm -> kotlin.random.Random.nextInt(18, 42)
                        DuoGame.Wave -> waveQuestion(move) * 2 + kotlin.random.Random.nextInt(2)
                        else -> kotlin.random.Random.nextInt(duel.game.choices)
                    }
                    motion.duel = null
                    motion.touch()
                    motion.start(duelPlay(duel.game, move, theirs, started = true, duelIcons(context, duel.game, move, theirs)))
                } else if (!sending) {
                    sending = true
                    scope.launch {
                        try {
                            send("move-${duel.game.code}-$move")
                            // La révélation (done-…) a pu arriver avant la réponse : ne pas recréer l'attente.
                            if (motion.duel == duel) motion.duel = duel.copy(move = move)
                        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (e: Exception) {
                            if ((e as? com.example.mymatchapp.data.api.ApiException)?.code != 409) {
                                if (motion.duel == duel) motion.duel = null
                                failure(context, e)
                            }
                        } finally { sending = false }
                    }
                }
            }
        }
        // Pendant la révélation de Même longueur d'onde, la question reste lisible.
        play?.takeIf { it.duel && it.game == DuoGame.Wave && !reading }?.let { wave ->
            val questions = stringArrayResource(R.array.duo_wave_q)
            questions.getOrNull(waveQuestion(wave.move(true)))?.let {
                Surface(Modifier.align(Alignment.TopCenter).padding(top = 8.dp), shape = RoundedCornerShape(50),
                    tonalElevation = 4.dp) {
                    Text(it, Modifier.padding(horizontal = 14.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Emojis des deux réponses (la mienne d'abord) pour Même longueur d'onde ; vide pour les autres duels. */
internal fun duelIcons(context: android.content.Context, game: DuoGame, mine: Int, theirs: Int): String {
    if (game != DuoGame.Wave) return ""
    val a = context.resources.getStringArray(R.array.duo_wave_a)
    val b = context.resources.getStringArray(R.array.duo_wave_b)
    fun icon(move: Int) = (if (waveAnswer(move) == 0) a else b).getOrNull(waveQuestion(move))?.substringBefore(' ').orEmpty()
    return icon(mine) + "|" + icon(theirs)
}

private class Choice(val icon: String, val label: String)

@Composable
private fun duelChoices(duel: Duel): List<Choice> {
    fun list(vararg items: Pair<String, Int>) = items.map { (icon, label) -> icon to label }
    val fixed = when (duel.game) {
        DuoGame.Rps -> list(hands[0] to R.string.duo_rock, hands[1] to R.string.duo_paper, hands[2] to R.string.duo_scissors)
        DuoGame.Penalty, DuoGame.Snow -> list("⬆️" to R.string.duo_lane_top, "⏺️" to R.string.duo_lane_middle,
            "⬇️" to R.string.duo_lane_bottom)
        DuoGame.Candy -> list("🤛" to R.string.duo_hand_left, "🤜" to R.string.duo_hand_right)
        DuoGame.Hide -> list("💬" to R.string.duo_spot_bubble, "❤️" to R.string.duo_spot_heart, "🎁" to R.string.duo_spot_gift)
        else -> emptyList()
    }
    if (duel.game == DuoGame.Wave) {
        val q = duel.question ?: 0
        return listOf(R.array.duo_wave_a, R.array.duo_wave_b).map { id ->
            val text = stringArrayResource(id).getOrNull(q).orEmpty()
            Choice(text.substringBefore(' '), text.substringAfter(' '))
        }
    }
    return fixed.map { (icon, label) -> Choice(icon, stringResource(label)) }
}

private fun Duel.title(): Int = when (game) {
    DuoGame.Rps -> if (invited) R.string.duo_duel_rps_invited else R.string.duo_duel_rps_first
    DuoGame.Penalty -> if (invited) R.string.duo_duel_penalty_invited else R.string.duo_duel_penalty_first
    DuoGame.Candy -> if (invited) R.string.duo_duel_candy_invited else R.string.duo_duel_candy_first
    DuoGame.Hide -> if (invited) R.string.duo_duel_hide_invited else R.string.duo_duel_hide_first
    DuoGame.Snow -> if (invited) R.string.duo_duel_snow_invited else R.string.duo_duel_snow_first
    DuoGame.Wave -> if (invited) R.string.duo_duel_wave_invited else R.string.duo_duel_wave_first
    else -> if (invited) R.string.duo_duel_arm_invited else R.string.duo_duel_arm_first
}

@Composable
private fun DuelCard(modifier: Modifier, duel: Duel, busy: Boolean, close: () -> Unit, pick: (Int) -> Unit) {
    val closeLabel = stringResource(R.string.action_close)
    Surface(modifier.widthIn(max = 296.dp).padding(6.dp), shape = RoundedCornerShape(26.dp),
        shadowElevation = 8.dp, tonalElevation = 6.dp) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (duel.move != null) R.string.duo_duel_waiting else duel.title()),
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = close) { Text("×",Modifier.clearAndSetSemantics { contentDescription = closeLabel },fontSize = 24.sp) }
            }
            if (duel.game == DuoGame.Wave && duel.move == null) duel.question?.let { q ->
                stringArrayResource(R.array.duo_wave_q).getOrNull(q)?.let {
                    Text(it, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            when {
                duel.move != null -> Text(duel.game.icon, Modifier.padding(bottom = 8.dp), fontSize = 30.sp)
                duel.game.choices == TAPS -> Tapper(busy, pick)
                else -> {
                    val choices = duelChoices(duel)
                    Row {
                        choices.forEachIndexed { i, choice ->
                            TextButton(onClick = {
                                pick(if (duel.game == DuoGame.Wave) (duel.question ?: 0) * 2 + i else i)
                            }, enabled = !busy, modifier = Modifier.weight(1f), contentPadding = PaddingValues(2.dp)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(choice.icon, fontSize = 30.sp)
                                    Text(choice.label, style = MaterialTheme.typography.labelSmall, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Bras de fer : la première tape lance 5 secondes, le total part tout seul à la fin. */
@Composable
private fun Tapper(busy: Boolean, done: (Int) -> Unit) {
    var taps by remember { mutableIntStateOf(0) }
    var started by remember { mutableLongStateOf(0L) }
    var left by remember { mutableIntStateOf((TAP_MILLIS / 1000).toInt()) }
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val finish by rememberUpdatedState(done)
    LaunchedEffect(started) {
        if (started == 0L) return@LaunchedEffect
        while (true) {
            val remaining = TAP_MILLIS - (android.os.SystemClock.uptimeMillis() - started)
            left = ((remaining + 999) / 1000).toInt().coerceAtLeast(0)
            if (remaining <= 0) break
            delay(minOf(remaining, 200L))
        }
        finish(taps.coerceAtMost(MAX_TAPS))
    }
    val scale by animateFloatAsState(if (taps % 2 == 0) 1f else 1.08f, spring(.5f, 900f), label = "Tape")
    Text(stringResource(R.string.duo_taps, taps, left), style = MaterialTheme.typography.labelLarge)
    FilledTonalButton(onClick = {
        if (left <= 0) return@FilledTonalButton
        if (started == 0L) started = android.os.SystemClock.uptimeMillis()
        taps++
        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
    }, enabled = !busy && left > 0, modifier = Modifier.padding(vertical = 6.dp).size(width = 180.dp, height = 72.dp)
        .graphicsLayer { scaleX = scale; scaleY = scale }) {
        Text("💪 " + stringResource(R.string.duo_tap), fontSize = 22.sp)
    }
}

private fun failure(context: android.content.Context, e: Exception) {
    val message = when ((e as? com.example.mymatchapp.data.api.ApiException)?.code) {
        429 -> R.string.duo_wait
        403 -> R.string.duo_disabled
        else -> R.string.duo_error
    }
    android.widget.Toast.makeText(context,message,android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun DuoMenu(modifier: Modifier, remote: Boolean, busy: Boolean, close: () -> Unit,
                    drag: (String,Offset) -> Unit, release: () -> Unit, cancel: () -> Unit,
                    games: List<DuoGame>, play: (DuoGame) -> Unit,
                    select: (PetAction) -> Unit) {
    val closeLabel = stringResource(R.string.action_close)
    Surface(modifier.widthIn(max = 296.dp).padding(6.dp), shape = RoundedCornerShape(26.dp),
        shadowElevation = 8.dp, tonalElevation = 6.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(if (remote) R.string.duo_gestures else R.string.duo_tray),
                    Modifier.weight(1f),style = MaterialTheme.typography.labelLarge)
                TextButton(onClick = close) { Text("×",Modifier.clearAndSetSemantics { contentDescription = closeLabel },fontSize = 24.sp) }
            }
            if (remote) {
                PetAction.entries.chunked(3).forEach { group ->
                    Row {
                        group.forEach { action ->
                            TextButton(onClick = { select(action) },enabled = !busy,modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(2.dp)) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(action.icon,fontSize = 22.sp)
                                    Text(stringResource(action.label),style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider()
            }
            Text(stringResource(if (remote) R.string.duo_play_together else R.string.duo_play_here),
                Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.labelLarge)
            games.chunked(3).forEach { group ->
                Row {
                    group.forEach { game ->
                        TextButton(onClick = { play(game) }, enabled = !busy, modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(2.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(game.icon, fontSize = 22.sp)
                                Text(stringResource(game.label), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                    repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            HorizontalDivider()
            Text(stringResource(R.string.duo_tray),style = MaterialTheme.typography.bodySmall)
            Row {
                for (icon in listOf("❤️","😂","😴","😮")) key(icon) {
                    var origin by remember { mutableStateOf(Offset.Zero) }
                    val end by rememberUpdatedState(release)
                    val move by rememberUpdatedState(drag)
                    Box(Modifier.size(50.dp).onGloballyPositioned { origin = it.positionInRoot() }
                        .pointerInput(icon) {
                            detectDragGestures(onDragEnd = { end() },onDragCancel = cancel) { change, _ ->
                                change.consume()
                                move(icon,origin+change.position)
                            }
                        },contentAlignment = Alignment.Center) { Text(icon,fontSize = 22.sp) }
                }
            }
        }
    }
}

@Composable
internal fun GiftDelivery(mine: Int, peer: Int, outgoing: Boolean, compliment: Boolean, modifier: Modifier) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, tween(2450)) }
    Box(modifier.size(246.dp,84.dp),contentAlignment = Alignment.Center) {
        val direction = if (outgoing) 1 else -1
        val sender = if (outgoing) mine else peer
        val receiver = if (outgoing) peer else mine
        Familiar(sender, Modifier.size(72.dp).graphicsLayer {
            translationX = direction * (84 - 92*progress.value).dp.toPx()
            translationY = -abs(sin(progress.value*18))*9.dp.toPx()
        }, mood = "hello")
        Familiar(receiver, Modifier.size(72.dp).absoluteOffset(x = (-84*direction).dp),
            mood = if (compliment) "hide" else "wow")
        Text(if (compliment) "💗" else "🎁", Modifier.graphicsLayer {
            translationX = direction * (61 - 116*progress.value).dp.toPx()
            translationY = -16.dp.toPx() * sin(progress.value * PI).toFloat()
        }, fontSize = 23.sp)
    }
}
