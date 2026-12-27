package com.example.mymatchapp.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.mymatchapp.ui.theme.MatchoPlum
import com.example.mymatchapp.ui.theme.MatchoRaspberry
import com.example.mymatchapp.ui.theme.isLight

/**
 * Panneau de discussion « Encoche » (maquette crème sur blanc, choisie le 26/12/2026) :
 * rectangle très arrondi dont le coin haut de fin est entaillé pour loger les boutons d'appel.
 * L'entaille a un angle arrondi à l'extérieur puis un angle inversé (concave) qui rejoint le panneau.
 *
 * [notchWidth] et [notchDepth] sont mesurés sur les boutons (px) ; 0 = pas d'entaille.
 */
class EncocheShape(
    private val notchWidth: Float,
    private val notchDepth: Float,
    private val radius: Float,
    private val inner: Float,
    private val bottomRadius: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val w = size.width
        val h = size.height
        val big = radius.coerceAtMost(minOf(w, h) / 2)
        val bottom = bottomRadius.coerceAtMost(minOf(w, h) / 2)
        val hasNotch = notchWidth > big + inner * 2 && notchDepth > inner * 2 && notchDepth + big < h - bottom
        val path = Path().apply {
            moveTo(0f, big)
            arcTo(Rect(0f, 0f, big * 2, big * 2), 180f, 90f, false)
            if (hasNotch) {
                val cx = w - notchWidth
                lineTo(cx - inner, 0f)
                // Angle arrondi qui descend dans l'entaille.
                arcTo(Rect(cx - inner * 2, 0f, cx, inner * 2), 270f, 90f, false)
                lineTo(cx, notchDepth - inner)
                // Angle inversé : rejoint le bord haut du panneau sous les boutons.
                arcTo(Rect(cx, notchDepth - inner * 2, cx + inner * 2, notchDepth), 180f, -90f, false)
                lineTo(w - big, notchDepth)
                arcTo(Rect(w - big * 2, notchDepth, w, notchDepth + big * 2), 270f, 90f, false)
            } else {
                lineTo(w - big, 0f)
                arcTo(Rect(w - big * 2, 0f, w, big * 2), 270f, 90f, false)
            }
            lineTo(w, h - bottom)
            arcTo(Rect(w - bottom * 2, h - bottom * 2, w, h), 0f, 90f, false)
            lineTo(bottom, h)
            arcTo(Rect(0f, h - bottom * 2, bottom * 2, h), 90f, 90f, false)
            close()
        }
        // Mise en miroir en arabe / hébreu : l'entaille suit le côté des boutons.
        if (layoutDirection == LayoutDirection.Rtl) {
            path.transform(androidx.compose.ui.graphics.Matrix().apply { scale(-1f, 1f); translate(-w, 0f) })
        }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?) = other is EncocheShape && other.notchWidth == notchWidth &&
        other.notchDepth == notchDepth && other.radius == radius && other.inner == inner && other.bottomRadius == bottomRadius

    override fun hashCode() = listOf(notchWidth, notchDepth, radius, inner, bottomRadius).hashCode()
}

/** Fond de l'écran autour du panneau : blanc en clair, prune très sombre en sombre. */
@Composable
fun chatBackdropColor(): Color =
    if (MaterialTheme.colorScheme.isLight) Color.White else Color(0xFF130A18)

/** Écran entier derrière la discussion, barres système comprises. */
@Composable
fun ChatBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(chatBackdropColor()))
}

/** Panneau crème au motif pyjama, ombre douce et liseré framboise pour faire ressortir les arrondis. */
@Composable
fun ChatPanel(shape: Shape, modifier: Modifier = Modifier) {
    val light = MaterialTheme.colorScheme.isLight
    Box(
        modifier
            .dropShadow(shape, Shadow(radius = 18.dp, color = MatchoPlum.copy(alpha = if (light) 0.16f else 0.5f), offset = DpOffset(0.dp, 6.dp)))
            .clip(shape)
            // Trait coupé de moitié par le clip : ~1 dp visible.
            .border(2.dp, MatchoRaspberry.copy(alpha = if (light) 0.22f else 0.35f), shape),
    ) {
        ChatWallpaper()
    }
}
