package com.lilyan.geotpeu.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette sombre et sobre, un seul accent. */
object Palette {
    val Background = Color(0xFF0B0C0E)
    val Card = Color(0xFF16181C)
    val CardHigh = Color(0xFF202328)
    val Text = Color(0xFFF2F3F5)
    val Muted = Color(0xFF8B9099)
    val Accent = Color(0xFF3E6AE1)
    val Charging = Color(0xFF34C77B)
    val Warning = Color(0xFFE5A13B)
    val Error = Color(0xFFE5534B)
    val Track = Color(0xFF2A2D33)
}

@Composable
fun GeotpeuTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Palette.Accent,
            onPrimary = Color.White,
            background = Palette.Background,
            onBackground = Palette.Text,
            surface = Palette.Background,
            onSurface = Palette.Text,
            surfaceVariant = Palette.Card,
            onSurfaceVariant = Palette.Muted,
            surfaceContainer = Palette.Card,
            surfaceContainerHigh = Palette.CardHigh,
            error = Palette.Error,
        ),
        typography = Typography(
            displayLarge = TextStyle(fontSize = 96.sp, fontWeight = FontWeight.Light, letterSpacing = (-2).sp),
            titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
            titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Medium),
            bodyLarge = TextStyle(fontSize = 16.sp),
            bodyMedium = TextStyle(fontSize = 14.sp),
            labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
        ),
        content = content,
    )
}
