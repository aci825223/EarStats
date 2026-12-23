package com.earstats.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.features.EarRestPhase
import com.earstats.app.features.EarRestStatus
import com.earstats.app.features.NightDriftCandidate
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import kotlinx.coroutines.delay
import java.io.File
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal val screenPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 122.dp)
internal fun shortDuration(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}min"
@Composable internal fun Note(text: String) = Text(text, color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp, style = TextStyle(fontFeatureSettings = "tnum"))
@Composable internal fun Heading(text: String) = Text(text, fontWeight = FontWeight.Bold, fontSize = 20.sp)
@Composable internal fun Gap() = Spacer(Modifier.height(10.dp))
@Composable internal fun Badge(text: String) = LiquidGlassBadge(text)

@Composable
internal fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    share: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            subtitle?.let { Note(it) }
        }
        share?.let { CircularIconButton(Icons.Outlined.Share, "分享摘要", it) }
        trailing?.invoke(this)
    }
}

private val dateFormat = DateTimeFormatter.ofPattern("M 月 d 日 · EEEE", Locale.CHINA)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private fun clock(ms: Long) = timeFormat.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
fun TodayScreen(
    uiState: MainUiState,
    onOpenDevice: (String) -> Unit,
    onShareSummary: () -> Unit,
    modifier: Modifier = Modifier,
    permissionVersion: Int = 0,
    onSelectMood: (MoodType) -> Unit = {},
    onOpenRecentTracks: () -> Unit = {},
    onShareVinylPoster: (File) -> Unit = {},
    onConfirmNightDrift: (NightDriftCandidate) -> Unit = {},
    onDismissNightDrift: (NightDriftCandidate) -> Unit = {},
    onToast: (String) -> Unit = {}
) {
    val themeStyle = LocalEarStatsThemeStyle.current
    if (themeStyle != AppThemeStyle.CLASSIC) {
        ThemedTodayScreen(
            themeStyle = themeStyle,
            uiState = uiState,
            onOpenDevice = onOpenDevice,
            onShareSummary = onShareSummary,
            permissionVersion = permissionVersion,
            onSelectMood = onSelectMood,
            onOpenRecentTracks = onOpenRecentTracks,
            onShareVinylPoster = onShareVinylPoster,
            onConfirmNightDrift = onConfirmNightDrift,
            onDismissNightDrift = onDismissNightDrift,
            onToast = onToast,
            modifier = modifier
        )
        return
    }
    val c = LocalEarStatsColors.current
    val context = LocalContext.current
    val accessGranted = remember(context, permissionVersion) { EarStatsMediaListenerService.isAccessGranted(context) }
    val today = uiState.todaySummary
    val devices = remember(uiState.allDevices) { uiState.allDevices.associateBy { it.deviceId } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = screenPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(key = "header") { ScreenHeader("今天", LocalDate.now().format(dateFormat), onShareSummary) }
        item(key = "live_connection") {
            val active = uiState.activeState
            LiveConnection(
                active = active,
                device = devices[active.device?.deviceId] ?: active.device,
                earRestStatus = uiState.earRestStatus,
                hasRecentTracks = uiState.recentTracks.isNotEmpty(),
                onOpenRecentTracks = onOpenRecentTracks
            )
        }
        uiState.nightDriftCandidate?.let { candidate ->
            item(key = "night_drift") {
                NightDriftCard(
                    candidate = candidate,
                    onConfirmDock = onConfirmNightDrift,
                    onDismissAwake = onDismissNightDrift
                )
            }
        }
        uiState.moodSummary?.let { summary ->
            item(key = "mood_orb") { LiquidMoodOrbCard(summary, today?.todayWearMs ?: 0L, onSelectMood) }
        }
        uiState.earEcho?.let { echo ->
            item(key = "ear_echo") {
                EarEchoCard(echo = echo, onOpenDevice = onOpenDevice)
            }
        }
        if (today != null) {
            item(key = "today_summary_cards") {
                val share = if (today.todayWearMs > 0) (100.0 * today.todayMusicMs / today.todayWearMs).roundToInt().coerceIn(0, 100) else 0
                val diff = today.todayMusicMs - today.avgDailyMusicMs
                Row(
                    Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TodayMetric(
                        "今日佩戴", today.todayWearMs, "听歌占比 $share%", c.wearAccent,
                        Modifier.weight(1f).fillMaxHeight()
                    )
                    TodayMetric(
                        "今日听歌", today.todayMusicMs,
                        "较日均 ${if (diff >= 0) "+" else "−"}${shortDuration(abs(diff))}",
                        c.musicAccent, Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
            item(key = "timeline") {
                MatteCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Heading("今日时间线")
                        Spacer(Modifier.weight(1f))
                        Dot(c.wearAccent)
                        Note("佩戴")
                        Dot(c.musicAccent)
                        Note("听歌")
                    }
                    Spacer(Modifier.height(16.dp))
                    TodayTimelineBar(today.timelineSegments, c.wearAccent, c.musicAccent)
                }
            }
            item(key = "sound_vinyl") {
                SoundVinylCard(
                    today = today,
                    devices = uiState.allDevices,
                    moodSummary = uiState.moodSummary,
                    onSharePoster = onShareVinylPoster,
                    onToast = onToast
                )
            }
            if (today.todayTracks.isNotEmpty()) item(key = "tracks") {
                MatteCard(Modifier.fillMaxWidth(), contentPadding = 18.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Heading("今日听过的歌")
                        Spacer(Modifier.weight(1f))
                        Badge("${today.todayTracks.size} 首")
                    }
                    today.todayTracks.take(8).forEachIndexed { index, track ->
                        if (index > 0) {
                            Spacer(Modifier.height(12.dp))
                            HorizontalDivider(thickness = Dp.Hairline, color = c.borderHairline)
                        }
                        Spacer(Modifier.height(12.dp))
                        RecentTrackRow(track, clock(track.startTime))
                    }
                }
            } else if (!accessGranted) item(key = "permission") {
                MatteCard(Modifier.fillMaxWidth()) {
                    Note("在「设置」开启识歌权限（通知使用权），听歌时即可自动记录歌名与歌手。")
                }
            }
            item(key = "sessions_header", contentType = "section_heading") { Heading("今日记录") }
            if (today.todaySessions.isEmpty()) item(key = "sessions_empty", contentType = "note") { Note("今天还没有已结束的佩戴记录") }
            items(today.todaySessions, key = { it.id }, contentType = { "session_card" }) { session ->
                val device = devices[session.deviceId]
                val accent = DeviceAccentPalette.resolve(session.deviceId, device?.accentColorHex, c.isLight)
                MatteCard(Modifier.fillMaxWidth(), onClick = { onOpenDevice(session.deviceId) }) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DeviceVisual(
                            device?.iconKey ?: session.iconKey, device?.customPhotoPath, accent,
                            size = 44.dp, framed = false
                        )
                        TrackInfo(
                            device?.displayName ?: session.deviceName,
                            "${clock(session.startTime)} – ${clock(session.endTime)}",
                            Modifier.weight(1f)
                        )
                        Column(horizontalAlignment = Alignment.End) {
                            Note("佩戴")
                            DurationText(session.wearMs, 20.sp, 10.sp)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(thickness = Dp.Hairline, color = c.borderHairline)
                    Gap()
                    Note(
                        trackMetadata(
                            "听歌 ${shortDuration(session.musicMs)}",
                            if (session.avgDb > 0) "平均 ${session.avgDb.roundToInt()} dB(A)" else "无音量数据",
                            session.appLabel.orEmpty()
                        )
                    )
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

@Composable
private fun TodayMetric(title: String, duration: Long, detail: String, accent: Color, modifier: Modifier) {
    MatteCard(modifier, contentPadding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            Dot(accent)
            Note(title)
        }
        Spacer(Modifier.height(12.dp))
        DurationText(duration, 26.sp, 12.sp)
        Spacer(Modifier.height(6.dp))
        Note(detail)
    }
}

@Composable
private fun LiveConnection(
    active: ActiveConnectionState,
    device: HeadphoneDevice?,
    earRestStatus: EarRestStatus = EarRestStatus(EarRestPhase.OFF, 0L, 0L, 0f),
    hasRecentTracks: Boolean = false,
    onOpenRecentTracks: () -> Unit = {}
) {
    val c = LocalEarStatsColors.current
    MatteCard(
        Modifier.fillMaxWidth(),
        ambientGlow = if (active.isConnected) c.safeGreen else null,
        cornerRadius = 26.dp,
        contentPadding = 20.dp
    ) {
        if (!active.isConnected) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading("当前未连接耳机")
                    Gap()
                    Note("连接蓝牙或有线耳机后将自动开始记录佩戴与听歌时长")
                }
            }
            if (hasRecentTracks) {
                Spacer(Modifier.height(12.dp))
                LiquidGlassPillButton(
                    text = "查看刚才那首",
                    onClick = onOpenRecentTracks,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            return@MatteCard
        }
        val accent = device?.let {
            DeviceAccentPalette.resolve(it.deviceId, it.accentColorHex, c.isLight)
        } ?: c.safeGreen
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val pulseState = rememberInfiniteTransition(label = "连接").animateFloat(
                    .45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "状态灯"
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .graphicsLayer { alpha = pulseState.value }
                            .background(c.safeGreen, CircleShape)
                    )
                    Note("已连接 · 实时记录中")
                }
                Text(
                    device?.displayName ?: "已连接耳机", fontWeight = FontWeight.Bold, fontSize = 20.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                val battery = active.batteryPercent?.takeIf { it in 0..100 }?.let { "电量 $it%" }.orEmpty()
                val info = trackMetadata(active.routeLabel, battery)
                if (info.isNotBlank()) Note(info)
            }
            DeviceVisual(
                device?.iconKey ?: DeviceIconKey.BUDS_CASE, device?.customPhotoPath, accent,
                size = 68.dp, framed = false
            )
        }
        Spacer(Modifier.height(16.dp))
        Note("本次佩戴")
        WearClock(active.wearStartTime)
        if (earRestStatus.phase != EarRestPhase.OFF && earRestStatus.phase != EarRestPhase.DISMISSED) {
            Spacer(Modifier.height(10.dp))
            EarRestProgressStrip(status = earRestStatus)
        }
        val track = active.currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }
        if (track != null || active.isPlayingMusic || hasRecentTracks) {
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(thickness = Dp.Hairline, color = c.borderHairline)
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(Modifier.weight(1f)) {
                    if (track != null) {
                        FeaturedTrack(track.title, trackMetadata(track.artist, track.appLabel.ifBlank { track.album }))
                    } else if (active.isPlayingMusic) {
                        FeaturedTrack("正在听歌", active.activeAppName.orEmpty())
                    } else {
                        Note("已记住最近听过的歌曲")
                    }
                }
                if (hasRecentTracks) {
                    LiquidGlassPillButton(
                        text = "刚才那首",
                        onClick = onOpenRecentTracks
                    )
                }
            }
        }
    }
}

@Composable private fun WearClock(start: Long) {
    val now by produceState(System.currentTimeMillis(), start) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    val s = if (start > 0) (now - start).coerceAtLeast(0) / 1000 else 0
    BasicText(
        String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, s / 60 % 60, s % 60),
        style = TextStyle(
            color = LocalEarStatsColors.current.textPrimary,
            fontFeatureSettings = "tnum",
            fontWeight = FontWeight.Bold
        ),
        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 40.sp, stepSize = 1.sp),
        maxLines = 1
    )
}
