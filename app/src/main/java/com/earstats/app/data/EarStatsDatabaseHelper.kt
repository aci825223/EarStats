package com.earstats.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

class EarStatsDatabaseHelper(context: Context): SQLiteOpenHelper(context,"earstats.db",null,4) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE devices(device_id TEXT PRIMARY KEY,original_name TEXT NOT NULL,custom_name TEXT,device_type TEXT NOT NULL,icon_key TEXT NOT NULL,vendor_info TEXT NOT NULL,first_seen INTEGER NOT NULL,last_seen INTEGER NOT NULL,is_demo INTEGER NOT NULL,accent_color TEXT,photo_path TEXT)")
        val common = "id INTEGER PRIMARY KEY,device_id TEXT NOT NULL REFERENCES devices(device_id) ON DELETE CASCADE,start_time INTEGER NOT NULL,end_time INTEGER NOT NULL,duration_ms INTEGER NOT NULL,volume REAL NOT NULL,db REAL NOT NULL,source TEXT NOT NULL,is_demo INTEGER NOT NULL"
        db.execSQL("CREATE TABLE wear_sessions($common)")
        db.execSQL("CREATE TABLE music_sessions($common,wear_id INTEGER REFERENCES wear_sessions(id) ON DELETE CASCADE,package_name TEXT NOT NULL,category TEXT NOT NULL)")
        for(t in listOf("wear_sessions","music_sessions")) for(c in listOf("device_id","start_time")) db.execSQL("CREATE INDEX ${t}_$c ON $t($c)")
        createTrackPlaysTable(db)
        createMoodEntriesTable(db)
    }
    private fun createTrackPlaysTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS track_plays(id INTEGER PRIMARY KEY,device_id TEXT NOT NULL REFERENCES devices(device_id) ON DELETE CASCADE,wear_id INTEGER REFERENCES wear_sessions(id) ON DELETE CASCADE,package_name TEXT NOT NULL,title TEXT NOT NULL,artist TEXT NOT NULL,album TEXT NOT NULL,start_time INTEGER NOT NULL,end_time INTEGER NOT NULL,duration_ms INTEGER NOT NULL,is_demo INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS track_plays_device_id ON track_plays(device_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS track_plays_start_time ON track_plays(start_time)")
    }
    private fun createMoodEntriesTable(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS mood_entries(id INTEGER PRIMARY KEY,date_key TEXT NOT NULL,timestamp INTEGER NOT NULL,mood TEXT NOT NULL,score INTEGER NOT NULL,is_manual INTEGER NOT NULL,track_title TEXT NOT NULL,track_artist TEXT NOT NULL,note TEXT NOT NULL)")
        db.execSQL("CREATE INDEX IF NOT EXISTS mood_entries_date_key ON mood_entries(date_key)")
        db.execSQL("CREATE INDEX IF NOT EXISTS mood_entries_timestamp ON mood_entries(timestamp)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createTrackPlaysTable(db)
        if (oldVersion < 3) createMoodEntriesTable(db)
        if (oldVersion < 4) {
            val columns = db.rawQuery("PRAGMA table_info(devices)", null).use { cursor ->
                val name = cursor.getColumnIndexOrThrow("name")
                buildSet { while (cursor.moveToNext()) add(cursor.getString(name).lowercase()) }
            }
            for (column in listOf("accent_color", "photo_path")) {
                if (column !in columns) db.execSQL("ALTER TABLE devices ADD COLUMN $column TEXT")
            }
        }
    }
    fun moodEntries(): List<MoodEntry> = readableDatabase.rawQuery(
        "SELECT id,date_key,timestamp,mood,score,is_manual,track_title,track_artist,note FROM mood_entries ORDER BY timestamp DESC,id DESC", null
    ).use { c -> buildList {
        while (c.moveToNext()) add(MoodEntry(c.getLong(0), c.getString(1), c.getLong(2), MoodType.valueOf(c.getString(3)),
            c.getInt(4), c.getInt(5) != 0, c.getString(6), c.getString(7), c.getString(8)))
    } }
    fun saveMoodEntry(e: MoodEntry): Long = save("mood_entries", e.id, ContentValues().apply {
        put("date_key", e.dateKey); put("timestamp", e.timestamp); put("mood", e.mood.name); put("score", e.score)
        put("is_manual", e.isManual); put("track_title", e.trackTitle); put("track_artist", e.trackArtist); put("note", e.note)
    })
    fun upsertDailyMood(dateKey: String, mood: MoodType, isManual: Boolean, trackTitle: String, trackArtist: String,
                        note: String = "", timestamp: Long = System.currentTimeMillis()): Long = transaction {
        val priority = if (isManual) "" else "is_manual DESC,"
        val id = writableDatabase.rawQuery("SELECT id,is_manual FROM mood_entries WHERE date_key=? ORDER BY ${priority}timestamp DESC,id DESC LIMIT 1", arrayOf(dateKey)).use { c ->
            if (!c.moveToFirst()) 0L else {
                if (!isManual && c.getInt(1) != 0) return@transaction c.getLong(0)
                c.getLong(0)
            }
        }
        saveMoodEntry(MoodEntry(id, dateKey, timestamp, mood, mood.score, isManual, trackTitle, trackArtist, note))
    }
    fun <T> transaction(block: ()->T): T { val db=writableDatabase; db.beginTransaction(); try { return block().also { db.setTransactionSuccessful() } } finally { db.endTransaction() } }
    fun hasDemo() = readableDatabase.rawQuery("SELECT 1 FROM devices WHERE is_demo=1 LIMIT 1",null).use { it.moveToFirst() }
    private fun <T> rows(t:String,demo:Boolean,map:(Cursor)->T): List<T> = readableDatabase.rawQuery("SELECT * FROM $t" + (if(demo) "" else " WHERE is_demo=0"),null).use { c -> buildList { while(c.moveToNext()) add(map(c)) } }
    fun devices(includeDemo: Boolean = true) = rows("devices", includeDemo) { c ->
        HeadphoneDevice(
            c.getString(0), c.getString(1), c.getString(2),
            DeviceType.entries.find { it.name == c.getString(3) } ?: DeviceType.UNKNOWN,
            DeviceIconKey.entries.find { it.name == c.getString(4) } ?: DeviceIconKey.BUDS_CASE,
            c.getString(5), c.getLong(6), c.getLong(7), c.getInt(8) != 0,
            c.getString(c.getColumnIndexOrThrow("accent_color")), c.getString(c.getColumnIndexOrThrow("photo_path"))
        )
    }
    private fun readWear(c: Cursor) = WearSession(c.getLong(0),c.getString(1),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0)
    private fun readMusic(c: Cursor) = MusicSession(c.getLong(0),c.getString(1),if(c.isNull(9)) null else c.getLong(9),c.getString(10),c.getString(11),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0)
    fun wearSessions(includeDemo: Boolean = true) = rows("wear_sessions", includeDemo, ::readWear)
    fun musicSessions(includeDemo: Boolean = true) = rows("music_sessions", includeDemo, ::readMusic)
    fun trackPlays(includeDemo:Boolean=true) = rows("track_plays",includeDemo) { c -> TrackPlay(c.getLong(0),c.getString(1),if(c.isNull(2)) null else c.getLong(2),c.getString(3),c.getString(4),c.getString(5),c.getString(6),c.getLong(7),c.getLong(8),c.getLong(9),c.getInt(10)!=0) }
    fun saveTrackPlay(t:TrackPlay):Long { val v=ContentValues().apply { put("device_id",t.deviceId);put("wear_id",t.wearSessionId);put("package_name",t.packageName);put("title",t.title);put("artist",t.artist);put("album",t.album);put("start_time",t.startTime);put("end_time",t.endTime);put("duration_ms",t.durationMs);put("is_demo",t.isDemo) }; if(t.id<=0) return writableDatabase.insertOrThrow("track_plays",null,v);check(writableDatabase.update("track_plays",v,"id=?",arrayOf(t.id.toString()))==1);return t.id }
    fun deleteTrackPlay(id:Long)=writableDatabase.delete("track_plays","id=?",arrayOf(id.toString()))
    fun saveDevice(d: HeadphoneDevice) {
        val values = ContentValues().apply {
            put("device_id", d.deviceId)
            put("original_name", d.originalName)
            put("custom_name", d.customName)
            put("device_type", d.deviceType.name)
            put("icon_key", d.iconKey.name)
            put("vendor_info", d.vendorInfo)
            put("first_seen", d.firstSeenAt)
            put("last_seen", d.lastSeenAt)
            put("is_demo", d.isDemo)
            put("accent_color", d.accentColorHex)
            put("photo_path", d.customPhotoPath)
        }
        transaction {
            if (writableDatabase.update("devices", values, "device_id=?", arrayOf(d.deviceId)) == 0)
                writableDatabase.insertOrThrow("devices", null, values)
        }
    }
    private fun values(device:String,start:Long,end:Long,ms:Long,vol:Float,db:Float,source:String,demo:Boolean)=ContentValues().apply { put("device_id",device);put("start_time",start);put("end_time",end);put("duration_ms",ms);put("volume",vol);put("db",db);put("source",source);put("is_demo",demo) }
    private fun save(t:String,id:Long,v:ContentValues):Long { if(id<=0) return writableDatabase.insertOrThrow(t,null,v); check(writableDatabase.update(t,v,"id=?",arrayOf(id.toString()))==1);return id }
    fun saveWear(s:WearSession)=save("wear_sessions",s.id,values(s.deviceId,s.startTime,s.endTime,s.durationMs,s.avgVolumePercent,s.estimatedDb,s.source,s.isDemo))
    fun saveMusic(s:MusicSession)=save("music_sessions",s.id,values(s.deviceId,s.startTime,s.endTime,s.durationMs,s.avgVolumePercent,s.estimatedDb,s.source,s.isDemo).apply { put("wear_id",s.wearSessionId);put("category",s.category);put("package_name",s.packageName) })
    fun deleteDevice(id:String)=writableDatabase.delete("devices","device_id=?",arrayOf(id))
    fun deleteWear(id:Long)=writableDatabase.delete("wear_sessions","id=?",arrayOf(id.toString()))
    fun deleteMusic(id:Long)=writableDatabase.delete("music_sessions","id=?",arrayOf(id.toString()))

    fun latestWearSession(deviceId: String, includeDemo: Boolean = false): WearSession? =
        readableDatabase.rawQuery(
            "SELECT * FROM wear_sessions WHERE device_id=?" + (if (includeDemo) "" else " AND is_demo=0") +
                " ORDER BY start_time DESC,id DESC LIMIT 1", arrayOf(deviceId)
        ).use { if (it.moveToFirst()) readWear(it) else null }

    fun latestAnyWearSession(includeDemo: Boolean = false): WearSession? =
        readableDatabase.rawQuery(
            "SELECT * FROM wear_sessions" + (if (includeDemo) "" else " WHERE is_demo=0") +
                " ORDER BY end_time DESC,start_time DESC,id DESC LIMIT 1", null
        ).use { if (it.moveToFirst()) readWear(it) else null }

    fun latestMusicSession(wearSessionId: Long): MusicSession? =
        readableDatabase.rawQuery(
            "SELECT * FROM music_sessions WHERE wear_id=? ORDER BY start_time DESC,id DESC LIMIT 1",
            arrayOf(wearSessionId.toString())
        ).use { if (it.moveToFirst()) readMusic(it) else null }

    fun mergeDuplicateDevice(primaryId: String, duplicateId: String) {
        if (primaryId == duplicateId) return
        transaction {
            val devices = devices(false)
            val primary = devices.firstOrNull { it.deviceId == primaryId } ?: return@transaction
            val duplicate = devices.firstOrNull { it.deviceId == duplicateId } ?: return@transaction
            val betterName = DeviceIdentityResolver.isGenericDeviceName(
                DeviceIdentityResolver.normalizeBluetoothName(primary.originalName)
            ) && !DeviceIdentityResolver.isGenericDeviceName(
                DeviceIdentityResolver.normalizeBluetoothName(duplicate.originalName)
            )
            saveDevice(primary.copy(
                originalName = if (betterName) duplicate.originalName else primary.originalName,
                firstSeenAt = minOf(primary.firstSeenAt, duplicate.firstSeenAt),
                lastSeenAt = maxOf(primary.lastSeenAt, duplicate.lastSeenAt),
                customName = primary.customName?.takeIf { it.isNotBlank() } ?: duplicate.customName,
                accentColorHex = primary.accentColorHex?.takeIf { it.isNotBlank() } ?: duplicate.accentColorHex,
                customPhotoPath = primary.customPhotoPath?.takeIf { it.isNotBlank() } ?: duplicate.customPhotoPath,
                vendorInfo = DeviceIdentityResolver.combinedMacs(primary, duplicate)
            ))
            val values = ContentValues().apply { put("device_id", primaryId) }
            for (table in listOf("wear_sessions", "music_sessions", "track_plays")) {
                writableDatabase.update(table, values, "device_id=?", arrayOf(duplicateId))
            }
            check(deleteDevice(duplicateId) == 1)
        }
    }

    private val noPlayback = """
        NOT EXISTS (SELECT 1 FROM music_sessions WHERE wear_id=wear_sessions.id)
        AND NOT EXISTS (SELECT 1 FROM track_plays WHERE wear_id=wear_sessions.id)
    """.trimIndent()

    internal fun pruneShortWear(id: Long) = writableDatabase.delete(
        "wear_sessions", "id=? AND is_demo=0 AND duration_ms<10000 AND $noPlayback", arrayOf(id.toString())
    )

    fun compactFragmentedSessions(maxGapMs: Long = 120_000L, minNoiseDurationMs: Long = 10_000L): Int =
        compactSessions(null, null, maxGapMs, minNoiseDurationMs).count

    internal data class Compaction(val count: Int, val wearId: Long?, val musicId: Long?)

    // Keep a pending restart or an in-memory checkpoint attached to its surviving row.
    internal fun compactSessions(
        protectedWearId: Long?, activeMusicId: Long?,
        maxGapMs: Long = 120_000L, minNoiseDurationMs: Long = 10_000L
    ): Compaction = transaction {
        val wearGroups = mergeGroups(false, maxGapMs)
        val wearId = applyGroups("wear_sessions", wearGroups, protectedWearId)
        val musicGroups = mergeGroups(true, 60_000L)
        val musicId = applyGroups("music_sessions", musicGroups, activeMusicId)
        val removed = writableDatabase.delete(
            "wear_sessions",
            "is_demo=0 AND id<>? AND duration_ms<? AND end_time<? AND $noPlayback",
            arrayOf((wearId ?: 0L).toString(), minNoiseDurationMs.toString(), (System.currentTimeMillis() - 300_000L).toString())
        )
        Compaction(removed + wearGroups.sumOf { it.duplicates.size } + musicGroups.sumOf { it.duplicates.size }, wearId, musicId)
    }

    internal fun wearById(id: Long): WearSession? = readableDatabase.rawQuery(
        "SELECT * FROM wear_sessions WHERE id=?", arrayOf(id.toString())
    ).use { if (it.moveToFirst()) readWear(it) else null }

    internal fun musicById(id: Long): MusicSession? = readableDatabase.rawQuery(
        "SELECT * FROM music_sessions WHERE id=?", arrayOf(id.toString())
    ).use { if (it.moveToFirst()) readMusic(it) else null }

    // Finish reading before changing the table. A refilled Android CursorWindow must see stable offsets.
    private fun mergeGroups(music: Boolean, maxGapMs: Long): List<SessionGroup> {
        val sql = if (music) {
            """SELECT id,wear_id,start_time,end_time,duration_ms,volume,db,package_name
                FROM music_sessions WHERE is_demo=0 AND wear_id IS NOT NULL ORDER BY wear_id,start_time,id"""
        } else {
            // Order globally by start_time so two sessions of device A never merge across an intervening session of device B.
            """SELECT id,device_id,start_time,end_time,duration_ms,volume,db,NULL
                FROM wear_sessions WHERE is_demo=0 ORDER BY start_time,id"""
        }
        return readableDatabase.rawQuery(sql, null).use { c ->
            buildList {
                var previous: SessionGroup? = null
                while (c.moveToNext()) {
                    val next = SessionGroup(c.getLong(0), c.getString(1), c.getLong(2), c.getLong(3),
                        c.getLong(4), c.getFloat(5), c.getFloat(6), c.getString(7))
                    val group = previous
                    if (group == null || !group.merge(next, maxGapMs)) {
                        previous = next
                    } else if (group.duplicates.size == 1) {
                        add(group)
                    }
                }
            }
        }
    }

    private fun applyGroups(table: String, groups: List<SessionGroup>, activeId: Long?): Long? {
        var survivor = activeId
        for (group in groups) {
            save(table, group.id, ContentValues().apply {
                put("end_time", group.end)
                put("duration_ms", group.end - group.start)
                put("volume", group.volume)
                put("db", group.db)
            })
            if (activeId != null && activeId in group.duplicates) survivor = group.id
            for (ids in group.duplicates.chunked(500)) {
                val clause = ids.joinToString(",", "IN (", ")") { "?" }
                val args = ids.map { it.toString() }.toTypedArray()
                if (table == "wear_sessions") {
                    val parent = ContentValues().apply { put("wear_id", group.id) }
                    for (child in listOf("music_sessions", "track_plays")) {
                        writableDatabase.update(child, parent, "wear_id $clause", args)
                    }
                }
                check(writableDatabase.delete(table, "id $clause", args) == ids.size)
            }
        }
        return survivor
    }

    internal fun databaseBytes(): Long {
        val path = readableDatabase.path
        return listOf("", "-wal", "-shm").sumOf { File(path + it).length() }
    }

    fun checkpointAndCompactDb(): Long {
        val db = writableDatabase
        if (db.inTransaction()) return databaseBytes()
        fun tryCheckpoint() {
            runCatching {
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            }
        }
        tryCheckpoint()
        runCatching { db.execSQL("VACUUM") }
        tryCheckpoint()
        return databaseBytes()
    }
}

internal class SessionGroup(
    val id: Long, private val parent: String, val start: Long, var end: Long,
    private var weight: Long, var volume: Float, var db: Float, private val pkg: String?
) {
    val duplicates = mutableListOf<Long>()

    fun merge(next: SessionGroup, maxGapMs: Long): Boolean {
        if (next.parent != parent || next.pkg != pkg || next.start < start || next.start - end > maxGapMs) return false
        // Gaps count toward the timer but carry no volume samples.
        val total = weight + next.weight
        if (total > 0) {
            volume = ((volume.toDouble() * weight + next.volume.toDouble() * next.weight) / total).toFloat()
            db = ((db.toDouble() * weight + next.db.toDouble() * next.weight) / total).toFloat()
        }
        weight = total
        end = maxOf(end, next.end)
        duplicates.add(next.id)
        return true
    }
}
