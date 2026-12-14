package com.earstats.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.ActiveConnectionState
import com.earstats.app.data.DeviceOverviewItem
import com.earstats.app.data.DeviceType
import com.earstats.app.data.MetricMode
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.AccentProgressBar
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.DeviceAccentPalette
import com.earstats.app.ui.components.DeviceVisual
import com.earstats.app.ui.components.DotRingSlice
import com.earstats.app.ui.components.DurationText
import com.earstats.app.ui.components.FlatSegmentedControl
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LocalRecordTapSource
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.components.RadialDotMatrixRing
import com.earstats.app.ui.components.TapSourceBounds
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal fun deviceDuration(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}min"
internal val DeviceType.caption
    get() = when (this) {
        DeviceType.TWS -> "TWS"
        DeviceType.OVER_EAR -> "头戴式"
        DeviceType.WIRED -> "有线耳机"
        DeviceType.NECKBAND -> "颈挂式"
        DeviceType.UNKNOWN -> "其他"
    }

private val recentTimestampFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy年MM月dd日 HH:mm", Locale.CHINA)

internal fun formatRecentTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "暂无使用记录"
    return runCatching {
        "最近 · " + Instant.ofEpochMilli(epochMs).atZone(ZoneId.systemDefault()).format(recentTimestampFormatter)
    }.getOrDefault("暂无使用记录")
}

@Composable
internal fun DeviceBadge(label: String, live: Boolean = false) {
    val c = LocalEarStatsColors.current
    Text(
        label,
        Modifier
            .background(c.innerSurface, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        color = if (live) c.safeGreen else c.textSecondary,
        fontSize = 12.sp
    )
}

@Composable
fun DevicesScreen(
    uiState: MainUiState,
    onOpenSettings: () -> Unit,
    onOpenDevice: (String) -> Unit,
    onMetricModeChange: (MetricMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val mode = uiState.devicesMetricMode
    val isWear = mode == MetricMode.WEAR

    // Sort devices by selected metric duration so the ring & carousel order matches the active mode
    val items = remember(uiState.devicesOverview, mode) {
        uiState.devicesOverview.sortedWith(
            compareByDescending<DeviceOverviewItem> { if (isWear) it.wearMs else it.musicMs }
                .thenByDescending { it.lastUsedAt }
        )
    }
    val totalMs = remember(items, mode) {
        items.sumOf { if (isWear) it.wearMs else it.musicMs }
    }

    var panoramaMode by rememberSaveable { mutableStateOf(false) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var showCompareSheet by rememberSaveable { mutableStateOf(false) }
    var focusedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()

    // Dismiss compare sheet if device count drops below 2
    LaunchedEffect(items.size) {
        if (items.size < 2 && showCompareSheet) {
            showCompareSheet = false
        }
    }

    // Preserve focused device identity across reorders / metric switches / list shrinking
    val itemIds = remember(items) { items.map { it.device.deviceId } }
    LaunchedEffect(itemIds) {
        if (itemIds.isEmpty()) {
            focusedDeviceId = null
        } else {
            val targetIdx = focusedDeviceId?.let { id -> itemIds.indexOf(id).takeIf { it >= 0 } } ?: 0
            if (pagerState.currentPage != targetIdx) {
                pagerState.scrollToPage(targetIdx)
            }
            focusedDeviceId = itemIds[targetIdx]
        }
    }
    LaunchedEffect(pagerState.currentPage, itemIds) {
        itemIds.getOrNull(pagerState.currentPage)?.let { focusedDeviceId = it }
    }

    BackHandler(enabled = showCompareSheet) { showCompareSheet = false }

    val activeItem = items.getOrNull(pagerState.currentPage.coerceIn(0, (items.size - 1).coerceAtLeast(0)))
    val activeAccent = activeItem?.let {
        DeviceAccentPalette.resolve(it.device.deviceId, it.device.accentColorHex, isLight)
    } ?: c.musicAccent

    val slices = remember(items, mode, isLight) {
        items.map { item ->
            DotRingSlice(
                deviceId = item.device.deviceId,
                label = item.device.displayName,
                durationMs = if (isWear) item.wearMs else item.musicMs,
                color = DeviceAccentPalette.resolve(item.device.deviceId, item.device.accentColorHex, isLight)
            )
        }
    }

    Box(modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 18.dp, bottom = 122.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            item(key = "header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "设备",
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    if (items.size >= 2) {
                        CircularIconButton(
                            icon = Icons.AutoMirrored.Rounded.CompareArrows,
                            contentDescription = "对比设备",
                            onClick = { showCompareSheet = true },
                            recordSource = false
                        )
                    }
                    if (items.isNotEmpty()) {
                        CircularIconButton(
                            icon = if (listMode) Icons.Rounded.ViewCarousel else Icons.Rounded.GridView,
                            contentDescription = if (listMode) "切换轮播视图" else "切换列表视图",
                            onClick = { listMode = !listMode },
                            recordSource = false
                        )
                    }
                    CircularIconButton(Icons.Rounded.Settings, "设置", onOpenSettings)
                }
            }

            // Compact dual-dimension toggle + ring display mode chip
            item(key = "controls") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlatSegmentedControl(
                        options = listOf("佩戴时长", "听歌时长"),
                        selectedIndex = mode.ordinal,
                        onSelect = { onMetricModeChange(MetricMode.entries[it]) },
                        modifier = Modifier.weight(1f)
                    )
                    if (items.size > 1 && !listMode) {
                        RingModeToggleChip(
                            panoramaMode = panoramaMode,
                            accentColor = activeAccent,
                            onClick = { panoramaMode = !panoramaMode }
                        )
                    }
                }
            }

            if (items.isEmpty()) {
                item(key = "empty") {
                    MatteCard(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Headphones,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(44.dp)
                            )
                            Text("暂无已记录的耳机", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "连接蓝牙或有线耳机后将自动建档，也可在「设置」中开启演示模式体验全景点阵效果。",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else if (!listMode) {
                // Centerpiece Radial Dot-Matrix Ring (directly inspired by video + tap-to-jump + panorama)
                item(key = "dot_ring") {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        RadialDotMatrixRing(
                            slices = slices,
                            selectedIndex = pagerState.currentPage,
                            totalDurationMs = totalMs,
                            centerSubtitle = if (isWear) "全部耳机使用时长" else "全部耳机听歌时长",
                            panoramaMode = panoramaMode,
                            onSelectIndex = { target ->
                                scope.launch { pagerState.animateScrollToPage(target) }
                            },
                            ringSize = 274.dp
                        )
                    }
                }

                // Horizontal Snap Carousel with ambient glowing device cards
                item(key = "carousel") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 42.dp),
                            pageSpacing = 14.dp,
                            beyondViewportPageCount = 2,
                            modifier = Modifier.fillMaxWidth()
                        ) { page ->
                            val item = items[page]
                            val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                                .let { abs(it).coerceIn(0f, 1f) }
                            val accent = DeviceAccentPalette.resolve(
                                item.device.deviceId,
                                item.device.accentColorHex,
                                isLight
                            )
                            val isConnected = uiState.activeState.isConnected &&
                                uiState.activeState.device?.deviceId == item.device.deviceId

                            GlowingDeviceCarouselCard(
                                item = item,
                                mode = mode,
                                accentColor = accent,
                                activeConnection = if (isConnected) uiState.activeState else null,
                                focusFactor = 1f - pageOffset,
                                onClick = { onOpenDevice(item.device.deviceId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val scale = lerp(0.92f, 1f, 1f - pageOffset)
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = lerp(0.64f, 1f, 1f - pageOffset)
                                    }
                            )
                        }

                        // Glowing Page Indicator Dots
                        if (items.size > 1) {
                            Spacer(Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items.forEachIndexed { idx, item ->
                                    val selected = idx == pagerState.currentPage
                                    val dotColor = DeviceAccentPalette.resolve(
                                        item.device.deviceId,
                                        item.device.accentColorHex,
                                        isLight
                                    )
                                    val width by animateDpAsState(
                                        targetValue = if (selected) 20.dp else 6.dp,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "dot_w"
                                    )
                                    val color by animateColorAsState(
                                        targetValue = if (selected) dotColor else c.textTertiary.copy(alpha = 0.45f),
                                        label = "dot_c"
                                    )
                                    Box(
                                        Modifier
                                            .size(width = width, height = 6.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .clickable {
                                                scope.launch { pagerState.animateScrollToPage(idx) }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                // Active Device Quick Insights Strip (practical upgrade below carousel!)
                if (activeItem != null) {
                    item(key = "active_insights") {
                        AnimatedContent(
                            targetState = activeItem to mode,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "active_insight_anim"
                        ) { (item, m) ->
                            val accent = DeviceAccentPalette.resolve(
                                item.device.deviceId,
                                item.device.accentColorHex,
                                isLight
                            )
                            val share = if (m == MetricMode.WEAR) item.wearSharePercent else item.musicSharePercent
                            val musicRatio = if (item.wearMs > 0L) {
                                (item.musicMs * 100.0 / item.wearMs).roundToInt().coerceIn(0, 100)
                            } else 0

                            MatteCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                onClick = { onOpenDevice(item.device.deviceId) }
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${item.device.displayName} · 速览",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text("查看详情", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    QuickStatPill(
                                        label = "占总时长",
                                        value = String.format(Locale.ROOT, "%.1f%%", share),
                                        accentColor = accent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    QuickStatPill(
                                        label = "听歌转化",
                                        value = "$musicRatio%",
                                        accentColor = c.musicAccent,
                                        modifier = Modifier.weight(1f)
                                    )
                                    QuickStatPill(
                                        label = "护耳安全",
                                        value = if (item.avgVolumeDb > 0f) "${item.safeVolumePercent.roundToInt()}%" else "—",
                                        accentColor = c.safeGreen,
                                        modifier = Modifier.weight(1f)
                                    )
                                    QuickStatPill(
                                        label = "累计使用",
                                        value = "${item.sessionCount}次",
                                        accentColor = c.textPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Quick List View Mode for power users with many headphones
                items(items, key = { it.device.deviceId }) { item ->
                    val accent = DeviceAccentPalette.resolve(
                        item.device.deviceId,
                        item.device.accentColorHex,
                        isLight
                    )
                    val primaryMs = if (isWear) item.wearMs else item.musicMs
                    val share = if (isWear) item.wearSharePercent else item.musicSharePercent
                    val isConnected = uiState.activeState.isConnected &&
                        uiState.activeState.device?.deviceId == item.device.deviceId

                    MatteCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        onClick = { onOpenDevice(item.device.deviceId) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DeviceVisual(
                                iconKey = item.device.iconKey,
                                photoPath = item.device.customPhotoPath,
                                accentColor = accent,
                                size = 54.dp,
                                cornerRadius = 15.dp
                            )
                            Column(Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        item.device.displayName,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 17.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isConnected) {
                                        DeviceBadge("已连接", live = true)
                                    }
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    formatRecentTimestamp(item.lastUsedAt),
                                    color = c.textSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                DurationText(primaryMs, numberSize = 20.sp, unitSize = 10.sp)
                                Text(
                                    String.format(Locale.ROOT, "%.1f%%", share),
                                    color = accent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        AccentProgressBar(fraction = (share / 100f).coerceIn(0f, 1f), accentColor = accent)
                    }
                }
            }
        }

        // Two-Device Side-by-Side Comparison Modal
        if (showCompareSheet && items.size >= 2) {
            DeviceCompareModal(
                items = items,
                isLight = isLight,
                onDismiss = { showCompareSheet = false }
            )
        }
    }
}

@Composable
private fun RingModeToggleChip(
    panoramaMode: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    Box(
        Modifier
            .height(44.dp)
            .clip(CircleShape)
            .background(
                if (panoramaMode) accentColor.copy(alpha = if (isLight) 0.16f else 0.24f)
                else c.innerSurface
            )
            .border(
                0.9.dp,
                if (panoramaMode) accentColor.copy(alpha = 0.55f) else c.borderHairline,
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (panoramaMode) "全景" else "聚焦",
            color = if (panoramaMode) accentColor else c.textSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Signature glowing carousel card inspired directly by the reference video:
 * Deep OLED dark glass body + rich bottom-edge radial ambient color glow + sparkle name badge +
 * device visual + crisp tabular duration + recent timestamp.
 */
@Composable
private fun GlowingDeviceCarouselCard(
    item: DeviceOverviewItem,
    mode: MetricMode,
    accentColor: Color,
    activeConnection: ActiveConnectionState?,
    focusFactor: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val recordSource = LocalRecordTapSource.current
    var boundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val primaryMs = if (mode == MetricMode.WEAR) item.wearMs else item.musicMs
    val secondaryMs = if (mode == MetricMode.WEAR) item.musicMs else item.wearMs
    val secondaryLabel = if (mode == MetricMode.WEAR) "听歌" else "佩戴"
    val share = if (mode == MetricMode.WEAR) item.wearSharePercent else item.musicSharePercent

    val shape = RoundedCornerShape(26.dp)
    val baseColor = if (isLight) Color(0xFFFFFFFF) else Color(0xFF101014)
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = lerp(0.08f, 0.17f, focusFactor)),
            accentColor.copy(alpha = lerp(0.14f, if (isLight) 0.42f else 0.56f, focusFactor))
        )
    )

    val pulseTransition = rememberInfiniteTransition(label = "live_dot")
    val livePulse by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse"
    )

    Box(
        modifier = modifier
            .height(216.dp)
            .onGloballyPositioned { boundsInRoot = it.boundsInRoot() }
            .clip(shape)
            .background(baseColor)
            .drawBehind {
                // Bottom ambient radial color bloom matching the video's iconic bottom glow!
                val glowRadius = size.width * 0.96f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = (if (isLight) 0.24f else 0.46f) * lerp(0.55f, 1f, focusFactor)),
                            accentColor.copy(alpha = (if (isLight) 0.08f else 0.16f) * lerp(0.55f, 1f, focusFactor)),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.62f, size.height * 1.12f),
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = Offset(size.width * 0.62f, size.height * 1.12f)
                )
                // Soft secondary highlight in bottom-left for richer mesh depth
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = (if (isLight) 0.12f else 0.24f) * focusFactor),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.16f, size.height * 1.06f),
                        radius = size.width * 0.58f
                    ),
                    radius = size.width * 0.58f,
                    center = Offset(size.width * 0.16f, size.height * 1.06f)
                )
            }
            .border(1.dp, borderBrush, shape)
            .clickable {
                boundsInRoot?.let { recordSource(TapSourceBounds(it, 26.dp)) }
                onClick()
            }
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Sparkle + Device Name + Live badge
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = item.device.displayName,
                    color = c.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeConnection != null) {
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(c.safeGreen.copy(alpha = if (isLight) 0.14f else 0.20f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Spacer(Modifier.size(6.dp).background(c.safeGreen.copy(alpha = livePulse), CircleShape))
                        val bat = activeConnection.batteryPercent?.takeIf { it in 0..100 }
                        Text(
                            text = if (bat != null) "$bat%" else "已连接",
                            color = c.safeGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    Text(
                        text = String.format(Locale.ROOT, "%.0f%%", share),
                        color = accentColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Middle Row: Device Icon / Custom Photo + compact dual-dimension badge
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DeviceVisual(
                    iconKey = item.device.iconKey,
                    photoPath = item.device.customPhotoPath,
                    accentColor = accentColor,
                    size = 64.dp,
                    cornerRadius = 18.dp
                )
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        Modifier
                            .clip(CircleShape)
                            .background(if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "$secondaryLabel ${deviceDuration(secondaryMs)}",
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        item.device.deviceType.caption,
                        color = c.textTertiary,
                        fontSize = 11.sp
                    )
                }
            }

            // Bottom Row: Big Duration + Recent timestamp
            Column {
                DurationText(
                    durationMs = primaryMs,
                    numberSize = 34.sp,
                    unitSize = 14.sp,
                    color = c.textPrimary,
                    mutedUnitColor = c.textPrimary.copy(alpha = 0.72f)
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = formatRecentTimestamp(item.lastUsedAt),
                    color = c.textSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickStatPill(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLight) Color.Black.copy(alpha = 0.035f) else Color.White.copy(alpha = 0.045f))
            .padding(horizontal = 8.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = accentColor, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = c.textSecondary, fontSize = 10.sp, maxLines = 1)
    }
}

/**
 * Practical EarStats-exclusive feature: Side-by-side comparison of any two headphones across
 * Wear Duration, Music Duration, Session Count, Active Days, Average dB, and Hearing Safety %.
 */
@Composable
private fun DeviceCompareModal(
    items: List<DeviceOverviewItem>,
    isLight: Boolean,
    onDismiss: () -> Unit
) {
    val c = LocalEarStatsColors.current
    var leftId by rememberSaveable { mutableStateOf(items.firstOrNull()?.device?.deviceId) }
    var rightId by rememberSaveable { mutableStateOf(items.getOrNull(1)?.device?.deviceId) }

    val left = items.firstOrNull { it.device.deviceId == leftId } ?: items.first()
    val right = items.firstOrNull { it.device.deviceId == rightId && it.device.deviceId != left.device.deviceId }
        ?: items.firstOrNull { it.device.deviceId != left.device.deviceId }
        ?: items.last()

    LaunchedEffect(left.device.deviceId, right.device.deviceId) {
        leftId = left.device.deviceId
        rightId = right.device.deviceId
    }

    val leftIdx = items.indexOfFirst { it.device.deviceId == left.device.deviceId }.coerceAtLeast(0)
    val rightIdx = items.indexOfFirst { it.device.deviceId == right.device.deviceId }.coerceAtLeast(0)
    val leftColor = DeviceAccentPalette.resolve(left.device.deviceId, left.device.accentColorHex, isLight)
    val rightColor = DeviceAccentPalette.resolve(right.device.deviceId, right.device.accentColorHex, isLight)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(interactionSource = null, indication = null, onClick = onDismiss)
            .padding(horizontal = 18.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center
    ) {
        MatteCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = null, indication = null) {},
            cornerRadius = 26.dp
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("耳机横向对比", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    LiquidGlassPillButton(text = "完成", onClick = onDismiss, accent = true)
                }

                // Selector chips for Left & Right devices (automatically swaps if picking the opposite device)
                CompareSelectorRow("设备 A", items, leftIdx, leftColor) { pickedIdx ->
                    val pickedId = items[pickedIdx].device.deviceId
                    if (pickedId == rightId) rightId = leftId
                    leftId = pickedId
                }
                CompareSelectorRow("设备 B", items, rightIdx, rightColor) { pickedIdx ->
                    val pickedId = items[pickedIdx].device.deviceId
                    if (pickedId == leftId) leftId = rightId
                    rightId = pickedId
                }

                // Side-by-side header
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompareDeviceBadge(left, leftColor, Modifier.weight(1f))
                    Text("VS", color = c.textTertiary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    CompareDeviceBadge(right, rightColor, Modifier.weight(1f))
                }

                CompareMetricRow(
                    title = "累计佩戴",
                    leftText = deviceDuration(left.wearMs),
                    rightText = deviceDuration(right.wearMs),
                    leftVal = left.wearMs.toFloat(),
                    rightVal = right.wearMs.toFloat(),
                    leftColor = leftColor,
                    rightColor = rightColor
                )
                CompareMetricRow(
                    title = "累计听歌",
                    leftText = deviceDuration(left.musicMs),
                    rightText = deviceDuration(right.musicMs),
                    leftVal = left.musicMs.toFloat(),
                    rightVal = right.musicMs.toFloat(),
                    leftColor = leftColor,
                    rightColor = rightColor
                )
                CompareMetricRow(
                    title = "使用次数",
                    leftText = "${left.sessionCount} 次",
                    rightText = "${right.sessionCount} 次",
                    leftVal = left.sessionCount.toFloat(),
                    rightVal = right.sessionCount.toFloat(),
                    leftColor = leftColor,
                    rightColor = rightColor
                )
                CompareMetricRow(
                    title = "活跃天数",
                    leftText = "${left.recordedDaysCount} 天",
                    rightText = "${right.recordedDaysCount} 天",
                    leftVal = left.recordedDaysCount.toFloat(),
                    rightVal = right.recordedDaysCount.toFloat(),
                    leftColor = leftColor,
                    rightColor = rightColor
                )
                CompareMetricRow(
                    title = "护耳安全 (<85dB)",
                    leftText = if (left.avgVolumeDb > 0f) "${left.safeVolumePercent.roundToInt()}%" else "—",
                    rightText = if (right.avgVolumeDb > 0f) "${right.safeVolumePercent.roundToInt()}%" else "—",
                    leftVal = left.safeVolumePercent,
                    rightVal = right.safeVolumePercent,
                    leftColor = leftColor,
                    rightColor = rightColor
                )
            }
        }
    }
}

@Composable
private fun CompareSelectorRow(
    label: String,
    items: List<DeviceOverviewItem>,
    selectedIdx: Int,
    accent: Color,
    onSelect: (Int) -> Unit
) {
    val c = LocalEarStatsColors.current
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(label, color = c.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items.forEachIndexed { idx, item ->
                val sel = idx == selectedIdx
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (sel) accent.copy(alpha = 0.22f) else c.innerSurface)
                        .border(0.8.dp, if (sel) accent else c.borderHairline, CircleShape)
                        .clickable { onSelect(idx) }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        item.device.displayName,
                        color = if (sel) c.textPrimary else c.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun CompareDeviceBadge(item: DeviceOverviewItem, color: Color, modifier: Modifier = Modifier) {
    val c = LocalEarStatsColors.current
    Row(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.12f))
            .border(0.8.dp, color.copy(alpha = 0.32f), RoundedCornerShape(14.dp))
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        DeviceVisual(
            iconKey = item.device.iconKey,
            photoPath = item.device.customPhotoPath,
            accentColor = color,
            size = 34.dp,
            cornerRadius = 10.dp
        )
        Text(
            item.device.displayName,
            color = c.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CompareMetricRow(
    title: String,
    leftText: String,
    rightText: String,
    leftVal: Float,
    rightVal: Float,
    leftColor: Color,
    rightColor: Color
) {
    val c = LocalEarStatsColors.current
    val maxV = maxOf(leftVal, rightVal, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(leftText, color = leftColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(title, color = c.textSecondary, fontSize = 11.sp)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(rightText, color = rightColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AccentProgressBar(
                fraction = (leftVal / maxV).coerceIn(0f, 1f),
                accentColor = leftColor,
                modifier = Modifier.weight(1f),
                height = 5.dp
            )
            AccentProgressBar(
                fraction = (rightVal / maxV).coerceIn(0f, 1f),
                accentColor = rightColor,
                modifier = Modifier.weight(1f),
                height = 5.dp
            )
        }
    }
}
