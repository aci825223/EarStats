package com.earstats.app.data

enum class MoodType(val label: String, val score: Int) {
    UPBEAT("雀跃", 5), CALM("松弛", 4), FOCUS("专注", 4), IDLE("发呆", 3), NIGHT_OWL("深夜", 2), OVERLOAD("告急", 1)
}
data class MoodEntry(val id: Long, val dateKey: String, val timestamp: Long, val mood: MoodType, val score: Int, val isManual: Boolean, val trackTitle: String = "", val trackArtist: String = "", val note: String = "")
data class MoodSnapshot(val mood: MoodType, val caption: String, val reason: String, val isManual: Boolean, val currentTrackLabel: String = "")
data class DailyMoodPoint(val dateKey: String, val shortLabel: String, val mood: MoodType?, val score: Int?, val isManual: Boolean, val trackTitle: String = "", val wearMs: Long = 0L, val musicMs: Long = 0L)
data class MoodSummary(val current: MoodSnapshot, val weekPoints: List<DailyMoodPoint>, val monthPoints: List<DailyMoodPoint>, val moodCounts30d: Map<MoodType, Int>, val avgScore7d: Float)

enum class DeviceType { TWS, OVER_EAR, WIRED, NECKBAND, UNKNOWN }
enum class DeviceIconKey { BUDS_CASE, AIRPODS_PRO, OVER_EAR, EARPODS, USB_C, OPEN_EAR_CLIP, NECKBAND }
enum class MetricMode { WEAR, MUSIC }
enum class StatsPeriod { WEEK, MONTH, YEAR, ALL }
enum class SettingsMountTarget { BOTH, BLUETOOTH, SOUND, HOME }
enum class ThemeMode { DARK, LIGHT, SYSTEM }
enum class AppThemeStyle(
    val label: String,
    val subtitle: String,
    val englishTag: String
) {
    CLASSIC("经典", "原有暗夜黑曜 / 暖瓷白液态玻璃", "Classic"),
    LUMEN("流光", "液态玻璃 · 晨昏暖光 · 浅色", "Lumen"),
    NOCTURNE("夜航", "暗色丝绒 · 霓光细线 · 深色", "Nocturne"),
    PAPER("纸本", "纸与墨 · 衬线书卷 · 浅色", "Paper")
}
enum class NotificationVisualizerStyle(
    val label: String,
    val subtitle: String,
    val englishTag: String
) {
    MOONLIT_TIDE("月汐", "三缕错相丝绸光弦，静帧如画", "Moonlit Tide"),
    ETHEREAL_STAFF("游弦", "五根流韵琴弦与暖光音符", "Ethereal Staff"),
    SILK_NOTES("琴雨", "极细银丝短弦双峰波浪", "Silk Notes"),
    AURORA_VEIL("声纱", "双弧丝绸交织折射薄纱", "Aurora Veil")
}

data class TimeOfDayShare(val label: String, val durationMs: Long, val sharePercent: Int)
data class DeviceAppShare(val packageName: String, val appLabel: String, val durationMs: Long, val sharePercent: Int)
data class DeviceOverviewItem(
    val device: HeadphoneDevice,
    val wearMs: Long,
    val musicMs: Long,
    val wearSharePercent: Float,
    val musicSharePercent: Float,
    val lastUsedAt: Long,
    val sessionCount: Int,
    val avgVolumeDb: Float,
    val safeVolumePercent: Float,
    val recordedDaysCount: Int
)

data class DevicePeriodDetailStats(
    val device: HeadphoneDevice,
    val period: StatsPeriod,
    val periodLabel: String,
    val periodOffset: Int,
    val metricMode: MetricMode,
    val lifetimeWearMs: Long,
    val lifetimeMusicMs: Long,
    val shareOfAllWearPercent: Float,
    val shareOfAllMusicPercent: Float,
    val firstUsedAt: Long,
    val lastUsedAt: Long,
    val firstUsedDateLabel: String,
    val lastUsedDateLabel: String,
    val spanDays: Int,
    val periodDurationMs: Long,
    val periodWearMs: Long,
    val periodMusicMs: Long,
    val previousPeriodDurationMs: Long?,
    val deltaVsPreviousMs: Long?,
    val deltaPercent: Int?,
    val trendPoints: List<BarChartPoint>,
    val previousTrendPoints: List<BarChartPoint>,
    val sessionCount: Int,
    val avgSessionMs: Long,
    val avgVolumeDb: Float,
    val maxVolumeDb: Float,
    val safeVolumeMs: Long,
    val validVolumeMs: Long,
    val safeVolumePercent: Float,
    val hourlyBuckets: List<HourlyBucket>,
    val peakHour: Int,
    val peakHourRangeLabel: String,
    val timeOfDayShares: List<TimeOfDayShare>,
    val peakTimeOfDay: TimeOfDayShare?,
    val weekdayBuckets: List<WeekdayBucket>,
    val peakWeekdayLabel: String,
    val peakWeekdaySharePercent: Int,
    val longestSessionMs: Long,
    val longestDayMs: Long,
    val longestStreakDays: Int,
    val activeDaysCount: Int,
    val topTracks: List<TopTrackStat>,
    val topApps: List<DeviceAppShare>,
    val recentSessions: List<TodaySessionItem>,
    val recentTracks: List<TrackPlay>
)

data class HeadphoneDevice(
    val deviceId: String, val originalName: String, val customName: String?,
    val deviceType: DeviceType, val iconKey: DeviceIconKey, val vendorInfo: String,
    val firstSeenAt: Long, val lastSeenAt: Long, val isDemo: Boolean = false,
    val accentColorHex: String? = null, val customPhotoPath: String? = null
) {
    val displayName: String get() = customName?.takeIf { it.isNotBlank() } ?: originalName
}
data class WearSession(val id: Long, val deviceId: String, val startTime: Long, val endTime: Long, val durationMs: Long, val avgVolumePercent: Float, val estimatedDb: Float, val source: String, val isDemo: Boolean = false)
data class MusicSession(val id: Long, val deviceId: String, val wearSessionId: Long?, val packageName: String, val category: String, val startTime: Long, val endTime: Long, val durationMs: Long, val avgVolumePercent: Float, val estimatedDb: Float, val source: String, val isDemo: Boolean = false)
data class NowPlayingTrack(val title: String, val artist: String, val album: String = "", val packageName: String = "", val appLabel: String = "", val isPlaying: Boolean = true, val updatedAt: Long = System.currentTimeMillis())
data class TrackPlay(val id: Long, val deviceId: String, val wearSessionId: Long?, val packageName: String, val title: String, val artist: String, val album: String, val startTime: Long, val endTime: Long, val durationMs: Long, val isDemo: Boolean = false)
data class TopTrackStat(val title: String, val artist: String, val album: String, val packageName: String, val appLabel: String, val playCount: Int, val totalDurationMs: Long, val lastPlayedAt: Long)
data class TopArtistStat(val artist: String, val trackCount: Int, val playCount: Int, val totalDurationMs: Long)
data class ActiveConnectionState(val isConnected: Boolean, val device: HeadphoneDevice? = null, val wearStartTime: Long = 0L, val isPlayingMusic: Boolean = false, val musicStartTime: Long = 0L, val activeAppName: String? = null, val batteryPercent: Int? = null, val currentVolumePercent: Float = 0f, val currentEstimatedDb: Float = 0f, val routeLabel: String = "", val currentTrack: NowPlayingTrack? = null)
data class TodaySummary(val activeState: ActiveConnectionState, val todayWearMs: Long, val todayMusicMs: Long, val avgDailyWearMs: Long, val avgDailyMusicMs: Long, val timelineSegments: List<TimelineSegment>, val todaySessions: List<TodaySessionItem>, val todayTracks: List<TrackPlay> = emptyList())
data class TimelineSegment(val startHourFraction: Float, val endHourFraction: Float, val isMusic: Boolean, val deviceName: String, val durationMs: Long)
data class TodaySessionItem(val id: Long, val deviceId: String, val deviceName: String, val iconKey: DeviceIconKey, val startTime: Long, val endTime: Long, val wearMs: Long, val musicMs: Long, val avgDb: Float, val appLabel: String?)
data class PersonalRecords(val longestDayMs: Long, val longestDayLabel: String, val longestSessionMs: Long, val longestSessionRange: String, val longestStreakDays: Int, val longestStreakRange: String, val longestMonthMs: Long, val longestMonthLabel: String, val mostUsedDevice: HeadphoneDevice?, val mostUsedDeviceMs: Long)
data class BarChartPoint(val label: String, val fullLabel: String, val durationMs: Long, val avgDb: Float, val sessionCount: Int)
data class DeviceUsageRank(val device: HeadphoneDevice, val durationMs: Long, val sharePercent: Float)
data class VolumeTrendPoint(val label: String, val avgDb: Float, val durationMs: Long)
data class HeatmapCell(val year: Int, val month: Int, val durationMs: Long, val intensity: Float)
data class HourlyBucket(val hour: Int, val durationMs: Long, val fractionOfPeak: Float)
data class WeekdayBucket(val dayOfWeek: Int, val label: String, val durationMs: Long, val fractionOfPeak: Float)
data class PeriodStats(val period: StatsPeriod, val periodLabel: String, val metricMode: MetricMode, val totalDurationMs: Long, val deltaVsPreviousMs: Long?, val deltaLabel: String, val barPoints: List<BarChartPoint>, val recordedDayAvgMs: Long, val recordedDaysCount: Int, val totalDaysInPeriod: Int, val miniDailyBars: List<Float>, val deviceRanks: List<DeviceUsageRank>, val avgVolumeDb: Float, val volumeTrend: List<VolumeTrendPoint>, val safeVolumeMs: Long, val validVolumeMs: Long, val safeVolumePercent: Float, val heatmapYears: List<Int>, val heatmapCells: List<HeatmapCell>, val totalRecordedDaysAllTime: Int, val longestStreakAllTime: Int, val hourlyBuckets: List<HourlyBucket>, val peakHour: Int, val peakPeriodLabel: String, val peakPeriodSharePercent: Int, val weekdayBuckets: List<WeekdayBucket>, val peakWeekdayLabel: String, val topTracks: List<TopTrackStat> = emptyList(), val topArtists: List<TopArtistStat> = emptyList(), val totalTrackPlays: Int = 0)
data class DeviceDetailStats(val device: HeadphoneDevice, val totalWearMs: Long, val totalMusicMs: Long, val shareOfAllWearPercent: Float, val shareOfAllMusicPercent: Float, val activeDateRangeLabel: String, val recordedDaysCount: Int, val sessionCount: Int, val avgSessionMs: Long, val longestSessionMs: Long, val avgVolumeDb: Float, val firstUsedDate: String, val firstUsedDurationMs: Long, val lastUsedDate: String, val lastUsedDurationMs: Long, val last30DaysTrend: List<BarChartPoint>, val recentSessions: List<TodaySessionItem>, val topTrack: TopTrackStat? = null, val recentTracks: List<TrackPlay> = emptyList())
data class AppSettingsState(
    val showInSystemSettings: Boolean,
    val settingsMountTarget: SettingsMountTarget,
    val hideLauncherIcon: Boolean,
    val themeMode: ThemeMode,
    val useXposedSystemCollector: Boolean,
    val backgroundServiceEnabled: Boolean,
    val trackAllMediaAsMusic: Boolean,
    val demoModeEnabled: Boolean = false,
    val animationSpeed: Float = 0.75f,
    val onboardingCompleted: Boolean = false,
    val liveNotificationRichStyle: Boolean = true,
    val earRestIntervalMinutes: Int = 0,
    val notificationVisualizerStyle: NotificationVisualizerStyle = NotificationVisualizerStyle.MOONLIT_TIDE,
    val appThemeStyle: AppThemeStyle = AppThemeStyle.CLASSIC
)
