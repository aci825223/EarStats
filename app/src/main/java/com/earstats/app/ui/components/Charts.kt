package com.earstats.app.ui.components

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlin.math.*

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
    val selected = points.find { it.dateKey == chosen } ?: points.lastOrNull { it.mood != null } ?: points.lastOrNull()
    MatteCard(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("情绪日历曲线", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Caption(if (summary.avgScore7d > 0f) String.format(java.util.Locale.ROOT, "7日均分 %.1f / 5", summary.avgScore7d) else "暂无情绪记录")
        }
        Spacer(Modifier.height(10.dp))
        FlatSegmentedControl(listOf("近 7 天", "近 30 天"), modeIndex, { modeIndex = it })
        Spacer(Modifier.height(10.dp))
        InnerWellCard(Modifier.fillMaxWidth()) {
            if (modeIndex == 0) {
                MoodWeekPlot(points, selected?.dateKey) { chosen = it }
            } else {
                val shape = RoundedCornerShape(8.dp)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    points.chunked(6).forEach { week ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            week.forEach { point ->
                                val fill = point.mood?.let(::moodAccentColor)
                                Box(Modifier.weight(1f).height(38.dp).clip(shape).background(fill ?: c.barTrack)
                                    .then(if (point == selected) Modifier.border(2.dp, c.textPrimary, shape) else Modifier)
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
            selected?.let { day ->
                Tip(buildString {
                    append(if (modeIndex == 0) day.shortLabel else day.dateKey)
                    append(" · ${day.mood?.label ?: "暂无情绪记录"} · 佩戴 ${duration(day.wearMs)}")
                    if (modeIndex == 1) append(" · 听歌 ${duration(day.musicMs)}")
                    if (day.trackTitle.isNotBlank()) append(" · 伴随《${day.trackTitle}》")
                })
            }
        }
        if (modeIndex == 1) {
            val counts = summary.moodCounts30d.filterValues { it > 0 }
            if (counts.isNotEmpty()) Text(counts.entries.joinToString("   ") { "${it.key.label} ${it.value}天" },
                Modifier.padding(top = 8.dp), color = c.textSecondary, fontSize = 11.sp)
        }
    }
}

/** Both views use the same bin centres for marks, labels and touch targets. */
@Composable
internal fun MoodWeekPlot(points: List<DailyMoodPoint>, selected: String? = null, onSelect: ((String) -> Unit)? = null) {
    val c = LocalEarStatsColors.current
    val compact = onSelect == null
    val height = if (compact) 28.dp else 100.dp
    Row {
        Box(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val pad = (if (compact) 4.dp else 10.dp).toPx()
                fun y(score: Int) = pad + (5 - score.coerceIn(1, 5)) * (size.height - 2 * pad) / 4f
                if (!compact) for (level in listOf(1, 3, 5)) drawLine(c.borderHairline, Offset(0f, y(level)), Offset(size.width, y(level)), .75.dp.toPx())
                var previous: Offset? = null
                points.forEachIndexed { i, day ->
                    val mood = day.mood
                    if (mood == null || day.score == null) {
                        if (!compact) previous = null
                    } else {
                        val dot = Offset((i + .5f) * size.width / points.size, y(day.score))
                        previous?.let { drawLine(c.textSecondary.copy(alpha = .45f), it, dot, (if (compact) .75.dp else 1.5.dp).toPx()) }
                        drawCircle(moodAccentColor(mood), (if (compact) 3.dp else 4.dp).toPx(), dot)
                        if (day.dateKey == selected) drawCircle(c.textPrimary, 7.dp.toPx(), dot, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        previous = dot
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
private data class Sample(val label: String,val value: Double,val tip: String)

/** Shared plot transform: taps, ticks and marks all use the same bin centres. */
@Composable private fun Cartesian(samples: List<Sample>, kind: Plot, accent: Color, modifier: Modifier) {
    val c=LocalEarStatsColors.current; val measure=rememberTextMeasurer()
    var selected by remember(samples){ mutableIntStateOf(-1) }; val n=samples.size
    val peak=samples.maxOfOrNull { it.value } ?: 0.0
    val low=if(kind==Plot.Volume) minOf(50.0,samples.filter { it.value>0 }.minOfOrNull { it.value } ?: 50.0) else 0.0
    val high=maxOf(if(kind==Plot.Volume)90.0 else 1.0,peak)
    val ticks=if(kind==Plot.Volume) listOf(60.0,80.0) else listOf(0.0,high/2,high)
    val style=TextStyle(color=c.textSecondary,fontSize=9.sp,fontFeatureSettings="tnum")
    val tickLabels=ticks.map { measure.measure(if(kind==Plot.Volume) it.toInt().toString() else duration(it.toLong()),style) }
    val margin=(tickLabels.maxOfOrNull { it.size.width } ?: 0).toFloat()
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(156.dp).semantics { contentDescription=samples.getOrNull(selected)?.tip ?: "统计图，${n} 个数据点" }
            .pointerInput(samples,margin){ detectTapGestures { p -> val w=size.width-margin-8.dp.toPx(); if(n>0 && w>0 && p.x in 0f..w) selected=(p.x/w*n).toInt().coerceIn(0,n-1) } }) {
            val w=(size.width-margin-8.dp.toPx()).coerceAtLeast(1f); val top=8.dp.toPx(); val bottom=size.height-20.dp.toPx()
            fun y(v:Double)=bottom-((v-low)/(high-low)).coerceIn(0.0,1.0).toFloat()*(bottom-top)
            val step=w/n.coerceAtLeast(1); fun x(i:Int)=(i+.5f)*step
            ticks.forEachIndexed { i,t -> val yy=y(t); drawLine(c.borderHairline,Offset(0f,yy),Offset(w,yy),.75.dp.toPx()); val l=tickLabels[i];drawText(l,topLeft=Offset(w+6.dp.toPx(),yy-l.size.height/2f)) }
            val line=Path();var last:Offset?=null
            samples.forEachIndexed { i,s -> val p=Offset(x(i),y(s.value)); val bw=minOf(18.dp.toPx(),step*.58f)
                when(kind){
                    Plot.Bars -> if(s.value>0) drawRoundRect(if(selected==-1 || i==selected)accent else accent.copy(alpha=.45f),Offset(p.x-bw/2,p.y),Size(bw,bottom-p.y),CornerRadius(bw/2))
                    Plot.Area,Plot.Volume -> if(kind==Plot.Volume && s.value<=0) last=null else {
                        last?.let { drawLine(accent,it,p,2.dp.toPx(),StrokeCap.Round) };if(i==0)line.moveTo(p.x,p.y) else line.lineTo(p.x,p.y);last=p
                        drawCircle(accent,if(i==selected)4.dp.toPx() else 2.dp.toPx(),p)
                    }
                }
            }
            if(kind==Plot.Area && n>0){line.lineTo(x(n-1),bottom);line.lineTo(x(0),bottom);line.close();drawPath(line,accent.copy(alpha=.09f))}
            // Decimate axis labels, not samples, when a daily series would collide.
            val labels=samples.map { measure.measure(it.label,style) };val stride=ceil(((labels.maxOfOrNull { it.size.width } ?: 0)+2.dp.toPx())/step).toInt().coerceAtLeast(1)
            labels.forEachIndexed { i,l -> if(i%stride==0) drawText(l,topLeft=Offset((x(i)-l.size.width/2f).coerceIn(0f,(w-l.size.width).coerceAtLeast(0f)),bottom+3.dp.toPx())) }
        }
        samples.getOrNull(selected)?.let { Tip(it.tip) }; if(n==0) Caption("暂无记录")
    }
}
private fun BarChartPoint.sample()=Sample(label,durationMs.toDouble(),"$fullLabel · ${duration(durationMs)} · $sessionCount 次")
@Composable fun MonthlyBarChart(points: List<BarChartPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){ points.map { it.sample() } },Plot.Bars,accentColor,modifier)
@Composable fun TrendCurveChart(points: List<BarChartPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){ points.map { it.sample() } },Plot.Area,accentColor,modifier)
@Composable fun VolumeTrendLineChart(points: List<VolumeTrendPoint>, accentColor: Color, modifier: Modifier = Modifier) = Cartesian(remember(points){points.map { Sample(it.label,it.avgDb.toDouble(),if(it.durationMs>0 && it.avgDb>0) "${it.label} · ${it.avgDb} dB(A)" else "${it.label} · 暂无音量记录") }},Plot.Volume,accentColor,modifier)

@Composable fun MiniSparkBars(values: List<Float>, accentColor: Color, modifier: Modifier = Modifier) {
    val track=LocalEarStatsColors.current.barTrack
    Canvas(modifier.fillMaxWidth().height(32.dp)) {
        // Aggregate long histories into pixel-sized bins rather than subpixel bars.
        val count=min(values.size,(size.width/4.dp.toPx()).toInt().coerceAtLeast(1)); val step=size.width/count.coerceAtLeast(1)
        repeat(count){ i -> val a=i*values.size/count; val b=(i+1)*values.size/count;val v=values.subList(a,b).average().toFloat().coerceIn(0f,1f);val h=maxOf(1.dp.toPx(),size.height*v);drawRoundRect(if(v==0f)track else accentColor,Offset((i+.18f)*step,size.height-h),Size(step*.64f,h),CornerRadius(step*.32f)) }
    }
}
@Composable fun DotProgressStrip(filled: Int, total: Int, accentColor: Color, modifier: Modifier = Modifier) {
    val track=LocalEarStatsColors.current.barTrack
    Canvas(modifier.fillMaxWidth().height(10.dp).semantics { contentDescription="$filled / $total" }) {
        val count=minOf(total,(size.width/5.dp.toPx()).toInt()).coerceAtLeast(0); val step=size.width/count.coerceAtLeast(1)
        repeat(count){drawCircle(if(it<count*filled.toFloat()/total)accentColor else track,minOf(3.dp.toPx(),step*.34f,size.height/2),Offset(step*(it+.5f),center.y))}
    }
}

@Composable fun ListeningHeatmap(years: List<Int>, cells: List<HeatmapCell>, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current; val data=remember(cells){ cells.associateBy { it.year to it.month } }; var chosen by remember(years){ mutableStateOf<Pair<Int,Int>?>(null) }
    Column(modifier,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)){ Spacer(Modifier.width(34.dp));(1..12).forEach { Box(Modifier.weight(1f),contentAlignment=Alignment.Center){Caption("$it")} } }
        years.forEach { year -> Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            Box(Modifier.width(34.dp)){Caption("$year")}; (1..12).forEach { month -> val key=year to month;val cell=data[key]; val level=ceil((cell?.intensity ?: 0f).coerceIn(0f,1f)*4).toInt(); val shape=RoundedCornerShape(3.dp)
                Spacer(Modifier.weight(1f).aspectRatio(1f).clip(shape).background(c.barTrack).background(accentColor.copy(alpha=level/4f)).then(if(chosen==key)Modifier.border(1.dp,c.textPrimary,shape) else Modifier).clickable { chosen=key }.semantics { contentDescription="$year 年 $month 月 ${duration(cell?.durationMs ?: 0L)}" })
            }
        } }; chosen?.let { Tip("${it.first} 年 ${it.second} 月 · ${duration(data[it]?.durationMs ?: 0L)}") }
    }
}

@Composable fun HourlyRadialClockChart(buckets: List<HourlyBucket>, peakHour: Int, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current;val measurer=rememberTextMeasurer();var picked by remember(buckets){mutableIntStateOf(-1)}
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally){ Canvas(Modifier.fillMaxWidth().height(172.dp).pointerInput(buckets){ detectTapGestures { val p=it-Offset(size.width/2f,size.height/2f);picked=((atan2(p.x,-p.y)*12/PI).roundToInt()+24)%24 } }) {
        val r=size.minDimension*.47f;drawCircle(c.innerSurface,r*.54f);drawCircle(c.borderHairline,r*.54f,style=androidx.compose.ui.graphics.drawscope.Stroke(.75.dp.toPx()))
        fun at(h:Int,length:Float):Offset { val a=h*PI/12;return center+Offset(sin(a).toFloat()*length,-cos(a).toFloat()*length) }
        for(h in 0..23){ val f=buckets.find { it.hour==h }?.fractionOfPeak?.coerceIn(0f,1f) ?: 0f;val a=at(h,r*.64f);drawLine(c.barTrack,a,at(h,r),3.dp.toPx(),StrokeCap.Round);if(f>0)drawLine(if(h==peakHour || h==picked)accentColor else accentColor.copy(alpha=.55f),a,at(h,r*(.64f+.36f*f)),3.dp.toPx(),StrokeCap.Round) }
        for(h in listOf(0,6,12,18)){val l=measurer.measure("$h",TextStyle(color=c.textSecondary,fontSize=10.sp,fontFeatureSettings="tnum"));drawText(l,topLeft=at(h,r*.38f)-Offset(l.size.width/2f,l.size.height/2f))}
    };if(picked>=0) Tip("$picked:00 · ${duration(buckets.find { it.hour==picked }?.durationMs ?: 0L)}") }
}
@Composable fun WeekdayDistributionStrip(buckets: List<WeekdayBucket>, accentColor: Color, modifier: Modifier = Modifier) {
    val c=LocalEarStatsColors.current; var picked by remember(buckets){mutableIntStateOf(-1)}
    Column(modifier){ Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){ for(day in 1..7){ val b=buckets.find { it.dayOfWeek==day }; val f=b?.fractionOfPeak?.coerceIn(0f,1f) ?: 0f
        Column(Modifier.weight(1f).clip(RoundedCornerShape(5.dp)).clickable { picked=day },horizontalAlignment=Alignment.CenterHorizontally){
            Box(Modifier.width(9.dp).height(48.dp).background(c.barTrack,CircleShape),contentAlignment=Alignment.BottomCenter){Spacer(Modifier.fillMaxWidth().fillMaxHeight(f).background(accentColor,CircleShape))}; Caption(b?.label ?: "周${"一二三四五六日"[day-1]}") }
    } };buckets.find { it.dayOfWeek==picked }?.let { Tip("${it.label} · ${duration(it.durationMs)}") } }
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
    var selectedHour by remember(slots) { mutableIntStateOf(defaultHour) }
    val measurer = rememberTextMeasurer()

    Column(modifier) {
        val activeSlot = slots.getOrNull(selectedHour)
        val headerText = if (activeSlot != null && activeSlot.wearMinutes > 0.01f) {
            val wMin = kotlin.math.max(1, activeSlot.wearMinutes.roundToInt())
            val mMin = activeSlot.musicMinutes.roundToInt()
            val dev = activeSlot.devices.firstOrNull()?.let { " · $it" }.orEmpty()
            "%02d:00–%02d:00  佩戴 ${wMin}m · 听歌 ${mMin}m$dev".format(activeSlot.hour, (activeSlot.hour + 1) % 24)
        } else if (defaultHour < 0) {
            "今日暂无时段记录 · 连接耳机后按小时自动绘制"
        } else {
            "%02d:00–%02d:00  无佩戴记录 · 轻点任意小时柱查看".format(selectedHour.coerceIn(0, 23), (selectedHour.coerceIn(0, 23) + 1) % 24)
        }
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
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .pointerInput(slots) {
                    detectTapGestures { offset ->
                        val rightAxisW = 30.dp.toPx()
                        val chartW = (size.width - rightAxisW).coerceAtLeast(1f)
                        val idx = ((offset.x / chartW) * 24f).toInt().coerceIn(0, 23)
                        selectedHour = idx
                    }
                }
        ) {
            val rightAxisW = 30.dp.toPx()
            val chartW = (size.width - rightAxisW).coerceAtLeast(1f)
            val topPad = 6.dp.toPx()
            val bottomPad = 6.dp.toPx()
            val chartH = (size.height - topPad - bottomPad).coerceAtLeast(1f)
            val slotW = chartW / 24f
            val barW = (slotW * 0.54f).coerceIn(3.dp.toPx(), 10.dp.toPx())
            val corner = CornerRadius(barW / 2f, barW / 2f)

            // Reference horizontal guides (60m, 30m, 0m)
            listOf(1f to "60m", 0.5f to "30m", 0f to "0m").forEach { (ratio, label) ->
                val y = topPad + chartH * (1f - ratio)
                drawLine(c.borderHairline.copy(alpha = 0.55f), Offset(0f, y), Offset(chartW, y), strokeWidth = 0.75.dp.toPx())
                val text = measurer.measure(label, TextStyle(color = c.textTertiary, fontSize = 9.sp, fontFeatureSettings = "tnum"))
                drawText(text, topLeft = Offset(chartW + 5.dp.toPx(), y - text.size.height / 2f))
            }

            // 6-hour subtle vertical dividers
            listOf(6, 12, 18).forEach { mark ->
                val x = mark * slotW
                drawLine(c.borderHairline.copy(alpha = 0.35f), Offset(x, topPad), Offset(x, topPad + chartH), strokeWidth = 0.75.dp.toPx())
            }

            // 24 hourly rounded columns
            slots.forEach { slot ->
                val cx = (slot.hour + 0.5f) * slotW
                val left = cx - barW / 2f
                val isSelected = slot.hour == selectedHour

                if (isSelected) {
                    drawRoundRect(
                        color = musicColor.copy(alpha = 0.12f),
                        topLeft = Offset(slot.hour * slotW + 1.dp.toPx(), topPad - 2.dp.toPx()),
                        size = Size((slotW - 2.dp.toPx()).coerceAtLeast(2f), chartH + 4.dp.toPx()),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                    )
                }

                // Faint background slot capsule
                drawRoundRect(
                    color = c.barTrack.copy(alpha = 0.48f),
                    topLeft = Offset(left, topPad),
                    size = Size(barW, chartH),
                    cornerRadius = corner
                )

                // Wear bar (ensuring even short 1-min sessions are clearly visible!)
                if (slot.wearMinutes > 0.01f) {
                    val hPx = ((slot.wearMinutes / 60f) * chartH).coerceAtLeast(6.dp.toPx()).coerceAtMost(chartH)
                    drawRoundRect(
                        color = if (isSelected) wearColor else wearColor.copy(alpha = 0.82f),
                        topLeft = Offset(left, topPad + chartH - hPx),
                        size = Size(barW, hPx),
                        cornerRadius = corner
                    )
                }

                // Music bar overlay from bottom
                if (slot.musicMinutes > 0.01f) {
                    val mPx = ((slot.musicMinutes / 60f) * chartH).coerceAtLeast(5.dp.toPx()).coerceAtMost(chartH)
                    drawRoundRect(
                        color = musicColor,
                        topLeft = Offset(left, topPad + chartH - mPx),
                        size = Size(barW, mPx),
                        cornerRadius = corner
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.fillMaxWidth().padding(end = 30.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { Caption(it) }
        }
    }
}
