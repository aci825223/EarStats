package com.earstats.app.data

import com.earstats.app.tracking.MusicAppClassifier
import java.time.*
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** Calendar buckets use local civil time; ranges are half-open. Durations and dB averages are time weighted. */
class StatsAggregator(devices:List<HeadphoneDevice>, private val wear:List<WearSession>, private val music:List<MusicSession>, private val now:Long=System.currentTimeMillis(),private val zone:ZoneId=ZoneId.systemDefault(), private val tracks: List<TrackPlay> = emptyList()) {
    private fun qualifying(a:Long,b:Long) = tracks.filter { it.durationMs >= 5000 && it.startTime < b && it.endTime > a }
    private fun trackRanks(plays:List<TrackPlay>) = plays.groupBy { it.title.lowercase() to it.artist.lowercase() }.values.map { group ->
        val last = group.maxBy { it.endTime }
        TopTrackStat(last.title,last.artist,last.album,last.packageName,MusicAppClassifier.label(last.packageName),group.size,group.sumOf { it.durationMs },last.endTime)
    }.sortedByDescending { it.totalDurationMs }
    private fun artistRanks(plays:List<TrackPlay>) = plays.filter { it.artist.isNotBlank() }.groupBy { it.artist.lowercase() }.values.map { group ->
        TopArtistStat(group.first().artist,group.distinctBy { it.title.lowercase() }.size,group.size,group.sumOf { it.durationMs })
    }.sortedByDescending { it.totalDurationMs }
    private val byId=devices.associateBy { it.deviceId }; private fun time(t:Long)=Instant.ofEpochMilli(t).atZone(zone)
    private fun ms(d:LocalDate)=d.atStartOfDay(zone).toInstant().toEpochMilli(); private val today=time(now).toLocalDate()
    private data class Slice(val id:Long,val dev:String,val a:Long,val b:Long,val db:Float) { val n get()=b-a }
    private fun rows(m:MetricMode)=if(m==MetricMode.WEAR) wear.map { Slice(it.id,it.deviceId,it.startTime,it.endTime,it.estimatedDb) } else music.map { Slice(it.id,it.deviceId,it.startTime,it.endTime,it.estimatedDb) }
    private fun List<Slice>.clip(a:Long,b:Long)=mapNotNull { val lo=maxOf(a,it.a);val hi=minOf(b,it.b,now);if(lo<hi) it.copy(a=lo,b=hi) else null }
    private fun split(list:List<Slice>):List<Slice> = buildList { for(s in list) { var a=s.a;while(a<s.b) { val b=minOf(s.b,time(a).truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli().coerceAtLeast(a+1));add(s.copy(a=a,b=b));a=b } } }
    private fun List<Slice>.total()=sumOf { it.n }; private fun List<Slice>.level():Float {val valid=filter { it.db>0 };return (valid.sumOf { it.db.toDouble()*it.n }/valid.total().coerceAtLeast(1)).toFloat()}
    private fun List<Slice>.days()=groupBy { time(it.a).toLocalDate() }.mapValues { it.value.total() }
    private fun ratio(a:Long,b:Long)=if(b<=0) 0f else a.toFloat()/b
    private fun streak(days:Set<LocalDate>):Pair<Int,String> { var len=0;var best=0;var label="";var prev:LocalDate?=null;for(d in days.sorted()){ len=if(prev?.plusDays(1)==d) len+1 else 1;if(len>best){ best=len;label="${d.minusDays(len-1L)} – $d" };prev=d };return best to label }
    private fun label(t:Long)=time(t).toLocalDateTime().truncatedTo(ChronoUnit.MINUTES).toString().replace('T',' ')
    private fun items(list:List<WearSession>,a:Long,b:Long):List<TodaySessionItem> { val linked=music.groupBy { it.wearSessionId };return list.filter { it.startTime<b && it.endTime>a }.sortedByDescending { it.startTime }.map { w -> val d=byId[w.deviceId];val lo=maxOf(a,w.startTime);val hi=minOf(b,w.endTime);val tracks=linked[w.id].orEmpty().filter { it.startTime<hi && it.endTime>lo }; TodaySessionItem(w.id,w.deviceId,d?.displayName ?: w.deviceId,d?.iconKey ?: DeviceIconKey.BUDS_CASE,lo,hi,hi-lo,tracks.sumOf { minOf(hi,it.endTime)-maxOf(lo,it.startTime) },w.estimatedDb,tracks.firstOrNull()?.let { MusicAppClassifier.label(it.packageName) }) } }
    fun todaySummary(activeState:ActiveConnectionState=ActiveConnectionState(false)):TodaySummary {
        val a=ms(today);val b=ms(today.plusDays(1));val w=rows(MetricMode.WEAR);val m=rows(MetricMode.MUSIC);val dw=w.clip(a,b);val dm=m.clip(a,b)
        fun avg(s:List<Slice>):Long { val days=split(s.clip(0,now)).days();return days.values.sum()/days.size.coerceAtLeast(1) }
        // Fractions of a local day (0..1), wear base layer followed by music overlay.
        fun segments(s:List<Slice>,music:Boolean)=s.map { TimelineSegment(ratio(it.a-a,b-a),ratio(it.b-a,b-a),music,byId[it.dev]?.displayName ?: it.dev,it.n) }
        return TodaySummary(activeState,dw.total(),dm.total(),avg(w),avg(m),segments(dw,false)+segments(dm,true),items(wear,a,minOf(b,now)),qualifying(a,b).sortedByDescending { it.startTime })
    }
    internal fun moodSummary(active: ActiveConnectionState, entries: List<MoodEntry>): MoodSummary {
        val start = ms(today)
        val w = rows(MetricMode.WEAR).clip(start, now)
        val m = rows(MetricMode.MUSIC).clip(start, now)
        return MoodAnalyzer.buildSummary(active, w.total(), m.total(), w.level().takeIf { it > 0f } ?: m.level(),
            tracks, wear, music, entries, now, zone)
    }
    fun personalRecords(metricMode:MetricMode=MetricMode.WEAR):PersonalRecords {
        val r=rows(metricMode).clip(0,now);val days=split(r).days();val day=days.maxByOrNull { it.value };val month=days.entries.groupBy { YearMonth.from(it.key) }.mapValues { e->e.value.sumOf { it.value } }.maxByOrNull { it.value };val s=r.maxByOrNull { it.n };val run=streak(days.keys);val dev=r.groupBy { it.dev }.mapValues { it.value.total() }.maxByOrNull { it.value }
        return PersonalRecords(day?.value ?: 0,day?.key?.toString().orEmpty(),s?.n ?: 0,s?.let { "${label(it.a)} – ${label(it.b)}" }.orEmpty(),run.first,run.second,month?.value ?: 0,month?.key?.toString().orEmpty(),byId[dev?.key],dev?.value ?: 0)
    }
    private fun point(label:String,full:String,s:List<Slice>)=BarChartPoint(label,full,s.total(),s.level(),s.distinctBy { it.id }.size)
    fun periodStats(period:StatsPeriod,metricMode:MetricMode,periodOffset:Int=0):PeriodStats {
        val all=split(rows(metricMode).clip(0,now));val allDays=all.days(); val offset=periodOffset.toLong()
        val start=when(period){StatsPeriod.WEEK->today.minusDays(today.dayOfWeek.value-1L).plusWeeks(offset);StatsPeriod.MONTH->today.withDayOfMonth(1).plusMonths(offset);StatsPeriod.YEAR->today.withDayOfYear(1).plusYears(offset);StatsPeriod.ALL->allDays.keys.minOrNull() ?: today}
        fun shift(n:Long)=when(period){StatsPeriod.WEEK->start.plusWeeks(n);StatsPeriod.MONTH->start.plusMonths(n);StatsPeriod.YEAR->start.plusYears(n);StatsPeriod.ALL->today.plusDays(1)}
        val end=shift(1);val r=all.clip(ms(start),ms(end));val n=r.total();val diff=if(period==StatsPeriod.ALL) null else n-all.clip(ms(shift(-1)),ms(start)).total();val days=r.days();val dates=generateSequence(start){it.plusDays(1)}.takeWhile { it<end }.toList();val daily=dates.map { days[it] ?: 0L };val peak=daily.maxOrNull() ?: 0
        fun key(d:LocalDate)=when(period){StatsPeriod.YEAR->YearMonth.from(d).toString();StatsPeriod.ALL->d.year.toString();else->d.toString()}
        val grouped=r.groupBy { key(time(it.a).toLocalDate()) };val bars=dates.distinctBy(::key).map { d->val k=key(d);point(when(period){StatsPeriod.ALL->k;StatsPeriod.YEAR->"${d.monthValue}月";else->"${d.dayOfMonth}日"},k,grouped[k].orEmpty()) }
        val ranks=r.groupBy { it.dev }.mapNotNull { (id,s)->byId[id]?.let { DeviceUsageRank(it,s.total(),100*ratio(s.total(),n)) } }.sortedByDescending { it.durationMs };val valid=r.filter { it.db>0 }.total();val safe=r.filter { it.db>0 && it.db<85 }.total()
        val months=allDays.entries.groupBy { YearMonth.from(it.key) }.mapValues { e->e.value.sumOf { it.value } };val years=allDays.keys.map { it.year }.distinct().sorted();val high=months.values.maxOrNull() ?: 0;val cells=years.flatMap { y->(1..12).map { m->val t=months[YearMonth.of(y,m)] ?: 0L;HeatmapCell(y,m,t,ratio(t,high)) } }
        val h=r.groupBy { time(it.a).hour }.mapValues { it.value.total() };val hp=h.maxByOrNull { it.value };val hours=(0..23).map { val t=h[it] ?: 0L;HourlyBucket(it,t,ratio(t,hp?.value ?: 0)) };val wd=days.entries.groupBy { it.key.dayOfWeek.value }.mapValues { e->e.value.sumOf { it.value } };val wp=wd.values.maxOrNull() ?: 0;val weekdays=(1..7).map { val t=wd[it] ?: 0L;WeekdayBucket(it,"周${"一二三四五六日"[it-1]}",t,ratio(t,wp)) }
        val periodTracks=qualifying(ms(start),ms(end))
         return PeriodStats(period,"$start – ${end.minusDays(1)}",metricMode,n,diff,diff?.let { "较上期 ${if(it>=0) "+" else "−"}${kotlin.math.abs(it)/60000}min" }.orEmpty(),bars,n/days.size.coerceAtLeast(1),days.size,dates.size,daily.map { ratio(it,peak) },ranks,r.level(),bars.map { VolumeTrendPoint(it.label,it.avgDb,it.durationMs) },safe,valid,100*ratio(safe,valid),years,cells,allDays.size,streak(allDays.keys).first,hours,hp?.key ?: 0,hp?.let { "${it.key}:00–${it.key+1}:00" }.orEmpty(),(100*ratio(hp?.value ?: 0,n)).roundToInt(),weekdays,weekdays.maxByOrNull { it.durationMs }?.takeIf { it.durationMs>0 }?.label.orEmpty(),trackRanks(periodTracks).take(10),artistRanks(periodTracks).take(8),periodTracks.size)
    }
    fun deviceDetailStats(deviceId:String):DeviceDetailStats? {
        val d=byId[deviceId] ?: return null;val all=rows(MetricMode.WEAR).clip(0,now);val m=rows(MetricMode.MUSIC).clip(0,now);val w=all.filter { it.dev==deviceId };val n=w.total();val mn=m.filter { it.dev==deviceId }.total();val parts=split(w).groupBy { time(it.a).toLocalDate() }; val first=parts.keys.minOrNull();val last=parts.keys.maxOrNull();val trend=(29 downTo 0).map { val date=today.minusDays(it.toLong());point("${date.monthValue}/${date.dayOfMonth}",date.toString(),parts[date].orEmpty()) }
        val deviceTracks=tracks.filter { it.deviceId==deviceId && it.durationMs>=5000 }.sortedByDescending { it.startTime }
         return DeviceDetailStats(d,n,mn,100*ratio(n,all.total()),100*ratio(mn,m.total()),if(first==null) "" else "$first – $last",parts.size,w.size,n/w.size.coerceAtLeast(1),w.maxOfOrNull { it.n } ?: 0,w.level(),first?.toString().orEmpty(),parts[first].orEmpty().total(),last?.toString().orEmpty(),parts[last].orEmpty().total(),trend,items(wear.filter { it.deviceId==deviceId },0,now).take(30),trackRanks(deviceTracks).firstOrNull(),deviceTracks.take(20))
    }
}
