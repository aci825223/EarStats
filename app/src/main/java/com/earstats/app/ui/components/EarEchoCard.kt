package com.earstats.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.features.EarEcho
import com.earstats.app.ui.theme.LocalEarStatsColors

/**
 * Translucent poetic floating memory card for TodayScreen, showing one "Ear Echo"
 * from the listening history with a subtle musicAccent/indigo ambient glow.
 */
@Composable
fun EarEchoCard(
    echo: EarEcho,
    onOpenDevice: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val deviceId = echo.deviceId
    val openDevice: (() -> Unit)? = if (deviceId != null && onOpenDevice != null) {
        { onOpenDevice(deviceId) }
    } else {
        null
    }

    MatteCard(
        modifier = modifier.fillMaxWidth(),
        onClick = openDevice,
        cornerRadius = 24.dp,
        ambientGlow = colors.musicAccent,
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(colors.musicAccent.copy(alpha = 0.16f))
                    .border(0.8.dp, colors.musicAccent.copy(alpha = 0.34f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = colors.musicAccent,
                    modifier = Modifier.size(15.dp)
                )
            }
            LiquidGlassBadge(text = echo.badge, accentColor = colors.musicAccent)
            Spacer(Modifier.weight(1f))
            if (openDevice != null) {
                Text(
                    text = "查看设备 ›",
                    color = colors.textTertiary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = echo.headline,
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            lineHeight = 23.sp
        )

        if (echo.detail.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = echo.detail,
                color = colors.textSecondary,
                fontSize = 12.5.sp,
                lineHeight = 18.sp
            )
        }
    }
}
