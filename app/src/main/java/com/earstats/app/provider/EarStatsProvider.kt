package com.earstats.app.provider

import android.app.ActivityManager
import android.content.*
import android.database.Cursor
import android.net.Uri
import android.os.*
import org.json.JSONArray
import org.json.JSONObject

class EarStatsProvider : ContentProvider() {
    companion object { const val AUTHORITY = "com.earstats.app.provider" }
    override fun onCreate() = true
    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val ctx = context ?: return null
        val prefs = ctx.getSharedPreferences("earstats_prefs", Context.MODE_PRIVATE)
        return when (method) {
            "get_config" -> Bundle().apply {
                for (key in listOf("show_in_system_settings", "use_xposed_system_collector")) putBoolean(key, prefs.getBoolean(key, true))
                for ((key, default) in mapOf("settings_mount_target" to "BOTH", "settings_entry_title" to "耳机使用统计", "today_summary_subtitle" to "")) putString(key, prefs.getString(key, default))
            }
            "record_xposed_event" -> {
                val uid = Binder.getCallingUid()
                if (uid != Process.SYSTEM_UID && uid != Process.myUid() && uid != 0) throw SecurityException("Unauthorized event writer")
                val input = requireNotNull(extras)
                val clean = Bundle().apply {
                    putString("event_type", requireNotNull(input.getString("event_type")?.takeIf { it.isNotBlank() }).take(100))
                    for (key in listOf("device_id", "device_name", "device_type", "package_name")) input.getString(key)?.let { putString(key, it.take(256)) }
                    for (key in listOf("track_title", "track_artist", "track_album")) input.getString(key)?.let { putString(key, it.take(1024)) }
                    if (input.containsKey("is_playing")) putBoolean("is_playing", input.getBoolean("is_playing"))
                    if (input.containsKey("volume_percent")) putInt("volume_percent", input.getInt("volume_percent").coerceIn(-1,100))
                    putLong("timestamp", input.getLong("timestamp", System.currentTimeMillis()))
                }
                val token = Binder.clearCallingIdentity()
                try { deliver(ctx, clean) } finally { Binder.restoreCallingIdentity(token) }
                Bundle.EMPTY
            }
            else -> super.call(method, arg, extras)
        }
    }

    @Suppress("DEPRECATION")
    @Synchronized private fun deliver(ctx: Context, event: Bundle) {
        val service = ComponentName(ctx.packageName, "com.earstats.app.tracking.HeadphoneMonitorService")
        val awake = runCatching { ctx.getSystemService(ActivityManager::class.java)?.getRunningServices(Int.MAX_VALUE)?.any { it.service == service && it.started && it.pid != 0 } == true }.getOrDefault(false)
        if (!awake) {
            val prefs = ctx.getSharedPreferences("earstats_prefs", Context.MODE_PRIVATE)
            val log = runCatching { JSONArray(prefs.getString("xposed_pending_events", "[]")) }.getOrElse { JSONArray() }
            while (log.length() >= 32) log.remove(0)
            log.put(JSONObject().apply { event.keySet().forEach { put(it, event.get(it)) } })
            prefs.edit().putString("xposed_pending_events", log.toString()).apply()
            // A connectedDevice FGS needs a qualifying grant on Android 14+.
            if (Build.VERSION.SDK_INT < 34 || ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                try { ctx.startForegroundService(Intent().setComponent(service)) } catch (_: IllegalStateException) { /* background start restricted */ } catch (_: SecurityException) { /* grant revoked */ }
            }
        }
        ctx.sendBroadcast(Intent("com.earstats.app.ACTION_XPOSED_EVENT").setPackage(ctx.packageName).putExtras(event))
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}
