package com.earstats.app.diagnostics

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.pm.PackageInfoCompat
import com.earstats.app.tracking.EarStatsMediaListenerService
import com.earstats.app.ui.MainUiState
import com.earstats.app.xposed.XposedStatus
import java.io.File
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class BugCategory(val label: String, val githubLabel: String) {
    SONG_RECOGNITION("识歌异常", "bug"),
    DEVICE_DEDUP("设备重复/连接", "bug"),
    SESSION_TRACKING("后台中断/时长不准", "bug"),
    UI_ANIMATION("界面/动效异常", "bug"),
    CRASH_PERF("闪退/卡顿", "bug"),
    SUGGESTION("功能建议", "enhancement")
}

data class BugReportInput(
    val category: BugCategory,
    val summary: String,
    val detail: String,
    val stepsToReproduce: String = "",
    val expectedBehavior: String = "",
    val deviceAndPlayerHint: String = "",
    val includeDiagnostics: Boolean = true
)

data class DiagnosticSnapshot(
    val appVersion: String,
    val versionCode: Int,
    val deviceModel: String,
    val androidRelease: String,
    val sdkInt: Int,
    val romFingerprint: String,
    val btPermissionGranted: Boolean,
    val notificationPermissionGranted: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val notificationListenerGranted: Boolean,
    val xposedActive: Boolean,
    val backgroundServiceEnabled: Boolean,
    val trackAllMediaAsMusic: Boolean,
    val demoModeEnabled: Boolean,
    val connectedDeviceSummary: String,
    val deviceCount: Int,
    val storageBytes: Long,
    val activeAudioRouteSummary: String,
    val hasCrashLog: Boolean,
    val recentCrash: String,
    val recentEvents: String
)

data class GitHubIssuePayload(val url: String, val fullMarkdown: String, val wasTruncatedForUrl: Boolean)

object BugReportBuilder {
    const val REPO_OWNER = "aci825223"
    const val REPO_NAME = "EarStats"
    const val MAX_ISSUE_URL_CHARS = 7000
    private const val NOTICE = "\n\n> 链接内容已精简，可在 EarStats 反馈页复制或导出完整报告和日志。"
    private const val SHORT_NOTICE = "\n\n> 完整报告可复制或导出。"
    private val exportTime = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT)

    fun collectSnapshot(context: Context, uiState: MainUiState): DiagnosticSnapshot {
        val sdk = Build.VERSION.SDK_INT
        val info = runCatching {
            if (sdk >= 33) {
                context.packageManager.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
        }.getOrNull()
        fun granted(permission: String) = runCatching {
            context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        val active = uiState.activeState
        val device = active.device
        val connected = when {
            !active.isConnected -> "未连接"
            device == null -> "已连接，型号未知"
            else -> "${device.originalName} (${device.deviceType})"
        }
        return DiagnosticSnapshot(
            appVersion = DiagLog.redactSensitive(info?.versionName ?: "未知"),
            versionCode = info?.let { PackageInfoCompat.getLongVersionCode(it).toInt() } ?: 0,
            deviceModel = DiagLog.redactSensitive("${Build.MANUFACTURER} ${Build.MODEL}"),
            androidRelease = DiagLog.redactSensitive(Build.VERSION.RELEASE.orEmpty()),
            sdkInt = sdk,
            romFingerprint = DiagLog.redactSensitive(Build.DISPLAY.orEmpty()),
            btPermissionGranted = sdk < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT),
            notificationPermissionGranted = sdk < 33 || granted(Manifest.permission.POST_NOTIFICATIONS),
            batteryOptimizationIgnored = runCatching {
                context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) == true
            }.getOrDefault(false),
            notificationListenerGranted = runCatching {
                EarStatsMediaListenerService.isAccessGranted(context)
            }.getOrDefault(false),
            xposedActive = runCatching { XposedStatus.isModuleActive() }.getOrDefault(false),
            backgroundServiceEnabled = uiState.settings.backgroundServiceEnabled,
            trackAllMediaAsMusic = uiState.settings.trackAllMediaAsMusic,
            demoModeEnabled = uiState.settings.demoModeEnabled,
            connectedDeviceSummary = DiagLog.redactSensitive(connected),
            deviceCount = uiState.allDevices.size,
            storageBytes = uiState.storageBytes,
            activeAudioRouteSummary = runCatching { audioRoutes(context) }.getOrDefault("未知"),
            hasCrashLog = DiagLog.hasCrashLog(context),
            recentCrash = runCatching { DiagLog.readRecentCrash(context) }.getOrDefault(""),
            recentEvents = runCatching { DiagLog.readRecentEvents(context) }.getOrDefault("")
        )
    }

    private fun audioRoutes(context: Context): String {
        val audio = context.getSystemService(AudioManager::class.java) ?: return "未知"
        val media = if (Build.VERSION.SDK_INT >= 33) runCatching {
            audio.getAudioDevicesForAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
            )
        }.getOrNull() else null
        val outputs = media?.takeIf { it.isNotEmpty() }
            ?: audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        if (outputs.isEmpty()) return "无"
        val prefix = if (media.isNullOrEmpty()) "可用输出 " else "媒体输出 "
        return outputs.joinToString("、", prefix = prefix) {
            "type=${it.type} ${DiagLog.redactSensitive(it.productName.toString())}"
        }
    }

    fun buildIssueTitle(input: BugReportInput): String {
        val text = input.summary.trim().ifEmpty { input.detail.trim() }.lineSequence().first()
        return "[${input.category.label}] ${DiagLog.redactSensitive(text).prefix(60)}".trimEnd()
    }

    fun buildFullReportMarkdown(input: BugReportInput, snapshot: DiagnosticSnapshot?): String {
        val diagnostics = snapshot?.takeIf { input.includeDiagnostics }
        return reportBody(input, diagnostics) + logSections(diagnostics)
    }

    private fun reportBody(input: BugReportInput, snapshot: DiagnosticSnapshot?, compact: Boolean = false): String {
        val body = buildString {
            // The issue title already includes the category and the first 60 summary characters.
            if (!compact) appendLine("## 问题分类\n\n${input.category.label}")
            val summary = input.summary.trim()
            if (summary.isNotEmpty() && (!compact || summary.length > 60 || summary.lines().size > 1)) {
                appendLine("\n$summary")
            }
            if (!compact) appendLine("\n## 详细现象\n")
            appendLine(input.detail.trim())
            fun optional(heading: String, value: String) {
                if (value.isNotBlank()) appendLine("\n## $heading\n\n${value.trim()}")
            }
            optional("复现步骤", input.stepsToReproduce)
            optional("预期表现", input.expectedBehavior)
            optional("耳机与播放器", input.deviceAndPlayerHint)
            if (snapshot != null) with(snapshot) {
                fun Boolean.status() = if (this) "是" else "否"
                appendLine("\n## 运行环境与权限状态\n")
                appendLine("- 版本：EarStats $appVersion ($versionCode)")
                appendLine("- 机型：$deviceModel，Android $androidRelease (SDK $sdkInt)，ROM：$romFingerprint")
                appendLine("- 蓝牙授权：${btPermissionGranted.status()}，通知授权：${notificationPermissionGranted.status()}，" +
                    "忽略电池优化：${batteryOptimizationIgnored.status()}")
                appendLine("- 识歌通知访问：${notificationListenerGranted.status()}，LSPosed 激活：${xposedActive.status()}")
                appendLine("- 后台服务：${backgroundServiceEnabled.status()}，全部媒体计入听歌：${trackAllMediaAsMusic.status()}，" +
                    "演示模式：${demoModeEnabled.status()}")
                appendLine("- 当前耳机：$connectedDeviceSummary")
                appendLine("- 音频路由：$activeAudioRouteSummary")
                appendLine("- 设备数：$deviceCount，存储占用：$storageBytes 字节")
            }
        }
        return DiagLog.redactSensitive(body.trimEnd())
    }

    private fun logSections(snapshot: DiagnosticSnapshot?, maxChars: Int = Int.MAX_VALUE): String {
        if (snapshot == null || maxChars == 0) return ""
        return buildString {
            fun section(title: String, text: String) {
                if (text.isBlank()) return
                val tail = text.takeLast(maxChars).dropWhile { it.isLowSurrogate() }
                if (tail.isEmpty()) return
                val fence = "`".repeat(maxOf(3, (Regex("`+").findAll(tail).maxOfOrNull { it.value.length } ?: 0) + 1))
                append("\n\n<details><summary>$title</summary>\n\n$fence\n$tail\n$fence\n\n</details>")
            }
            if (snapshot.hasCrashLog) section("最近闪退堆栈（已脱敏）", snapshot.recentCrash)
            section("运行诊断日志（已脱敏）", snapshot.recentEvents)
        }.let(DiagLog::redactSensitive)
    }

    private fun String.prefix(length: Int) = take(length).dropLastWhile { it.isHighSurrogate() }

    private fun encode(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

    fun buildGitHubIssuePayload(
        input: BugReportInput,
        snapshot: DiagnosticSnapshot?,
        repoOwner: String = REPO_OWNER,
        repoName: String = REPO_NAME
    ): GitHubIssuePayload {
        val url = "https://github.com/$repoOwner/$repoName/issues/new?title=${encode(buildIssueTitle(input))}" +
            "&labels=${encode(input.category.githubLabel)}&body="
        val budget = MAX_ISSUE_URL_CHARS - url.length
        val diagnostics = snapshot?.takeIf { input.includeDiagnostics }?.let {
            // Redact BEFORE taking a suffix, even for externally provided snapshots.
            it.copy(recentCrash = DiagLog.redactSensitive(it.recentCrash),
                recentEvents = DiagLog.redactSensitive(it.recentEvents))
        }
        val body = reportBody(input, diagnostics)
        val full = body + logSections(diagnostics)
        val encoded = encode(full)
        if (encoded.length <= budget) return GitHubIssuePayload(url + encoded, full, false)

        // Search in characters but measure the exact encoded size, including markup and the notice.
        val notice = encode(NOTICE)
        val base = encode(body)
        val shortBody = when {
            base.length + notice.length <= budget -> {
                val logs = fitEncoded(budget - base.length - notice.length) { logSections(diagnostics, it) }
                base + logs + notice
            }
            else -> {
                // Reclaim duplicate headings before sacrificing any user-provided details.
                val shortNotice = encode(SHORT_NOTICE)
                val compact = reportBody(input, diagnostics, compact = true)
                val available = budget - shortNotice.length
                val compactBody = encode(compact)
                if (compactBody.length <= available) {
                    compactBody + shortNotice
                } else {
                    val form = reportBody(input, null, compact = true)
                    fitEncoded(available) { form.prefix(it) } + shortNotice
                }
            }
        }
        return GitHubIssuePayload(url + shortBody, full, true)
    }

    private fun fitEncoded(budget: Int, render: (Int) -> String): String {
        var low = 0
        var high = budget
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (encode(render(mid)).length <= budget) low = mid else high = mid - 1
        }
        return encode(render(low))
    }

    @Synchronized
    fun exportReportFile(context: Context, markdown: String): File {
        val dir = File(context.cacheDir, "diag_exports")
        dir.mkdirs()
        val file = File(dir, "EarStats-BugReport-${exportTime.format(LocalDateTime.now())}.txt")
        file.writeText(DiagLog.redactSensitive(markdown), Charsets.UTF_8)
        dir.listFiles().orEmpty().filter { it.isFile && it != file }
            .sortedByDescending { it.lastModified() }.drop(4).forEach {
                if (!it.delete() && it.exists()) throw java.io.IOException("无法清理过期的诊断报告")
            }
        return file
    }
}
