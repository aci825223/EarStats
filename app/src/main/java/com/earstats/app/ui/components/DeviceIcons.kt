package com.earstats.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.earstats.app.R
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors

val DeviceIconKey.displayLabel: String
    get() = when (this) {
        DeviceIconKey.BUDS_CASE -> "耳机仓"
        DeviceIconKey.AIRPODS_PRO -> "入耳式"
        DeviceIconKey.OVER_EAR -> "头戴式"
        DeviceIconKey.EARPODS -> "有线耳塞"
        DeviceIconKey.USB_C -> "USB-C"
        DeviceIconKey.OPEN_EAR_CLIP -> "耳夹式"
        DeviceIconKey.NECKBAND -> "颈挂式"
    }

@get:DrawableRes
private val DeviceIconKey.studioDrawableRes: Int
    get() = when (this) {
        DeviceIconKey.OVER_EAR -> R.drawable.hw_over_ear
        DeviceIconKey.OPEN_EAR_CLIP -> R.drawable.hw_open_ear_clip
        DeviceIconKey.AIRPODS_PRO -> R.drawable.hw_in_ear_stem
        DeviceIconKey.BUDS_CASE -> R.drawable.hw_buds_case
        DeviceIconKey.EARPODS -> R.drawable.hw_wired_earbuds
        DeviceIconKey.USB_C -> R.drawable.hw_usb_dac
        DeviceIconKey.NECKBAND -> R.drawable.hw_neckband
    }

private val DeviceIconKey.isDarkHardware: Boolean
    get() = this == DeviceIconKey.OVER_EAR || this == DeviceIconKey.OPEN_EAR_CLIP

/**
 * High-resolution official-style studio product promotional renders with native alpha transparency,
 * subtle floating ground shadow, and dark-mode rim backlight for graphite hardware.
 */
@Composable
fun DeviceIcon(
    iconKey: DeviceIconKey,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val isLight = LocalEarStatsColors.current == EarStatsLightColors
    Box(
        modifier = modifier
            .size(64.dp)
            .drawBehind {
                // Soft elliptical contact shadow under floating hardware
                val rx = size.width * 0.36f
                val ry = size.height * 0.068f
                val cy = size.height * 0.92f
                drawOval(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = if (isLight) 0.14f else 0.42f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, cy),
                        radius = rx
                    ),
                    topLeft = Offset(size.width * 0.5f - rx, cy - ry),
                    size = Size(rx * 2f, ry * 2f)
                )
                // Subtle cool studio backlight on dark theme so dark matte headphones pop cleanly off OLED
                if (!isLight && iconKey.isDarkHardware) {
                    val haloColor = tint ?: Color.White
                    val r = size.minDimension * 0.52f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                haloColor.copy(alpha = 0.16f),
                                haloColor.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = r
                        ),
                        radius = r,
                        center = center
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = iconKey.studioDrawableRes),
            contentDescription = iconKey.displayLabel,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Displays a user-imported headphone photo (clean rounded framing) or floats the promotional
 * studio product render directly in space without heavy boxy borders when [framed] is false.
 */
@Composable
fun DeviceVisual(
    iconKey: DeviceIconKey,
    photoPath: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 68.dp,
    cornerRadius: Dp = 20.dp,
    framed: Boolean = false
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val bitmap = rememberDevicePhotoBitmap(photoPath)
    val shape = RoundedCornerShape(cornerRadius)

    if (bitmap != null) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.05f))
                .border(0.9.dp, accentColor.copy(alpha = if (isLight) 0.30f else 0.42f), shape),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = iconKey.displayLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    } else if (framed) {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isLight) 0.14f else 0.22f),
                            if (isLight) Color.Black.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.03f)
                        )
                    )
                )
                .border(
                    0.85.dp,
                    Brush.linearGradient(
                        colors = listOf(
                            if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.12f),
                            accentColor.copy(alpha = if (isLight) 0.28f else 0.38f)
                        )
                    ),
                    shape
                ),
            contentAlignment = Alignment.Center
        ) {
            DeviceIcon(
                iconKey = iconKey,
                tint = accentColor,
                modifier = Modifier.fillMaxSize().padding(size * 0.08f)
            )
        }
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            DeviceIcon(
                iconKey = iconKey,
                tint = accentColor,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
