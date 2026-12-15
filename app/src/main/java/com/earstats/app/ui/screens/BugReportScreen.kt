package com.earstats.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.diagnostics.BugCategory
import com.earstats.app.diagnostics.BugReportBuilder
import com.earstats.app.diagnostics.BugReportInput
import com.earstats.app.diagnostics.DiagLog
import com.earstats.app.diagnostics.DiagnosticSnapshot
import com.earstats.app.diagnostics.GitHubIssuePayload
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.CircularIconButton
import com.earstats.app.ui.components.LiquidGlassBadge
import com.earstats.app.ui.components.LiquidGlassPillButton
import com.earstats.app.ui.components.LiquidToggle
import com.earstats.app.ui.components.LocalGlassBackdrop
import com.earstats.app.ui.components.MatteCard
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BugReportScreen(
    uiState: MainUiState,
    onBack: () -> Unit,
    onSubmitGitHub: (GitHubIssuePayload) -> Unit,
    onShareFile: (File) -> Unit,
    onCopyMarkdown: (String) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val backdrop = LocalGlassBackdrop.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(BugCategory.SONG_RECOGNITION) }
    var summary by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var steps by remember { mutableStateOf("") }
    var expected by remember { mutableStateOf("") }
    var deviceHint by remember {
        mutableStateOf(
            uiState.activeState.device?.displayName
                ?: uiState.allDevices.firstOrNull { !it.isDemo }?.displayName
                ?: ""
        )
    }
    var includeDiagnostics by remember { mutableStateOf(true) }
    var snapshot by remember { mutableStateOf<DiagnosticSnapshot?>(null) }
    var loadingSnapshot by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(false) }
    var busyAction by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        loadingSnapshot = true
        val collected = withContext(Dispatchers.IO) {
            runCatching { BugReportBuilder.collectSnapshot(context, uiState) }.getOrNull()
        }
        snapshot = collected
        if (collected?.hasCrashLog == true) {
            selectedCategory = BugCategory.CRASH_PERF
        }
        loadingSnapshot = false
    }

    fun buildInput(): BugReportInput = BugReportInput(
        category = selectedCategory,
        summary = summary.trim(),
        detail = detail.trim(),
        stepsToReproduce = steps.trim(),
        expectedBehavior = expected.trim(),
        deviceAndPlayerHint = deviceHint.trim(),
        includeDiagnostics = includeDiagnostics
    )

    val canSubmit = detail.trim().isNotEmpty() && !busyAction

    Column(
        modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "返回", onBack, recordSource = false)
            Column(Modifier.weight(1f)) {
                Text("反馈 Bug 与诊断日志", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Text("本地脱敏抓日志 · App 零联网权限", fontSize = 12.sp, color = c.textSecondary)
            }
            LiquidGlassBadge(
                text = "零联网",
                accentColor = c.safeGreen
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 6.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (snapshot?.hasCrashLog == true) {
                MatteCard(Modifier.fillMaxWidth(), ambientGlow = c.warnAmber) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Spacer(Modifier.size(8.dp).background(c.warnAmber, CircleShape))
                        Text("检测到最近的闪退堆栈日志", fontWeight = FontWeight.SemiBold, color = c.textPrimary)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "开启下方「附带脱敏诊断日志」后将自动包含崩溃堆栈，方便快速定位修复。",
                        fontSize = 12.5.sp,
                        color = c.textSecondary
                    )
                }
            }

            // 1. Category chips
            MatteCard(Modifier.fillMaxWidth()) {
                Text("1. 问题类型", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BugCategory.entries.forEach { cat ->
                        val active = cat == selectedCategory
                        val fill = when {
                            active && isLight -> Color(0xFF14141A)
                            active -> Color.White
                            isLight -> Color.Black.copy(alpha = 0.045f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        val textColor = when {
                            active && isLight -> Color.White
                            active -> Color(0xFF0A0A0E)
                            else -> c.textPrimary
                        }
                        val stroke = if (active) Color.Transparent else c.borderHairline
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(fill)
                                .border(0.8.dp, stroke, CircleShape)
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 13.dp, vertical = 7.dp)
                        ) {
                            Text(
                                cat.label,
                                color = textColor,
                                fontSize = 13.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 2. User description inputs
            MatteCard(Modifier.fillMaxWidth()) {
                Text("2. 说明问题状态", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "请尽量描述触发时的现象与状态，方便我们对照日志快速定位。",
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(12.dp))

                FeedbackTextField(
                    label = "一句话标题（选填）",
                    placeholder = "例如：汽水音乐播歌时首页未显示歌名",
                    value = summary,
                    onValueChange = { summary = it.take(80) },
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))

                FeedbackTextField(
                    label = "Bug 详细现象与当时状态（必填）",
                    placeholder = "例如：耳机已连接并授予识歌权限，切换歌曲后首页一直显示暂无曲目，大概持续了 5 分钟……",
                    value = detail,
                    onValueChange = { detail = it.take(1500) },
                    minLines = 4
                )
                Spacer(Modifier.height(10.dp))

                FeedbackTextField(
                    label = "复现步骤（选填）",
                    placeholder = "1. 连接蓝牙耳机\n2. 打开某播放器播放歌曲\n3. 划掉后台或切回 EarStats 查看",
                    value = steps,
                    onValueChange = { steps = it.take(800) },
                    minLines = 2
                )
                Spacer(Modifier.height(10.dp))

                FeedbackTextField(
                    label = "预期效果（选填）",
                    placeholder = "例如：希望识别到当前播放歌名并计入听歌时长",
                    value = expected,
                    onValueChange = { expected = it.take(400) },
                    singleLine = true
                )
                Spacer(Modifier.height(10.dp))

                FeedbackTextField(
                    label = "使用的耳机 / 播放器（选填）",
                    placeholder = "例如：OPPO Enco Air4 Pro · 汽水音乐",
                    value = deviceHint,
                    onValueChange = { deviceHint = it.take(120) },
                    singleLine = true
                )
            }

            // 3. Automatic diagnostics card
            MatteCard(Modifier.fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("3. 附带脱敏诊断日志", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                        Text(
                            "自动隐藏蓝牙完整 MAC 与个人曲目名称，仅保留版本、权限、音频路由与关键事件轨迹",
                            fontSize = 12.sp,
                            color = c.textSecondary
                        )
                    }
                    LiquidToggle(
                        selected = { includeDiagnostics },
                        onSelect = { includeDiagnostics = it },
                        backdrop = backdrop
                    )
                }

                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = c.borderHairline)
                Spacer(Modifier.height(10.dp))

                val snap = snapshot
                if (loadingSnapshot) {
                    Text("正在采集本地运行环境与诊断日志...", fontSize = 12.5.sp, color = c.textSecondary)
                } else if (snap != null) {
                    val eventLines = remember(snap.recentEvents) {
                        snap.recentEvents.lines().count { it.isNotBlank() }
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiquidGlassBadge("v${snap.appVersion} (${snap.versionCode})")
                        LiquidGlassBadge("Android ${snap.androidRelease}")
                        LiquidGlassBadge(
                            if (snap.notificationListenerGranted) "识歌权限 ✓" else "识歌权限 ✗",
                            accentColor = if (snap.notificationListenerGranted) c.safeGreen else c.warnAmber
                        )
                        LiquidGlassBadge(
                            if (snap.batteryOptimizationIgnored) "白名单 ✓" else "电池优化中",
                            accentColor = if (snap.batteryOptimizationIgnored) c.safeGreen else c.warnAmber
                        )
                        if (snap.xposedActive) {
                            LiquidGlassBadge("LSPosed ✓", accentColor = c.musicAccent)
                        }
                        LiquidGlassBadge("事件日志 $eventLines 条")
                        if (snap.hasCrashLog) {
                            LiquidGlassBadge("含闪退栈", accentColor = c.warnAmber)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LiquidGlassPillButton(
                            text = "预览提交内容",
                            onClick = { showPreview = true },
                            modifier = Modifier.weight(1f)
                        )
                        LiquidGlassPillButton(
                            text = "清空本地日志",
                            onClick = {
                                scope.launch {
                                    withContext(Dispatchers.IO) { DiagLog.clearLogs(context) }
                                    snapshot = withContext(Dispatchers.IO) {
                                        runCatching { BugReportBuilder.collectSnapshot(context, uiState) }.getOrNull()
                                    }
                                    onToast("已清空本地诊断与崩溃日志")
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. Dual submission actions
            MatteCard(Modifier.fillMaxWidth()) {
                Text("4. 提交反馈", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.textPrimary)
                Spacer(Modifier.height(4.dp))
                Text(
                    "推荐一键打开 GitHub Issues 自动预填完整报告，便于我们直接拉取定位；若无 GitHub 账号或网络不便，也可导出 .txt 文件分享给我们。",
                    fontSize = 12.sp,
                    color = c.textSecondary
                )
                Spacer(Modifier.height(12.dp))

                LiquidGlassPillButton(
                    text = if (busyAction) "正在生成报告..." else "一键提交到 GitHub Issues",
                    onClick = {
                        if (!canSubmit) {
                            onToast("请先填写「Bug 详细现象与当时状态」")
                            return@LiquidGlassPillButton
                        }
                        busyAction = true
                        scope.launch {
                            val payload = withContext(Dispatchers.IO) {
                                val latest = runCatching { BugReportBuilder.collectSnapshot(context, uiState) }.getOrNull() ?: snapshot
                                snapshot = latest
                                BugReportBuilder.buildGitHubIssuePayload(buildInput(), latest)
                            }
                            busyAction = false
                            onSubmitGitHub(payload)
                        }
                    },
                    accent = true,
                    enabled = detail.trim().isNotEmpty() && !busyAction,
                    modifier = Modifier.fillMaxWidth()
                )
                if (detail.trim().isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "请先在上方填写 Bug 详细现象，提交按钮即可点亮",
                        fontSize = 11.5.sp,
                        color = c.textTertiary
                    )
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LiquidGlassPillButton(
                        text = "导出诊断文件 (.txt)",
                        onClick = {
                            if (busyAction) return@LiquidGlassPillButton
                            busyAction = true
                            scope.launch {
                                val file = withContext(Dispatchers.IO) {
                                    runCatching {
                                        val latest = BugReportBuilder.collectSnapshot(context, uiState)
                                        snapshot = latest
                                        val md = BugReportBuilder.buildFullReportMarkdown(buildInput(), latest)
                                        BugReportBuilder.exportReportFile(context, md)
                                    }.getOrNull()
                                }
                                busyAction = false
                                if (file != null) onShareFile(file) else onToast("导出诊断文件失败")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    LiquidGlassPillButton(
                        text = "复制完整报告",
                        onClick = {
                            if (busyAction) return@LiquidGlassPillButton
                            busyAction = true
                            scope.launch {
                                val md = withContext(Dispatchers.IO) {
                                    val latest = runCatching { BugReportBuilder.collectSnapshot(context, uiState) }.getOrNull() ?: snapshot
                                    snapshot = latest
                                    BugReportBuilder.buildFullReportMarkdown(buildInput(), latest)
                                }
                                busyAction = false
                                onCopyMarkdown(md)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showPreview) {
        val previewText = remember(
            selectedCategory, summary, detail, steps, expected, deviceHint, includeDiagnostics, snapshot
        ) {
            BugReportBuilder.buildFullReportMarkdown(buildInput(), snapshot)
        }
        AlertDialog(
            onDismissRequest = { showPreview = false },
            containerColor = if (isLight) Color(0xFFF8F9FC) else Color(0xFF17181E),
            title = {
                Text(
                    "提交内容预览（${String.format(Locale.ROOT, "%.1f", previewText.toByteArray().size / 1024.0)} KB）",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.textPrimary
                )
            },
            text = {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.05f))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                ) {
                    Text(
                        previewText,
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontFamily = FontFamily.Monospace,
                        color = c.textPrimary
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showPreview = false }) {
                    Text("关闭", color = c.musicAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun FeedbackTextField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    singleLine: Boolean = false,
    minLines: Int = 1
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val shape = RoundedCornerShape(14.dp)
    val bg = if (isLight) Color.Black.copy(alpha = 0.035f) else Color.White.copy(alpha = 0.06f)

    Column(Modifier.fillMaxWidth()) {
        Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, color = c.textSecondary)
        Spacer(Modifier.height(6.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .border(0.8.dp, c.borderHairline, shape)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (value.isEmpty()) {
                Text(
                    placeholder,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp,
                    color = c.textTertiary
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                minLines = if (singleLine) 1 else minLines,
                textStyle = TextStyle(
                    color = c.textPrimary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                ),
                cursorBrush = SolidColor(c.musicAccent),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
