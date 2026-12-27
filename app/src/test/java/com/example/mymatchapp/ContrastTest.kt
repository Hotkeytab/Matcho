package com.example.mymatchapp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.example.mymatchapp.ui.theme.AccentTextLight
import com.example.mymatchapp.ui.theme.CoinContainerLight
import com.example.mymatchapp.ui.theme.CoinTextLight
import com.example.mymatchapp.ui.theme.Dawn
import com.example.mymatchapp.ui.theme.MatchoAmber
import com.example.mymatchapp.ui.theme.MatchoGradients
import com.example.mymatchapp.ui.theme.DarkColors
import com.example.mymatchapp.ui.theme.LightColors
import com.example.mymatchapp.ui.theme.incomingBubble
import com.example.mymatchapp.ui.theme.Night
import com.example.mymatchapp.ui.theme.SuccessGreenLight
import org.junit.Assert.assertTrue
import org.junit.Test

/** Seuils WCAG 2.1 AA repris par Material 3 : 4,5:1 pour le texte, 3:1 pour icônes et contours. */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val l1 = a.luminance().toDouble()
        val l2 = b.luminance().toDouble()
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun check(name: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        assertTrue("$name : %.2f:1 < %.1f:1".format(r, min), r >= min)
    }

    @Test fun whiteTextOnBrandGradient() {
        MatchoGradients.BrandStrong.forEachIndexed { i, stop -> check("blanc sur dégradé arrêt $i", Color.White, stop, 4.5) }
    }

    @Test fun accentTextOnBackgrounds() {
        check("accent texte clair", AccentTextLight, Dawn, 4.5)
        check("accent texte clair sur blanc", AccentTextLight, Color.White, 4.5)
        check("accent texte sombre", DarkColors.primary, Night, 4.5)
    }

    @Test fun coinsPill() {
        check("jetons clair", CoinTextLight, CoinContainerLight, 4.5)
        check("jetons sombre", MatchoAmber, MatchoAmber.copy(alpha = 0.16f).compositeOver(Night), 4.5)
    }

    @Test fun successGreen() {
        check("vert clair", SuccessGreenLight, Color.White, 4.5)
        check("bouton accepter", Color.White, SuccessGreenLight, 3.0)
    }

    @Test fun outlinesAreVisible() {
        for (scheme in listOf(LightColors, DarkColors)) {
            check("contour", scheme.outline, scheme.surface, 3.0)
            check("tertiaire", scheme.tertiary, scheme.surface, 4.5)
            check("bouton", scheme.onPrimary, scheme.primary, 4.5)
            check("titre", scheme.primary, scheme.surfaceContainer, 4.5)
            check("texte secondaire", scheme.onSurfaceVariant, scheme.surfaceContainerHighest, 4.5)
            check("icône", scheme.primary, scheme.secondaryContainer, 3.0)
        }
        MatchoGradients.Match.forEach { check("logo sombre", it, DarkColors.surface, 4.5) }
    }

    @Test fun incomingBubbleTextAndEdge() {
        for (scheme in listOf(LightColors, DarkColors)) {
            check("texte bulle reçue", scheme.onSurface, scheme.incomingBubble, 4.5)
        }
    }
}
