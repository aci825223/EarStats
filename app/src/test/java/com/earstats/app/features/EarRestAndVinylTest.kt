package com.earstats.app.features

import com.earstats.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class EarRestAndVinylTest {
    private val start = 1_000_000L
    private val hour = 3_600_000L
    private val song = NowPlayingTrack("微光", "南风", packageName = "music", updatedAt = start)

    private fun evaluate(
        elapsed: Long = hour,
        track: NowPlayingTrack? = song,
        state: EarRestState = EarRestState(),
        connected: Boolean = true,
        session: Long = start,
        interval: Int = 60,
        snooze: Long = 0L,
        dismissed: Long = 0L
    ) = EarRestController.evaluate(connected, session, session + elapsed, interval, track, snooze, dismissed, state)

    @Test fun disabledOrDisconnectedClearsPending() {
        val pending = evaluate().second
        listOf(
            evaluate(connected = false, state = pending),
            evaluate(interval = 0, state = pending),
            evaluate(session = 0L, state = pending)
        ).forEach { (status, state) ->
            assertEquals(EarRestPhase.OFF, status.phase)
            assertEquals(EarRestState(), state)
            assertFalse(status.shouldNotifyNow)
        }
    }

    @Test fun countingClampsAndDoesNotStartGraceEarly() {
        assertEquals(0f, evaluate(-1).first.progress, 0f)
        val (status, state) = evaluate(hour / 2)
        assertEquals(EarRestPhase.COUNTING, status.phase)
        assertEquals(0.5f, status.progress, 0f)
        assertEquals(hour, status.thresholdMs)
        assertEquals(0L, state.pendingSinceMs)
        assertEquals(EarRestPhase.COUNTING, evaluate(hour - 1).first.phase)
    }

    @Test fun waitsForSameSongUntilThreeMinuteDeadline() {
        val (initial, pending) = evaluate()
        assertEquals(EarRestPhase.PENDING_SONG_END, initial.phase)
        assertEquals(180_000L, initial.pendingRemainingMs)
        assertEquals("music|微光|南风", pending.pendingTrackKey)
        assertEquals(start + hour, pending.pendingSinceMs)
        val (waiting, next) = evaluate(hour + 179_999, song.copy(updatedAt = start + hour), pending)
        assertEquals(pending, next)
        assertEquals(EarRestPhase.PENDING_SONG_END, waiting.phase)
        assertFalse(waiting.shouldNotifyNow)
        assertEquals(1L, waiting.pendingRemainingMs)
        val (ready, notified) = evaluate(hour + 180_000, song, next)
        assertEquals(EarRestPhase.READY_TO_NOTIFY, ready.phase)
        assertTrue(ready.shouldNotifyNow)
        assertEquals(start, notified.notifiedForSessionStartMs)
        assertEquals(EarRestPhase.DISMISSED, evaluate(hour + 181_000, state = notified).first.phase)
    }

    @Test fun switchingPausingOrStoppingFiresImmediately() {
        val pending = evaluate().second
        listOf(song.copy(title = "归途"), song.copy(artist = "东风"), song.copy(packageName = "other"),
            song.copy(isPlaying = false), null).forEach { track ->
            val result = evaluate(hour + 1, track, pending)
            assertTrue(result.first.shouldNotifyNow)
            assertEquals(start, result.second.notifiedForSessionStartMs)
        }
        assertTrue(evaluate(track = null).first.shouldNotifyNow)
        assertTrue(evaluate(track = song.copy(title = " ")).first.shouldNotifyNow)
    }

    @Test fun snoozeExpiresAndDismissalIsScopedToSession() {
        val until = start + hour + EarRestController.SNOOZE_DURATION_MS
        val (snoozed, state) = evaluate(hour + 1, snooze = until)
        assertEquals(EarRestPhase.SNOOZED, snoozed.phase)
        assertEquals(1f, snoozed.progress, 0f)
        val ready = evaluate(until - start, null, state, snooze = until)
        assertTrue(ready.first.shouldNotifyNow)
        assertEquals(EarRestPhase.DISMISSED, evaluate(snooze = until, dismissed = start).first.phase)
        assertEquals(EarRestPhase.DISMISSED, evaluate(state = ready.second, snooze = until).first.phase)
        val next = evaluate(session = until, elapsed = 1L, state = ready.second, dismissed = start)
        assertEquals(EarRestPhase.COUNTING, next.first.phase)
        assertEquals(EarRestState(until), next.second)
        val pending = evaluate(session = until, state = evaluate().second)
        assertEquals(until + hour, pending.second.pendingSinceMs)
    }

    private val date = LocalDate.of(2026, 12, 20)
    private val midnight = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val device = HeadphoneDevice("buds", "Buds", "耳机", DeviceType.TWS, DeviceIconKey.BUDS_CASE, "", 0, 0)
    private val morning = midnight + hour * 6
    private val play = TrackPlay(1, "buds", 1, "music", "微光", "南风", "", morning, morning + hour, hour)

    @Test fun matchesLocalDayTimelineAndOverlayFromAggregator() {
        val wear = WearSession(1, "buds", midnight + 5 * hour, morning + 2 * hour, 3 * hour, 0f, 0f, "test")
        val music = MusicSession(2, "buds", 1, "music", "", morning, morning + hour, hour, 0f, 0f, "test")
        val today = StatsAggregator(
            listOf(device), listOf(wear), listOf(music), midnight + 12 * hour,
            tracks = listOf(play, play.copy(id = 2, packageName = "other"), play.copy(id = 3, artist = "东风"))
        ).todaySummary()
        val record = buildVinylRecord(today, listOf(device), null, 0, date)
        assertEquals("DEC 20 / 2026", record.dateLabel)
        assertEquals(device, record.primaryDevice)
        assertEquals(2, record.uniqueTrackCount)
        assertEquals(listOf(32, 38, 44, 48, 54, 60), record.ringDots.map { it.size })
        assertEquals(276, record.slots.size)
        assertEquals(record.ringDots.flatten(), record.slots.map { it.state })
        assertEquals(VinylDotState.MUSIC, record.ringDots.first()[8]) // 3 o'clock on the disc = 06:00
        assertEquals(VinylDotState.EMPTY, record.ringDots.first()[16])
        assertEquals((0..23).toSet(), record.slots.map { it.hour }.toSet())
        record.slots.forEachIndexed { i, slot ->
            assertEquals(i, slot.slotIndex)
            when (slot.hour) {
                5, 7 -> assertEquals(VinylDotState.WEAR, slot.state)
                6 -> {
                    assertEquals(VinylDotState.MUSIC, slot.state)
                    assertEquals("耳机", slot.deviceName)
                    assertEquals("微光", slot.trackTitle)
                }
                else -> assertEquals(VinylDotState.EMPTY, slot.state)
            }
        }
    }

    @Test fun emptyDayAndBriefLastMinuteSession() {
        val empty = TodaySummary(ActiveConnectionState(false), 0, 0, 0, 0, emptyList(), emptyList())
        val blank = buildVinylRecord(empty, listOf(device), null, 0, date)
        assertTrue(blank.slots.all { it.state == VinylDotState.EMPTY })
        assertNull(blank.primaryDevice)
        val end = TimelineSegment(1439f / 1440, 1f, false, "耳机", 60_000L)
        val late = buildVinylRecord(empty.copy(timelineSegments = listOf(end)), listOf(device), null, 0, date)
        assertTrue(late.slots.any { it.state == VinylDotState.WEAR && it.hour == 23 && it.minute == 59 })
        assertEquals(VinylDotState.EMPTY, late.slots.first().state)
    }
}
