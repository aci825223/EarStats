package com.earstats.app.ui.components

import com.earstats.app.data.TimelineSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningCurveMathTest {
    private fun segment(fromHour: Float, toHour: Float, music: Boolean = true) =
        TimelineSegment(fromHour / 24f, toHour / 24f, music, "test", ((toHour - fromHour) * 3_600_000).toLong())

    @Test fun emptyDayHas49ZeroSamples() {
        assertEquals(List(49) { 0f }, sampleListeningCurve24h(emptyList(), 1f))
    }

    @Test fun oneHourHasASingleCenteredPeak() {
        val points = sampleListeningCurve24h(listOf(segment(9f, 10f)), 1f)
        assertEquals(19, points.indexOf(points.max()))
        assertTrue(points[19] > points[18] && points[18] > 0f)
        assertEquals(points[18], points[20], .0001f)
        assertTrue(points.all { it in 0f..1f })
    }

    @Test fun smoothingDoesNotFillIdleIntervals() {
        val points = sampleListeningCurve24h(listOf(segment(2f, 3f), segment(5f, 6f)), 1f)
        assertTrue((7..9).all { points[it] == 0f })
        assertTrue(points.drop(13).all { it == 0f })
    }

    @Test fun crossDayBoundsAndFutureAreClamped() {
        val input = listOf(segment(-3f, 2f), segment(22f, 27f), segment(8f, 7f))
        val day = sampleListeningCurve24h(input, 1.2f)
        assertEquals(1f, day.first(), .0001f)
        assertEquals(1f, day.last(), .0001f)
        assertTrue((5..43).all { day[it] == 0f })
        val morning = sampleListeningCurve24h(input, 1.25f / 24f)
        assertTrue(morning[2] > 0f)
        assertTrue(morning.drop(3).all { it == 0f })
        assertTrue(sampleListeningCurve24h(input, -.1f).all { it == 0f })
    }

    @Test fun musicOverridesWearAndDuplicateSessionsDoNotStack() {
        val wear = segment(6f, 18f, music = false)
        val music = segment(11f, 13f)
        val alone = sampleListeningCurve24h(listOf(wear), 1f)
        val combined = sampleListeningCurve24h(listOf(wear, music), 1f)
        assertEquals(.45f, alone[24], .0001f)
        assertEquals(1f, combined[24], .0001f)
        assertTrue(combined[24] > combined[16])
        assertEquals(combined, sampleListeningCurve24h(listOf(music, wear, music, wear), 1f))
    }

    @Test fun shortSessionBetweenNodesIsStillVisible() {
        val points = sampleListeningCurve24h(listOf(segment(12.1f, 12.2f)), 1f)
        assertTrue(points[24] > 0f)
        assertEquals(1, points.count { it > 0f })
    }
}
