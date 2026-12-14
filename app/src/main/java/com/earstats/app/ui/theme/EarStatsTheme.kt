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

val EarStatsDarkColors = EarStatsColors(Color(0xFF050507), Color(0xFF101014), Color(0xFF18181E),
    Color(0xFF212128), Color(0xFF26262F), Color(0xFFF5F5F7), Color(0xFF9A9AA8), Color(0xFF7E7E8F),
    Color(0xFFE8E8EE), Color(0xFF5B9DFF), Color(0xFF34C77B), Color(0xFFD99B38), Color(0xFF22222B), Color(0xFF2A2A35))
val EarStatsLightColors = EarStatsColors(Color(0xFFF3F3F6), Color.White, Color(0xFFF6F6F9),
    Color(0xFFECECF1), Color(0xFFE2E2E9), Color(0xFF111115), Color(0xFF5C5C68), Color(0xFF6E6E7C),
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
