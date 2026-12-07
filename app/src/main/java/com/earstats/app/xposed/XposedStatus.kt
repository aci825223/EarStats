package com.earstats.app.xposed

object XposedStatus {
    @JvmStatic fun isModuleActive(): Boolean = false
    @JvmStatic fun hookVersion(): String = "1.0.0"
}
