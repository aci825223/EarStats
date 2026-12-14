package com.earstats.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.BarChartPoint
import com.earstats.app.data.HourlyBucket
import com.earstats.app.data.WeekdayBucket
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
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

private fun angularDistanceToArc(deg: Float, startDeg: Float, sweepDeg: Float): Float {
    if (sweepDeg <= 0.01f) return 180f
    if (sweepDeg >= 359.5f) return 0f
    val rel = normalizeDeg(deg - startDeg)
    if (rel <= sweepDeg) return 0f
    return min(rel - sweepDeg, 360f - rel)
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
    val isLight = colors == EarStatsLightColors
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

    val panoramaMix by animateFloatAsState(
        targetValue = if (panoramaMode) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "ring_panorama_mix"
    )

    val shimmerTransition = rememberInfiniteTransition(label = "constellation_shimmer")
    val breathe by shimmerTransition.animateFloat(
        initialValue = 0.90f,
        targetValue = 1.10f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "constellation_breathe"
    )

    // 6 concentric precision staggered rings (276 ultra-fine micro-dots matching luxury watch/acoustic aesthetics)
    val ringSpecs = remember {
        listOf(
            0.555f to 32,
            0.635f to 38,
            0.715f to 44,
            0.795f to 48,
            0.875f to 54,
            0.955f to 60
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
            val dormantColor = if (isLight) Color(0xFF14141D).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.15f)

            // Soft luminous ambient cloud behind the lit sector (gives depth without washing out crisp dots)
            if (liveSweep > 1f) {
                val midRad = ((liveStart + liveSweep / 2f) * PI / 180.0)
                val glowOffset = radius * (if (liveSweep > 240f) 0.15f else 0.72f)
                val glowCenter = Offset(
                    center.x + cos(midRad).toFloat() * glowOffset,
                    center.y + sin(midRad).toFloat() * glowOffset
                )
                val glowRadius = radius * lerp(0.42f, 0.98f, (liveSweep / 360f).coerceIn(0f, 1f))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            liveColor.copy(alpha = if (isLight) 0.11f else 0.16f),
                            liveColor.copy(alpha = if (isLight) 0.03f else 0.05f),
                            Color.Transparent
                        ),
                        center = glowCenter,
                        radius = glowRadius
                    ),
                    radius = glowRadius,
                    center = glowCenter
                )
            }

            ringSpecs.forEachIndexed { ringIdx, (radiusFrac, dotCount) ->
                val r = radius * radiusFrac
                val stepDeg = 360f / dotCount
                val stagger = if (ringIdx % 2 == 1) stepDeg * 0.5f else 0f
                // Subtle inner-to-outer jewel falloff (inner rings glow slightly tighter & hotter)
                val ringHeat = lerp(1.06f, 0.84f, ringIdx / 5f)

                for (i in 0 until dotCount) {
                    val deg = i * stepDeg + stagger
                    val rad = deg * PI / 180.0
                    val pt = Offset(
                        center.x + cos(rad).toFloat() * r,
                        center.y + sin(rad).toFloat() * r
                    )

                    val distToActive = angularDistanceToArc(deg, liveStart, liveSweep)
                    // Feathered organic falloff at sector edges (looks like a glowing cloud rather than a harsh pie cut!)
                    val featherDeg = lerp(12f, 22f, ringIdx / 5f)
                    val activeIntensity = when {
                        liveSweep <= 0.1f -> 0f
                        distToActive <= 0f -> 1f
                        distToActive < featherDeg -> (1f - distToActive / featherDeg).pow(1.8f)
                        else -> 0f
                    }

                    if (activeIntensity > 0.03f) {
                        val dotR = lerp(1.15.dp.toPx(), 2.25.dp.toPx(), activeIntensity) *
                            ringHeat * (0.95f + 0.05f * breathe)
                        val haloR = dotR * lerp(1.8f, 3.6f, activeIntensity)
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    liveColor.copy(alpha = (if (isLight) 0.28f else 0.52f) * activeIntensity),
                                    liveColor.copy(alpha = 0f)
                                ),
                                center = pt,
                                radius = haloR
                            ),
                            radius = haloR,
                            center = pt
                        )
                        val hotCore = lerpColor(
                            liveColor,
                            Color.White,
                            (if (isLight) 0.06f else 0.36f) * activeIntensity * ringHeat.coerceAtMost(1f)
                        )
                        drawCircle(
                            color = hotCore.copy(alpha = lerp(0.24f, 1f, activeIntensity)),
                            radius = dotR,
                            center = pt
                        )
                    } else if (panoramaMix > 0.02f) {
                        val owner = arcs.firstOrNull { angleInArc(deg, it.startDeg, it.sweepDeg) }
                        if (owner != null && owner.durationMs > 0L) {
                            drawCircle(
                                color = owner.color.copy(alpha = (if (isLight) 0.42f else 0.46f) * panoramaMix),
                                radius = lerp(1.15.dp.toPx(), 1.65.dp.toPx(), panoramaMix),
                                center = pt
                            )
                        } else {
                            drawCircle(color = dormantColor, radius = 1.15.dp.toPx(), center = pt)
                        }
                    } else {
                        drawCircle(color = dormantColor, radius = 1.15.dp.toPx(), center = pt)
                    }
                }
            }
        }

        // Sculptural editorial center readout
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            DurationText(
                durationMs = totalDurationMs,
                numberSize = 31.sp,
                unitSize = 14.sp,
                color = colors.textPrimary,
                mutedUnitColor = colors.textSecondary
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
@Composable
fun DeviceDualCurveChart(
    points: List<BarChartPoint>,
    previousPoints: List<BarChartPoint>,
    accentColor: Color,
    modifier: Modifier = Modifier,
    selectionResetKey: Any = Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val measurer = rememberTextMeasurer()
    var selectedIdx by remember(selectionResetKey) { mutableIntStateOf(-1) }
    if (selectedIdx >= points.size) selectedIdx = -1

    val n = points.size
    if (n == 0) {
        Text("本周期暂无时长数据", color = colors.textSecondary, fontSize = 12.sp)
        return
    }

    val maxMs = max(
        points.maxOfOrNull { it.durationMs } ?: 0L,
        previousPoints.maxOfOrNull { it.durationMs } ?: 0L
    ).coerceAtLeast(60_000L)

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
    val tickRatios = listOf(1f, 0.75f, 0.5f, 0.25f, 0f)
    val axisStyle = TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum")

    Column(modifier) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(178.dp)
                .pointerInput(points) {
                    detectTapGestures { offset ->
                        val leftPad = 34.dp.toPx()
                        val w = (size.width - leftPad - 8.dp.toPx()).coerceAtLeast(1f)
                        val rel = ((offset.x - leftPad) / w).coerceIn(0f, 1f)
                        val idx = if (n <= 1) 0 else (rel * (n - 1)).roundToInt().coerceIn(0, n - 1)
                        selectedIdx = if (selectedIdx == idx) -1 else idx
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
                        selectedIdx = if (n <= 1) 0 else (rel * (n - 1)).roundToInt().coerceIn(0, n - 1)
                    }
                }
        ) {
            val leftPad = 34.dp.toPx()
            val rightPad = 8.dp.toPx()
            val topPad = 10.dp.toPx()
            val bottomPad = 24.dp.toPx()
            val plotW = (size.width - leftPad - rightPad).coerceAtLeast(1f)
            val plotH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val baselineY = topPad + plotH

            fun xFor(i: Int): Float =
                if (n <= 1) leftPad + plotW / 2f else leftPad + plotW * (i.toFloat() / (n - 1))

            fun yFor(ms: Long): Float =
                baselineY - (ms.toFloat() / ceilingMs.toFloat()).coerceIn(0f, 1f) * plotH

            tickRatios.forEach { ratio ->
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
                drawLine(
                    color = colors.borderHairline.copy(alpha = if (isLight) 0.55f else 0.45f),
                    start = Offset(leftPad, y),
                    end = Offset(leftPad + plotW, y),
                    strokeWidth = 0.75.dp.toPx()
                )
                val measured = measurer.measure(label, axisStyle)
                drawText(measured, topLeft = Offset(0f, y - measured.size.height / 2f))
            }

            // Secondary ghost comparison curve
            if (previousPoints.isNotEmpty() && previousPoints.any { it.durationMs > 0L } && n > 1) {
                val prevCoords = List(n) { i ->
                    val v = previousPoints.getOrNull(i)?.durationMs ?: 0L
                    Offset(xFor(i), yFor(v))
                }
                val prevPath = buildSmoothSplinePath(prevCoords, baselineY)
                val prevFill = Path().apply {
                    addPath(prevPath)
                    lineTo(prevCoords.last().x, baselineY)
                    lineTo(prevCoords.first().x, baselineY)
                    close()
                }
                val ghostColor = if (isLight) Color(0xFF6B6B7C) else Color(0xFF9C9CB6)
                drawPath(
                    path = prevFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(ghostColor.copy(alpha = 0.12f), Color.Transparent),
                        startY = topPad,
                        endY = baselineY
                    )
                )
                drawPath(
                    path = prevPath,
                    color = ghostColor.copy(alpha = if (isLight) 0.38f else 0.36f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            // Primary glowing Bezier curve + vertical area fill (or crisp point when n == 1)
            val curCoords = points.mapIndexed { i, pt -> Offset(xFor(i), yFor(pt.durationMs)) }
            if (curCoords.size == 1) {
                val pt = curCoords[0]
                drawLine(
                    brush = Brush.verticalGradient(
                        colors = listOf(accentColor.copy(alpha = 0.78f), accentColor.copy(alpha = 0.08f)),
                        startY = pt.y,
                        endY = baselineY
                    ),
                    start = pt,
                    end = Offset(pt.x, baselineY),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawCircle(accentColor.copy(alpha = 0.28f), radius = 11.dp.toPx(), center = pt)
                drawCircle(accentColor, radius = 5.dp.toPx(), center = pt)
                drawCircle(Color.White, radius = 2.dp.toPx(), center = pt)
            } else {
                val curPath = buildSmoothSplinePath(curCoords, baselineY)
                val curFill = Path().apply {
                    addPath(curPath)
                    lineTo(curCoords.last().x, baselineY)
                    lineTo(curCoords.first().x, baselineY)
                    close()
                }
                drawPath(
                    path = curFill,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isLight) 0.28f else 0.44f),
                            accentColor.copy(alpha = if (isLight) 0.05f else 0.08f),
                            Color.Transparent
                        ),
                        startY = topPad,
                        endY = baselineY
                    )
                )
                drawPath(
                    path = curPath,
                    color = accentColor.copy(alpha = if (isLight) 0.18f else 0.36f),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = curPath,
                    color = accentColor,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }

            if (selectedIdx in curCoords.indices) {
                val pt = curCoords[selectedIdx]
                drawLine(
                    color = accentColor.copy(alpha = 0.50f),
                    start = Offset(pt.x, topPad),
                    end = Offset(pt.x, baselineY),
                    strokeWidth = 1.dp.toPx()
                )
                drawCircle(accentColor.copy(alpha = 0.28f), radius = 9.dp.toPx(), center = pt)
                drawCircle(accentColor, radius = 4.5.dp.toPx(), center = pt)
                drawCircle(Color.White, radius = 2.dp.toPx(), center = pt)
            }

            val maxLabels = min(n, 5)
            val indicesToShow = if (n <= maxLabels) {
                (0 until n).toList()
            } else {
                List(maxLabels) { step ->
                    ((step.toFloat() / (maxLabels - 1)) * (n - 1)).roundToInt()
                }.distinct()
            }
            indicesToShow.forEach { idx ->
                val measured = measurer.measure(points[idx].label, axisStyle)
                val cx = (xFor(idx) - measured.size.width / 2f)
                    .coerceIn(leftPad, (leftPad + plotW - measured.size.width).coerceAtLeast(leftPad))
                drawText(measured, topLeft = Offset(cx, baselineY + 6.dp.toPx()))
            }
        }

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
                if (previousPoints.any { it.durationMs > 0L }) {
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
    val isLight = colors == EarStatsLightColors
    val measurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val byHour = remember(buckets) { buckets.associateBy { it.hour } }
    val labelStyle = TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum")

    Canvas(
        modifier = modifier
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
    ) {
        val r = this.size.minDimension / 2f
        val outerR = r * 0.78f
        val innerR = r * 0.22f
        val dialBg = if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.045f)
        val gridLine = if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.09f)

        drawCircle(dialBg, radius = outerR, center = center)
        drawCircle(gridLine, radius = outerR, center = center, style = Stroke(0.75.dp.toPx()))
        drawCircle(gridLine, radius = lerp(innerR, outerR, 0.5f), center = center, style = Stroke(0.6.dp.toPx()))

        for (h in 0..23) {
            val bucket = byHour[h]
            val f = bucket?.fractionOfPeak?.coerceIn(0f, 1f) ?: 0f
            val isFocused = (selectedHour >= 0 && h == selectedHour) || (selectedHour < 0 && h == peakHour && f > 0f)
            val startAngle = -90f + h * 15f + 0.9f
            val sweepAngle = 13.2f
            val wedgeR = if (f > 0f) lerp(innerR + (outerR - innerR) * 0.16f, outerR, f) else innerR + (outerR - innerR) * 0.10f

            val wedgeColor = when {
                f <= 0f -> if (isLight) Color.Black.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.04f)
                isFocused -> accentColor
                else -> accentColor.copy(alpha = lerp(0.24f, 0.66f, f))
            }

            val path = Path().apply {
                val startRad = startAngle * PI / 180.0
                val endRad = (startAngle + sweepAngle) * PI / 180.0
                moveTo(center.x + cos(startRad).toFloat() * innerR, center.y + sin(startRad).toFloat() * innerR)
                arcTo(
                    rect = androidx.compose.ui.geometry.Rect(
                        center.x - wedgeR, center.y - wedgeR,
                        center.x + wedgeR, center.y + wedgeR
                    ),
                    startAngleDegrees = startAngle,
                    sweepAngleDegrees = sweepAngle,
                    forceMoveTo = false
                )
                lineTo(center.x + cos(endRad).toFloat() * innerR, center.y + sin(endRad).toFloat() * innerR)
                arcTo(
                    rect = androidx.compose.ui.geometry.Rect(
                        center.x - innerR, center.y - innerR,
                        center.x + innerR, center.y + innerR
                    ),
                    startAngleDegrees = startAngle + sweepAngle,
                    sweepAngleDegrees = -sweepAngle,
                    forceMoveTo = false
                )
                close()
            }
            drawPath(path = path, color = wedgeColor)
            if (isFocused && f > 0f) {
                drawArc(
                    color = Color.White.copy(alpha = if (isLight) 0.65f else 0.85f),
                    startAngle = startAngle,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = Offset(center.x - wedgeR, center.y - wedgeR),
                    size = Size(wedgeR * 2f, wedgeR * 2f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        drawCircle(if (isLight) colors.cardSurface else Color(0xFF0E0E13), radius = innerR, center = center)
        drawCircle(gridLine, radius = innerR, center = center, style = Stroke(0.75.dp.toPx()))

        listOf(0, 6, 12, 18).forEach { h ->
            val rad = (-90.0 + h * 15.0) * PI / 180.0
            val labelR = r * 0.90f
            val measured = measurer.measure("$h", labelStyle)
            val pt = Offset(
                center.x + cos(rad).toFloat() * labelR - measured.size.width / 2f,
                center.y + sin(rad).toFloat() * labelR - measured.size.height / 2f
            )
            drawText(measured, topLeft = pt)
        }
    }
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
    val isLight = colors == EarStatsLightColors
    val totalMs = remember(buckets) { buckets.sumOf { it.durationMs }.coerceAtLeast(1L) }
    val ordered = remember(buckets) {
        val map = buckets.associateBy { it.dayOfWeek }
        listOf(
            7 to "日", 1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六"
        ).map { (dow, short) ->
            short to (map[dow] ?: WeekdayBucket(dow, "周$short", 0L, 0f))
        }
    }
    var pickedDow by remember(selectionResetKey) { mutableIntStateOf(-1) }

    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            ordered.forEach { (short, bucket) ->
                val isSelected = pickedDow == bucket.dayOfWeek
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { pickedDow = if (isSelected) -1 else bucket.dayOfWeek }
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
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(ordered, pickedDow) {
                    detectTapGestures { pos ->
                        val idx = ((pos.x / size.width.coerceAtLeast(1)) * 7f).toInt().coerceIn(0, 6)
                        val dow = ordered[idx].second.dayOfWeek
                        pickedDow = if (pickedDow == dow) -1 else dow
                    }
                }
        ) {
            val step = size.width / 7f
            val cy = size.height / 2f
            val startX = step * 0.5f
            val endX = size.width - step * 0.5f
            drawLine(
                color = if (isLight) Color.Black.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.12f),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
            ordered.forEachIndexed { idx, (_, bucket) ->
                val cx = (idx + 0.5f) * step
                val f = bucket.fractionOfPeak.coerceIn(0f, 1f)
                val dotR = if (bucket.durationMs <= 0L) 2.5.dp.toPx() else lerp(4.dp.toPx(), 9.4.dp.toPx(), f)
                val isPeak = f >= 0.999f && bucket.durationMs > 0L
                val isSelected = pickedDow == bucket.dayOfWeek
                if (bucket.durationMs > 0L && (isPeak || isSelected || f > 0.45f)) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.46f), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = dotR * 2.2f
                        ),
                        radius = dotR * 2.2f,
                        center = Offset(cx, cy)
                    )
                }
                val fill = if (bucket.durationMs <= 0L) {
                    if (isLight) Color.Black.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.18f)
                } else {
                    accentColor.copy(alpha = lerp(0.45f, 1f, f))
                }
                drawCircle(color = fill, radius = dotR, center = Offset(cx, cy))
                if (isSelected) {
                    drawCircle(
                        color = colors.textPrimary,
                        radius = dotR + 3.dp.toPx(),
                        center = Offset(cx, cy),
                        style = Stroke(1.3.dp.toPx())
                    )
                }
            }
        }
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
    val animated by animateFloatAsState(
        targetValue = fraction.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "accent_bar"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(colors.barTrack)
    ) {
        if (animated > 0.005f) {
            Box(
                Modifier
                    .fillMaxWidth(animated)
                    .height(height)
                    .clip(CircleShape)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.72f), accentColor)
                        )
                    )
            )
        }
    }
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
