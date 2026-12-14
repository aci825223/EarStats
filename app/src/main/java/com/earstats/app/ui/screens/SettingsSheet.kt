package com.earstats.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.earstats.app.tracking.EarStatsMediaListenerService
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.AppSettingsState
import com.earstats.app.data.SettingsMountTarget
import com.earstats.app.data.ThemeMode
import com.earstats.app.ui.MainViewModel
import com.earstats.app.ui.components.CircularIconButton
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
fun SettingsSheet(
    settings: AppSettingsState,
    vm: MainViewModel,
    onDismiss: (() -> Unit)?,
    onRequestPermissions: () -> Unit,
    onBatterySettings: () -> Unit,
    onNotificationListenerSettings: () -> Unit,
    permissionVersion: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accessGranted = remember(context, permissionVersion) { EarStatsMediaListenerService.isAccessGranted(context) }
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
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    top = if (embedded) 14.dp else 6.dp,
                    bottom = if (embedded) 122.dp else 28.dp
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (embedded) ScreenHeader("设置")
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
            MatteCard(Modifier.fillMaxWidth()) {
                SectionLabel("外观与动效")
                FlatSegmentedControl(
                    listOf("深色", "浅色", "跟随系统"),
                    settings.themeMode.ordinal,
                    { vm.updateThemeMode(ThemeMode.entries[it]) }
                )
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
