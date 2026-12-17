package com.lilyan.geotpeu.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.lilyan.geotpeu.R
import androidx.compose.ui.unit.sp

/**
 * Material You : couleurs du fond d'écran sur Android 12+, suit le mode clair/sombre du téléphone.
 * En dessous d'Android 12, un schéma fixe bleu acier tient lieu de repli.
 */
@Composable
fun GeotpeuTheme(dark: Boolean = isSystemInDarkTheme(), dynamic: Boolean = true, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = when {
        dynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> FallbackDark
        else -> FallbackLight
    }
    MaterialTheme(colorScheme = colors, typography = GeotpeuTypography, content = content)
}

/**
 * Roboto Flex, téléchargée via les Google Fonts de Play Services (rien dans l'APK).
 * Tant qu'elle n'est pas là (premier lancement, hors ligne, pas de Play Services), Roboto système prend le relais.
 */
private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)
private val robotoFlex = GoogleFont("Roboto Flex")
private val RobotoFlex = FontFamily(
    listOf(FontWeight.Light, FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold).map {
        Font(googleFont = robotoFlex, fontProvider = provider, weight = it)
    }
)

private val base = Typography().let { t ->
    fun TextStyle.flex() = copy(fontFamily = RobotoFlex)
    t.copy(
        displayLarge = t.displayLarge.flex(), displayMedium = t.displayMedium.flex(), displaySmall = t.displaySmall.flex(),
        headlineLarge = t.headlineLarge.flex(), headlineMedium = t.headlineMedium.flex(), headlineSmall = t.headlineSmall.flex(),
        titleLarge = t.titleLarge.flex(), titleMedium = t.titleMedium.flex(), titleSmall = t.titleSmall.flex(),
        bodyLarge = t.bodyLarge.flex(), bodyMedium = t.bodyMedium.flex(), bodySmall = t.bodySmall.flex(),
        labelLarge = t.labelLarge.flex(), labelMedium = t.labelMedium.flex(), labelSmall = t.labelSmall.flex(),
    )
}

/** Roboto Flex sur toute l'échelle Material ; seul le grand pourcentage prend une graisse fine. Tout en sp. */
val GeotpeuTypography = base.copy(
    displayLarge = base.displayLarge.copy(
        fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.Light, letterSpacing = (-1.5).sp,
        fontFeatureSettings = "tnum",
    ),
    titleLarge = base.titleLarge.copy(fontFeatureSettings = "tnum"),
    bodySmall = base.bodySmall.copy(fontFeatureSettings = "tnum"),
)

/** Le panneau doit paraître posé au-dessus du fond studio, en clair comme en sombre. */
val ColorScheme.sheet: Color
    @Composable @ReadOnlyComposable
    get() = if (surface.luminance() < 0.5f) surfaceContainerHigh else surface

// Schémas de repli complets (Android 8 à 11), tons Material dérivés d'un bleu acier #2F5E9E.
private val FallbackLight = lightColorScheme(
    primary = Color(0xFF2F5E9E), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6E3FF), onPrimaryContainer = Color(0xFF001B3E),
    secondary = Color(0xFF555F71), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9E3F8), onSecondaryContainer = Color(0xFF121C2B),
    tertiary = Color(0xFF6E5676), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFF7D8FF), onTertiaryContainer = Color(0xFF27132F),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF9F9FF), onBackground = Color(0xFF191C20),
    surface = Color(0xFFF9F9FF), onSurface = Color(0xFF191C20),
    surfaceVariant = Color(0xFFE0E2EC), onSurfaceVariant = Color(0xFF44474E),
    outline = Color(0xFF74777F), outlineVariant = Color(0xFFC4C6D0),
    inverseSurface = Color(0xFF2E3036), inverseOnSurface = Color(0xFFF0F0F7), inversePrimary = Color(0xFFA8C8FF),
    surfaceDim = Color(0xFFD9D9E0), surfaceBright = Color(0xFFF9F9FF),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF3F3FA),
    surfaceContainer = Color(0xFFEDEDF4), surfaceContainerHigh = Color(0xFFE7E8EE),
    surfaceContainerHighest = Color(0xFFE2E2E9),
)

private val FallbackDark = darkColorScheme(
    primary = Color(0xFFA8C8FF), onPrimary = Color(0xFF003061),
    primaryContainer = Color(0xFF0E4785), onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = Color(0xFFBDC7DC), onSecondary = Color(0xFF273141),
    secondaryContainer = Color(0xFF3E4759), onSecondaryContainer = Color(0xFFD9E3F8),
    tertiary = Color(0xFFDABDE2), onTertiary = Color(0xFF3D2946),
    tertiaryContainer = Color(0xFF553F5D), onTertiaryContainer = Color(0xFFF7D8FF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF111318), onBackground = Color(0xFFE2E2E9),
    surface = Color(0xFF111318), onSurface = Color(0xFFE2E2E9),
    surfaceVariant = Color(0xFF44474E), onSurfaceVariant = Color(0xFFC4C6D0),
    outline = Color(0xFF8E9099), outlineVariant = Color(0xFF44474E),
    inverseSurface = Color(0xFFE2E2E9), inverseOnSurface = Color(0xFF2E3036), inversePrimary = Color(0xFF2F5E9E),
    surfaceDim = Color(0xFF111318), surfaceBright = Color(0xFF37393E),
    surfaceContainerLowest = Color(0xFF0C0E13), surfaceContainerLow = Color(0xFF191C20),
    surfaceContainer = Color(0xFF1D2024), surfaceContainerHigh = Color(0xFF282A2F),
    surfaceContainerHighest = Color(0xFF33353A),
)
