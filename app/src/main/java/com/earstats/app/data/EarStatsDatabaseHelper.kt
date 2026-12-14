package com.earstats.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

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
    fun wearSessions(includeDemo:Boolean=true) = rows("wear_sessions",includeDemo) { c -> WearSession(c.getLong(0),c.getString(1),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0) }
    fun musicSessions(includeDemo:Boolean=true) = rows("music_sessions",includeDemo) { c -> MusicSession(c.getLong(0),c.getString(1),if(c.isNull(9)) null else c.getLong(9),c.getString(10),c.getString(11),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0) }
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
}
