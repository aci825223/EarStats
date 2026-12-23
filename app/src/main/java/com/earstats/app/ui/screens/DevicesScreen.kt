package com.earstats.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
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
import com.earstats.app.ui.components.AcousticParticleNebula
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.DeviceAccentPalette
import com.earstats.app.ui.components.DeviceVisual
import com.earstats.app.ui.components.DotRingSlice
import com.earstats.app.ui.components.DurationText
import com.earstats.app.ui.components.GooeyMenuAlignment
import com.earstats.app.ui.components.GooeyMenuItem
import com.earstats.app.ui.components.GooeyPopupTriggerAnchor
import com.earstats.app.ui.components.LiquidGlassBadge
import com.earstats.app.ui.components.LiquidGlassChip
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.LocalRecordTapSource
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.components.NebulaMode
import com.earstats.app.ui.components.RadialDotMatrixRing
import com.earstats.app.ui.components.RollingDurationText
import com.earstats.app.ui.components.TapSourceBounds
import com.earstats.app.ui.theme.EarStatsFonts
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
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
    LiquidGlassBadge(
        text = label,
        accentColor = if (live) c.safeGreen else null
    )
}

/**
 * EarStats 2.0 Cinema-Grade Devices Showcase:
 * Pure OLED gallery framing with zero header clutter — the first screen presents ONLY the calm
 * editorial "设备" title, the expansive 276-dot live-finger-synced Radial Dot Matrix Ring, and the
 * square-ish aurora-lit 3D hardware carousel. Below the fold lives the telemetry insight strip.
 */
@Composable
fun DevicesScreen(
    uiState: MainUiState,
    onOpenDevice: (String) -> Unit,
    onMetricModeChange: (MetricMode) -> Unit,
    onActiveAccentChanged: (Color) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c.isLight
    val mode = uiState.devicesMetricMode
    val isWear = mode == MetricMode.WEAR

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
    var nebulaHeroMode by rememberSaveable { mutableStateOf(true) }
    var listMode by rememberSaveable { mutableStateOf(false) }
    var showCompareSheet by rememberSaveable { mutableStateOf(false) }
    var focusedDeviceId by rememberSaveable { mutableStateOf<String?>(null) }

    val pagerState = rememberPagerState(initialPage = 0, pageCount = { items.size.coerceAtLeast(1) })
    val scope = rememberCoroutineScope()
    val latestItems by rememberUpdatedState(items)

    LaunchedEffect(items.size) {
        if (items.size < 2 && showCompareSheet) showCompareSheet = false
    }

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
    val continuousPage = pagerState.currentPage + pagerState.currentPageOffsetFraction
    val deviceAccents = remember(items, isLight) {
        items.map { DeviceAccentPalette.resolve(it.device.deviceId, it.device.accentColorHex, isLight) }
    }
    val activeAccent = if (deviceAccents.isEmpty()) {
        c.musicAccent
    } else {
        val clamped = continuousPage.coerceIn(0f, (deviceAccents.size - 1).toFloat())
        val lo = clamped.toInt().coerceIn(0, deviceAccents.lastIndex)
        val hi = (lo + 1).coerceIn(0, deviceAccents.lastIndex)
        val frac = (clamped - lo).coerceIn(0f, 1f)
        lerpColor(deviceAccents[lo], deviceAccents[hi], frac)
    }

    LaunchedEffect(activeAccent) {
        onActiveAccentChanged(activeAccent)
    }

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

    val listState = rememberLazyListState()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    Box(modifier.fillMaxSize()) {
        // Full-bleed edge-to-edge immersive aurora + expansive 340-star 3D galaxy right behind
        // the status bar, header, hero readout, and upper carousel — ZERO top/bottom cut seams!
        if (items.isNotEmpty() && !listMode) {
            AcousticParticleNebula(
                accentColor = activeAccent,
                swipeProgress = continuousPage,
                mode = NebulaMode.ORBITAL_HALO,
                showStars = nebulaHeroMode,
                starCenterYFraction = 0.48f,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.76f)
                    .graphicsLayer {
                        val scrollPx = if (listState.firstVisibleItemIndex == 0) {
                            listState.firstVisibleItemScrollOffset.toFloat()
                        } else {
                            900f
                        }
                        translationY = -scrollPx * 0.34f
                        alpha = (1f - scrollPx / 780f).coerceIn(0f, 1f)
                    }
            )
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = statusTop + 14.dp, bottom = 122.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Ultra-clean editorial header (no redundant settings gear or bulky segmented control!)
            item(key = "header") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "设备",
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    // Whisper-light dual-dimension optical glass chip
                    CompactModePill(
                        mode = mode,
                        accentColor = activeAccent,
                        onToggle = {
                            onMetricModeChange(if (isWear) MetricMode.MUSIC else MetricMode.WEAR)
                        }
                    )
                    // FlClash-style gooey droplet quick device picker (`v` button)
                    if (items.size >= 2 && !listMode) {
                        GooeyPopupTriggerAnchor(triggerId = "devices_quick_picker") { openMenu, _ ->
                            CircularIconButton(
                                icon = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "快速选择耳机",
                                onClick = {
                                    val pickerItems = items.mapIndexed { idx, item ->
                                        val dot = DeviceAccentPalette.resolve(
                                            item.device.deviceId,
                                            item.device.accentColorHex,
                                            isLight
                                        )
                                        val dur = if (isWear) item.wearMs else item.musicMs
                                        val targetDeviceId = item.device.deviceId
                                        GooeyMenuItem(
                                            id = "pick_$targetDeviceId",
                                            label = item.device.displayName,
                                            subtitle = deviceDuration(dur),
                                            accentDot = dot,
                                            selected = idx == pagerState.currentPage,
                                            onClick = {
                                                val liveIdx = latestItems.indexOfFirst { it.device.deviceId == targetDeviceId }
                                                if (liveIdx >= 0) {
                                                    scope.launch { pagerState.animateScrollToPage(liveIdx) }
                                                }
                                            }
                                        )
                                    }
                                    openMenu(
                                        pickerItems,
                                        Icons.Rounded.KeyboardArrowDown,
                                        c.textPrimary,
                                        null,
                                        GooeyMenuAlignment.End
                                    )
                                },
                                recordSource = false
                            )
                        }
                    }
                    // FlClash-style gooey droplet action menu (`⋮` button with cascading submenus)
                    if (items.isNotEmpty()) {
                        GooeyPopupTriggerAnchor(triggerId = "devices_more_menu") { openMenu, _ ->
                            CircularIconButton(
                                icon = Icons.Rounded.MoreVert,
                                contentDescription = "更多设备选项",
                                onClick = {
                                    val menuItems = buildList {
                                        add(
                                            GooeyMenuItem(
                                                id = "metric_submenu",
                                                label = "统计维度",
                                                subtitle = if (isWear) "当前：佩戴时长" else "当前：听歌时长",
                                                icon = Icons.Rounded.Tune,
                                                submenuTitle = "统计维度",
                                                submenuItems = listOf(
                                                    GooeyMenuItem(
                                                        id = "metric_wear",
                                                        label = "佩戴时长",
                                                        icon = Icons.Rounded.Headphones,
                                                        selected = isWear,
                                                        onClick = { onMetricModeChange(MetricMode.WEAR) }
                                                    ),
                                                    GooeyMenuItem(
                                                        id = "metric_music",
                                                        label = "听歌时长",
                                                        icon = Icons.Rounded.MusicNote,
                                                        selected = !isWear,
                                                        onClick = { onMetricModeChange(MetricMode.MUSIC) }
                                                    )
                                                )
                                            )
                                        )
                                        if (!listMode) {
                                            add(
                                                GooeyMenuItem(
                                                    id = "ring_style_submenu",
                                                    label = "星环风格",
                                                    subtitle = if (panoramaMode) "当前：全景配色" else "当前：单设备聚焦",
                                                    icon = Icons.Rounded.AutoAwesome,
                                                    submenuTitle = "星环风格",
                                                    submenuItems = listOf(
                                                        GooeyMenuItem(
                                                            id = "ring_focus",
                                                            label = "单设备聚焦",
                                                            subtitle = "随滑动聚光点亮当前耳机",
                                                            selected = !panoramaMode,
                                                            onClick = { panoramaMode = false }
                                                        ),
                                                        GooeyMenuItem(
                                                            id = "ring_panorama",
                                                            label = "全景配色",
                                                            subtitle = "同时点亮全部耳机占比切片",
                                                            selected = panoramaMode,
                                                            onClick = { panoramaMode = true }
                                                        )
                                                    )
                                                )
                                            )
                                        }
                                        add(
                                            GooeyMenuItem(
                                                id = "toggle_hero_visual",
                                                label = if (nebulaHeroMode) "切换为点阵星环" else "切换为星尘云",
                                                icon = Icons.Rounded.AutoAwesome,
                                                onClick = { nebulaHeroMode = !nebulaHeroMode }
                                            )
                                        )
                                        add(
                                            GooeyMenuItem(
                                                id = "toggle_view_mode",
                                                label = if (listMode) "切换为轮播画廊" else "切换为列表视图",
                                                icon = if (listMode) Icons.Rounded.ViewCarousel else Icons.Rounded.GridView,
                                                onClick = { listMode = !listMode }
                                            )
                                        )
                                        if (items.size >= 2) {
                                            add(
                                                GooeyMenuItem(
                                                    id = "compare_devices",
                                                    label = "对比两副耳机",
                                                    icon = Icons.AutoMirrored.Rounded.CompareArrows,
                                                    runImmediately = false,
                                                    onClick = {
                                                        if (latestItems.size >= 2) showCompareSheet = true
                                                    }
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
                }
            }

            if (items.isEmpty()) {
                item(key = "empty") {
                    MatteCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 24.dp),
                        cornerRadius = 26.dp
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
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
                                "连接蓝牙或有线耳机后将自动建档，也可在「设置」中开启演示模式立即预览点阵光环效果。",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            } else if (!listMode) {
                // Hero Stage 1: Clean single hero (NEVER stack two visualizers on top of each other!)
                // Default: Pure airy 3D micro-starlight cloud + rolling total duration; tap center or menu to switch cleanly to Precision 276-Dot Ring!
                item(key = "constellation_ring") {
                    val themeStyle = LocalEarStatsThemeStyle.current
                    val numFont = when (themeStyle) {
                        com.earstats.app.data.AppThemeStyle.LUMEN,
                        com.earstats.app.data.AppThemeStyle.NOCTURNE -> EarStatsFonts.OutfitDisplay
                        com.earstats.app.data.AppThemeStyle.PAPER -> EarStatsFonts.NotoSerif
                        com.earstats.app.data.AppThemeStyle.CLASSIC -> null
                    }
                    AnimatedContent(
                        targetState = nebulaHeroMode,
                        transitionSpec = {
                            (fadeIn(tween(340)) + scaleIn(tween(340), initialScale = 0.94f)) togetherWith
                                (fadeOut(tween(240)) + scaleOut(tween(240), targetScale = 0.94f))
                        },
                        label = "devices_hero_switch"
                    ) { showNebula ->
                        if (showNebula) {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(296.dp)
                                    .clickable(interactionSource = null, indication = null) {
                                        nebulaHeroMode = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    RollingDurationText(
                                        durationMs = totalMs,
                                        numberSize = 44.sp,
                                        unitSize = 16.sp,
                                        color = c.textPrimary,
                                        mutedUnitColor = c.textSecondary,
                                        numberFontFamily = numFont,
                                        numberWeight = if (numFont != null) FontWeight.Light else FontWeight.Bold,
                                        unitWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = if (isWear) "全部耳机使用时长 · 点按切换星环" else "全部耳机听歌时长 · 点按切换星环",
                                        color = c.textSecondary.copy(alpha = 0.82f),
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        } else {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp, bottom = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                RadialDotMatrixRing(
                                    slices = slices,
                                    selectedIndex = pagerState.currentPage,
                                    continuousPage = continuousPage,
                                    totalDurationMs = totalMs,
                                    centerSubtitle = if (isWear) "全部耳机使用时长" else "全部耳机听歌时长",
                                    panoramaMode = panoramaMode,
                                    onSelectIndex = { target ->
                                        scope.launch { pagerState.animateScrollToPage(target) }
                                    },
                                    onTogglePanorama = { panoramaMode = !panoramaMode },
                                    ringSize = 300.dp
                                )
                            }
                        }
                    }
                }

                // Hero Stage 2: Square-ish Aurora-Lit 3D Hardware Carousel
                item(key = "aurora_carousel") {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        HorizontalPager(
                            state = pagerState,
                            contentPadding = PaddingValues(horizontal = 52.dp),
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

                            AuroraHardwareCarouselCard(
                                item = item,
                                mode = mode,
                                accentColor = accent,
                                activeConnection = if (isConnected) uiState.activeState else null,
                                focusFactor = 1f - pageOffset,
                                onClick = { onOpenDevice(item.device.deviceId) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .graphicsLayer {
                                        val scale = lerp(0.91f, 1f, 1f - pageOffset)
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = lerp(0.56f, 1f, 1f - pageOffset)
                                    }
                            )
                        }

                        // Minimal luminous page dots directly beneath the carousel
                        if (items.size > 1) {
                            Spacer(Modifier.height(16.dp))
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
                                        targetValue = if (selected) 18.dp else 6.dp,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "page_dot_w"
                                    )
                                    val color by animateColorAsState(
                                        targetValue = if (selected) dotColor else c.textTertiary.copy(alpha = 0.42f),
                                        label = "page_dot_c"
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

                // Below-the-fold Telemetry Insight Card (keeps first screen 100% pure cinema!)
                if (activeItem != null) {
                    item(key = "telemetry_footer") {
                        Spacer(Modifier.height(14.dp))
                        AnimatedContent(
                            targetState = activeItem to mode,
                            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                            label = "device_telemetry_anim"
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
                            val secondaryLabel = if (m == MetricMode.WEAR) "累计听歌" else "累计佩戴"
                            val secondaryMs = if (m == MetricMode.WEAR) item.musicMs else item.wearMs

                            MatteCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                onClick = { onOpenDevice(item.device.deviceId) },
                                cornerRadius = 22.dp
                            ) {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "${item.device.displayName} · 深度数据",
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
                                    TelemetryChip("占全部", String.format(Locale.ROOT, "%.1f%%", share), accent, Modifier.weight(1f))
                                    TelemetryChip(secondaryLabel, deviceDuration(secondaryMs), c.textPrimary, Modifier.weight(1f))
                                    TelemetryChip("听歌转化", "$musicRatio%", c.musicAccent, Modifier.weight(1f))
                                    TelemetryChip(
                                        "安全参考",
                                        if (item.avgVolumeDb > 0f) "${item.safeVolumePercent.roundToInt()}%" else "—",
                                        c.safeGreen,
                                        Modifier.weight(1f)
                                    )
                                }
                                if (items.size > 1) {
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "提示：轻点上方点阵中央可切换「全景配色」，轻点任意扇区可快速定位设备",
                                        color = c.textTertiary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Clean Obsidian List View Mode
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
                        onClick = { onOpenDevice(item.device.deviceId) },
                        ambientGlow = accent,
                        cornerRadius = 22.dp
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            DeviceVisual(
                                iconKey = item.device.iconKey,
                                photoPath = item.device.customPhotoPath,
                                accentColor = accent,
                                size = 56.dp,
                                framed = false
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
                                    if (isConnected) DeviceBadge("已连接", live = true)
                                }
                                Spacer(Modifier.height(3.dp))
                                Text(formatRecentTimestamp(item.lastUsedAt), color = c.textSecondary, fontSize = 11.sp)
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
private fun CompactModePill(
    mode: MetricMode,
    accentColor: Color,
    onToggle: () -> Unit
) {
    val c = LocalEarStatsColors.current
    LiquidGlassChip(
        onClick = onToggle,
        accentColor = accentColor,
        height = 36.dp,
        horizontalPadding = 12.dp
    ) {
        Spacer(Modifier.size(6.dp).background(accentColor, CircleShape))
        Text(
            text = if (mode == MetricMode.WEAR) "佩戴" else "听歌",
            color = c.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Museum-grade Liquid Glass Aurora Hardware Card:
 * Near-square sculpted optical glass squircle (`236.dp`) combining bilalgursen/liquid-glass bezel
 * refraction with silky multi-stop atmospheric nebula wash, free-floating 3D hardware render,
 * elastic press feedback, and sculptural duration typography.
 */
@Composable
private fun AuroraHardwareCarouselCard(
    item: DeviceOverviewItem,
    mode: MetricMode,
    accentColor: Color,
    activeConnection: ActiveConnectionState?,
    focusFactor: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c.isLight
    val backdrop = LocalGlassBackdrop.current
    val recordSource = LocalRecordTapSource.current
    var boundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.982f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "aurora_card_press"
    )

    val primaryMs = if (mode == MetricMode.WEAR) item.wearMs else item.musicMs
    val shape = remember { RoundedCornerShape(28.dp) }
    val baseColor = if (isLight) Color(0xFFFFFFFF).copy(alpha = 0.80f) else Color(0xFF16171E).copy(alpha = 0.68f)
    val borderBrush = remember(isLight, accentColor, focusFactor) {
        Brush.linearGradient(
            colors = listOf(
                if (isLight) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = lerp(0.14f, 0.28f, focusFactor)),
                if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.06f),
                accentColor.copy(alpha = lerp(0.20f, if (isLight) 0.42f else 0.58f, focusFactor))
            )
        )
    }

    val surfaceMod = Modifier
        .shadow(
            elevation = if (isLight) 10.dp else 14.dp,
            shape = shape,
            ambientColor = Color.Black.copy(alpha = if (isLight) 0.09f else 0.42f),
            spotColor = Color.Black.copy(alpha = if (isLight) 0.11f else 0.46f)
        )
        .clip(shape)
        .drawWithCache {
            val catchlight = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (isLight) 0.30f else 0.09f),
                0.30f to Color.Transparent
            )
            val nebula = Brush.verticalGradient(
                0.0f to Color.Transparent,
                0.46f to Color.Transparent,
                0.78f to accentColor.copy(alpha = (if (isLight) 0.12f else 0.24f) * lerp(0.55f, 1f, focusFactor)),
                1.0f to accentColor.copy(alpha = (if (isLight) 0.24f else 0.48f) * lerp(0.55f, 1f, focusFactor))
            )
            val r1 = (size.width * 0.92f).coerceAtLeast(1f)
            val c1 = Offset(size.width * 0.72f, size.height * 1.06f)
            val bloom1 = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = (if (isLight) 0.20f else 0.44f) * focusFactor),
                    accentColor.copy(alpha = (if (isLight) 0.06f else 0.12f) * focusFactor),
                    Color.Transparent
                ),
                center = c1,
                radius = r1
            )
            val r2 = (size.width * 0.62f).coerceAtLeast(1f)
            val c2 = Offset(size.width * 0.18f, size.height * 1.05f)
            val bloom2 = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = (if (isLight) 0.12f else 0.28f) * focusFactor),
                    Color.Transparent
                ),
                center = c2,
                radius = r2
            )
            onDrawBehind {
                drawRect(baseColor)
                drawRect(brush = catchlight)
                drawRect(brush = nebula)
                drawCircle(brush = bloom1, radius = r1, center = c1)
                drawCircle(brush = bloom2, radius = r2, center = c2)
            }
        }

    Box(
        modifier = modifier
            .height(236.dp)
            .onGloballyPositioned { boundsInRoot = it.boundsInRoot() }
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .then(surfaceMod)
            .border(1.dp, borderBrush, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null
            ) {
                boundsInRoot?.let { recordSource(TapSourceBounds(it, 28.dp)) }
                onClick()
            }
            .padding(horizontal = 22.dp, vertical = 20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Crisp 4-point sparkle + Device Name (+ live pulse badge only when connected)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = c.textSecondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = item.device.displayName,
                    color = c.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeConnection != null) {
                    val pulseTransition = rememberInfiniteTransition(label = "live_conn_dot")
                    val livePulseState = pulseTransition.animateFloat(
                        initialValue = 0.45f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                        label = "pulse"
                    )
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(c.safeGreen.copy(alpha = if (isLight) 0.14f else 0.22f))
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Spacer(
                            Modifier
                                .size(6.dp)
                                .graphicsLayer { alpha = livePulseState.value }
                                .background(c.safeGreen, CircleShape)
                        )
                        val bat = activeConnection.batteryPercent?.takeIf { it in 0..100 }
                        Text(
                            text = if (bat != null) "$bat%" else "LIVE",
                            color = c.safeGreen,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Middle: Free-floating 3D studio-lit hardware render (no boxy border trapping the object!)
            DeviceVisual(
                iconKey = item.device.iconKey,
                photoPath = item.device.customPhotoPath,
                accentColor = accentColor,
                size = 78.dp,
                cornerRadius = 20.dp,
                framed = false
            )

            // Bottom: Sculptural tabular duration + calm timestamp
            Column {
                DurationText(
                    durationMs = primaryMs,
                    numberSize = 35.sp,
                    unitSize = 15.sp,
                    color = c.textPrimary,
                    mutedUnitColor = c.textPrimary.copy(alpha = 0.78f)
                )
                Spacer(Modifier.height(4.dp))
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
private fun TelemetryChip(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c.isLight
    val shape = RoundedCornerShape(14.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (isLight) Color.Black.copy(alpha = 0.038f) else Color(0xFF0A0B0F).copy(alpha = 0.56f))
            .border(
                0.75.dp,
                if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f),
                shape
            )
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, color = accentColor, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, color = c.textSecondary, fontSize = 10.sp, maxLines = 1)
    }
}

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
            .background(Color.Black.copy(alpha = 0.68f))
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

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompareDeviceBadge(left, leftColor, Modifier.weight(1f))
                    Text("VS", color = c.textTertiary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    CompareDeviceBadge(right, rightColor, Modifier.weight(1f))
                }

                CompareMetricRow("累计佩戴", deviceDuration(left.wearMs), deviceDuration(right.wearMs), left.wearMs.toFloat(), right.wearMs.toFloat(), leftColor, rightColor)
                CompareMetricRow("累计听歌", deviceDuration(left.musicMs), deviceDuration(right.musicMs), left.musicMs.toFloat(), right.musicMs.toFloat(), leftColor, rightColor)
                CompareMetricRow("使用次数", "${left.sessionCount} 次", "${right.sessionCount} 次", left.sessionCount.toFloat(), right.sessionCount.toFloat(), leftColor, rightColor)
                CompareMetricRow("活跃天数", "${left.recordedDaysCount} 天", "${right.recordedDaysCount} 天", left.recordedDaysCount.toFloat(), right.recordedDaysCount.toFloat(), leftColor, rightColor)
                CompareMetricRow(
                    "音量安全参考 (<85dB)",
                    if (left.avgVolumeDb > 0f) "${left.safeVolumePercent.roundToInt()}%" else "—",
                    if (right.avgVolumeDb > 0f) "${right.safeVolumePercent.roundToInt()}%" else "—",
                    left.safeVolumePercent,
                    right.safeVolumePercent,
                    leftColor,
                    rightColor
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
                LiquidGlassChip(
                    onClick = { onSelect(idx) },
                    selected = sel,
                    accentColor = accent,
                    height = 30.dp,
                    horizontalPadding = 10.dp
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
            size = 36.dp,
            framed = false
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
