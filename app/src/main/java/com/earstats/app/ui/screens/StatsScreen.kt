package com.earstats.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.time.LocalDate
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable fun StatsScreen(uiState: MainUiState, onOpenSettings: () -> Unit, onMetricModeChange: (MetricMode) -> Unit, onPeriodChange: (StatsPeriod) -> Unit, onShiftPeriod: (Int) -> Unit, onOpenDevice: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalEarStatsColors.current
    val wear = uiState.metricMode == MetricMode.WEAR
    val metric = if (wear) "佩戴" else "听歌"
    val accent = if (wear) c.wearAccent else c.musicAccent
    val r = uiState.personalRecords
    val s = uiState.periodStats
    LazyColumn(modifier.fillMaxSize(), contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { ScreenHeader("统计", onOpenSettings) }
        item { FlatSegmentedControl(listOf("佩戴时长", "听歌时长"), uiState.metricMode.ordinal, { onMetricModeChange(MetricMode.values()[it]) }) }
        item { SectionTitle("个人纪录", if (r != null) "已读取历史" else "读取中…") }
        if (r != null) {
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                Record("单日最长", r.longestDayLabel, Modifier.weight(1f).fillMaxHeight()) { DurationText(r.longestDayMs, 24.sp, 11.sp) }
                Record("单次最长", r.longestSessionRange, Modifier.weight(1f).fillMaxHeight()) { DurationText(r.longestSessionMs, 24.sp, 11.sp) }
            } }
            item { Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                Record("连续记录最长", r.longestStreakRange, Modifier.weight(1f).fillMaxHeight()) { Big("${r.longestStreakDays} 天") }
                val month = r.longestMonthLabel.split('-')
                Record("单月最长", if (month.size == 2) "${month[0]} 年 ${month[1]} 月" else r.longestMonthLabel, Modifier.weight(1f).fillMaxHeight()) { DurationText(r.longestMonthMs, 24.sp, 11.sp) }
            } }
            item {
                val device = r.mostUsedDevice
                MatteCard(Modifier.fillMaxWidth(), onClick = device?.let { { onOpenDevice(it.deviceId) } }) {
                    Note(if (wear) "最常戴耳机" else "最常听歌耳机"); Gap()
                    if (device == null) Note("暂无设备记录") else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        DeviceIcon(device.iconKey); Column { Heading(device.displayName); DurationText(r.mostUsedDeviceMs, 34.sp); Note("已读取历史累计") }
                    }
                }
            }
        }
        item { Heading("周期控制") }
        item { FlatSegmentedControl(listOf("周", "月", "年", "总共"), uiState.period.ordinal, { onPeriodChange(StatsPeriod.values()[it]) }) }
        if (s == null) item { Note("正在读取统计…") } else {
            item { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onShiftPeriod(-1) }, enabled = s.period != StatsPeriod.ALL) { Icon(Icons.Outlined.ChevronLeft, "上一周期") }
                Text(periodTitle(s), fontWeight = FontWeight.Bold)
                IconButton(onClick = { onShiftPeriod(1) }, enabled = s.period != StatsPeriod.ALL && uiState.periodOffset < 0) { Icon(Icons.Outlined.ChevronRight, "下一周期") }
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
@Composable private fun Record(title: String, detail: String, modifier: Modifier, value: @Composable () -> Unit) {
    MatteCard(modifier) { Note(title); Gap(); value(); Note(detail.ifBlank { "暂无记录" }) }
}
@Composable private fun Track(percent: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(5.dp).background(LocalEarStatsColors.current.barTrack, CircleShape)) {
        Spacer(Modifier.fillMaxWidth((percent / 100f).coerceIn(0f, 1f)).fillMaxHeight().background(color, CircleShape))
    }
}
private fun percent(value: Float) = String.format(Locale.ROOT, "%.1f%%", value)

@Composable private fun DeviceRanking(ranks: List<DeviceUsageRank>, open: (String) -> Unit) {
    val recordSource = LocalRecordTapSource.current
    MatteCard(Modifier.fillMaxWidth()) {
        SectionTitle("耳机使用情况", "按本周期时长排序")
        if (ranks.isEmpty()) { Gap(); Note("本周期暂无设备记录") }
        ranks.forEachIndexed { i, rank ->
            var rowBounds by remember { mutableStateOf<Rect?>(null) }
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
                Note("${i + 1}"); DeviceIcon(rank.device.iconKey, Modifier.size(36.dp))
                Column(Modifier.weight(1f)) {
                    Text(rank.device.displayName, fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) { DurationText(rank.durationMs, 20.sp, 11.sp); Spacer(Modifier.weight(1f)); Note(percent(rank.sharePercent)) }
                    Track(rank.sharePercent, LocalEarStatsColors.current.wearAccent)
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
            Track(100f * track.playCount / totalPlays.coerceAtLeast(1), accent)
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
        Gap(); Track(s.safeVolumePercent, LocalEarStatsColors.current.safeGreen); Gap()
        Note(if (s.validVolumeMs > 0) "<85 dB(A) 共 ${shortDuration(s.safeVolumeMs)}，占有效音量时长的 ${percent(s.safeVolumePercent)}" else "暂无有效音量记录")
    }
}

@Composable private fun HoursSection(s: PeriodStats, accent: Color) {
    val hasData = s.hourlyBuckets.any { it.durationMs > 0 }
    val verb = if (s.metricMode == MetricMode.MUSIC) "听" else "戴"
    MatteCard(Modifier.fillMaxWidth()) {
        SectionTitle("聆听时段", s.peakWeekdayLabel.takeIf { it.isNotBlank() }?.let { "$it${verb}得最多" }.orEmpty()); Gap()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            HourlyRadialClockChart(s.hourlyBuckets, s.peakHour, accent, Modifier.weight(1f))
            Column(Modifier.weight(1f)) {
                if (hasData) {
                    Note("高峰时段"); Big("${s.peakHour} 点"); Note("${s.peakPeriodLabel} ${verb}得最多")
                    val evening = s.hourlyBuckets.filter { it.hour in 18..23 }.sumOf { it.durationMs }
                    Gap(); Badge("晚上占 ${(evening * 100.0 / s.totalDurationMs.coerceAtLeast(1)).roundToInt()}%")
                } else Note("本周期暂无记录")
            }
        }
        Gap(); WeekdayDistributionStrip(s.weekdayBuckets, accent)
    }
}
