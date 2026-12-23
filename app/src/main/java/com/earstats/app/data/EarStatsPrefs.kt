package com.earstats.app.data

import android.content.Context
import com.earstats.app.features.NightDriftCandidate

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

    var earRestSnoozeUntilMs: Long
        get() = p.getLong("ear_rest_snooze_until_ms", 0L)
        set(value) { p.edit().putLong("ear_rest_snooze_until_ms", value).apply() }

    var earRestDismissedSessionStartMs: Long
        get() = p.getLong("ear_rest_dismissed_session_start_ms", 0L)
        set(value) { p.edit().putLong("ear_rest_dismissed_session_start_ms", value).apply() }

    fun saveNightDriftCandidate(candidate: NightDriftCandidate) {
        p.edit()
            .putLong("nd_wear_id", candidate.wearSessionId)
            .putString("nd_device_id", candidate.deviceId)
            .putString("nd_device_name", candidate.deviceName)
            .putLong("nd_start_ms", candidate.sessionStartMs)
            .putLong("nd_docked_ms", candidate.dockedAtMs)
            .putLong("nd_detected_ms", candidate.detectedAtMs)
            .putLong("nd_duration_ms", candidate.nightDurationMs)
            .putInt("nd_track_count", candidate.trackCount)
            .apply()
    }

    fun loadNightDriftCandidate(): NightDriftCandidate? {
        val id = p.getLong("nd_wear_id", 0L)
        if (id <= 0L) return null
        val devId = p.getString("nd_device_id", null) ?: return null
        val devName = p.getString("nd_device_name", null) ?: return null
        val start = p.getLong("nd_start_ms", 0L)
        val docked = p.getLong("nd_docked_ms", 0L)
        val detected = p.getLong("nd_detected_ms", 0L)
        val duration = p.getLong("nd_duration_ms", 0L)
        val tracks = p.getInt("nd_track_count", 0)
        if (start <= 0L || docked < start) return null
        return NightDriftCandidate(id, devId, devName, start, docked, detected, duration, tracks)
    }

    fun clearNightDriftCandidate() {
        p.edit()
            .remove("nd_wear_id")
            .remove("nd_device_id")
            .remove("nd_device_name")
            .remove("nd_start_ms")
            .remove("nd_docked_ms")
            .remove("nd_detected_ms")
            .remove("nd_duration_ms")
            .remove("nd_track_count")
            .apply()
    }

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
    fun settings() = AppSettingsState(
        showInSystemSettings = p.getBoolean("show_in_system_settings", true),
        settingsMountTarget = SettingsMountTarget.values().find { it.name == p.getString("settings_mount_target", "BOTH") } ?: SettingsMountTarget.BOTH,
        hideLauncherIcon = p.getBoolean("hide_launcher_icon", false),
        themeMode = ThemeMode.values().find { it.name == p.getString("theme_mode", "SYSTEM") } ?: ThemeMode.SYSTEM,
        useXposedSystemCollector = p.getBoolean("use_xposed_system_collector", true),
        backgroundServiceEnabled = p.getBoolean("background_service_enabled", true),
        trackAllMediaAsMusic = p.getBoolean("track_all_media_as_music", false),
        demoModeEnabled = p.getBoolean("demo_mode_enabled", false),
        animationSpeed = p.getFloat("animation_speed", 0.75f).coerceIn(0.4f, 1.5f),
        onboardingCompleted = p.getBoolean("onboarding_completed", false),
        liveNotificationRichStyle = p.getBoolean("live_notification_rich_style", true),
        earRestIntervalMinutes = p.getInt("ear_rest_interval_minutes", 0).let { if (it in setOf(0, 45, 60, 90)) it else 0 },
        notificationVisualizerStyle = NotificationVisualizerStyle.entries.find {
            it.name == p.getString("notification_visualizer_style", NotificationVisualizerStyle.MOONLIT_TIDE.name)
        } ?: NotificationVisualizerStyle.MOONLIT_TIDE,
        appThemeStyle = AppThemeStyle.entries.find {
            it.name == p.getString("app_theme_style", AppThemeStyle.CLASSIC.name)
        } ?: AppThemeStyle.CLASSIC
    )
    fun save(s: AppSettingsState) {
        p.edit()
            .putBoolean("show_in_system_settings", s.showInSystemSettings)
            .putString("settings_mount_target", s.settingsMountTarget.name)
            .putBoolean("hide_launcher_icon", s.hideLauncherIcon)
            .putString("theme_mode", s.themeMode.name)
            .putBoolean("use_xposed_system_collector", s.useXposedSystemCollector)
            .putBoolean("background_service_enabled", s.backgroundServiceEnabled)
            .putBoolean("track_all_media_as_music", s.trackAllMediaAsMusic)
            .putBoolean("demo_mode_enabled", s.demoModeEnabled)
            .putFloat("animation_speed", s.animationSpeed.coerceIn(0.4f, 1.5f))
            .putBoolean("onboarding_completed", s.onboardingCompleted)
            .putBoolean("live_notification_rich_style", s.liveNotificationRichStyle)
            .putInt("ear_rest_interval_minutes", s.earRestIntervalMinutes)
            .putString("notification_visualizer_style", s.notificationVisualizerStyle.name)
            .putString("app_theme_style", s.appThemeStyle.name)
            .apply()
    }
}
