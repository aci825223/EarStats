package com.earstats.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.earstats.app.data.DevicePeriodDetailStats
import com.earstats.app.data.MetricMode
import com.earstats.app.diagnostics.GitHubIssuePayload
import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.tracking.LiveNotificationRenderer
import com.earstats.app.ui.MainViewModel
import com.earstats.app.ui.components.AmbientObsidianBackdrop
import com.earstats.app.ui.components.DeviceAccentPalette
import com.earstats.app.ui.components.CircularRevealShape
import com.earstats.app.ui.components.EarStatsLiquidBottomBar
import com.earstats.app.ui.components.GooeyPopupHostOverlay
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.LocalGooeyPopupHost
import com.earstats.app.ui.components.LocalRecordTapSource
import com.earstats.app.ui.components.RecentTracksDialog
import com.earstats.app.ui.components.TapSourceBounds
import com.earstats.app.ui.components.rememberGooeyPopupHostState
import com.earstats.app.ui.screens.BugReportScreen
import com.earstats.app.ui.screens.DeviceDetailScreen
import com.earstats.app.ui.screens.DevicesScreen
import com.earstats.app.ui.screens.OnboardingScreen
import com.earstats.app.ui.screens.SettingsSheet
import com.earstats.app.ui.screens.StatsScreen
import com.earstats.app.ui.screens.TodayScreen
import com.earstats.app.ui.theme.EarStatsTheme
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.io.File
import kotlin.math.pow

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()
    private var fromSettings by mutableStateOf(false)
    private var showRecentTracks by mutableStateOf(false)
    private var permissionVersion by mutableIntStateOf(0)
    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        permissionVersion++
        message(if (result.values.all { it }) "权限已授予" else "部分权限未授予，可在应用设置中调整")
        if (result.values.any { it }) {
            applyMonitorSetting(applicationContext, vm.uiState.value.settings.backgroundServiceEnabled)
        }
        vm.refreshNow()
    }

    override fun onResume() {
        super.onResume()
        permissionVersion++
        EarStatsMediaListenerService.requestRebindIfGranted(applicationContext)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleLaunchIntent(intent)
        setContent {
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            EarStatsTheme(uiState.settings.themeMode, uiState.settings.appThemeStyle) {
                val colors = LocalEarStatsColors.current
                val isLight = colors.isLight
                val animSpeed = uiState.settings.animationSpeed.coerceIn(0.4f, 1.5f)
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = isLight
                        isAppearanceLightNavigationBars = isLight
                    }
                }

                var rootSize by remember { mutableStateOf(IntSize.Zero) }
                // Source-rect stack ensuring strict "从哪来，回哪去" circular reveal symmetry:
                // opening locks the clicked card/button center; back gestures & back buttons NEVER overwrite it.
                var pendingSource by remember { mutableStateOf<TapSourceBounds?>(null) }
                var detailSource by remember { mutableStateOf<TapSourceBounds?>(null) }
                var bugReportSource by remember { mutableStateOf<TapSourceBounds?>(null) }
                var showBugReport by remember { mutableStateOf(false) }
                var onboardingExitCenter by remember { mutableStateOf<Offset?>(null) }

                val recordTapSource: (TapSourceBounds) -> Unit = remember {
                    { bounds -> pendingSource = bounds }
                }

                // First-install onboarding state with smooth circular reveal dismissal into the main app
                val needsOnboarding = !uiState.settings.onboardingCompleted
                val onboardingVisibility = remember { Animatable(if (needsOnboarding) 1f else 0f) }
                LaunchedEffect(needsOnboarding) {
                    val speedSq = animSpeed * animSpeed
                    if (!needsOnboarding) {
                        onboardingExitCenter = pendingSource?.rect?.center
                    }
                    onboardingVisibility.animateTo(
                        targetValue = if (needsOnboarding) 1f else 0f,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = 150f * speedSq
                        )
                    )
                }
                val onboardingP = onboardingVisibility.value.coerceIn(0f, 1f)

                val showDeviceDetail = !needsOnboarding && uiState.selectedDeviceId != null
                var cachedDetail by remember { mutableStateOf<DevicePeriodDetailStats?>(null) }
                val activeDeviceDetail = uiState.devicePeriodDetailStats?.takeIf {
                    it.device.deviceId == uiState.selectedDeviceId
                }
                if (activeDeviceDetail != null) {
                    cachedDetail = activeDeviceDetail
                } else if (uiState.selectedDeviceId != null) {
                    // Never show a different device's stale snapshot if the requested device is missing
                    cachedDetail = null
                }

                val displayedDetail = if (uiState.selectedDeviceId != null) activeDeviceDetail else cachedDetail
                var devicesAmbientTint by remember(colors.musicAccent) { mutableStateOf(colors.musicAccent) }
                val ambientTint = when (uiState.selectedTab) {
                    0 -> if (uiState.activeState.isConnected) colors.safeGreen else colors.dockAccent
                    1 -> if (uiState.metricMode == MetricMode.WEAR) colors.dockAccent else colors.musicAccent
                    2 -> devicesAmbientTint
                    else -> colors.musicAccent
                }

                val overlayProgress = remember { Animatable(0f) }
                LaunchedEffect(showDeviceDetail) {
                    val speedSq = animSpeed * animSpeed
                    if (showDeviceDetail) {
                        detailSource = pendingSource
                        overlayProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = 155f * speedSq
                            )
                        )
                    } else {
                        overlayProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.90f,
                                stiffness = 175f * speedSq
                            )
                        )
                        detailSource = null
                    }
                }

                val p = overlayProgress.value.coerceIn(0f, 1f)
                val bugReportProgress = remember { Animatable(0f) }
                LaunchedEffect(showBugReport) {
                    val speedSq = animSpeed * animSpeed
                    if (showBugReport) {
                        bugReportSource = pendingSource
                        bugReportProgress.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(
                                dampingRatio = 0.88f,
                                stiffness = 155f * speedSq
                            )
                        )
                    } else {
                        bugReportProgress.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(
                                dampingRatio = 0.90f,
                                stiffness = 175f * speedSq
                            )
                        )
                        bugReportSource = null
                    }
                }
                val bugP = bugReportProgress.value.coerceIn(0f, 1f)
                val mainBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val mainCardBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val secondaryScreenBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val secondaryCardBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val bugReportBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val onboardingBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val mainPopupHost = rememberGooeyPopupHostState()
                val detailPopupHost = rememberGooeyPopupHostState()

                LaunchedEffect(uiState.selectedTab, showDeviceDetail, showBugReport) {
                    mainPopupHost.dismiss()
                }
                LaunchedEffect(showDeviceDetail) {
                    if (!showDeviceDetail) detailPopupHost.dismiss()
                }

                BackHandler(enabled = showBugReport) { showBugReport = false }
                BackHandler(enabled = !showBugReport && showDeviceDetail) { vm.closeDeviceDetail() }
                BackHandler(enabled = !showBugReport && !needsOnboarding && fromSettings && uiState.selectedDeviceId == null) { finish() }

                CompositionLocalProvider(LocalRecordTapSource provides recordTapSource) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .onSizeChanged { rootSize = it }
                    ) {
                        val rootW = rootSize.width.coerceAtLeast(1).toFloat()
                        val rootH = rootSize.height.coerceAtLeast(1).toFloat()

                        // Primary layer: 4 tabs + Liquid Glass Bottom Bar (smooth uniform recede + subtle blur)
                        val bgFactor = maxOf(p, bugP, onboardingP)
                        val mainBlurDp = (bgFactor.pow(1.25f) * 14f).dp
                        Box(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val s = lerp(1f, 0.95f, bgFactor)
                                    scaleX = s
                                    scaleY = s
                                }
                                .then(if (bgFactor > 0.01f) Modifier.blur(mainBlurDp) else Modifier)
                        ) {
                            Box(Modifier.fillMaxSize().layerBackdrop(mainBackdrop)) {
                                AmbientObsidianBackdrop(
                                    background = colors.background,
                                    isLight = isLight,
                                    ambientTint = ambientTint,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(mainCardBackdrop)
                                )
                                CompositionLocalProvider(
                                    LocalGlassBackdrop provides mainCardBackdrop,
                                    LocalGooeyPopupHost provides mainPopupHost
                                ) {
                                    val page = Modifier
                                        .fillMaxSize()
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(
                                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                            )
                                        )
                                    val tabStiffness = 240f * animSpeed * animSpeed
                                    AnimatedContent(
                                        targetState = uiState.selectedTab,
                                        transitionSpec = {
                                            val dir = if (targetState >= initialState) 1 else -1
                                            val slideSpec = spring<IntOffset>(
                                                dampingRatio = 0.86f,
                                                stiffness = tabStiffness
                                            )
                                            val floatSpec = spring<Float>(
                                                dampingRatio = 0.90f,
                                                stiffness = tabStiffness * 0.95f
                                            )
                                            (slideInHorizontally(slideSpec) { w -> (w * 0.14f * dir).toInt() } +
                                                scaleIn(floatSpec, initialScale = 0.955f) +
                                                fadeIn(floatSpec)) togetherWith
                                                (slideOutHorizontally(slideSpec) { w -> (-w * 0.10f * dir).toInt() } +
                                                    scaleOut(floatSpec, targetScale = 0.965f) +
                                                    fadeOut(floatSpec))
                                        },
                                        label = "earstats_tab_transition"
                                    ) { tab ->
                                        when (tab) {
                                            0 -> TodayScreen(
                                                uiState = uiState,
                                                onOpenDevice = vm::openDeviceDetail,
                                                onShareSummary = ::shareReport,
                                                modifier = page,
                                                permissionVersion = permissionVersion,
                                                onSelectMood = vm::selectMood,
                                                onOpenRecentTracks = { showRecentTracks = true },
                                                onShareVinylPoster = ::shareVinylPosterFile,
                                                onConfirmNightDrift = { candidate ->
                                                    vm.confirmNightDrift(candidate) { ok ->
                                                        message(if (ok) "已按靠岸时间温柔收尾" else "记录无需调整")
                                                    }
                                                },
                                                onDismissNightDrift = {
                                                    vm.dismissNightDrift()
                                                    message("已保留完整佩戴记录")
                                                },
                                                onToast = ::message
                                            )
                                            1 -> StatsScreen(
                                                uiState, vm::setMetricMode, vm::setPeriod,
                                                vm::shiftPeriodOffset, vm::openDeviceDetail, page
                                            )
                                            2 -> DevicesScreen(
                                                uiState = uiState,
                                                onOpenDevice = vm::openDeviceDetail,
                                                onMetricModeChange = vm::setDevicesMetricMode,
                                                onActiveAccentChanged = { devicesAmbientTint = it },
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .windowInsetsPadding(
                                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                                                    )
                                            )
                                            3 -> SettingsSheet(
                                                settings = uiState.settings,
                                                vm = vm,
                                                onDismiss = null,
                                                onRequestPermissions = ::requestPermissionsFromSheet,
                                                onBatterySettings = ::openBatterySettings,
                                                onNotificationListenerSettings = ::openNotificationListenerSettings,
                                                onOpenBugReport = { showBugReport = true },
                                                permissionVersion = permissionVersion,
                                                modifier = page
                                            )
                                        }
                                    }
                                }
                            }
                            EarStatsLiquidBottomBar(
                                selectedTab = uiState.selectedTab,
                                onTabSelected = vm::selectTab,
                                backdrop = mainBackdrop,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
                            )
                            GooeyPopupHostOverlay(
                                hostState = mainPopupHost,
                                backdrop = mainBackdrop,
                                animationSpeed = animSpeed
                            )
                        }

                        // Secondary layer: Circular Diameter Reveal from tapped card center + progressive blur!
                        // Zero aspect-ratio squishing, silky symmetrical expand & contract ("从哪来，回哪去").
                        if (p > 0.004f) {
                            val center = detailSource?.rect?.center ?: Offset(rootW / 2f, rootH / 2f)
                            val maxR = CircularRevealShape.maxRadius(center, rootW, rootH)
                            val revealRadius = lerp(0f, maxR, p)
                            val secondaryBlurDp = ((1f - p).pow(1.35f) * 22f).dp

                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (p < 0.996f) {
                                            shape = CircularRevealShape(center, revealRadius)
                                            clip = true
                                        }
                                        transformOrigin = TransformOrigin(
                                            (center.x / rootW).coerceIn(0.05f, 0.95f),
                                            (center.y / rootH).coerceIn(0.05f, 0.95f)
                                        )
                                        val s = lerp(0.92f, 1f, p)
                                        scaleX = s
                                        scaleY = s
                                        alpha = (p * 1.45f).coerceIn(0f, 1f)
                                    }
                                    .then(if (p < 0.99f) Modifier.blur(secondaryBlurDp) else Modifier)
                            ) {
                                Box(Modifier.fillMaxSize().layerBackdrop(secondaryScreenBackdrop)) {
                                    AmbientObsidianBackdrop(
                                        background = colors.background,
                                        isLight = isLight,
                                        ambientTint = displayedDetail?.device?.let {
                                            DeviceAccentPalette.resolve(it.deviceId, it.accentColorHex, isLight)
                                        } ?: ambientTint,
                                        modifier = Modifier.fillMaxSize().layerBackdrop(secondaryCardBackdrop)
                                    )
                                    CompositionLocalProvider(
                                        LocalGlassBackdrop provides secondaryCardBackdrop,
                                        LocalGooeyPopupHost provides detailPopupHost
                                    ) {
                                        DeviceDetailScreen(
                                            stats = displayedDetail,
                                            onBack = { vm.closeDeviceDetail() },
                                            onPeriodChange = vm::setDeviceDetailPeriod,
                                            onShiftPeriod = vm::shiftDeviceDetailOffset,
                                            onMetricModeChange = vm::setDeviceDetailMetricMode,
                                            onShareDevice = ::shareDeviceReport,
                                            onUpdateDeviceProfile = { id, name, icon, type, hex, photo, onResult ->
                                                vm.updateDeviceProfile(id, name, icon, type, hex, photo, onResult)
                                            },
                                            onUpdateDeviceAccentColor = { id, hex, onResult ->
                                                vm.updateDeviceAccentColor(id, hex, onResult)
                                            },
                                            menuTriggerEnabled = p > 0.985f,
                                            modifier = Modifier.safeDrawingPadding(),
                                            animationSpeed = animSpeed
                                        )
                                    }
                                }
                                GooeyPopupHostOverlay(
                                    hostState = detailPopupHost,
                                    backdrop = secondaryScreenBackdrop,
                                    animationSpeed = animSpeed
                                )
                            }
                        }

                        // Bug Report & Diagnostics overlay (Circular Diameter Reveal from Settings button)
                        if (bugP > 0.004f) {
                            val center = bugReportSource?.rect?.center ?: Offset(rootW / 2f, rootH * 0.78f)
                            val maxR = CircularRevealShape.maxRadius(center, rootW, rootH)
                            val revealRadius = lerp(0f, maxR, bugP)
                            val bugBlurDp = ((1f - bugP).pow(1.35f) * 22f).dp

                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (bugP < 0.996f) {
                                            shape = CircularRevealShape(center, revealRadius)
                                            clip = true
                                        }
                                        transformOrigin = TransformOrigin(
                                            (center.x / rootW).coerceIn(0.05f, 0.95f),
                                            (center.y / rootH).coerceIn(0.05f, 0.95f)
                                        )
                                        val s = lerp(0.92f, 1f, bugP)
                                        scaleX = s
                                        scaleY = s
                                        alpha = (bugP * 1.45f).coerceIn(0f, 1f)
                                    }
                                    .then(if (bugP < 0.99f) Modifier.blur(bugBlurDp) else Modifier)
                            ) {
                                AmbientObsidianBackdrop(
                                    background = colors.background,
                                    isLight = isLight,
                                    ambientTint = ambientTint,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(bugReportBackdrop)
                                )
                                CompositionLocalProvider(LocalGlassBackdrop provides bugReportBackdrop) {
                                    BugReportScreen(
                                        uiState = uiState,
                                        onBack = { showBugReport = false },
                                        onSubmitGitHub = ::openGitHubBugIssue,
                                        onShareFile = ::shareDiagnosticReportFile,
                                        onCopyMarkdown = ::copyDiagnosticMarkdown,
                                        onToast = ::message,
                                        modifier = Modifier.safeDrawingPadding()
                                    )
                                }
                            }
                        }

                        if (showRecentTracks) {
                            CompositionLocalProvider(LocalGlassBackdrop provides mainBackdrop) {
                                RecentTracksDialog(
                                    tracks = uiState.recentTracks,
                                    activeDeviceName = uiState.activeState.device?.displayName,
                                    onCopyTrack = { text ->
                                        copyToClipboard("刚才那首", text)
                                        message("已复制：$text")
                                    },
                                    onDismiss = { showRecentTracks = false }
                                )
                            }
                        }

                        // First-install Liquid Glass Onboarding Wizard (circularly contracts away on finish)
                        if (needsOnboarding || onboardingP > 0.004f) {
                            val center = onboardingExitCenter ?: Offset(rootW / 2f, rootH * 0.88f)
                            val maxR = CircularRevealShape.maxRadius(center, rootW, rootH)
                            val revealRadius = lerp(0f, maxR, onboardingP)
                            val obBlurDp = ((1f - onboardingP).pow(1.35f) * 22f).dp

                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        if (onboardingP < 0.996f) {
                                            shape = CircularRevealShape(center, revealRadius)
                                            clip = true
                                        }
                                        val s = lerp(0.94f, 1f, onboardingP)
                                        scaleX = s
                                        scaleY = s
                                        alpha = (onboardingP * 1.4f).coerceIn(0f, 1f)
                                    }
                                    .then(if (onboardingP < 0.99f) Modifier.blur(obBlurDp) else Modifier)
                            ) {
                                AmbientObsidianBackdrop(
                                    background = colors.background,
                                    isLight = isLight,
                                    ambientTint = ambientTint,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(onboardingBackdrop)
                                )
                                CompositionLocalProvider(LocalGlassBackdrop provides onboardingBackdrop) {
                                    OnboardingScreen(
                                        settings = uiState.settings,
                                        vm = vm,
                                        onRequestPermissions = ::requestPermissionsFromSheet,
                                        onBatterySettings = ::openBatterySettings,
                                        onNotificationListenerSettings = ::openNotificationListenerSettings,
                                        onFinish = { vm.completeOnboarding() },
                                        modifier = Modifier.safeDrawingPadding(),
                                        permissionVersion = permissionVersion
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent)
    }

    private fun handleLaunchIntent(intent: Intent) {
        fromSettings = intent.getBooleanExtra("from_system_settings", false)
        if (intent.getBooleanExtra(LiveNotificationRenderer.EXTRA_OPEN_RECENT_TRACKS, false)) {
            vm.selectTab(0)
            showRecentTracks = true
            intent.removeExtra(LiveNotificationRenderer.EXTRA_OPEN_RECENT_TRACKS)
        }
        intent.getStringExtra(LiveNotificationRenderer.EXTRA_OPEN_DEVICE_ID)?.takeIf { it.isNotBlank() }?.let { devId ->
            vm.openDeviceDetail(devId)
            intent.removeExtra(LiveNotificationRenderer.EXTRA_OPEN_DEVICE_ID)
        }
    }

    private fun requestPermissionsFromSheet() {
        permissionVersion++
        val needed = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (needed.isEmpty()) message("所需权限已授予") else permissions.launch(needed.toTypedArray())
    }

    private fun openNotificationListenerSettings() {
        permissionVersion++
        if (!open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))) message("无法打开通知使用权设置")
    }

    private fun openBatterySettings() {
        permissionVersion++
        if (getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)) {
            message("已忽略电池优化")
            return
        }
        if (!open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))) &&
            !open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        ) {
            message("无法打开电池优化设置")
        }
    }

    private fun shareDeviceReport(deviceId: String) {
        val report = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, vm.exportDeviceSummaryText(deviceId))
        if (!open(Intent.createChooser(report, "分享设备聆听报告"))) message("没有可用的分享应用")
    }

    private fun openGitHubBugIssue(payload: GitHubIssuePayload) {
        if (payload.wasTruncatedForUrl) {
            copyToClipboard("EarStats 完整诊断报告", payload.fullMarkdown)
            message("日志较长，完整版已复制到剪贴板，正在打开 GitHub Issues")
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(payload.url))
        if (!open(intent)) {
            copyToClipboard("EarStats 完整诊断报告", payload.fullMarkdown)
            message("未找到浏览器，完整报告已复制到剪贴板")
        }
    }

    private fun shareDiagnosticReportFile(file: File) {
        val uri = runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            message("无法创建诊断文件分享链接")
            return
        }
        val share = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "EarStats 诊断日志反馈")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!open(Intent.createChooser(share, "分享 EarStats 诊断报告"))) {
            message("没有可用的分享应用")
        }
    }

    private fun shareVinylPosterFile(file: File) {
        val uri = runCatching {
            FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        }.getOrNull()
        if (uri == null) {
            message("无法创建海报分享链接")
            return
        }
        val share = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_SUBJECT, "耳迹 · 今日声纹唱片")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (!open(Intent.createChooser(share, "分享今日声纹唱片"))) {
            message("没有可用的分享应用")
        }
    }

    private fun copyDiagnosticMarkdown(markdown: String) {
        copyToClipboard("EarStats 诊断报告", markdown)
        message("完整诊断报告已复制到剪贴板")
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun shareReport() {
        val report = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, vm.exportSummaryText())
        if (!open(Intent.createChooser(report, "分享聆听报告"))) message("没有可用的分享应用")
    }

    private fun open(intent: Intent): Boolean = try {
        startActivity(intent); true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun message(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
