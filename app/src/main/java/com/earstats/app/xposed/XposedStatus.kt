package com.earstats.app.xposed

object XposedStatus {
    // Non-constant fallback prevents R8 from constant-folding call sites before LSPosed hooks it.
    @JvmStatic fun isModuleActive(): Boolean = System.getProperty("earstats.xposed.active") == "true"
    @JvmStatic fun hookVersion(): String = "1.0.0"
}
