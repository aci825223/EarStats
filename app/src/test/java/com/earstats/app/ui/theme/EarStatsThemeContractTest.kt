package com.earstats.app.ui.theme

import androidx.compose.ui.graphics.Color
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.data.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EarStatsThemeContractTest {

    @Test
    fun classicDarkPaletteRemainsBitForBitUnchanged() {
        val c = EarStatsDarkColors
        assertEquals(Color(0xFF000000), c.background)
        assertEquals(Color(0xFF0F0F13), c.cardSurface)
        assertEquals(Color(0xFF17171D), c.innerSurface)
        assertEquals(Color(0xFF1E1E26), c.elevatedSurface)
        assertEquals(Color(0xFF25252E), c.borderHairline)
        assertEquals(Color(0xFFFAFAFC), c.textPrimary)
        assertEquals(Color(0xFF9A9AA8), c.textSecondary)
        assertEquals(Color(0xFF7A7A8C), c.textTertiary)
        assertEquals(Color(0xFFF5A623), c.wearAccent)
        assertEquals(Color(0xFF7C6BFF), c.musicAccent)
        assertEquals(Color(0xFF34D399), c.safeGreen)
        assertEquals(Color(0xFFF5A623), c.warnAmber)
        assertEquals(Color(0xFF1E1E26), c.barTrack)
        assertEquals(Color(0xFFFFFFFF), c.pillSelectedBg)
        assertEquals(Color(0xFFF5A623), c.dockAccent)
        assertFalse(c.isLight)
    }

    @Test
    fun classicLightPaletteRemainsBitForBitUnchanged() {
        val c = EarStatsLightColors
        assertEquals(Color(0xFFF5F5F8), c.background)
        assertEquals(Color(0xFFFFFFFF), c.cardSurface)
        assertEquals(Color(0xFFF0F0F5), c.innerSurface)
        assertEquals(Color(0xFFE8E8F0), c.elevatedSurface)
        assertEquals(Color(0xFFE2E2EC), c.borderHairline)
        assertEquals(Color(0xFF0D0D12), c.textPrimary)
        assertEquals(Color(0xFF5A5A68), c.textSecondary)
        assertEquals(Color(0xFF6E6E7E), c.textTertiary)
        assertEquals(Color(0xFFD97706), c.wearAccent)
        assertEquals(Color(0xFF5B4BDB), c.musicAccent)
        assertEquals(Color(0xFF059669), c.safeGreen)
        assertEquals(Color(0xFFB45309), c.warnAmber)
        assertEquals(Color(0xFFE7E7F0), c.barTrack)
        assertEquals(Color(0xFF121218), c.pillSelectedBg)
        assertEquals(Color(0xFFD97706), c.dockAccent)
        assertTrue(c.isLight)
    }

    @Test
    fun resolveEarStatsColorsMapsAllFourThemesCorrectly() {
        assertEquals(EarStatsDarkColors, resolveEarStatsColors(ThemeMode.DARK, AppThemeStyle.CLASSIC, systemDark = false))
        assertEquals(EarStatsLightColors, resolveEarStatsColors(ThemeMode.LIGHT, AppThemeStyle.CLASSIC, systemDark = true))
        assertEquals(EarStatsDarkColors, resolveEarStatsColors(ThemeMode.SYSTEM, AppThemeStyle.CLASSIC, systemDark = true))
        assertEquals(EarStatsLightColors, resolveEarStatsColors(ThemeMode.SYSTEM, AppThemeStyle.CLASSIC, systemDark = false))

        assertEquals(EarStatsLumenColors, resolveEarStatsColors(ThemeMode.DARK, AppThemeStyle.LUMEN, systemDark = true))
        assertTrue(EarStatsLumenColors.isLight)

        assertEquals(EarStatsNocturneColors, resolveEarStatsColors(ThemeMode.LIGHT, AppThemeStyle.NOCTURNE, systemDark = false))
        assertFalse(EarStatsNocturneColors.isLight)

        assertEquals(EarStatsPaperColors, resolveEarStatsColors(ThemeMode.DARK, AppThemeStyle.PAPER, systemDark = true))
        assertTrue(EarStatsPaperColors.isLight)
    }
}
