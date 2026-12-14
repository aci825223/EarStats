package com.earstats.app.ui.components

import androidx.compose.ui.graphics.Color
import kotlin.math.abs

data class DeviceAccentPreset(
    val id: String,
    val name: String,
    val hex: String,
    val darkColor: Color,
    val lightColor: Color
)

/**
 * Curated high-aesthetic OLED accent palette inspired by luminous acoustic hardware lighting.
 * Dark colors glow vividly against pure charcoal/OLED canvases; light colors retain crisp contrast.
 */
object DeviceAccentPalette {
    val presets: List<DeviceAccentPreset> = listOf(
        DeviceAccentPreset("violet", "星云紫", "#7C6BFF", Color(0xFF7C6BFF), Color(0xFF4F3FD1)),
        DeviceAccentPreset("amber", "熔岩橙", "#FF8A3D", Color(0xFFFF8A3D), Color(0xFFB54F0D)),
        DeviceAccentPreset("cyan", "极光青", "#2DD4BF", Color(0xFF2DD4BF), Color(0xFF0A7D73)),
        DeviceAccentPreset("lavender", "暮光薰", "#A78BFA", Color(0xFFA78BFA), Color(0xFF6D28D9)),
        DeviceAccentPreset("rose", "霓虹玫", "#F472B6", Color(0xFFF472B6), Color(0xFFBE185D)),
        DeviceAccentPreset("sky", "晴空蓝", "#38BDF8", Color(0xFF38BDF8), Color(0xFF0369A1)),
        DeviceAccentPreset("emerald", "翡冷翠", "#34D399", Color(0xFF34D399), Color(0xFF047857)),
        DeviceAccentPreset("coral", "绯红焰", "#FB7185", Color(0xFFFB7185), Color(0xFFBE123C))
    )

    fun parseHexOrNull(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLongOrNull(16) ?: return null
        return when (clean.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> null
        }
    }

    fun resolve(deviceId: String, accentColorHex: String?, isLight: Boolean): Color {
        if (!accentColorHex.isNullOrBlank()) {
            presets.firstOrNull { it.hex.equals(accentColorHex.trim(), ignoreCase = true) }?.let {
                return if (isLight) it.lightColor else it.darkColor
            }
            parseHexOrNull(accentColorHex)?.let { parsed ->
                return if (isLight) darkenForLight(parsed) else parsed
            }
        }
        val idx = abs(deviceId.hashCode()) % presets.size
        val preset = presets[idx]
        return if (isLight) preset.lightColor else preset.darkColor
    }

    private fun darkenForLight(color: Color): Color = Color(
        red = (color.red * 0.78f).coerceIn(0f, 1f),
        green = (color.green * 0.78f).coerceIn(0f, 1f),
        blue = (color.blue * 0.78f).coerceIn(0f, 1f),
        alpha = 1f
    )
}
