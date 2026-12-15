package com.earstats.app.data

import android.content.Context

class EarStatsPrefs(context: Context) {
    private val p = context.getSharedPreferences("earstats_prefs", Context.MODE_PRIVATE)
    companion object {
        private val originalMusicPackages = setOf("com.netease.cloudmusic", "com.tencent.qqmusic", "com.luna.music", "com.kugou.android", "com.kuwo.player", "com.apple.android.music", "com.spotify.music", "com.google.android.apps.youtube.music", "com.salt.music", "com.maxmpz.audioplayer", "com.hiby.music", "com.miui.player", "com.heytap.music", "com.huawei.music", "fm.xiami.main", "com.foobar2000.foobar2000", "app.revanced.android.apps.youtube.music")
        val defaultMusicPackages = originalMusicPackages + setOf(
            "tv.danmaku.bili", "com.tencent.karaoke", "com.soundcloud.android", "com.aspiro.tidal",
            "com.amazon.mp3", "com.ximalaya.ting.android", "com.dragon.read", "com.kugou.android.lite",
            "cn.kuwo.player"
        )
    }
    init {
        // Upgrade untouched defaults once, keeping manually selected players intact.
        if (!p.getBoolean("expanded_music_defaults", false)) {
            val saved = p.getStringSet("music_app_packages", null)
            p.edit().apply {
                if (saved == null || saved == originalMusicPackages) putStringSet("music_app_packages", defaultMusicPackages)
                putBoolean("expanded_music_defaults", true)
            }.apply()
        }
    }
    var activeSessionDeviceId: String?
        get() = p.getString("active_session_device_id", null)
        set(value) { p.edit().putString("active_session_device_id", value).apply() }
    var activeSessionWearId: Long
        get() = p.getLong("active_session_wear_id", 0L)
        set(value) { p.edit().putLong("active_session_wear_id", value).apply() }
    var activeSessionLastHeartbeatMs: Long
        get() = p.getLong("active_session_heartbeat", 0L)
        set(value) { p.edit().putLong("active_session_heartbeat", value).apply() }
    var activeSessionCleanDisconnect: Boolean
        get() = p.getBoolean("active_session_clean_disconnect", true)
        set(value) { p.edit().putBoolean("active_session_clean_disconnect", value).apply() }

    internal fun saveSessionCheckpoint(wear: WearSession?, at: Long, clean: Boolean) {
        p.edit().apply {
            if (wear != null) {
                putString("active_session_device_id", wear.deviceId)
                putLong("active_session_wear_id", wear.id)
            }
            putLong("active_session_heartbeat", at)
            putBoolean("active_session_clean_disconnect", clean)
        }.apply()
    }

    var musicAppPackages: Set<String>
        get() = p.getStringSet("music_app_packages", defaultMusicPackages)!!.toSet()
        set(value) { p.edit().putStringSet("music_app_packages", value.toSet()).apply() }
    var todaySummarySubtitle: String
        get() = p.getString("today_summary_subtitle", "今日佩戴 0min · 听歌 0min").orEmpty()
        set(value) { p.edit().putString("today_summary_subtitle", value).apply() }
    fun settings() = AppSettingsState(p.getBoolean("show_in_system_settings",true), SettingsMountTarget.values().find { it.name == p.getString("settings_mount_target","BOTH") } ?: SettingsMountTarget.BOTH, p.getBoolean("hide_launcher_icon",false), ThemeMode.values().find { it.name == p.getString("theme_mode","SYSTEM") } ?: ThemeMode.SYSTEM, p.getBoolean("use_xposed_system_collector",true), p.getBoolean("background_service_enabled",true), p.getBoolean("track_all_media_as_music",false), p.getBoolean("demo_mode_enabled",false), p.getFloat("animation_speed",0.75f).coerceIn(0.4f,1.5f), p.getBoolean("onboarding_completed",false))
    fun save(s: AppSettingsState) { p.edit().putBoolean("show_in_system_settings",s.showInSystemSettings).putString("settings_mount_target",s.settingsMountTarget.name).putBoolean("hide_launcher_icon",s.hideLauncherIcon).putString("theme_mode",s.themeMode.name).putBoolean("use_xposed_system_collector",s.useXposedSystemCollector).putBoolean("background_service_enabled",s.backgroundServiceEnabled).putBoolean("track_all_media_as_music",s.trackAllMediaAsMusic).putBoolean("demo_mode_enabled",s.demoModeEnabled).putFloat("animation_speed",s.animationSpeed.coerceIn(0.4f,1.5f)).putBoolean("onboarding_completed",s.onboardingCompleted).apply() }
}
