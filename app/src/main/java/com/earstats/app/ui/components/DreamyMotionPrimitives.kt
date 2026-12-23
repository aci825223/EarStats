package com.earstats.app.ui.components

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.data.TimelineSegment
import com.earstats.app.ui.theme.EarStatsFonts
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

// Keep the complete number and its units on one line, even for lifetime totals.
private fun Modifier.fitNumber() = layout { measurable, constraints ->
    val child = measurable.measure(Constraints())
    val scale = minOf(
        1f,
        constraints.maxWidth.toFloat() / child.width.coerceAtLeast(1),
        constraints.maxHeight.toFloat() / child.height.coerceAtLeast(1)
    )
    layout(
        constraints.constrainWidth((child.width * scale).roundToInt()),
        constraints.constrainHeight((child.height * scale).roundToInt())
    ) {
        if (scale == 1f) child.place(0, 0)
        else child.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}

@Composable
fun RollingNumericString(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    val digitStyle = style.copy(fontFeatureSettings = "tnum", color = color)
    // Some fallback typefaces ignore tnum. Reserve their widest digit as well.
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val width = remember(measurer, digitStyle, density) {
        val px = ('0'..'9').maxOf { measurer.measure(it.toString(), digitStyle).size.width }
        with(density) { px.toDp() }
    }
    Row(modifier.clearAndSetSemantics { contentDescription = text }.fitNumber()) {
        text.forEachIndexed { index, char ->
            key(text.lastIndex - index) {
                if (!char.isDigit()) {
                    BasicText(char.toString(), style = digitStyle, maxLines = 1)
                } else {
                    AnimatedContent(
                        targetState = char,
                        modifier = Modifier.width(width).clipToBounds(),
                        contentAlignment = Alignment.Center,
                        transitionSpec = {
                            val enter = slideInVertically(tween(420, easing = LinearOutSlowInEasing)) { it * 2 / 3 } +
                                fadeIn(tween(260)) + scaleIn(spring(.68f, 240f), initialScale = .92f)
                            val exit = slideOutVertically(tween(295)) { -it * 2 / 3 } + fadeOut(tween(190))
                            (enter togetherWith exit).using(null)
                        },
                        label = "digit"
                    ) { digit ->
                        BasicText(digit.toString(), style = digitStyle, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun RollingDurationText(
    durationMs: Long,
    numberSize: TextUnit,
    unitSize: TextUnit,
    color: Color,
    mutedUnitColor: Color,
    numberFontFamily: FontFamily? = null,
    numberWeight: FontWeight = FontWeight.ExtraLight,
    unitWeight: FontWeight = FontWeight.Light,
    modifier: Modifier = Modifier
) {
    val minutes = durationMs.coerceAtLeast(0L) / 60_000
    val hours = (minutes / 60).toString()
    val remainder = (minutes % 60).toString()
    val font = numberFontFamily ?: EarStatsFonts.OutfitDisplay
    val numbers = TextStyle(fontSize = numberSize, fontFamily = font, fontWeight = numberWeight)
    val units = TextStyle(fontSize = unitSize, fontFamily = font, fontWeight = unitWeight, color = mutedUnitColor)
    Row(modifier.clearAndSetSemantics { contentDescription = "${hours}小时${remainder}分钟" }.fitNumber()) {
        RollingNumericString(hours, numbers, color, Modifier.alignByBaseline())
        BasicText(" h ", Modifier.alignByBaseline(), style = units)
        RollingNumericString(remainder, numbers, color, Modifier.alignByBaseline())
        BasicText(" min", Modifier.alignByBaseline(), style = units)
    }
}

@Composable
fun RollingClockText(
    startMs: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier
) {
    fun elapsedMs() = if (startMs > 0) (System.currentTimeMillis() - startMs).coerceAtLeast(0L) else 0L
    val seconds by key(startMs) {
        produceState(elapsedMs() / 1000) {
            while (startMs > 0) {
                val elapsed = elapsedMs()
                value = elapsed / 1000
                delay(1000 - elapsed % 1000)
            }
        }
    }
    val text = String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
    RollingNumericString(text, style, color, modifier)
}

private const val Steps = 48
private data class Edge(val time: Float, val music: Boolean, val delta: Int)

/**
 * Both the segments and the cut-off use StatsAggregator's fraction of the local day (0..1).
 * Integrate the union of overlapping sessions, giving music precedence over passive wear.
 * A fixed full-scale reference keeps a wear-only day visibly quieter than a music day.
 */
fun sampleListeningCurve24h(segments: List<TimelineSegment>, currentHourFraction: Float): List<Float> {
    val now = if (currentHourFraction.isNaN()) 0f else currentHourFraction.coerceIn(0f, 1f)
    val edges = buildList {
        for (segment in segments) {
            val start = segment.startHourFraction.coerceIn(0f, now)
            val end = segment.endHourFraction.coerceIn(0f, now)
            if (end > start) {
                add(Edge(start * Steps, segment.isMusic, 1))
                add(Edge(end * Steps, segment.isMusic, -1))
            }
        }
    }.sortedBy { it.time }
    val raw = FloatArray(Steps + 1)
    var wear = 0
    var music = 0
    var previous = 0f
    val last = (now * Steps).toInt()
    for ((time, isMusic, delta) in edges) {
        if (music > 0 || wear > 0) {
            val weight = if (music > 0) 1f else .45f
            // Centre bins on half-hours, folding the unfinished tail into the latest visible bin.
            for (i in (previous + .5f).toInt().coerceAtMost(last)..(time + .5f).toInt().coerceAtMost(last)) {
                val left = maxOf(previous, i - .5f)
                val right = if (i == last) time else minOf(time, i + .5f)
                raw[i] += (right - left) * weight
            }
        }
        if (isMusic) music += delta else wear += delta
        previous = time
    }
    raw[0] /= if (last == 0) maxOf(.5f, now * Steps) else .5f
    if (last == Steps) raw[last] *= 2
    else if (last > 0) raw[last] /= maxOf(1f, now * Steps - last + .5f)
    // A compact Gaussian kernel with a hard support mask never bleeds into idle bins.
    return List(raw.size) { i ->
        val v = raw[i]
        if (v == 0f) 0f else {
            val before = if (i == 0) v else raw[i - 1]
            val after = if (i == last) v else raw[i + 1]
            ((before + 4 * v + after) / 6).coerceIn(0f, 1f)
        }
    }
}

private fun dayProgress(): Float {
    val now = ZonedDateTime.now()
    val date = now.toLocalDate()
    val start = date.atStartOfDay(now.zone).toEpochSecond()
    val end = date.plusDays(1).atStartOfDay(now.zone).toEpochSecond()
    return (now.toEpochSecond() - start).toFloat() / (end - start)
}

@Composable
fun TodayListeningCurve(
    segments: List<TimelineSegment>,
    themeStyle: AppThemeStyle,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val paper = themeStyle == AppThemeStyle.PAPER
    val night = themeStyle == AppThemeStyle.NOCTURNE
    val now by produceState(dayProgress(), segments) {
        while (true) {
            value = dayProgress()
            delay(60_000L - System.currentTimeMillis() % 60_000L)
        }
    }
    val points = remember(segments, now) { sampleListeningCurve24h(segments, now) }
    val reveal = remember(themeStyle) { Animatable(0f) }
    LaunchedEffect(reveal) { reveal.animateTo(1f, tween(1350, easing = CubicBezierEasing(.22f, .08f, .22f, 1f))) }
    val pulse = if (night) rememberInfiniteTransition(label = "curve glow").animateFloat(
        .42f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Reverse), label = "pearl"
    ) else null
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(
        color = c.textTertiary, fontSize = if (paper) 10.5.sp else 11.sp,
        fontFamily = if (paper) EarStatsFonts.DmMono else EarStatsFonts.OutfitDisplay
    )
    val plotHeight = when {
        night -> 88.dp
        paper -> 78.dp
        else -> 74.dp
    }
    val density = LocalDensity.current
    val dots = remember(density) {
        PathEffect.dashPathEffect(with(density) { floatArrayOf(.6.dp.toPx(), 6.dp.toPx()) })
    }
    Canvas(
        modifier.fillMaxWidth().height(plotHeight + 20.dp).drawWithCache {
            val base = plotHeight.toPx() - 6.dp.toPx()
            val inset = if (night) 22.dp.toPx() else 0f
            val span = (size.width - 2 * inset).coerceAtLeast(0f)
            val step = span / Steps
            val last = (now * Steps).toInt()
            val endX = inset + span * now
            fun y(i: Int) = base - points[i] * (base - 8.dp.toPx())
            // Monotone Hermite tangents avoid overshoot at peaks and level off exactly at zero.
            fun tangent(i: Int): Float {
                if (i == 0 || i == last) return 0f
                val a = y(i) - y(i - 1)
                val b = y(i + 1) - y(i)
                return if (a * b > 0f) 2 * a * b / (a + b) else 0f
            }
            val line = Path().apply {
                moveTo(inset, y(0))
                for (i in 1..last) {
                    val x = inset + i * step
                    cubicTo(
                        x - 2 * step / 3, y(i - 1) + tangent(i - 1) / 3,
                        x - step / 3, y(i) - tangent(i) / 3,
                        x, y(i)
                    )
                }
                lineTo(endX, y(last))
            }
            val measure = PathMeasure().apply { setPath(line, false) }
            val visible = Path()
            val area = Path().apply {
                addPath(line)
                lineTo(endX, base)
                lineTo(inset, base)
                close()
            }
            val ink = c.textPrimary
            val start = if (paper) ink else c.wearAccent
            val end = if (paper) ink else c.musicAccent
            val brush = Brush.horizontalGradient(listOf(start, end), inset, maxOf(endX, inset + 1f))
            val fill = Brush.verticalGradient(listOf(start.copy(alpha = .22f), end.copy(alpha = 0f)), 0f, base)
            val width = when {
                paper -> 1.6.dp
                night -> 1.75.dp
                else -> 2.4.dp
            }.toPx()
            val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val glow = Stroke(width * 4f, cap = StrokeCap.Round)
            val labels = (0..24 step 6).map { h ->
                val label = measurer.measure(h.toString(), labelStyle)
                val offset = Offset(inset + (span - label.size.width) * h / 24f, base + 7.dp.toPx())
                label to offset
            }
            onDrawWithContent {
                drawContent()
                labels.forEach { (label, position) -> drawText(label, topLeft = position) }
                val distance = measure.length * reveal.value
                if (distance <= 0f) return@onDrawWithContent
                val tip = measure.getPosition(distance)
                val path = if (reveal.value >= 1f) line else {
                    visible.reset()
                    measure.getSegment(0f, distance, visible)
                    visible
                }
                clipRect(right = tip.x, bottom = base - width * .55f) {
                    if (paper) drawPath(area, ink, alpha = .05f) else drawPath(area, fill)
                    if (night) drawPath(path, brush, alpha = .12f, style = glow)
                    drawPath(path, brush, style = stroke)
                }
                when {
                    paper -> drawCircle(ink, 4.dp.toPx(), tip)
                    night -> {
                        val strength = pulse?.value ?: 1f
                        drawCircle(end, 16.dp.toPx(), tip, alpha = .11f * strength)
                        drawCircle(start, 10.dp.toPx(), tip, alpha = .26f * strength)
                        drawCircle(start, 6.dp.toPx(), tip, alpha = .70f * strength)
                        drawCircle(Color.White, 4.dp.toPx(), tip)
                    }
                    else -> {
                        drawCircle(end, 12.dp.toPx(), tip, alpha = .15f)
                        drawCircle(end, 6.dp.toPx(), tip)
                        drawCircle(Color.White, 3.6.dp.toPx(), tip)
                    }
                }
            }
        }
    ) {
        val base = plotHeight.toPx() - 6.dp.toPx()
        val inset = if (night) 22.dp.toPx() else 0f
        val endX = inset + (size.width - 2 * inset).coerceAtLeast(0f) * now
        drawLine(
            c.textPrimary.copy(alpha = if (paper) .30f else .20f), Offset(endX, base), Offset(size.width, base),
            1.3.dp.toPx(), cap = StrokeCap.Round, pathEffect = dots
        )
    }
}
