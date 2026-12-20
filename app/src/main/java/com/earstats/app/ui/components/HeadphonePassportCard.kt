package com.earstats.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.DevicePeriodDetailStats
import com.earstats.app.features.HeadphonePassportBuilder
import com.earstats.app.features.PassportStamp
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors

/**
 * Tactile Liquid Glass collectible "Headphone Passport" card for DeviceDetailScreen:
 * poetic companion badge, passport metadata wells, and a 3x2 embossed milestone stamp grid.
 */
@Composable
fun HeadphonePassportCard(
    stats: DevicePeriodDetailStats,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val passport = remember(stats) { HeadphonePassportBuilder.build(stats) }

    MatteCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 24.dp,
        ambientGlow = accentColor,
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = "耳机护照",
                    color = colors.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${passport.deviceName} · 已解锁 ${passport.unlockedCount}/${passport.stamps.size} 枚印章",
                    color = colors.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            LiquidGlassBadge(text = passport.titleBadge, accentColor = accentColor)
        }

        Spacer(Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PassportMetaCell(
                    label = "初见日",
                    value = passport.firstMetDate,
                    modifier = Modifier.weight(1f)
                )
                PassportMetaCell(
                    label = "陪伴天数",
                    value = "${passport.companionDays} 天",
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PassportMetaCell(
                    label = "常出没时段",
                    value = passport.peakTimeLabel,
                    modifier = Modifier.weight(1f)
                )
                PassportMetaCell(
                    label = "最偏爱曲目",
                    value = passport.favoriteTrackLabel ?: "尚无记录",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            passport.stamps.chunked(3).forEach { rowStamps ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowStamps.forEach { stamp ->
                        PassportStampSeal(
                            stamp = stamp,
                            accentColor = accentColor,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(3 - rowStamps.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun PassportMetaCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val shape = remember { RoundedCornerShape(14.dp) }
    Column(
        modifier = modifier
            .clip(shape)
            .background(
                if (isLight) Color(0xFF0E1018).copy(alpha = 0.04f) else Color(0xFF090A0E).copy(alpha = 0.46f)
            )
            .border(
                width = 0.8.dp,
                color = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.07f),
                shape = shape
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            color = colors.textTertiary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = value,
            color = colors.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PassportStampSeal(
    stamp: PassportStamp,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val glowColor = if (isLight) accentColor.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.30f)
    val fillBrush = if (stamp.unlocked) {
        Brush.verticalGradient(
            listOf(
                accentColor.copy(alpha = if (isLight) 0.20f else 0.28f),
                accentColor.copy(alpha = if (isLight) 0.08f else 0.12f)
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                if (isLight) Color.White.copy(alpha = 0.50f) else Color.White.copy(alpha = 0.045f),
                if (isLight) Color.Black.copy(alpha = 0.02f) else Color.Black.copy(alpha = 0.10f)
            )
        )
    }
    val rimColor = if (stamp.unlocked) {
        accentColor.copy(alpha = if (isLight) 0.62f else 0.72f)
    } else {
        if (isLight) Color.Black.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.12f)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .then(
                    if (stamp.unlocked) {
                        Modifier.drawBehind {
                            val radius = size.minDimension * 0.86f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(glowColor, Color.Transparent),
                                    center = center,
                                    radius = radius
                                ),
                                radius = radius,
                                center = center
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .clip(CircleShape)
                .background(fillBrush)
                .border(1.1.dp, rimColor, CircleShape)
                .padding(4.dp)
                .border(0.7.dp, rimColor.copy(alpha = rimColor.alpha * 0.45f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Icon(
                    imageVector = if (stamp.unlocked) Icons.Rounded.Check else Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (stamp.unlocked) accentColor else colors.textTertiary.copy(alpha = 0.72f),
                    modifier = Modifier.size(11.dp)
                )
                Text(
                    text = stamp.title,
                    color = if (stamp.unlocked) colors.textPrimary else colors.textTertiary,
                    fontSize = 11.sp,
                    fontWeight = if (stamp.unlocked) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    textAlign = TextAlign.Center
                )
            }
        }
        Text(
            text = if (stamp.unlocked) "已解锁" else stamp.subtitle,
            color = if (stamp.unlocked) accentColor else colors.textTertiary.copy(alpha = 0.82f),
            fontSize = 10.sp,
            fontWeight = if (stamp.unlocked) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center,
            maxLines = 2,
            lineHeight = 13.sp,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
