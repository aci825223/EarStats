package com.earstats.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.DeviceDetailStats
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.DeviceType
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.CircularRevealShape
import com.earstats.app.ui.components.DeviceIcon
import com.earstats.app.ui.components.DurationText
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.components.TrendCurveChart
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.text.DateFormat
import java.util.Date
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun DeviceDetailScreen(
    stats: DeviceDetailStats?,
    onBack: () -> Unit,
    onUpdateDevice: (String, String?, DeviceIconKey, DeviceType) -> Unit,
    modifier: Modifier = Modifier,
    animationSpeed: Float = 0.75f
) {
    val c = LocalEarStatsColors.current
    val d = stats?.device
    var editing by rememberSaveable(d?.deviceId) { mutableStateOf(false) }
    var editButtonBounds by remember { mutableStateOf<Rect?>(null) }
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
    BackHandler(enabled = editing) { editing = false }

    val dates = remember { DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT) }

    Box(Modifier.fillMaxSize().onSizeChanged { containerSize = it }) {
        Column(
            modifier
                .fillMaxSize()
                .then(if (ep > 0.01f) Modifier.blur((ep * 14f).dp) else Modifier)
                .padding(horizontal = 20.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularIconButton(
                    Icons.AutoMirrored.Rounded.ArrowBack,
                    "返回",
                    onBack,
                    recordSource = false
                )
                Text(
                    d?.displayName ?: "设备详情",
                    Modifier.weight(1f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                LiquidGlassPillButton(
                    text = "编辑",
                    onClick = { editing = true },
                    enabled = d != null,
                    accent = true,
                    recordSource = false,
                    onBoundsMeasured = { editButtonBounds = it }
                )
            }
            if (stats == null) {
                Text("暂无设备记录")
                return@Column
            }
            LazyColumn(
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    MatteCard(Modifier.fillMaxWidth()) {
                        DeviceIcon(stats.device.iconKey, Modifier.size(78.dp))
                        Text("累计佩戴", color = c.textSecondary)
                        DurationText(stats.totalWearMs, 44.sp, 18.sp)
                        DeviceBadge("听歌 ${deviceDuration(stats.totalMusicMs)}")
                        Spacer(Modifier.height(12.dp))
                        Text("${stats.shareOfAllWearPercent.roundToInt()}% 的佩戴时长")
                        Text(
                            listOf(stats.device.vendorInfo, stats.device.deviceId)
                                .filter { it.isNotBlank() }
                                .joinToString(" · "),
                            color = c.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                val metrics = listOf(
                    "累计佩戴次数" to "${stats.sessionCount} 次",
                    "平均每次" to deviceDuration(stats.avgSessionMs),
                    "最长一次" to deviceDuration(stats.longestSessionMs),
                    "平均音量" to (if (stats.avgVolumeDb > 0) "${stats.avgVolumeDb.roundToInt()} dB(A)" else "—"),
                    "第一次佩戴" to dateMetric(stats.firstUsedDate, stats.firstUsedDurationMs),
                    "最后一次佩戴" to dateMetric(stats.lastUsedDate, stats.lastUsedDurationMs)
                )
                items(metrics.chunked(2)) { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (title, value) ->
                            MatteCard(Modifier.weight(1f)) {
                                Text(title, color = c.textSecondary, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                Text(value, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                item {
                    MatteCard(Modifier.fillMaxWidth()) {
                        Text("近 30 天聆听趋势", fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(12.dp))
                        TrendCurveChart(stats.last30DaysTrend, c.wearAccent)
                    }
                }
                stats.topTrack?.let { track ->
                    item {
                        MatteCard(Modifier.fillMaxWidth()) {
                            Heading("这副耳机最常听")
                            Gap()
                            FeaturedTrack(track.title, track.artist)
                            Gap()
                            Note("播放 ${track.playCount} 次 · ${deviceDuration(track.totalDurationMs)}")
                        }
                    }
                }
                if (stats.recentTracks.isNotEmpty()) item {
                    MatteCard(Modifier.fillMaxWidth()) {
                        Heading("近期听过的歌")
                        stats.recentTracks.take(6).forEach { track ->
                            Gap()
                            RecentTrackRow(track, dates.format(Date(track.startTime)))
                        }
                    }
                }
                item { Text("近期记录", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                if (stats.recentSessions.isEmpty()) item { Text("暂无记录", color = c.textSecondary) }
                items(stats.recentSessions) { s ->
                    MatteCard(Modifier.fillMaxWidth()) {
                        Text(dates.format(Date(s.startTime)), fontWeight = FontWeight.SemiBold)
                        Text(
                            "佩戴 ${deviceDuration(s.wearMs)}   ·   听歌 ${deviceDuration(s.musicMs)}",
                            color = c.textSecondary
                        )
                    }
                }
            }
        }

        // Circular reveal + blur Liquid Glass Edit Modal expanding from the center of the top-right "编辑" pill
        if ((editing || ep > 0.005f) && d != null) {
            var name by rememberSaveable(d.deviceId, editing) { mutableStateOf(d.customName.orEmpty()) }
            var icon by rememberSaveable(d.deviceId, editing) { mutableStateOf(d.iconKey) }
            var type by rememberSaveable(d.deviceId, editing) { mutableStateOf(d.deviceType) }

            val rootW = containerSize.width.coerceAtLeast(1).toFloat()
            val rootH = containerSize.height.coerceAtLeast(1).toFloat()
            val center = editButtonBounds?.center ?: Offset(rootW * 0.85f, rootH * 0.08f)
            val maxR = CircularRevealShape.maxRadius(center, rootW, rootH)
            val revealR = lerp(0f, maxR, ep)
            val modalBlurDp = ((1f - ep).pow(1.35f) * 20f).dp

            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        if (ep < 0.996f) {
                            shape = CircularRevealShape(center, revealR)
                            clip = true
                        }
                        transformOrigin = TransformOrigin(
                            (center.x / rootW).coerceIn(0.05f, 0.95f),
                            (center.y / rootH).coerceIn(0.05f, 0.95f)
                        )
                        val s = lerp(0.92f, 1f, ep)
                        scaleX = s
                        scaleY = s
                        alpha = (ep * 1.4f).coerceIn(0f, 1f)
                    }
                    .then(if (ep < 0.99f) Modifier.blur(modalBlurDp) else Modifier)
                    .background(Color.Black.copy(alpha = 0.28f * ep))
                    .clickable(interactionSource = null, indication = null) { editing = false }
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                MatteCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(interactionSource = null, indication = null) { /* consume */ },
                    cornerRadius = 24.dp
                ) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("编辑设备", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            singleLine = true,
                            label = { Text("自定义名称") },
                            placeholder = { Text(d.originalName) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("图标", color = c.textSecondary, fontSize = 13.sp)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DeviceIconKey.entries.forEach { k ->
                                FilterChip(
                                    selected = k == icon,
                                    onClick = { icon = k },
                                    label = {
                                        DeviceIcon(
                                            k,
                                            Modifier.size(34.dp).semantics { contentDescription = k.name }
                                        )
                                    }
                                )
                            }
                        }
                        Text("设备类型", color = c.textSecondary, fontSize = 13.sp)
                        Row(
                            Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DeviceType.entries.forEach { t ->
                                FilterChip(
                                    selected = t == type,
                                    onClick = { type = t },
                                    label = { Text(t.caption) }
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidGlassPillButton(
                                text = "取消",
                                onClick = { editing = false },
                                modifier = Modifier.weight(1f)
                            )
                            LiquidGlassPillButton(
                                text = "保存",
                                onClick = {
                                    onUpdateDevice(d.deviceId, name.trim().ifBlank { null }, icon, type)
                                    editing = false
                                },
                                accent = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun dateMetric(date: String, duration: Long) =
    if (date.isBlank()) "—" else "$date\n${deviceDuration(duration)}"
