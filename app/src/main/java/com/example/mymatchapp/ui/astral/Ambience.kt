package com.example.mymatchapp.ui.astral

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalInspectionMode
import kotlinx.coroutines.isActive
import kotlin.math.*
import com.example.mymatchapp.R
import com.example.mymatchapp.ui.i18n.AppText

/** Temps qu'il fait autour du téléphone, réduit à ce que la mascotte sait montrer. */
internal enum class Weather { Clear, Sun, Rain, Storm, Snow, Hot, Cold, Wind, Fog }

/** Effets dessinés autour de la mascotte, hors de la scène 3D. */
internal enum class Effect { Hearts, Rain, Snow, Sun, Wind, Breath, Sweat, Confetti, Flash, Fog, Rainbow, Dizzy }

/** Saisons, fêtes et météo traduites en accessoires, humeurs et effets. Fonctions pures. */
internal object Ambience {
    /** Chapeau de saison (calendrier du téléphone, sans réseau). */
    fun seasonHat(month: Int, day: Int): String? = when {
        month == 12 && day == 31 || month == 1 && day == 1 -> Props.PARTY
        month == 12 && day <= 26 -> Props.SANTA
        month == 10 && day >= 24 -> Props.WITCH
        else -> null
    }

    /** Petite fête du jour : confettis au Nouvel An, cœurs à la Saint-Valentin. */
    fun seasonEffect(month: Int, day: Int): Effect? = when {
        month == 12 && day == 31 || month == 1 && day == 1 -> Effect.Confetti
        month == 2 && day == 14 -> Effect.Hearts
        month == 12 && day in 24..25 -> Effect.Snow
        else -> null
    }

    /** Accessoires portés en continu : la saison l'emporte sur le bonnet. */
    fun props(weather: Weather?, hat: String?): Set<String> = buildSet {
        when (weather) {
            Weather.Rain, Weather.Storm -> add(Props.UMBRELLA)
            Weather.Snow, Weather.Cold -> { add(Props.BEANIE); add(Props.SCARF) }
            Weather.Hot -> add(Props.FAN)
            Weather.Sun -> add(Props.SHADES)
            else -> Unit
        }
        if (hat != null) { remove(Props.BEANIE); add(hat) }
    }

    /** Petite scène jouée de temps en temps : humeur de la mascotte et effet autour d'elle. */
    fun episode(weather: Weather, roll: Int): Pair<String, Effect?> = when (weather) {
        Weather.Rain -> "" to Effect.Rain
        Weather.Storm -> "wow" to Effect.Flash
        Weather.Snow -> (if (roll % 2 == 0) "ski" else "") to Effect.Snow
        Weather.Cold -> "shiver" to Effect.Breath
        Weather.Hot -> "hot" to Effect.Sweat
        Weather.Sun -> "like" to Effect.Sun
        Weather.Wind -> "drag" to Effect.Wind
        Weather.Fog -> "think" to Effect.Fog
        Weather.Clear -> "" to null
    }

    /** Symbole MET Norway (`rain`, `heavysnowshowers_day`…), température °C et vent m/s. */
    fun classify(symbol: String?, temperature: Double?, wind: Double?): Weather {
        val s = symbol.orEmpty()
        return when {
            "thunder" in s -> Weather.Storm
            "snow" in s || "sleet" in s -> Weather.Snow
            "rain" in s || "drizzle" in s -> Weather.Rain
            "fog" in s -> Weather.Fog
            temperature != null && temperature >= 30 -> Weather.Hot
            temperature != null && temperature <= 0 -> Weather.Cold
            wind != null && wind >= 11 -> Weather.Wind
            ("clearsky" in s || "fair" in s) && !s.endsWith("_night") && (temperature ?: 0.0) >= 15 -> Weather.Sun
            else -> Weather.Clear
        }
    }

    /** Conseil du jour associé à la météo, une fois par jour et par type de temps. */
    fun tip(weather: Weather, day: Long): Tip? {
        val text = when (weather) {
            Weather.Rain -> AppText.get(R.string.weather_rain)
            Weather.Storm -> AppText.get(R.string.weather_storm)
            Weather.Snow -> AppText.get(R.string.weather_snow)
            Weather.Hot -> AppText.get(R.string.weather_hot)
            Weather.Cold -> AppText.get(R.string.weather_cold)
            else -> return null
        }
        return Tip("weather:${weather.name}:$day", text, "think", TipTarget.None, 0)
    }
}

/**
 * Chatouilles : des allers-retours rapides du doigt sur la mascotte. Trois demi-tours en
 * moins d'une seconde déclenchent le fou rire ; chaque demi-tour suivant relance le rire.
 */
internal class Rub(private val window: Long = 1000L, private val turns: Int = 3, private val minimum: Float = 2f) {
    private var direction = 0
    private val reversals = ArrayDeque<Long>()
    var tickling = false
        private set
    var since = 0L
        private set

    fun reset() {
        direction = 0
        reversals.clear()
        tickling = false
    }

    /** Ajoute un déplacement ; vrai si c'est un demi-tour. */
    fun move(dx: Float, dy: Float, at: Long): Boolean {
        val major = if (abs(dx) >= abs(dy)) dx else dy
        if (abs(major) < minimum) return false
        val d = if (major > 0) 1 else -1
        val turned = direction != 0 && d != direction
        direction = d
        if (!turned) return false
        reversals.addLast(at)
        while (reversals.isNotEmpty() && at - reversals.first() > window) reversals.removeFirst()
        if (!tickling && reversals.size >= turns) {
            tickling = true
            since = at
        }
        return true
    }
}

/**
 * Effet de particules autour de la mascotte. [play] change pour relancer un effet ponctuel
 * (cœurs, éclair, confettis) ; les effets météo bouclent tant que [effect] est posé.
 */
@Composable
internal fun AmbientEffect(effect: Effect?, play: Int, modifier: Modifier) {
    if (effect == null || LocalInspectionMode.current) return
    var time by remember(effect, play) { mutableFloatStateOf(0f) }
    LaunchedEffect(effect, play) {
        val start = withFrameNanos { it }
        // Les cœurs sont ponctuels ; les effets météo bouclent jusqu'à la fin de la scène.
        while (isActive && (effect !in OneShots || time < 2.2f)) withFrameNanos { time = (it - start) / 1e9f }
    }
    Canvas(modifier) {
        when (effect) {
            Effect.Hearts -> hearts(time)
            Effect.Rain -> rain(time)
            Effect.Snow -> snow(time)
            Effect.Sun -> sun(time)
            Effect.Wind -> wind(time)
            Effect.Breath -> breath(time)
            Effect.Sweat -> sweat(time)
            Effect.Confetti -> confetti(time)
            Effect.Flash -> flash(time)
            Effect.Fog -> fog(time)
            Effect.Rainbow -> rainbow(time)
            Effect.Dizzy -> dizzy(time)
        }
    }
}

/** Effets ponctuels (2,2 s) ; les autres bouclent tant que la scène dure. */
private val OneShots = setOf(Effect.Hearts, Effect.Dizzy)

/** Tournis : trois étoiles tournent en ellipse au-dessus de la tête puis s'effacent. */
private fun DrawScope.dizzy(t: Float) {
    val c = Offset(size.width / 2, size.height * .26f)
    val rx = size.minDimension * .2f
    val ry = size.minDimension * .06f
    val fade = (min(1f, t * 5f) * (1f - ((t - 1.8f) / .4f).coerceIn(0f, 1f)))
    val colors = listOf(Color(0xFFFFC94D), Color(0xFFFFE08A), Color(0xFFFFB547))
    for (i in 0 until 3) {
        val a = t * 7f + i * 2f * PI.toFloat() / 3f
        val depth = (sin(a) + 1f) / 2f
        val p = c + Offset(cos(a) * rx, sin(a) * ry)
        val r = size.minDimension * (.028f + .016f * depth)
        val star = Path().apply {
            for (k in 0 until 10) {
                val rr = if (k % 2 == 0) r else r * .45f
                val ang = -PI.toFloat() / 2 + k * PI.toFloat() / 5 + t * 3f
                val x = p.x + cos(ang) * rr
                val y = p.y + sin(ang) * rr
                if (k == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
        drawPath(star, colors[i].copy(alpha = fade * (.55f + .45f * depth)))
    }
}

private fun rand(i: Int, salt: Int): Float {
    val x = sin(i * 12.9898f + salt * 78.233f) * 43758.547f
    return x - floor(x)
}

private val heartPath = Path().apply {
    moveTo(0f, .35f)
    cubicTo(-.55f, -.05f, -.55f, -.6f, 0f, -.3f)
    cubicTo(.55f, -.6f, .55f, -.05f, 0f, .35f)
    close()
}

private fun DrawScope.heart(center: Offset, size: Float, color: Color, alpha: Float) {
    translate(center.x, center.y) {
        scale(size, size, Offset.Zero) { drawPath(heartPath, color.copy(alpha = alpha)) }
    }
}

/** Gerbe de cœurs qui s'élèvent et s'effacent en 1,8 s. */
private fun DrawScope.hearts(t: Float) {
    val c = Offset(size.width / 2, size.height * .55f)
    val colors = listOf(Color(0xFFFF4D7E), Color(0xFFFF8FB1), Color(0xFFFFB3C7), Color(0xFFE5484D))
    for (i in 0 until 9) {
        val local = t - i * .07f
        if (local < 0f || local > 1.8f) continue
        val k = local / 1.8f
        val angle = (-150f + 120f * rand(i, 1)) * PI.toFloat() / 180f
        val dist = size.minDimension * (.18f + .32f * k)
        val p = c + Offset(cos(angle) * dist, sin(angle) * dist - 30f * k)
        val s = size.minDimension * (.05f + .04f * rand(i, 2)) * (1f + .3f * sin(k * PI.toFloat()))
        heart(p, s, colors[i % colors.size], (1f - k).coerceIn(0f, 1f) * min(1f, local * 6f))
    }
}

private fun DrawScope.rain(t: Float) {
    val drop = Color(0xFF6CA8FF)
    for (i in 0 until 18) {
        val x = size.width * rand(i, 3)
        val speed = .9f + .5f * rand(i, 4)
        val y = ((t * speed + rand(i, 5)) % 1f) * size.height
        // L'abri du parapluie : pas de goutte au-dessus de la tête.
        if (y > size.height * .25f && x in size.width * .25f..size.width * .8f) continue
        drawLine(drop.copy(alpha = .75f), Offset(x, y), Offset(x - 3f, y + size.height * .06f), 3f, StrokeCap.Round)
    }
}

private fun DrawScope.snow(t: Float) {
    for (i in 0 until 16) {
        val speed = .18f + .12f * rand(i, 6)
        val y = ((t * speed + rand(i, 7)) % 1f) * size.height
        val x = size.width * rand(i, 8) + 10f * sin(t * 1.3f + i)
        drawCircle(Color.White.copy(alpha = .95f), 3f + 4f * rand(i, 9), Offset(x, y))
        drawCircle(Color(0xFFB9D7FF).copy(alpha = .6f), 3f + 4f * rand(i, 9), Offset(x, y), style = Stroke(1.2f))
    }
}

private fun DrawScope.sun(t: Float) {
    val c = Offset(size.width * .82f, size.height * .16f)
    val r = size.minDimension * .07f
    rotate(t * 25f, c) {
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4f
            drawLine(Color(0xFFFFC94D), c + Offset(cos(a), sin(a)) * (r * 1.5f), c + Offset(cos(a), sin(a)) * (r * 2.2f),
                4f, StrokeCap.Round)
        }
    }
    drawCircle(Color(0xFFFFD86B), r, c)
}

private fun DrawScope.wind(t: Float) {
    for (i in 0 until 5) {
        val y = size.height * (.2f + .15f * i)
        val x = ((t * .9f + rand(i, 10)) % 1.4f - .2f) * size.width
        val path = Path().apply {
            moveTo(x, y)
            cubicTo(x + 25f, y - 10f, x + 45f, y + 10f, x + 70f, y)
        }
        drawPath(path, Color(0xFF9FB4D9).copy(alpha = .7f), style = Stroke(3f, cap = StrokeCap.Round))
    }
}

private fun DrawScope.breath(t: Float) {
    val mouth = Offset(size.width * .55f, size.height * .5f)
    for (i in 0 until 3) {
        val k = ((t * .6f + i / 3f) % 1f)
        drawCircle(Color.White.copy(alpha = .8f * (1f - k)), 6f + 14f * k, mouth + Offset(28f * k, -22f * k))
    }
}

private fun DrawScope.sweat(t: Float) {
    val k = (t * .7f) % 1f
    val p = Offset(size.width * .66f, size.height * (.3f + .12f * k))
    drawCircle(Color(0xFF7CC8FF).copy(alpha = 1f - k), 5f, p)
    val tip = Path().apply { moveTo(p.x - 5f, p.y); lineTo(p.x, p.y - 10f); lineTo(p.x + 5f, p.y); close() }
    drawPath(tip, Color(0xFF7CC8FF).copy(alpha = 1f - k))
}

private fun DrawScope.confetti(t: Float) {
    val colors = listOf(Color(0xFFFF6B8B), Color(0xFFFFD86B), Color(0xFF4FD1C5), Color(0xFF7C6CF2))
    for (i in 0 until 24) {
        val y = ((t * (.25f + .2f * rand(i, 11)) + rand(i, 12)) % 1f) * size.height
        val x = size.width * rand(i, 13) + 12f * sin(t * 2f + i)
        rotate(t * 200f * (rand(i, 14) - .5f), Offset(x, y)) {
            drawRect(colors[i % colors.size], Offset(x - 4f, y - 2f), Size(8f, 4f))
        }
    }
}

private fun DrawScope.flash(t: Float) {
    if (t > 1.2f) return
    val k = if (t < .1f) t / .1f else (1.2f - t) / 1.1f
    val bolt = Path().apply {
        val w = size.width; val h = size.height
        moveTo(w * .78f, 0f); lineTo(w * .66f, h * .2f); lineTo(w * .74f, h * .2f); lineTo(w * .62f, h * .4f)
    }
    drawPath(bolt, Color(0xFFFFE27A).copy(alpha = k), style = Stroke(5f, cap = StrokeCap.Round))
}

private fun DrawScope.fog(t: Float) {
    for (i in 0 until 3) {
        val y = size.height * (.35f + .2f * i)
        val x = size.width * (((t * .08f + rand(i, 15)) % 1f) - .3f)
        drawRoundRect(Color.White.copy(alpha = .45f), Offset(x, y), Size(size.width * .6f, 14f),
            androidx.compose.ui.geometry.CornerRadius(7f))
    }
}

private fun DrawScope.rainbow(t: Float) {
    val colors = listOf(0xFFFF6B6B, 0xFFFFA94D, 0xFFFFD86B, 0xFF69DB7C, 0xFF4DABF7, 0xFF9775FA)
    val sweep = 180f * min(1f, t / 1.2f)
    val c = Offset(size.width / 2, size.height * .62f)
    colors.forEachIndexed { i, argb ->
        val r = size.minDimension * (.46f - i * .035f)
        drawArc(Color(argb).copy(alpha = .7f), 180f, sweep, false, c - Offset(r, r), Size(2 * r, 2 * r),
            style = Stroke(size.minDimension * .03f))
    }
}
