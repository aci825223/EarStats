package com.earstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlin.math.*

private val moodModeLabels = listOf("近 7 天", "近 30 天")
private val moodGridLevels = intArrayOf(1, 3, 5)
private val calendarMonths = (1..12).toList()
private val clockAxisHours = intArrayOf(0, 6, 12, 18)
private val timelineGuides: List<Pair<Float, String>> = listOf(1f to "60m", 0.5f to "30m", 0f to "0m")
private val timelineDividerHours = intArrayOf(6, 12, 18)
private val timelineAxisLabels = listOf("00:00", "06:00", "12:00", "18:00", "24:00")
private const val weekdayShortNames = "一二三四五六日"

private fun duration(ms: Long)="${ms/3600000} h ${ms/60000%60} min"
@Composable private fun Caption(value: String) = Text(value,color=LocalEarStatsColors.current.textSecondary,fontSize=10.sp,maxLines=1)
@Composable private fun Tip(value: String) {
    val c=LocalEarStatsColors.current
    Text(value,Modifier.padding(top=6.dp).background(c.innerSurface,CircleShape).border(.75.dp,c.borderHairline,CircleShape).padding(horizontal=12.dp,vertical=5.dp),color=c.textPrimary,fontSize=12.sp)
}
@Composable
fun MoodCalendarCurveCard(summary: MoodSummary, modifier: Modifier = Modifier) {
    val c = LocalEarStatsColors.current
    var modeIndex by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val points = if (modeIndex == 0) summary.weekPoints else summary.monthPoints
    var chosen by androidx.compose.runtime.saveable.rememberSaveable(modeIndex) { mutableStateOf<String?>(null) }
    val selected = remember(points, chosen) {
        points.find { it.dateKey == chosen } ?: points.lastOrNull { it.mood != null } ?: points.lastOrNull()
    }
    val monthWeeks = remember(points, modeIndex) { if (modeIndex == 1) points.chunked(6) else emptyList() }
    val tipText = remember(selected, modeIndex) {
        selected?.let { day ->
            buildString {
                append(if (modeIndex == 0) day.shortLabel else day.dateKey)
                append(" · ${day.mood?.label ?: "暂无情绪记录"} · 佩戴 ${duration(day.wearMs)}")
                if (modeIndex == 1) append(" · 听歌 ${duration(day.musicMs)}")
                if (day.trackTitle.isNotBlank()) append(" · 伴随《${day.trackTitle}》")
            }
        }
    }
    val monthCountText = remember(summary.moodCounts30d, modeIndex) {
        if (modeIndex == 1) {
            val counts = summary.moodCounts30d.filterValues { it > 0 }
            if (counts.isNotEmpty()) counts.entries.joinToString("   ") { "${it.key.label} ${it.value}天" } else null
        } else null
    }
    val dayShape = remember { RoundedCornerShape(8.dp) }
    MatteCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("情绪日历曲线", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Caption(if (summary.avgScore7d > 0f) String.format(java.util.Locale.ROOT, "7日均分 %.1f / 5", summary.avgScore7d) else "暂无情绪记录")
        }
        Spacer(Modifier.height(10.dp))
        FlatSegmentedControl(moodModeLabels, modeIndex, { modeIndex = it })
        Spacer(Modifier.height(10.dp))
        InnerWellCard(Modifier.fillMaxWidth()) {
            if (modeIndex == 0) {
                MoodWeekPlot(points, selected?.dateKey) { chosen = it }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    monthWeeks.forEach { week ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            week.forEach { point ->
                                val fill = point.mood?.let(::moodAccentColor)
                                Box(Modifier.weight(1f).height(38.dp).clip(dayShape).background(fill ?: c.barTrack)
                                    .then(if (point == selected) Modifier.border(2.dp, c.textPrimary, dayShape) else Modifier)
                                    .clickable { chosen = point.dateKey }.semantics { contentDescription = "${point.dateKey} · ${point.mood?.label ?: "无记录"}" },
                                    contentAlignment = Alignment.Center) {
                                    Text(point.dateKey.substringAfterLast('-').trimStart('0'), color = if (fill != null) Color.Black else c.textSecondary, fontSize = 12.sp)
                                }
                            }
                            repeat(6 - week.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            tipText?.let { Tip(it) }
        }
        monthCountText?.let { Text(it, Modifier.padding(top = 8.dp), color = c.textSecondary, fontSize = 11.sp) }
    }
}

/** Both views use the same bin centres for marks, labels and touch targets. */
@Composable
internal fun MoodWeekPlot(points: List<DailyMoodPoint>, selected: String? = null, onSelect: ((String) -> Unit)? = null) {
    val c = LocalEarStatsColors.current
    val compact = onSelect == null
    val height = if (compact) 28.dp else 100.dp
    val hairline = c.borderHairline
    val connectorColor = c.textSecondary.copy(alpha = .45f)
    val selectedRingColor = c.textPrimary
    Row {
        Box(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val pad = (if (compact) 4.dp else 10.dp).toPx()
                val plotH = size.height - 2 * pad
                if (!compact) {
                    for (level in moodGridLevels) {
                        val y = pad + (5 - level) * plotH / 4f
                        drawLine(hairline, Offset(0f, y), Offset(size.width, y), .75.dp.toPx())
                    }
                }
                val count = points.size
                if (count > 0) {
                    val step = size.width / count
                    val baseDotR = (if (compact) 3.dp else 4.dp).toPx()
                    val lineW = (if (compact) .75.dp else 1.5.dp).toPx()
                    val selectedRingR = 7.dp.toPx()
                    val selectedRingStroke = Stroke(1.dp.toPx())
                    var previous: Offset? = null
                    for (i in 0 until count) {
                        val day = points[i]
                        val mood = day.mood
                        val score = day.score
                        if (mood == null || score == null) {
                            if (!compact) previous = null
                        } else {
                            val dot = Offset((i + .5f) * step, pad + (5 - score.coerceIn(1, 5)) * plotH / 4f)
                            previous?.let { drawLine(connectorColor, it, dot, lineW) }
                            drawCircle(moodAccentColor(mood), baseDotR, dot)
                            if (day.dateKey == selected) drawCircle(selectedRingColor, selectedRingR, dot, style = selectedRingStroke)
                            previous = dot
                        }
                    }
                }
            }
            Row {
                points.forEach { day ->
                    Column(Modifier.weight(1f).then(if (onSelect != null) Modifier.clickable { onSelect(day.dateKey) } else Modifier), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(height)); Caption(day.shortLabel)
                    }
                }
            }
        }
        if (!compact) Column(Modifier.height(height).padding(start = 5.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Caption("雀跃"); Caption("平稳"); Caption("告急")
        }
    }
}

private enum class Plot { Bars, Volume, Area }
private data class Sample(val label: String, val value: Double, val tip: String)
private class CartesianStats(val low: Double, val high: Double, val ticks: List<Double>)

/** Shared plot transform: taps, ticks and marks all use the same bin centres. */
@Composable private fun Cartesian(samples: List<Sample>, kind: Plot, accent: Color, modifier: Modifier) {
    val c = LocalEarStatsColors.current
    val measure = rememberTextMeasurer()
    val selectedState = remember(samples) { mutableIntStateOf(-1) }
    val selected = selectedState.intValue
    val n = samples.size
    // Spring-bloom choreography: a fresh Animatable(0f) is created for every new series signature so a
    // period switch never flashes the fully-drawn shape, then it springs 0f -> 1f. The value is only
    // read inside onDrawBehind, keeping the bloom at zero recompositions per frame.
    val bloom = remember(samples, kind) { Animatable(0f) }
    LaunchedEffect(bloom) {
        bloom.animateTo(1f, spring(dampingRatio = 0.82f, stiffness = 260f))
    }
    val stats = remember(samples, kind) {
        val peak = samples.maxOfOrNull { it.value } ?: 0.0
        val low = if (kind == Plot.Volume) minOf(50.0, samples.filter { it.value > 0 }.minOfOrNull { it.value } ?: 50.0) else 0.0
        val high = maxOf(if (kind == Plot.Volume) 90.0 else 1.0, peak)
        val ticks = if (kind == Plot.Volume) listOf(60.0, 80.0) else listOf(0.0, high / 2, high)
        CartesianStats(low, high, ticks)
    }
    val style = remember(c.textSecondary) {
        TextStyle(color = c.textSecondary, fontSize = 9.sp, fontFeatureSettings = "tnum")
    }
    val tickLabels = remember(stats.ticks, style, measure, kind) {
        stats.ticks.map { measure.measure(if (kind == Plot.Volume) it.toInt().toString() else duration(it.toLong()), style) }
    }
    val margin = remember(tickLabels) { (tickLabels.maxOfOrNull { it.size.width } ?: 0).toFloat() }
    Column(modifier) {
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(156.dp)
                .semantics { contentDescription = samples.getOrNull(selected)?.tip ?: "统计图，${n} 个数据点" }
                .pointerInput(samples, margin) {
                    detectTapGestures { p ->
                        val w = size.width - margin - 8.dp.toPx()
                        if (n > 0 && w > 0 && p.x in 0f..w) selectedState.intValue = (p.x / w * n).toInt().coerceIn(0, n - 1)
                    }
                }
                .drawWithCache {
                    val borderColor = c.borderHairline
                    val w = (size.width - margin - 8.dp.toPx()).coerceAtLeast(1f)
                    val top = 8.dp.toPx()
                    val bottom = size.height - 20.dp.toPx()
                    val plotH = bottom - top
                    val range = stats.high - stats.low
                    val step = w / n.coerceAtLeast(1)
                    val hairlineStroke = .75.dp.toPx()
                    val barMaxW = minOf(18.dp.toPx(), step * .58f)
                    val barRadius = CornerRadius(barMaxW / 2)
                    val dotR = 2.dp.toPx()
                    val selectedDotR = 4.dp.toPx()
                    val lineStroke = 2.dp.toPx()
                    val accentDim = accent.copy(alpha = .45f)
                    val accentFill = accent.copy(alpha = .09f)
                    val accentCrown = accent.copy(alpha = .16f)

                    val xs = FloatArray(n)
                    val ys = FloatArray(n)
                    val grownY = FloatArray(n)
                    val wave = FloatArray(n)
                    for (i in 0 until n) {
                        xs[i] = (i + .5f) * step
                        val norm = if (range > 0.0) ((samples[i].value - stats.low) / range).coerceIn(0.0, 1.0).toFloat() else 0f
                        ys[i] = bottom - norm * plotH
                    }
                    val tickPlacements: List<Pair<Float, Pair<TextLayoutResult, Offset>>> = stats.ticks.mapIndexed { i, t ->
                        val norm = if (range > 0.0) ((t - stats.low) / range).coerceIn(0.0, 1.0).toFloat() else 0f
                        val yy = bottom - norm * plotH
                        val l = tickLabels[i]
                        yy to (l to Offset(w + 6.dp.toPx(), yy - l.size.height / 2f))
                    }
                    val bloomPath = Path()
                    val waveDenom = (n - 1).coerceAtLeast(1).toFloat()
                    val barWaveSpan = .40f
                    val lineWaveSpan = .30f

                    // Decimate axis labels, not samples, when a daily series would collide.
                    val labelLayouts = samples.map { measure.measure(it.label, style) }
                    val stride = ceil(((labelLayouts.maxOfOrNull { it.size.width } ?: 0) + 2.dp.toPx()) / step).toInt().coerceAtLeast(1)
                    val placedLabels = ArrayList<Pair<TextLayoutResult, Offset>>()
                    labelLayouts.forEachIndexed { i, l ->
                        if (i % stride == 0) {
                            placedLabels += l to Offset(
                                (xs[i] - l.size.width / 2f).coerceIn(0f, (w - l.size.width).coerceAtLeast(0f)),
                                bottom + 3.dp.toPx()
                            )
                        }
                    }

                    onDrawBehind {
                        val sel = selectedState.intValue
                        tickPlacements.forEach { (yy, label) ->
                            drawLine(borderColor, Offset(0f, yy), Offset(w, yy), hairlineStroke)
                            drawText(label.first, topLeft = label.second)
                        }
                        // Draw-phase read of the spring clock: 0 recompositions per frame.
                        val b = bloom.value
                        val over = (b - 1f).coerceAtLeast(0f)
                        when (kind) {
                            Plot.Bars -> {
                                val invSpan = 1f / (1f - barWaveSpan)
                                for (i in 0 until n) {
                                    if (samples[i].value <= 0) continue
                                    // Gentle left-to-right wave delay per bar.
                                    val delay = barWaveSpan * i / waveDenom
                                    val local = ((b - delay) * invSpan).coerceIn(0f, 1f) + over
                                    if (local <= 0.001f) continue
                                    val px = xs[i]
                                    val h = ((bottom - ys[i]) * local).coerceAtMost(bottom)
                                    if (h <= 0f) continue
                                    val halfW = barMaxW / 2f
                                    val r = min(barRadius.x, h / 2f)
                                    if (local < 0.998f) {
                                        // Soft water-spring crown that trails the rising bar and fades on settle.
                                        drawRoundRect(
                                            color = accentCrown,
                                            topLeft = Offset(px - halfW - 1.5f, bottom - h - 2f),
                                            size = Size(barMaxW + 3f, h + 2f),
                                            cornerRadius = CornerRadius(r + 1.5f, r + 1.5f)
                                        )
                                    }
                                    drawRoundRect(
                                        color = if (sel == -1 || i == sel) accent else accentDim,
                                        topLeft = Offset(px - halfW, bottom - h),
                                        size = Size(barMaxW, h),
                                        cornerRadius = CornerRadius(r, r)
                                    )
                                }
                            }
                            Plot.Area, Plot.Volume -> {
                                val invSpan = 1f / (1f - lineWaveSpan)
                                var grownCount = 0
                                for (i in 0 until n) {
                                    val delay = lineWaveSpan * i / waveDenom
                                    val local = ((b - delay) * invSpan).coerceIn(0f, 1f) + over
                                    wave[i] = local
                                    grownY[i] = bottom - (bottom - ys[i]) * local
                                    if (local > 0.02f) grownCount = i + 1
                                }
                                val revealRight = w * (0.08f + 0.92f * b.coerceIn(0f, 1f))
                                clipRect(left = 0f, top = 0f, right = revealRight, bottom = size.height) {
                                    // Area welling up from the baseline as the wave unfurls.
                                    if (kind == Plot.Area && grownCount > 0) {
                                        bloomPath.reset()
                                        bloomPath.moveTo(xs[0], bottom)
                                        for (i in 0 until grownCount) bloomPath.lineTo(xs[i], grownY[i])
                                        bloomPath.lineTo(xs[grownCount - 1], bottom)
                                        bloomPath.close()
                                        drawPath(bloomPath, accentFill)
                                    }
                                    var lastIdx = -1
                                    for (i in 0 until n) {
                                        val local = wave[i]
                                        if (kind == Plot.Volume && samples[i].value <= 0) {
                                            lastIdx = -1
                                            continue
                                        }
                                        if (local <= 0.02f) {
                                            lastIdx = -1
                                            continue
                                        }
                                        val px = xs[i]
                                        val py = grownY[i]
                                        if (lastIdx >= 0) drawLine(accent, Offset(xs[lastIdx], grownY[lastIdx]), Offset(px, py), lineStroke, StrokeCap.Round)
                                        lastIdx = i
                                        val dotCenter = Offset(px, py)
                                        val baseR = if (i == sel) selectedDotR else dotR
                                        if (local < 0.998f) {
                                            // Soft bloom halo around points that are still springing in.
                                            drawCircle(accentCrown, baseR * (2.4f + 1.6f * (1f - local)), dotCenter)
                                        }
                                        drawCircle(accent, baseR * local.coerceIn(0f, 1.08f), dotCenter)
                                    }
                                }
                            }
                        }
                        placedLabels.forEach { (l, topLeft) -> drawText(l, topLeft = topLeft) }
                    }
                }
        )
        samples.getOrNull(selected)?.let { Tip(it.tip) }; if(n==0) Caption("暂无记录")
    }
}
private fun BarChartPoint.sample()=Sample(label,durationMs.toDouble(),"$fullLabel · ${duration(durationMs)} · $sessionCount 次")
@Composable fun MonthlyBarChart(points: List<BarChartPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){ points.map { it.sample() } },Plot.Bars,accentColor,modifier)
@Composable fun TrendCurveChart(points: List<BarChartPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){ points.map { it.sample() } },Plot.Area,accentColor,modifier)
@Composable fun VolumeTrendLineChart(points: List<VolumeTrendPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){points.map { Sample(it.label,it.avgDb.toDouble(),if(it.durationMs>0 && it.avgDb>0) "${it.label} · ${it.avgDb} dB(A)" else "${it.label} · 暂无音量记录") }},Plot.Volume,accentColor,modifier)

@Composable fun MiniSparkBars(values: List<Float>, accentColor: Color, modifier: Modifier = Modifier) {
    val track=LocalEarStatsColors.current.barTrack
    Spacer(
        modifier.fillMaxWidth().height(32.dp).drawWithCache {
            // Aggregate long histories into pixel-sized bins rather than subpixel bars.
            val count=min(values.size,(size.width/4.dp.toPx()).toInt().coerceAtLeast(1))
            val bins=FloatArray(count)
            for(i in 0 until count){
                val a=i*values.size/count; val b=(i+1)*values.size/count
                var sum=0f
                for(j in a until b) sum+=values[j]
                bins[i]=if(b>a) (sum/(b-a)).coerceIn(0f,1f) else 0f
            }
            val step=size.width/count.coerceAtLeast(1)
            val minH=1.dp.toPx(); val h=size.height
            val barRadius=CornerRadius(step*.32f); val barW=step*.64f
            onDrawBehind {
                for(i in 0 until count){
                    val v=bins[i]; val barH=maxOf(minH,h*v)
                    drawRoundRect(if(v==0f)track else accentColor,Offset((i+.18f)*step,h-barH),Size(barW,barH),barRadius)
                }
            }
        }
    )
}
@Composable fun DotProgressStrip(filled: Int, total: Int, accentColor: Color, modifier: Modifier = Modifier) {
    val track=LocalEarStatsColors.current.barTrack
    Spacer(
        modifier.fillMaxWidth().height(10.dp).semantics { contentDescription="$filled / $total" }.drawWithCache {
            val count=minOf(total,(size.width/5.dp.toPx()).toInt()).coerceAtLeast(0); val step=size.width/count.coerceAtLeast(1)
            val r=minOf(3.dp.toPx(),step*.34f,size.height/2); val cy=size.height/2f
            val threshold=if(total!=0) count*filled.toFloat()/total else 0f
            onDrawBehind {
                repeat(count){drawCircle(if(it<threshold)accentColor else track,r,Offset(step*(it+.5f),cy))}
            }
        }
    )
}

private class HeatCell(val year: Int, val month: Int, val level: Int, val durationMs: Long)

@Composable fun ListeningHeatmap(years: List<Int>, cells: List<HeatmapCell>, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current
    val data=remember(cells){ cells.associateBy { it.year to it.month } }
    var chosen by remember(years){ mutableStateOf<Pair<Int,Int>?>(null) }
    val shape=remember{ RoundedCornerShape(3.dp) }
    val rows=remember(years,data){
        years.map { year -> calendarMonths.map { month ->
            val cell=data[year to month]
            HeatCell(year,month,ceil((cell?.intensity ?: 0f).coerceIn(0f,1f)*4).toInt(),cell?.durationMs ?: 0L)
        } }
    }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){ Spacer(Modifier.width(34.dp));calendarMonths.forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Caption("$it")} } }
        years.forEachIndexed { rowIdx, year -> Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            Box(Modifier.width(34.dp)){Caption("$year")}; rows[rowIdx].forEach { cell -> val key=cell.year to cell.month
                Spacer(Modifier.weight(1f).aspectRatio(1f).clip(shape).background(c.barTrack).background(accentColor.copy(alpha=cell.level/4f)).then(if(chosen==key)Modifier.border(1.dp,c.textPrimary,shape) else Modifier).clickable { chosen=key }.semantics { contentDescription="${cell.year} 年 ${cell.month} 月 ${duration(cell.durationMs)}" })
            }
        } }; chosen?.let { Tip("${it.first} 年 ${it.second} 月 · ${duration(data[it]?.durationMs ?: 0L)}") }
    }
}

@Composable fun HourlyRadialClockChart(buckets: List<HourlyBucket>, peakHour: Int, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current
    val measurer=rememberTextMeasurer()
    val pickedState=remember(buckets){mutableIntStateOf(-1)}
    val picked=pickedState.intValue
    val fractions=remember(buckets){ val byHour=buckets.associateBy { it.hour }; FloatArray(24){ h -> byHour[h]?.fractionOfPeak?.coerceIn(0f,1f) ?: 0f } }
    val durations=remember(buckets){ val byHour=buckets.associateBy { it.hour }; LongArray(24){ h -> byHour[h]?.durationMs ?: 0L } }
    val dimAccent=remember(accentColor){ accentColor.copy(alpha=.55f) }
    val labelStyle=remember(c.textSecondary){ TextStyle(color=c.textSecondary,fontSize=10.sp,fontFeatureSettings="tnum") }
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally){
        Spacer(
            Modifier.fillMaxWidth().height(172.dp)
                .pointerInput(buckets){ detectTapGestures { val p=it-Offset(size.width/2f,size.height/2f);pickedState.intValue=((atan2(p.x,-p.y)*12/PI).roundToInt()+24)%24 } }
                .drawWithCache {
                    val r=size.minDimension*.47f; val innerR=r*.54f; val centerOffset=Offset(size.width/2f,size.height/2f)
                    val innerFill=c.innerSurface; val border=c.borderHairline; val track=c.barTrack
                    val borderStroke=Stroke(.75.dp.toPx()); val tickW=3.dp.toPx(); val startR=r*.64f
                    val startPoints=Array(24){ h -> val a=h*PI/12; centerOffset+Offset(sin(a).toFloat()*startR,-cos(a).toFloat()*startR) }
                    val trackEnds=Array(24){ h -> val a=h*PI/12; centerOffset+Offset(sin(a).toFloat()*r,-cos(a).toFloat()*r) }
                    val dirX=FloatArray(24){ h -> sin(h*PI/12).toFloat() }
                    val dirY=FloatArray(24){ h -> (-cos(h*PI/12)).toFloat() }
                    val axisLabels=clockAxisHours.map { h ->
                        val l=measurer.measure("$h",labelStyle)
                        val a=h*PI/12
                        l to (centerOffset+Offset(sin(a).toFloat()*(r*.38f),-cos(a).toFloat()*(r*.38f))-Offset(l.size.width/2f,l.size.height/2f))
                    }
                    onDrawBehind {
                        val sel=pickedState.intValue
                        drawCircle(innerFill,innerR,centerOffset);drawCircle(border,innerR,centerOffset,style=borderStroke)
                        for(h in 0..23){
                            val f=fractions[h]
                            drawLine(track,startPoints[h],trackEnds[h],tickW,StrokeCap.Round)
                            if(f>0f){
                                val len=r*(.64f+.36f*f)
                                val end=centerOffset+Offset(dirX[h]*len,dirY[h]*len)
                                drawLine(if(h==peakHour || h==sel)accentColor else dimAccent,startPoints[h],end,tickW,StrokeCap.Round)
                            }
                        }
                        axisLabels.forEach { (l,topLeft) -> drawText(l,topLeft=topLeft) }
                    }
                }
        )
        if(picked>=0) Tip("$picked:00 · ${duration(durations[picked])}")
    }
}
@Composable fun WeekdayDistributionStrip(buckets: List<WeekdayBucket>, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current
    val pickedState=remember(buckets){mutableIntStateOf(-1)}
    val picked=pickedState.intValue
    val byDay=remember(buckets){ buckets.associateBy { it.dayOfWeek } }
    val cellShape=remember{ RoundedCornerShape(5.dp) }
    val barShape=remember{ CircleShape }
    Column(modifier){ Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){ for(day in 1..7){ val b=byDay[day]; val f=b?.fractionOfPeak?.coerceIn(0f,1f) ?: 0f
        Column(Modifier.weight(1f).clip(cellShape).clickable { pickedState.intValue=day },horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.width(9.dp).height(48.dp).background(c.barTrack,barShape),contentAlignment=Alignment.BottomCenter){Spacer(Modifier.fillMaxWidth().fillMaxHeight(f).background(accentColor,barShape))}; Caption(b?.label ?: "周${weekdayShortNames[day-1]}") }
    } };byDay[picked]?.let { Tip("${it.label} · ${duration(it.durationMs)}") } }
}
private data class HourlyTimelineSlot(
    val hour: Int,
    val wearMinutes: Float,
    val musicMinutes: Float,
    val devices: List<String>
)

@Composable
fun TodayTimelineBar(
    segments: List<TimelineSegment>,
    wearColor: Color,
    musicColor: Color,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val slots = remember(segments) {
        val wearMins = FloatArray(24)
        val musicMins = FloatArray(24)
        val deviceSets = Array(24) { linkedSetOf<String>() }
        segments.forEach { seg ->
            val startH = (seg.startHourFraction.coerceIn(0f, 1f) * 24f)
            val endH = (seg.endHourFraction.coerceIn(0f, 1f) * 24f)
            if (endH <= startH) return@forEach
            val firstHour = startH.toInt().coerceIn(0, 23)
            val lastHour = kotlin.math.ceil(endH.toDouble()).toInt().minus(1).coerceIn(firstHour, 23)
            for (h in firstHour..lastHour) {
                val overlap = (kotlin.math.min(endH, h + 1f) - kotlin.math.max(startH, h.toFloat())).coerceAtLeast(0f)
                val mins = overlap * 60f
                if (mins > 0f) {
                    if (seg.isMusic) musicMins[h] = (musicMins[h] + mins).coerceAtMost(60f)
                    else wearMins[h] = (wearMins[h] + mins).coerceAtMost(60f)
                    if (seg.deviceName.isNotBlank()) deviceSets[h].add(seg.deviceName)
                }
            }
        }
        List(24) { h ->
            val w = kotlin.math.max(wearMins[h], musicMins[h])
            HourlyTimelineSlot(h, w, musicMins[h], deviceSets[h].toList())
        }
    }
    val defaultHour = remember(slots) { slots.indexOfLast { it.wearMinutes > 0.01f } }
    val selectedState = remember(slots) { mutableIntStateOf(defaultHour) }
    val selectedHour = selectedState.intValue
    val measurer = rememberTextMeasurer()
    val guideStyle = remember(c.textTertiary) {
        TextStyle(color = c.textTertiary, fontSize = 9.sp, fontFeatureSettings = "tnum")
    }
    val activeSlot = slots.getOrNull(selectedHour)
    val headerText = remember(activeSlot, defaultHour, selectedHour) {
        if (activeSlot != null && activeSlot.wearMinutes > 0.01f) {
            val wMin = kotlin.math.max(1, activeSlot.wearMinutes.roundToInt())
            val mMin = activeSlot.musicMinutes.roundToInt()
            val dev = activeSlot.devices.firstOrNull()?.let { " · $it" }.orEmpty()
            "%02d:00–%02d:00  佩戴 ${wMin}m · 听歌 ${mMin}m$dev".format(activeSlot.hour, (activeSlot.hour + 1) % 24)
        } else if (defaultHour < 0) {
            "今日暂无时段记录 · 连接耳机后按小时自动绘制"
        } else {
            "%02d:00–%02d:00  无佩戴记录 · 轻点任意小时柱查看".format(selectedHour.coerceIn(0, 23), (selectedHour.coerceIn(0, 23) + 1) % 24)
        }
    }

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.barTrack.copy(alpha = 0.45f))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                headerText,
                color = if (activeSlot != null && activeSlot.wearMinutes > 0.01f) c.textPrimary else c.textSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
        Spacer(Modifier.height(10.dp))
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .pointerInput(slots) {
                    detectTapGestures { offset ->
                        val rightAxisW = 30.dp.toPx()
                        val chartW = (size.width - rightAxisW).coerceAtLeast(1f)
                        selectedState.intValue = ((offset.x / chartW) * 24f).toInt().coerceIn(0, 23)
                    }
                }
                .drawWithCache {
                    val rightAxisW = 30.dp.toPx()
                    val chartW = (size.width - rightAxisW).coerceAtLeast(1f)
                    val topPad = 6.dp.toPx()
                    val bottomPad = 6.dp.toPx()
                    val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
                    val slotW = chartW / 24f
                    val barW = (slotW * 0.54f).coerceIn(3.dp.toPx(), 10.dp.toPx())
                    val corner = CornerRadius(barW / 2f, barW / 2f)
                    val guideColor = c.borderHairline.copy(alpha = 0.55f)
                    val dividerColor = c.borderHairline.copy(alpha = 0.35f)
                    val guideStroke = 0.75.dp.toPx()
                    val slotBg = c.barTrack.copy(alpha = 0.48f)
                    val selectionBg = musicColor.copy(alpha = 0.12f)
                    val wearDim = wearColor.copy(alpha = 0.82f)
                    val selectionInset = 1.dp.toPx()
                    val selectionGrow = 2.dp.toPx()
                    val selectionCorner = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    val minWearPx = 6.dp.toPx()
                    val minMusicPx = 5.dp.toPx()

                    val guideLines = timelineGuides.map { (ratio, label) ->
                        val y = topPad + chartH * (1f - ratio)
                        val text = measurer.measure(label, guideStyle)
                        Triple(y, text, Offset(chartW + 5.dp.toPx(), y - text.size.height / 2f))
                    }
                    val dividerXs = FloatArray(timelineDividerHours.size) { idx -> timelineDividerHours[idx] * slotW }
                    val wearHeights = FloatArray(24) { h ->
                        val wMin = slots[h].wearMinutes
                        if (wMin > 0.01f) ((wMin / 60f) * chartH).coerceAtLeast(minWearPx).coerceAtMost(chartH) else 0f
                    }
                    val musicHeights = FloatArray(24) { h ->
                        val mMin = slots[h].musicMinutes
                        if (mMin > 0.01f) ((mMin / 60f) * chartH).coerceAtLeast(minMusicPx).coerceAtMost(chartH) else 0f
                    }

                    onDrawBehind {
                        val selHour = selectedState.intValue
                        guideLines.forEach { (y, text, labelTopLeft) ->
                            drawLine(guideColor, Offset(0f, y), Offset(chartW, y), strokeWidth = guideStroke)
                            drawText(text, topLeft = labelTopLeft)
                        }
                        for (x in dividerXs) {
                            drawLine(dividerColor, Offset(x, topPad), Offset(x, topPad + chartH), strokeWidth = guideStroke)
                        }
                        for (h in 0 until 24) {
                            val cx = (h + 0.5f) * slotW
                            val left = cx - barW / 2f
                            val isSelected = h == selHour
                            if (isSelected) {
                                drawRoundRect(
                                    color = selectionBg,
                                    topLeft = Offset(h * slotW + selectionInset, topPad - selectionGrow),
                                    size = Size((slotW - 2 * selectionInset).coerceAtLeast(2f), chartH + 2 * selectionGrow),
                                    cornerRadius = selectionCorner
                                )
                            }
                            drawRoundRect(
                                color = slotBg,
                                topLeft = Offset(left, topPad),
                                size = Size(barW, chartH),
                                cornerRadius = corner
                            )
                            val wh = wearHeights[h]
                            if (wh > 0f) {
                                drawRoundRect(
                                    color = if (isSelected) wearColor else wearDim,
                                    topLeft = Offset(left, topPad + chartH - wh),
                                    size = Size(barW, wh),
                                    cornerRadius = corner
                                )
                            }
                            val mh = musicHeights[h]
                            if (mh > 0f) {
                                drawRoundRect(
                                    color = musicColor,
                                    topLeft = Offset(left, topPad + chartH - mh),
                                    size = Size(barW, mh),
                                    cornerRadius = corner
                                )
                            }
                        }
                    }
                }
        )
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().padding(end = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            timelineAxisLabels.forEach { Caption(it) }
        }
    }
}
