package com.lilyan.geotpeu.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Couleurs de l'appli, lues dans le thème Material : elles suivent le mode clair/sombre
 * et les couleurs du fond d'écran (Material You) sur Android 12+.
 */
object Palette {
    val Background: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background
    val Card: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainer
    val CardHigh: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHigh
    val Text: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurface
    val Muted: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant
    val Accent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
    val OnAccent: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onPrimary
    val Track: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceContainerHighest
    val Error: Color @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.error
    val Charging: Color @Composable @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFF34C77B) else Color(0xFF1E8E55)
    val Warning: Color @Composable @ReadOnlyComposable
        get() = if (isSystemInDarkTheme()) Color(0xFFE5A13B) else Color(0xFFB36B00)
}

@Composable
fun GeotpeuTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    val base = Typography()
    MaterialTheme(
        colorScheme = colors,
        typography = base.copy(
            displayLarge = base.displayLarge.copy(fontSize = 96.sp, lineHeight = 100.sp, fontWeight = FontWeight.Light),
        ),
        content = content,
    )
}
