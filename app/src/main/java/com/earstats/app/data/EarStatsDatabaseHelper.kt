package com.earstats.app.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class EarStatsDatabaseHelper(context: Context): SQLiteOpenHelper(context,"earstats.db",null,1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onConfigure(db: SQLiteDatabase) { db.setForeignKeyConstraintsEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE devices(device_id TEXT PRIMARY KEY,original_name TEXT NOT NULL,custom_name TEXT,device_type TEXT NOT NULL,icon_key TEXT NOT NULL,vendor_info TEXT NOT NULL,first_seen INTEGER NOT NULL,last_seen INTEGER NOT NULL,is_demo INTEGER NOT NULL)")
        val common = "id INTEGER PRIMARY KEY,device_id TEXT NOT NULL REFERENCES devices(device_id) ON DELETE CASCADE,start_time INTEGER NOT NULL,end_time INTEGER NOT NULL,duration_ms INTEGER NOT NULL,volume REAL NOT NULL,db REAL NOT NULL,source TEXT NOT NULL,is_demo INTEGER NOT NULL"
        db.execSQL("CREATE TABLE wear_sessions($common)")
        db.execSQL("CREATE TABLE music_sessions($common,wear_id INTEGER REFERENCES wear_sessions(id) ON DELETE CASCADE,package_name TEXT NOT NULL,category TEXT NOT NULL)")
        for(t in listOf("wear_sessions","music_sessions")) for(c in listOf("device_id","start_time")) db.execSQL("CREATE INDEX ${t}_$c ON $t($c)")
    }
    override fun onUpgrade(db: SQLiteDatabase,oldVersion: Int,newVersion: Int) { error("Unsupported migration $oldVersion -> $newVersion") }
    fun <T> transaction(block: ()->T): T { val db=writableDatabase; db.beginTransaction(); try { return block().also { db.setTransactionSuccessful() } } finally { db.endTransaction() } }
    fun hasDemo() = readableDatabase.rawQuery("SELECT 1 FROM devices WHERE is_demo=1 LIMIT 1",null).use { it.moveToFirst() }
    private fun <T> rows(t:String,demo:Boolean,map:(Cursor)->T): List<T> = readableDatabase.rawQuery("SELECT * FROM $t" + (if(demo) "" else " WHERE is_demo=0"),null).use { c -> buildList { while(c.moveToNext()) add(map(c)) } }
    fun devices(includeDemo:Boolean=true) = rows("devices",includeDemo) { c -> HeadphoneDevice(c.getString(0),c.getString(1),c.getString(2),DeviceType.valueOf(c.getString(3)),DeviceIconKey.valueOf(c.getString(4)),c.getString(5),c.getLong(6),c.getLong(7),c.getInt(8)!=0) }
    fun wearSessions(includeDemo:Boolean=true) = rows("wear_sessions",includeDemo) { c -> WearSession(c.getLong(0),c.getString(1),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0) }
    fun musicSessions(includeDemo:Boolean=true) = rows("music_sessions",includeDemo) { c -> MusicSession(c.getLong(0),c.getString(1),if(c.isNull(9)) null else c.getLong(9),c.getString(10),c.getString(11),c.getLong(2),c.getLong(3),c.getLong(4),c.getFloat(5),c.getFloat(6),c.getString(7),c.getInt(8)!=0) }
    fun saveDevice(d:HeadphoneDevice) { val v=ContentValues().apply { put("device_id",d.deviceId);put("original_name",d.originalName);put("custom_name",d.customName);put("device_type",d.deviceType.name);put("icon_key",d.iconKey.name);put("vendor_info",d.vendorInfo);put("first_seen",d.firstSeenAt);put("last_seen",d.lastSeenAt);put("is_demo",d.isDemo) }; transaction { if(writableDatabase.update("devices",v,"device_id=?",arrayOf(d.deviceId))==0) writableDatabase.insertOrThrow("devices",null,v) } }
    private fun values(device:String,start:Long,end:Long,ms:Long,vol:Float,db:Float,source:String,demo:Boolean)=ContentValues().apply { put("device_id",device);put("start_time",start);put("end_time",end);put("duration_ms",ms);put("volume",vol);put("db",db);put("source",source);put("is_demo",demo) }
    private fun save(t:String,id:Long,v:ContentValues):Long { if(id<=0) return writableDatabase.insertOrThrow(t,null,v); check(writableDatabase.update(t,v,"id=?",arrayOf(id.toString()))==1);return id }
    fun saveWear(s:WearSession)=save("wear_sessions",s.id,values(s.deviceId,s.startTime,s.endTime,s.durationMs,s.avgVolumePercent,s.estimatedDb,s.source,s.isDemo))
    fun saveMusic(s:MusicSession)=save("music_sessions",s.id,values(s.deviceId,s.startTime,s.endTime,s.durationMs,s.avgVolumePercent,s.estimatedDb,s.source,s.isDemo).apply { put("wear_id",s.wearSessionId);put("category",s.category);put("package_name",s.packageName) })
    fun deleteDevice(id:String)=writableDatabase.delete("devices","device_id=?",arrayOf(id))
    fun deleteWear(id:Long)=writableDatabase.delete("wear_sessions","id=?",arrayOf(id.toString()))
    fun deleteMusic(id:Long)=writableDatabase.delete("music_sessions","id=?",arrayOf(id.toString()))
}
