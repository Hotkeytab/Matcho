package com.example.mymatchapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.mymatchapp.R

/**
 * Polices Google Fonts téléchargeables (fournies par les services Google Play, mises en cache par
 * le système, aucun fichier dans l'APK). En cas d'indisponibilité, Compose retombe sur la police système.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

private fun family(name: String, vararg weights: FontWeight) =
    FontFamily(weights.map { Font(googleFont = GoogleFont(name), fontProvider = provider, weight = it) })

/** Titres : grotesque expressive, caractère fort et jeune. */
val DisplayFamily = family("Bricolage Grotesque", FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold)

/** Texte courant : géométrique, très lisible sur la vidéo. */
val BodyFamily = family("Plus Jakarta Sans", FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)

private val base = Typography()

val Typography = Typography(
    displayLarge = base.displayLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
    displayMedium = base.displayMedium.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em),
    displaySmall = base.displaySmall.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
    headlineLarge = base.headlineLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
    headlineMedium = base.headlineMedium.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.Bold, letterSpacing = (-0.01).em),
    headlineSmall = base.headlineSmall.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    titleLarge = base.titleLarge.copy(fontFamily = DisplayFamily, fontWeight = FontWeight.SemiBold),
    titleMedium = base.titleMedium.copy(fontFamily = BodyFamily, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = BodyFamily, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = BodyFamily),
    bodyMedium = base.bodyMedium.copy(fontFamily = BodyFamily),
    bodySmall = base.bodySmall.copy(fontFamily = BodyFamily),
    labelLarge = base.labelLarge.copy(fontFamily = BodyFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    labelMedium = base.labelMedium.copy(fontFamily = BodyFamily, fontWeight = FontWeight.SemiBold),
    labelSmall = base.labelSmall.copy(fontFamily = BodyFamily, fontWeight = FontWeight.SemiBold),
)

/** Logo texte « matcho » : très gras, serré. */
val LogoStyle = TextStyle(
    fontFamily = DisplayFamily,
    fontWeight = FontWeight.ExtraBold,
    fontSize = 64.sp,
    letterSpacing = (-0.05).em,
)
