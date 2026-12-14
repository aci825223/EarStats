package com.earstats.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.earstats.app.data.ThemeMode

@Immutable
data class EarStatsColors(
    val background: Color,
    val cardSurface: Color,
    val innerSurface: Color,
    val elevatedSurface: Color,
    val borderHairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val wearAccent: Color,
    val musicAccent: Color,
    val safeGreen: Color,
    val warnAmber: Color,
    val barTrack: Color,
    val pillSelectedBg: Color,
    val dockAccent: Color = Color(0xFFF5A623)
)

/**
 * Obsidian Acoustic 2.0 Dark Palette:
 * Pure #000000 OLED void so luminous dot matrices, aurora glows, and crisp specular hairlines float like hardware jewels.
 */
val EarStatsDarkColors = EarStatsColors(
    background = Color(0xFF000000),
    cardSurface = Color(0xFF0F0F13),
    innerSurface = Color(0xFF17171D),
    elevatedSurface = Color(0xFF1E1E26),
    borderHairline = Color(0xFF25252E),
    textPrimary = Color(0xFFFAFAFC),
    textSecondary = Color(0xFF9A9AA8),
    textTertiary = Color(0xFF7A7A8C),
    wearAccent = Color(0xFFF5A623),
    musicAccent = Color(0xFF7C6BFF),
    safeGreen = Color(0xFF34D399),
    warnAmber = Color(0xFFF5A623),
    barTrack = Color(0xFF1E1E26),
    pillSelectedBg = Color(0xFFFFFFFF),
    dockAccent = Color(0xFFF5A623)
)

/**
 * Alabaster Acoustic 2.0 Light Palette:
 * Clean gallery-grade warm porcelain canvas with crisp obsidian typography and balanced contrast.
 */
val EarStatsLightColors = EarStatsColors(
    background = Color(0xFFF5F5F8),
    cardSurface = Color(0xFFFFFFFF),
    innerSurface = Color(0xFFF0F0F5),
    elevatedSurface = Color(0xFFE8E8F0),
    borderHairline = Color(0xFFE2E2EC),
    textPrimary = Color(0xFF0D0D12),
    textSecondary = Color(0xFF5A5A68),
    textTertiary = Color(0xFF6E6E7E),
    wearAccent = Color(0xFFD97706),
    musicAccent = Color(0xFF5B4BDB),
    safeGreen = Color(0xFF059669),
    warnAmber = Color(0xFFB45309),
    barTrack = Color(0xFFE7E7F0),
    pillSelectedBg = Color(0xFF121218),
    dockAccent = Color(0xFFD97706)
)

val LocalEarStatsColors = staticCompositionLocalOf { EarStatsDarkColors }

@Composable
fun EarStatsTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme())
    val c = if (dark) EarStatsDarkColors else EarStatsLightColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = c.musicAccent,
        surface = c.cardSurface,
        surfaceVariant = c.innerSurface,
        background = c.background,
        onSurface = c.textPrimary,
        onBackground = c.textPrimary,
        onSurfaceVariant = c.textSecondary,
        outlineVariant = c.borderHairline
    )
    CompositionLocalProvider(LocalEarStatsColors provides c, LocalContentColor provides c.textPrimary) {
        MaterialTheme(colorScheme = scheme) {
            ProvideTextStyle(TextStyle(fontFeatureSettings = "tnum"), content)
        }
    }
}
