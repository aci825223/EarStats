package com.earstats.app.xposed

import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

class XposedEntry : IXposedHookLoadPackage {
    override fun handleLoadPackage(lpparam: LoadPackageParam) {
        when (lpparam.packageName) {
            "com.earstats.app" -> XposedHelpers.findAndHookMethod("com.earstats.app.xposed.XposedStatus", lpparam.classLoader, "isModuleActive", XC_MethodReplacement.returnConstant(true))
            "com.android.settings" -> SettingsEntryHook.install(lpparam)
            "android" -> if (lpparam.processName == "android" || lpparam.processName == "system_server") SystemAudioHook.install(lpparam)
        }
    }
}
