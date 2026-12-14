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
import androidx.compose.ui.graphics.StrokeCap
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
        DeviceIconKey.AIRPODS_PRO -> "入耳柄"
        DeviceIconKey.OVER_EAR -> "头戴式"
        DeviceIconKey.EARPODS -> "平头有线"
        DeviceIconKey.USB_C -> "USB-C"
        DeviceIconKey.OPEN_EAR_CLIP -> "耳夹式"
        DeviceIconKey.NECKBAND -> "颈挂式"
    }

@Composable
fun DeviceIcon(
    iconKey: DeviceIconKey,
    modifier: Modifier = Modifier,
    tint: Color? = null
) {
    val c = LocalEarStatsColors.current
    val primary = tint ?: c.wearAccent
    val detail = c.cardSurface
    Canvas(modifier.size(64.dp)) {
        val s = size.minDimension / 64f
        translate(center.x - 32 * s, center.y - 32 * s) {
            scale(s, s, Offset.Zero) {
                fun block(x: Float, y: Float, w: Float, h: Float, r: Float, color: Color = primary) =
                    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(r, r))

                fun line(
                    x: Float,
                    y: Float,
                    u: Float,
                    v: Float,
                    color: Color = detail,
                    width: Float = 1.6f
                ) = drawLine(color, Offset(x, y), Offset(u, v), width, StrokeCap.Round)

                when (iconKey) {
                    DeviceIconKey.BUDS_CASE -> {
                        block(7f, 16f, 50f, 35f, 13f)
                        line(8f, 29f, 56f, 29f, detail, 1.8f)
                        drawCircle(detail, 1.8f, Offset(32f, 37f))
                    }
                    DeviceIconKey.OVER_EAR -> {
                        drawArc(
                            primary,
                            180f,
                            180f,
                            false,
                            Offset(11f, 8f),
                            Size(42f, 46f),
                            style = Stroke(4.2f, cap = StrokeCap.Round)
                        )
                        block(9f, 29f, 12f, 23f, 5.5f)
                        block(43f, 29f, 12f, 23f, 5.5f)
                        line(17f, 33f, 17f, 47f)
                        line(47f, 33f, 47f, 47f)
                    }
                    DeviceIconKey.USB_C -> {
                        block(23f, 9f, 18f, 15f, 3f)
                        block(20f, 21f, 24f, 24f, 6f)
                        line(32f, 44f, 32f, 59f, primary, 4f)
                        line(26f, 14f, 38f, 14f)
                        line(24f, 24f, 40f, 24f)
                    }
                    DeviceIconKey.AIRPODS_PRO, DeviceIconKey.EARPODS -> {
                        for (i in 0..1) {
                            val x = if (i == 0) 20f else 44f
                            val pro = iconKey == DeviceIconKey.AIRPODS_PRO
                            rotate(if (i == 0) 12f else -12f, Offset(x, 30f)) {
                                block(x - 3f, 23f, 6f, if (pro) 21f else 25f, 3f)
                                block(x - 8f, 14f, 16f, 16f, 7f)
                                block(x - 5f, 17f, 8f, 3f, 1.5f, detail)
                                if (pro) block(if (i == 0) x + 4 else x - 12, 21f, 8f, 7f, 3f)
                                else line(x, 47f, x, 59f, primary, 1.7f)
                            }
                        }
                    }
                    DeviceIconKey.OPEN_EAR_CLIP -> {
                        // Sculpted C-bridge open-ear clip buds (FreeClip / LinkBuds Clip style)
                        for (i in 0..1) {
                            val isLeft = i == 0
                            val cx = if (isLeft) 21f else 43f
                            // C-bridge arch
                            drawArc(
                                color = primary,
                                startAngle = if (isLeft) 115f else -65f,
                                sweepAngle = 130f,
                                useCenter = false,
                                topLeft = Offset(cx - 11f, 16f),
                                size = Size(22f, 30f),
                                style = Stroke(3.6f, cap = StrokeCap.Round)
                            )
                            // Acoustic sphere
                            drawCircle(primary, 7.2f, Offset(if (isLeft) cx + 3.5f else cx - 3.5f, 22f))
                            drawCircle(detail.copy(alpha = 0.72f), 2.1f, Offset(if (isLeft) cx + 4.8f else cx - 4.8f, 21.5f))
                            // Comfort bean
                            block(if (isLeft) cx - 2.5f else cx - 8.5f, 36f, 11f, 14f, 5.5f)
                        }
                    }
                    DeviceIconKey.NECKBAND -> {
                        // Ergonomic neckband collar + dual dangling buds
                        drawArc(
                            color = primary,
                            startAngle = 155f,
                            sweepAngle = 230f,
                            useCenter = false,
                            topLeft = Offset(12f, 10f),
                            size = Size(40f, 34f),
                            style = Stroke(4.2f, cap = StrokeCap.Round)
                        )
                        line(15f, 37f, 15f, 47f, primary, 2.4f)
                        line(49f, 37f, 49f, 47f, primary, 2.4f)
                        drawCircle(primary, 5.5f, Offset(15f, 50f))
                        drawCircle(primary, 5.5f, Offset(49f, 50f))
                        drawCircle(detail, 1.8f, Offset(15f, 50f))
                        drawCircle(detail, 1.8f, Offset(49f, 50f))
                    }
                }
            }
        }
    }
}

/**
 * Displays a user-imported headphone product photo if present, otherwise renders a refined
 * glowing glass container with the crisp vector DeviceIcon.
 */
@Composable
fun DeviceVisual(
    iconKey: DeviceIconKey,
    photoPath: String?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    cornerRadius: Dp = 18.dp,
    framed: Boolean = true
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val bitmap = rememberDevicePhotoBitmap(photoPath)
    val shape = RoundedCornerShape(cornerRadius)

    val containerBg = Brush.radialGradient(
        colors = listOf(
            accentColor.copy(alpha = if (isLight) 0.16f else 0.24f),
            if (isLight) Color.Black.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.04f)
        )
    )
    val borderBrush = Brush.linearGradient(
        colors = listOf(
            accentColor.copy(alpha = if (isLight) 0.34f else 0.44f),
            if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.08f)
        )
    )

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (framed) {
                    Modifier
                        .clip(shape)
                        .background(containerBg)
                        .border(0.9.dp, borderBrush, shape)
                } else {
                    Modifier.clip(shape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = iconKey.displayLabel,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            DeviceIcon(
                iconKey = iconKey,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (framed) size * 0.17f else 0.dp),
                tint = if (isLight) colors.textPrimary else Color(0xFFF3F3F7)
            )
        }
    }
}
