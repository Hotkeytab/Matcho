package com.example.mymatchapp.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Palette « Corail Romance » (maquette B, choisie le 26/12/2026).
// Actions, accents et tons clairs pour les surfaces sombres.
val MatchoRaspberry = Color(0xFFD6336C)
/** Framboise foncée : fond des actions à texte blanc (5,7:1). */
val MatchoRaspberryDeep = Color(0xFFC2255C)
/** Orange brûlé : fin du dégradé de marque, texte blanc (5,2:1). */
val MatchoEmber = Color(0xFFC2410C)
val MatchoBlush = Color(0xFFFFB1C8)
val MatchoPeach = Color(0xFFFFC7A6)
val MatchoPowder = Color(0xFFFFD6E0)
val MatchoPlum = Color(0xFF3A1F4D)
val MatchoApricot = Color(0xFFFF995C)
val MatchoAmber = Color(0xFFFFB547)

val Night = Color(0xFF1C0F24)
val NightSurface = Color(0xFF28172F)
val NightSurfaceHigh = Color(0xFF3A2343)
/** Crème Corail Romance. */
val Dawn = Color(0xFFFFF6F0)
val DawnSurface = Color.White
val DawnSurfaceHigh = Color(0xFFFFE3EA)
val SuccessGreen = Color(0xFF2EE59D)

object MatchoGradients {
    // Réservé aux fonds portant du texte et des pictogrammes blancs.
    val BrandStrong = listOf(MatchoRaspberryDeep, MatchoEmber)
    val Match = listOf(MatchoBlush, MatchoPowder, MatchoPeach)

    fun brand(): Brush = Brush.linearGradient(BrandStrong)
    fun lettering(light: Boolean): Brush = if (light) brand() else Brush.linearGradient(Match)
}

/** Framboise profonde pour le texte d'accent sur crème (6,4:1). */
val AccentTextLight = Color(0xFFAD1F53)
/** Vert « en ligne / succès » lisible sur fond clair (5,1:1 sur crème). */
val SuccessGreenLight = Color(0xFF00794A)
/** Jetons : ambre foncé sur pastille ambre pâle en clair (5,2:1). */
val CoinTextLight = Color(0xFF8A5000)
val CoinContainerLight = Color(0xFFFFE2BF)
