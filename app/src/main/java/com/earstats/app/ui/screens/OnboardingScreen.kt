package com.earstats.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.earstats.app.data.AppSettingsState
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.SettingsMountTarget
import com.earstats.app.data.ThemeMode
import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.ui.MainViewModel
import com.earstats.app.ui.components.DeviceIcon
import com.earstats.app.ui.components.FlatSegmentedControl
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LiquidSlider
import com.earstats.app.ui.components.LiquidToggle
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.xposed.XposedStatus
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun OnboardingScreen(
    settings: AppSettingsState,
    vm: MainViewModel,
    onRequestPermissions: () -> Unit,
    onBatterySettings: () -> Unit,
    onNotificationListenerSettings: () -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    permissionVersion: Int = 0
) {
    val c = LocalEarStatsColors.current
    val glassBackdrop = LocalGlassBackdrop.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permTick = permissionVersion + resumeTick
    var step by rememberSaveable { mutableIntStateOf(0) }
    val totalSteps = 4
    val speed = settings.animationSpeed.coerceIn(0.4f, 1.5f)

    Column(
        modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top progress pills + Skip
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (i in 0 until totalSteps) {
                    val active = i <= step
                    Box(
                        Modifier
                            .weight(if (i == step) 1.5f else 1f)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(if (active) c.musicAccent else c.barTrack)
                    )
                }
            }
            LiquidGlassPillButton(
                text = "跳过",
                onClick = onFinish,
                recordSource = true
            )
        }

        Spacer(Modifier.height(16.dp))

        // Animated step pages
        Box(Modifier.weight(1f).fillMaxWidth()) {
            val stepStiffness = 200f * speed * speed
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    val dir = if (targetState >= initialState) 1 else -1
                    val slideSpec = spring<IntOffset>(dampingRatio = 0.88f, stiffness = stepStiffness)
                    val fadeSpec = spring<Float>(dampingRatio = 0.90f, stiffness = stepStiffness)
                    (slideInHorizontally(slideSpec) { w -> (w * 0.28f * dir).toInt() } + fadeIn(fadeSpec)) togetherWith
                        (slideOutHorizontally(slideSpec) { w -> (-w * 0.22f * dir).toInt() } + fadeOut(fadeSpec))
                },
                label = "onboarding_step"
            ) { current ->
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    when (current) {
                        0 -> {
                            Text("欢迎使用耳迹", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "只需 3 步完成基础配置，即可无感记录每一次耳机佩戴与听歌时光。",
                                color = c.textSecondary,
                                fontSize = 14.sp
                            )
                            MatteCard(Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    DeviceIcon(DeviceIconKey.BUDS_CASE, Modifier.size(64.dp))
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("佩戴 · 听歌双维度", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            "自动区分耳机连接时长与实际听歌时长，并估算听力安全音量。",
                                            color = c.textSecondary,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                            MatteCard(Modifier.fillMaxWidth()) {
                                Text("原生嵌入系统设置", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "配合 LSPosed 可直接挂入 HyperOS 蓝牙或声音设置页，也可作为独立 App 完整使用。",
                                    color = c.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            MatteCard(Modifier.fillMaxWidth()) {
                                Text("液态玻璃美学", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "所有数据完全保存在本地 SQLite，无云端上传、无冗余干扰。",
                                    color = c.textSecondary,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        1 -> {
                            Text("系统设置嵌入", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "第 1 步 / 共 3 步 · 配置 HyperOS 设置页入口与桌面图标。",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                            MatteCard(Modifier.fillMaxWidth()) {
                                val active = remember { XposedStatus.isModuleActive() }
                                Text("LSPosed 模块状态", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Spacer(
                                        Modifier
                                            .size(8.dp)
                                            .background(if (active) c.safeGreen else c.warnAmber, CircleShape)
                                    )
                                    Text(
                                        if (active) "LSPosed 已激活" else "尚未在 LSPosed 激活（可稍后启用）",
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "推荐作用域：com.android.settings / android / com.earstats.app",
                                    color = c.textSecondary,
                                    fontSize = 12.sp
                                )
                            }
                            MatteCard(Modifier.fillMaxWidth()) {
                                OnboardingSwitchRow(
                                    title = "嵌入手机系统设置",
                                    subtitle = "修改后无需重启，重新进入系统设置即生效",
                                    value = settings.showInSystemSettings,
                                    onChange = vm::updateShowInSystemSettings
                                )
                                Spacer(Modifier.height(8.dp))
                                Text("挂载位置", color = c.textSecondary, fontSize = 13.sp)
                                Spacer(Modifier.height(8.dp))
                                FlatSegmentedControl(
                                    listOf("蓝牙+声音", "仅蓝牙", "仅声音", "设置主页"),
                                    settings.settingsMountTarget.ordinal,
                                    { vm.updateSettingsMountTarget(SettingsMountTarget.entries[it]) }
                                )
                                Spacer(Modifier.height(8.dp))
                                OnboardingSwitchRow(
                                    title = "隐藏桌面图标",
                                    subtitle = "确认已在系统设置看到入口后再开启更稳妥",
                                    value = settings.hideLauncherIcon,
                                    onChange = vm::updateHideLauncherIcon,
                                    enabled = settings.showInSystemSettings || settings.hideLauncherIcon
                                )
                            }
                        }

                        2 -> {
                            val btGranted = remember(permTick) {
                                Build.VERSION.SDK_INT < 31 ||
                                    context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
                            }
                            val notifGranted = remember(permTick) {
                                Build.VERSION.SDK_INT < 33 ||
                                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                            }
                            val accessGranted = remember(context, permTick) { EarStatsMediaListenerService.isAccessGranted(context) }
                            val batteryIgnored = remember(permTick) {
                                context.getSystemService(PowerManager::class.java)
                                    .isIgnoringBatteryOptimizations(context.packageName)
                            }

                            Text("采集与权限配置", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "第 2 步 / 共 3 步 · 授予必要权限以确保后台稳定记录耳机与听歌时长。",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                            MatteCard(Modifier.fillMaxWidth()) {
                                OnboardingSwitchRow(
                                    title = "后台常驻记录服务",
                                    subtitle = "无 Root 也可持续监听蓝牙/有线耳机与播放状态",
                                    value = settings.backgroundServiceEnabled,
                                    onChange = vm::updateBackgroundServiceEnabled
                                )
                                OnboardingSwitchRow(
                                    title = "LSPosed 系统级静默采集",
                                    subtitle = "辅助捕获系统音频事件，提升后台稳定性",
                                    value = settings.useXposedSystemCollector,
                                    onChange = vm::updateUseXposedSystemCollector
                                )
                                OnboardingSwitchRow(
                                    title = "将所有耳机媒体播放计入听歌",
                                    subtitle = "关闭时仅统计常见音乐类 App 与音乐流",
                                    value = settings.trackAllMediaAsMusic,
                                    onChange = vm::updateTrackAllMediaAsMusic
                                )
                            }
                            MatteCard(Modifier.fillMaxWidth()) {
                                Text("系统权限", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "蓝牙连接：${if (btGranted) "已授予" else "未授予"}  ·  通知：${if (notifGranted) "已授予" else "未授予"}  ·  识歌权限：${if (accessGranted) "已授予" else "未授予"}  ·  电池白名单：${if (batteryIgnored) "已忽略" else "未设置"}",
                                    color = if (btGranted && notifGranted && accessGranted) c.safeGreen else c.textSecondary,
                                    fontSize = 12.sp
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    LiquidGlassPillButton(
                                        text = if (btGranted && notifGranted) "权限已就绪" else "授予蓝牙/通知",
                                        onClick = onRequestPermissions,
                                        accent = !(btGranted && notifGranted),
                                        modifier = Modifier.weight(1f)
                                    )
                                    LiquidGlassPillButton(
                                        text = if (batteryIgnored) "电池已放行" else "忽略电池优化",
                                        onClick = onBatterySettings,
                                        accent = !batteryIgnored,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                LiquidGlassPillButton(
                                    text = if (accessGranted) "识歌权限：已授予" else "授予识歌权限（记录歌名与歌手）",
                                    onClick = onNotificationListenerSettings,
                                    accent = !accessGranted,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        else -> {
                            Text("外观与动效定制", fontSize = 28.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "第 3 步 / 共 3 步 · 实时预览深浅主题并调节过渡动画节奏。",
                                color = c.textSecondary,
                                fontSize = 13.sp
                            )
                            MatteCard(Modifier.fillMaxWidth()) {
                                Text("主题风格", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(4.dp))
                                Text("默认跟随系统，切换即可实时预览效果。", color = c.textSecondary, fontSize = 12.sp)
                                Spacer(Modifier.height(10.dp))
                                FlatSegmentedControl(
                                    listOf("深色炭黑", "浅色岩白", "跟随系统"),
                                    settings.themeMode.ordinal,
                                    { vm.updateThemeMode(ThemeMode.entries[it]) }
                                )
                            }
                            MatteCard(Modifier.fillMaxWidth()) {
                                val speedTag = when {
                                    speed <= 0.62f -> "舒缓"
                                    speed <= 0.92f -> "从容"
                                    speed <= 1.18f -> "标准"
                                    else -> "灵动"
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("过渡动画速度", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                        Text(
                                            "控制圆形模糊展开与原路回缩的节奏",
                                            color = c.textSecondary,
                                            fontSize = 12.sp
                                        )
                                    }
                                    Text(
                                        String.format(Locale.ROOT, "%.2fx · %s", speed, speedTag),
                                        color = c.musicAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                LiquidSlider(
                                    value = { speed },
                                    onValueChange = { raw ->
                                        val snapped = (raw * 20f).roundToInt() / 20f
                                        vm.updateAnimationSpeed(snapped.coerceIn(0.4f, 1.5f))
                                    },
                                    valueRange = 0.4f..1.5f,
                                    visibilityThreshold = 0.005f,
                                    backdrop = glassBackdrop,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("0.4x 舒缓", color = c.textTertiary, fontSize = 11.sp)
                                    Text("0.75x 默认", color = c.textTertiary, fontSize = 11.sp)
                                    Text("1.5x 灵动", color = c.textTertiary, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom step controls
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (step > 0) {
                LiquidGlassPillButton(
                    text = "上一步",
                    onClick = { step -= 1 },
                    modifier = Modifier.weight(1f)
                )
            }
            LiquidGlassPillButton(
                text = when (step) {
                    0 -> "开始配置"
                    totalSteps - 1 -> "完成并进入耳迹"
                    else -> "下一步"
                },
                onClick = {
                    if (step < totalSteps - 1) step += 1 else onFinish()
                },
                accent = true,
                recordSource = step == totalSteps - 1,
                modifier = Modifier.weight(if (step > 0) 1.5f else 1f)
            )
        }
    }
}

@Composable
private fun OnboardingSwitchRow(
    title: String,
    subtitle: String,
    value: Boolean,
    onChange: (Boolean) -> Unit,
    enabled: Boolean = true
) {
    val backdrop = LocalGlassBackdrop.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(subtitle, color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp)
        }
        LiquidToggle(
            selected = { value },
            onSelect = onChange,
            backdrop = backdrop,
            enabled = enabled
        )
    }
}
