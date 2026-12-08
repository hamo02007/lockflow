package com.m7md.wallrotator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Gold = Color(0xFFD4AF37)
private val GoldLight = Color(0xFFF3DC8B)
private val GoldContainer = Color(0xFF3A2F0B)
private val Ivory = Color(0xFFF5F5F0)
private val Muted = Color(0xFFA1A1AA)
private val OledBlack = Color(0xFF000000)

/** Dark Material 3 scheme — OLED black and gold. */
private val LockFlowColors = darkColorScheme(
    primary = Gold,
    onPrimary = OledBlack,
    primaryContainer = GoldContainer,
    onPrimaryContainer = GoldLight,
    secondary = Gold,
    onSecondary = OledBlack,
    secondaryContainer = Color(0xFF2A2410),
    onSecondaryContainer = GoldLight,
    tertiary = Color(0xFFFF9F0A),
    onTertiary = OledBlack,
    background = OledBlack,
    onBackground = Ivory,
    surface = OledBlack,
    onSurface = Ivory,
    surfaceVariant = Color(0xFF18181B),
    onSurfaceVariant = Muted,
    surfaceContainerLowest = OledBlack,
    surfaceContainerLow = Color(0xFF0B0B0D),
    surfaceContainer = Color(0xFF111113),
    surfaceContainerHigh = Color(0xFF18181B),
    surfaceContainerHighest = Color(0xFF222226),
    outline = Color(0xFF3F3F46),
    outlineVariant = Color(0xFF27272A),
    error = Color(0xFFFF6B6B),
    onError = OledBlack,
)

@Composable
fun LockFlowTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LockFlowColors, content = content)
}
