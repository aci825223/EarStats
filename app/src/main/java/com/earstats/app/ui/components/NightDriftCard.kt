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
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.features.NightDriftCandidate
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dockTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

/**
 * Soft moonlight-tinted Liquid Glass receipt card for TodayScreen:
 * asks the listener to confirm docking the night's session at the last active media moment.
 */
@Composable
fun NightDriftCard(
    candidate: NightDriftCandidate,
    onConfirmDock: (NightDriftCandidate) -> Unit,
    onDismissAwake: (NightDriftCandidate) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val moonTint = if (isLight) Color(0xFF5B67D8) else Color(0xFF93A8FF)
    val timeLabel = remember(candidate.dockedAtMs) {
        dockTimeFormatter.format(Instant.ofEpochMilli(candidate.dockedAtMs).atZone(ZoneId.systemDefault()))
    }

    MatteCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        ambientGlow = moonTint,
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
                    .background(moonTint.copy(alpha = 0.16f))
                    .border(0.8.dp, moonTint.copy(alpha = 0.34f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DarkMode,
                    contentDescription = null,
                    tint = moonTint,
                    modifier = Modifier.size(15.dp)
                )
            }
            LiquidGlassBadge(text = "夜航靠岸", accentColor = moonTint)
            Spacer(Modifier.weight(1f))
            Text(
                text = "昨夜佩戴 · $timeLabel 靠岸",
                color = colors.textSecondary,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "昨晚是不是听着听着睡着了？",
            color = colors.textPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )

        Spacer(Modifier.height(5.dp))

        val detail = if (candidate.trackCount > 0) {
            "夜里听了 ${candidate.trackCount} 首歌后，${candidate.deviceName} 在 $timeLabel 安静了下来。把之后的夜色从佩戴时长里轻轻放下吧。"
        } else {
            "${candidate.deviceName} 在 $timeLabel 安静了下来。把之后的夜色从佩戴时长里轻轻放下吧。"
        }
        Text(
            text = detail,
            color = colors.textSecondary,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        )

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassPillButton(
                text = "按 $timeLabel 收尾",
                onClick = { onConfirmDock(candidate) },
                accent = true,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassPillButton(
                text = "我其实醒着",
                onClick = { onDismissAwake(candidate) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
