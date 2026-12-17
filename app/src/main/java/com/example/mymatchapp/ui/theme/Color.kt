package com.example.mymatchapp.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// --- Couleurs de marque Matcho -------------------------------------------------------------
// Un dégradé « coucher de soleil néon » : rose électrique → corail → violet.

val MatchoPink = Color(0xFFFF2E7E)
val MatchoCoral = Color(0xFFFF6A4D)
val MatchoAmber = Color(0xFFFFB547)
val MatchoViolet = Color(0xFF7B5CFF)
val MatchoCyan = Color(0xFF3DDCFF)

/** Fond nuit profond, légèrement violacé, idéal derrière la vidéo. */
val Night = Color(0xFF0B0812)
val NightSurface = Color(0xFF15101F)
val NightSurfaceHigh = Color(0xFF211A2E)
val NightOutline = Color(0xFF3A3049)

val Dawn = Color(0xFFFFF7FA)
val DawnSurface = Color(0xFFFFFFFF)
val DawnSurfaceHigh = Color(0xFFF6ECF4)

val SuccessGreen = Color(0xFF2EE59D)

/** Dégradés réutilisables. */
object MatchoGradients {
    val Brand = listOf(MatchoPink, MatchoCoral, MatchoAmber)
    val Aurora = listOf(MatchoViolet, MatchoPink, MatchoCoral)
    val Match = listOf(MatchoCyan, MatchoViolet, MatchoPink)

    fun brand(): Brush = Brush.linearGradient(Brand)
    fun aurora(): Brush = Brush.linearGradient(Aurora)
}
