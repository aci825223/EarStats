package com.earstats.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.sqrt

class GooeyMorphGeometryTest {
    private val anchor = Rect(220f, 32f, 260f, 72f)
    private val card = Rect(40f, 80f, 260f, 336f)

    @Test
    fun smoothUnionIsSymmetricAndOnlySoftensNearTheSeam() {
        assertEquals(smoothMin(1f, 3f, 6f), smoothMin(3f, 1f, 6f), 1e-6f)
        assertEquals(-2f, smoothMin(0f, 0f, 8f), 1e-6f)
        assertTrue(smoothMin(1f, 3f, 6f) < 1f)
        assertEquals(-5f, smoothMin(10f, -5f, 8f), 0f)
        assertEquals(2f, smoothMin(2f, 2f, 0f), 0f)
    }

    @Test
    fun roundedDistancesMatchEdgesCornersAndCaps() {
        val box = Rect(10f, 20f, 110f, 60f)
        assertEquals(-20f, roundedRectDistance(box, 10f, box.center), 1e-5f)
        assertEquals(0f, roundedRectDistance(box, 10f, Offset(10f, 40f)), 1e-5f)
        assertEquals(10f * (sqrt(2f) - 1f), roundedRectDistance(box, 10f, box.topLeft), 1e-5f)
        assertEquals(5f, pillDistance(box, Offset(115f, 40f)), 1e-5f)
        assertEquals(pillDistance(box, box.topLeft), roundedRectDistance(box, 99f, box.topLeft), 0f)
    }

    @Test
    fun depthRequiresEveryCornerAndTheFullBlendMargin() {
        val box = Rect(0f, 0f, 100f, 100f)
        assertEquals(12f, gooPairDepth(box, 16f, Rect(20f, 20f, 80f, 80f), 8f), 1e-5f)
        assertTrue(gooPairDepth(box, 16f, Rect(95f, 50f, 108f, 64f), 8f) < 0f)
        assertTrue(gooPairDepth(box, 16f, Rect(-90f, -20f, -10f, -5f), 8f) < 0f)
        assertTrue(gooPairDepth(box, 16f, Rect(2f, 2f, 80f, 80f), 0f) < 0f)
        assertEquals(0f, gooPairDepth(box, 16f, Rect(8f, 25f, 65f, 80f), 8f), 0f)
    }

    @Test
    fun springMatchesZeroVelocitySolutions() {
        val spring = DampedSpringSimulation(1f, 400f, 0.754f, 2f, 5f)
        assertEquals(2f, spring.x(0f), 0f)
        assertTrue(spring.x(0.23f) > 5f)
        assertEquals(5f, spring.x(2f), 1e-5f)
        val critical = DampedSpringSimulation(2f, 8f, 1f, 1f, 0f)
        assertEquals(2f * exp(-1f), critical.x(0.5f), 1e-6f)
        val slow = DampedSpringSimulation(1f, 100f, 2f)
        assertTrue(slow.x(0.25f) in 0f..1f)
        assertEquals(1f, slow.x(8f), 1e-5f)
    }

    @Test
    fun bumpPeaksOnceAndDecays() {
        fun bump(t: Float) = riseAndFall(t, 0.098f, 3.3f)
        assertEquals(0f, bump(-1f), 0f)
        assertEquals(0f, bump(0f), 0f)
        assertEquals(1f, bump(0.098f), 1e-6f)
        assertTrue(bump(0.04f) < bump(0.08f))
        assertTrue(bump(0.2f) > bump(0.4f))
        assertEquals(0f, bump(2f), 1e-5f)
    }

    @Test
    fun openingHandsTheAnchorToTheCardAndReturnRestoresIt() {
        val start = computeOpeningMorphFrame(anchor, card, 0f)
        assertEquals(anchor, start.droplet)
        assertEquals(16.4f, start.platter.width, 1e-4f)
        assertEquals(1f, start.sourceGlyphAlpha, 0f)
        val open = computeOpeningMorphFrame(anchor, card, openDuration)
        assertEquals(card, open.platter)
        assertTrue(open.merged)
        assertNull(open.droplet)
        assertEquals(1f, open.contentAlpha, 0f)
        val back = computeReturnMorphFrame(anchor, card, 0f)
        assertEquals(card, back.platter)
        assertEquals(0f, back.blendPx, 0f)
        val neck = computeReturnMorphFrame(anchor, card, 0.176f)
        assertFalse(neck.merged)
        assertEquals(28f, neck.blendPx, 1e-5f)
        assertTrue(requireNotNull(neck.droplet).center.y < anchor.center.y)
        val end = computeReturnMorphFrame(anchor, card, dismissDuration)
        assertEquals(anchor, end.droplet)
        assertEquals(0f, end.contentAlpha, 0f)
        assertEquals(1f, end.sourceGlyphAlpha, 0f)
        assertEquals(0f, end.blendPx, 0f)
        assertTrue(end.merged)
    }

    @Test
    fun framesStayFiniteAcrossDensitiesDirectionsAndShortMenus() {
        for (density in listOf(1f, 2.75f, 4f)) {
            for (target in listOf(card, Rect(40f, -240f, 260f, 24f), Rect(40f, 80f, 260f, 144f))) {
                val source = Rect(148f, 32f, 260f, 72f)
                fun scaled(r: Rect) = Rect(r.topLeft * density, r.bottomRight * density)
                var previousOpen = 0f
                var previousReturn = 0f
                for (i in 0..120) {
                    val t = i / 120f
                    val opening = computeOpeningMorphFrame(scaled(source), scaled(target), t * openDuration, density)
                    val closing = computeReturnMorphFrame(scaled(source), scaled(target), t * dismissDuration, density)
                    for (frame in listOf(opening, closing)) {
                        assertTrue(frame.platter.isFinite && !frame.platter.isEmpty)
                        assertTrue(frame.droplet?.isFinite != false)
                        assertTrue(frame.platterRadius in 0f..frame.platter.size.minDimension / 2f)
                        assertTrue(frame.contentAlpha in 0f..1f && frame.sourceGlyphAlpha in 0f..1f)
                        assertTrue(frame.contentBlurDp.isFinite() && frame.blendPx >= 0f)
                    }
                    assertTrue(opening.progress >= previousOpen)
                    assertTrue(closing.progress >= previousReturn)
                    previousOpen = opening.progress
                    previousReturn = closing.progress
                }
            }
        }
    }

    @Test
    fun returningDropStaysConnectedForOneRowAndTallMenusOnEitherSide() {
        for (height in listOf(64f, 112f, 256f, 400f, 600f)) {
            for (top in listOf(anchor.bottom + 8f, anchor.top - 8f - height)) {
                val target = Rect(64f, top, 260f, top + height)
                for (i in 0..120) {
                    val frame = computeReturnMorphFrame(anchor, target, dismissDuration * i / 120f)
                    val drop = requireNotNull(frame.droplet)
                    val gap = roundedRectDistance(frame.platter, frame.platterRadius, drop.center) - drop.width / 2f
                    assertTrue("height=$height, frame=$i, gap=$gap", gap < frame.blendPx / 2f + 1e-4f)
                }
            }
        }
    }

    @Test
    fun interruptingTheOpeningPreservesTheVisibleNeckAndOpacity() {
        val opening = computeOpeningMorphFrame(anchor, card, 0.044f)
        assertFalse(opening.merged)
        val closing = computeReturnMorphFrame(anchor, card, 0f, opening = opening)
        assertEquals(opening.platter, closing.platter)
        assertEquals(opening.droplet, closing.droplet)
        assertEquals(opening.platterRadius, closing.platterRadius, 1e-5f)
        assertEquals(opening.blendPx, closing.blendPx, 0f)
        assertEquals(opening.contentAlpha, closing.contentAlpha, 0f)
        assertEquals(opening.sourceGlyphAlpha, closing.sourceGlyphAlpha, 0f)
        assertEquals(opening.contentBlurDp, closing.contentBlurDp, 0f)
    }

    @Test
    fun dismissKeepsTriggerHiddenAndRunsOnlyOneActionAfterRelease() {
        val host = GooeyPopupHostState()
        val request = GooeyPopupRequest("button", anchor, items = listOf(GooeyMenuItem("leaf", "选择")))
        host.show(request)
        val current = requireNotNull(host.session)
        var calls = 0
        host.dismiss {
            assertNull(host.activeTriggerId)
            calls++
        }
        host.dismiss { calls += 10 }
        assertEquals("button", host.activeTriggerId)
        assertEquals(0, calls)
        host.finish(current)
        host.finish(current)
        assertEquals(1, calls)
    }
}
