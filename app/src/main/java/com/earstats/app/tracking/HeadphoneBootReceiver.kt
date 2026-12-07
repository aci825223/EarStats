package com.earstats.app.tracking

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.earstats.app.data.EarStatsPrefs

class HeadphoneBootReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent){
        if(intent.action!=Intent.ACTION_BOOT_COMPLETED && intent.action!=Intent.ACTION_MY_PACKAGE_REPLACED)return
        if(EarStatsPrefs(context).settings().backgroundServiceEnabled) runCatching { HeadphoneMonitorService.start(context) }.onFailure { Log.w("EarStats","Monitor could not start from boot; retry when the app opens",it) }
    }
}
