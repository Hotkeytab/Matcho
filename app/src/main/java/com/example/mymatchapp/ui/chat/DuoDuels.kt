package com.example.mymatchapp.ui.chat

import androidx.compose.ui.geometry.Offset
import kotlin.math.*

/**
 * Duels joués par les deux membres à travers leurs compagnons. Chacun choisit en secret ; le serveur révèle
 * les deux coups ensemble. Celui qui lance tient le premier rôle : tireur, cacheur de bonbon, celui qui se
 * cache, lanceur de boule de neige. Pour rejouer avec les rôles inversés, l'autre relance depuis le menu.
 */
internal const val TAPS = -1
internal const val TAP_MILLIS = 5_000L
internal const val MAX_TAPS = 99
internal const val WAVE_QUESTIONS = 30

/** Mains du chifoumi : 0 pierre, 1 feuille, 2 ciseaux. */
internal val hands = listOf("✊", "✋", "✌️")

/**
 * Manche révélée. [started] : c'est moi qui l'ai lancée. Pour wave, [icons] donne les deux réponses
 * affichées (« ☕|🍵 », la mienne d'abord).
 */
internal fun duelPlay(game: DuoGame, mineMove: Int, theirMove: Int, started: Boolean, icons: String = "") =
    Play("game", icon = icons, mine = started, duration = game.duration, game = game,
        seed = mineMove.coerceIn(0, MAX_TAPS) * 100 + theirMove.coerceIn(0, MAX_TAPS), duel = true)

internal fun Play.move(mine: Boolean) = if (mine) seed / 100 else seed % 100

/** Réponse de Même longueur d'onde (0 ou 1) et numéro de question à partir du coup. */
internal fun waveAnswer(move: Int) = move % 2
internal fun waveQuestion(move: Int) = move / 2

/** 1 gagné, -1 perdu, 0 égalité, 2 gagné ensemble (même longueur d'onde). */
internal fun Play.duelOutcome(mine: Boolean): Int {
    val a = move(mine)
    val b = move(!mine)
    val first = starts(mine)
    fun win(c: Boolean) = if (c) 1 else -1
    return when (game) {
        DuoGame.Rps -> when ((a - b + 3) % 3) { 1 -> 1; 0 -> 0; else -> -1 }
        // Le tireur marque si le gardien plonge ailleurs.
        DuoGame.Penalty -> win(if (first) a != b else a == b)
        // Le bonbon ou la cachette sont trouvés si l'autre choisit pareil.
        DuoGame.Candy, DuoGame.Hide -> win(if (first) a != b else a == b)
        // La boule touche si l'esquive est du même côté que le tir.
        DuoGame.Snow -> win(if (first) a == b else a != b)
        DuoGame.Wave -> if (waveAnswer(a) == waveAnswer(b)) 2 else 0
        DuoGame.Arm -> a.compareTo(b).sign
        else -> 0
    }
}

private fun Play.resultMood(mine: Boolean) = when (duelOutcome(mine)) {
    1 -> "boogie"
    -1 -> "sad"
    2 -> "love"
    else -> "haha"
}

private fun DuoGame.duelGap() = when (this) {
    DuoGame.Penalty, DuoGame.Snow -> 1.25f
    DuoGame.Arm -> .42f
    else -> .62f
}

/** Décalage vertical d'un couloir (0 haut, 1 milieu, 2 bas). */
private fun lane(i: Int, size: Float) = (i - 1) * size * .55f

/** Trois cachettes sur la largeur de l'arène, coins haut gauche. */
private fun spot(i: Int, bounds: Offset) = Offset(bounds.x * (.12f + .38f * i), bounds.y * .16f)

internal fun duelPosition(play: Play, t: Float, mine: Boolean, origin: Offset, bounds: Offset, size: Float): Offset {
    val game = play.game ?: return origin
    val dir = if (mine) 1f else -1f
    val arena = Offset(bounds.x / 2 + dir * size * game.duelGap(), bounds.y * .43f)
    val approach = min(1f, min(t * 6f, (1 - t) * 7f)).coerceAtLeast(0f)
    val first = play.starts(mine)
    val m = play.move(mine)
    val target = when (game) {
        DuoGame.Penalty -> if (first) arena else arena + Offset(0f, lane(m, size) * ease(t, .42f, .54f))
        DuoGame.Snow -> if (first) arena else arena + Offset(0f, lane(m, size) * ease(t, .3f, .42f))
        DuoGame.Hide -> {
            val below = spot(m, bounds) + Offset(0f, size * .8f)
            if (first) lerp(arena, spot(m, bounds), ease(t, .12f, .3f))
            else lerp(arena, below, ease(t, .4f, .58f))
        }
        DuoGame.Arm -> {
            // Le gagnant pousse : les deux glissent vers le perdant.
            val toward = when (play.duelOutcome(true)) { 1 -> -1f; -1 -> 1f; else -> 0f }
            val push = size * .3f * ease(t, .3f, .75f) * toward
            arena + Offset(push + size * .04f * sin(t * 70f) * window(t, .25f, .75f), 0f)
        }
        DuoGame.Wave -> if (play.duelOutcome(mine) == 2)
            arena - Offset(dir * size * .25f * ease(t, .5f, .62f), size * .1f * abs(sin(t * 20f)) * window(t, .6f, .95f))
            else arena
        DuoGame.Candy -> arena
        else -> arena + Offset(0f, -size * .08f * abs(sin(t * 12f)) * window(t, .6f, .95f))
    }
    val result = origin + (target - origin) * approach
    return Offset(result.x.coerceIn(0f, bounds.x), result.y.coerceIn(0f, bounds.y))
}

internal fun duelMood(play: Play, t: Float, mine: Boolean): String {
    val first = play.starts(mine)
    val reveal = when (play.game) {
        DuoGame.Penalty -> .55f
        DuoGame.Hide -> .66f
        DuoGame.Snow -> .6f
        DuoGame.Arm -> .76f
        else -> .58f
    }
    if (t >= reveal) return play.resultMood(mine)
    return when (play.game) {
        DuoGame.Rps -> if (t < .5f) "think" else "wow"
        DuoGame.Penalty -> if (first) (if (t < .3f) "think" else "like") else (if (t < .42f) "think" else "wow")
        DuoGame.Candy -> if (first) "tease" else "think"
        DuoGame.Hide -> if (first) "hide" else (if (t < .38f) "hide" else "think")
        DuoGame.Snow -> if (first) (if (t < .35f) "think" else "like") else (if (t < .3f) "think" else "wow")
        DuoGame.Wave -> "think"
        DuoGame.Arm -> "drag"
        else -> ""
    }
}

internal fun duelTilt(play: Play, t: Float, mine: Boolean): Float {
    val dir = if (mine) 1f else -1f
    return when (play.game) {
        DuoGame.Penalty -> if (!play.starts(mine)) (play.move(mine) - 1) * 32f * window(t, .42f, .8f) else 0f
        DuoGame.Arm -> -dir * 12f * window(t, .2f, .76f) +
            (if (play.duelOutcome(mine) < 0) dir * 26f * window(t, .76f, .97f) else 0f)
        DuoGame.Snow -> if (play.duelOutcome(mine) < 0 && !play.starts(mine)) 8f * sin(t * 60f) * window(t, .6f, .95f) else 0f
        else -> 0f
    }
}

internal fun duelAlpha(play: Play, t: Float, mine: Boolean): Float {
    if (play.game != DuoGame.Hide || !play.starts(mine)) return 1f
    // Caché derrière sa cachette jusqu'à la révélation.
    return 1f - .82f * window(t, .24f, .7f)
}

internal fun duelProps(play: Play, t: Float, at: (Boolean) -> Offset, bounds: Offset, size: Float): List<Prop> {
    val game = play.game ?: return emptyList()
    fun center(mine: Boolean) = at(mine) + Offset(size / 2, size / 2)
    fun head(mine: Boolean) = center(mine) - Offset(0f, size * .7f)
    fun feet(mine: Boolean) = center(mine) + Offset(0f, size * .32f)
    val s = play.mine          // côté de celui qui a lancé
    val o = !play.mine
    val outcome = play.duelOutcome(true)
    val winner = outcome > 0   // côté gagnant quand il y en a un (true = moi)
    return buildList {
        when (game) {
            DuoGame.Rps -> {
                for (side in listOf(true, false)) {
                    if (t in .15f..0.5f) add(Prop("✊", head(side) - Offset(0f, size * .12f * abs(sin((t - .15f) * 27f)))))
                    else if (t in .5f..0.96f) add(Prop(hands[play.move(side) % 3], head(side), scale = 1.15f,
                        alpha = 1f - ease(t, .9f, .96f)))
                }
                if (outcome == 0) add(Prop("🤝", lerp(head(true), head(false), .5f), alpha = window(t, .62f, .96f)))
                else add(Prop("🎉", head(winner) - Offset(0f, size * .4f), alpha = window(t, .62f, .96f)))
            }
            DuoGame.Penalty -> {
                val keeperDir = if (o) 1f else -1f
                // Le but reste fixe pendant que le gardien plonge.
                val goal = center(o) + Offset(keeperDir * size * .5f, -lane(play.move(o), size) * ease(t, .42f, .54f))
                add(Prop("🥅", goal, alpha = window(t, .08f, .97f), scale = 2.4f))
                val aim = goal + Offset(0f, lane(play.move(s), size))
                val scored = play.duelOutcome(s) > 0
                when {
                    t in .14f..0.3f -> add(Prop("⚽", feet(s) + Offset(-keeperDir * size * .15f, 0f)))
                    t in .3f..0.52f -> {
                        val u = ease(t, .3f, .52f)
                        add(Prop("⚽", lerp(feet(s), aim, u) - Offset(0f, size * .35f * sin(u * PI.toFloat())), t * 1080f))
                    }
                    t in .52f..0.95f -> add(Prop("⚽", if (scored) aim else center(o), scale = if (scored) .9f else 1f))
                }
                if (scored) add(Prop("🎉", head(s) - Offset(0f, size * .3f), alpha = window(t, .58f, .96f)))
                else add(Prop("🧤", head(o), alpha = window(t, .56f, .96f)))
            }
            DuoGame.Candy -> {
                val hidden = play.move(s)
                val guess = play.move(o)
                val towardGuesser = if (o) 1f else -1f
                for (hand in 0..1) {
                    // 0 = main de gauche à l'écran, 1 = main de droite.
                    val p = center(s) + Offset((hand * 2 - 1) * size * .42f + towardGuesser * size * .1f, -size * .1f)
                    val shake = Offset(0f, size * .05f * sin(t * 40f + hand) * window(t, .12f, .45f))
                    val icon = when {
                        t < .58f -> if (hand == 0) "🤛" else "🤜"
                        hand == hidden -> "🍬"
                        else -> "💨"
                    }
                    if (t in .12f..0.96f) add(Prop(icon, p + shake, scale = if (icon == "🍬") 1.2f else 1f))
                    if (hand == guess) add(Prop("👇", p - Offset(0f, size * .5f), alpha = window(t, .42f, .7f), scale = .8f))
                }
                add(Prop("❓", head(o), alpha = window(t, .14f, .42f)))
                add(Prop(if (play.duelOutcome(o) > 0) "🎉" else "😜", head(if (play.duelOutcome(o) > 0) o else s),
                    alpha = window(t, .62f, .96f)))
            }
            DuoGame.Hide -> {
                val spots = listOf("💬", "❤️", "🎁")
                for (i in 0..2) add(Prop(spots[i], spot(i, bounds) + Offset(size / 2, size / 2),
                    alpha = window(t, .08f, .95f), scale = 2.3f))
                add(Prop("🙈", head(o), alpha = window(t, .12f, .38f)))
                val found = play.duelOutcome(o) > 0
                add(Prop(if (found) "❗" else "❓", head(o), alpha = window(t, .62f, .9f), scale = 1.2f))
                if (!found) add(Prop("😜", head(s), alpha = window(t, .7f, .95f)))
                else add(Prop("🎉", head(o) - Offset(0f, size * .4f), alpha = window(t, .7f, .95f)))
            }
            DuoGame.Snow -> {
                val towardDodger = if (o) 1f else -1f
                // Visée fixe dans le couloir choisi par le lanceur, quel que soit le côté où l'autre esquive.
                val target = center(o) + Offset(0f, lane(play.move(s), size) - lane(play.move(o), size) * ease(t, .3f, .42f))
                val hit = play.duelOutcome(s) > 0
                if (t in .35f..0.6f) {
                    val u = ease(t, .35f, .6f)
                    add(Prop("⚪", lerp(center(s), target, u) - Offset(0f, size * .4f * sin(u * PI.toFloat())), scale = .6f))
                } else if (!hit && t in .6f..0.8f) {
                    add(Prop("⚪", target + Offset(towardDodger * size * 1.2f * ease(t, .6f, .8f), 0f),
                        alpha = 1f - ease(t, .7f, .8f), scale = .6f))
                }
                if (hit) add(Prop("❄️", center(o), alpha = window(t, .6f, .8f), scale = 1.5f))
                add(Prop(if (hit) "🎯" else "😆", head(if (hit) s else o), alpha = window(t, .64f, .96f)))
            }
            DuoGame.Wave -> {
                val icons = play.icon.split('|')
                for (side in listOf(true, false)) {
                    add(Prop("💭", head(side), alpha = window(t, .14f, .32f)))
                    icons.getOrNull(if (side) 0 else 1)?.takeIf { it.isNotBlank() }?.let {
                        add(Prop(it, head(side), alpha = window(t, .32f, .95f), scale = 1.15f))
                    }
                }
                val middle = lerp(head(true), head(false), .5f) - Offset(0f, size * .4f)
                add(Prop(if (outcome == 2) "💞" else "🤷", middle, alpha = window(t, .6f, .96f), scale = if (outcome == 2) 1.5f else 1.1f))
            }
            DuoGame.Arm -> {
                val middle = lerp(center(true), center(false), .5f)
                add(Prop("💪", middle + Offset(size * .05f * sin(t * 70f), 0f), alpha = window(t, .15f, .8f), scale = 1.2f))
                for (side in listOf(true, false)) add(Prop(play.move(side).toString(), head(side), alpha = window(t, .2f, .95f)))
                if (outcome == 0) add(Prop("🤝", middle, alpha = window(t, .78f, .96f)))
                else {
                    add(Prop("🏆", head(winner) - Offset(0f, size * .4f), alpha = window(t, .78f, .96f)))
                    add(Prop("💫", head(!winner) - Offset(0f, size * .3f), t * 360f, window(t, .78f, .96f), .8f))
                }
            }
            else -> Unit
        }
    }
}
