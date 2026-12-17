package com.example.mymatchapp.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColors = darkColorScheme(
    primary = MatchoPink,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF5C0F33),
    onPrimaryContainer = Color(0xFFFFD9E4),
    secondary = MatchoViolet,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF2E2266),
    onSecondaryContainer = Color(0xFFE4DDFF),
    tertiary = MatchoAmber,
    onTertiary = Color(0xFF2B1700),
    background = Night,
    onBackground = Color(0xFFF4EEF8),
    surface = NightSurface,
    onSurface = Color(0xFFF4EEF8),
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFC9BFD6),
    surfaceContainerLowest = Night,
    surfaceContainerLow = Color(0xFF120D1B),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2B2339),
    outline = NightOutline,
    outlineVariant = Color(0xFF2A2236),
    error = Color(0xFFFF6B81),
    onError = Color(0xFF3D0010),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFE0115F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E4),
    onPrimaryContainer = Color(0xFF3E0020),
    secondary = Color(0xFF5B3FE0),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4DDFF),
    onSecondaryContainer = Color(0xFF1A0A5C),
    tertiary = Color(0xFFB86E00),
    background = Dawn,
    onBackground = Color(0xFF1D1424),
    surface = DawnSurface,
    onSurface = Color(0xFF1D1424),
    surfaceVariant = DawnSurfaceHigh,
    onSurfaceVariant = Color(0xFF5C4F66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFF9FC),
    surfaceContainer = Color(0xFFFBF1F7),
    surfaceContainerHigh = DawnSurfaceHigh,
    surfaceContainerHighest = Color(0xFFEFE2EC),
    outline = Color(0xFFD5C6D6),
    outlineVariant = Color(0xFFEADDE9),
    error = Color(0xFFD3173F),
)

/** Formes très arrondies, signature Material 3 Expressive. */
val MatchoShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(30.dp),
    extraLarge = RoundedCornerShape(40.dp),
)

/**
 * Thème Matcho : couleurs de marque fixes (pas de couleur dynamique, pour garder l'identité),
 * typographie Google Fonts et mouvements « expressive » à ressorts de Material 3.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MyMatchappTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialExpressiveTheme(
        colorScheme = colors,
        motionScheme = MotionScheme.expressive(),
        shapes = MatchoShapes,
        typography = Typography,
    ) {
        // Le contenu est posé sur le fond aurore (pas sur une Surface) : couleur de texte par défaut explicite.
        CompositionLocalProvider(LocalContentColor provides colors.onBackground, content = content)
    }
}
