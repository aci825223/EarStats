package com.earstats.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StatsScreen(
    uiState: MainUiState,
    onMetricModeChange: (MetricMode) -> Unit,
    onPeriodChange: (StatsPeriod) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onOpenDevice: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val wear = uiState.metricMode == MetricMode.WEAR
    val metric = if (wear) "佩戴" else "听歌"
    val accent = if (wear) c.wearAccent else c.musicAccent
    val r = uiState.personalRecords
    val s = uiState.periodStats
    LazyColumn(modifier.fillMaxSize(), contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ScreenHeader(
                title = "趋势",
                trailing = {
                    GooeyPopupTriggerAnchor(triggerId = "stats_more_menu") { openMenu, _ ->
                        CircularIconButton(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "更多趋势选项",
                            onClick = {
                                val menuItems = buildList {
                                    add(
                                        GooeyMenuItem(
                                            id = "stats_metric",
                                            label = "统计维度",
                                            subtitle = if (wear) "当前：佩戴时长" else "当前：听歌时长",
                                            icon = Icons.Rounded.Tune,
                                            submenuTitle = "统计维度",
                                            submenuItems = listOf(
                                                GooeyMenuItem(
                                                    id = "stats_wear",
                                                    label = "佩戴时长",
                                                    icon = Icons.Rounded.Headphones,
                                                    selected = wear,
                                                    onClick = { onMetricModeChange(MetricMode.WEAR) }
                                                ),
                                                GooeyMenuItem(
                                                    id = "stats_music",
                                                    label = "听歌时长",
                                                    icon = Icons.Rounded.MusicNote,
                                                    selected = !wear,
                                                    onClick = { onMetricModeChange(MetricMode.MUSIC) }
                                                )
                                            )
                                        )
                                    )
                                    add(
                                        GooeyMenuItem(
                                            id = "stats_period",
                                            label = "统计周期",
                                            subtitle = when (uiState.period) {
                                                StatsPeriod.WEEK -> "当前：周"
                                                StatsPeriod.MONTH -> "当前：月"
                                                StatsPeriod.YEAR -> "当前：年"
                                                StatsPeriod.ALL -> "当前：总计"
                                            },
                                            icon = Icons.Rounded.CalendarMonth,
                                            submenuTitle = "统计周期",
                                            submenuItems = listOf(
                                                StatsPeriod.WEEK to "周",
                                                StatsPeriod.MONTH to "月",
                                                StatsPeriod.YEAR to "年",
                                                StatsPeriod.ALL to "总计"
                                            ).map { (period, label) ->
                                                GooeyMenuItem(
                                                    id = "stats_p_${period.name}",
                                                    label = label,
                                                    selected = uiState.period == period,
                                                    onClick = { onPeriodChange(period) }
                                                )
                                            }
                                        )
                                    )
                                    if (uiState.period != StatsPeriod.ALL && uiState.periodOffset < 0) {
                                        add(
                                            GooeyMenuItem(
                                                id = "stats_back_today",
                                                label = "回到当前周期",
                                                icon = Icons.Rounded.Today,
                                                onClick = { onShiftPeriod(-uiState.periodOffset) }
                                            )
                                        )
                                    }
                                }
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
            )
        }
        item {
            ObsidianSegmentedControl(
                listOf("佩戴时长", "听歌时长"), uiState.metricMode.ordinal,
                { onMetricModeChange(MetricMode.entries[it]) }
            )
        }
        item { SectionTitle("个人纪录", if (r != null) "全部历史" else "读取中…") }
        if (r != null) {
            item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Record("单日最长", r.longestDayLabel, Icons.Outlined.WbSunny, accent, Modifier.weight(1f).fillMaxHeight()) {
                        DurationText(r.longestDayMs, 24.sp, 11.sp)
                    }
                    Record("单次最长", r.longestSessionRange, Icons.Outlined.Schedule, accent, Modifier.weight(1f).fillMaxHeight()) {
                        DurationText(r.longestSessionMs, 24.sp, 11.sp)
                    }
                }
            }
            item {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Record("最长连续记录", r.longestStreakRange, Icons.Outlined.LocalFireDepartment, accent, Modifier.weight(1f).fillMaxHeight()) {
                        Big("${r.longestStreakDays} 天")
                    }
                    val month = r.longestMonthLabel.split('-')
                    val label = if (month.size == 2) "${month[0]} 年 ${month[1]} 月" else r.longestMonthLabel
                    Record("单月最长", label, Icons.Outlined.CalendarMonth, accent, Modifier.weight(1f).fillMaxHeight()) {
                        DurationText(r.longestMonthMs, 24.sp, 11.sp)
                    }
                }
            }
            item {
                val device = r.mostUsedDevice
                val deviceAccent = device?.let {
                    DeviceAccentPalette.resolve(it.deviceId, it.accentColorHex, c == EarStatsLightColors)
                }
                MatteCard(
                    Modifier.fillMaxWidth(),
                    onClick = device?.let { { onOpenDevice(it.deviceId) } },
                    ambientGlow = deviceAccent,
                    contentPadding = 18.dp
                ) {
                    Note(if (wear) "最常佩戴的耳机" else "最常用来听歌的耳机")
                    Gap()
                    if (device == null || deviceAccent == null) {
                        Note("暂无设备记录")
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            DeviceVisual(device.iconKey, device.customPhotoPath, deviceAccent, size = 64.dp, framed = false)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(device.displayName, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                DurationText(r.mostUsedDeviceMs, 30.sp)
                                Note("累计${metric}时长")
                            }
                        }
                    }
                }
            }
        }
        item { Heading("周期趋势") }
        item {
            ObsidianSegmentedControl(
                listOf("周", "月", "年", "总计"), uiState.period.ordinal,
                { onPeriodChange(StatsPeriod.entries[it]) }
            )
        }
        if (s == null) item { Note("正在读取统计…") } else {
            item { Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassMiniIconButton(
                    icon = Icons.Outlined.ChevronLeft,
                    contentDescription = "上一周期",
                    onClick = { onShiftPeriod(-1) },
                    enabled = s.period != StatsPeriod.ALL
                )
                Text(periodTitle(s), fontWeight = FontWeight.Bold)
                LiquidGlassMiniIconButton(
                    icon = Icons.Outlined.ChevronRight,
                    contentDescription = "下一周期",
                    onClick = { onShiftPeriod(1) },
                    enabled = s.period != StatsPeriod.ALL && uiState.periodOffset < 0
                )
            } }
            item { MatteCard(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.Schedule, null, tint = accent); Heading("累计${metric}时长") }
                Gap(); DurationText(s.totalDurationMs, 42.sp, 17.sp); Note("本周期${metric}时长")
                s.deltaVsPreviousMs?.let { delta -> Gap(); Badge("较上期 ${if (delta >= 0) "+" else "−"}${shortDuration(abs(delta))}") }
                Gap(); InnerWellCard(Modifier.fillMaxWidth()) { MonthlyBarChart(s.barPoints, accent) }; Gap(); Note("轻点柱形查看明细 · 无记录不等于未佩戴")
            } }
            item { Heading("周期概览") }
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MatteCard(Modifier.weight(1f)) { Note("有记录日平均"); DurationText(s.recordedDayAvgMs, 24.sp, 11.sp); Note("基于 ${s.recordedDaysCount} 个有记录日"); Gap(); MiniSparkBars(s.miniDailyBars, accent) }
                MatteCard(Modifier.weight(1f)) { Note("有记录天数"); Big("${s.recordedDaysCount} 天"); Note("截至今天 ${elapsedDays(s)} 天"); Gap(); Box(Modifier.height(32.dp), contentAlignment = Alignment.Center) { DotProgressStrip(s.recordedDaysCount, elapsedDays(s), accent) } }
            } }
            item { DeviceRanking(s.deviceRanks, onOpenDevice) }
            item { TopTracksSection(s.topTracks, s.topArtists, s.totalTrackPlays, accent) }
            item { VolumeSection(s, accent) }
            item { MatteCard(Modifier.fillMaxWidth()) {
                SectionTitle("聆听日历", "${s.totalRecordedDaysAllTime} 天有记录 · 最长连续 ${s.longestStreakAllTime} 天"); Gap()
                ListeningHeatmap(s.heatmapYears, s.heatmapCells, accent); Gap()
                Row(Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Note("少"); for (level in 0..4) { val shape = RoundedCornerShape(3.dp); Spacer(Modifier.size(11.dp).background(c.barTrack, shape).background(accent.copy(alpha = level / 4f), shape)) }; Note("多")
                }
            } }
        }
        uiState.moodSummary?.let { summary -> item { MoodCalendarCurveCard(summary) } }
        if (s != null) {
            item { HoursSection(s, accent) }
        }
    }
}

private fun startDate(s: PeriodStats) = runCatching { LocalDate.parse(s.periodLabel.substringBefore(" – ")) }.getOrNull()
private fun elapsedDays(s: PeriodStats): Int = startDate(s)?.let { (LocalDate.now().toEpochDay() - it.toEpochDay() + 1).coerceIn(0L, s.totalDaysInPeriod.toLong()).toInt() } ?: s.totalDaysInPeriod
private fun periodTitle(s: PeriodStats): String {
    val start = startDate(s) ?: return s.periodLabel
    return when (s.period) {
        StatsPeriod.YEAR -> "${start.year} 年"
        StatsPeriod.MONTH -> "${start.year} 年 ${start.monthValue} 月"
        else -> s.periodLabel
    }
}

@Composable private fun Big(value: String) = Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
@Composable private fun SectionTitle(title: String, meta: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Heading(title); Spacer(Modifier.weight(1f)); Note(meta) }
}
@Composable
private fun Record(
    title: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier,
    value: @Composable () -> Unit
) {
    MatteCard(modifier, cornerRadius = 20.dp, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, Modifier.size(16.dp), tint = accent)
            Note(title)
        }
        Gap()
        value()
        Spacer(Modifier.height(5.dp))
        Note(detail.ifBlank { "暂无记录" })
    }
}

private fun percent(value: Float) = String.format(Locale.ROOT, "%.1f%%", value)

@Composable private fun DeviceRanking(ranks: List<DeviceUsageRank>, open: (String) -> Unit) {
    val recordSource = LocalRecordTapSource.current
    val isLight = LocalEarStatsColors.current == EarStatsLightColors
    MatteCard(Modifier.fillMaxWidth()) {
        SectionTitle("耳机使用情况", "按本周期时长排序")
        if (ranks.isEmpty()) { Gap(); Note("本周期暂无设备记录") }
        ranks.forEachIndexed { i, rank ->
            val device = rank.device
            val accent = DeviceAccentPalette.resolve(device.deviceId, device.accentColorHex, isLight)
            var rowBounds by remember(device.deviceId) { mutableStateOf<Rect?>(null) }
            Row(
                Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { rowBounds = it.boundsInRoot() }
                    .clickable(interactionSource = null, indication = null) {
                        rowBounds?.let { recordSource(TapSourceBounds(it, 16.dp)) }
                        open(rank.device.deviceId)
                    }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Note("${i + 1}")
                DeviceVisual(device.iconKey, device.customPhotoPath, accent, size = 42.dp, framed = false)
                Column(Modifier.weight(1f)) {
                    Text(device.displayName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DurationText(rank.durationMs, 20.sp, 11.sp)
                        Spacer(Modifier.weight(1f))
                        Note(percent(rank.sharePercent))
                    }
                    Spacer(Modifier.height(6.dp))
                    AccentProgressBar(rank.sharePercent / 100f, accent)
                }
            }
        }
    }
}

@Composable private fun TopTracksSection(tracks: List<TopTrackStat>, artists: List<TopArtistStat>, totalPlays: Int, accent: Color) {
    MatteCard(Modifier.fillMaxWidth()) {
        SectionTitle("最常听歌曲", "共播放 $totalPlays 次")
        if (tracks.isEmpty()) { Gap(); Note("本周期暂无识别到的曲目记录") }
        tracks.take(5).forEachIndexed { index, track ->
            Gap()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Note("${index + 1}")
                TrackInfo(track.title, trackMetadata(track.artist, track.appLabel), Modifier.weight(1f))
                Note("${track.playCount} 次 · ${shortDuration(track.totalDurationMs)}")
            }
            Spacer(Modifier.height(5.dp))
            AccentProgressBar(track.playCount.toFloat() / totalPlays.coerceAtLeast(1), accent)
        }
        if (artists.isNotEmpty()) {
            Gap(); HorizontalDivider(color = LocalEarStatsColors.current.borderHairline); Gap()
            Heading("最常听歌手"); Gap()
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                artists.forEach { artist -> Badge("${artist.artist} · ${artist.playCount}次") }
            }
        }
    }
}

@Composable private fun VolumeSection(s: PeriodStats, accent: Color) {
    MatteCard(Modifier.fillMaxWidth()) {
        Heading("音量趋势"); Gap(); Note("平均音量"); Big(if (s.validVolumeMs > 0) "${s.avgVolumeDb.roundToInt()} dB(A)" else "— dB(A)")
        Gap(); InnerWellCard(Modifier.fillMaxWidth()) { VolumeTrendLineChart(s.volumeTrend, accent) }; Gap(); Note("轻点数据点查看平均音量 · 估算声压级")
        Gap(); AccentProgressBar(s.safeVolumePercent / 100f, LocalEarStatsColors.current.safeGreen); Gap()
        Note(if (s.validVolumeMs > 0) "<85 dB(A) 共 ${shortDuration(s.safeVolumeMs)}，占有效音量时长的 ${percent(s.safeVolumePercent)}" else "暂无有效音量记录")
    }
}

@Composable
private fun HoursSection(s: PeriodStats, accent: Color) {
    val hasData = s.hourlyBuckets.any { it.durationMs > 0 }
    val resetKey = Triple(s.metricMode, s.period, s.periodLabel)
    var selectedHour by remember(resetKey, hasData) { mutableIntStateOf(-1) }
    val verb = if (s.metricMode == MetricMode.MUSIC) "听" else "戴"
    MatteCard(Modifier.fillMaxWidth()) {
        SectionTitle("使用时段", if (hasData && s.peakWeekdayLabel.isNotBlank()) "${s.peakWeekdayLabel}${verb}得最多" else "")
        Gap()
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            PolarHourClockChart(
                buckets = s.hourlyBuckets,
                peakHour = s.peakHour,
                accentColor = accent,
                selectedHour = selectedHour,
                onSelectHour = { selectedHour = it },
                size = 148.dp
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (hasData) {
                    val hour = selectedHour.takeIf { it >= 0 } ?: s.peakHour
                    val duration = s.hourlyBuckets.firstOrNull { it.hour == hour }?.durationMs ?: 0L
                    Note(if (selectedHour >= 0) "已选时段" else "高峰时段")
                    Text(
                        String.format(Locale.ROOT, "%02d:00–%02d:00", hour, (hour + 1) % 24),
                        style = TextStyle(fontFeatureSettings = "tnum", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    )
                    Text("累计 ${formatCompactDuration(duration)}", fontSize = 13.sp, color = accent)
                    val share = (duration * 100.0 / s.totalDurationMs.coerceAtLeast(1)).roundToInt()
                    Note("占本周期 $share%")
                    val evening = s.hourlyBuckets.filter { it.hour in 18..23 }.sumOf { it.durationMs }
                    Badge("晚上占 ${(evening * 100.0 / s.totalDurationMs.coerceAtLeast(1)).roundToInt()}%")
                } else Note("本周期暂无记录")
            }
        }
        if (hasData) {
            if (selectedHour >= 0) {
                Text("返回高峰时段", Modifier.clickable { selectedHour = -1 }.padding(vertical = 8.dp), color = accent, fontSize = 12.sp)
            } else {
                Text("轻点表盘查看各时段时长", Modifier.padding(vertical = 8.dp), color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp)
            }
        }
        Gap()
        HorizontalDivider(color = LocalEarStatsColors.current.borderHairline)
        Gap()
        WeekdayBubbleTrack(s.weekdayBuckets, accent, selectionResetKey = resetKey)
    }
}
