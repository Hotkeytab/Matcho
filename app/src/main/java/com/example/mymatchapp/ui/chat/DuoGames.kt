package com.example.mymatchapp.ui.chat

import androidx.compose.ui.geometry.Offset
import com.example.mymatchapp.R
import kotlin.math.*
import kotlin.random.Random

/**
 * Petits jeux à deux entre les compagnons du chat. Tout est calculé à partir du temps de la scène,
 * de celui qui l'a lancée et d'une graine : la même invitation donne la même partie sur les deux écrans.
 */
internal enum class DuoGame(val code: String, val icon: String, val label: Int, val duration: Int,
                            /** Peut sortir dans les scènes automatiques (version animée, sans choix). */
                            val auto: Boolean = true,
                            /** Nombre de choix dans le menu ([TAPS] : tapotage) ; 0 = scène animée seulement. */
                            val choices: Int = 0) {
    Rps("rps", "✌️", R.string.duo_game_rps, 4400, auto = false, choices = 3),
    Penalty("penalty", "🥅", R.string.duo_game_penalty, 4600, auto = false, choices = 3),
    Candy("candy", "🍬", R.string.duo_game_candy, 4400, auto = false, choices = 2),
    Hide("hide", "🙈", R.string.duo_game_hide, 5400, choices = 3),
    Snow("snow", "❄️", R.string.duo_game_snow, 4800, choices = 3),
    Wave("wave", "💞", R.string.duo_game_wave, 4400, auto = false, choices = 2),
    Arm("arm", "💪", R.string.duo_game_arm, 4600, auto = false, choices = TAPS),
    Ball("ball", "⚽", R.string.duo_game_ball, 4800),
    Pong("pong", "🏓", R.string.duo_game_pong, 5200),
    Rope("rope", "🪢", R.string.duo_game_rope, 4600),
    Bubbles("bubbles", "🫧", R.string.duo_game_bubbles, 4600),
    Frisbee("frisbee", "🥏", R.string.duo_game_frisbee, 4600),
    Cake("cake", "🍰", R.string.duo_game_cake, 4800),
    Stars("stars", "🌠", R.string.duo_game_stars, 5600),
    Mirror("mirror", "💃", R.string.duo_game_mirror, 4800);

    /** Boules de neige l'hiver (décembre à février), étoiles filantes le soir (19 h à 6 h), heure du téléphone. */
    fun available(month: Int, hour: Int) = when (this) {
        Snow -> month == 12 || month <= 2
        Stars -> hour >= 19 || hour < 6
        else -> true
    }

    /** Dans le menu, les joueurs choisissent leur coup (manche secrète, voir [Duel]). */
    val interactive get() = choices != 0

    fun play(seed: Int, mine: Boolean) = Play("game", mine = mine, duration = duration, game = this, seed = seed)

    /** Code transmis au serveur pour une partie partagée, par exemple « play-rope-417 ». */
    fun invitation(seed: Int) = "play-$code-$seed"

    companion object {
        fun parse(code: String): Pair<DuoGame, Int>? {
            val parts = code.split('-')
            if (parts.size != 3 || parts[0] != "play") return null
            val game = entries.firstOrNull { it.code == parts[1] && it.auto } ?: return null
            val seed = parts[2].toIntOrNull()?.takeIf { it in 0..999 } ?: return null
            return game to seed
        }
    }
}

/** Mois (1-12) et heure du téléphone. */
internal fun clockNow(): Pair<Int, Int> = java.util.Calendar.getInstance().let {
    it.get(java.util.Calendar.MONTH) + 1 to it.get(java.util.Calendar.HOUR_OF_DAY)
}

internal fun availableGames(): List<DuoGame> = clockNow().let { (month, hour) ->
    DuoGame.entries.filter { it.available(month, hour) }
}

/** Jeu préféré de chaque signe : il sort plus souvent quand l'un des deux compagnons est de ce signe. */
internal fun favoriteGame(sign: Int) = when (sign) {
    0 -> DuoGame.Rope      // Bélier
    1 -> DuoGame.Cake      // Taureau
    2 -> DuoGame.Mirror    // Gémeaux
    3 -> DuoGame.Hide      // Cancer
    4 -> DuoGame.Ball      // Lion
    5 -> DuoGame.Pong      // Vierge
    6 -> DuoGame.Stars     // Balance
    7 -> DuoGame.Hide      // Scorpion
    8 -> DuoGame.Frisbee   // Sagittaire
    9 -> DuoGame.Snow      // Capricorne
    10 -> DuoGame.Bubbles  // Verseau
    else -> DuoGame.Bubbles // Poissons
}

/** Tirage pondéré : jamais deux fois le même jeu de suite, le jeu préféré des signes compte triple. */
internal fun pickGame(pets: Pair<Int, Int>, last: DuoGame?, month: Int, hour: Int, random: Random = Random): DuoGame {
    val pool = DuoGame.entries.filter { it.auto && it.available(month, hour) && it != last }
        .ifEmpty { listOf(DuoGame.Ball) }
    val favorites = setOf(favoriteGame(pets.first), favoriteGame(pets.second))
    val weights = pool.map { if (it in favorites) 3 else 1 }
    var pick = random.nextInt(weights.sum())
    pool.forEachIndexed { i, game -> pick -= weights[i]; if (pick < 0) return game }
    return pool.last()
}

/** L'issue ne dépend que de la graine : celui qui lance gagne une fois sur deux. */
internal fun Play.wins(mine: Boolean) = (seed % 2 == 0) == (mine == this.mine)
internal fun Play.starts(mine: Boolean) = mine == this.mine

internal fun ease(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
internal fun window(t: Float, a: Float, b: Float, fade: Float = .04f) =
    min(ease(t, a, a + fade), 1f - ease(t, b - fade, b))
internal fun bump(t: Float, a: Float, b: Float) = sin(ease(t, a, b) * PI).toFloat()
internal fun lerp(a: Offset, b: Offset, f: Float) = a + (b - a) * f

private fun DuoGame.gap() = when (this) {
    DuoGame.Ball, DuoGame.Pong, DuoGame.Frisbee, DuoGame.Snow -> 1.25f
    DuoGame.Rope -> 1f
    DuoGame.Bubbles, DuoGame.Mirror -> .85f
    DuoGame.Hide -> .9f
    DuoGame.Cake -> .62f
    DuoGame.Stars -> .45f
    else -> .62f
}

/** Position (coin haut gauche) d'un compagnon pendant un jeu. Le mien est à droite de l'arène. */
internal fun gamePosition(play: Play, t: Float, mine: Boolean, origin: Offset, bounds: Offset, size: Float): Offset {
    val game = play.game ?: return origin
    if (play.duel) return duelPosition(play, t, mine, origin, bounds, size)
    val dir = if (mine) 1f else -1f
    val target = Offset(bounds.x / 2 + dir * size * game.gap(), bounds.y * .43f)
    val approach = min(1f, min(t * 6f, (1 - t) * 7f)).coerceAtLeast(0f)
    val starter = play.starts(mine)
    val extra = when (game) {
        DuoGame.Ball -> Offset(0f, -abs(sin(t * 9.42f)) * size * .1f)
        DuoGame.Pong -> Offset(dir * size * .1f * sin(t * 31.4f), 0f)
        DuoGame.Rope -> {
            val winnerSide = if (play.wins(true)) 1f else -1f
            val pull = size * .28f * ease(t, .2f, .75f)
            val shake = size * .04f * sin(t * 70f) * window(t, .2f, .75f)
            Offset(winnerSide * pull + shake, 0f)
        }
        DuoGame.Frisbee -> Offset(0f, -size * .4f * (if (starter) bump(t, .84f, .94f) else bump(t, .38f, .5f)))
        DuoGame.Snow -> Offset(0f, -abs(sin(t * 12f)) * size * .1f)
        DuoGame.Hide -> if (starter) {
            // Celui qui cherche regarde à gauche, à droite, puis s'approche de la cachette.
            Offset(-dir * size * .3f * sin(ease(t, .36f, .7f) * 2 * PI.toFloat()) - dir * size * .45f * ease(t, .7f, .78f), 0f)
        } else Offset(0f, -size * .25f * bump(t, .74f, .84f))
        DuoGame.Bubbles -> if (starter) Offset.Zero else Offset(0f, -abs(sin(t * 20f)) * size * .14f)
        DuoGame.Stars -> Offset(0f, size * .03f * sin(t * 6f))
        DuoGame.Mirror -> Offset(dir * size * .15f * sin(t * 12.56f), -abs(sin(t * 12.56f)) * size * .08f)
        else -> Offset.Zero
    }
    val result = origin + (target - origin) * approach + extra * approach
    return Offset(result.x.coerceIn(0f, bounds.x), result.y.coerceIn(0f, bounds.y))
}

/** Humeur jouée par la créature. Une humeur ne se rejoue qu'en changeant, d'où des phases franches. */
internal fun gameMood(play: Play, t: Float, mine: Boolean): String {
    val game = play.game ?: return ""
    if (t < .12f || t > .97f) return ""
    if (play.duel) return duelMood(play, t, mine)
    val starter = play.starts(mine)
    val win = play.wins(mine)
    return when (game) {
        DuoGame.Ball -> "dance"
        DuoGame.Pong -> if (t < .8f) "hello" else if (win) "boogie" else "wow"
        DuoGame.Rope -> if (t < .75f) "drag" else if (win) "boogie" else "dizzy"
        DuoGame.Bubbles -> if (starter) "dream" else "giggle"
        DuoGame.Frisbee -> when {
            t < .45f -> if (starter) "hello" else "think"
            t < .6f -> if (starter) "wow" else "like"
            t < .86f -> if (starter) "think" else "hello"
            else -> if (starter) "like" else "boogie"
        }
        DuoGame.Snow -> if (t < .78f) "haha" else if (win) "boogie" else "shiver"
        DuoGame.Hide -> if (starter) when { t < .36f -> "hide"; t < .72f -> "think"; else -> "giggle" }
            else when { t < .72f -> "hide"; t < .82f -> "wow"; else -> "giggle" }
        DuoGame.Cake -> when {
            t < .35f -> "wow"
            t < .6f -> if (win) "like" else "angry"
            t < .8f -> if (win) "care" else "wow"
            else -> "love"
        }
        DuoGame.Stars -> if (t < .7f) "dream" else "love"
        DuoGame.Mirror -> if (t < .5f) "dance" else "boogie"
        else -> ""
    }
}

/** Inclinaison en degrés (corde tendue, danse en miroir, chute du perdant). */
internal fun gameTilt(play: Play, t: Float, mine: Boolean): Float {
    val dir = if (mine) 1f else -1f
    if (play.duel) return duelTilt(play, t, mine)
    return when (play.game) {
        DuoGame.Rope -> if (play.wins(mine)) dir * 14f * window(t, .2f, .78f)
            else dir * 14f * window(t, .2f, .75f) - dir * 28f * window(t, .75f, .97f)
        DuoGame.Mirror -> dir * 10f * sin(t * 12.56f)
        DuoGame.Snow -> if (!play.wins(mine)) 8f * sin(t * 60f) * window(t, .78f, .97f) else 0f
        else -> 0f
    }
}

/** Opacité : pendant le cache-cache, celui qui se cache disparaît presque derrière sa bulle. */
internal fun gameAlpha(play: Play, t: Float, mine: Boolean): Float =
    if (play.duel) duelAlpha(play, t, mine)
    else if (play.game == DuoGame.Hide && !play.starts(mine)) 1f - .82f * window(t, .24f, .76f) else 1f

internal data class Prop(val icon: String, val center: Offset, val rotation: Float = 0f,
                         val alpha: Float = 1f, val scale: Float = 1f)

/** Accessoires de la scène, centrés en pixels. [at] donne le coin haut gauche d'un compagnon. */
internal fun gameProps(play: Play, t: Float, at: (Boolean) -> Offset, bounds: Offset, size: Float): List<Prop> {
    val game = play.game ?: return emptyList()
    if (play.duel) return duelProps(play, t, at, bounds, size)
    fun center(mine: Boolean) = at(mine) + Offset(size / 2, size / 2)
    fun head(mine: Boolean) = center(mine) - Offset(0f, size * .7f)
    fun feet(mine: Boolean) = center(mine) + Offset(0f, size * .32f)
    val s = play.mine
    val o = !play.mine
    val winner = play.wins(true)
    val loser = !winner
    return buildList {
        when (game) {
            DuoGame.Ball -> if (t in .1f..0.92f) {
                val f = .5f - .5f * cos(t * 18.85f)
                val hop = abs(sin(t * 18.85f))
                add(Prop("⚽", lerp(feet(s), feet(o), f) - Offset(0f, size * .5f * hop), t * 720f))
            }
            DuoGame.Pong -> {
                val passes = if (play.seed % 2 == 0) 5 else 6
                if (t in .12f..0.82f) {
                    val u = ease(t, .12f, .82f) * passes
                    val leg = u.toInt().coerceAtMost(passes - 1)
                    val frac = u - leg
                    val (a, b) = if (leg % 2 == 0) s to o else o to s
                    add(Prop("🏓", lerp(center(a), center(b), frac) - Offset(0f, size * .35f * sin(frac * PI.toFloat())), scale = .8f))
                } else if (t > .82f) {
                    val missed = if (passes % 2 == 1) o else s
                    val away = center(missed) - center(!missed)
                    val dirAway = away / max(1f, away.getDistance())
                    add(Prop("🏓", center(missed) + dirAway * size * 1.2f * ease(t, .82f, .95f), alpha = 1f - ease(t, .9f, .97f), scale = .8f))
                    add(Prop("🏆", head(!missed), alpha = window(t, .84f, .98f)))
                }
            }
            DuoGame.Rope -> {
                val a = window(t, .14f, .8f)
                if (a > 0f) {
                    val l = center(false) + Offset(size * .3f, size * .05f)
                    val r = center(true) - Offset(size * .3f, -size * .05f)
                    for (f in listOf(.2f, .4f, .6f, .8f)) add(Prop("〰️", lerp(l, r, f), alpha = a, scale = .8f))
                    add(Prop("🪢", lerp(l, r, .5f), alpha = a, scale = .9f))
                }
                add(Prop("💫", head(loser), t * 360f, window(t, .78f, .98f), .8f))
                add(Prop("🏆", head(winner), alpha = window(t, .8f, .98f)))
            }
            DuoGame.Bubbles -> for (i in 0 until 6) {
                val start = .14f + i * .1f
                val u = ease(t, start, start + .28f)
                val from = center(s) - Offset(0f, size * .15f)
                val to = head(o) + Offset(0f, size * .2f)
                if (u > 0f && u < 1f) add(Prop("🫧", lerp(from, to, u) + Offset(0f, size * .12f * sin(u * 12f + i)),
                    scale = .6f + .25f * (i % 3)))
                if (t in (start + .28f)..(start + .34f)) add(Prop("✨", to, scale = .7f))
            }
            DuoGame.Frisbee -> {
                val throw1 = ease(t, .2f, .45f)
                val throw2 = ease(t, .6f, .86f)
                val pos = when {
                    t < .2f -> center(s)
                    t < .45f -> lerp(center(s), head(o), throw1) - Offset(0f, size * .5f * sin(throw1 * PI.toFloat()))
                    t < .6f -> head(o)
                    t < .86f -> lerp(head(o), head(s), throw2) - Offset(0f, size * .5f * sin(throw2 * PI.toFloat()))
                    else -> head(s)
                }
                if (t in .14f..0.96f) add(Prop("🥏", pos, if (throw1 in .01f..0.99f || throw2 in .01f..0.99f) t * 1440f else 0f))
            }
            DuoGame.Snow -> {
                for (i in 0 until 4) {
                    val start = .14f + i * .16f
                    val thrower = if (i % 2 == 0) s else o
                    val u = ease(t, start, start + .13f)
                    if (u > 0f && u < 1f) add(Prop("⚪", lerp(center(thrower), center(!thrower), u) -
                        Offset(0f, size * .4f * sin(u * PI.toFloat())), scale = .55f))
                    if (t in (start + .13f)..(start + .18f)) add(Prop("❄️", center(!thrower), scale = 1.1f))
                }
                for (i in 0 until 3) {
                    val fall = ease(t, .78f + i * .04f, .96f)
                    if (fall > 0f && fall < 1f) add(Prop("❄️", head(loser) + Offset((i - 1) * size * .25f, size * .5f * fall), scale = .6f))
                }
            }
            DuoGame.Hide -> {
                add(Prop("🙈", head(s), alpha = window(t, .12f, .36f)))
                add(Prop("💬", center(o), alpha = window(t, .2f, .8f), scale = 2.4f))
                add(Prop("❓", head(s), alpha = window(t, .4f, .7f)))
                add(Prop("❗", head(s), alpha = window(t, .72f, .82f), scale = 1.2f))
                add(Prop("🎉", lerp(head(s), head(o), .5f), alpha = window(t, .82f, .98f)))
            }
            DuoGame.Cake -> {
                val middle = lerp(feet(true), feet(false), .5f)
                val greedy = winner
                when {
                    t in .15f..0.5f -> add(Prop("🍰", middle, scale = .6f + .6f * ease(t, .15f, .3f)))
                    t in .5f..0.8f -> add(Prop("🍰", lerp(middle, feet(greedy), ease(t, .5f, .6f)), scale = 1.2f))
                    t in .8f..0.97f -> {
                        add(Prop("🍰", feet(true), scale = .75f))
                        add(Prop("🍰", feet(false), scale = .75f))
                    }
                }
                add(Prop("💢", head(!greedy), alpha = window(t, .42f, .64f)))
                add(Prop("💕", lerp(head(true), head(false), .5f), alpha = window(t, .8f, .98f)))
            }
            DuoGame.Stars -> {
                val sky = min(head(true).y, head(false).y) - size * .8f
                for (i in 0 until 3) {
                    val start = .15f + i * .22f
                    val u = ease(t, start, start + .2f)
                    if (u > 0f && u < 1f) {
                        val x = bounds.x + size - (bounds.x + size * 1.5f) * u
                        add(Prop("🌠", Offset(x, max(size * .3f, sky + size * .5f * u - i * size * .2f)), alpha = bump(u, 0f, 1f)))
                    }
                }
                add(Prop("✨", lerp(head(true), head(false), .5f) - Offset(0f, size * .3f), alpha = window(t, .3f, .7f), scale = .7f))
                add(Prop("💕", lerp(head(true), head(false), .5f), alpha = window(t, .72f, .98f)))
            }
            DuoGame.Mirror -> for (i in 0 until 4) {
                val start = .14f + i * .17f
                val u = ease(t, start, start + .3f)
                val side = i % 2 == 0
                if (u > 0f && u < 1f) add(Prop(if (i % 2 == 0) "🎵" else "🎶",
                    head(side) - Offset(-size * .2f * sin(u * 9f), size * .6f * u), alpha = bump(u, 0f, 1f), scale = .75f))
            }
            else -> Unit
        }
    }
}
