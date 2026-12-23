package com.earstats.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.earstats.app.R
import com.earstats.app.data.AppThemeStyle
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
    val dockAccent: Color = Color(0xFFF5A623),
    val isLight: Boolean = false
)

/**
 * Obsidian Acoustic 2.0 Dark Palette (Classic Dark — bit-for-bit preserved):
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
    dockAccent = Color(0xFFF5A623),
    isLight = false
)

/**
 * Alabaster Acoustic 2.0 Light Palette (Classic Light — bit-for-bit preserved):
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
    dockAccent = Color(0xFFD97706),
    isLight = true
)

/**
 * 1 · 流光 Lumen: Warm sunrise coral-peach liquid glass on #FAF5F1 porcelain mist.
 * Accent contrasts verified against #FAF5F1 (ink 16.0:1, secondary 5.9:1, rose-magenta 4.6:1).
 */
val EarStatsLumenColors = EarStatsColors(
    background = Color(0xFFFAF5F1),
    cardSurface = Color(0xFFFFFCFA),
    innerSurface = Color(0xFFF5ECE6),
    elevatedSurface = Color(0xFFEEE2DA),
    borderHairline = Color(0x1623171B),
    textPrimary = Color(0xFF23171B),
    textSecondary = Color(0xFF6E5A5F),
    textTertiary = Color(0xFF806D72),
    wearAccent = Color(0xFFE8590C),
    musicAccent = Color(0xFFD12F73),
    safeGreen = Color(0xFF127A52),
    warnAmber = Color(0xFFB45309),
    barTrack = Color(0xFFEDE2DC),
    pillSelectedBg = Color(0xFF23171B),
    dockAccent = Color(0xFFE0407F),
    isLight = true
)

/**
 * 2 · 夜航 Nocturne: Deep velvet obsidian (#0B0709) with warm ember-coral & neon rose filaments.
 */
val EarStatsNocturneColors = EarStatsColors(
    background = Color(0xFF0B0709),
    cardSurface = Color(0xFF161013),
    innerSurface = Color(0xFF1E1519),
    elevatedSurface = Color(0xFF281C22),
    borderHairline = Color(0x1AFFF5F0),
    textPrimary = Color(0xFFFFF5F0),
    textSecondary = Color(0xFFB9ACA6),
    textTertiary = Color(0xFF8E827D),
    wearAccent = Color(0xFFFF8A5C),
    musicAccent = Color(0xFFF04C8E),
    safeGreen = Color(0xFF34D399),
    warnAmber = Color(0xFFF5A623),
    barTrack = Color(0xFF241A1E),
    pillSelectedBg = Color(0xFFFFF5F0),
    dockAccent = Color(0xFFFF8A5C),
    isLight = false
)

/**
 * 3 · 纸本 Paper: Warm archival book paper (#F3ECDF) with espresso ink (#2A1D16), serif headings & mono indices.
 */
val EarStatsPaperColors = EarStatsColors(
    background = Color(0xFFF3ECDF),
    cardSurface = Color(0xFFFBF6EC),
    innerSurface = Color(0xFFEBE2D2),
    elevatedSurface = Color(0xFFE2D7C4),
    borderHairline = Color(0x242A1D16),
    textPrimary = Color(0xFF2A1D16),
    textSecondary = Color(0xFF6B5748),
    textTertiary = Color(0xFF7A6656),
    wearAccent = Color(0xFF8F5410),
    musicAccent = Color(0xFF2A1D16),
    safeGreen = Color(0xFF2F6B4C),
    warnAmber = Color(0xFF8F5410),
    barTrack = Color(0xFFE4D9C7),
    pillSelectedBg = Color(0xFF2A1D16),
    dockAccent = Color(0xFF2A1D16),
    isLight = true
)

/**
 * Bundled OFL typography for Lumen, Nocturne, and Paper themes:
 * - Outfit variable (thin/light geometric numerals)
 * - Noto Serif SC variable (editorial book headings & Paper numerals)
 * - DM Mono (archival timestamps & indices)
 */
@OptIn(ExperimentalTextApi::class)
object EarStatsFonts {
    val OutfitDisplay: FontFamily by lazy {
        FontFamily(
            Font(
                resId = R.font.outfit_variable,
                weight = FontWeight.ExtraLight,
                variationSettings = FontVariation.Settings(FontVariation.weight(200))
            ),
            Font(
                resId = R.font.outfit_variable,
                weight = FontWeight.Light,
                variationSettings = FontVariation.Settings(FontVariation.weight(300))
            ),
            Font(
                resId = R.font.outfit_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400))
            ),
            Font(
                resId = R.font.outfit_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500))
            ),
            Font(
                resId = R.font.outfit_variable,
                weight = FontWeight.SemiBold,
                variationSettings = FontVariation.Settings(FontVariation.weight(600))
            )
        )
    }

    val NotoSerif: FontFamily by lazy {
        FontFamily(
            Font(
                resId = R.font.noto_serif_sc_variable,
                weight = FontWeight.ExtraLight,
                variationSettings = FontVariation.Settings(FontVariation.weight(200))
            ),
            Font(
                resId = R.font.noto_serif_sc_variable,
                weight = FontWeight.Light,
                variationSettings = FontVariation.Settings(FontVariation.weight(300))
            ),
            Font(
                resId = R.font.noto_serif_sc_variable,
                weight = FontWeight.Normal,
                variationSettings = FontVariation.Settings(FontVariation.weight(400))
            ),
            Font(
                resId = R.font.noto_serif_sc_variable,
                weight = FontWeight.Medium,
                variationSettings = FontVariation.Settings(FontVariation.weight(500))
            )
        )
    }

    val DmMono: FontFamily by lazy {
        FontFamily(
            Font(resId = R.font.dm_mono_regular, weight = FontWeight.Normal),
            Font(resId = R.font.dm_mono_medium, weight = FontWeight.Medium)
        )
    }
}

fun resolveEarStatsColors(themeMode: ThemeMode, appThemeStyle: AppThemeStyle, systemDark: Boolean): EarStatsColors =
    when (appThemeStyle) {
        AppThemeStyle.CLASSIC -> {
            val dark = themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && systemDark)
            if (dark) EarStatsDarkColors else EarStatsLightColors
        }
        AppThemeStyle.LUMEN -> EarStatsLumenColors
        AppThemeStyle.NOCTURNE -> EarStatsNocturneColors
        AppThemeStyle.PAPER -> EarStatsPaperColors
    }

val LocalEarStatsColors = staticCompositionLocalOf { EarStatsDarkColors }
val LocalEarStatsThemeStyle = staticCompositionLocalOf { AppThemeStyle.CLASSIC }

@Composable
fun EarStatsTheme(
    themeMode: ThemeMode,
    appThemeStyle: AppThemeStyle = AppThemeStyle.CLASSIC,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val target = resolveEarStatsColors(themeMode, appThemeStyle, systemDark)
    // Smooth dreamy chromatic glide when switching themes (zero harsh flash!)
    val animBg by animateColorAsState(target.background, tween(420), label = "theme_bg")
    val animCard by animateColorAsState(target.cardSurface, tween(420), label = "theme_card")
    val animWear by animateColorAsState(target.wearAccent, tween(420), label = "theme_wear")
    val animMusic by animateColorAsState(target.musicAccent, tween(420), label = "theme_music")
    val animDock by animateColorAsState(target.dockAccent, tween(420), label = "theme_dock")

    val c = if (appThemeStyle == AppThemeStyle.CLASSIC && animBg == target.background) {
        target
    } else {
        target.copy(
            background = animBg,
            cardSurface = animCard,
            wearAccent = animWear,
            musicAccent = animMusic,
            dockAccent = animDock
        )
    }
    val scheme = (if (c.isLight) lightColorScheme() else darkColorScheme()).copy(
        primary = c.musicAccent,
        surface = c.cardSurface,
        surfaceVariant = c.innerSurface,
        background = c.background,
        onSurface = c.textPrimary,
        onBackground = c.textPrimary,
        onSurfaceVariant = c.textSecondary,
        outlineVariant = c.borderHairline
    )
    CompositionLocalProvider(
        LocalEarStatsColors provides c,
        LocalEarStatsThemeStyle provides appThemeStyle,
        LocalContentColor provides c.textPrimary
    ) {
        MaterialTheme(colorScheme = scheme) {
            ProvideTextStyle(TextStyle(fontFeatureSettings = "tnum"), content)
        }
    }
}
