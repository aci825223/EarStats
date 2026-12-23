package com.earstats.app.ui.screens

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.data.AppThemeStyle.*
import com.earstats.app.features.EarRestPhase
import com.earstats.app.features.NightDriftCandidate
import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.tracking.MusicAppClassifier
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.EarStatsFonts
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val chineseDate = DateTimeFormatter.ofPattern("M月d日 · EEEE", Locale.CHINA)
private val paperDate = DateTimeFormatter.ofPattern("EEE dd MMM", Locale.ENGLISH)
private val trackTime = DateTimeFormatter.ofPattern("HH:mm")
private fun localTime(ms: Long) = trackTime.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
private fun compactTime(ms: Long) = "${ms / 3_600_000}h ${ms / 60_000 % 60}m"
private val ActiveConnectionState.battery get() = batteryPercent?.takeIf { isConnected && it in 0..100 }?.let { "$it%" }
private val TodaySummary.share get() = if (todayWearMs > 0) {
    (100.0 * todayMusicMs / todayWearMs).roundToInt().coerceIn(0, 100)
} else 0
private val TodaySummary.caption get() = "听歌 ${compactTime(todayMusicMs)} · 占比 $share%"

private data class HeroDevice(
    val id: String?,
    val name: String,
    val icon: DeviceIconKey,
    val photo: String?,
    val accent: String?
)

private fun MainUiState.heroDevice(devices: Map<String, HeadphoneDevice>): HeroDevice {
    val active = activeState.device?.takeIf { activeState.isConnected }
    val session = todaySummary?.todaySessions?.maxByOrNull { it.endTime }
    val device = when {
        active != null -> devices[active.deviceId] ?: active
        session != null -> devices[session.deviceId]
        else -> devicesOverview.maxByOrNull { it.lastUsedAt }?.device ?: allDevices.maxByOrNull { it.lastSeenAt }
    }
    return HeroDevice(
        device?.deviceId ?: session?.deviceId,
        device?.displayName ?: session?.deviceName ?: "耳机",
        device?.iconKey ?: session?.iconKey ?: DeviceIconKey.BUDS_CASE,
        device?.customPhotoPath, device?.accentColorHex
    )
}

@Composable
fun ThemedTodayScreen(
    themeStyle: AppThemeStyle,
    uiState: MainUiState,
    onOpenDevice: (String) -> Unit,
    onShareSummary: () -> Unit,
    permissionVersion: Int,
    onSelectMood: (MoodType) -> Unit,
    onOpenRecentTracks: () -> Unit,
    onShareVinylPoster: (File) -> Unit,
    onConfirmNightDrift: (NightDriftCandidate) -> Unit,
    onDismissNightDrift: (NightDriftCandidate) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val access = remember(context, permissionVersion) { EarStatsMediaListenerService.isAccessGranted(context) }
    val today = uiState.todaySummary
    val active = uiState.activeState
    val devices = remember(uiState.allDevices) { uiState.allDevices.associateBy { it.deviceId } }
    val device = remember(devices, active.device, active.isConnected, today?.todaySessions, uiState.devicesOverview) {
        uiState.heroDevice(devices)
    }
    val paper = themeStyle == PAPER
    val inset = Modifier.padding(horizontal = if (themeStyle == NOCTURNE) 22.dp else 20.dp)
    val card = inset.padding(top = 14.dp)
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 12.dp, bottom = screenPadding.calculateBottomPadding())
    ) {
        item("header", contentType = "header") {
            TodayMasthead(themeStyle, today, onShareSummary, inset)
        }
        if (today != null) item("hero", contentType = "hero_$themeStyle") {
            when (themeStyle) {
                LUMEN -> LumenHero(today, device, onOpenDevice, inset)
                NOCTURNE -> NocturneHero(today, device, active, onOpenDevice)
                PAPER -> PaperHero(today, device, active, onOpenDevice, card)
                CLASSIC -> Unit // Handled by TodayScreen.
            }
        }
        item("live", contentType = "live") {
            LiveStrip(themeStyle, active, device, uiState.recentTracks.isNotEmpty(), onOpenRecentTracks, inset)
        }
        if (active.isConnected && uiState.earRestStatus.phase !in listOf(EarRestPhase.OFF, EarRestPhase.DISMISSED)) {
            item("ear_rest", contentType = "ear_rest") { EarRestProgressStrip(uiState.earRestStatus, card) }
        }
        if (today != null && today.todayTracks.isNotEmpty()) {
            item("songs", contentType = "heading") {
                SectionTitle("今日听过的歌", themeStyle, inset, "${today.todayTracks.size} 首")
            }
            val tracks = today.todayTracks.take(8)
            itemsIndexed(tracks, key = { _, t -> "song_${t.id}" }, contentType = { _, _ -> "song" }) { index, track ->
                SongLine(track, paper, index < tracks.lastIndex, inset)
            }
        } else if (today != null && !access) {
            item("permission", contentType = "note") {
                Box(card) { Note("在「设置」开启识歌权限（通知使用权），听歌时即可自动记录歌名与歌手。") }
            }
        }
        uiState.nightDriftCandidate?.let {
            item("night_drift", contentType = "night_drift") {
                NightDriftCard(it, onConfirmNightDrift, onDismissNightDrift, card)
            }
        }
        uiState.earEcho?.let {
            item("ear_echo", contentType = "ear_echo") { EarEchoCard(it, onOpenDevice, card) }
        }
        uiState.moodSummary?.let {
            item("mood", contentType = "mood") { LiquidMoodOrbCard(it, today?.todayWearMs ?: 0L, onSelectMood, card) }
        }
        if (today == null) {
            item("loading", contentType = "note") { Box(card) { Note("正在读取今日记录…") } }
        } else {
            item("vinyl", contentType = "vinyl") {
                SoundVinylCard(today, uiState.allDevices, uiState.moodSummary, onShareVinylPoster, onToast, card)
            }
            item("sessions", contentType = "heading") { SectionTitle("今日记录", themeStyle, inset) }
            if (today.todaySessions.isEmpty()) {
                item("empty", contentType = "note") { Box(card) { Note("今天还没有已结束的佩戴记录") } }
            }
            items(today.todaySessions, key = { "session_${it.id}" }, contentType = { "session" }) { session ->
                SessionLine(session, devices[session.deviceId], onOpenDevice, inset)
            }
        }
        item("share", contentType = "share") {
            MatteCard(card.fillMaxWidth(), onClick = onShareSummary) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("生成今日 / 年度聆听摘要", Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    Icon(Icons.Outlined.IosShare, null)
                }
            }
        }
    }
}

@Composable
private fun Modifier.sunriseGlass(shape: Shape): Modifier {
    val backdrop = LocalGlassBackdrop.current
    val glass = if (backdrop == null) Modifier.clip(shape) else Modifier.drawBackdrop(
        backdrop = backdrop, shape = { shape },
        effects = { vibrancy(); blur(26.dp.toPx()) },
        shadow = { Shadow(radius = 20.dp, color = Color(0x22BE4654)) }
    )
    return then(glass)
        .background(Brush.linearGradient(listOf(Color(0xCCFFFFFF), Color(0x85FFFFFF))), shape)
        .border(1.dp, Brush.verticalGradient(listOf(Color(0xF2FFFFFF), Color(0x33FF7A4D))), shape)
}

@Composable
private fun TodayMasthead(theme: AppThemeStyle, today: TodaySummary?, share: () -> Unit, modifier: Modifier) {
    val c = LocalEarStatsColors.current
    val paper = theme == PAPER
    val date = LocalDate.now()
    val eyebrow = if (paper) {
        date.format(paperDate).uppercase(Locale.ENGLISH) +
            (today?.let { " · 佩戴 " + compactTime(it.todayWearMs).uppercase(Locale.ENGLISH) } ?: "")
    } else date.format(chineseDate)
    Column(modifier) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                Text(
                    eyebrow, color = c.textSecondary, fontSize = if (paper) 10.5.sp else 13.sp,
                    fontFamily = if (paper) EarStatsFonts.DmMono else null,
                    letterSpacing = if (paper) 1.4.sp else 0.sp,
                    fontWeight = if (paper) FontWeight.Medium else FontWeight.Normal
                )
                Text(
                    "今天", Modifier.padding(top = if (paper) 6.dp else 1.dp),
                    fontFamily = if (paper) EarStatsFonts.NotoSerif else null,
                    fontWeight = if (theme == LUMEN) FontWeight.Medium else FontWeight.Light,
                    fontSize = if (paper) 34.sp else 30.sp, letterSpacing = (-.4).sp
                )
            }
            val skin = when (theme) {
                LUMEN -> Modifier.sunriseGlass(CircleShape)
                PAPER -> Modifier.shadow(5.dp, CircleShape).background(c.cardSurface, CircleShape)
                    .border(.6.dp, c.borderHairline, CircleShape)
                else -> Modifier.background(c.textPrimary.copy(alpha = .07f), CircleShape)
                    .border(1.dp, c.borderHairline, CircleShape)
            }
            IconButton(share, Modifier.size(44.dp).then(skin)) {
                Icon(Icons.Outlined.IosShare, "分享摘要", Modifier.size(22.dp))
            }
        }
        if (paper) HorizontalDivider(Modifier.padding(top = 12.dp), .6.dp, c.borderHairline)
    }
}

@Composable
private fun FloatingDevice(
    device: HeroDevice,
    size: Dp,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val id = device.id
    val tint = if (id == null) c.wearAccent else DeviceAccentPalette.resolve(id, device.accent, c.isLight)
    val float = rememberInfiniteTransition(label = "device").animateFloat(
        -2f, 2f, infiniteRepeatable(tween(2600), RepeatMode.Reverse), label = "lift"
    )
    val action = if (id == null) Modifier else Modifier.clickable(
        onClickLabel = "查看${device.name}详情", role = Role.Button
    ) { onOpen(id) }
    DeviceVisual(
        device.icon, device.photo, tint,
        modifier.graphicsLayer { translationY = float.value.dp.toPx() }.then(action),
        size = size, framed = false
    )
}

@Composable
private fun LumenHero(today: TodaySummary, device: HeroDevice, onOpen: (String) -> Unit, modifier: Modifier) {
    val c = LocalEarStatsColors.current
    val shape = RoundedCornerShape(32.dp)
    BoxWithConstraints(modifier.fillMaxWidth().padding(top = 4.dp)) {
        val imageSize = minOf(150.dp, maxWidth * .43f)
        Column(
            Modifier.padding(top = 46.dp).fillMaxWidth().sunriseGlass(shape).clip(shape)
                .drawWithCache {
                    val dawn = Brush.radialGradient(
                        listOf(Color(0x60FF7A4D), Color.Transparent), Offset(size.width * .9f, 0f), 180.dp.toPx()
                    )
                    val rose = Brush.radialGradient(
                        listOf(Color(0x29DE3F84), Color.Transparent), Offset(size.width, size.height * .56f), 156.dp.toPx()
                    )
                    onDrawBehind { drawRect(dawn); drawRect(rose) }
                }
                .padding(start = 22.dp, top = 22.dp, end = 22.dp, bottom = 12.dp)
        ) {
            Column(Modifier.padding(end = imageSize - 14.dp).heightIn(min = 60.dp)) {
                Text("今日佩戴", color = c.textSecondary, fontSize = 13.sp)
                Text(today.caption, Modifier.padding(top = 5.dp), color = c.textSecondary, fontSize = 14.sp)
            }
            RollingDurationText(
                today.todayWearMs, 72.sp, 24.sp, c.textPrimary, c.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 8.dp)
            )
            TodayListeningCurve(today.timelineSegments, LUMEN)
        }
        FloatingDevice(
            device, imageSize, onOpen, Modifier.align(Alignment.TopEnd).padding(end = 8.dp)
                .drawWithCache {
                    val halo = Brush.radialGradient(
                        listOf(Color(0x7FFF7A4D), Color(0x3DDE3F84), Color.Transparent),
                        Offset(size.width * .5f, size.height * .64f), size.width.coerceAtLeast(1f) * .5f
                    )
                    onDrawBehind { drawRect(halo) }
                }
        )
    }
}

@Composable
private fun PulseDot(lumen: Boolean) {
    val glow = rememberInfiniteTransition(label = "live").animateFloat(
        .4f, 1f, infiniteRepeatable(tween(1050), RepeatMode.Reverse), label = "breath"
    )
    val c = LocalEarStatsColors.current
    Box(
        Modifier.size(if (lumen) 9.dp else 6.dp).drawWithCache {
            val fill = Brush.linearGradient(listOf(Color(0xFFFF8A57), c.dockAccent))
            onDrawBehind {
                drawCircle(c.dockAccent, size.width / 2 + 4.dp.toPx() * glow.value, alpha = .18f * glow.value)
                drawCircle(fill, alpha = .6f + .4f * glow.value)
            }
        }
    )
}

@Composable
private fun NocturneHero(today: TodaySummary, device: HeroDevice, active: ActiveConnectionState, onOpen: (String) -> Unit) {
    val c = LocalEarStatsColors.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        FloatingDevice(device, 148.dp, onOpen, Modifier.drawWithCache {
            val radius = 140.dp.toPx()
            val light = Brush.radialGradient(
                listOf(Color(0x4DFF7054), Color.Transparent), Offset(size.width / 2, size.height / 2), radius
            )
            onDrawBehind { drawCircle(light, radius) }
        })
        Row(
            Modifier.padding(horizontal = 22.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (active.isConnected) PulseDot(false)
            val status = if (active.isConnected) "已连接" else "未连接"
            Text(
                trackMetadata(device.name, status, active.battery?.let { "电量 $it" }.orEmpty()),
                color = c.textSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        RollingDurationText(
            today.todayWearMs, 78.sp, 26.sp, c.textPrimary, c.textSecondary,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp)
        )
        Text("今日佩戴 · ${today.caption}", color = c.textSecondary, fontSize = 14.sp)
        TodayListeningCurve(today.timelineSegments, NOCTURNE, Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun PaperHero(
    today: TodaySummary,
    device: HeroDevice,
    active: ActiveConnectionState,
    onOpen: (String) -> Unit,
    modifier: Modifier
) {
    val c = LocalEarStatsColors.current
    val caption = TextStyle(
        color = c.background.copy(alpha = .75f), fontSize = 10.sp, letterSpacing = 1.4.sp,
        fontFamily = EarStatsFonts.DmMono, fontWeight = FontWeight.Medium
    )
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier.fillMaxWidth().height(196.dp).clip(RoundedCornerShape(4.dp)).drawWithCache {
                val plate = Brush.radialGradient(
                    listOf(Color(0xFF3B2A20), Color(0xFF241812)),
                    Offset(size.width * .5f, size.height * .38f), size.height
                )
                onDrawBehind { drawRect(plate) }
            }, contentAlignment = Alignment.Center
        ) {
            Box(Modifier.matchParentSize().padding(7.dp).border(1.dp, Color(0x29F3ECDF), RoundedCornerShape(2.dp)))
            FloatingDevice(device, 172.dp, onOpen, Modifier.offset(y = (-5).dp))
            Text("FIG. 01", Modifier.align(Alignment.BottomStart).padding(12.dp), style = caption)
            Text(
                active.battery ?: if (active.isConnected) "ONLINE" else "OFFLINE",
                Modifier.align(Alignment.BottomEnd).padding(12.dp), style = caption, fontWeight = FontWeight.Normal
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text("今日佩戴", fontFamily = EarStatsFonts.NotoSerif, fontSize = 17.sp, color = c.textSecondary)
                RollingDurationText(
                    today.todayWearMs, 62.sp, 25.sp, c.textPrimary, c.textSecondary,
                    numberFontFamily = EarStatsFonts.NotoSerif, modifier = Modifier.padding(top = 4.dp)
                )
            }
            Column(Modifier.padding(bottom = 5.dp), horizontalAlignment = Alignment.End) {
                val delta = today.todayMusicMs - today.avgDailyMusicMs
                PaperDetail("听歌", compactTime(today.todayMusicMs))
                PaperDetail("占比", "${today.share}%")
                PaperDetail("较日均", (if (delta >= 0) "+" else "−") + "${abs(delta) / 60_000}m")
            }
        }
        TodayListeningCurve(today.timelineSegments, PAPER, Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun PaperDetail(label: String, value: String) {
    val muted = LocalEarStatsColors.current.textSecondary
    Text(buildAnnotatedString {
        withStyle(SpanStyle(color = muted)) { append("$label  ") }
        append(value)
    }, fontSize = 13.5.sp, lineHeight = 25.sp, style = TextStyle(fontFeatureSettings = "tnum"))
}

@Composable
private fun LiveStrip(
    theme: AppThemeStyle,
    active: ActiveConnectionState,
    device: HeroDevice,
    hasRecent: Boolean,
    recent: () -> Unit,
    modifier: Modifier
) {
    val c = LocalEarStatsColors.current
    val lumen = theme == LUMEN
    val paper = theme == PAPER
    val track = active.currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }
    val playing = track != null || active.isPlayingMusic
    val detail = when {
        track != null -> trackMetadata(track.title, track.artist.ifBlank { track.appLabel.ifBlank { track.album } })
        playing -> active.activeAppName.orEmpty().ifBlank { "正在听歌" }
        else -> trackMetadata(active.routeLabel, active.battery?.let { "电量 $it" }.orEmpty()).ifBlank { "实时记录中" }
    }
    val container = if (lumen) Modifier.sunriseGlass(CircleShape).padding(horizontal = 18.dp) else Modifier
    Column(modifier.fillMaxWidth().padding(top = if (paper) 8.dp else 12.dp)) {
        if (!lumen) HorizontalDivider(thickness = .6.dp, color = c.borderHairline)
        Row(
            container.fillMaxWidth().heightIn(min = if (lumen) 74.dp else 66.dp).padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            if (active.isConnected && lumen) PulseDot(true)
            val small = TextStyle(
                fontSize = if (paper) 10.5.sp else 11.sp, color = c.textSecondary,
                fontFamily = if (paper) EarStatsFonts.DmMono else null,
                letterSpacing = if (paper) 1.4.sp else .3.sp
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                when {
                    !active.isConnected -> Text("当前未连接耳机", fontSize = 15.sp, fontFamily = if (paper) EarStatsFonts.NotoSerif else null)
                    lumen -> {
                        Text(device.name, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (track != null) "正在播放 $detail" else detail,
                            color = c.textSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    else -> {
                        Text(if (playing) "正在播放" else "已连接", style = small)
                        Text(
                            if (playing) detail else device.name,
                            fontSize = if (paper) 18.sp else 16.sp,
                            fontFamily = if (paper) EarStatsFonts.NotoSerif else null,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (active.isConnected) {
                val action = if (hasRecent) Modifier.clickable(onClickLabel = "刚才那首", onClick = recent) else Modifier
                Column(Modifier.fillMaxWidth(.44f).then(action), horizontalAlignment = Alignment.End) {
                    Text(if (hasRecent) "本次佩戴 · 刚才那首 ›" else "本次佩戴", style = small)
                    RollingClockText(
                        active.wearStartTime,
                        TextStyle(
                            fontSize = when (theme) { PAPER -> 18.sp; LUMEN -> 21.sp; else -> 23.sp },
                            fontFamily = if (paper) EarStatsFonts.DmMono else EarStatsFonts.OutfitDisplay,
                            fontWeight = if (paper) FontWeight.Normal else FontWeight.Light
                        ), c.textPrimary
                    )
                }
            } else if (hasRecent) {
                TextButton(recent) { Text("刚才那首") }
            }
        }
        if (!lumen) HorizontalDivider(thickness = .6.dp, color = c.borderHairline)
    }
}

@Composable
private fun SectionTitle(text: String, theme: AppThemeStyle, modifier: Modifier, count: String? = null) {
    val paper = theme == PAPER
    Row(modifier.fillMaxWidth().padding(top = 22.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text, Modifier.weight(1f), fontSize = if (paper) 20.sp else 18.sp,
            fontFamily = if (paper) EarStatsFonts.NotoSerif else null,
            fontWeight = if (theme == LUMEN) FontWeight.Medium else FontWeight.Normal
        )
        count?.let { Text(it, fontSize = 13.sp, color = LocalEarStatsColors.current.textTertiary) }
    }
}

@Composable
private fun SongLine(track: TrackPlay, paper: Boolean, divider: Boolean, modifier: Modifier) {
    val c = LocalEarStatsColors.current
    val timeStyle = TextStyle(
        fontFamily = if (paper) EarStatsFonts.DmMono else EarStatsFonts.OutfitDisplay,
        fontSize = if (paper) 11.sp else 13.sp, fontFeatureSettings = "tnum", color = c.textSecondary
    )
    val seconds = track.durationMs / 1000
    Column(modifier) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (paper) 44.dp else 46.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(localTime(track.startTime), Modifier.widthIn(min = 46.dp), style = timeStyle, color = c.textTertiary)
            Text(
                buildAnnotatedString {
                    append(track.title)
                    withStyle(SpanStyle(color = c.textSecondary, fontSize = 14.sp)) {
                        append("  " + track.artist.ifBlank { MusicAppClassifier.label(track.packageName) })
                    }
                },
                Modifier.weight(1f), fontSize = if (paper) 16.5.sp else 15.sp,
                fontFamily = if (paper) EarStatsFonts.NotoSerif else null, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60), style = timeStyle)
        }
        if (divider) HorizontalDivider(thickness = .6.dp, color = c.borderHairline)
    }
}

@Composable
private fun SessionLine(
    session: TodaySessionItem,
    device: HeadphoneDevice?,
    onOpen: (String) -> Unit,
    modifier: Modifier
) {
    val c = LocalEarStatsColors.current
    val tint = DeviceAccentPalette.resolve(session.deviceId, device?.accentColorHex, c.isLight)
    Column(modifier.fillMaxWidth().clickable { onOpen(session.deviceId) }) {
        Row(
            Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DeviceVisual(device?.iconKey ?: session.iconKey, device?.customPhotoPath, tint, size = 44.dp, framed = false)
            TrackInfo(
                device?.displayName ?: session.deviceName,
                "${localTime(session.startTime)} – ${localTime(session.endTime)}", Modifier.weight(1f)
            )
            Column(horizontalAlignment = Alignment.End) {
                Note("佩戴")
                DurationText(session.wearMs, 20.sp, 10.sp)
            }
        }
        Note(trackMetadata(
            "听歌 ${shortDuration(session.musicMs)}",
            if (session.avgDb > 0) "平均 ${session.avgDb.roundToInt()} dB(A)" else "无音量数据",
            session.appLabel.orEmpty()
        ))
        HorizontalDivider(Modifier.padding(top = 12.dp), .6.dp, c.borderHairline)
    }
}
