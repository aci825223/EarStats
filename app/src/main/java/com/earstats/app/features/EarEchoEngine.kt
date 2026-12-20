package com.earstats.app.features

import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.TrackPlay
import com.earstats.app.data.WearSession
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

enum class EchoKind { YEAR_AGO_TODAY, WEEKDAY_MOMENT, FIRST_MEET, PAST_FAVORITE }

data class EarEcho(
    val kind: EchoKind,
    val badge: String,
    val headline: String,
    val detail: String,
    val deviceId: String?,
    val timestampMs: Long
)

/**
 * Pure "Ear Echo" picker: surfaces one poetic listening memory from strictly before today.
 * Priority: year-ago today -> first-meet anniversary/milestone -> same weekday & hour -> past favorite.
 * The caller's lists are respected as-is (no demo filtering here).
 */
object EarEchoEngine {
    private val TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
    private val MILESTONE_DAYS = setOf(30L, 100L, 365L, 730L, 1000L)
    private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    fun echoForToday(
        devices: List<HeadphoneDevice>,
        wearSessions: List<WearSession>,
        tracks: List<TrackPlay>,
        nowMs: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): EarEcho? {
        val now = Instant.ofEpochMilli(nowMs).atZone(zone)
        val today = now.toLocalDate()
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val deviceNames = devices.associate { it.deviceId to it.displayName }
        // Only history strictly before today's local midnight is eligible.
        val pastTracks = tracks.filter { it.startTime < todayStart }
        val pastSessions = wearSessions.filter { it.startTime < todayStart }

        yearAgoEcho(today, pastTracks, pastSessions, deviceNames, zone)?.let { return it }
        firstMeetEcho(today, devices, zone)?.let { return it }
        weekdayMomentEcho(today, now, pastTracks, deviceNames, zone)?.let { return it }
        pastFavoriteEcho(today, pastTracks, deviceNames, zone)?.let { return it }
        return null
    }

    private fun yearAgoEcho(
        today: LocalDate,
        pastTracks: List<TrackPlay>,
        pastSessions: List<WearSession>,
        deviceNames: Map<String, String>,
        zone: ZoneId
    ): EarEcho? {
        val matchingTracks = pastTracks.filter { play ->
            val date = localDate(play.startTime, zone)
            date.year < today.year && date.monthValue == today.monthValue && date.dayOfMonth == today.dayOfMonth
        }
        if (matchingTracks.isNotEmpty()) {
            val play = matchingTracks.sortedWith(
                compareByDescending<TrackPlay> { it.startTime }
                    .thenBy { it.id }
                    .thenBy { it.title }
                    .thenBy { it.artist }
            ).first()
            val date = localDate(play.startTime, zone)
            val years = today.year - date.year
            val clock = localTimeLabel(play.startTime, zone)
            val deviceName = deviceName(play.deviceId, deviceNames)
            val title = trackTitle(play.title)
            val artist = play.artist.trim()
            val detail = if (artist.isNotEmpty()) {
                "$artist · 那段旋律，今天还在耳边吗？"
            } else {
                "那段旋律，今天还在耳边吗？"
            }
            return EarEcho(
                kind = EchoKind.YEAR_AGO_TODAY,
                badge = "去年今日",
                headline = "${years}年前的今天 $clock，你用 $deviceName 听了《$title》",
                detail = detail,
                deviceId = play.deviceId.takeIf { it.isNotBlank() },
                timestampMs = play.startTime
            )
        }
        val matchingSessions = pastSessions.filter { session ->
            val date = localDate(session.startTime, zone)
            date.year < today.year && date.monthValue == today.monthValue && date.dayOfMonth == today.dayOfMonth
        }
        if (matchingSessions.isNotEmpty()) {
            val session = matchingSessions.sortedWith(
                compareByDescending<WearSession> { it.startTime }
                    .thenBy { it.id }
            ).first()
            val date = localDate(session.startTime, zone)
            val years = today.year - date.year
            val clock = localTimeLabel(session.startTime, zone)
            val deviceName = deviceName(session.deviceId, deviceNames)
            return EarEcho(
                kind = EchoKind.YEAR_AGO_TODAY,
                badge = "去年今日",
                headline = "${years}年前的今天 $clock，你戴上了 $deviceName",
                detail = "那天你佩戴了 ${formatDuration(session.durationMs)}，声音替你记住了这一天。",
                deviceId = session.deviceId.takeIf { it.isNotBlank() },
                timestampMs = session.startTime
            )
        }
        return null
    }

    private fun firstMeetEcho(today: LocalDate, devices: List<HeadphoneDevice>, zone: ZoneId): EarEcho? {
        val anniversaries = devices.mapNotNull { device ->
            val firstDate = localDate(device.firstSeenAt, zone)
            if (firstDate.year < today.year &&
                firstDate.monthValue == today.monthValue &&
                firstDate.dayOfMonth == today.dayOfMonth
            ) {
                FirstMeetAnniversary(
                    device = device,
                    years = today.year - firstDate.year,
                    days = ChronoUnit.DAYS.between(firstDate, today).toInt()
                )
            } else {
                null
            }
        }.sortedWith(
            compareByDescending<FirstMeetAnniversary> { it.years }
                .thenBy { it.device.firstSeenAt }
                .thenBy { it.device.deviceId }
        )
        anniversaries.firstOrNull()?.let { anniversary ->
            val name = anniversary.device.displayName
            return EarEcho(
                kind = EchoKind.FIRST_MEET,
                badge = "初见纪念",
                headline = "${anniversary.years} 年前的今天，你第一次戴上 $name",
                detail = "从那天起，它已经陪你走过了 ${anniversary.days} 天。",
                deviceId = anniversary.device.deviceId,
                timestampMs = anniversary.device.firstSeenAt
            )
        }

        val milestones = devices.mapNotNull { device ->
            val firstDate = localDate(device.firstSeenAt, zone)
            val days = ChronoUnit.DAYS.between(firstDate, today)
            if (days >= 30L && days in MILESTONE_DAYS) FirstMeetMilestone(device, days) else null
        }.sortedWith(
            compareByDescending<FirstMeetMilestone> { it.days }
                .thenBy { it.device.firstSeenAt }
                .thenBy { it.device.deviceId }
        )
        milestones.firstOrNull()?.let { milestone ->
            val name = milestone.device.displayName
            val dayLabel = milestone.days.toInt()
            val headline = when (milestone.days) {
                365L -> "今天是 $name 陪你满 1 周年的日子"
                730L -> "今天是 $name 陪你满 2 周年的日子"
                else -> "今天是你和 $name 相遇的第 $dayLabel 天"
            }
            return EarEcho(
                kind = EchoKind.FIRST_MEET,
                badge = "初见纪念",
                headline = headline,
                detail = "从初见那天起，它已经陪你走过了 $dayLabel 天。",
                deviceId = milestone.device.deviceId,
                timestampMs = milestone.device.firstSeenAt
            )
        }
        return null
    }

    private fun weekdayMomentEcho(
        today: LocalDate,
        now: ZonedDateTime,
        pastTracks: List<TrackPlay>,
        deviceNames: Map<String, String>,
        zone: ZoneId
    ): EarEcho? {
        val currentHour = now.hour
        val candidates = pastTracks.filter { play ->
            val dateTime = localDateTime(play.startTime, zone)
            val daysAgo = ChronoUnit.DAYS.between(dateTime.toLocalDate(), today)
            daysAgo >= 7L &&
                dateTime.dayOfWeek == today.dayOfWeek &&
                hourDistance(dateTime.hour, currentHour) <= 2
        }
        if (candidates.isEmpty()) return null
        val ordered = candidates.sortedWith(
            compareByDescending<TrackPlay> { it.startTime }
                .thenBy { it.id }
                .thenBy { it.title }
                .thenBy { it.artist }
        )
        val pick = ordered[deterministicIndex(today, ordered.size)]
        val dateTime = localDateTime(pick.startTime, zone)
        val daysAgo = ChronoUnit.DAYS.between(dateTime.toLocalDate(), today)
        val weeksAgo = (daysAgo / 7L).coerceAtLeast(1L)
        val weekdayLabel = weekdayLabel(dateTime.dayOfWeek)
        val clock = dateTime.format(TIME_FORMAT)
        val deviceName = deviceName(pick.deviceId, deviceNames)
        val title = trackTitle(pick.title)
        val artist = pick.artist.trim()
        val detail = if (artist.isNotEmpty()) {
            "$artist · 同样是$weekdayLabel，同样的时刻，那时的旋律又回来了。"
        } else {
            "同样是$weekdayLabel，同样的时刻，那时的旋律又回来了。"
        }
        return EarEcho(
            kind = EchoKind.WEEKDAY_MOMENT,
            badge = "每周此刻",
            headline = "${weeksAgo} 周前的$weekdayLabel $clock，你用 $deviceName 听了《$title》",
            detail = detail,
            deviceId = pick.deviceId.takeIf { it.isNotBlank() },
            timestampMs = pick.startTime
        )
    }

    private fun pastFavoriteEcho(
        today: LocalDate,
        pastTracks: List<TrackPlay>,
        deviceNames: Map<String, String>,
        zone: ZoneId
    ): EarEcho? {
        val candidates = pastTracks.filter { play ->
            ChronoUnit.DAYS.between(localDate(play.startTime, zone), today) >= 1L
        }
        if (candidates.isEmpty()) return null
        val ordered = candidates.sortedWith(
            compareByDescending<TrackPlay> { it.startTime }
                .thenBy { it.id }
                .thenBy { it.title }
                .thenBy { it.artist }
        )
        val pick = ordered[deterministicIndex(today, ordered.size)]
        val date = localDate(pick.startTime, zone)
        val daysAgo = ChronoUnit.DAYS.between(date, today)
        val deviceName = deviceName(pick.deviceId, deviceNames)
        val title = trackTitle(pick.title)
        val artist = pick.artist.trim()
        val detail = if (artist.isNotEmpty()) {
            "$artist · 有些旋律，隔了几天再遇见依然熟悉。"
        } else {
            "有些旋律，隔了几天再遇见依然熟悉。"
        }
        return EarEcho(
            kind = EchoKind.PAST_FAVORITE,
            badge = "往日耳迹",
            headline = "${daysAgo} 天前，你用 $deviceName 听过《$title》",
            detail = detail,
            deviceId = pick.deviceId.takeIf { it.isNotBlank() },
            timestampMs = pick.startTime
        )
    }

    private fun localDateTime(ms: Long, zone: ZoneId): ZonedDateTime =
        Instant.ofEpochMilli(ms).atZone(zone)

    private fun localDate(ms: Long, zone: ZoneId): LocalDate = localDateTime(ms, zone).toLocalDate()

    private fun localTimeLabel(ms: Long, zone: ZoneId): String = localDateTime(ms, zone).format(TIME_FORMAT)

    private fun deviceName(deviceId: String, names: Map<String, String>): String =
        names[deviceId]?.takeIf { it.isNotBlank() }
            ?: deviceId.takeIf { it.isNotBlank() }
            ?: "耳机"

    private fun trackTitle(title: String): String = title.trim().ifBlank { "无名旋律" }

    private fun weekdayLabel(dayOfWeek: DayOfWeek): String = WEEKDAY_LABELS[dayOfWeek.value - 1]

    private fun hourDistance(a: Int, b: Int): Int {
        val diff = abs(a - b)
        return min(diff, 24 - diff)
    }

    private fun deterministicIndex(today: LocalDate, size: Int): Int =
        Math.floorMod(today.toEpochDay(), size.toLong()).toInt()

    private fun formatDuration(ms: Long): String {
        val totalMinutes = ms.coerceAtLeast(0L) / 60_000L
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分钟"
            hours > 0 -> "$hours 小时"
            minutes > 0 -> "$minutes 分钟"
            else -> "不到 1 分钟"
        }
    }

    private data class FirstMeetAnniversary(val device: HeadphoneDevice, val years: Int, val days: Int)
    private data class FirstMeetMilestone(val device: HeadphoneDevice, val days: Long)
}
