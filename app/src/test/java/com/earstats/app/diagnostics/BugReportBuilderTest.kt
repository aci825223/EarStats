package com.earstats.app.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class BugReportBuilderTest {
    private val address = "9C:DE:F0:90:A4:18"
    private val masked = "**:**:**:**:A4:18"
    private val form = BugReportInput(
        category = BugCategory.SONG_RECOGNITION,
        summary = "  蓝牙 + USB  ",
        detail = "切换播放器后 & 无法识歌 #1\n第二行仍然保留"
    )
    private val snapshot = DiagnosticSnapshot(
        appVersion = "2.2.0", versionCode = 6, deviceModel = "Test Phone", androidRelease = "15",
        sdkInt = 35, romFingerprint = "ROM 1", btPermissionGranted = true,
        notificationPermissionGranted = false, batteryOptimizationIgnored = true,
        notificationListenerGranted = true, xposedActive = false, backgroundServiceEnabled = true,
        trackAllMediaAsMusic = false, demoModeEnabled = false, connectedDeviceSummary = "TWS $address",
        deviceCount = 3, storageBytes = 4096L, activeAudioRouteSummary = "type=8 $address",
        hasCrashLog = true, recentCrash = "IllegalStateException: $address", recentEvents = "12:34:56 [BT] $address"
    )

    private fun body(payload: GitHubIssuePayload) =
        URLDecoder.decode(payload.url.substringAfter("&body="), "UTF-8")

    @Test fun redactionHandlesMultipleMacsAndPreservesOtherColons() {
        val text = "12:34:56.789 [BT] bt:mac:$address, XX:XX:XX:XX:A4:18\n" +
            "Caused by: $address at Test.kt:42 / 0a:bc:de:f0:ab:cd"
        val expected = "12:34:56.789 [BT] bt:mac:$masked, $masked\n" +
            "Caused by: $masked at Test.kt:42 / **:**:**:**:ab:cd"
        assertEquals(expected, DiagLog.redactSensitive(text))
        assertEquals(expected, DiagLog.redactSensitive(expected))
        assertEquals("12:34:56", DiagLog.redactSensitive("12:34:56"))
        assertEquals("bt:mac:$masked / bt:mac:$masked",
            DiagLog.redactSensitive("bt:mac:XX:XX:XX:XX:A4:18 / bt:mac:$address"))
    }

    @Test fun rollingEventsKeepsOnlyCompleteUtf8LinesInTheNewest32KiB() {
        val line = "连接 🎧\n"
        val result = DiagLog.rollLog(line.repeat(6_000).toByteArray(),
            "末尾\n".toByteArray(), 64 * 1024, 32 * 1024)
        assertTrue(result.size in (32 * 1024 - line.toByteArray().size)..(32 * 1024))
        assertEquals(line.repeat((result.size - "末尾\n".toByteArray().size) / line.toByteArray().size) + "末尾\n",
            result.decodeToString(throwOnInvalidSequence = true))
    }

    @Test fun crashLimitPreservesUtf8AndTheNewestCrashHeader() {
        val limit = 32 * 1024
        val prior = "历史".repeat(5_460).toByteArray()
        val trace = "main IllegalStateException\n🎧\n"
        val merged = DiagLog.rollLog(prior, trace.toByteArray(), limit, limit)
        assertTrue(merged.size <= limit)
        assertTrue(merged.decodeToString(throwOnInvalidSequence = true).endsWith(trace))
        val huge = DiagLog.rollLog(prior, (trace + "中🎧".repeat(10_000)).toByteArray(), limit, limit)
        assertTrue(huge.size <= limit)
        assertTrue(huge.decodeToString(throwOnInvalidSequence = true).startsWith(trace))
    }

    @Test fun loggingWithoutAndroidKeepsOnlyNewestBoundedSingleLines() {
        repeat(161) { DiagLog.log("Event", "index=$it") }
        DiagLog.log("BT", "$address\nsecond line\r" + "中".repeat(400))
        val lines = DiagLog.recentLines(300).lines()
        assertEquals(160, lines.size)
        assertTrue(lines.first().endsWith("index=2"))
        assertEquals(320, lines.last().length)
        assertTrue(lines.last().matches(Regex("""\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3} \[BT] .*""")))
        assertTrue(lines.last().contains("$masked second line "))
        assertEquals(lines.last(), DiagLog.recentLines(1))
        assertEquals("", DiagLog.recentLines(0))
    }

    @Test fun titleUsesSummaryOrFirstDetailLineAndLimitsItsLength() {
        assertEquals("[识歌异常] 蓝牙 + USB", BugReportBuilder.buildIssueTitle(form))
        assertEquals("[识歌异常] 切换播放器后 & 无法识歌 #1",
            BugReportBuilder.buildIssueTitle(form.copy(summary = "  ")))
        assertEquals("[识歌异常] " + "字".repeat(60),
            BugReportBuilder.buildIssueTitle(form.copy(summary = "字".repeat(100))))
        assertEquals("[识歌异常] $masked", BugReportBuilder.buildIssueTitle(form.copy(summary = address)))
    }

    @Test fun fullReportIncludesOptionalFieldsAndRedactsEverySection() {
        val input = form.copy(stepsToReproduce = "1. 连接\n2. 播放", expectedBehavior = "正常识别",
            deviceAndPlayerHint = "耳机 $address")
        val report = BugReportBuilder.buildFullReportMarkdown(input, snapshot.copy(
            appVersion = address, deviceModel = address, androidRelease = address, romFingerprint = address
        ))
        for (heading in listOf("问题分类", "详细现象", "复现步骤", "预期表现", "耳机与播放器", "运行环境与权限状态")) {
            assertTrue(heading, "## $heading" in report)
        }
        assertTrue(input.detail in report)
        assertTrue(input.stepsToReproduce in report)
        assertTrue(input.expectedBehavior in report)
        assertTrue("耳机 $masked" in report)
        assertTrue("4096" in report)
        assertTrue("<details><summary>最近闪退堆栈（已脱敏）</summary>\n\n```\nIllegalStateException: $masked" in report)
        assertTrue("<details><summary>运行诊断日志（已脱敏）</summary>" in report)
        assertTrue("12:34:56 [BT] $masked\n```\n\n</details>" in report)
        assertFalse(address in report)
    }

    @Test fun optOutAndMissingSnapshotOmitAllDiagnosticsAndEmptyFields() {
        val input = form.copy(includeDiagnostics = false)
        val report = BugReportBuilder.buildFullReportMarkdown(input, snapshot)
        assertEquals(report, BugReportBuilder.buildFullReportMarkdown(form, null))
        assertTrue(form.detail in report)
        for (part in listOf("复现步骤", "预期表现", "耳机与播放器", "运行环境", "Test Phone", "<details>", masked)) {
            assertFalse(part, part in report)
        }
        val payload = BugReportBuilder.buildGitHubIssuePayload(input, snapshot)
        assertEquals(report, body(payload))
        assertEquals(report, payload.fullMarkdown)
    }

    @Test fun emptyOrDisabledLogsDoNotCreateDetailsBlocks() {
        val noCrash = snapshot.copy(hasCrashLog = false, recentEvents = " ")
        val report = BugReportBuilder.buildFullReportMarkdown(form, noCrash)
        assertTrue("运行环境与权限状态" in report)
        assertFalse("<details>" in report)
        assertFalse("<details>" in BugReportBuilder.buildFullReportMarkdown(form,
            snapshot.copy(recentCrash = "\n", recentEvents = "")))
    }

    @Test fun normalIssueEncodesTitleLabelAndBodyExactlyOnce() {
        val payload = BugReportBuilder.buildGitHubIssuePayload(form, snapshot)
        assertTrue(payload.url.startsWith("https://github.com/aci825223/EarStats/issues/new?title="))
        assertTrue("%20%2B%20USB&labels=bug&body=" in payload.url)
        assertFalse('+' in payload.url)
        assertFalse(' ' in payload.url)
        assertFalse(payload.wasTruncatedForUrl)
        assertEquals(BugReportBuilder.buildFullReportMarkdown(form, snapshot), body(payload))
        assertEquals(payload.fullMarkdown, body(payload))
        val suggestion = BugReportBuilder.buildGitHubIssuePayload(
            form.copy(category = BugCategory.SUGGESTION), null, "owner", "repo")
        assertTrue(suggestion.url.startsWith("https://github.com/owner/repo/issues/new?title="))
        assertTrue("&labels=enhancement&body=" in suggestion.url)
    }

    @Test fun oversizedLogsKeepDescriptionEnvironmentAndLatestEvents() {
        val huge = snapshot.copy(
            recentCrash = "CRASH_START" + "闪".repeat(20_000) + "CRASH_END",
            recentEvents = "EVENT_START" + "🎧".repeat(20_000) + "$address EVENT_END"
        )
        val payload = BugReportBuilder.buildGitHubIssuePayload(form, huge)
        assertTrue(payload.wasTruncatedForUrl)
        assertTrue(payload.url.length <= BugReportBuilder.MAX_ISSUE_URL_CHARS)
        assertEquals(BugReportBuilder.buildFullReportMarkdown(form, huge), payload.fullMarkdown)
        val shortened = body(payload)
        for (part in listOf(form.detail, "Test Phone", "type=8 $masked", "CRASH_END", "$masked EVENT_END", "导出")) {
            assertTrue(part, part in shortened)
        }
        assertFalse("CRASH_START" in shortened)
        assertFalse("EVENT_START" in shortened)
        assertFalse(address in shortened)
        assertFalse('�' in shortened || '?' in shortened)
    }

    @Test fun nearLimitReportKeepsDescriptionAndEnvironmentAlongsideNotice() {
        val noLogs = snapshot.copy(recentCrash = "", recentEvents = "")
        val normal = BugReportBuilder.buildGitHubIssuePayload(form, noLogs)
        val spare = BugReportBuilder.MAX_ISSUE_URL_CHARS - normal.url.length
        val exact = form.copy(detail = form.detail + "a".repeat(spare))
        val atLimit = BugReportBuilder.buildGitHubIssuePayload(exact, noLogs)
        assertEquals(BugReportBuilder.MAX_ISSUE_URL_CHARS, atLimit.url.length)
        assertFalse(atLimit.wasTruncatedForUrl)
        val shortened = BugReportBuilder.buildGitHubIssuePayload(exact, snapshot)
        assertTrue(shortened.wasTruncatedForUrl)
        assertTrue(shortened.url.length <= BugReportBuilder.MAX_ISSUE_URL_CHARS)
        assertTrue(exact.detail in body(shortened))
        assertTrue("Test Phone" in body(shortened))
        assertTrue("导出" in body(shortened))
    }

    @Test fun oversizedDescriptionStillHasACompleteOfflineCopy() {
        val input = form.copy(detail = "开头" + "🎧中文".repeat(3_000) + "末尾", includeDiagnostics = false)
        val payload = BugReportBuilder.buildGitHubIssuePayload(input, snapshot)
        assertTrue(payload.wasTruncatedForUrl)
        assertTrue(payload.url.length <= BugReportBuilder.MAX_ISSUE_URL_CHARS)
        assertTrue(input.detail in payload.fullMarkdown)
        assertTrue("开头" in body(payload))
        assertFalse("末尾" in body(payload))
        assertFalse("Test Phone" in payload.fullMarkdown)
    }
}
