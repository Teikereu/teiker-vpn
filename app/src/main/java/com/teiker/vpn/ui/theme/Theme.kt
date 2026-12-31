package com.teiker.vpn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TeikerColors = darkColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF1B2A4A),
    onPrimaryContainer = Color(0xFFDCE7FF),
    secondary = AccentCyan,
    onSecondary = Color(0xFF06202A),
    tertiary = AccentViolet,
    background = Bg,
    onBackground = TextPrimary,
    surface = Bg,
    onSurface = TextPrimary,
    surfaceVariant = CardBg,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = CardBg,
    surfaceContainerHigh = CardBgHigh,
    outline = StrokeColor,
    outlineVariant = StrokeSoft,
    error = Danger,
    onError = Color(0xFF2A0D0D)
)

@Composable
fun TeikerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = TeikerColors,
        typography = TeikerTypography,
        content = content
    )
}
