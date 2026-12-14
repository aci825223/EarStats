package com.earstats.app.data

import android.content.*
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.*
import com.earstats.app.tracking.MusicAppClassifier
import java.time.*

/** Synchronous database API: invoke queries and mutations on Dispatchers.IO. */
class EarStatsRepository private constructor(private val context:Context) {
    companion object {
        @Volatile private var instance:EarStatsRepository?=null
        fun getInstance(context:Context):EarStatsRepository=instance ?: synchronized(this){instance ?: EarStatsRepository(context.applicationContext).also { instance=it }}
        /** Only launcher aliases are toggled: disabling the actual UI activity would also break Settings entry. */
        fun setLauncherIconHidden(context:Context,hidden:Boolean):Boolean {
            val pm=context.packageManager; val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
            val aliases=pm.queryIntentActivities(intent,PackageManager.GET_DISABLED_COMPONENTS).map { it.activityInfo }.filter { it.targetActivity!=null };for(a in aliases) pm.setComponentEnabledSetting(ComponentName(context,a.name),if(hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);return aliases.isNotEmpty()
        }
    }
    val prefs=EarStatsPrefs(context);private val db=EarStatsDatabaseHelper(context)
    private val ticks=MutableStateFlow(0L);val changeTick:StateFlow<Long> = ticks.asStateFlow()
    private val live=MutableStateFlow(ActiveConnectionState(false));val activeState:StateFlow<ActiveConnectionState> = live.asStateFlow()
    private var activePlay:TrackPlay?=null
    private var wear:WearSession?=null;private var music:MusicSession?=null;private var lastSave=0L
    init { if(prefs.settings().demoModeEnabled) DemoDataSeeder.seedIfNeeded(db); subtitle() }
    private fun subtitle(){ val now=System.currentTimeMillis();val zone=ZoneId.systemDefault();val start=Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();val demo=prefs.settings().demoModeEnabled
        fun duration(table:String)=db.readableDatabase.rawQuery("SELECT COALESCE(SUM(MIN(end_time,?+0)-MAX(start_time,?+0)),0) FROM $table WHERE end_time>? AND start_time<? AND (?='1' OR is_demo=0)",arrayOf("$now","$start","$start","$now",if(demo) "1" else "0")).use { it.moveToFirst();it.getLong(0) }
        fun fmt(ms:Long)="${ms/3600000}h ${ms/60000%60}min"
        fun tail(a:Long,b:Long)=(minOf(now,b)-maxOf(start,lastSave,a)).coerceAtLeast(0)
        val w=duration("wear_sessions")+(wear?.let { tail(it.startTime,it.endTime) } ?: 0L)
        val m=duration("music_sessions")+(music?.let { tail(it.startTime,it.endTime) } ?: 0L)
        prefs.todaySummarySubtitle="今日佩戴 ${fmt(w)} · 听歌 ${fmt(m)}" }
    private fun changed(){ subtitle();ticks.value++ }
    @Synchronized fun devices()=db.devices(prefs.settings().demoModeEnabled)
    @Synchronized fun analytics():StatsAggregator { val demo=prefs.settings().demoModeEnabled;val w=wear;val m=music;return StatsAggregator(devices(),db.wearSessions(demo).filterNot { it.id==w?.id }+listOfNotNull(w),db.musicSessions(demo).filterNot { it.id==m?.id }+listOfNotNull(m),tracks=db.trackPlays(demo).filterNot { it.id==activePlay?.id }+listOfNotNull(activePlay)) }
    @Synchronized fun moodSummary(): MoodSummary = analytics().moodSummary(activeState.value, db.moodEntries())

    private fun moodTrack(at: Long): Pair<String, String> {
        live.value.currentTrack?.takeIf { it.isPlaying }?.let { return it.title to it.artist }
        val demoFilter = if (prefs.settings().demoModeEnabled) "" else " AND is_demo=0"
        return db.readableDatabase.rawQuery("SELECT title,artist FROM track_plays WHERE start_time<=?$demoFilter ORDER BY start_time DESC,id DESC LIMIT 1", arrayOf(at.toString())).use {
            if (it.moveToFirst()) it.getString(0) to it.getString(1) else "" to ""
        }
    }

    @Synchronized fun setManualMood(mood: MoodType, note: String = "") {
        val now = System.currentTimeMillis()
        val day = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val (title, artist) = moodTrack(now)
        db.upsertDailyMood(day.toString(), mood, true, title, artist, note, now)
        changed()
    }

    // Checkpoints have flushed session ends. Aggregate just today's overlap, not the 30-day curve.
    private fun persistCheckpointMood(at: Long) {
        val local = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())
        val day = local.toLocalDate()
        val start = day.atStartOfDay(local.zone).toInstant().toEpochMilli()
        fun totals(table: String): Pair<Long, Float> {
            val sql = "SELECT SUM(ms), SUM(db*ms)/SUM(CASE WHEN db>0 THEN ms END) FROM " +
                "(SELECT MIN(end_time,?+0)-MAX(start_time,?+0) AS ms, CASE WHEN db>0 THEN db END AS db " +
                "FROM $table WHERE is_demo=0 AND start_time<? AND end_time>?)"
            return db.readableDatabase.rawQuery(sql, arrayOf("$at", "$start", "$at", "$start")).use {
                it.moveToFirst(); it.getLong(0) to it.getFloat(1)
            }
        }
        val (wearMs, level) = totals("wear_sessions")
        if (wearMs < 60_000L) return
        val (musicMs, musicDb) = totals("music_sessions")
        val (title, artist) = moodTrack(at)
        val active = live.value
        val fallback = if (active.currentTrack == null && title.isNotBlank()) NowPlayingTrack(title, artist) else active.currentTrack
        val snapshot = MoodAnalyzer.inferMood(active.copy(currentTrack = fallback), wearMs, musicMs,
            level.takeIf { it > 0 } ?: musicDb, null, local.hour, null)
        db.upsertDailyMood(day.toString(), snapshot.mood, false, title, artist, timestamp = at)
    }
    fun todaySummary()=analytics().todaySummary(activeState.value)
    fun personalRecords(metricMode:MetricMode=MetricMode.WEAR)=analytics().personalRecords(metricMode)
    fun periodStats(period:StatsPeriod,metricMode:MetricMode,periodOffset:Int=0)=analytics().periodStats(period,metricMode,periodOffset)
    fun deviceDetailStats(deviceId:String)=analytics().deviceDetailStats(deviceId)
    fun deviceOverviewStats() = analytics().deviceOverviewStats()
    fun devicePeriodDetailStats(deviceId: String, period: StatsPeriod, metricMode: MetricMode, periodOffset: Int = 0) =
        analytics().devicePeriodDetailStats(deviceId, period, metricMode, periodOffset)

    @Synchronized fun updateDevice(deviceId: String, customName: String?, iconKey: DeviceIconKey) {
        val current = devices().find { it.deviceId == deviceId } ?: return
        updateDeviceProfile(deviceId, customName, iconKey, current.deviceType, current.accentColorHex, current.customPhotoPath)
    }

    @Synchronized fun updateDeviceProfile(
        deviceId: String, customName: String?, iconKey: DeviceIconKey, deviceType: DeviceType,
        accentColorHex: String?, customPhotoPath: String?
    ) {
        val current = devices().find { it.deviceId == deviceId } ?: return
        val edited = current.copy(customName = customName, iconKey = iconKey, deviceType = deviceType,
            accentColorHex = accentColorHex, customPhotoPath = customPhotoPath)
        db.saveDevice(edited)
        if (live.value.device?.deviceId == deviceId) live.value = live.value.copy(device = edited)
        changed()
    }

    @Synchronized fun updateDeviceAccentColor(deviceId: String, accentColorHex: String?): Boolean {
        val current = devices().find { it.deviceId == deviceId } ?: return false
        val edited = current.copy(accentColorHex = accentColorHex)
        db.saveDevice(edited)
        if (live.value.device?.deviceId == deviceId) live.value = live.value.copy(device = edited)
        changed()
        return true
    }
    @Synchronized fun updateSettings(settings:AppSettingsState){if(settings.hideLauncherIcon!=prefs.settings().hideLauncherIcon)setLauncherIconHidden(context,settings.hideLauncherIcon);prefs.save(settings);if(settings.demoModeEnabled)DemoDataSeeder.seedIfNeeded(db);changed()}
    @Synchronized fun setDemoModeEnabled(enabled:Boolean)=updateSettings(prefs.settings().copy(demoModeEnabled=enabled))
    @Synchronized fun recordSession(device:HeadphoneDevice,session:WearSession,tracks:List<MusicSession> = emptyList()):Long { require(device.deviceId==session.deviceId);val id=db.transaction { db.saveDevice(device);db.saveWear(session).also { parent-> tracks.forEach { require(it.deviceId==device.deviceId && it.startTime>=session.startTime && it.endTime<=session.endTime);db.saveMusic(it.copy(wearSessionId=parent)) } } };changed();return id }
    private fun average(old:Float,start:Long,end:Long,t:Long,v:Float)=if(t<=start)v else ((old.toDouble()*(end-start)+v.toDouble()*(t-end))/(t-start)).toFloat()
    /** A null device closes the connection. Null package means not classified as music; empty means generic media. */
    @Synchronized fun sample(device:HeadphoneDevice?,playingPackage:String?,volume:Float,dbLevel:Float,battery:Int?,route:String,source:String,at:Long=System.currentTimeMillis(),currentTrack:NowPlayingTrack?=null) {
        val t=maxOf(wear?.endTime ?: 0,at);val prev=live.value;val switch=device?.deviceId!=prev.device?.deviceId;val trackChange=switch || music?.packageName!=playingPackage
        wear=wear?.let { it.copy(endTime=t,durationMs=t-it.startTime,avgVolumePercent=average(it.avgVolumePercent,it.startTime,it.endTime,t,prev.currentVolumePercent),estimatedDb=average(it.estimatedDb,it.startTime,it.endTime,t,prev.currentEstimatedDb)) };music=music?.let { it.copy(endTime=t,durationMs=t-it.startTime,avgVolumePercent=average(it.avgVolumePercent,it.startTime,it.endTime,t,prev.currentVolumePercent),estimatedDb=average(it.estimatedDb,it.startTime,it.endTime,t,prev.currentEstimatedDb)) }
        val song=currentTrack?.takeIf { device!=null && it.isPlaying && it.title.isNotBlank() }
        val previous=activePlay?.let { it.copy(endTime=t,durationMs=t-it.startTime) }
        val songChange=previous?.title!=song?.title || previous?.artist!=song?.artist || previous?.packageName!=song?.packageName || (previous!=null && switch)
        activePlay=previous
        val persist=switch || trackChange || songChange || t-lastSave>=60000
        if(persist) db.transaction { checkpoint();if(songChange || switch || song==null){activePlay?.let { play->if(play.durationMs<5000L && play.id>0)db.deleteTrackPlay(play.id) else if(play.id>0)db.saveTrackPlay(play) };activePlay=null};if(switch){wear=null;music=null}else if(trackChange)music=null
            if(device!=null && wear==null){val old=db.devices(false).find { it.deviceId==device.deviceId };db.saveDevice(old?.copy(lastSeenAt=t) ?: device);wear=WearSession(0,device.deviceId,t,t,0,volume,dbLevel,source);wear=wear!!.copy(id=db.saveWear(wear!!))}
            if(device!=null && playingPackage!=null && music==null){music=MusicSession(0,device.deviceId,wear!!.id,playingPackage,"music",t,t,0,volume,dbLevel,source);music=music!!.copy(id=db.saveMusic(music!!))}
            if(song!=null && device!=null && activePlay==null){activePlay=TrackPlay(0,device.deviceId,wear?.id,song.packageName,song.title,song.artist,song.album,t,t,0,device.isDemo);activePlay=activePlay!!.copy(id=db.saveTrackPlay(activePlay!!))};lastSave=t }
        val shown=if(switch && device!=null)db.devices(false).find { it.deviceId==device.deviceId } else prev.device
        live.value=if(device==null)ActiveConnectionState(false) else ActiveConnectionState(true,shown ?: device,wear!!.startTime,music!=null,music?.startTime ?: 0,music?.let { MusicAppClassifier.label(it.packageName) },battery,volume,dbLevel,route,song)
        if (persist && device != null) persistCheckpointMood(t)
        changed()
    }
    private fun checkpoint(){wear?.let { w->db.saveWear(w);db.writableDatabase.execSQL("UPDATE devices SET last_seen=? WHERE device_id=?",arrayOf<Any>(w.endTime,w.deviceId)) };music?.let { db.saveMusic(it) }}
}
