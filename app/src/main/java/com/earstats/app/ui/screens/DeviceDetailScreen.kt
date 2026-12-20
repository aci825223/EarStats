package com.earstats.app.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AvTimer
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timelapse
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.DevicePeriodDetailStats
import com.earstats.app.data.DeviceType
import com.earstats.app.data.MetricMode
import com.earstats.app.data.StatsPeriod
import com.earstats.app.ui.components.AccentProgressBar
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.CircularRevealShape
import com.earstats.app.ui.components.DeviceAccentPalette
import com.earstats.app.ui.components.DeviceDualCurveChart
import com.earstats.app.ui.components.DeviceIcon
import com.earstats.app.ui.components.DevicePhotoStore
import com.earstats.app.ui.components.DeviceVisual
import com.earstats.app.ui.components.DurationText
import com.earstats.app.ui.components.GooeyMenuAlignment
import com.earstats.app.ui.components.GooeyMenuItem
import com.earstats.app.ui.components.GooeyPopupTriggerAnchor
import com.earstats.app.ui.components.LiquidGlassBadge
import com.earstats.app.ui.components.LiquidGlassChip
import com.earstats.app.ui.components.LiquidGlassMiniIconButton
import com.earstats.app.ui.components.HeadphonePassportCard
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.components.ObsidianSegmentedControl
import com.earstats.app.ui.components.PolarHourClockChart
import com.earstats.app.ui.components.WeekdayBubbleTrack
import com.earstats.app.ui.components.displayLabel
import com.earstats.app.ui.components.formatCompactDuration
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * EarStats 2.0 Editorial Device Detail Screen:
 * Pure OLED canvas, whisper-clean top bar (< · 佩戴/听歌 · ...), glowing hardware hero card,
 * crisp pure-white sliding pill period switcher (100% unlocked), borderless luminous dual-curve chart,
 * 2x2 sculptural metric tiles, polar clock + weekday bubble constellation, plus EarStats practical exclusives.
 */
@Composable
fun DeviceDetailScreen(
    stats: DevicePeriodDetailStats?,
    onBack: () -> Unit,
    onPeriodChange: (StatsPeriod) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onMetricModeChange: (MetricMode) -> Unit,
    onShareDevice: (String) -> Unit,
    onUpdateDeviceProfile: (
        deviceId: String,
        customName: String?,
        iconKey: DeviceIconKey,
        deviceType: DeviceType,
        accentColorHex: String?,
        customPhotoPath: String?,
        onResult: (Boolean) -> Unit
    ) -> Unit,
    onUpdateDeviceAccentColor: (
        deviceId: String,
        accentColorHex: String?,
        onResult: (Boolean) -> Unit
    ) -> Unit = { _, _, onResult -> onResult(false) },
    menuTriggerEnabled: Boolean = true,
    modifier: Modifier = Modifier,
    animationSpeed: Float = 0.75f
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val context = LocalContext.current
    val d = stats?.device
    val accentColor = remember(d?.deviceId, d?.accentColorHex, isLight) {
        if (d != null) DeviceAccentPalette.resolve(d.deviceId, d.accentColorHex, isLight)
        else c.musicAccent
    }

    var editing by rememberSaveable(d?.deviceId) { mutableStateOf(false) }
    var menuButtonBounds by remember { mutableStateOf<Rect?>(null) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    val editProgress = remember { Animatable(0f) }

    val speed = animationSpeed.coerceIn(0.4f, 1.5f)
    LaunchedEffect(editing) {
        editProgress.animateTo(
            targetValue = if (editing) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = (if (editing) 190f else 220f) * speed * speed
            )
        )
    }

    val ep = editProgress.value.coerceIn(0f, 1f)
    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }
    val chartResetKey = remember(d?.deviceId, stats?.period, stats?.periodOffset, stats?.metricMode) {
        listOf(d?.deviceId, stats?.period, stats?.periodOffset, stats?.metricMode)
    }
    var selectedClockHour by remember(chartResetKey) { mutableIntStateOf(-1) }

    Box(Modifier.fillMaxSize().onSizeChanged { containerSize = it }) {
        Column(
            modifier
                .fillMaxSize()
                .then(if (ep > 0.01f) Modifier.blur((ep * 14f).dp) else Modifier)
                .padding(horizontal = 18.dp)
        ) {
            // Minimalist Floating Top Bar matching the video (< · 佩戴/听歌 · ...)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack,
                    recordSource = false
                )
                Spacer(Modifier.weight(1f))
                if (stats != null) {
                    CompactMetricToggle(
                        mode = stats.metricMode,
                        accentColor = accentColor,
                        onSelect = onMetricModeChange
                    )
                }
                Spacer(Modifier.weight(1f))
                if (d != null) {
                    GooeyPopupTriggerAnchor(
                        triggerId = "device_detail_more",
                        modifier = Modifier.onGloballyPositioned { menuButtonBounds = it.boundsInRoot() }
                    ) { openMenu, _ ->
                        CircularIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "更多操作",
                            enabled = menuTriggerEnabled,
                            onClick = {
                                val currentMode = stats.metricMode
                                val targetDeviceId = d.deviceId
                                val colorSubmenu = buildList {
                                    add(
                                        GooeyMenuItem(
                                            id = "accent_auto",
                                            label = "自动配色",
                                            selected = d.accentColorHex.isNullOrBlank(),
                                            onClick = {
                                                onUpdateDeviceAccentColor(targetDeviceId, null) { ok ->
                                                    if (!ok) Toast.makeText(context, "未能更新配色，请重试", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        )
                                    )
                                    DeviceAccentPalette.presets.forEach { preset ->
                                        val swatch = if (isLight) preset.lightColor else preset.darkColor
                                        add(
                                            GooeyMenuItem(
                                                id = "accent_${preset.hex}",
                                                label = preset.name,
                                                accentDot = swatch,
                                                selected = d.accentColorHex.equals(preset.hex, ignoreCase = true),
                                                onClick = {
                                                    onUpdateDeviceAccentColor(targetDeviceId, preset.hex) { ok ->
                                                        if (!ok) Toast.makeText(context, "未能更新配色，请重试", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            )
                                        )
                                    }
                                }
                                val menuItems = listOf(
                                    GooeyMenuItem(
                                        id = "edit_profile",
                                        label = "自定义档案",
                                        subtitle = "名称 / 实拍图 / 硬件样式",
                                        icon = Icons.Rounded.Edit,
                                        runImmediately = false,
                                        onClick = { editing = true }
                                    ),
                                    GooeyMenuItem(
                                        id = "accent_submenu",
                                        label = "专属配色",
                                        icon = Icons.Rounded.Palette,
                                        submenuTitle = "专属配色",
                                        submenuItems = colorSubmenu
                                    ),
                                    GooeyMenuItem(
                                        id = "detail_metric_submenu",
                                        label = "统计维度",
                                        subtitle = if (currentMode == MetricMode.WEAR) "当前：佩戴时长" else "当前：听歌时长",
                                        icon = Icons.Rounded.Headphones,
                                        submenuTitle = "统计维度",
                                        submenuItems = listOf(
                                            GooeyMenuItem(
                                                id = "detail_wear",
                                                label = "佩戴时长",
                                                icon = Icons.Rounded.Headphones,
                                                selected = currentMode == MetricMode.WEAR,
                                                onClick = { onMetricModeChange(MetricMode.WEAR) }
                                            ),
                                            GooeyMenuItem(
                                                id = "detail_music",
                                                label = "听歌时长",
                                                icon = Icons.Rounded.MusicNote,
                                                selected = currentMode == MetricMode.MUSIC,
                                                onClick = { onMetricModeChange(MetricMode.MUSIC) }
                                            )
                                        )
                                    ),
                                    GooeyMenuItem(
                                        id = "share_device",
                                        label = "分享设备聆听报告",
                                        icon = Icons.Outlined.Share,
                                        onClick = { onShareDevice(targetDeviceId) }
                                    )
                                )
                                openMenu(
                                    menuItems,
                                    Icons.Rounded.MoreVert,
                                    c.textPrimary,
                                    null,
                                    GooeyMenuAlignment.End
                                )
                            },
                            recordSource = false
                        )
                    }
                }
            }

            if (stats == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无设备记录", color = c.textSecondary)
                }
                return@Column
            }

            val isWear = stats.metricMode == MetricMode.WEAR
            val lifetimePrimary = if (isWear) stats.lifetimeWearMs else stats.lifetimeMusicMs
            val lifetimeSecondary = if (isWear) stats.lifetimeMusicMs else stats.lifetimeWearMs
            val lifetimeShare = if (isWear) stats.shareOfAllWearPercent else stats.shareOfAllMusicPercent

            LazyColumn(
                contentPadding = PaddingValues(top = 4.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Aurora Hero Hardware Card + Span Line
                item(key = "hero") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        DeviceHeroSummaryCard(
                            stats = stats,
                            lifetimePrimaryMs = lifetimePrimary,
                            lifetimeSecondaryMs = lifetimeSecondary,
                            lifetimeSharePercent = lifetimeShare,
                            accentColor = accentColor,
                            onEditClick = { editing = true }
                        )
                        if (stats.spanDays > 0 && stats.firstUsedDateLabel.isNotBlank()) {
                            Text(
                                text = "${stats.firstUsedDateLabel} – ${stats.lastUsedDateLabel} · 共 ${stats.spanDays} 天",
                                color = c.textSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            )
                        }
                    }
                }

                // 2. High-Contrast White-Pill Period Switcher (周 / 月 / 年 / 总计) + Date Stepper
                item(key = "period_controls") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ObsidianSegmentedControl(
                            options = listOf("周", "月", "年", "总计"),
                            selectedIndex = stats.period.ordinal,
                            onSelect = { onPeriodChange(StatsPeriod.entries[it]) }
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LiquidGlassMiniIconButton(
                                icon = Icons.Outlined.ChevronLeft,
                                contentDescription = "上一周期",
                                onClick = { onShiftPeriod(-1) },
                                enabled = stats.period != StatsPeriod.ALL
                            )
                            Text(
                                text = stats.periodLabel,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textPrimary
                            )
                            LiquidGlassMiniIconButton(
                                icon = Icons.Outlined.ChevronRight,
                                contentDescription = "下一周期",
                                onClick = { onShiftPeriod(1) },
                                enabled = stats.period != StatsPeriod.ALL && stats.periodOffset < 0
                            )
                        }
                    }
                }

                // 3. Borderless Cinema Dual-Curve Trend Section ("使用时长" — directly on OLED canvas!)
                item(key = "trend_chart") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 2.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isWear) "使用时长" else "听歌时长",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.textSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            stats.deltaVsPreviousMs?.let { delta ->
                                val positive = delta >= 0L
                                val badgeColor = if (positive) accentColor else c.textSecondary
                                val pctPart = stats.deltaPercent?.let {
                                    " (${if (it >= 0) "+" else ""}$it%)"
                                }.orEmpty()
                                Box(
                                    Modifier
                                        .clip(CircleShape)
                                        .background(badgeColor.copy(alpha = if (isLight) 0.12f else 0.18f))
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "较上期 ${if (positive) "+" else "−"}${formatCompactDuration(abs(delta))}$pctPart",
                                        color = badgeColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        DurationText(
                            durationMs = stats.periodDurationMs,
                            numberSize = 32.sp,
                            unitSize = 14.sp,
                            color = c.textPrimary,
                            mutedUnitColor = c.textSecondary
                        )
                        Spacer(Modifier.height(14.dp))
                        DeviceDualCurveChart(
                            points = stats.trendPoints,
                            previousPoints = stats.previousTrendPoints,
                            accentColor = accentColor,
                            selectionResetKey = chartResetKey
                        )
                    }
                }

                // 4. 2x2 Sculptural Core Metric Tiles
                item(key = "core_metrics_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PeriodMetricTile(
                                icon = Icons.Rounded.Schedule,
                                label = if (isWear) "使用时长" else "听歌时长",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                DurationText(stats.periodDurationMs, numberSize = 24.sp, unitSize = 12.sp)
                            }
                            PeriodMetricTile(
                                icon = Icons.Rounded.Headphones,
                                label = "使用次数",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                MetricValueUnit("${stats.sessionCount}", "次")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PeriodMetricTile(
                                icon = Icons.Rounded.GraphicEq,
                                label = "平均音量",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (stats.validVolumeMs > 0L && stats.avgVolumeDb > 0f) {
                                    MetricValueUnit("${stats.avgVolumeDb.roundToInt()}", "dBA")
                                } else {
                                    MetricValueUnit("—", "dBA")
                                }
                            }
                            PeriodMetricTile(
                                icon = Icons.Rounded.AvTimer,
                                label = "平均时长",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                CompactDurationDisplay(stats.avgSessionMs)
                            }
                        }
                    }
                }

                // 5. Usage Time Distribution Card ("使用时段" — Polar Clock + Bars + Weekday Bubbles)
                item(key = "usage_time_dist") {
                    MatteCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, contentPadding = 18.dp) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "使用时段",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (selectedClockHour >= 0) "点击重置" else "轻点表盘查看",
                                color = c.textTertiary,
                                fontSize = 11.sp,
                                modifier = Modifier.clickable(enabled = selectedClockHour >= 0) {
                                    selectedClockHour = -1
                                }
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            PolarHourClockChart(
                                buckets = stats.hourlyBuckets,
                                peakHour = stats.peakHour,
                                accentColor = accentColor,
                                selectedHour = selectedClockHour,
                                onSelectHour = { selectedClockHour = it },
                                size = 148.dp
                            )
                            Column(
                                Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val focusedHour = selectedClockHour.takeIf { it >= 0 }
                                val focusedBucket = focusedHour?.let { h -> stats.hourlyBuckets.find { it.hour == h } }
                                Column {
                                    Text(
                                        text = if (focusedHour != null) "已选时段" else "这个时段使用最多",
                                        color = c.textSecondary,
                                        fontSize = 11.sp
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = when {
                                            focusedHour != null -> "%02d:00-%02d:00".format(
                                                focusedHour,
                                                (focusedHour + 1) % 24
                                            )
                                            stats.peakHourRangeLabel.isNotBlank() -> stats.peakHourRangeLabel
                                            else -> "—"
                                        },
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary
                                    )
                                    if (focusedBucket != null) {
                                        Text(
                                            text = "累计 ${formatCompactDuration(focusedBucket.durationMs)}",
                                            color = accentColor,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }

                                stats.peakTimeOfDay?.let { tod ->
                                    ShareProgressRow(tod.label, tod.sharePercent, accentColor)
                                }
                                if (stats.peakWeekdayLabel.isNotBlank()) {
                                    ShareProgressRow(stats.peakWeekdayLabel, stats.peakWeekdaySharePercent, accentColor)
                                }
                            }
                        }

                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(color = c.borderHairline.copy(alpha = 0.65f))
                        Spacer(Modifier.height(10.dp))

                        WeekdayBubbleTrack(
                            buckets = stats.weekdayBuckets,
                            accentColor = accentColor,
                            selectionResetKey = chartResetKey
                        )
                    }
                }

                // 5.5 Collectible Headphone Passport & Milestone Stamps
                item(key = "headphone_passport") {
                    HeadphonePassportCard(
                        stats = stats,
                        accentColor = accentColor
                    )
                }

                // 6. 2x2 Records & Streaks Tiles
                item(key = "records_grid") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PeriodMetricTile(
                                icon = Icons.Rounded.Timelapse,
                                label = "最长一次",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                CompactDurationDisplay(stats.longestSessionMs)
                            }
                            PeriodMetricTile(
                                icon = Icons.Rounded.Today,
                                label = "最多一天",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                CompactDurationDisplay(stats.longestDayMs)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PeriodMetricTile(
                                icon = Icons.Rounded.LocalFireDepartment,
                                label = "连续最长",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                MetricValueUnit("${stats.longestStreakDays}", "天")
                            }
                            PeriodMetricTile(
                                icon = Icons.Rounded.CalendarMonth,
                                label = "使用天数",
                                accentColor = accentColor,
                                modifier = Modifier.weight(1f)
                            ) {
                                MetricValueUnit("${stats.activeDaysCount}", "天")
                            }
                        }
                    }
                }

                // 7. Volume Safety Reference (Honest system-volume estimation)
                item(key = "hearing_safety") {
                    HearingHealthCard(stats = stats)
                }

                // 8. Device Music DNA (Top Tracks & Top Apps)
                if (stats.topTracks.isNotEmpty() || stats.topApps.isNotEmpty()) {
                    item(key = "music_dna") {
                        MatteCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, contentPadding = 18.dp) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Rounded.MusicNote, null, tint = accentColor, modifier = Modifier.size(18.dp))
                                Text("这副耳机的音乐偏好", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            if (stats.topTracks.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                stats.topTracks.take(5).forEachIndexed { idx, track ->
                                    if (idx > 0) Spacer(Modifier.height(8.dp))
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (idx == 0) accentColor.copy(alpha = 0.22f)
                                                    else c.innerSurface
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                "${idx + 1}",
                                                color = if (idx == 0) accentColor else c.textSecondary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        TrackInfo(
                                            title = track.title,
                                            subtitle = trackMetadata(track.artist, track.appLabel),
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            "${track.playCount}次 · ${formatCompactDuration(track.totalDurationMs)}",
                                            color = c.textSecondary,
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                            if (stats.topApps.isNotEmpty()) {
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = c.borderHairline.copy(alpha = 0.6f))
                                Spacer(Modifier.height(10.dp))
                                Text("常用音源 App", color = c.textSecondary, fontSize = 12.sp)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    stats.topApps.forEach { app ->
                                        Box(
                                            Modifier
                                                .clip(CircleShape)
                                                .background(accentColor.copy(alpha = if (isLight) 0.11f else 0.16f))
                                                .border(0.75.dp, accentColor.copy(alpha = 0.30f), CircleShape)
                                                .padding(horizontal = 11.dp, vertical = 5.dp)
                                        ) {
                                            Text(
                                                "${app.appLabel} · ${app.sharePercent}%",
                                                color = c.textPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. Recent Sessions
                if (stats.recentSessions.isNotEmpty()) {
                    item(key = "recent_header") {
                        Text(
                            "本期使用记录",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                        )
                    }
                    items(stats.recentSessions.take(15), key = { it.id }) { s ->
                        MatteCard(Modifier.fillMaxWidth(), cornerRadius = 18.dp, contentPadding = 14.dp) {
                            Row(
                                Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(dates.format(Date(s.startTime)), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        buildString {
                                            append("佩戴 ${formatCompactDuration(s.wearMs)}")
                                            append(" · 听歌 ${formatCompactDuration(s.musicMs)}")
                                            if (s.avgDb > 0f) append(" · ${s.avgDb.roundToInt()} dBA")
                                        },
                                        color = c.textSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                                s.appLabel?.takeIf { it.isNotBlank() }?.let { app ->
                                    DeviceBadge(app)
                                }
                            }
                        }
                    }
                }
            }
        }

        if ((editing || ep > 0.005f) && d != null) {
            DeviceProfileEditOverlay(
                device = d,
                isEditing = editing,
                progress = ep,
                editButtonBounds = menuButtonBounds,
                containerSize = containerSize,
                onDismiss = { editing = false },
                onSave = { name, icon, type, colorHex, photoPath, onResult ->
                    onUpdateDeviceProfile(d.deviceId, name, icon, type, colorHex, photoPath, onResult)
                }
            )
        }
    }
}

@Composable
private fun CompactMetricToggle(
    mode: MetricMode,
    accentColor: Color,
    onSelect: (MetricMode) -> Unit
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val backdrop = LocalGlassBackdrop.current
    val capsule = remember { Capsule() }
    val trackGlass = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { capsule },
            effects = {
                vibrancy()
                blur(5.dp.toPx())
                lens(
                    refractionHeight = 6.dp.toPx(),
                    refractionAmount = 10.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = false
                )
            },
            highlight = { Highlight.Default.copy(alpha = if (isLight) 0.55f else 0.30f) },
            shadow = { Shadow(radius = 6.dp, color = Color.Black.copy(alpha = if (isLight) 0.06f else 0.28f)) },
            onDrawSurface = {
                drawRect(if (isLight) Color.White.copy(alpha = 0.66f) else Color(0xFF181920).copy(alpha = 0.68f))
            }
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(if (isLight) Color.Black.copy(alpha = 0.055f) else Color(0xFF14141B))
    }

    Row(
        Modifier
            .then(trackGlass)
            .border(
                0.85.dp,
                Brush.verticalGradient(
                    listOf(
                        if (isLight) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.22f),
                        if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f)
                    )
                ),
                CircleShape
            )
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        listOf(MetricMode.WEAR to "佩戴", MetricMode.MUSIC to "听歌").forEach { (m, label) ->
            val selected = mode == m
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (selected) accentColor.copy(alpha = if (isLight) 0.20f else 0.32f) else Color.Transparent)
                    .then(
                        if (selected) Modifier.border(0.75.dp, accentColor.copy(alpha = 0.55f), CircleShape)
                        else Modifier
                    )
                    .clickable { onSelect(m) }
                    .padding(horizontal = 13.dp, vertical = 6.dp)
            ) {
                Text(
                    label,
                    color = if (selected) c.textPrimary else c.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun DeviceHeroSummaryCard(
    stats: DevicePeriodDetailStats,
    lifetimePrimaryMs: Long,
    lifetimeSecondaryMs: Long,
    lifetimeSharePercent: Float,
    accentColor: Color,
    onEditClick: () -> Unit
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val backdrop = LocalGlassBackdrop.current
    val shape = RoundedCornerShape(26.dp)
    val baseBg = if (isLight) Color.White.copy(alpha = 0.76f) else Color(0xFF17181F).copy(alpha = 0.64f)

    val heroGlassMod = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(4.5.dp.toPx())
                lens(
                    refractionHeight = 12.dp.toPx(),
                    refractionAmount = 16.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = false
                )
            },
            highlight = { Highlight.Default.copy(alpha = if (isLight) 0.60f else 0.40f) },
            shadow = { Shadow(radius = 18.dp, color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.38f)) },
            innerShadow = { InnerShadow(radius = 2.dp, alpha = if (isLight) 0.04f else 0.16f) },
            onDrawSurface = {
                drawRect(baseBg)
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (isLight) 0.28f else 0.085f),
                        0.30f to Color.Transparent
                    )
                )
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.48f to Color.Transparent,
                        1.0f to accentColor.copy(alpha = if (isLight) 0.18f else 0.36f)
                    )
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isLight) 0.22f else 0.44f),
                            accentColor.copy(alpha = if (isLight) 0.05f else 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.94f),
                        radius = size.width * 0.72f
                    ),
                    radius = size.width * 0.72f,
                    center = Offset(size.width * 0.82f, size.height * 0.94f)
                )
            }
        )
    } else {
        Modifier
            .clip(shape)
            .background(if (isLight) Color.White else Color(0xFF0E0E13))
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.50f to Color.Transparent,
                        1.0f to accentColor.copy(alpha = if (isLight) 0.18f else 0.34f)
                    )
                )
            }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .then(heroGlassMod)
            .border(
                0.95.dp,
                Brush.linearGradient(
                    colors = listOf(
                        if (isLight) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.26f),
                        if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.06f),
                        accentColor.copy(alpha = if (isLight) 0.36f else 0.54f)
                    )
                ),
                shape
            )
            .padding(20.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        stats.device.displayName,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                DurationText(
                    durationMs = lifetimePrimaryMs,
                    numberSize = 34.sp,
                    unitSize = 14.sp,
                    color = c.textPrimary,
                    mutedUnitColor = c.textPrimary.copy(alpha = 0.76f)
                )
                Text(
                    formatRecentTimestamp(stats.lastUsedAt),
                    color = c.textSecondary,
                    fontSize = 11.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val secondaryLabel = if (stats.metricMode == MetricMode.WEAR) "听歌" else "佩戴"
                    LiquidGlassBadge("$secondaryLabel ${formatCompactDuration(lifetimeSecondaryMs)}")
                    LiquidGlassBadge(
                        text = "占 ${String.format(Locale.ROOT, "%.1f%%", lifetimeSharePercent)}",
                        accentColor = accentColor
                    )
                }
            }

            // Tapping the floating hardware render opens the custom photo/color profile editor!
            DeviceVisual(
                iconKey = stats.device.iconKey,
                photoPath = stats.device.customPhotoPath,
                accentColor = accentColor,
                size = 86.dp,
                cornerRadius = 22.dp,
                framed = false,
                modifier = Modifier.clickable(onClick = onEditClick)
            )
        }
    }
}

@Composable
private fun PeriodMetricTile(
    icon: ImageVector,
    label: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    valueContent: @Composable () -> Unit
) {
    val c = LocalEarStatsColors.current
    MatteCard(modifier = modifier, cornerRadius = 20.dp, contentPadding = 16.dp) {
        valueContent()
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = accentColor.copy(alpha = 0.85f), modifier = Modifier.size(14.dp))
            Text(label, color = c.textSecondary, fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MetricValueUnit(value: String, unit: String) {
    val c = LocalEarStatsColors.current
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = c.textPrimary, maxLines = 1)
        Text(
            unit,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = c.textSecondary,
            modifier = Modifier.padding(bottom = 3.dp)
        )
    }
}

@Composable
private fun CompactDurationDisplay(ms: Long) {
    val totalMin = (ms.coerceAtLeast(0L)) / 60_000L
    if (totalMin >= 60L) {
        DurationText(ms, numberSize = 24.sp, unitSize = 12.sp)
    } else {
        MetricValueUnit("$totalMin", "min")
    }
}

@Composable
private fun ShareProgressRow(label: String, percent: Int, accentColor: Color) {
    val c = LocalEarStatsColors.current
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = c.textSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("$percent%", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        AccentProgressBar(fraction = (percent / 100f).coerceIn(0f, 1f), accentColor = accentColor, height = 5.dp)
    }
}

@Composable
private fun HearingHealthCard(stats: DevicePeriodDetailStats) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val hasVolume = stats.validVolumeMs > 0L
    val safePct = stats.safeVolumePercent.coerceIn(0f, 100f)
    val (statusLabel, statusColor) = when {
        !hasVolume -> "暂无音量数据" to c.textSecondary
        safePct >= 90f && stats.avgVolumeDb < 78f -> "估算舒适" to c.safeGreen
        safePct >= 75f -> "建议留意" to c.warnAmber
        else -> "估算偏高" to Color(0xFFFB7185)
    }

    MatteCard(Modifier.fillMaxWidth(), cornerRadius = 24.dp, contentPadding = 18.dp) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.HealthAndSafety, null, tint = statusColor, modifier = Modifier.size(18.dp))
            Text("音量安全参考（估算）", fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(statusColor.copy(alpha = if (isLight) 0.14f else 0.20f))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                Text(statusLabel, color = statusColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Spacer(Modifier.height(10.dp))
        if (hasVolume) {
            AccentProgressBar(fraction = safePct / 100f, accentColor = statusColor, height = 6.dp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "低于 85 dB(A) 参考值占 ${String.format(Locale.ROOT, "%.1f%%", safePct)}",
                    color = c.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    "最高会话均值 ${stats.maxVolumeDb.roundToInt()} dBA",
                    color = c.textSecondary,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "低于参考线累计 ${formatCompactDuration(stats.safeVolumeMs)} · 基于系统媒体音量线性估算，仅供参考",
                color = c.textTertiary,
                fontSize = 11.sp
            )
        } else {
            Text("本周期暂无有效媒体音量记录，正常播放音频时将基于系统音量自动估算参考值。", color = c.textSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun DeviceProfileEditOverlay(
    device: com.earstats.app.data.HeadphoneDevice,
    isEditing: Boolean,
    progress: Float,
    editButtonBounds: Rect?,
    containerSize: IntSize,
    onDismiss: () -> Unit,
    onSave: (
        customName: String?,
        iconKey: DeviceIconKey,
        deviceType: DeviceType,
        accentColorHex: String?,
        customPhotoPath: String?,
        onResult: (Boolean) -> Unit
    ) -> Unit
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by rememberSaveable(device.deviceId) { mutableStateOf(device.customName.orEmpty()) }
    var icon by rememberSaveable(device.deviceId) { mutableStateOf(device.iconKey) }
    var type by rememberSaveable(device.deviceId) { mutableStateOf(device.deviceType) }
    var colorHex by rememberSaveable(device.deviceId) { mutableStateOf(device.accentColorHex) }
    var photoPath by rememberSaveable(device.deviceId) { mutableStateOf(device.customPhotoPath) }
    var importedTempPhotos by rememberSaveable(device.deviceId) { mutableStateOf<List<String>>(emptyList()) }
    var isImportingPhoto by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var importSeq by remember { mutableIntStateOf(0) }
    var editorOpen by remember { mutableStateOf(true) }
    editorOpen = isEditing

    fun cleanupUnreferencedTemps(keepPath: String?) {
        importedTempPhotos
            .filter { it != keepPath && it != device.customPhotoPath }
            .forEach { DevicePhotoStore.deletePhotoAsync(it) }
        importedTempPhotos = keepPath?.takeIf { it != device.customPhotoPath }?.let(::listOf).orEmpty()
    }

    fun cancelEdit() {
        importSeq++
        isImportingPhoto = false
        cleanupUnreferencedTemps(keepPath = null)
        onDismiss()
    }

    BackHandler(enabled = isEditing && !isSaving) { cancelEdit() }

    val previewAccent = DeviceAccentPalette.resolve(device.deviceId, colorHex, isLight)

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val seq = ++importSeq
            isImportingPhoto = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    DevicePhotoStore.importFromUri(context, device.deviceId, uri)
                }
                if (seq != importSeq || !editorOpen) {
                    if (saved != null) DevicePhotoStore.deletePhotoAsync(saved)
                    return@launch
                }
                isImportingPhoto = false
                if (saved != null) {
                    importedTempPhotos = (importedTempPhotos + saved).distinct()
                    photoPath = saved
                } else {
                    Toast.makeText(context, "无法读取所选图片", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val rootW = containerSize.width.coerceAtLeast(1).toFloat()
    val rootH = containerSize.height.coerceAtLeast(1).toFloat()
    val center = editButtonBounds?.center ?: Offset(rootW * 0.88f, rootH * 0.08f)
    val maxR = CircularRevealShape.maxRadius(center, rootW, rootH)
    val revealR = lerp(0f, maxR, progress)
    val modalBlurDp = ((1f - progress).pow(1.35f) * 20f).dp

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                if (progress < 0.996f) {
                    shape = CircularRevealShape(center, revealR)
                    clip = true
                }
                transformOrigin = TransformOrigin(
                    (center.x / rootW).coerceIn(0.05f, 0.95f),
                    (center.y / rootH).coerceIn(0.05f, 0.95f)
                )
                val s = lerp(0.92f, 1f, progress)
                scaleX = s
                scaleY = s
                alpha = (progress * 1.4f).coerceIn(0f, 1f)
            }
            .then(if (progress < 0.99f) Modifier.blur(modalBlurDp) else Modifier)
            .background(Color.Black.copy(alpha = 0.52f * progress))
            .clickable(interactionSource = null, indication = null) {
                if (!isSaving) cancelEdit()
            }
            .padding(horizontal = 20.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        MatteCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null) {},
            cornerRadius = 26.dp,
            ambientGlow = previewAccent
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("自定义设备档案", fontSize = 20.sp, fontWeight = FontWeight.Bold)

                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    DeviceVisual(
                        iconKey = icon,
                        photoPath = photoPath,
                        accentColor = previewAccent,
                        size = 76.dp,
                        cornerRadius = 20.dp,
                        framed = false
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LiquidGlassChip(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                selected = true,
                                accentColor = previewAccent,
                                height = 34.dp,
                                horizontalPadding = 12.dp
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, tint = previewAccent, modifier = Modifier.size(15.dp))
                                Text("选择耳机实拍图", color = c.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            if (!photoPath.isNullOrBlank()) {
                                LiquidGlassChip(
                                    onClick = { photoPath = null },
                                    height = 34.dp,
                                    horizontalPadding = 10.dp
                                ) {
                                    Text("清除", color = c.textSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                        Text("支持 PNG 透明底图或相册照片，仅存于本地", color = c.textTertiary, fontSize = 11.sp)
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("自定义名称") },
                    placeholder = { Text(device.originalName) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("专属辉光配色", color = c.textSecondary, fontSize = 13.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val autoSelected = colorHex.isNullOrBlank()
                    LiquidGlassChip(
                        onClick = { colorHex = null },
                        selected = autoSelected,
                        accentColor = previewAccent,
                        height = 34.dp,
                        horizontalPadding = 12.dp
                    ) {
                        Text("自动", fontSize = 12.sp, fontWeight = if (autoSelected) FontWeight.Bold else FontWeight.Normal)
                    }
                    DeviceAccentPalette.presets.forEach { preset ->
                        val selected = colorHex.equals(preset.hex, ignoreCase = true)
                        val swatchColor = if (isLight) preset.lightColor else preset.darkColor
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .then(
                                    if (selected) Modifier.border(2.2.dp, c.textPrimary, CircleShape)
                                    else Modifier.border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                )
                                .clickable { colorHex = preset.hex }
                                .semantics { contentDescription = preset.name },
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Text("硬件立体样式", color = c.textSecondary, fontSize = 13.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeviceIconKey.entries.forEach { k ->
                        val picked = k == icon
                        LiquidGlassChip(
                            onClick = { icon = k },
                            selected = picked,
                            accentColor = previewAccent,
                            height = 36.dp,
                            horizontalPadding = 10.dp
                        ) {
                            DeviceIcon(
                                k,
                                Modifier
                                    .size(24.dp)
                                    .semantics { contentDescription = k.name }
                            )
                            Text(
                                k.displayLabel,
                                fontSize = 11.5.sp,
                                color = if (picked) c.textPrimary else c.textSecondary,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                Text("设备类型", color = c.textSecondary, fontSize = 13.sp)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DeviceType.entries.forEach { t ->
                        val picked = t == type
                        LiquidGlassChip(
                            onClick = { type = t },
                            selected = picked,
                            accentColor = previewAccent,
                            height = 34.dp,
                            horizontalPadding = 12.dp
                        ) {
                            Text(
                                t.caption,
                                fontSize = 12.sp,
                                color = if (picked) c.textPrimary else c.textSecondary,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassPillButton(
                        text = "取消",
                        enabled = !isSaving,
                        onClick = { cancelEdit() },
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassPillButton(
                        text = when {
                            isImportingPhoto -> "导入中…"
                            isSaving -> "保存中…"
                            else -> "保存"
                        },
                        enabled = !isImportingPhoto && !isSaving,
                        onClick = {
                            isSaving = true
                            val finalPhoto = photoPath
                            onSave(name.trim().ifBlank { null }, icon, type, colorHex, finalPhoto) { ok ->
                                isSaving = false
                                if (ok) {
                                    cleanupUnreferencedTemps(keepPath = finalPhoto)
                                    onDismiss()
                                } else {
                                    Toast.makeText(context, "未能保存设备档案，请重试", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        accent = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
