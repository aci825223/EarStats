package com.earstats.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.earstats.app.diagnostics.DiagLog
import com.earstats.app.tracking.EarStatsMediaListenerService
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.AppSettingsState
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.data.SettingsMountTarget
import com.earstats.app.data.ThemeMode
import com.earstats.app.ui.MainViewModel
import com.earstats.app.ui.components.AppThemeStylePicker
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.FlatSegmentedControl
import com.earstats.app.ui.components.LiquidGlassBadge
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LiquidSlider
import com.earstats.app.ui.components.LiquidToggle
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.components.NotificationVisualizerPicker
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.xposed.XposedStatus
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsSheet(
    settings: AppSettingsState,
    vm: MainViewModel,
    onDismiss: (() -> Unit)?,
    onRequestPermissions: () -> Unit,
    onBatterySettings: () -> Unit,
    onNotificationListenerSettings: () -> Unit,
    onOpenBugReport: () -> Unit,
    permissionVersion: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accessGranted = remember(context, permissionVersion) { EarStatsMediaListenerService.isAccessGranted(context) }
    val hasCrash = remember(context, permissionVersion) { DiagLog.hasCrashLog(context) }
    val uiState by vm.uiState.collectAsState()
    var compacting by remember { mutableStateOf(false) }
    val c = LocalEarStatsColors.current
    val glassBackdrop = LocalGlassBackdrop.current
    val embedded = onDismiss == null
    Column(modifier.fillMaxSize().padding(horizontal = if (embedded) 16.dp else 20.dp)) {
        if (onDismiss != null) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onDismiss, recordSource = false)
                Text("设置", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = if (embedded) 14.dp else 6.dp,
                bottom = if (embedded) 122.dp else 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (embedded) {
                item(key = "settings_header", contentType = "header") { ScreenHeader("设置") }
            }
            item(key = "lsposed_status", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                val active = remember { XposedStatus.isModuleActive() }
                SectionLabel("LSPosed 模块状态")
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
                        if (active) "LSPosed 已激活" else "未在 LSPosed 中激活（仍可作为独立 App 使用）",
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "作用域：com.android.settings / android / com.earstats.app",
                    color = c.textSecondary,
                    fontSize = 13.sp
                )
            }
            }
            item(key = "system_embed", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("系统设置嵌入（HyperOS）")
                SettingSwitch(
                    "嵌入手机系统设置",
                    settings.showInSystemSettings,
                    vm::updateShowInSystemSettings,
                    "修改后无需重启，重新进入设置页即生效"
                )
                Spacer(Modifier.height(6.dp))
                Text("挂载位置", fontSize = 13.sp, color = c.textSecondary)
                Spacer(Modifier.height(8.dp))
                FlatSegmentedControl(
                    listOf("蓝牙+声音", "仅蓝牙", "仅声音", "设置主页"),
                    settings.settingsMountTarget.ordinal,
                    { vm.updateSettingsMountTarget(SettingsMountTarget.entries[it]) }
                )
                Spacer(Modifier.height(6.dp))
                SettingSwitch(
                    "隐藏桌面图标",
                    settings.hideLauncherIcon,
                    vm::updateHideLauncherIcon,
                    "开启系统设置嵌入后可隐藏桌面图标",
                    settings.showInSystemSettings || settings.hideLauncherIcon
                )
            }
            }
            item(key = "collector_permissions", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("混合采集与权限")
                SettingSwitch(
                    "后台常驻记录服务",
                    settings.backgroundServiceEnabled,
                    vm::updateBackgroundServiceEnabled
                )
                SettingSwitch(
                    "LSPosed 系统级静默采集",
                    settings.useXposedSystemCollector,
                    vm::updateUseXposedSystemCollector
                )
                SettingSwitch(
                    "将所有耳机媒体播放计入听歌",
                    settings.trackAllMediaAsMusic,
                    vm::updateTrackAllMediaAsMusic,
                    "关闭时仅统计音乐类 App 与音乐流"
                )
                Spacer(Modifier.height(6.dp))
                HorizontalDivider(color = c.borderHairline)
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LiquidGlassPillButton(
                        text = "蓝牙/通知权限",
                        onClick = onRequestPermissions,
                        accent = true,
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassPillButton(
                        text = "忽略电池优化",
                        onClick = onBatterySettings,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                LiquidGlassPillButton(
                    text = if (accessGranted) "识歌权限：已授予" else "开启识歌权限（记录歌名与歌手）",
                    onClick = onNotificationListenerSettings,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }
            item(key = "live_notif_and_rest", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("常驻通知栏与听息护耳")
                SettingSwitch(
                    "悬浮耳机实时通知条",
                    settings.liveNotificationRichStyle,
                    vm::updateLiveNotificationRichStyle,
                    "在锁屏与通知栏呈现悬浮耳机原型、秒级佩戴计时、原生唯美声波动效与今日声波潮汐带"
                )
                AnimatedVisibility(
                    visible = settings.liveNotificationRichStyle,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = c.borderHairline)
                        Spacer(Modifier.height(12.dp))
                        NotificationVisualizerPicker(
                            selectedStyle = settings.notificationVisualizerStyle,
                            activeDevice = uiState.activeState.device,
                            isPlayingNow = uiState.activeState.isConnected && uiState.activeState.isPlayingMusic,
                            onSelectStyle = vm::updateNotificationVisualizerStyle,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = c.borderHairline)
                Spacer(Modifier.height(12.dp))
                Text("听息 · 歌毕护耳提醒", fontWeight = FontWeight.Medium)
                Text(
                    "连续佩戴达到设定时长后，等当前这首歌播完再温柔提醒摘耳休息",
                    color = c.textSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                val restOptions = listOf(0, 45, 60, 90)
                val restIdx = restOptions.indexOf(settings.earRestIntervalMinutes).coerceAtLeast(0)
                FlatSegmentedControl(
                    listOf("关闭", "45 分钟", "60 分钟", "90 分钟"),
                    restIdx,
                    { vm.updateEarRestIntervalMinutes(restOptions[it]) }
                )
            }
            }
            item(key = "appearance_motion", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("外观与主题风格")
                AppThemeStylePicker(
                    selectedStyle = settings.appThemeStyle,
                    onSelectStyle = vm::updateAppThemeStyle,
                    modifier = Modifier.fillMaxWidth()
                )
                AnimatedVisibility(
                    visible = settings.appThemeStyle == AppThemeStyle.CLASSIC,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(12.dp))
                        Text("经典主题明暗模式", fontSize = 13.sp, color = c.textSecondary)
                        Spacer(Modifier.height(8.dp))
                        FlatSegmentedControl(
                            listOf("深色", "浅色", "跟随系统"),
                            settings.themeMode.ordinal,
                            { vm.updateThemeMode(ThemeMode.entries[it]) }
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = c.borderHairline)
                Spacer(Modifier.height(14.dp))
                val speed = settings.animationSpeed.coerceIn(0.4f, 1.5f)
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
                        Text("过渡动画速度", fontWeight = FontWeight.Medium)
                        Text(
                            "控制页面展开与原路回缩的物理阻尼节奏",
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
                Spacer(Modifier.height(10.dp))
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
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = c.borderHairline)
                Spacer(Modifier.height(12.dp))
                SettingSwitch(
                    "演示模式",
                    settings.demoModeEnabled,
                    vm::updateDemoModeEnabled,
                    "将示例数据计入统计，关闭后仅显示真实记录"
                )
                Spacer(Modifier.height(10.dp))
                LiquidGlassPillButton(
                    text = "重新查看初次引导",
                    onClick = {
                        onDismiss?.invoke()
                        vm.restartOnboarding()
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }
            item(key = "storage_maintenance", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("存储与记录维护")
                val sizeLabel = remember(uiState.storageBytes) {
                    val b = uiState.storageBytes
                    when {
                        b >= 1024L * 1024L -> String.format(Locale.ROOT, "%.2f MB", b / (1024.0 * 1024.0))
                        b >= 1024L -> String.format(Locale.ROOT, "%.1f KB", b / 1024.0)
                        else -> "$b B"
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("数据与缓存占用", fontWeight = FontWeight.Medium)
                        Text(
                            "支持自动续接被杀后台中断的会话，并合并左右耳/多协议重复设备",
                            color = c.textSecondary,
                            fontSize = 12.sp
                        )
                    }
                    Text(
                        sizeLabel,
                        color = c.musicAccent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.height(10.dp))
                LiquidGlassPillButton(
                    text = if (compacting) "正在整理数据库..." else "整理重复设备与碎片记录",
                    onClick = {
                        if (!compacting) {
                            compacting = true
                            vm.compactStorage { outcome ->
                                compacting = false
                                outcome.onSuccess { res ->
                                    val kb = (res.dbBytesAfter / 1024.0)
                                    val summary = "已合并 ${res.mergedDevices} 个重复设备、${res.mergedSessions} 条碎片记录" +
                                        (if (res.prunedPhotos > 0) "、清理 ${res.prunedPhotos} 张冗余图" else "") +
                                        String.format(Locale.ROOT, "，数据库 %.1f KB", kb)
                                    Toast.makeText(context, summary, Toast.LENGTH_LONG).show()
                                }.onFailure {
                                    Toast.makeText(context, "整理失败，请稍后重试", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }
            item(key = "bug_report", contentType = "card") {
            MatteCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionLabel("问题反馈与日志诊断")
                    if (hasCrash) {
                        LiquidGlassBadge("检测到闪退日志", accentColor = c.warnAmber)
                    }
                }
                Text(
                    "遇到识歌失败、重复设备或界面异常？可自动抓取脱敏诊断日志，预填 GitHub Issue 或导出文件发给我们快速修复。",
                    color = c.textSecondary,
                    fontSize = 12.5.sp
                )
                Spacer(Modifier.height(10.dp))
                LiquidGlassPillButton(
                    text = "反馈 Bug / 抓取诊断日志",
                    onClick = onOpenBugReport,
                    recordSource = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            }
        }
    }
}

@Composable
private fun SectionLabel(title: String) {
    Text(
        title,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}

@Composable
private fun SettingSwitch(
    title: String,
    value: Boolean,
    update: (Boolean) -> Unit,
    subtitle: String? = null,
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
            subtitle?.let {
                Text(it, color = LocalEarStatsColors.current.textSecondary, fontSize = 12.sp)
            }
        }
        LiquidToggle(
            selected = { value },
            onSelect = update,
            backdrop = backdrop,
            enabled = enabled
        )
    }
}
