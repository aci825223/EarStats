package com.earstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.data.BarChartPoint
import com.earstats.app.data.HourlyBucket
import com.earstats.app.data.WeekdayBucket
import com.earstats.app.ui.theme.EarStatsFonts
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class DotRingSlice(
    val deviceId: String,
    val label: String,
    val durationMs: Long,
    val color: Color
)

private data class RingArc(
    val index: Int,
    val startDeg: Float,
    val sweepDeg: Float,
    val color: Color,
    val durationMs: Long
)

private fun computeRingArcs(slices: List<DotRingSlice>): List<RingArc> {
    if (slices.isEmpty()) return emptyList()
    val total = slices.sumOf { it.durationMs.coerceAtLeast(0L) }
    if (total <= 0L) {
        return slices.mapIndexed { idx, s -> RingArc(idx, 110f, 0f, s.color, 0L) }
    }
    val minSweep = if (slices.size <= 10) 11f else (120f / slices.size)
    val rawWeights = slices.map { s ->
        if (s.durationMs <= 0L) 0f else s.durationMs.toFloat() / total.toFloat()
    }
    val activeCount = rawWeights.count { it > 0f }
    val reserved = activeCount * minSweep
    val distributable = (360f - reserved).coerceAtLeast(0f)
    // Start near 7 o'clock (112°) so small slices glow organically at the bottom-left like the reference video
    var cursor = 112f
    return slices.mapIndexed { idx, s ->
        val sweep = if (rawWeights[idx] > 0f) minSweep + rawWeights[idx] * distributable else 0f
        val arc = RingArc(idx, cursor, sweep, s.color, s.durationMs)
        cursor += sweep
        arc
    }
}

private fun normalizeDeg(angle: Float): Float {
    var a = angle % 360f
    if (a < 0f) a += 360f
    return a
}

private fun angleInArc(deg: Float, startDeg: Float, sweepDeg: Float): Boolean {
    if (sweepDeg <= 0.01f) return false
    if (sweepDeg >= 359.5f) return true
    return normalizeDeg(deg - startDeg) <= sweepDeg
}

private fun DrawScope.drawRingHalo(brush: Brush, point: Offset, radius: Float, alpha: Float) {
    if (radius <= 0f || alpha <= 0f) return
    withTransform({
        translate(point.x, point.y)
        scale(radius, radius, pivot = Offset.Zero)
    }) {
        drawCircle(brush, radius = 1f, center = Offset.Zero, alpha = alpha)
    }
}

/**
 * Shortest-path angular interpolation so sweeping between neighboring sectors never jumps awkwardly across 0°/360°.
 */
private fun lerpAngleDeg(a: Float, b: Float, t: Float): Float {
    var diff = (b - a) % 360f
    if (diff > 180f) diff -= 360f
    if (diff < -180f) diff += 360f
    return a + diff * t
}

private const val RingCount = 6

private class ConstellationDots(
    val count: Int,
    val ringIndex: IntArray,
    val starPhase: FloatArray,
    val cos: FloatArray,
    val sin: FloatArray,
    val radiusFrac: FloatArray,
    val angleDeg: FloatArray,
    val heat: FloatArray,
    val featherDeg: FloatArray
)

/**
 * Pre-projects the 6 concentric staggered rings (276 micro-dots) into unit polar coordinates once,
 * so the constellation Canvas never recomputes positions or ring metadata while dragging or breathing.
 */
private fun buildConstellationDots(): ConstellationDots {
    val radiusSpecs = floatArrayOf(0.555f, 0.635f, 0.715f, 0.795f, 0.875f, 0.955f)
    val countSpecs = intArrayOf(32, 38, 44, 48, 54, 60)
    val total = countSpecs.sum()
    val rings = IntArray(total)
    val phases = FloatArray(total)
    val cosArr = FloatArray(total)
    val sinArr = FloatArray(total)
    val radiusArr = FloatArray(total)
    val angleArr = FloatArray(total)
    val heatArr = FloatArray(total)
    val featherArr = FloatArray(total)
    var idx = 0
    for (ringIdx in countSpecs.indices) {
        val dotCount = countSpecs[ringIdx]
        val stepDeg = 360f / dotCount
        val stagger = if (ringIdx % 2 == 1) stepDeg * 0.5f else 0f
        // Subtle inner-to-outer jewel falloff (inner rings glow slightly tighter & hotter)
        val ringHeat = lerp(1.06f, 0.84f, ringIdx / 5f)
        val featherDeg = lerp(12f, 22f, ringIdx / 5f)
        for (i in 0 until dotCount) {
            val deg = i * stepDeg + stagger
            val rad = deg * PI / 180.0
            rings[idx] = ringIdx
            phases[idx] = ((idx * 2.39996323) % (2 * PI)).toFloat() // Golden angle
            cosArr[idx] = cos(rad).toFloat()
            sinArr[idx] = sin(rad).toFloat()
            radiusArr[idx] = radiusSpecs[ringIdx]
            angleArr[idx] = deg
            heatArr[idx] = ringHeat
            featherArr[idx] = featherDeg
            idx++
        }
    }
    return ConstellationDots(total, rings, phases, cosArr, sinArr, radiusArr, angleArr, heatArr, featherArr)
}

/**
 * EarStats 2.0 Flagship Centerpiece: 6-Ring 276-Dot Acoustic Constellation Matrix.
 * - Live 1:1 finger-drag synchronization via [continuousPage] (zero lag as you swipe the carousel!)
 * - Soft feathered jewel bloom on active sector + subtle breathing shimmer
 * - Tap the center readout to toggle Spotlight vs. Panorama multi-color constellation
 * - Tap any sector on the dot annulus to smoothly jump straight to that device
 */
@Composable
fun RadialDotMatrixRing(
    slices: List<DotRingSlice>,
    selectedIndex: Int,
    continuousPage: Float,
    totalDurationMs: Long,
    centerSubtitle: String,
    panoramaMode: Boolean,
    onSelectIndex: (Int) -> Unit,
    onTogglePanorama: () -> Unit,
    modifier: Modifier = Modifier,
    ringSize: Dp = 308.dp
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val haptic = LocalHapticFeedback.current

    val arcs = remember(slices) { computeRingArcs(slices) }
    val maxIdx = (slices.size - 1).coerceAtLeast(0)
    val clampedIndex = selectedIndex.coerceIn(0, maxIdx)
    val latestSelectedIndex by rememberUpdatedState(clampedIndex)
    val latestOnSelectIndex by rememberUpdatedState(onSelectIndex)
    val latestOnTogglePanorama by rememberUpdatedState(onTogglePanorama)

    // Continuous 1:1 finger-drag interpolation between page floor and ceil!
    val clampedPage = continuousPage.coerceIn(0f, maxIdx.toFloat())
    val loIdx = floor(clampedPage).toInt().coerceIn(0, maxIdx)
    val hiIdx = ceil(clampedPage).toInt().coerceIn(0, maxIdx)
    val frac = (clampedPage - loIdx).coerceIn(0f, 1f)

    val loArc = arcs.getOrNull(loIdx)
    val hiArc = arcs.getOrNull(hiIdx) ?: loArc

    val liveStart = if (loArc != null && hiArc != null) lerpAngleDeg(loArc.startDeg, hiArc.startDeg, frac) else 112f
    val liveSweep = if (loArc != null && hiArc != null) lerp(loArc.sweepDeg, hiArc.sweepDeg, frac) else 0f
    val liveColor = if (loArc != null && hiArc != null) lerpColor(loArc.color, hiArc.color, frac) else colors.musicAccent

    val panoramaState = animateFloatAsState(
        targetValue = if (panoramaMode) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "ring_panorama_mix"
    )

    // All three animation states are sampled only by Canvas. Use relative time for Float precision.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> clock.floatValue = (now - start) / 1_000_000_000f }
        }
    }
    val bloom = remember { Animatable(0f) }
    LaunchedEffect(selectedIndex, panoramaMode, totalDurationMs) {
        bloom.snapTo(0f)
        bloom.animateTo(1f, tween(620, easing = FastOutSlowInEasing))
    }

    // Scratch buffers stay local to this Canvas. Compute waves once per ring / device.
    val breath = remember { FloatArray(RingCount) }
    val impact = remember { FloatArray(RingCount) }
    val sectorPulse = remember(arcs.size) { FloatArray(arcs.size) }
    val dots = remember { buildConstellationDots() }
    val ownerIndex = remember(dots, arcs) {
        IntArray(dots.count) { i ->
            arcs.indexOfFirst { angleInArc(dots.angleDeg[i], it.startDeg, it.sweepDeg) }
        }
    }
    // Transform one feathered unit gradient for both the jewels and ambient light.
    val halo = remember(liveColor, isLight) {
        Brush.radialGradient(
            0.00f to liveColor.copy(alpha = if (isLight) 0.30f else 0.52f),
            0.42f to liveColor.copy(alpha = if (isLight) 0.10f else 0.18f),
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f
        )
    }

    Box(
        modifier = modifier
            .size(ringSize)
            .semantics { contentDescription = "$centerSubtitle ${formatCompactDuration(totalDurationMs)}" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .matchParentSize()
                .pointerInput(arcs) {
                    detectTapGestures { pos ->
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val dx = pos.x - cx
                        val dy = pos.y - cy
                        val dist = hypot(dx, dy)
                        val maxR = min(size.width, size.height) / 2f
                        if (dist < maxR * 0.44f) {
                            // Tap center readout toggles Panorama / Spotlight mode!
                            if (arcs.size > 1) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                latestOnTogglePanorama()
                            }
                            return@detectTapGestures
                        }
                        if (dist > maxR * 1.02f || arcs.isEmpty()) return@detectTapGestures
                        val deg = normalizeDeg((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat())
                        val hit = arcs.firstOrNull { angleInArc(deg, it.startDeg, it.sweepDeg) }
                        if (hit != null && hit.index != latestSelectedIndex) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            latestOnSelectIndex(hit.index)
                        }
                    }
                }
        ) {
            val radius = size.minDimension / 2f
            val t = clock.floatValue
            val panoramaMix = panoramaState.value
            val progress = bloom.value
            val wavePos = lerp(-0.48f, 1.52f, progress)
            val flash = 4f * progress * (1f - progress)
            for (ring in 0 until RingCount) {
                val ringFrac = ring.toFloat() / (RingCount - 1)
                breath[ring] = 0.5f + 0.5f * sin(t * 1.85f - ringFrac * 4.2f)
                val delta = (ringFrac - wavePos) / 0.22f
                impact[ring] = if (flash > 0f) exp(-delta * delta) else 0f
            }
            if (panoramaMix > 0f) {
                for (i in sectorPulse.indices) {
                    sectorPulse[i] = sin(t * 1.55f - i * 2.399963f)
                }
            }

            val dormantColor = if (isLight) Color(0xFF14141D) else Color.White
            val dormantAlpha = if (isLight) 0.14f else 0.15f
            val baseDotR = 1.15.dp.toPx()
            val maxDotR = 2.25.dp.toPx()
            val panoramaDotR = 1.65.dp.toPx()
            val hotBlend = if (isLight) 0.06f else 0.36f
            // Enter and leave beyond the arc. A full circle wraps seamlessly.
            val width = (liveSweep * 0.16f).coerceIn(10f, 42f)
            val padding = min(width, (360f - liveSweep).coerceAtLeast(0f) * 0.5f)
            val sweepPos = (t / 4.2f % 1f) * (liveSweep + 2f * padding) - padding
            val visibility = (liveSweep / 8f).coerceIn(0f, 1f)
            if (visibility > 0f) {
                val midRad = (liveStart + liveSweep * 0.5f) * PI / 180.0
                val direction = Offset(cos(midRad).toFloat(), sin(midRad).toFloat())
                val span = (liveSweep / 360f).coerceIn(0f, 1f)
                val glowOffset = radius * lerp(0.68f, 0.08f, span)
                // Keep the transparent edge inside the inscribed circle, even at 12 o'clock.
                val glowRadius = radius * 0.99f - glowOffset
                drawRingHalo(
                    halo, center + direction * glowOffset, glowRadius,
                    visibility * (0.28f + 0.07f * breath[2] + 0.10f * flash)
                )
                if (flash > 0f) {
                    drawRingHalo(
                        halo, center + direction * (radius * 0.71f),
                        radius * lerp(0.12f, 0.28f, progress), visibility * flash * 0.65f
                    )
                }
            }

            for (dotIdx in 0 until dots.count) {
                val ring = dots.ringIndex[dotIdx]
                val wave = breath[ring]
                val hit = impact[ring]
                val r = radius * dots.radiusFrac[dotIdx]
                val pt = Offset(center.x + dots.cos[dotIdx] * r, center.y + dots.sin[dotIdx] * r)
                val rel = normalizeDeg(dots.angleDeg[dotIdx] - liveStart)
                val distance = min(rel - liveSweep, 360f - rel).coerceAtLeast(0f)
                val edge = (1f - distance / dots.featherDeg[dotIdx]).coerceAtLeast(0f)
                val active = edge * edge * visibility

                var dotR = baseDotR
                var core = dormantColor
                if (active < 1f) {
                    val phase = dots.starPhase[dotIdx]
                    val twinkle = 0.98f + 0.20f * sin(t * (1.1f + phase * 0.17f) + phase)
                    core = dormantColor.copy(alpha = dormantAlpha * (twinkle + 0.34f * hit))
                    dotR *= 1f + 0.08f * hit
                    val owner = ownerIndex[dotIdx]
                    if (panoramaMix > 0f && owner >= 0) {
                        val pulse = sectorPulse[owner]
                        val alpha = (if (isLight) 0.42f else 0.46f) + 0.08f * pulse + 0.18f * hit
                        core = lerpColor(core, arcs[owner].color.copy(alpha = alpha), panoramaMix)
                        dotR = lerp(dotR, panoramaDotR * (1f + 0.07f * pulse + 0.14f * hit), panoramaMix)
                    }
                }
                if (active > 0f) {
                    // Include the feather's distance outside the arc so neither tail flashes on wrap.
                    val gap = abs(rel - sweepPos)
                    val angularGap = min(gap, abs(360f - gap))
                    val x = ((angularGap + distance) / width).coerceAtMost(1f)
                    val pearl = 1f - x * x * (3f - 2f * x)
                    val heat = dots.heat[dotIdx]
                    val scale = lerp(0.90f, 1.24f, wave) * (1f + 0.20f * hit + 0.05f * pearl)
                    dotR = lerp(dotR, maxDotR * heat * scale, active)
                    val haloR = min(radius - r, dotR * (3.3f + 0.85f * pearl + 0.6f * hit))
                    val light = (0.68f + 0.22f * wave + 0.27f * pearl + 0.35f * hit).coerceAtMost(1f)
                    drawRingHalo(halo, pt, haloR, active * light)
                    val white = hotBlend * heat + 0.12f * wave + 0.29f * pearl + 0.25f * hit
                    val hotCore = lerpColor(liveColor, Color.White, white.coerceAtMost(0.88f))
                    core = if (active == 1f) hotCore else lerpColor(core, hotCore, active)
                }
                drawCircle(color = core, radius = dotR, center = pt)
            }
        }

        // Keep long durations and larger font scales inside the opening.
        val style = LocalEarStatsThemeStyle.current
        Column(Modifier.fillMaxWidth(0.48f), horizontalAlignment = Alignment.CenterHorizontally) {
            RollingDurationText(
                durationMs = totalDurationMs,
                numberSize = 31.sp,
                unitSize = 14.sp,
                color = colors.textPrimary,
                mutedUnitColor = colors.textSecondary,
                numberFontFamily = if (style == AppThemeStyle.PAPER) {
                    EarStatsFonts.NotoSerif
                } else {
                    EarStatsFonts.OutfitDisplay
                },
                numberWeight = if (style == AppThemeStyle.CLASSIC) FontWeight.SemiBold else FontWeight.Light,
                unitWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = centerSubtitle,
                color = colors.textSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
            if (panoramaMode && slices.size > 1) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "全景配色",
                    color = liveColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

/**
 * Smooth cubic Bezier dual-curve area chart with vertical gradient fill,
 * previous-period ghost overlay curve, clean non-duplicate Y ticks, single-point marker,
 * and interactive touch/drag scrubbing.
 */
private val curveTickRatios = listOf(1f, 0.75f, 0.5f, 0.25f, 0f)

/**
 * Smooth cubic Bezier dual-curve area chart with vertical gradient fill,
 * previous-period ghost overlay curve, clean non-duplicate Y ticks, single-point marker,
 * and interactive touch/drag scrubbing.
 *
 * All heavy geometry (spline paths, area fills, gradients and measured tick/label layouts) is
 * built once per data/size/theme inside `drawWithCache`; scrubbing only reads the selected-index
 * state inside the draw lambda, so drags invalidate draw without rebuilding paths or re-measuring.
 */
@Composable
fun DeviceDualCurveChart(
    points: List<BarChartPoint>,
    previousPoints: List<BarChartPoint>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    selectionResetKey: Any = Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val measurer = rememberTextMeasurer()
    val selectedState = remember(selectionResetKey) { mutableIntStateOf(-1) }
    val selectedIdx = selectedState.intValue
    if (selectedIdx >= points.size) selectedState.intValue = -1

    val n = points.size
    if (n == 0) {
        Text("本周期暂无时长数据", color = colors.textSecondary, fontSize = 12.sp)
        return
    }

    val maxMs = remember(points, previousPoints) {
        max(
            points.maxOfOrNull { it.durationMs } ?: 0L,
            previousPoints.maxOfOrNull { it.durationMs } ?: 0L
        ).coerceAtLeast(60_000L)
    }

    val useHours = maxMs >= 3_600_000L
    val ceilingMs = remember(maxMs, useHours) {
        if (useHours) {
            val hrs = ceil(maxMs / 3_600_000.0).toLong().coerceAtLeast(2L)
            val rounded = if (hrs % 2L == 1L) hrs + 1L else hrs
            rounded * 3_600_000L
        } else {
            val mins = ceil(maxMs / 60_000.0 / 20.0).toLong().coerceAtLeast(1L) * 20L
            mins * 60_000L
        }
    }
    val axisStyle = remember(colors) {
        TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum")
    }
    val prevHasData = remember(previousPoints) { previousPoints.any { it.durationMs > 0L } }
    val hasPrev = n > 1 && prevHasData

    val chartModifier = remember(
        points, previousPoints, accentColor, colors, ceilingMs, useHours, axisStyle, measurer, selectedState
    ) {
        Modifier
            .fillMaxWidth()
            .height(178.dp)
            .pointerInput(points) {
                detectTapGestures { offset ->
                    val leftPad = 34.dp.toPx()
                    val w = (size.width - leftPad - 8.dp.toPx()).coerceAtLeast(1f)
                    val rel = ((offset.x - leftPad) / w).coerceIn(0f, 1f)
                    val idx = if (n <= 1) 0 else (rel * (n - 1)).roundToInt().coerceIn(0, n - 1)
                    selectedState.intValue = if (selectedState.intValue == idx) -1 else idx
                }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures(
                    onDragEnd = {},
                    onDragCancel = {}
                ) { change, _ ->
                    val leftPad = 34.dp.toPx()
                    val w = (size.width - leftPad - 8.dp.toPx()).coerceAtLeast(1f)
                    val rel = ((change.position.x - leftPad) / w).coerceIn(0f, 1f)
                    selectedState.intValue = if (n <= 1) 0 else (rel * (n - 1)).roundToInt().coerceIn(0, n - 1)
                }
            }
            .drawWithCache {
                val leftPad = 34.dp.toPx()
                val rightPad = 8.dp.toPx()
                val topPad = 10.dp.toPx()
                val bottomPad = 24.dp.toPx()
                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                val baselineY = topPad + plotH
                val ceilingF = ceilingMs.toFloat()

                fun xFor(i: Int): Float =
                    if (n <= 1) leftPad + plotW / 2f else leftPad + plotW * (i.toFloat() / (n - 1))

                fun yFor(ms: Long): Float =
                    baselineY - (ms.toFloat() / ceilingF).coerceIn(0f, 1f) * plotH

                val hairline = colors.borderHairline.copy(alpha = if (isLight) 0.55f else 0.45f)
                val hairlineStroke = 0.75.dp.toPx()
                val tickLines = Array(curveTickRatios.size) { tIdx ->
                    val ratio = curveTickRatios[tIdx]
                    val y = baselineY - ratio * plotH
                    val tickVal = (ceilingMs * ratio).toLong()
                    val label = when {
                        tickVal <= 0L -> if (useHours) "0h" else "0m"
                        useHours -> {
                            val hFloat = tickVal / 3_600_000f
                            if (abs(hFloat - hFloat.roundToInt()) < 0.05f) "${hFloat.roundToInt()}h"
                            else String.format(java.util.Locale.ROOT, "%.1fh", hFloat)
                        }
                        else -> "${(tickVal / 60_000.0).roundToInt()}m"
                    }
                    val measured = measurer.measure(label, axisStyle)
                    Triple(y, measured, y - measured.size.height / 2f)
                }

                // Secondary ghost comparison curve
                val prevCoords: List<Offset>? = if (hasPrev) {
                    List(n) { i ->
                        val v = previousPoints.getOrNull(i)?.durationMs ?: 0L
                        Offset(xFor(i), yFor(v))
                    }
                } else null
                val prevPath: Path? = prevCoords?.let { buildSmoothSplinePath(it, baselineY) }
                val prevFill: Path? = if (prevCoords != null && prevPath != null) {
                    Path().apply {
                        addPath(prevPath)
                        lineTo(prevCoords.last().x, baselineY)
                        lineTo(prevCoords.first().x, baselineY)
                        close()
                    }
                } else null
                val ghostColor = if (isLight) Color(0xFF6B6B7C) else Color(0xFF9C9CB6)
                val prevFillBrush = if (prevFill != null) {
                    Brush.verticalGradient(
                        colors = listOf(ghostColor.copy(alpha = 0.12f), Color.Transparent),
                        startY = topPad,
                        endY = baselineY
                    )
                } else null
                val prevLineColor = ghostColor.copy(alpha = if (isLight) 0.38f else 0.36f)

                // Primary glowing Bezier curve + vertical area fill (or crisp point when n == 1)
                val curCoords = List(n) { i -> Offset(xFor(i), yFor(points[i].durationMs)) }
                val curPath: Path? = if (curCoords.size > 1) buildSmoothSplinePath(curCoords, baselineY) else null
                val curFill: Path? = if (curPath != null) {
                    Path().apply {
                        addPath(curPath)
                        lineTo(curCoords.last().x, baselineY)
                        lineTo(curCoords.first().x, baselineY)
                        close()
                    }
                } else null
                val curFillBrush = if (curFill != null) {
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isLight) 0.28f else 0.44f),
                            accentColor.copy(alpha = if (isLight) 0.05f else 0.08f),
                            Color.Transparent
                        ),
                        startY = topPad,
                        endY = baselineY
                    )
                } else null
                val singleGradient = if (curCoords.size == 1) {
                    Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.78f), accentColor.copy(alpha = 0.08f)),
                        startY = curCoords[0].y,
                        endY = baselineY
                    )
                } else null

                val strokeGhost = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeGlow = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val strokeMain = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val accentGlowColor = accentColor.copy(alpha = 0.28f)
                val accentHaloColor = accentColor.copy(alpha = if (isLight) 0.18f else 0.36f)
                val accentSelectionLine = accentColor.copy(alpha = 0.50f)
                val r11 = 11.dp.toPx()
                val r9 = 9.dp.toPx()
                val r5 = 5.dp.toPx()
                val r45 = 4.5.dp.toPx()
                val r2 = 2.dp.toPx()
                val singleStroke = 3.dp.toPx()
                val selectionStroke = 1.dp.toPx()

                val maxLabels = min(n, 5)
                val indicesToShow = if (n <= maxLabels) {
                    (0 until n).toList()
                } else {
                    List(maxLabels) { step ->
                        ((step.toFloat() / (maxLabels - 1)) * (n - 1)).roundToInt()
                    }.distinct()
                }
                val labelTopY = baselineY + 6.dp.toPx()
                val xLabels: List<Pair<TextLayoutResult, Offset>> = indicesToShow.map { idx ->
                    val measured = measurer.measure(points[idx].label, axisStyle)
                    val cx = (xFor(idx) - measured.size.width / 2f)
                        .coerceIn(leftPad, (leftPad + plotW - measured.size.width).coerceAtLeast(leftPad))
                    measured to Offset(cx, labelTopY)
                }

                onDrawBehind {
                    val selected = selectedState.intValue
                    tickLines.forEach { (y, measured, labelTop) ->
                        drawLine(
                            color = hairline,
                            start = Offset(leftPad, y),
                            end = Offset(leftPad + plotW, y),
                            strokeWidth = hairlineStroke
                        )
                        drawText(measured, topLeft = Offset(0f, labelTop))
                    }

                    if (prevPath != null && prevFill != null && prevFillBrush != null) {
                        drawPath(path = prevFill, brush = prevFillBrush)
                        drawPath(path = prevPath, color = prevLineColor, style = strokeGhost)
                    }

                    if (curCoords.size == 1) {
                        val pt = curCoords[0]
                        if (singleGradient != null) {
                            drawLine(
                                brush = singleGradient,
                                start = pt,
                                end = Offset(pt.x, baselineY),
                                strokeWidth = singleStroke,
                                cap = StrokeCap.Round
                            )
                        }
                        drawCircle(accentGlowColor, radius = r11, center = pt)
                        drawCircle(accentColor, radius = r5, center = pt)
                        drawCircle(Color.White, radius = r2, center = pt)
                    } else if (curPath != null && curFill != null && curFillBrush != null) {
                        drawPath(path = curFill, brush = curFillBrush)
                        drawPath(path = curPath, color = accentHaloColor, style = strokeGlow)
                        drawPath(path = curPath, color = accentColor, style = strokeMain)
                    }

                    if (selected in curCoords.indices) {
                        val pt = curCoords[selected]
                        drawLine(
                            color = accentSelectionLine,
                            start = Offset(pt.x, topPad),
                            end = Offset(pt.x, baselineY),
                            strokeWidth = selectionStroke
                        )
                        drawCircle(accentGlowColor, radius = r9, center = pt)
                        drawCircle(accentColor, radius = r45, center = pt)
                        drawCircle(Color.White, radius = r2, center = pt)
                    }

                    xLabels.forEach { (measured, topLeft) ->
                        drawText(measured, topLeft = topLeft)
                    }
                }
            }
    }

    Column(modifier) {
        Spacer(chartModifier)

        Spacer(Modifier.height(6.dp))
        if (selectedIdx in points.indices) {
            val cur = points[selectedIdx]
            val prev = previousPoints.getOrNull(selectedIdx)
            val detailText = buildString {
                append(cur.fullLabel)
                append(" · 本期 ")
                append(formatCompactDuration(cur.durationMs))
                if (prev != null) {
                    append(" · 上期 ")
                    append(formatCompactDuration(prev.durationMs))
                }
            }
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (isLight) 0.12f else 0.18f))
                    .border(0.75.dp, accentColor.copy(alpha = 0.38f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(detailText, color = colors.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LegendChip(color = accentColor, label = "当前周期")
                if (prevHasData) {
                    LegendChip(
                        color = if (isLight) Color(0xFF6B6B7C).copy(alpha = 0.55f) else Color(0xFFA0A0B8).copy(alpha = 0.55f),
                        label = "上期对比"
                    )
                }
                Spacer(Modifier.weight(1f))
                Text("滑动查看明细", color = colors.textTertiary, fontSize = 10.sp)
            }
        }
    }
}

private fun buildSmoothSplinePath(pts: List<Offset>, maxY: Float): Path {
    val path = Path()
    if (pts.isEmpty()) return path
    path.moveTo(pts[0].x, pts[0].y)
    if (pts.size == 1) return path
    for (i in 0 until pts.size - 1) {
        val p0 = pts[max(0, i - 1)]
        val p1 = pts[i]
        val p2 = pts[i + 1]
        val p3 = pts[min(pts.size - 1, i + 2)]
        val c1x = p1.x + (p2.x - p0.x) / 6f
        val c1y = (p1.y + (p2.y - p0.y) / 6f).coerceIn(0f, maxY)
        val c2x = p2.x - (p3.x - p1.x) / 6f
        val c2y = (p2.y - (p3.y - p1.y) / 6f).coerceIn(0f, maxY)
        path.cubicTo(c1x, c1y, c2x, c2y, p2.x, p2.y)
    }
    return path
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Spacer(Modifier.size(7.dp).background(color, CircleShape))
        Text(label, color = LocalEarStatsColors.current.textSecondary, fontSize = 10.sp)
    }
}

/**
 * 24-Hour filled polar wedge radar clock matching the video's "使用时段" centerpiece.
 */
@Composable
fun PolarHourClockChart(
    buckets: List<HourlyBucket>,
    peakHour: Int,
    accentColor: Color,
    selectedHour: Int,
    onSelectHour: (Int) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 152.dp
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val fractions = remember(buckets) {
        val byHour = buckets.associateBy { it.hour }
        FloatArray(24) { h -> byHour[h]?.fractionOfPeak?.coerceIn(0f, 1f) ?: 0f }
    }
    val labelStyle = remember(colors) {
        TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum")
    }

    Spacer(
        modifier
            .size(size)
            .pointerInput(buckets, selectedHour) {
                detectTapGestures { pos ->
                    val dx = pos.x - this.size.width / 2f
                    val dy = pos.y - this.size.height / 2f
                    val dist = hypot(dx, dy)
                    val maxR = min(this.size.width, this.size.height) / 2f
                    if (dist < maxR * 0.22f || dist > maxR * 0.84f) return@detectTapGestures
                    val deg = normalizeDeg((atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat() + 90f)
                    val hour = ((deg / 15f).toInt()) % 24
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectHour(if (selectedHour == hour) -1 else hour)
                }
            }
            .drawWithCache {
                val half = this.size.minDimension / 2f
                val outerR = half * 0.78f
                val innerR = half * 0.22f
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val dialCenter = Offset(cx, cy)
                val innerRect = androidx.compose.ui.geometry.Rect(cx - innerR, cy - innerR, cx + innerR, cy + innerR)
                val dialBg = if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.045f)
                val gridLine = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.09f)
                val emptyWedgeColor = if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.04f)
                val focusedRimColor = Color.White.copy(alpha = if (isLight) 0.65f else 0.85f)
                val centerFill = if (isLight) colors.cardSurface else Color(0xFF0E0E13)

                val startAngles = FloatArray(24) { h -> -90f + h * 15f + 0.9f }
                val wedgeRadii = FloatArray(24) { h ->
                    val f = fractions[h]
                    if (f > 0f) lerp(innerR + (outerR - innerR) * 0.16f, outerR, f) else innerR + (outerR - innerR) * 0.10f
                }
                val dimWedgeColors = Array(24) { h ->
                    val f = fractions[h]
                    if (f <= 0f) emptyWedgeColor else accentColor.copy(alpha = lerp(0.24f, 0.66f, f))
                }
                val wedgePaths = Array(24) { h ->
                    val startAngle = startAngles[h]
                    val sweepAngle = 13.2f
                    val wedgeR = wedgeRadii[h]
                    val startRad = startAngle * PI / 180.0
                    val endRad = (startAngle + sweepAngle) * PI / 180.0
                    Path().apply {
                        moveTo(cx + cos(startRad).toFloat() * innerR, cy + sin(startRad).toFloat() * innerR)
                        arcTo(
                            rect = androidx.compose.ui.geometry.Rect(cx - wedgeR, cy - wedgeR, cx + wedgeR, cy + wedgeR),
                            startAngleDegrees = startAngle,
                            sweepAngleDegrees = sweepAngle,
                            forceMoveTo = false
                        )
                        lineTo(cx + cos(endRad).toFloat() * innerR, cy + sin(endRad).toFloat() * innerR)
                        arcTo(
                            rect = innerRect,
                            startAngleDegrees = startAngle + sweepAngle,
                            sweepAngleDegrees = -sweepAngle,
                            forceMoveTo = false
                        )
                        close()
                    }
                }
                val hourLabels: List<Pair<TextLayoutResult, Offset>> = listOf(0, 6, 12, 18).map { h ->
                    val rad = (-90.0 + h * 15.0) * PI / 180.0
                    val labelR = half * 0.90f
                    val measured = measurer.measure("$h", labelStyle)
                    val pt = Offset(
                        cx + cos(rad).toFloat() * labelR - measured.size.width / 2f,
                        cy + sin(rad).toFloat() * labelR - measured.size.height / 2f
                    )
                    measured to pt
                }
                val stroke075 = Stroke(0.75.dp.toPx())
                val stroke06 = Stroke(0.6.dp.toPx())
                val focusStroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)

                onDrawBehind {
                    drawCircle(dialBg, radius = outerR, center = dialCenter)
                    drawCircle(gridLine, radius = outerR, center = dialCenter, style = stroke075)
                    drawCircle(gridLine, radius = lerp(innerR, outerR, 0.5f), center = dialCenter, style = stroke06)

                    for (h in 0..23) {
                        val f = fractions[h]
                        val isFocused = (selectedHour >= 0 && h == selectedHour) || (selectedHour < 0 && h == peakHour && f > 0f)
                        val wedgeColor = when {
                            f <= 0f -> emptyWedgeColor
                            isFocused -> accentColor
                            else -> dimWedgeColors[h]
                        }
                        drawPath(path = wedgePaths[h], color = wedgeColor)
                        if (isFocused && f > 0f) {
                            val wedgeR = wedgeRadii[h]
                            drawArc(
                                color = focusedRimColor,
                                startAngle = startAngles[h],
                                sweepAngle = 13.2f,
                                useCenter = false,
                                topLeft = Offset(cx - wedgeR, cy - wedgeR),
                                size = Size(wedgeR * 2f, wedgeR * 2f),
                                style = focusStroke
                            )
                        }
                    }

                    drawCircle(centerFill, radius = innerR, center = dialCenter)
                    drawCircle(gridLine, radius = innerR, center = dialCenter, style = stroke075)

                    hourLabels.forEach { (measured, pt) -> drawText(measured, topLeft = pt) }
                }
            }
    )
}

/**
 * Interactive Weekday Bubble Strip (日 一 二 三 四 五 六) with connecting horizontal track
 * and proportionally scaled glowing orbs.
 */
@Composable
fun WeekdayBubbleTrack(
    buckets: List<WeekdayBucket>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    selectionResetKey: Any = Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val totalMs = remember(buckets) { buckets.sumOf { it.durationMs }.coerceAtLeast(1L) }
    val ordered = remember(buckets) {
        val map = buckets.associateBy { it.dayOfWeek }
        listOf(
            7 to "日", 1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六"
        ).map { (dow, short) ->
            short to (map[dow] ?: WeekdayBucket(dow, "周$short", 0L, 0f))
        }
    }
    val pickedState = remember(selectionResetKey) { mutableIntStateOf(-1) }
    val pickedDow = pickedState.intValue

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            ordered.forEach { (short, bucket) ->
                val isSelected = pickedDow == bucket.dayOfWeek
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { pickedState.intValue = if (isSelected) -1 else bucket.dayOfWeek }
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = short,
                        color = if (isSelected) colors.textPrimary else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(ordered, pickedState) {
                    detectTapGestures { pos ->
                        val idx = ((pos.x / size.width.coerceAtLeast(1)) * 7f).toInt().coerceIn(0, 6)
                        val dow = ordered[idx].second.dayOfWeek
                        pickedState.intValue = if (pickedState.intValue == dow) -1 else dow
                    }
                }
                .drawWithCache {
                    val step = this.size.width / 7f
                    val cy = this.size.height / 2f
                    val startX = step * 0.5f
                    val endX = this.size.width - step * 0.5f
                    val trackColor = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.12f)
                    val trackStroke = 1.5.dp.toPx()
                    val emptyFill = if (isLight) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.18f)
                    val ringGap = 3.dp.toPx()
                    val ringStroke = Stroke(1.3.dp.toPx())
                    val emptyDotR = 2.5.dp.toPx()
                    val minDotR = 4.dp.toPx()
                    val maxDotR = 9.4.dp.toPx()

                    val dotCx = FloatArray(7) { (it + 0.5f) * step }
                    val dotFraction = FloatArray(7) { ordered[it].second.fractionOfPeak.coerceIn(0f, 1f) }
                    val dotHasData = BooleanArray(7) { ordered[it].second.durationMs > 0L }
                    val dotDow = IntArray(7) { ordered[it].second.dayOfWeek }
                    val dotIsPeak = BooleanArray(7) { dotHasData[it] && dotFraction[it] >= 0.999f }
                    val dotRadius = FloatArray(7) { i ->
                        if (!dotHasData[i]) emptyDotR else lerp(minDotR, maxDotR, dotFraction[i])
                    }
                    val dotFill = Array(7) { i ->
                        if (!dotHasData[i]) emptyFill else accentColor.copy(alpha = lerp(0.45f, 1f, dotFraction[i]))
                    }
                    val glowBrushes = Array(7) { i ->
                        if (!dotHasData[i]) null else {
                            val r = dotRadius[i] * 2.2f
                            Brush.radialGradient(
                                colors = listOf(accentColor.copy(alpha = 0.46f), Color.Transparent),
                                center = Offset(dotCx[i], cy),
                                radius = r
                            )
                        }
                    }
                    val dotGlowRadius = FloatArray(7) { dotRadius[it] * 2.2f }

                    onDrawBehind {
                        val picked = pickedState.intValue
                        drawLine(
                            color = trackColor,
                            start = Offset(startX, cy),
                            end = Offset(endX, cy),
                            strokeWidth = trackStroke,
                            cap = StrokeCap.Round
                        )
                        for (i in 0 until 7) {
                            val c = Offset(dotCx[i], cy)
                            val f = dotFraction[i]
                            val isSelected = picked == dotDow[i]
                            val hasGlow = dotHasData[i] && (dotIsPeak[i] || isSelected || f > 0.45f)
                            if (hasGlow) {
                                glowBrushes[i]?.let { brush ->
                                    drawCircle(brush = brush, radius = dotGlowRadius[i], center = c)
                                }
                            }
                            drawCircle(color = dotFill[i], radius = dotRadius[i], center = c)
                            if (isSelected) {
                                drawCircle(
                                    color = colors.textPrimary,
                                    radius = dotRadius[i] + ringGap,
                                    center = c,
                                    style = ringStroke
                                )
                            }
                        }
                    }
                }
        )
        val picked = ordered.firstOrNull { it.second.dayOfWeek == pickedDow }?.second
        if (picked != null) {
            Spacer(Modifier.height(6.dp))
            val pct = if (picked.durationMs > 0L) ((picked.durationMs * 100.0) / totalMs).roundToInt() else 0
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = if (isLight) 0.12f else 0.18f))
                    .border(0.75.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text(
                    "${picked.label} · ${formatCompactDuration(picked.durationMs)} · 占 $pct%",
                    color = colors.textPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun AccentProgressBar(
    fraction: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp
) {
    val colors = LocalEarStatsColors.current
    // Read the spring value only inside the draw lambda: the bar fills smoothly without
    // recomposing on every animation frame.
    val animatedState = animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "accent_bar"
    )
    Spacer(
        modifier
            .fillMaxWidth()
            .height(height)
            .drawWithCache {
                val trackColor = colors.barTrack
                val fillBrush = Brush.horizontalGradient(
                    colors = listOf(accentColor.copy(alpha = 0.72f), accentColor)
                )
                val radius = CornerRadius(size.height / 2f, size.height / 2f)
                onDrawBehind {
                    drawRoundRect(color = trackColor, cornerRadius = radius)
                    val animated = animatedState.value
                    if (animated > 0.005f) {
                        drawRoundRect(
                            brush = fillBrush,
                            size = Size(size.width * animated, size.height),
                            cornerRadius = radius
                        )
                    }
                }
            }
    )
}

internal fun formatCompactDuration(ms: Long): String {
    val totalMin = (ms.coerceAtLeast(0L)) / 60_000L
    val h = totalMin / 60L
    val m = totalMin % 60L
    return when {
        h > 0L && m > 0L -> "${h}h ${m}min"
        h > 0L -> "${h}h"
        else -> "${m}min"
    }
}

internal fun lerpColor(a: Color, b: Color, t: Float): Color {
    val clamped = t.coerceIn(0f, 1f)
    return Color(
        red = lerp(a.red, b.red, clamped),
        green = lerp(a.green, b.green, clamped),
        blue = lerp(a.blue, b.blue, clamped),
        alpha = lerp(a.alpha, b.alpha, clamped)
    )
}
