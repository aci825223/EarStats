package com.earstats.app.data

import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class StatsAggregatorDeviceTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val minute = 60_000L
    private fun at(local: String, tz: ZoneId = zone) =
        LocalDateTime.parse(local).atZone(tz).toInstant().toEpochMilli()
    private val now = at("2024-03-10T18:00")
    private fun device(id: String) = HeadphoneDevice(id, id, null, DeviceType.TWS, DeviceIconKey.BUDS_CASE,
        "Test", at("2023-01-01T00:00"), now)
    private fun wear(id: Long, local: String, minutes: Int, db: Float = 70f, dev: String = "a"): WearSession {
        val start = at(local)
        return WearSession(id, dev, start, start + minutes * minute, minutes * minute, 50f, db, "test")
    }
    private fun music(w: WearSession, minutes: Int, db: Float = 0f, pkg: String = "com.spotify.music") =
        MusicSession(w.id, w.deviceId, w.id, pkg, "music", w.startTime, w.startTime + minutes * minute,
            minutes * minute, 50f, db, "test")
    private fun stats(w: List<WearSession>, m: List<MusicSession> = emptyList(), tracks: List<TrackPlay> = emptyList()) =
        StatsAggregator(listOf(device("empty"), device("a"), device("b")), w, m, now, zone, tracks)
    private fun StatsAggregator.detail(period: StatsPeriod, offset: Int = 0, mode: MetricMode = MetricMode.WEAR) =
        requireNotNull(devicePeriodDetailStats("a", period, mode, offset))

    @Test fun overviewIncludesUnusedDevicesAndWeightsOnlyValidVolumeTime() {
        val w = listOf(
            wear(1, "2024-03-01T23:30", 90, 70f), wear(2, "2024-03-02T08:00", 30, 90f),
            wear(3, "2024-03-02T14:00", 60, -1f), wear(4, "2024-03-03T20:00", 60, 85f, "b")
        )
        val aggregator = stats(w, listOf(music(w[0], 20), music(w[3], 60)))
        val all = aggregator.deviceOverviewStats()
        assertEquals(listOf("a", "b", "empty"), all.map { it.device.deviceId })
        with(all.first()) {
            assertEquals(180 * minute, wearMs)
            assertEquals(20 * minute, musicMs)
            assertEquals(75f, wearSharePercent, .001f)
            assertEquals(25f, musicSharePercent, .001f)
            assertEquals(75f, avgVolumeDb, .001f)
            assertEquals(75f, safeVolumePercent, .001f)
            assertEquals(3, sessionCount)
            assertEquals(2, recordedDaysCount)
            assertEquals(w[2].endTime, lastUsedAt)
        }
        assertEquals(0f, all[1].safeVolumePercent, 0f)
        assertEquals(now, all.last().lastUsedAt)
        assertEquals(0f, all.last().wearSharePercent, 0f)
        val ties = stats(listOf(w[2], w[3])).deviceOverviewStats()
        assertEquals("b", ties.first().device.deviceId)
        val detail = aggregator.detail(StatsPeriod.ALL)
        assertEquals(75f, detail.shareOfAllWearPercent, .001f)
        assertEquals(25f, detail.shareOfAllMusicPercent, .001f)
    }

    @Test fun weekSplitsAtMidnightWithoutCountingExtraSessions() {
        val w = listOf(
            wear(1, "2024-03-01T09:00", 90), wear(2, "2024-03-03T23:30", 90),
            wear(3, "2024-03-05T23:00", 90, 85f), wear(4, "2024-03-08T23:00", 60, 0f),
            wear(5, "2024-03-08T20:00", 30)
        )
        val aggregator = stats(w)
        with(aggregator.detail(StatsPeriod.WEEK)) {
            assertEquals("2024/3/4 ~ 2024/3/10", periodLabel)
            assertEquals(240 * minute, periodDurationMs)
            assertEquals(120 * minute, previousPeriodDurationMs)
            assertEquals(120 * minute, deltaVsPreviousMs)
            assertEquals(100, deltaPercent)
            assertEquals(7, trendPoints.size)
            assertEquals("3/4", trendPoints.first().label)
            assertEquals(7, previousTrendPoints.size)
            assertEquals("2/26", previousTrendPoints.first().label)
            assertEquals(30 * minute, previousTrendPoints.last().durationMs)
            assertEquals(4, sessionCount)
            assertEquals(60 * minute, avgSessionMs)
            assertEquals(90 * minute, longestSessionMs)
            assertEquals(90 * minute, longestDayMs)
            assertEquals(3, longestStreakDays)
            assertEquals(4, activeDaysCount)
            assertEquals(180 * minute, validVolumeMs)
            assertEquals(90 * minute, safeVolumeMs)
            assertEquals(77.5f, avgVolumeDb, .001f)
            assertEquals(85f, maxVolumeDb, 0f)
            assertEquals(24, hourlyBuckets.size)
            assertEquals(90 * minute, hourlyBuckets[0].durationMs)
            assertEquals(23, peakHour)
            assertEquals("23:00-00:00", peakHourRangeLabel)
            assertEquals(1f, hourlyBuckets[23].fractionOfPeak, 0f)
            assertEquals(4, timeOfDayShares.size)
            assertEquals(TimeOfDayShare("晚上", 150 * minute, 63), peakTimeOfDay)
            assertEquals("凌晨", timeOfDayShares[1].label)
            assertEquals((1..7).toList(), weekdayBuckets.map { it.dayOfWeek })
            assertEquals("周五", peakWeekdayLabel)
            assertEquals(38, peakWeekdaySharePercent)
            assertEquals(at("2024-03-04T00:00"), recentSessions.last().startTime)
        }
        val prev = aggregator.detail(StatsPeriod.WEEK, -1)
        assertEquals("2024/2/26 ~ 2024/3/3", prev.periodLabel)
        assertEquals(120 * minute, prev.periodDurationMs)
        assertEquals(0L, prev.previousPeriodDurationMs)
        assertNull(prev.deltaPercent)
    }

    @Test fun leapMonthAlignmentDoesNotTrimTheComparisonTotal() {
        val aggregator = stats(listOf(
            wear(1, "2024-01-31T12:00", 100), wear(2, "2024-02-29T23:20", 90)
        ))
        with(aggregator.detail(StatsPeriod.MONTH, -1)) {
            assertEquals("2024年2月", periodLabel)
            assertEquals(29, trendPoints.size)
            assertEquals("29日", trendPoints.last().label)
            assertEquals(40 * minute, trendPoints.last().durationMs)
            assertEquals(29, previousTrendPoints.size)
            assertEquals(0L, previousTrendPoints.sumOf { it.durationMs })
            assertEquals(100 * minute, previousPeriodDurationMs)
            assertEquals(-60 * minute, deltaVsPreviousMs)
            assertEquals(-60, deltaPercent)
        }
        with(aggregator.detail(StatsPeriod.MONTH)) {
            assertEquals(31, trendPoints.size)
            assertEquals(31, previousTrendPoints.size)
            assertEquals(50 * minute, trendPoints.first().durationMs)
            assertEquals(40 * minute, previousTrendPoints[28].durationMs)
            assertEquals(0L, previousTrendPoints[29].durationMs)
            assertEquals(0L, previousTrendPoints[30].durationMs)
            assertEquals(25, deltaPercent)
        }
    }

    @Test fun yearAndLifetimeUseCalendarBoundariesAndInclusiveMonthCount() {
        val aggregator = stats(listOf(wear(1, "2022-04-30T12:00", 30), wear(2, "2023-12-31T23:00", 120)))
        with(aggregator.detail(StatsPeriod.YEAR)) {
            assertEquals("2024年", periodLabel)
            assertEquals(12, trendPoints.size)
            assertEquals(12, previousTrendPoints.size)
            assertEquals("1月", trendPoints.first().label)
            assertEquals(60 * minute, trendPoints.first().durationMs)
            assertEquals(60 * minute, previousTrendPoints.last().durationMs)
        }
        assertEquals("2023年", aggregator.detail(StatsPeriod.YEAR, -1).periodLabel)
        with(aggregator.detail(StatsPeriod.ALL)) {
            assertEquals("2022年04月30日 – 2024年01月01日", periodLabel)
            assertEquals(24, trendPoints.size)
            assertEquals(150 * minute, lifetimeWearMs)
            assertEquals(lifetimeWearMs, trendPoints.sumOf { it.durationMs })
            assertTrue(previousTrendPoints.isEmpty())
            assertNull(previousPeriodDurationMs)
            assertNull(deltaVsPreviousMs)
            assertNull(deltaPercent)
        }
        val longer = stats(listOf(wear(1, "2022-03-31T12:00", 30))).detail(StatsPeriod.ALL)
        assertEquals(listOf("2022年", "2023年", "2024年"), longer.trendPoints.map { it.label })
        val overnight = stats(listOf(wear(1, "2024-03-09T23:55", 10))).detail(StatsPeriod.ALL)
        assertEquals(2, overnight.spanDays)
    }

    @Test fun musicUsesClippedSessionsAndFallsBackOnlyWhenAllMusicDbIsMissing() {
        val w = listOf(wear(1, "2024-03-03T23:50", 70, 88f), wear(2, "2024-03-04T08:00", 60, 72f))
        val m = listOf(music(w[0], 30), music(w[1], 30, pkg = "com.tencent.qqmusic"))
        with(stats(w, m).detail(StatsPeriod.WEEK, mode = MetricMode.MUSIC)) {
            assertEquals(120 * minute, periodWearMs)
            assertEquals(50 * minute, periodMusicMs)
            assertEquals(periodMusicMs, periodDurationMs)
            assertEquals(2, sessionCount)
            assertEquals(25 * minute, avgSessionMs)
            assertEquals(30 * minute, longestSessionMs)
            assertEquals(80f, avgVolumeDb, .001f)
            assertEquals(50f, safeVolumePercent, .001f)
            assertEquals(listOf("QQ音乐", "Spotify"), topApps.map { it.appLabel })
            assertEquals(listOf(60, 40), topApps.map { it.sharePercent })
            assertEquals(20 * minute, recentSessions.last().musicMs)
            assertEquals(10 * minute, previousPeriodDurationMs)
        }
        val measured = stats(w, listOf(m[0].copy(estimatedDb = 85f), m[1])).detail(StatsPeriod.WEEK, mode = MetricMode.MUSIC)
        assertEquals(20 * minute, measured.validVolumeMs)
        assertEquals(0L, measured.safeVolumeMs)
        assertEquals(85f, measured.avgVolumeDb, 0f)
    }

    @Test fun rankingsFilterDevicePeriodAndShortPlaysAndCapRecentLists() {
        val monday = at("2024-03-04T00:00")
        val w = (0L..24L).map { i ->
            val start = monday + i * 15 * minute
            WearSession(i, "a", start, start + 10 * minute, 10 * minute, 50f, 80f, "test")
        }
        val m = w.map { music(it, 5, pkg = "pkg${it.id % 6}") }
        fun play(id: Long, start: Long, length: Long, title: String, dev: String = "a") =
            TrackPlay(id, dev, null, "com.spotify.music", title, "artist", "", start, start + length, length)
        val plays = w.map { play(it.id, it.startTime, 5000, "Song${it.id % 7}") } + listOf(
            play(30, monday - minute, minute, "outside"), play(31, monday, 4999, "short"),
            play(32, monday, 120_000, "other", "b"), play(33, monday - minute, 2 * minute, "song1"),
            play(34, now, minute, "future")
        )
        with(stats(w, m, plays).detail(StatsPeriod.WEEK)) {
            assertEquals(5, topTracks.size)
            assertEquals(5, topTracks.first().playCount)
            assertEquals(80_000L, topTracks.first().totalDurationMs)
            assertEquals(5, topApps.size)
            assertEquals(20, topApps.first().sharePercent)
            assertEquals(20, recentSessions.size)
            assertEquals(12, recentTracks.size)
            assertEquals(24L, recentTracks.first().id)
            assertEquals(24L, recentSessions.first().id)
            assertTrue(recentTracks.all { it.deviceId == "a" && it.durationMs >= 5000 })
        }
    }

    @Test fun emptyDeviceKeepsTheChartShapeAndHasNoPeak() {
        val aggregator = stats(emptyList())
        assertNull(aggregator.devicePeriodDetailStats("missing", StatsPeriod.ALL, MetricMode.WEAR))
        assertTrue(aggregator.deviceOverviewStats().all { it.wearSharePercent == 0f && it.musicSharePercent == 0f })
        with(aggregator.detail(StatsPeriod.ALL)) {
            assertEquals("全部时间", periodLabel)
            assertEquals(device.firstSeenAt, firstUsedAt)
            assertEquals(device.lastSeenAt, lastUsedAt)
            assertEquals(0, spanDays)
            assertEquals(0L, avgSessionMs)
            assertEquals(0f, safeVolumePercent, 0f)
            assertEquals(24, hourlyBuckets.size)
            assertEquals(7, weekdayBuckets.size)
            assertEquals(4, timeOfDayShares.size)
            assertNull(peakTimeOfDay)
            assertEquals("", peakHourRangeLabel)
            assertEquals("", peakWeekdayLabel)
            assertEquals(0, longestStreakDays)
            assertTrue(topTracks.isEmpty() && topApps.isEmpty() && recentSessions.isEmpty() && recentTracks.isEmpty())
        }
    }

    @Test fun demoGeneratesFiveBalancedProfilesWithTracksInsideEachMusicSession() {
        val devices = mutableMapOf<String, HeadphoneDevice>()
        val wear = mutableListOf<WearSession>()
        val music = mutableListOf<MusicSession>()
        val tracks = mutableListOf<TrackPlay>()
        DemoDataSeeder.generate(now, zone, { devices[it.deviceId] = it }, {
            val id = wear.size + 1L
            wear.add(it.copy(id = id))
            id
        }, { music.add(it) }, { tracks.add(it) })
        assertEquals(5, devices.size)
        assertTrue(devices.values.all { it.isDemo && it.accentColorHex != null })
        assertTrue(wear.all { it.isDemo && it.endTime <= now })
        assertEquals(wear.size, music.size)
        val byWear = tracks.groupBy { it.wearSessionId }
        for (session in music) {
            val songs = byWear[session.wearSessionId].orEmpty()
            assertTrue(session.isDemo && songs.size in 1..2)
            assertTrue(songs.all { it.isDemo && it.deviceId == session.deviceId && it.durationMs >= 5000 &&
                it.startTime >= session.startTime && it.endTime <= session.endTime })
        }
        val aggregator = StatsAggregator(devices.values.toList(), wear, music, now, zone, tracks)
        val overview = aggregator.deviceOverviewStats()
        listOf(52f, 22f, 13f, 8f, 5f).forEachIndexed { index, target ->
            assertEquals("demo:$index", overview[index].device.deviceId)
            assertEquals(target, overview[index].wearSharePercent, 1f)
        }
        val main = requireNotNull(aggregator.devicePeriodDetailStats("demo:0", StatsPeriod.WEEK, MetricMode.WEAR))
        assertTrue(main.topTracks.isNotEmpty() && main.recentTracks.isNotEmpty())
    }

    @Test fun repeatedLocalHourCountsBothOccurrencesAndLiveDataStopsAtNow() {
        val ny = ZoneId.of("America/New_York")
        val start = at("2023-11-05T00:30", ny)
        val end = at("2023-11-05T03:30", ny)
        val row = WearSession(1, "a", start, end, end - start, 50f, 80f, "test")
        val snapshot = StatsAggregator(listOf(device("a")), listOf(row), emptyList(), end - minute * 60, ny)
        with(snapshot.detail(StatsPeriod.WEEK)) {
            assertEquals(180 * minute, periodDurationMs)
            assertEquals(120 * minute, hourlyBuckets[1].durationMs)
            assertEquals(1, sessionCount)
            assertEquals(1, activeDaysCount)
            assertEquals(end - minute * 60, recentSessions.single().endTime)
        }
    }
}
