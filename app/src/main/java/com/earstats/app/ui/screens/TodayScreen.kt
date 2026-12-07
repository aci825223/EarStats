package com.earstats.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.tracking.MusicAppClassifier
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlinx.coroutines.delay
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal val screenPadding = PaddingValues(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 116.dp)
internal fun shortDuration(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}min"
@Composable internal fun Note(text: String) = Text(text, color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp)
@Composable internal fun Heading(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
@Composable internal fun Gap() = Spacer(Modifier.height(10.dp))
@Composable internal fun Badge(text: String) = Text(text, Modifier.background(LocalEarStatsColors.current.innerSurface, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp)

@Composable internal fun ScreenHeader(title: String, settings: () -> Unit, subtitle: String? = null, share: (() -> Unit)? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            subtitle?.let { Note(it) }
        }
        share?.let { CircularIconButton(Icons.Outlined.Share, "分享摘要", it) }
        CircularIconButton(Icons.Outlined.Settings, "设置", settings)
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("M 月 d 日 · EEEE", Locale.CHINA)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private fun clock(ms: Long) = timeFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable fun TodayScreen(uiState: MainUiState, onOpenSettings: () -> Unit, onOpenDevice: (String) -> Unit, onShareSummary: () -> Unit, modifier: Modifier = Modifier, permissionVersion: Int = 0, onSelectMood: (MoodType) -> Unit = {}) {
    val c = LocalEarStatsColors.current
    val context = LocalContext.current
    val accessGranted = remember(context, permissionVersion) { EarStatsMediaListenerService.isAccessGranted(context) }
    val today = uiState.todaySummary
    LazyColumn(modifier.fillMaxSize(), contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") { ScreenHeader("今天", onOpenSettings, LocalDate.now().format(dateFormat), onShareSummary) }
        item(key = "live_connection") { LiveConnection(uiState.activeState) }
        uiState.moodSummary?.let { summary ->
            item(key = "mood_orb") { LiquidMoodOrbCard(summary, today?.todayWearMs ?: 0L, onSelectMood) }
        }
        if (today != null) {
            item(key = "today_summary_cards") {
                val share = if (today.todayWearMs > 0) (100.0 * today.todayMusicMs / today.todayWearMs).roundToInt().coerceIn(0, 100) else 0
                val diff = today.todayMusicMs - today.avgDailyMusicMs
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MatteCard(Modifier.weight(1f)) {
                        Note("今日佩戴时长"); Gap(); DurationText(today.todayWearMs, 26.sp, 12.sp); Note("听歌占比 $share%")
                    }
                    MatteCard(Modifier.weight(1f)) {
                        Note("今日听歌时长"); Gap(); DurationText(today.todayMusicMs, 26.sp, 12.sp, c.musicAccent)
                        Note("较日均 ${if (diff >= 0) "+" else "−"}${shortDuration(abs(diff))}")
                    }
                }
            }
            item {
                MatteCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Heading("今日时间线"); Spacer(Modifier.weight(1f)); Dot(c.wearAccent); Note("佩戴"); Dot(c.musicAccent); Note("听歌")
                    }
                    Gap(); TodayTimelineBar(today.timelineSegments, c.wearAccent, c.musicAccent)
                }
            }
            if (today.todayTracks.isNotEmpty()) item {
                MatteCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading("今日听过的歌"); Spacer(Modifier.weight(1f)); Badge("${today.todayTracks.size} 首")
                    }
                    today.todayTracks.take(8).forEach { track ->
                        Gap()
                        RecentTrackRow(track, clock(track.startTime))
                    }
                }
            } else if (!accessGranted) item {
                MatteCard(Modifier.fillMaxWidth()) {
                    TrackCaption("开启「识歌权限（通知使用权）」后，戴耳机听歌将自动记录歌名与歌手")
                }
            }
            item { Heading("今日记录") }
            if (today.todaySessions.isEmpty()) item { Note("今天还没有已结束的佩戴记录") }
            items(today.todaySessions, key = { it.id }) { session ->
                MatteCard(Modifier.fillMaxWidth(), onClick = { onOpenDevice(session.deviceId) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DeviceIcon(session.iconKey, Modifier.size(40.dp))
                        Column(Modifier.weight(1f)) { Text(session.deviceName, fontWeight = FontWeight.Bold); Note("${clock(session.startTime)} – ${clock(session.endTime)}") }
                        Column(horizontalAlignment = Alignment.End) { Note("佩戴"); DurationText(session.wearMs, 20.sp, 10.sp) }
                    }
                    Gap(); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Badge("听歌 ${shortDuration(session.musicMs)}")
                        Note(if (session.avgDb > 0) "平均 ${session.avgDb.roundToInt()} dB(A)" else "无音量数据")
                        session.appLabel?.takeIf { it.isNotBlank() }?.let { Badge(it) }
                    }
                }
            }
        } else item(key = "today_loading") { Note("正在读取今日记录…") }
        item(key = "share_footer") { MatteCard(Modifier.fillMaxWidth(), onClick = onShareSummary) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("生成今日 / 年度聆听摘要", Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Icon(Icons.Outlined.Share, null) }
        } }
    }
}

internal fun trackMetadata(vararg fields: String) = fields.filter { it.isNotBlank() }.joinToString(" · ")

@Composable private fun TrackCaption(text: String) {
    Text(text, color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable internal fun TrackInfo(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (subtitle.isNotBlank()) TrackCaption(subtitle)
    }
}

@Composable internal fun RecentTrackRow(track: TrackPlay, time: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TrackInfo(track.title, trackMetadata(track.artist, MusicAppClassifier.label(track.packageName), time), Modifier.weight(1f))
        val seconds = track.durationMs / 1000
        Note("${seconds / 60}m ${seconds % 60}s")
    }
}

@Composable internal fun FeaturedTrack(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(Icons.Rounded.MusicNote, null, tint = LocalEarStatsColors.current.musicAccent)
        TrackInfo(title, subtitle)
    }
}

@Composable private fun Dot(color: Color) = Spacer(Modifier.size(8.dp).background(color, CircleShape))

@Composable private fun LiveConnection(active: ActiveConnectionState) {
    val c = LocalEarStatsColors.current
    MatteCard(Modifier.fillMaxWidth()) {
        if (!active.isConnected) {
            Heading("当前未连接耳机"); Gap(); Note("连接蓝牙或有线耳机后将自动开始记录佩戴与听歌时长")
        } else {
            val pulse by rememberInfiniteTransition(label = "连接").animateFloat(.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "状态灯")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Dot(c.safeGreen.copy(alpha = pulse)); Note("已连接 · 实时记录中") }
            Gap(); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DeviceIcon(active.device?.iconKey ?: DeviceIconKey.BUDS_CASE)
                Column { Heading(active.device?.displayName ?: "已连接耳机"); Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (active.routeLabel.isNotBlank()) Badge(active.routeLabel)
                    active.batteryPercent?.takeIf { it in 0..100 }?.let { Badge("电量 $it%") }
                } }
            }
            Gap(); Note("本次佩戴"); WearClock(active.wearStartTime)
            val track = active.currentTrack
            if (track != null && track.isPlaying && track.title.isNotBlank()) {
                Gap()
                InnerWellCard(Modifier.fillMaxWidth()) {
                    FeaturedTrack(track.title, trackMetadata(track.artist, track.appLabel.ifBlank { track.album }))
                }
            } else if (active.isPlayingMusic) Note(listOfNotNull("正在听歌", active.activeAppName?.takeIf { it.isNotBlank() }).joinToString(" · "))
        }
    }
}

@Composable private fun WearClock(start: Long) {
    val now by produceState(System.currentTimeMillis(), start) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    val s = if (start > 0) (now - start).coerceAtLeast(0) / 1000 else 0
    Text(String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60), fontSize = 36.sp, fontWeight = FontWeight.Bold)
}
