package com.earstats.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.util.Log
import com.earstats.app.data.EarStatsRepository
import com.earstats.app.diagnostics.DiagLog
import com.earstats.app.tracking.HeadphoneMonitorService
import kotlinx.coroutines.*

class EarStatsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DiagLog.init(this)
        DiagLog.log("App", "EarStatsApp onCreate")
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            // getInstance performs the idempotent initial demo seed.
            if (EarStatsRepository.getInstance(this@EarStatsApp).prefs.settings().backgroundServiceEnabled)
                applyMonitorSetting(this@EarStatsApp, true)
        }
    }
}

internal fun applyMonitorSetting(context: Context, enabled: Boolean) {
    if (!enabled) { context.stopService(Intent(context, HeadphoneMonitorService::class.java)); return }
    try { HeadphoneMonitorService.start(context) }
    catch (e: IllegalStateException) { Log.w("EarStats", "Foreground start unavailable", e) }
    catch (e: SecurityException) { Log.w("EarStats", "Monitor permission unavailable", e) }
}
