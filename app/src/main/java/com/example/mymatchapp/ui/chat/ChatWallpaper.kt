package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.theme.MatchoApricot
import com.example.mymatchapp.ui.theme.MatchoBlush
import com.example.mymatchapp.ui.theme.MatchoRaspberry
import com.example.mymatchapp.ui.theme.MatchoRaspberryDeep
import com.example.mymatchapp.ui.theme.MatchoEmber
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Fond de conversation « pyjama » : petits dessins au trait (cœurs, étoiles, glaces, planètes…) répétés en mosaïque.
 * La tuile est dessinée une seule fois puis répétée par un shader : aucun coût pendant le défilement.
 */
@Composable
fun ChatWallpaper(modifier: Modifier = Modifier) {
    val base = MaterialTheme.colorScheme.background
    val dark = base.luminance() < 0.5f
    // Traits discrets : le texte des bulles reste prioritaire.
    // Clair : pyjama framboise sur crème (maquette « Encoche · crème sur blanc »).
    val ink = if (dark) Color.White.copy(alpha = 0.065f) else MatchoRaspberry.copy(alpha = 0.12f)
    val accents = if (dark) listOf(MatchoRaspberryDeep, MatchoEmber, MatchoBlush).map { it.copy(alpha = 0.13f) }
        else listOf(MatchoRaspberryDeep, MatchoEmber, MatchoApricot).map { it.copy(alpha = 0.17f) }
    val wash = Brush.verticalGradient(
        if (dark) listOf(base, MatchoEmber.copy(alpha = 0.10f).compositeOver(base), MatchoRaspberryDeep.copy(alpha = 0.08f).compositeOver(base))
        else listOf(ChatCream, ChatCream),
    )
    Box(
        modifier.fillMaxSize().drawWithCache {
            val tile = 236.dp.toPx()
            val bitmap = ImageBitmap(tile.toInt(), tile.toInt())
            CanvasDrawScope().draw(this, layoutDirection, Canvas(bitmap), Size(tile, tile)) {
                val stroke = Stroke(width = 1.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                LAYOUT.forEachIndexed { i, spot ->
                    val color = if (i % 3 == 0) accents[(i / 3) % accents.size] else ink
                    // Répété aux bords pour que la mosaïque soit continue.
                    for (dx in -1..1) for (dy in -1..1) {
                        val c = Offset((spot.x + dx) * tile, (spot.y + dy) * tile)
                        val r = spot.size * tile / 2
                        if (c.x + r < 0 || c.y + r < 0 || c.x - r > tile || c.y - r > tile) continue
                        translate(c.x, c.y) {
                            rotate(spot.rotation, pivot = Offset.Zero) { doodle(spot.kind, r, color, stroke) }
                        }
                    }
                }
            }
            val pattern = ShaderBrush(ImageShader(bitmap, TileMode.Repeated, TileMode.Repeated))
            onDrawBehind {
                drawRect(wash)
                drawRect(pattern)
            }
        },
    )
}

/** Crème du panneau de discussion, un ton sous le blanc de l'écran pour faire ressortir l'encoche. */
val ChatCream = Color(0xFFFFEEE4)

private fun Color.compositeOver(background: Color): Color {
    val a = alpha
    return Color(red * a + background.red * (1 - a), green * a + background.green * (1 - a), blue * a + background.blue * (1 - a), 1f)
}

private enum class Doodle { Heart, Star, Smiley, Note, Bolt, IceCream, Plane, Moon, Sparkle, Camera, Planet, Donut, Sunglasses, Chat }

private data class Spot(val kind: Doodle, val x: Float, val y: Float, val size: Float, val rotation: Float)

/** Placement fixe et aéré (coordonnées relatives à la tuile). */
private val LAYOUT = listOf(
    Spot(Doodle.Heart, 0.10f, 0.08f, 0.13f, -14f),
    Spot(Doodle.IceCream, 0.42f, 0.10f, 0.15f, 10f),
    Spot(Doodle.Planet, 0.78f, 0.12f, 0.16f, -8f),
    Spot(Doodle.Note, 0.24f, 0.32f, 0.12f, 12f),
    Spot(Doodle.Smiley, 0.60f, 0.33f, 0.14f, -6f),
    Spot(Doodle.Sparkle, 0.92f, 0.38f, 0.09f, 0f),
    Spot(Doodle.Camera, 0.06f, 0.52f, 0.13f, 8f),
    Spot(Doodle.Donut, 0.40f, 0.55f, 0.14f, -12f),
    Spot(Doodle.Bolt, 0.76f, 0.58f, 0.12f, 16f),
    Spot(Doodle.Moon, 0.18f, 0.78f, 0.12f, -20f),
    Spot(Doodle.Sunglasses, 0.52f, 0.80f, 0.16f, 6f),
    Spot(Doodle.Star, 0.86f, 0.82f, 0.12f, 14f),
    Spot(Doodle.Plane, 0.34f, 0.96f, 0.12f, -16f),
    Spot(Doodle.Chat, 0.70f, 0.98f, 0.12f, 8f),
)

/** Dessine un motif centré en (0, 0) dans un rayon [r]. */
private fun DrawScope.doodle(kind: Doodle, r: Float, color: Color, stroke: Stroke) {
    fun p(x: Float, y: Float) = Offset(x * r, y * r)
    when (kind) {
        Doodle.Heart -> drawPath(Path().apply {
            moveTo(0f, 0.85f * r)
            cubicTo(-1.1f * r, 0.05f * r, -0.75f * r, -0.95f * r, 0f, -0.35f * r)
            cubicTo(0.75f * r, -0.95f * r, 1.1f * r, 0.05f * r, 0f, 0.85f * r)
            close()
        }, color, style = stroke)

        Doodle.Star -> drawPath(starPath(r, 5, 0.45f), color, style = stroke)
        Doodle.Sparkle -> drawPath(starPath(r, 4, 0.3f), color, style = stroke)

        Doodle.Smiley -> {
            drawCircle(color, r * 0.9f, Offset.Zero, style = stroke)
            drawCircle(color, r * 0.09f, p(-0.32f, -0.22f))
            drawCircle(color, r * 0.09f, p(0.32f, -0.22f))
            drawArc(color, 20f, 140f, false, p(-0.5f, -0.45f), Size(r, r), style = stroke)
        }

        Doodle.Note -> {
            drawOval(color, p(-0.75f, 0.35f), Size(0.6f * r, 0.42f * r), style = stroke)
            drawLine(color, p(-0.17f, 0.55f), p(-0.17f, -0.85f), stroke.width, StrokeCap.Round)
            drawPath(Path().apply {
                moveTo(-0.17f * r, -0.85f * r)
                quadraticTo(0.45f * r, -0.7f * r, 0.55f * r, -0.15f * r)
            }, color, style = stroke)
        }

        Doodle.Bolt -> drawPath(Path().apply {
            moveTo(0.2f * r, -0.95f * r); lineTo(-0.5f * r, 0.1f * r); lineTo(0f, 0.1f * r)
            lineTo(-0.2f * r, 0.95f * r); lineTo(0.5f * r, -0.15f * r); lineTo(0f, -0.15f * r); close()
        }, color, style = stroke)

        Doodle.IceCream -> {
            drawPath(Path().apply {
                moveTo(-0.5f * r, -0.05f * r); lineTo(0f, 0.95f * r); lineTo(0.5f * r, -0.05f * r)
            }, color, style = stroke)
            drawArc(color, 180f, 180f, false, p(-0.55f, -0.6f), Size(1.1f * r, 1.1f * r), style = stroke)
            drawLine(color, p(-0.55f, -0.05f), p(0.55f, -0.05f), stroke.width, StrokeCap.Round)
            drawCircle(color, r * 0.12f, p(0.05f, -0.82f), style = stroke)
        }

        Doodle.Plane -> drawPath(Path().apply {
            moveTo(-0.9f * r, 0f); lineTo(0.9f * r, -0.6f * r); lineTo(0.2f * r, 0.7f * r)
            lineTo(-0.1f * r, 0.15f * r); close()
            moveTo(-0.1f * r, 0.15f * r); lineTo(0.9f * r, -0.6f * r)
        }, color, style = stroke)

        Doodle.Moon -> drawPath(Path().apply {
            addArc(Rect(-0.85f * r, -0.85f * r, 0.85f * r, 0.85f * r), 60f, 240f)
            arcTo(Rect(-0.35f * r, -0.75f * r, 0.95f * r, 0.75f * r), 245f, -130f, false)
        }, color, style = stroke)

        Doodle.Camera -> {
            drawRoundRect(color, p(-0.9f, -0.5f), Size(1.8f * r, 1.25f * r), androidx.compose.ui.geometry.CornerRadius(0.3f * r), style = stroke)
            drawCircle(color, r * 0.36f, p(0f, 0.12f), style = stroke)
            drawLine(color, p(-0.35f, -0.5f), p(-0.2f, -0.75f), stroke.width, StrokeCap.Round)
            drawLine(color, p(-0.2f, -0.75f), p(0.2f, -0.75f), stroke.width, StrokeCap.Round)
            drawLine(color, p(0.2f, -0.75f), p(0.35f, -0.5f), stroke.width, StrokeCap.Round)
        }

        Doodle.Planet -> {
            drawCircle(color, r * 0.55f, Offset.Zero, style = stroke)
            rotate(-20f, pivot = Offset.Zero) { drawOval(color, p(-1f, -0.28f), Size(2f * r, 0.56f * r), style = stroke) }
        }

        Doodle.Donut -> {
            drawCircle(color, r * 0.88f, Offset.Zero, style = stroke)
            drawCircle(color, r * 0.3f, Offset.Zero, style = stroke)
            listOf(-0.55f to -0.35f, 0.5f to -0.45f, 0.6f to 0.3f, -0.45f to 0.5f, 0.05f to -0.65f).forEach { (x, y) ->
                drawLine(color, p(x - 0.07f, y), p(x + 0.07f, y + 0.06f), stroke.width, StrokeCap.Round)
            }
        }

        Doodle.Sunglasses -> {
            drawRoundRect(color, p(-0.95f, -0.25f), Size(0.8f * r, 0.6f * r), androidx.compose.ui.geometry.CornerRadius(0.25f * r), style = stroke)
            drawRoundRect(color, p(0.15f, -0.25f), Size(0.8f * r, 0.6f * r), androidx.compose.ui.geometry.CornerRadius(0.25f * r), style = stroke)
            drawArc(color, 200f, 140f, false, p(-0.15f, -0.2f), Size(0.3f * r, 0.3f * r), style = stroke)
        }

        Doodle.Chat -> {
            drawRoundRect(color, p(-0.9f, -0.7f), Size(1.8f * r, 1.2f * r), androidx.compose.ui.geometry.CornerRadius(0.45f * r), style = stroke)
            drawPath(Path().apply { moveTo(-0.45f * r, 0.5f * r); lineTo(-0.6f * r, 0.9f * r); lineTo(-0.1f * r, 0.5f * r) }, color, style = stroke)
            listOf(-0.4f, 0f, 0.4f).forEach { drawCircle(color, r * 0.08f, p(it, -0.1f)) }
        }
    }
}

private fun starPath(r: Float, points: Int, inner: Float) = Path().apply {
    for (i in 0 until points * 2) {
        val radius = if (i % 2 == 0) r else r * inner
        val angle = -PI / 2 + i * PI / points
        val x = (cos(angle) * radius).toFloat()
        val y = (sin(angle) * radius).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
