package com.gameshelper.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val AppBg = Color(0xFFFFFFFF)
val AppSurface = Color(0xFFFFFFFF)
val AppSurfaceHi = Color(0xFFF5F6F7)
val AppBorder = Color(0xFFECEEF1)
val Accent = Color(0xFF0D9488)
val AccentSoft = Color(0x140D9488)
val AccentInk = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFF111827)
val TextSecondary = Color(0xFF6B7280)
val Gold = Color(0xFFD97706)
val Green = Color(0xFF059669)
val Dim = Color(0xFFA3A9B3)
val Danger = Color(0xFFDC2626)

private val LightColors = lightColorScheme(
    primary = Accent,
    onPrimary = Color.White,
    primaryContainer = AccentSoft,
    onPrimaryContainer = Accent,
    secondary = AppSurfaceHi,
    onSecondary = TextPrimary,
    background = AppBg,
    onBackground = TextPrimary,
    surface = AppSurface,
    onSurface = TextPrimary,
    surfaceVariant = AppSurfaceHi,
    onSurfaceVariant = TextSecondary,
    outline = AppBorder,
    outlineVariant = AppBorder,
    error = Danger,
    onError = Color.White
)

@Composable
fun GamesHelperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, content = content)
}
