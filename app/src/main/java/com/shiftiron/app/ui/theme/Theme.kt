package com.shiftiron.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object ShiftColors {
    val Obsidian = Color(0xFF0E1116)
    val Charcoal = Color(0xFF161B22)
    val Cyan = Color(0xFF00D4FF)
    val OnCyan = Color(0xFF041820)
    val Steel = Color(0xFF8FB4D4)
    val Ink = Color(0xFFE7EEF5)
    val Muted = Color(0xFF93A1B2)
    val Warn = Color(0xFFE2B657)
    val Ok = Color(0xFF3DDC97)
    val Danger = Color(0xFFFF6B7A)
    val Line = Color(0xFF2C3744)
    val Panel = Color(0xFF1B222C)
    val Secondary = Color(0xFF243140)
}

private val scheme = darkColorScheme(
    primary = ShiftColors.Cyan,
    onPrimary = ShiftColors.OnCyan,
    background = ShiftColors.Obsidian,
    onBackground = ShiftColors.Ink,
    surface = ShiftColors.Charcoal,
    onSurface = ShiftColors.Ink,
    surfaceVariant = ShiftColors.Panel,
    onSurfaceVariant = ShiftColors.Muted,
    secondary = ShiftColors.Secondary,
    onSecondary = ShiftColors.Ink,
    tertiary = ShiftColors.Steel,
    error = ShiftColors.Danger,
    outline = ShiftColors.Line,
)

@Composable
fun ShiftIronTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
