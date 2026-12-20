package com.earstats.app.features

import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.DevicePeriodDetailStats
import com.earstats.app.data.DeviceType
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.HourlyBucket
import com.earstats.app.data.MetricMode
import com.earstats.app.data.StatsPeriod
import com.earstats.app.data.TimeOfDayShare
import com.earstats.app.data.TopTrackStat
import com.earstats.app.data.TrackPlay
import com.earstats.app.data.WearSession
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PassportEchoNightDriftTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val minute = 60_000L
    private val hour = 3_600_000L

    private fun at(local: String, tz: ZoneId = zone): Long =
        LocalDateTime.parse(local).atZone(tz).toInstant().toEpochMilli()

    private fun device(
        id: String,
        firstSeenAt: Long = at("2024-01-01T00:00"),
        name: String = "Device $id",
        isDemo: Boolean = false
    ) = HeadphoneDevice(
        deviceId = id,
        originalName = name,
        customName = null,
        deviceType = DeviceType.TWS,
        iconKey = DeviceIconKey.BUDS_CASE,
        vendorInfo = "Test",
        firstSeenAt = firstSeenAt,
        lastSeenAt = firstSeenAt,
        isDemo = isDemo
    )

    private fun detailStats(
        device: HeadphoneDevice = device("a"),
        lifetimeWearMs: Long = 0L,
        lifetimeMusicMs: Long = 0L,
        spanDays: Int = 0,
        periodDurationMs: Long = 0L,
        firstUsedDateLabel: String = "2024年01月01日",
        peakHour: Int = 0,
        peakHourRangeLabel: String = "",
        hourlyBuckets: List<HourlyBucket> = emptyList(),
        peakTimeOfDay: TimeOfDayShare? = null,
        longestSessionMs: Long = 0L,
        validVolumeMs: Long = 0L,
        safeVolumePercent: Float = 0f,
        topTracks: List<TopTrackStat> = emptyList()
    ): DevicePeriodDetailStats = DevicePeriodDetailStats(
        device = device,
        period = StatsPeriod.ALL,
        periodLabel = "全部时间",
        periodOffset = 0,
        metricMode = MetricMode.WEAR,
        lifetimeWearMs = lifetimeWearMs,
        lifetimeMusicMs = lifetimeMusicMs,
        shareOfAllWearPercent = 0f,
        shareOfAllMusicPercent = 0f,
        firstUsedAt = device.firstSeenAt,
        lastUsedAt = device.lastSeenAt,
        firstUsedDateLabel = firstUsedDateLabel,
        lastUsedDateLabel = firstUsedDateLabel,
        spanDays = spanDays,
        periodDurationMs = periodDurationMs,
        periodWearMs = periodDurationMs,
        periodMusicMs = 0L,
        previousPeriodDurationMs = null,
        deltaVsPreviousMs = null,
        deltaPercent = null,
        trendPoints = emptyList(),
        previousTrendPoints = emptyList(),
        sessionCount = 0,
        avgSessionMs = 0L,
        avgVolumeDb = 0f,
        maxVolumeDb = 0f,
        safeVolumeMs = 0L,
        validVolumeMs = validVolumeMs,
        safeVolumePercent = safeVolumePercent,
        hourlyBuckets = hourlyBuckets,
        peakHour = peakHour,
        peakHourRangeLabel = peakHourRangeLabel,
        timeOfDayShares = emptyList(),
        peakTimeOfDay = peakTimeOfDay,
        weekdayBuckets = emptyList(),
        peakWeekdayLabel = "",
        peakWeekdaySharePercent = 0,
        longestSessionMs = longestSessionMs,
        longestDayMs = 0L,
        longestStreakDays = 0,
        activeDaysCount = 0,
        topTracks = topTracks,
        topApps = emptyList(),
        recentSessions = emptyList(),
        recentTracks = emptyList()
    )

    // ---------------------------------------------------------------- Passport

    @Test
    fun passportLocksAllStampsForUnusedDevice() {
        val passport = HeadphonePassportBuilder.build(detailStats())
        assertEquals("随行声伴", passport.titleBadge)
        assertEquals(0, passport.unlockedCount)
        assertEquals(6, passport.stamps.size)
        assertTrue(passport.stamps.none { it.unlocked })
        assertNull(passport.favoriteTrackLabel)
        assertEquals("暂无记录", passport.peakTimeLabel)
    }

    @Test
    fun passportUnlocksMilestonesProgressively() {
        val onlyFirst = HeadphonePassportBuilder.build(
            detailStats(lifetimeWearMs = 1 * hour, periodDurationMs = 1 * hour, peakHour = 14)
        )
        assertEquals(listOf("初见"), onlyFirst.stamps.filter { it.unlocked }.map { it.title })
        assertEquals(1, onlyFirst.unlockedCount)

        val tenHours = HeadphonePassportBuilder.build(
            detailStats(
                lifetimeWearMs = 12 * hour,
                periodDurationMs = 12 * hour,
                peakHour = 14,
                peakHourRangeLabel = "14:00-15:00",
                longestSessionMs = 1 * hour,
                validVolumeMs = 0L,
                safeVolumePercent = 0f
            )
        )
        assertEquals(listOf("初见", "十小时"), tenHours.stamps.filter { it.unlocked }.map { it.title })
        assertEquals(2, tenHours.unlockedCount)
        assertEquals("14:00-15:00", tenHours.peakTimeLabel)
        assertEquals("随行声伴", tenHours.titleBadge)
    }

    @Test
    fun passportUnlocksAllSixStampsAndFormatsFavoriteTrack() {
        val track = TopTrackStat(
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            packageName = "com.netease.cloudmusic",
            appLabel = "网易云音乐",
            playCount = 12,
            totalDurationMs = 45 * minute,
            lastPlayedAt = at("2026-01-02T20:00")
        )
        val buckets = (0..23).map { HourlyBucket(it, if (it == 23) 60 * minute else 0L, if (it == 23) 1f else 0f) }
        val passport = HeadphonePassportBuilder.build(
            detailStats(
                device = device("a", name = "AirPods Pro"),
                lifetimeWearMs = 120 * hour,
                lifetimeMusicMs = 80 * hour,
                spanDays = 420,
                periodDurationMs = 120 * hour,
                firstUsedDateLabel = "2024年03月10日",
                peakHour = 23,
                peakHourRangeLabel = "23:00-00:00",
                hourlyBuckets = buckets,
                longestSessionMs = 3 * hour,
                validVolumeMs = 50 * hour,
                safeVolumePercent = 96f,
                topTracks = listOf(track)
            )
        )
        assertEquals("AirPods Pro", passport.deviceName)
        assertEquals("深夜独行者", passport.titleBadge)
        assertEquals("2024年03月10日", passport.firstMetDate)
        assertEquals(420, passport.companionDays)
        assertEquals(120 * hour, passport.lifetimeWearMs)
        assertEquals(80 * hour, passport.lifetimeMusicMs)
        assertEquals("23:00-00:00", passport.peakTimeLabel)
        assertEquals("《晴天》 · 周杰伦", passport.favoriteTrackLabel)
        assertEquals(3 * hour, passport.longestSessionMs)
        assertEquals(6, passport.unlockedCount)
        assertTrue(passport.stamps.all { it.unlocked })
        assertEquals(
            listOf("初见", "十小时", "百小时", "深夜陪伴", "长途同行", "护耳模范"),
            passport.stamps.map { it.title }
        )
    }

    @Test
    fun passportTitleBadgesFollowPoeticPriority() {
        fun title(
            peakHour: Int,
            lifetimeWearMs: Long,
            periodDurationMs: Long = lifetimeWearMs,
            safePercent: Float = 0f,
            validVolumeMs: Long = 0L
        ): String = HeadphonePassportBuilder.build(
            detailStats(
                lifetimeWearMs = lifetimeWearMs,
                periodDurationMs = periodDurationMs,
                peakHour = peakHour,
                validVolumeMs = validVolumeMs,
                safeVolumePercent = safePercent
            )
        ).titleBadge

        assertEquals("深夜独行者", title(23, 150 * hour, safePercent = 98f, validVolumeMs = hour))
        assertEquals("深夜独行者", title(2, 5 * hour))
        assertEquals("通勤老友", title(8, 150 * hour))
        assertEquals("通勤老友", title(18, 5 * hour))
        assertEquals("百小时挚友", title(14, 100 * hour))
        assertEquals("护耳典范", title(14, 50 * hour, safePercent = 95f, validVolumeMs = hour))
        assertEquals("护耳典范", title(14, 5 * hour, safePercent = 99f, validVolumeMs = hour))
        assertEquals("随行声伴", title(14, 50 * hour, safePercent = 94f, validVolumeMs = hour))
        assertEquals("随行声伴", title(14, 5 * hour, safePercent = 99f, validVolumeMs = 0L))
        // An empty period (peakHour defaults to 0) must not be mistaken for a night owl.
        assertEquals("随行声伴", title(0, 5 * hour, periodDurationMs = 0L))
    }

    @Test
    fun passportNightStampUsesLateHourlyBucket() {
        val lateBucket = (0..23).map { HourlyBucket(it, if (it == 1) 31 * minute else 0L, 0f) }
        val unlocked = HeadphonePassportBuilder.build(
            detailStats(
                lifetimeWearMs = 5 * hour,
                periodDurationMs = 5 * hour,
                peakHour = 14,
                hourlyBuckets = lateBucket
            )
        )
        assertTrue(unlocked.stamps.first { it.id == "night_companion" }.unlocked)
        assertEquals("随行声伴", unlocked.titleBadge)

        val shortBucket = (0..23).map { HourlyBucket(it, if (it == 1) 30 * minute else 0L, 0f) }
        val locked = HeadphonePassportBuilder.build(
            detailStats(
                lifetimeWearMs = 5 * hour,
                periodDurationMs = 5 * hour,
                peakHour = 14,
                hourlyBuckets = shortBucket
            )
        )
        assertFalse(locked.stamps.first { it.id == "night_companion" }.unlocked)
    }

    // ---------------------------------------------------------------- EarEcho

    private fun track(
        id: Long,
        startMs: Long,
        title: String = "晴天",
        artist: String = "周杰伦",
        deviceId: String = "a",
        isDemo: Boolean = false
    ) = TrackPlay(
        id = id,
        deviceId = deviceId,
        wearSessionId = null,
        packageName = "com.netease.cloudmusic",
        title = title,
        artist = artist,
        album = "叶惠美",
        startTime = startMs,
        endTime = startMs + 4 * minute,
        durationMs = 4 * minute,
        isDemo = isDemo
    )

    private fun wear(id: Long, startMs: Long, minutes: Int = 30, deviceId: String = "a") =
        WearSession(id, deviceId, startMs, startMs + minutes * minute, minutes * minute, 50f, 70f, "test")

    @Test
    fun echoPrioritizesYearAgoToday() {
        val now = at("2026-06-10T21:30")
        val today = LocalDate.parse("2026-06-10")
        val devices = listOf(device("a", firstSeenAt = at("2026-05-01T10:00"), name = "AirPods Pro"))
        val todayTrack = track(1, at("2026-06-10T09:00"), title = "今天的歌")
        val yearAgo = track(2, at("2024-06-10T20:15"), title = "晴天")
        val weekdayMatch = track(3, at("${today.minusWeeks(1)}T21:10"), title = "周三的歌")
        val echo = EarEchoEngine.echoForToday(devices, emptyList(), listOf(todayTrack, yearAgo, weekdayMatch), now, zone)
        assertNotNull(echo)
        echo!!
        assertEquals(EchoKind.YEAR_AGO_TODAY, echo.kind)
        assertEquals("去年今日", echo.badge)
        assertEquals("2年前的今天 20:15，你用 AirPods Pro 听了《晴天》", echo.headline)
        assertEquals("a", echo.deviceId)
        assertEquals(yearAgo.startTime, echo.timestampMs)
        assertTrue(echo.detail.contains("周杰伦"))
    }

    @Test
    fun echoFallsBackToYearAgoWearSession() {
        val now = at("2026-06-10T21:30")
        val session = wear(1, at("2025-06-10T08:05"), minutes = 45, deviceId = "a")
        val echo = EarEchoEngine.echoForToday(
            devices = listOf(device("a", name = "Sony WH")),
            wearSessions = listOf(session),
            tracks = emptyList(),
            nowMs = now,
            zone = zone
        )
        assertNotNull(echo)
        echo!!
        assertEquals(EchoKind.YEAR_AGO_TODAY, echo.kind)
        assertEquals("去年今日", echo.badge)
        assertEquals("1年前的今天 08:05，你戴上了 Sony WH", echo.headline)
        assertEquals("a", echo.deviceId)
        assertEquals(session.startTime, echo.timestampMs)
        assertTrue(echo.detail.contains("45 分钟"))
    }

    @Test
    fun echoFindsFirstMeetAnniversaryAndMilestones() {
        val now = at("2026-06-10T21:30")
        val today = LocalDate.parse("2026-06-10")
        val anniversaryDevice = device("a", firstSeenAt = at("2024-06-10T12:00"), name = "AirPods Pro")
        val weekdayTrack = track(1, at("${today.minusWeeks(1)}T21:00"))
        val anniversary = EarEchoEngine.echoForToday(
            devices = listOf(anniversaryDevice),
            wearSessions = emptyList(),
            tracks = listOf(weekdayTrack),
            nowMs = now,
            zone = zone
        )
        assertNotNull(anniversary)
        anniversary!!
        assertEquals(EchoKind.FIRST_MEET, anniversary.kind)
        assertEquals("初见纪念", anniversary.badge)
        assertEquals("2 年前的今天，你第一次戴上 AirPods Pro", anniversary.headline)
        assertEquals("a", anniversary.deviceId)
        assertEquals(anniversaryDevice.firstSeenAt, anniversary.timestampMs)

        val thirtyAgo = today.minusDays(30)
        val thirty = EarEchoEngine.echoForToday(
            listOf(device("b", firstSeenAt = at("${thirtyAgo}T08:00"), name = "Buds B")),
            emptyList(),
            emptyList(),
            now,
            zone
        )
        assertNotNull(thirty)
        assertEquals(EchoKind.FIRST_MEET, thirty!!.kind)
        assertTrue(thirty.headline.contains("30 天"))
        assertEquals("b", thirty.deviceId)

        val hundredAgo = today.minusDays(100)
        val hundred = EarEchoEngine.echoForToday(
            listOf(device("c", firstSeenAt = at("${hundredAgo}T09:00"), name = "Buds C")),
            emptyList(),
            emptyList(),
            now,
            zone
        )
        assertNotNull(hundred)
        assertEquals(EchoKind.FIRST_MEET, hundred!!.kind)
        assertTrue(hundred.headline.contains("100 天"))
        assertEquals("c", hundred.deviceId)

        val thousandAgo = today.minusDays(1000)
        val thousand = EarEchoEngine.echoForToday(
            listOf(device("d", firstSeenAt = at("${thousandAgo}T09:00"), name = "Buds D")),
            emptyList(),
            emptyList(),
            now,
            zone
        )
        assertNotNull(thousand)
        assertEquals(EchoKind.FIRST_MEET, thousand!!.kind)
        assertTrue(thousand.headline.contains("1000 天"))

        // 365-day milestone without a same-month-day anniversary (leap-day edge).
        val leapNow = at("2025-02-28T21:00")
        val leapDevice = device("e", firstSeenAt = at("2024-02-29T09:00"), name = "Leap Buds")
        val leap = EarEchoEngine.echoForToday(listOf(leapDevice), emptyList(), emptyList(), leapNow, zone)
        assertNotNull(leap)
        assertEquals(EchoKind.FIRST_MEET, leap!!.kind)
        assertTrue(leap.headline.contains("1 周年"))

        // A non-milestone day count yields no echo.
        val fiftyAgo = today.minusDays(50)
        assertNull(
            EarEchoEngine.echoForToday(
                listOf(device("f", firstSeenAt = at("${fiftyAgo}T08:00"), name = "Buds F")),
                emptyList(),
                emptyList(),
                now,
                zone
            )
        )
    }

    @Test
    fun echoFallsBackToWeekdayMomentDeterministically() {
        val now = at("2026-06-10T21:30")
        val today = LocalDate.parse("2026-06-10")
        val lastWeek = today.minusWeeks(1)
        val twoWeeksAgo = today.minusWeeks(2)
        val weekdayTrack = track(1, at("${lastWeek}T21:10"), title = "周三的歌", deviceId = "a")
        val olderWeekdayTrack = track(2, at("${twoWeeksAgo}T19:40"), title = "旧周三", deviceId = "a")
        val tooEarly = track(3, at("${lastWeek}T18:00"), title = "太早的歌")
        val otherDay = track(4, at("${today.minusDays(2)}T21:15"), title = "前天的歌")
        val recentPast = track(5, at("${today.minusDays(1)}T21:20"), title = "昨天的歌")
        val devices = listOf(device("a", name = "AirPods Pro"))
        val tracks = listOf(weekdayTrack, olderWeekdayTrack, tooEarly, otherDay, recentPast)

        val echo = EarEchoEngine.echoForToday(devices, emptyList(), tracks, now, zone)
        assertNotNull(echo)
        echo!!
        assertEquals(EchoKind.WEEKDAY_MOMENT, echo.kind)
        assertEquals("每周此刻", echo.badge)
        val weekdayLabel = "周${"一二三四五六日"[lastWeek.dayOfWeek.value - 1]}"
        assertTrue(echo.headline.contains("AirPods Pro"))
        assertTrue(echo.headline.contains(weekdayLabel))
        assertTrue(echo.headline.contains("周前的$weekdayLabel"))
        assertTrue(echo.timestampMs == weekdayTrack.startTime || echo.timestampMs == olderWeekdayTrack.startTime)
        assertTrue(echo.timestampMs != tooEarly.startTime)

        // Deterministic for the same day, regardless of input ordering.
        assertEquals(echo, EarEchoEngine.echoForToday(devices, emptyList(), tracks, now, zone))
        assertEquals(echo, EarEchoEngine.echoForToday(devices, emptyList(), tracks.reversed(), now, zone))
    }

    @Test
    fun echoWeekdayMomentWrapsAcrossMidnight() {
        val now = at("2026-06-10T00:30")
        val today = LocalDate.parse("2026-06-10")
        val lateTrack = track(1, at("${today.minusWeeks(1)}T22:45"), title = "深夜的歌", deviceId = "a")
        val echo = EarEchoEngine.echoForToday(
            listOf(device("a", name = "AirPods")),
            emptyList(),
            listOf(lateTrack),
            now,
            zone
        )
        assertNotNull(echo)
        assertEquals(EchoKind.WEEKDAY_MOMENT, echo!!.kind)
        assertTrue(echo.headline.contains("22:45"))
    }

    @Test
    fun echoFallsBackToPastFavoriteAndRespectsDemoFlag() {
        val now = at("2026-06-10T21:30")
        val today = LocalDate.parse("2026-06-10")
        val yesterday = track(1, at("${today.minusDays(1)}T08:00"), title = "昨天的歌", deviceId = "a", isDemo = true)
        val twoDaysAgo = track(2, at("${today.minusDays(2)}T11:00"), title = "前天的歌", deviceId = "a")
        val todayTrack = track(3, at("2026-06-10T09:00"), title = "今天的歌")
        val devices = listOf(device("a", name = "AirPods Pro"))
        val echo = EarEchoEngine.echoForToday(devices, emptyList(), listOf(todayTrack, yesterday, twoDaysAgo), now, zone)
        assertNotNull(echo)
        echo!!
        assertEquals(EchoKind.PAST_FAVORITE, echo.kind)
        assertEquals("往日耳迹", echo.badge)
        val expectedHeadline = when (echo.timestampMs) {
            yesterday.startTime -> "1 天前，你用 AirPods Pro 听过《昨天的歌》"
            twoDaysAgo.startTime -> "2 天前，你用 AirPods Pro 听过《前天的歌》"
            else -> error("unexpected track picked: ${echo.timestampMs}")
        }
        assertEquals(expectedHeadline, echo.headline)
        assertEquals("a", echo.deviceId)
        assertEquals(echo, EarEchoEngine.echoForToday(devices, emptyList(), listOf(twoDaysAgo, todayTrack, yesterday), now, zone))
    }

    @Test
    fun echoReturnsNullWithoutHistoryBeforeToday() {
        val now = at("2026-06-10T21:30")
        assertNull(EarEchoEngine.echoForToday(emptyList(), emptyList(), emptyList(), now, zone))

        val todayTrack = track(1, at("2026-06-10T09:00"))
        val todaySession = wear(1, at("2026-06-10T08:00"))
        val todayDevice = device("a", firstSeenAt = at("2026-06-10T07:00"))
        assertNull(EarEchoEngine.echoForToday(listOf(todayDevice), listOf(todaySession), listOf(todayTrack), now, zone))

        // Yesterday's play is history; today's play is still ignored.
        val yesterday = track(2, at("2026-06-09T09:00"), title = "昨天")
        val echo = EarEchoEngine.echoForToday(emptyList(), emptyList(), listOf(todayTrack, yesterday), now, zone)
        assertNotNull(echo)
        assertEquals(EchoKind.PAST_FAVORITE, echo!!.kind)
        assertEquals("1 天前，你用 a 听过《昨天》", echo.headline)
    }

    // ---------------------------------------------------------------- NightDrift

    private fun evaluate(
        nowMs: Long,
        state: NightDriftTrackerState,
        connected: Boolean = true,
        screenInteractive: Boolean = true,
        playingMusic: Boolean = false,
        sessionId: Long = 7L,
        deviceId: String = "a",
        deviceName: String = "AirPods Pro",
        sessionStartMs: Long = at("2026-06-10T22:50"),
        trackCount: Int = 3
    ): Pair<NightDriftCandidate?, NightDriftTrackerState> = NightDriftDetector.evaluate(
        isConnected = connected,
        isScreenInteractive = screenInteractive,
        isPlayingMusic = playingMusic,
        wearSessionId = sessionId,
        deviceId = deviceId,
        deviceName = deviceName,
        sessionStartMs = sessionStartMs,
        trackCount = trackCount,
        nowMs = nowMs,
        prevState = state,
        zone = zone
    )

    @Test
    fun nightWindowBoundaries() {
        assertFalse(NightDriftDetector.isNightWindow(at("2026-06-10T22:29:59"), zone))
        assertTrue(NightDriftDetector.isNightWindow(at("2026-06-10T22:30"), zone))
        assertTrue(NightDriftDetector.isNightWindow(at("2026-06-10T23:59"), zone))
        assertTrue(NightDriftDetector.isNightWindow(at("2026-06-11T00:00"), zone))
        assertTrue(NightDriftDetector.isNightWindow(at("2026-06-11T05:29:59"), zone))
        assertFalse(NightDriftDetector.isNightWindow(at("2026-06-11T05:30"), zone))
        assertFalse(NightDriftDetector.isNightWindow(at("2026-06-10T14:00"), zone))
    }

    @Test
    fun nightDriftFiresOnceInsideNightWindowAfterSilence() {
        val sessionStart = at("2026-06-10T22:50")
        val t0 = at("2026-06-10T22:50")
        val (c0, s0) = evaluate(t0, NightDriftTrackerState(), playingMusic = true, screenInteractive = true, sessionStartMs = sessionStart)
        assertNull(c0)
        assertEquals(t0, s0.lastActiveMediaMs)
        assertEquals(0L, s0.screenOffSinceMs)

        val t1 = at("2026-06-10T23:00")
        val (c1, s1) = evaluate(t1, s0, playingMusic = true, screenInteractive = false, sessionStartMs = sessionStart)
        assertNull(c1)
        assertEquals(t1, s1.lastActiveMediaMs)
        assertEquals(t1, s1.screenOffSinceMs)

        val t2 = at("2026-06-10T23:19:59")
        val (c2, s2) = evaluate(t2, s1, playingMusic = false, screenInteractive = false, sessionStartMs = sessionStart)
        assertNull(c2)
        assertEquals(t1, s2.lastActiveMediaMs)

        val t3 = at("2026-06-10T23:20")
        val (c3, s3) = evaluate(t3, s2, playingMusic = false, screenInteractive = false, sessionStartMs = sessionStart, trackCount = 5)
        assertNotNull(c3)
        c3!!
        assertEquals(7L, c3.wearSessionId)
        assertEquals("a", c3.deviceId)
        assertEquals("AirPods Pro", c3.deviceName)
        assertEquals(sessionStart, c3.sessionStartMs)
        assertEquals(t1, c3.dockedAtMs)
        assertEquals(t3, c3.detectedAtMs)
        assertEquals(10 * minute, c3.nightDurationMs)
        assertEquals(5, c3.trackCount)
        assertEquals(7L, s3.candidateRecordedForSessionId)

        val t4 = at("2026-06-10T23:40")
        val (c4, s4) = evaluate(t4, s3, playingMusic = false, screenInteractive = false, sessionStartMs = sessionStart)
        assertNull(c4)
        assertEquals(7L, s4.candidateRecordedForSessionId)
    }

    @Test
    fun nightDriftDoesNotFireDuringDaytime() {
        val sessionStart = at("2026-06-10T13:00")
        val (_, s0) = evaluate(
            at("2026-06-10T13:30"),
            NightDriftTrackerState(),
            playingMusic = true,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        val (c1, s1) = evaluate(
            at("2026-06-10T14:30"),
            s0,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(c1)
        assertEquals(0L, s1.candidateRecordedForSessionId)
        assertEquals(s0.screenOffSinceMs, s1.screenOffSinceMs)
    }

    @Test
    fun nightDriftDoesNotFireWhileMusicPlays() {
        val sessionStart = at("2026-06-10T22:50")
        var state = NightDriftTrackerState()
        val steps = listOf(
            "2026-06-10T23:00" to true,
            "2026-06-10T23:15" to true,
            "2026-06-10T23:30" to true,
            "2026-06-10T23:40" to false,
            "2026-06-10T23:49" to false
        )
        for ((label, playing) in steps) {
            val (candidate, next) = evaluate(
                at(label),
                state,
                playingMusic = playing,
                screenInteractive = false,
                sessionStartMs = sessionStart
            )
            assertNull(candidate)
            state = next
        }
        assertEquals(at("2026-06-10T23:30"), state.lastActiveMediaMs)

        val (fired, firedState) = evaluate(
            at("2026-06-10T23:50"),
            state,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNotNull(fired)
        assertEquals(at("2026-06-10T23:30"), fired!!.dockedAtMs)
        assertEquals(at("2026-06-10T23:50"), fired.detectedAtMs)
        assertEquals(7L, firedState.candidateRecordedForSessionId)
    }

    @Test
    fun nightDriftRequiresContinuousScreenOff() {
        val sessionStart = at("2026-06-10T22:50")
        val (_, s0) = evaluate(
            at("2026-06-10T23:00"),
            NightDriftTrackerState(),
            playingMusic = true,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        val (c1, s1) = evaluate(
            at("2026-06-10T23:15"),
            s0,
            playingMusic = false,
            screenInteractive = true,
            sessionStartMs = sessionStart
        )
        assertNull(c1)
        assertEquals(0L, s1.screenOffSinceMs)

        val (c2, s2) = evaluate(
            at("2026-06-10T23:25"),
            s1,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(c2)
        assertEquals(at("2026-06-10T23:25"), s2.screenOffSinceMs)

        val (c3, s3) = evaluate(
            at("2026-06-10T23:30"),
            s2,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(c3)

        val (c4, s4) = evaluate(
            at("2026-06-10T23:45"),
            s3,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNotNull(c4)
        assertEquals(at("2026-06-10T23:00"), c4!!.dockedAtMs)
        assertEquals(10 * minute, c4.nightDurationMs)
        assertEquals(7L, s4.candidateRecordedForSessionId)
    }

    @Test
    fun nightDriftResetsOnDisconnectAndAllowsNextSession() {
        val sessionStart = at("2026-06-10T22:50")
        val (_, s0) = evaluate(
            at("2026-06-10T23:00"),
            NightDriftTrackerState(),
            playingMusic = true,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        val (cReset, resetState) = evaluate(
            at("2026-06-10T23:30"),
            s0,
            connected = false,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(cReset)
        assertEquals(NightDriftTrackerState(), resetState)

        val (cInvalid, invalidState) = evaluate(
            at("2026-06-10T23:30"),
            s0,
            sessionId = 0L,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(cInvalid)
        assertEquals(NightDriftTrackerState(), invalidState)

        val (cFired, firedState) = evaluate(
            at("2026-06-10T23:30"),
            s0,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNotNull(cFired)

        // A new wear session gets its own one-shot candidate.
        val newSessionStart = at("2026-06-10T23:35")
        val (cNewEarly, sNew) = evaluate(
            at("2026-06-10T23:40"),
            firedState,
            sessionId = 8L,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = newSessionStart
        )
        assertNull(cNewEarly)

        val (cNew, _) = evaluate(
            at("2026-06-11T00:00"),
            sNew,
            sessionId = 8L,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = newSessionStart
        )
        assertNotNull(cNew)
        assertEquals(8L, cNew!!.wearSessionId)
        assertEquals(newSessionStart, cNew.dockedAtMs)
        assertEquals(0L, cNew.nightDurationMs)
    }

    @Test
    fun nightDriftCrossesMidnightAndNeverPlayedUsesSessionStart() {
        val sessionStart = at("2026-06-10T23:30")
        val (c0, s0) = evaluate(
            at("2026-06-10T23:50"),
            NightDriftTrackerState(),
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(c0)
        assertEquals(sessionStart, s0.lastActiveMediaMs)
        assertEquals(at("2026-06-10T23:50"), s0.screenOffSinceMs)

        val (c1, s1) = evaluate(
            at("2026-06-11T00:10"),
            s0,
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNotNull(c1)
        assertEquals(sessionStart, c1!!.dockedAtMs)
        assertEquals(0L, c1.nightDurationMs)
        assertEquals(7L, s1.candidateRecordedForSessionId)

        // 05:30 is outside the night window even after long silence.
        val (c2, _) = evaluate(
            at("2026-06-11T05:35"),
            NightDriftTrackerState(
                lastActiveMediaMs = at("2026-06-11T04:50"),
                screenOffSinceMs = at("2026-06-11T04:50")
            ),
            playingMusic = false,
            screenInteractive = false,
            sessionStartMs = sessionStart
        )
        assertNull(c2)
    }
}
