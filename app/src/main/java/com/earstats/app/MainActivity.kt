package com.earstats.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
import com.earstats.app.ui.MainViewModel
import com.earstats.app.ui.components.CircularRevealShape
import com.earstats.app.ui.components.EarStatsLiquidBottomBar
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.LocalRecordTapSource
import com.earstats.app.ui.components.TapSourceBounds
import com.earstats.app.ui.screens.DeviceDetailScreen
import com.earstats.app.ui.screens.DevicesScreen
import com.earstats.app.ui.screens.OnboardingScreen
import com.earstats.app.ui.screens.SettingsSheet
import com.earstats.app.ui.screens.StatsScreen
import com.earstats.app.ui.screens.TodayScreen
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.EarStatsTheme
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlin.math.pow

private enum class SecondaryRoute { NONE, DEVICE_DETAIL, SETTINGS }

class MainActivity : ComponentActivity() {
    private val vm by viewModels<MainViewModel>()
    private var fromSettings by mutableStateOf(false)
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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        fromSettings = intent.getBooleanExtra("from_system_settings", false)
        setContent {
            val uiState by vm.uiState.collectAsStateWithLifecycle()
            var showSettingsPage by rememberSaveable { mutableStateOf(false) }
            EarStatsTheme(uiState.settings.themeMode) {
                val colors = LocalEarStatsColors.current
                val isLight = colors == EarStatsLightColors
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
                var settingsSource by remember { mutableStateOf<TapSourceBounds?>(null) }
                var detailSource by remember { mutableStateOf<TapSourceBounds?>(null) }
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

                val targetRoute = when {
                    needsOnboarding -> SecondaryRoute.NONE
                    showSettingsPage -> SecondaryRoute.SETTINGS
                    uiState.selectedDeviceId != null -> SecondaryRoute.DEVICE_DETAIL
                    else -> SecondaryRoute.NONE
                }
                var renderedRoute by remember { mutableStateOf(SecondaryRoute.NONE) }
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

                val overlayProgress = remember { Animatable(0f) }
                LaunchedEffect(targetRoute) {
                    val speedSq = animSpeed * animSpeed
                    if (targetRoute != SecondaryRoute.NONE) {
                        when (targetRoute) {
                            SecondaryRoute.SETTINGS -> settingsSource = pendingSource
                            SecondaryRoute.DEVICE_DETAIL -> detailSource = pendingSource
                            SecondaryRoute.NONE -> Unit
                        }
                        renderedRoute = targetRoute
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
                        renderedRoute = SecondaryRoute.NONE
                    }
                }

                val p = overlayProgress.value.coerceIn(0f, 1f)
                val activeSource = when (renderedRoute) {
                    SecondaryRoute.SETTINGS -> settingsSource
                    SecondaryRoute.DEVICE_DETAIL -> detailSource
                    SecondaryRoute.NONE -> null
                }

                val mainBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val mainCardBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val secondaryCardBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val onboardingBackdrop = rememberLayerBackdrop { drawRect(colors.background); drawContent() }
                val openSettings = { showSettingsPage = true }

                BackHandler(enabled = !needsOnboarding && showSettingsPage) { showSettingsPage = false }
                BackHandler(enabled = !needsOnboarding && !showSettingsPage && uiState.selectedDeviceId != null) { vm.closeDeviceDetail() }
                BackHandler(enabled = !needsOnboarding && fromSettings && !showSettingsPage && uiState.selectedDeviceId == null) { finish() }

                CompositionLocalProvider(LocalRecordTapSource provides recordTapSource) {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(colors.background)
                            .onSizeChanged { rootSize = it }
                    ) {
                        val rootW = rootSize.width.coerceAtLeast(1).toFloat()
                        val rootH = rootSize.height.coerceAtLeast(1).toFloat()

                        // Primary layer: 3 tabs + Liquid Glass Bottom Bar (smooth uniform recede + subtle blur)
                        val bgFactor = maxOf(p, onboardingP)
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
                                DraftingGridBackground(
                                    background = colors.background,
                                    isLight = isLight,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(mainCardBackdrop)
                                )
                                CompositionLocalProvider(LocalGlassBackdrop provides mainCardBackdrop) {
                                    val page = Modifier
                                        .fillMaxSize()
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(
                                                WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                                            )
                                        )
                                    val tabStiffness = 220f * animSpeed * animSpeed
                                    AnimatedContent(
                                        targetState = uiState.selectedTab,
                                        transitionSpec = {
                                            val dir = if (targetState >= initialState) 1 else -1
                                            val slideSpec = spring<IntOffset>(
                                                dampingRatio = 0.88f,
                                                stiffness = tabStiffness
                                            )
                                            val floatSpec = spring<Float>(
                                                dampingRatio = 0.90f,
                                                stiffness = tabStiffness
                                            )
                                            (slideInHorizontally(slideSpec) { w -> (w * 0.22f * dir).toInt() } +
                                                scaleIn(floatSpec, initialScale = 0.96f) +
                                                fadeIn(floatSpec)) togetherWith
                                                (slideOutHorizontally(slideSpec) { w -> (-w * 0.16f * dir).toInt() } +
                                                    scaleOut(floatSpec, targetScale = 0.96f) +
                                                    fadeOut(floatSpec))
                                        },
                                        label = "earstats_tab_transition"
                                    ) { tab ->
                                        when (tab) {
                                            0 -> TodayScreen(uiState, openSettings, vm::openDeviceDetail, ::shareReport, page, permissionVersion, onSelectMood = vm::selectMood)
                                            1 -> StatsScreen(uiState, openSettings, vm::setMetricMode, vm::setPeriod, vm::shiftPeriodOffset, vm::openDeviceDetail, page)
                                            else -> DevicesScreen(
                                                uiState = uiState,
                                                onOpenSettings = openSettings,
                                                onOpenDevice = vm::openDeviceDetail,
                                                onMetricModeChange = vm::setDevicesMetricMode,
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
                                    .padding(horizontal = 32.dp, vertical = 14.dp)
                            )
                        }

                        // Secondary layer: Circular Diameter Reveal from tapped card center + progressive blur!
                        // Zero aspect-ratio squishing, silky symmetrical expand & contract ("从哪来，回哪去").
                        if (renderedRoute != SecondaryRoute.NONE && p > 0.004f) {
                            val center = activeSource?.rect?.center ?: Offset(rootW / 2f, rootH / 2f)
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
                                DraftingGridBackground(
                                    background = colors.background,
                                    isLight = isLight,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(secondaryCardBackdrop)
                                )
                                CompositionLocalProvider(LocalGlassBackdrop provides secondaryCardBackdrop) {
                                    when (renderedRoute) {
                                        SecondaryRoute.DEVICE_DETAIL -> DeviceDetailScreen(
                                            stats = if (uiState.selectedDeviceId != null) activeDeviceDetail else cachedDetail,
                                            onBack = { vm.closeDeviceDetail() },
                                            onPeriodChange = vm::setDeviceDetailPeriod,
                                            onShiftPeriod = vm::shiftDeviceDetailOffset,
                                            onMetricModeChange = vm::setDeviceDetailMetricMode,
                                            onShareDevice = ::shareDeviceReport,
                                            onUpdateDeviceProfile = { id, name, icon, type, hex, photo, onResult ->
                                                vm.updateDeviceProfile(id, name, icon, type, hex, photo, onResult)
                                            },
                                            modifier = Modifier.safeDrawingPadding(),
                                            animationSpeed = animSpeed
                                        )
                                        SecondaryRoute.SETTINGS -> SettingsSheet(
                                            settings = uiState.settings,
                                            vm = vm,
                                            onDismiss = { showSettingsPage = false },
                                            onRequestPermissions = ::requestPermissionsFromSheet,
                                            onBatterySettings = ::openBatterySettings,
                                            onNotificationListenerSettings = ::openNotificationListenerSettings,
                                            permissionVersion = permissionVersion,
                                            modifier = Modifier.safeDrawingPadding()
                                        )
                                        SecondaryRoute.NONE -> Unit
                                    }
                                }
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
                                DraftingGridBackground(
                                    background = colors.background,
                                    isLight = isLight,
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
        fromSettings = intent.getBooleanExtra("from_system_settings", false)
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

@Composable
private fun DraftingGridBackground(
    background: Color,
    isLight: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier.drawBehind {
            drawRect(background)
            val step = 28.dp.toPx()
            val lineColor = if (isLight) Color.Black.copy(alpha = 0.048f) else Color.White.copy(alpha = 0.042f)
            val dotColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.085f)
            val stroke = 0.75.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                drawLine(lineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = stroke)
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(lineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = stroke)
                y += step
            }
            val dotRadius = 1.1.dp.toPx()
            var gx = 0f
            while (gx <= size.width) {
                var gy = 0f
                while (gy <= size.height) {
                    drawCircle(dotColor, radius = dotRadius, center = Offset(gx, gy))
                    gy += step * 2f
                }
                gx += step * 2f
            }
        }
    )
}
