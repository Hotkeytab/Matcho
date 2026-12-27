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
import androidx.compose.ui.graphics.luminance
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.unit.dp

internal val DarkColors = darkColorScheme(
    surfaceDim = Night,
    surfaceBright = NightSurfaceHigh,
    surfaceTint = MatchoBlush,
    inverseSurface = DawnSurfaceHigh,
    inverseOnSurface = Night,
    inversePrimary = AccentTextLight,
    primary = MatchoBlush,
    onPrimary = Color(0xFF5D1030),
    primaryContainer = Color(0xFF7A1D42),
    onPrimaryContainer = Color(0xFFFFD9E3),
    secondary = MatchoPeach,
    onSecondary = Color(0xFF4A1A05),
    secondaryContainer = Color(0xFF6B2E12),
    onSecondaryContainer = Color(0xFFFFE3D3),
    tertiary = Color(0xFFE5B8F2),
    onTertiary = Color(0xFF3A1F4D),
    tertiaryContainer = Color(0xFF543566),
    onTertiaryContainer = Color(0xFFF6DDFF),
    background = Night,
    onBackground = Color(0xFFF6EEF5),
    surface = NightSurface,
    onSurface = Color(0xFFF6EEF5),
    surfaceVariant = NightSurfaceHigh,
    onSurfaceVariant = Color(0xFFD9C6D6),
    surfaceContainerLowest = Night,
    surfaceContainerLow = Color(0xFF221329),
    surfaceContainer = NightSurface,
    surfaceContainerHigh = NightSurfaceHigh,
    surfaceContainerHighest = Color(0xFF46304F),
    // Contours de composants : 3:1 minimum (Material 3 / WCAG 1.4.11). Variante = séparateurs décoratifs.
    outline = Color(0xFFA68FA3),
    outlineVariant = Color(0xFF55405C),
    error = Color(0xFFFFA59B),
    onError = Color(0xFF470800),
)

internal val LightColors = lightColorScheme(
    surfaceDim = Color(0xFFF2E8E3),
    surfaceBright = Color.White,
    surfaceTint = AccentTextLight,
    inverseSurface = NightSurfaceHigh,
    inverseOnSurface = Color.White,
    inversePrimary = MatchoBlush,
    primary = MatchoRaspberryDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3EA),
    onPrimaryContainer = Color(0xFF5D1030),
    secondary = MatchoEmber,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE6D9),
    onSecondaryContainer = Color(0xFF5A1E04),
    tertiary = Color(0xFF6B3F86),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFF3E2FA),
    onTertiaryContainer = MatchoPlum,
    background = Dawn,
    onBackground = MatchoPlum,
    surface = DawnSurface,
    onSurface = MatchoPlum,
    surfaceVariant = Color(0xFFF6ECE8),
    onSurfaceVariant = Color(0xFF6B4E66),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFFFBF8),
    surfaceContainer = Color(0xFFFFF8F4),
    // Fenêtres, menus, panneaux : blanc crème neutre comme la maquette Corail Romance validée ;
    // le rose poudré reste réservé aux accents (primaryContainer).
    surfaceContainerHigh = Color(0xFFFCF3EF),
    surfaceContainerHighest = Color(0xFFF6EBE6),
    outline = Color(0xFF8A6E84),
    outlineVariant = Color(0xFFE8DDE0),
    error = Color(0xFFBA3028),
)

/** Vrai en thème clair (fond lumineux). */
val ColorScheme.isLight: Boolean get() = background.luminance() > 0.5f

/** Accent pour le texte (compteurs, heures non lues, liens) : toujours ≥ 4,5:1 sur le fond. */
val ColorScheme.accentText: Color get() = if (isLight) AccentTextLight else MatchoBlush

val ColorScheme.lettering get() = MatchoGradients.lettering(isLight)

/** Vert « en ligne », gains de jetons, validations. */
val ColorScheme.success: Color get() = if (isLight) SuccessGreenLight else SuccessGreen

/** Jetons : texte/icône et pastille. */
val ColorScheme.coin: Color get() = if (isLight) CoinTextLight else MatchoAmber
val ColorScheme.coinContainer: Color get() = if (isLight) CoinContainerLight else MatchoAmber.copy(alpha = 0.16f)

/** Bulle reçue : blanche sur le fond à motifs en clair, avec un contour visible. */
val ColorScheme.incomingBubble: Color get() = if (isLight) Color.White else surfaceContainerHighest
val ColorScheme.incomingBubbleBorder: Color get() = if (isLight) Color(0xFFF0D2DC) else Color(0xFF5E4566)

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
