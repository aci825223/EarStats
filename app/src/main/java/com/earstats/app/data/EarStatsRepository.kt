package com.earstats.app.data

import android.content.*
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.*
import com.earstats.app.diagnostics.DiagLog
import com.earstats.app.features.EarEcho
import com.earstats.app.features.EarEchoEngine
import com.earstats.app.features.NightDriftCandidate
import com.earstats.app.tracking.MusicAppClassifier
import java.time.*
import java.io.File
import android.util.Log

data class StorageMaintenanceResult(
    val mergedDevices: Int, val mergedSessions: Int, val prunedPhotos: Int, val dbBytesAfter: Long
)

internal object SessionContinuity {
    const val RESTART_WINDOW = 30 * 60_000L
    fun resumeWear(
        latest: WearSession?,
        at: Long,
        activeDeviceId: String?,
        clean: Boolean,
        latestOverallDeviceId: String? = latest?.deviceId
    ): WearSession? {
        latest ?: return null
        // Never resume device A if another device B was used more recently (prevents overlapping double-counting).
        if (latestOverallDeviceId != null && latestOverallDeviceId != latest.deviceId) return null
        val window = if (!clean && activeDeviceId == latest.deviceId) RESTART_WINDOW else 3 * 60_000L
        if (latest.isDemo || at - latest.endTime !in 0L..window) return null
        return latest.copy(endTime = at, durationMs = at - latest.startTime)
    }

    fun resumeMusic(latest: MusicSession?, at: Long, pkg: String): MusicSession? {
        if (latest == null || latest.isDemo || latest.packageName != pkg || at - latest.endTime !in 0L..90_000L) return null
        return latest.copy(endTime = at, durationMs = at - latest.startTime)
    }
}

/** Synchronous database API: invoke queries and mutations on Dispatchers.IO. */
class EarStatsRepository private constructor(private val context:Context) {
    companion object {
        @Volatile private var instance:EarStatsRepository?=null
        fun getInstance(context:Context):EarStatsRepository=instance ?: synchronized(this){instance ?: EarStatsRepository(context.applicationContext).also { instance=it }}
        /** Only launcher aliases are toggled: disabling the actual UI activity would also break Settings entry. */
        fun setLauncherIconHidden(context:Context,hidden:Boolean):Boolean {
            val pm=context.packageManager; val intent=Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(context.packageName)
            val aliases=pm.queryIntentActivities(intent,PackageManager.MATCH_DISABLED_COMPONENTS).map { it.activityInfo }.filter { it.targetActivity!=null };for(a in aliases) pm.setComponentEnabledSetting(ComponentName(context,a.name),if(hidden) PackageManager.COMPONENT_ENABLED_STATE_DISABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,PackageManager.DONT_KILL_APP);return aliases.isNotEmpty()
        }
    }
    val prefs=EarStatsPrefs(context);private val db=EarStatsDatabaseHelper(context)
    private val ticks=MutableStateFlow(0L);val changeTick:StateFlow<Long> = ticks.asStateFlow()
    private val live=MutableStateFlow(ActiveConnectionState(false));val activeState:StateFlow<ActiveConnectionState> = live.asStateFlow()
    private var activePlay:TrackPlay?=null
    private var wear:WearSession?=null;private var music:MusicSession?=null;private var lastSave=0L
    init {
        if (prefs.settings().demoModeEnabled) DemoDataSeeder.seedIfNeeded(db)
        runCatching {
            val merged = deduplicateDevicesInternal()
            val compacted = compactHistory()
            if (merged > 0 || compacted > 0) {
                DiagLog.log("Repo", "startup maintenance mergedDevices=$merged compactedSessions=$compacted")
            }
        }.onFailure {
            DiagLog.log("Repo", "startup maintenance failed: ${it.javaClass.simpleName}")
            Log.w("EarStatsRepository", "Could not consolidate session history", it)
        }
        subtitle()
    }

    private fun deduplicateDevicesInternal(): Int {
        val preferredId = wear?.deviceId ?: prefs.activeSessionDeviceId
        var merged = 0
        while (true) {
            // Re-read merged MACs so a third device can match via the second one's old address.
            val rows = db.devices(false).sortedWith(
                compareByDescending<HeadphoneDevice> { it.deviceId == preferredId }.thenBy { it.firstSeenAt }
            )
            val duplicate = rows.indices.firstNotNullOfOrNull { i ->
                DeviceIdentityResolver.findMatchingDevice(rows.subList(0, i), rows[i])?.let { it to rows[i] }
            } ?: break
            db.mergeDuplicateDevice(duplicate.first.deviceId, duplicate.second.deviceId)
            merged++
        }
        return merged
    }

    private fun compactHistory(): Int {
        val pendingId = wear?.id ?: prefs.activeSessionWearId.takeIf {
            it > 0 && !prefs.activeSessionCleanDisconnect &&
                System.currentTimeMillis() - prefs.activeSessionLastHeartbeatMs in 0L..SessionContinuity.RESTART_WINDOW
        }
        if (pendingId == null) return db.compactFragmentedSessions()
        val result = db.compactSessions(pendingId, music?.id)
        if (wear == null) {
            if (result.wearId != pendingId) prefs.activeSessionWearId = checkNotNull(result.wearId)
        } else {
            val current = checkNotNull(result.wearId?.let(db::wearById))
            wear = current
            music = result.musicId?.let(db::musicById)
            activePlay = activePlay?.copy(wearSessionId = current.id)
            live.value = live.value.copy(
                device = db.devices(false).first { it.deviceId == current.deviceId },
                wearStartTime = current.startTime, musicStartTime = music?.startTime ?: 0L
            )
            prefs.saveSessionCheckpoint(current, current.endTime, clean = false)
        }
        return result.count
    }

    private val photoDir get() = File(context.filesDir, "device_photos")

    /** Flush active session state to disk on swipe-away without disconnecting or clearing live state. */
    @Synchronized fun checkpointActiveSession(at: Long = System.currentTimeMillis()) {
        val current = wear ?: return
        val t = maxOf(current.endTime, at)
        val prev = live.value
        val updatedWear = current.copy(
            endTime = t,
            durationMs = t - current.startTime,
            avgVolumePercent = average(current.avgVolumePercent, current.startTime, current.endTime, t, prev.currentVolumePercent),
            estimatedDb = average(current.estimatedDb, current.startTime, current.endTime, t, prev.currentEstimatedDb)
        )
        val updatedMusic = music?.let {
            it.copy(
                endTime = t,
                durationMs = t - it.startTime,
                avgVolumePercent = average(it.avgVolumePercent, it.startTime, it.endTime, t, prev.currentVolumePercent),
                estimatedDb = average(it.estimatedDb, it.startTime, it.endTime, t, prev.currentEstimatedDb)
            )
        }
        val updatedPlay = activePlay?.let { it.copy(endTime = t, durationMs = t - it.startTime) }
        db.transaction {
            db.saveWear(updatedWear)
            updatedMusic?.let(db::saveMusic)
            updatedPlay?.let(db::saveTrackPlay)
        }
        wear = updatedWear
        music = updatedMusic
        activePlay = updatedPlay
        lastSave = t
        prefs.saveSessionCheckpoint(updatedWear, t, clean = false)
    }

    @Synchronized fun currentStorageBytes(): Long =
        db.databaseBytes() + photoDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    @Synchronized fun compactStorageNow(): StorageMaintenanceResult {
        wear?.let { current ->
            db.transaction {
                db.saveWear(current)
                music?.let(db::saveMusic)
                activePlay?.let(db::saveTrackPlay)
            }
            lastSave = current.endTime
        }
        val merged = deduplicateDevicesInternal()
        val sessions = compactHistory()
        val referenced = db.devices(true).mapNotNull { it.customPhotoPath }.toSet()
        val pruned = photoDir.listFiles().orEmpty().count {
            it.isFile && it.absolutePath !in referenced && it.delete()
        }
        changed()
        return StorageMaintenanceResult(merged, sessions, pruned, db.checkpointAndCompactDb())
    }
    private fun subtitle(){ val now=System.currentTimeMillis();val zone=ZoneId.systemDefault();val start=Instant.ofEpochMilli(now).atZone(zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli();val demo=prefs.settings().demoModeEnabled
        fun duration(table:String)=db.readableDatabase.rawQuery("SELECT COALESCE(SUM(MIN(end_time,?+0)-MAX(start_time,?+0)),0) FROM $table WHERE end_time>? AND start_time<? AND (?='1' OR is_demo=0)",arrayOf("$now","$start","$start","$now",if(demo) "1" else "0")).use { it.moveToFirst();it.getLong(0) }
        fun fmt(ms:Long)="${ms/3600000}h ${ms/60000%60}min"
        fun tail(a:Long,b:Long)=(minOf(now,b)-maxOf(start,lastSave,a)).coerceAtLeast(0)
        val w=duration("wear_sessions")+(wear?.let { tail(it.startTime,it.endTime) } ?: 0L)
        val m=duration("music_sessions")+(music?.let { tail(it.startTime,it.endTime) } ?: 0L)
        prefs.todaySummarySubtitle="今日佩戴 ${fmt(w)} · 听歌 ${fmt(m)}" }
    private fun changed(){ subtitle();ticks.value++ }
    @Synchronized fun devices()=db.devices(prefs.settings().demoModeEnabled)
    @Synchronized fun currentWearSessionId(): Long = wear?.id ?: 0L
    @Synchronized fun currentSessionTrackCount(): Int {
        val wid = wear?.id ?: return 0
        val count = db.trackPlays(false).count { it.wearSessionId == wid }
        val extra = if (activePlay?.wearSessionId == wid && activePlay?.id == 0L) 1 else 0
        return count + extra
    }

    @Synchronized fun recentTracks(deviceId: String? = null, limit: Int = 8): List<TrackPlay> {
        val demo = prefs.settings().demoModeEnabled
        val all = (db.trackPlays(demo).filterNot { it.id == activePlay?.id } + listOfNotNull(activePlay))
            .filter { it.title.isNotBlank() }
            .sortedByDescending { it.endTime }
        val filtered = if (!deviceId.isNullOrBlank()) {
            all.filter { it.deviceId == deviceId }.ifEmpty { all }
        } else all
        return filtered.take(limit)
    }

    @Synchronized fun earEchoForToday(): EarEcho? {
        val demo = prefs.settings().demoModeEnabled
        return EarEchoEngine.echoForToday(
            devices = db.devices(demo),
            wearSessions = db.wearSessions(demo),
            tracks = db.trackPlays(demo)
        )
    }

    @Synchronized fun recordNightDriftCandidate(candidate: NightDriftCandidate) {
        prefs.saveNightDriftCandidate(candidate)
        DiagLog.log("NightDrift", "recorded candidate wearId=${candidate.wearSessionId} docked=${candidate.dockedAtMs}")
        changed()
    }

    @Synchronized fun nightDriftCandidate(): NightDriftCandidate? {
        val c = prefs.loadNightDriftCandidate() ?: return null
        val row = db.wearById(c.wearSessionId)
        if (row == null || row.endTime <= c.dockedAtMs + 60_000L) {
            // Already trimmed or negligible difference
            if (row == null) prefs.clearNightDriftCandidate()
            return null
        }
        return c
    }

    @Synchronized fun confirmNightDriftDock(candidate: NightDriftCandidate): Boolean {
        val row = db.wearById(candidate.wearSessionId) ?: run {
            prefs.clearNightDriftCandidate()
            changed()
            return false
        }
        val clampedEnd = candidate.dockedAtMs.coerceIn(row.startTime, row.endTime)
        val trimmed = row.copy(endTime = clampedEnd, durationMs = (clampedEnd - row.startTime).coerceAtLeast(0L))
        db.transaction {
            db.saveWear(trimmed)
            db.musicSessions(false)
                .filter { it.wearSessionId == row.id && it.endTime > clampedEnd }
                .forEach { m ->
                    val newStart = m.startTime.coerceAtMost(clampedEnd)
                    db.saveMusic(m.copy(startTime = newStart, endTime = clampedEnd, durationMs = (clampedEnd - newStart).coerceAtLeast(0L)))
                }
        }
        if (wear?.id == row.id) {
            wear = trimmed
            live.value = live.value.copy(wearStartTime = trimmed.startTime)
        }
        prefs.clearNightDriftCandidate()
        DiagLog.log("NightDrift", "confirmed dock wearId=${row.id} trimmedTo=$clampedEnd")
        changed()
        return true
    }

    @Synchronized fun dismissNightDriftCandidate() {
        prefs.clearNightDriftCandidate()
        changed()
    }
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
    /** A null device closes the connection. A service teardown leaves it resumable. */
    @Synchronized fun sample(
        device: HeadphoneDevice?, playingPackage: String?, volume: Float, dbLevel: Float,
        battery: Int?, route: String, source: String, at: Long = System.currentTimeMillis(),
        currentTrack: NowPlayingTrack? = null, cleanDisconnect: Boolean = true
    ) {
        val t = maxOf(wear?.endTime ?: 0L, at)
        val prev = live.value
        val existing = device?.let { DeviceIdentityResolver.findMatchingDevice(db.devices(false), it) }
        val canonical = device?.let {
            val base = existing ?: it
            val name = DeviceIdentityResolver.normalizeBluetoothName(it.originalName)
            base.copy(
                originalName = if (DeviceIdentityResolver.isGenericDeviceName(name)) base.originalName else name,
                vendorInfo = DeviceIdentityResolver.combinedMacs(base, it)
            )
        }
        val switched = canonical?.deviceId != wear?.deviceId
        val packageChanged = switched || music?.packageName != playingPackage
        val song = currentTrack?.takeIf { canonical != null && it.isPlaying && it.title.isNotBlank() }
        val songChanged = switched || activePlay?.title != song?.title || activePlay?.artist != song?.artist ||
            activePlay?.packageName != song?.packageName

        var nextWear = wear?.let {
            it.copy(endTime = t, durationMs = t - it.startTime,
                avgVolumePercent = average(it.avgVolumePercent, it.startTime, it.endTime, t, prev.currentVolumePercent),
                estimatedDb = average(it.estimatedDb, it.startTime, it.endTime, t, prev.currentEstimatedDb))
        }
        var nextMusic = music?.let {
            it.copy(endTime = t, durationMs = t - it.startTime,
                avgVolumePercent = average(it.avgVolumePercent, it.startTime, it.endTime, t, prev.currentVolumePercent),
                estimatedDb = average(it.estimatedDb, it.startTime, it.endTime, t, prev.currentEstimatedDb))
        }
        var nextPlay = activePlay?.let { it.copy(endTime = t, durationMs = t - it.startTime) }
        val persist = switched || packageChanged || songChanged || canonical != existing || t - lastSave >= 60_000L
        if (persist) {
            val previousWear = nextWear
            db.transaction {
                previousWear?.let {
                    db.saveWear(it)
                    if (switched) db.writableDatabase.execSQL(
                        "UPDATE devices SET last_seen=? WHERE device_id=?", arrayOf<Any>(t, it.deviceId)
                    )
                }
                nextMusic?.let(db::saveMusic)
                nextPlay?.let {
                    if (songChanged && it.durationMs < 5000L && cleanDisconnect) db.deleteTrackPlay(it.id)
                    else db.saveTrackPlay(it)
                }
                if (songChanged) nextPlay = null
                if (packageChanged) nextMusic = null
                if (switched) {
                    if (previousWear != null && cleanDisconnect && previousWear.durationMs < 10_000L) {
                        db.pruneShortWear(previousWear.id)
                    }
                    nextWear = null
                }

                if (canonical != null) {
                    db.saveDevice(canonical.copy(lastSeenAt = t))
                    val id = canonical.deviceId
                    val latestOverall = if (nextWear == null) db.latestAnyWearSession(includeDemo = false) else null
                    val resumed = if (nextWear == null) SessionContinuity.resumeWear(
                        db.latestWearSession(id, includeDemo = false), t,
                        prefs.activeSessionDeviceId, prefs.activeSessionCleanDisconnect,
                        latestOverallDeviceId = latestOverall?.deviceId
                    ) else null
                    if (nextWear == null) {
                        val row = resumed ?: WearSession(0, id, t, t, 0, volume, dbLevel, source, canonical.isDemo)
                        val saved = row.copy(id = db.saveWear(row))
                        nextWear = saved
                        DiagLog.log(
                            "Repo",
                            if (resumed != null) "resumed wearId=${saved.id} device=$id" else "new wearId=${saved.id} device=$id"
                        )
                    }
                    val wearId = checkNotNull(nextWear).id
                    if (playingPackage != null && nextMusic == null) {
                        val prior = resumed?.let { db.latestMusicSession(wearId) }
                        val row = SessionContinuity.resumeMusic(prior, t, playingPackage)
                            ?: MusicSession(0, id, wearId, playingPackage, "music", t, t, 0,
                                volume, dbLevel, source, canonical.isDemo)
                        nextMusic = row.copy(id = db.saveMusic(row))
                    }
                    if (song != null && nextPlay == null) {
                        val row = TrackPlay(0, id, wearId, song.packageName, song.title, song.artist,
                            song.album, t, t, 0, canonical.isDemo)
                        nextPlay = row.copy(id = db.saveTrackPlay(row))
                    }
                }
            }
            lastSave = t
            if (canonical != null) {
                prefs.saveSessionCheckpoint(checkNotNull(nextWear), t, clean = false)
            } else if (previousWear != null || cleanDisconnect) {
                prefs.saveSessionCheckpoint(previousWear, t, clean = cleanDisconnect)
            }
        }
        wear = nextWear
        music = nextMusic
        activePlay = nextPlay
        live.value = if (canonical == null) ActiveConnectionState(false) else ActiveConnectionState(
            true, canonical.copy(lastSeenAt = t), checkNotNull(wear).startTime, music != null,
            music?.startTime ?: 0L, music?.let { MusicAppClassifier.label(it.packageName) },
            battery, volume, dbLevel, route, song
        )
        if (persist && canonical != null) persistCheckpointMood(t)
        changed()
    }
}
