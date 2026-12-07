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
    @Synchronized fun analytics():StatsAggregator { val demo=prefs.settings().demoModeEnabled;val w=wear;val m=music;return StatsAggregator(devices(),db.wearSessions(demo).filterNot { it.id==w?.id }+listOfNotNull(w),db.musicSessions(demo).filterNot { it.id==m?.id }+listOfNotNull(m)) }
    fun todaySummary()=analytics().todaySummary(activeState.value)
    fun personalRecords(metricMode:MetricMode=MetricMode.WEAR)=analytics().personalRecords(metricMode)
    fun periodStats(period:StatsPeriod,metricMode:MetricMode,periodOffset:Int=0)=analytics().periodStats(period,metricMode,periodOffset)
    fun deviceDetailStats(deviceId:String)=analytics().deviceDetailStats(deviceId)
    @Synchronized fun updateDevice(deviceId:String,customName:String?,iconKey:DeviceIconKey){val d=devices().find { it.deviceId==deviceId } ?: return;val edited=d.copy(customName=customName,iconKey=iconKey);db.saveDevice(edited);if(live.value.device?.deviceId==deviceId)live.value=live.value.copy(device=edited);changed()}
    @Synchronized fun updateSettings(settings:AppSettingsState){if(settings.hideLauncherIcon!=prefs.settings().hideLauncherIcon)setLauncherIconHidden(context,settings.hideLauncherIcon);prefs.save(settings);if(settings.demoModeEnabled)DemoDataSeeder.seedIfNeeded(db);changed()}
    @Synchronized fun setDemoModeEnabled(enabled:Boolean)=updateSettings(prefs.settings().copy(demoModeEnabled=enabled))
    @Synchronized fun recordSession(device:HeadphoneDevice,session:WearSession,tracks:List<MusicSession> = emptyList()):Long { require(device.deviceId==session.deviceId);val id=db.transaction { db.saveDevice(device);db.saveWear(session).also { parent-> tracks.forEach { require(it.deviceId==device.deviceId && it.startTime>=session.startTime && it.endTime<=session.endTime);db.saveMusic(it.copy(wearSessionId=parent)) } } };changed();return id }
    private fun average(old:Float,start:Long,end:Long,t:Long,v:Float)=if(t<=start)v else ((old.toDouble()*(end-start)+v.toDouble()*(t-end))/(t-start)).toFloat()
    /** A null device closes the connection. Null package means not classified as music; empty means generic media. */
    @Synchronized fun sample(device:HeadphoneDevice?,playingPackage:String?,volume:Float,dbLevel:Float,battery:Int?,route:String,source:String,at:Long=System.currentTimeMillis()) {
        val t=maxOf(wear?.endTime ?: 0,at);val prev=live.value;val switch=device?.deviceId!=prev.device?.deviceId;val trackChange=switch || music?.packageName!=playingPackage
        wear=wear?.let { it.copy(endTime=t,durationMs=t-it.startTime,avgVolumePercent=average(it.avgVolumePercent,it.startTime,it.endTime,t,prev.currentVolumePercent),estimatedDb=average(it.estimatedDb,it.startTime,it.endTime,t,prev.currentEstimatedDb)) };music=music?.let { it.copy(endTime=t,durationMs=t-it.startTime,avgVolumePercent=average(it.avgVolumePercent,it.startTime,it.endTime,t,prev.currentVolumePercent),estimatedDb=average(it.estimatedDb,it.startTime,it.endTime,t,prev.currentEstimatedDb)) }
        val persist=switch || trackChange || t-lastSave>=60000
        if(persist) db.transaction { checkpoint();if(switch){wear=null;music=null}else if(trackChange)music=null
            if(device!=null && wear==null){val old=db.devices(false).find { it.deviceId==device.deviceId };db.saveDevice(old?.copy(lastSeenAt=t) ?: device);wear=WearSession(0,device.deviceId,t,t,0,volume,dbLevel,source);wear=wear!!.copy(id=db.saveWear(wear!!))}
            if(device!=null && playingPackage!=null && music==null){music=MusicSession(0,device.deviceId,wear!!.id,playingPackage,"music",t,t,0,volume,dbLevel,source);music=music!!.copy(id=db.saveMusic(music!!))};lastSave=t }
        val shown=if(switch && device!=null)db.devices(false).find { it.deviceId==device.deviceId } else prev.device
        live.value=if(device==null)ActiveConnectionState(false) else ActiveConnectionState(true,shown ?: device,wear!!.startTime,music!=null,music?.startTime ?: 0,music?.let { MusicAppClassifier.label(it.packageName) },battery,volume,dbLevel,route)
        changed()
    }
    private fun checkpoint(){wear?.let { w->db.saveWear(w);db.writableDatabase.execSQL("UPDATE devices SET last_seen=? WHERE device_id=?",arrayOf<Any>(w.endTime,w.deviceId)) };music?.let { db.saveMusic(it) }}
}
