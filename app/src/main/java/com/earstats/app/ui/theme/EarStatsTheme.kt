package com.earstats.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import com.earstats.app.data.ThemeMode

@Immutable
data class EarStatsColors(val background: Color, val cardSurface: Color, val innerSurface: Color,
    val elevatedSurface: Color, val borderHairline: Color, val textPrimary: Color,
    val textSecondary: Color, val textTertiary: Color, val wearAccent: Color, val musicAccent: Color,
    val safeGreen: Color, val warnAmber: Color, val barTrack: Color, val pillSelectedBg: Color)

val EarStatsDarkColors = EarStatsColors(Color(0xFF09090B), Color(0xFF121215), Color(0xFF1A1A1F),
    Color(0xFF222229), Color(0xFF26262E), Color(0xFFF4F4F6), Color(0xFF8C8C98), Color(0xFF5A5A66),
    Color(0xFFE6E6EC), Color(0xFF4A9EFF), Color(0xFF34C77B), Color(0xFFD99B38), Color(0xFF23232B), Color(0xFF2A2A33))
val EarStatsLightColors = EarStatsColors(Color(0xFFF3F3F6), Color.White, Color(0xFFF6F6F9),
    Color(0xFFECECF1), Color(0xFFE2E2E9), Color(0xFF111115), Color(0xFF6B6B76), Color(0xFF9A9AA6),
    Color(0xFF1D1D24), Color(0xFF0066CC), Color(0xFF1F9D5D), Color(0xFFB87B14), Color(0xFFE6E6ED), Color(0xFFE5E5EC))
val LocalEarStatsColors = staticCompositionLocalOf { EarStatsDarkColors }

@Composable fun EarStatsTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val dark = themeMode == ThemeMode.DARK || themeMode == ThemeMode.SYSTEM && isSystemInDarkTheme()
    val c = if (dark) EarStatsDarkColors else EarStatsLightColors
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(primary=c.musicAccent,
        surface=c.cardSurface, surfaceVariant=c.innerSurface, background=c.background, onSurface=c.textPrimary,
        onBackground=c.textPrimary, onSurfaceVariant=c.textSecondary, outlineVariant=c.borderHairline)
    CompositionLocalProvider(LocalEarStatsColors provides c, LocalContentColor provides c.textPrimary) {
        MaterialTheme(colorScheme=scheme) { ProvideTextStyle(TextStyle(fontFeatureSettings="tnum"), content) }
    }
}
