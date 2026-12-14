package com.earstats.app.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/**
 * Studio-lit dimensional 3D hardware illustrations rendered on Canvas with soft cast shadows,
 * metallic/pearlescent gradients, specular rim highlights, and realistic charging-case depth.
 */
@Composable
fun DeviceIcon(
    iconKey: DeviceIconKey,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val isLight = LocalEarStatsColors.current == EarStatsLightColors
    Canvas(modifier.size(64.dp)) {
        val s = size.minDimension / 64f
        translate(center.x - 32f * s, center.y - 32f * s) {
            scale(s, s, Offset.Zero) {
                when (iconKey) {
                    DeviceIconKey.OVER_EAR -> drawStudioOverEar(isLight)
                    DeviceIconKey.OPEN_EAR_CLIP -> drawStudioOpenEarClip(isLight)
                    DeviceIconKey.AIRPODS_PRO -> drawStudioAirPodsCase(isLight)
                    DeviceIconKey.BUDS_CASE -> drawStudioBudsCase(isLight)
                    DeviceIconKey.EARPODS -> drawStudioEarPods(isLight)
                    DeviceIconKey.USB_C -> drawStudioUsbC(isLight)
                    DeviceIconKey.NECKBAND -> drawStudioNeckband(isLight)
                }
            }
        }
    }
}

private fun DrawScope.drawGroundShadow(cy: Float = 57f, rx: Float = 20f, ry: Float = 4.2f, alpha: Float = 0.42f) {
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color.Black.copy(alpha = alpha), Color.Transparent),
            center = Offset(32f, cy),
            radius = rx
        ),
        topLeft = Offset(32f - rx, cy - ry),
        size = Size(rx * 2f, ry * 2f)
    )
}

/** Matte graphite studio over-ear headphones (Sony WH-1000XM5 inspired) */
private fun DrawScope.drawStudioOverEar(isLight: Boolean) {
    drawGroundShadow(cy = 57.5f, rx = 21f, ry = 3.8f, alpha = if (isLight) 0.20f else 0.55f)
    val bandBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF646672), Color(0xFF3E404A), Color(0xFF282930)),
        start = Offset(14f, 6f),
        end = Offset(50f, 32f)
    )
    // Outer headband
    drawArc(
        brush = bandBrush,
        startAngle = 186f,
        sweepAngle = 168f,
        useCenter = false,
        topLeft = Offset(11f, 7f),
        size = Size(42f, 44f),
        style = Stroke(width = 4.6f, cap = StrokeCap.Round)
    )
    // Top specular rim on headband
    drawArc(
        color = Color.White.copy(alpha = 0.28f),
        startAngle = 218f,
        sweepAngle = 104f,
        useCenter = false,
        topLeft = Offset(12.2f, 7.6f),
        size = Size(39.6f, 41f),
        style = Stroke(width = 1.1f, cap = StrokeCap.Round)
    )
    // Metallic slider forks
    drawLine(Color(0xFF8B8E9C), Offset(13.5f, 27f), Offset(14.5f, 34f), strokeWidth = 2.0f, cap = StrokeCap.Round)
    drawLine(Color(0xFF8B8E9C), Offset(50.5f, 27f), Offset(49.5f, 34f), strokeWidth = 2.0f, cap = StrokeCap.Round)

    // Left & Right sculpted earcups + plush inner cushions
    for (side in listOf(-1f, 1f)) {
        val isLeft = side < 0f
        val cupX = if (isLeft) 11f else 39f
        val cushionX = if (isLeft) 21.5f else 37.5f
        val cupBrush = Brush.linearGradient(
            colors = listOf(Color(0xFF6B6E7B), Color(0xFF3D3F49), Color(0xFF23242B)),
            start = Offset(cupX, 30f),
            end = Offset(cupX + 14f, 54f)
        )
        // Outer shell
        drawRoundRect(
            brush = cupBrush,
            topLeft = Offset(cupX, 30f),
            size = Size(13.5f, 23f),
            cornerRadius = CornerRadius(6.8f, 6.8f)
        )
        // Subtle metallic highlight stripe
        drawRoundRect(
            color = Color.White.copy(alpha = 0.18f),
            topLeft = Offset(if (isLeft) cupX + 2.2f else cupX + 9.2f, 33.5f),
            size = Size(2f, 14f),
            cornerRadius = CornerRadius(1f, 1f)
        )
        // Inner memory-foam cushion
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF2B2C34), Color(0xFF191A20)),
                startY = 31f,
                endY = 53f
            ),
            topLeft = Offset(cushionX, 31.2f),
            size = Size(5.2f, 20.6f),
            cornerRadius = CornerRadius(2.6f, 2.6f)
        )
    }
}

/** Dark metallic open charging case with twin glossy C-bridge open-ear clip buds (FreeClip 2 inspired) */
private fun DrawScope.drawStudioOpenEarClip(isLight: Boolean) {
    drawGroundShadow(cy = 56.5f, rx = 22f, ry = 4f, alpha = if (isLight) 0.20f else 0.55f)
    // Open upper lid behind buds
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF424552), Color(0xFF24262E)),
            startY = 9f,
            endY = 30f
        ),
        topLeft = Offset(12f, 9f),
        size = Size(40f, 22f),
        cornerRadius = CornerRadius(11f, 11f)
    )
    // Inner dark cavity of case
    drawRoundRect(
        color = Color(0xFF14151B),
        topLeft = Offset(14.5f, 14f),
        size = Size(35f, 22f),
        cornerRadius = CornerRadius(9f, 9f)
    )
    // Twin glossy C-bridge clip buds resting inside
    for (i in 0..1) {
        val cx = if (i == 0) 24.5f else 39.5f
        val left = i == 0
        drawArc(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFB4B8C8), Color(0xFF6D7182)),
                start = Offset(cx - 5f, 18f),
                end = Offset(cx + 5f, 33f)
            ),
            startAngle = if (left) 120f else -60f,
            sweepAngle = 120f,
            useCenter = false,
            topLeft = Offset(cx - 5.5f, 18.5f),
            size = Size(11f, 14f),
            style = Stroke(2.3f, cap = StrokeCap.Round)
        )
        // Glossy acoustic sphere with specular glint
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFE0E4F2), Color(0xFF6B7080), Color(0xFF333642)),
                center = Offset(cx - 1f, 21f),
                radius = 5.5f
            ),
            radius = 4.6f,
            center = Offset(cx, 22.5f)
        )
    }
    // Lower obsidian charging case body
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF3A3C48), Color(0xFF22242C), Color(0xFF17181E)),
            startY = 29f,
            endY = 55f
        ),
        topLeft = Offset(10.5f, 29.5f),
        size = Size(43f, 25f),
        cornerRadius = CornerRadius(11.5f, 11.5f)
    )
    // Top chamfer specular edge + subtle status LED
    drawLine(Color.White.copy(alpha = 0.22f), Offset(16f, 30.2f), Offset(48f, 30.2f), strokeWidth = 0.9f)
    drawCircle(Color(0xFF5EEAD4), radius = 1.4f, center = Offset(32f, 41.5f))
}

/** Pearlescent white open AirPods charging case with twin sculpted buds (AirPods 4 / Pro inspired) */
private fun DrawScope.drawStudioAirPodsCase(isLight: Boolean) {
    drawGroundShadow(cy = 56.5f, rx = 20f, ry = 3.8f, alpha = if (isLight) 0.18f else 0.50f)
    // Open upper lid
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFF6F7FB), Color(0xFFD5D7E0)),
            startY = 9f,
            endY = 29f
        ),
        topLeft = Offset(15f, 9f),
        size = Size(34f, 19f),
        cornerRadius = CornerRadius(10f, 10f)
    )
    // Inner recessed tray
    drawRoundRect(
        color = Color(0xFFB7BAC7),
        topLeft = Offset(17.5f, 15.5f),
        size = Size(29f, 16f),
        cornerRadius = CornerRadius(7f, 7f)
    )
    // Twin pearlescent AirPods heads peeking up
    for (i in 0..1) {
        val cx = if (i == 0) 25.5f else 38.5f
        val isLeft = i == 0
        // Stem
        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFD2D5E0)),
                startX = cx - 2.5f,
                endX = cx + 2.5f
            ),
            topLeft = Offset(cx - 2.2f, 23f),
            size = Size(4.4f, 11f),
            cornerRadius = CornerRadius(2f, 2f)
        )
        // Earbud acoustic head
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color(0xFFE6E8F0), Color(0xFFBEC2D0)),
                center = Offset(cx - 1.5f, 19f),
                radius = 7f
            ),
            radius = 5.4f,
            center = Offset(cx + if (isLeft) 1.2f else -1.2f, 21f)
        )
        // Acoustic vent dot
        drawOval(
            color = Color(0xFF32353E),
            topLeft = Offset(cx + if (isLeft) -1.6f else -0.8f, 19.8f),
            size = Size(2.4f, 1.5f)
        )
    }
    // Lower white charging case body
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFE9EBF2), Color(0xFFCACDD9)),
            startY = 29f,
            endY = 54.5f
        ),
        topLeft = Offset(13.5f, 29f),
        size = Size(37f, 25f),
        cornerRadius = CornerRadius(11.5f, 11.5f)
    )
    // Lip indentation + warm green LED
    drawRoundRect(
        color = Color(0xFFB8BCC9),
        topLeft = Offset(26.5f, 30.2f),
        size = Size(11f, 2f),
        cornerRadius = CornerRadius(1f, 1f)
    )
    drawCircle(Color(0xFF34D399), radius = 1.4f, center = Offset(32f, 40.5f))
}

/** Sculpted pebble charging case (FreeBuds / Enco style) */
private fun DrawScope.drawStudioBudsCase(isLight: Boolean) {
    drawGroundShadow(cy = 55f, rx = 22f, ry = 4f, alpha = if (isLight) 0.18f else 0.52f)
    drawRoundRect(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFE9ECF5), Color(0xFFBFC4D4), Color(0xFF8C92A4)),
            start = Offset(12f, 15f),
            end = Offset(52f, 52f)
        ),
        topLeft = Offset(9f, 15f),
        size = Size(46f, 36f),
        cornerRadius = CornerRadius(17f, 17f)
    )
    // Top specular highlight reflection
    drawOval(
        color = Color.White.copy(alpha = 0.42f),
        topLeft = Offset(16f, 17.5f),
        size = Size(32f, 6.5f)
    )
    // Lid seam
    drawLine(Color(0xFF4F5464).copy(alpha = 0.45f), Offset(10f, 30.5f), Offset(54f, 30.5f), strokeWidth = 1.3f)
    // Status LED
    drawCircle(Color(0xFF34D399), radius = 1.9f, center = Offset(32f, 37.5f))
}

/** Classic sculpted white EarPods with subtle cord */
private fun DrawScope.drawStudioEarPods(isLight: Boolean) {
    drawGroundShadow(cy = 57f, rx = 18f, ry = 3.5f, alpha = if (isLight) 0.16f else 0.45f)
    for (i in 0..1) {
        val x = if (i == 0) 22f else 42f
        rotate(if (i == 0) 11f else -11f, Offset(x, 28f)) {
            drawLine(
                Color(0xFFB5B8C4),
                Offset(x, 42f),
                Offset(x, 56f),
                strokeWidth = 2.0f,
                cap = StrokeCap.Round
            )
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.White, Color(0xFFC5C9D6)),
                    startX = x - 3f,
                    endX = x + 3f
                ),
                topLeft = Offset(x - 2.6f, 22f),
                size = Size(5.2f, 22f),
                cornerRadius = CornerRadius(2.6f, 2.6f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFFE4E7F0), Color(0xFFB6BAC8)),
                    center = Offset(x - 1.5f, 16.5f),
                    radius = 8.5f
                ),
                radius = 7.4f,
                center = Offset(x, 19f)
            )
            drawRoundRect(
                color = Color(0xFF393D47),
                topLeft = Offset(x - 3.6f, 17.5f),
                size = Size(6.5f, 2.4f),
                cornerRadius = CornerRadius(1.2f, 1.2f)
            )
        }
    }
}

/** Precision metallic USB-C Hi-Fi DAC connector */
private fun DrawScope.drawStudioUsbC(isLight: Boolean) {
    drawGroundShadow(cy = 57f, rx = 14f, ry = 3.2f, alpha = if (isLight) 0.16f else 0.45f)
    // Metallic plug tip
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF9EA3B2), Color(0xFFECEFF7), Color(0xFF838898)),
            startX = 23f,
            endX = 41f
        ),
        topLeft = Offset(23.5f, 9f),
        size = Size(17f, 14f),
        cornerRadius = CornerRadius(3.5f, 3.5f)
    )
    // Dark machined aluminum housing
    drawRoundRect(
        brush = Brush.horizontalGradient(
            colors = listOf(Color(0xFF4A4E5C), Color(0xFF707587), Color(0xFF2C2F3A)),
            startX = 20f,
            endX = 44f
        ),
        topLeft = Offset(20f, 21f),
        size = Size(24f, 22f),
        cornerRadius = CornerRadius(6.5f, 6.5f)
    )
    // Strain relief & cable
    drawRoundRect(
        color = Color(0xFF373A46),
        topLeft = Offset(27.5f, 42f),
        size = Size(9f, 5.5f),
        cornerRadius = CornerRadius(2.5f, 2.5f)
    )
    drawLine(Color(0xFF9AA0B0), Offset(32f, 47f), Offset(32f, 56f), strokeWidth = 3.4f, cap = StrokeCap.Round)
}

/** Ergonomic metallic neckband headset */
private fun DrawScope.drawStudioNeckband(isLight: Boolean) {
    drawGroundShadow(cy = 57f, rx = 19f, ry = 3.5f, alpha = if (isLight) 0.18f else 0.48f)
    drawArc(
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF777C8E), Color(0xFF3E414E), Color(0xFF262832)),
            start = Offset(12f, 10f),
            end = Offset(52f, 44f)
        ),
        startAngle = 152f,
        sweepAngle = 236f,
        useCenter = false,
        topLeft = Offset(12f, 10f),
        size = Size(40f, 34f),
        style = Stroke(4.8f, cap = StrokeCap.Round)
    )
    drawLine(Color(0xFF7E8394), Offset(16f, 38f), Offset(17f, 46f), strokeWidth = 2.1f, cap = StrokeCap.Round)
    drawLine(Color(0xFF7E8394), Offset(48f, 38f), Offset(47f, 46f), strokeWidth = 2.1f, cap = StrokeCap.Round)
    for (cx in listOf(17f, 47f)) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFD6DAE6), Color(0xFF5D6170), Color(0xFF282A33)),
                center = Offset(cx - 1.5f, 47.5f),
                radius = 6f
            ),
            radius = 5.4f,
            center = Offset(cx, 49.5f)
        )
    }
}

/**
 * Displays a user-imported headphone photo (clean rounded framing) or floats the 3D studio-lit
 * procedural hardware render directly in space without heavy boxy borders when [framed] is false.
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
            DeviceIcon(iconKey = iconKey, modifier = Modifier.fillMaxSize().padding(size * 0.11f))
        }
    } else {
        Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
            DeviceIcon(iconKey = iconKey, modifier = Modifier.fillMaxSize())
        }
    }
}
