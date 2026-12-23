package com.earstats.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.earstats.app.applyMonitorSetting
import com.earstats.app.data.*
import com.earstats.app.features.EarEcho
import com.earstats.app.features.EarRestController
import com.earstats.app.features.EarRestPhase
import com.earstats.app.features.EarRestState
import com.earstats.app.features.EarRestStatus
import com.earstats.app.features.NightDriftCandidate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class MainUiState(val settings: AppSettingsState, val selectedTab: Int = 0,
    val metricMode: MetricMode = MetricMode.WEAR, val period: StatsPeriod = StatsPeriod.YEAR,
    val periodOffset: Int = 0, val selectedDeviceId: String? = null,
    val activeState: ActiveConnectionState = ActiveConnectionState(false), val todaySummary: TodaySummary? = null,
    val personalRecords: PersonalRecords? = null, val periodStats: PeriodStats? = null,
    val allDevices: List<HeadphoneDevice> = emptyList(), val deviceDetailStats: DeviceDetailStats? = null,
    val moodSummary: MoodSummary? = null,
    val devicesMetricMode: MetricMode = MetricMode.WEAR,
    val devicesOverview: List<DeviceOverviewItem> = emptyList(),
    val deviceDetailPeriod: StatsPeriod = StatsPeriod.WEEK,
    val deviceDetailOffset: Int = 0,
    val deviceDetailMetricMode: MetricMode = MetricMode.WEAR,
    val devicePeriodDetailStats: DevicePeriodDetailStats? = null,
    val storageBytes: Long = 0L,
    val recentTracks: List<TrackPlay> = emptyList(),
    val earEcho: EarEcho? = null,
    val nightDriftCandidate: NightDriftCandidate? = null,
    val earRestStatus: EarRestStatus = EarRestStatus(EarRestPhase.OFF, 0L, 0L, 0f))

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repo = viewModelScope.async(Dispatchers.IO) { EarStatsRepository.getInstance(application) }
    private val initial = MainUiState(EarStatsPrefs(application).settings())
    private data class Query(val mode: MetricMode = MetricMode.WEAR, val period: StatsPeriod = StatsPeriod.YEAR,
        val offset: Int = 0, val id: String? = null,
        val devicesMode: MetricMode = MetricMode.WEAR, val detailPeriod: StatsPeriod = StatsPeriod.WEEK,
        val detailOffset: Int = 0, val detailMode: MetricMode = MetricMode.WEAR)
    private val query = MutableStateFlow(Query())
    private val tab = MutableStateFlow(0)
    private val refresh = MutableStateFlow(0L)
    private val writeLock = Mutex()
    private data class HeavySnapshot(
        val settings: AppSettingsState,
        val query: Query,
        val stats: StatsAggregator,
        val personalRecords: PersonalRecords?,
        val periodStats: PeriodStats?,
        val moodSummary: MoodSummary?,
        val allDevices: List<HeadphoneDevice>,
        val deviceDetailStats: DeviceDetailStats?,
        val devicesOverview: List<DeviceOverviewItem>,
        val devicePeriodDetailStats: DevicePeriodDetailStats?,
        val storageBytes: Long,
        val earEcho: EarEcho?,
        val nightDriftCandidate: NightDriftCandidate?
    )

    private val snapshots = flow {
        val r = repo.await()
        val heavyFlow = combine(query, refresh, r.changeTick) { q, _, _ ->
            val stats = r.analytics()
            HeavySnapshot(
                settings = r.prefs.settings(),
                query = q,
                stats = stats,
                personalRecords = stats.personalRecords(q.mode),
                periodStats = stats.periodStats(q.period, q.mode, q.offset),
                moodSummary = r.moodSummary(),
                allDevices = r.devices(),
                deviceDetailStats = q.id?.let(stats::deviceDetailStats),
                devicesOverview = stats.deviceOverviewStats(),
                devicePeriodDetailStats = q.id?.let { stats.devicePeriodDetailStats(it, q.detailPeriod, q.detailMode, q.detailOffset) },
                storageBytes = r.currentStorageBytes(),
                earEcho = r.earEchoForToday(),
                nightDriftCandidate = r.nightDriftCandidate()
            )
        }
        emitAll(combine(heavyFlow, r.activeState) { h, active ->
            val q = h.query
            val curSettings = h.settings
            val (restStatus, _) = EarRestController.evaluate(
                isConnected = active.isConnected,
                sessionStartMs = active.wearStartTime,
                nowMs = System.currentTimeMillis(),
                intervalMinutes = curSettings.earRestIntervalMinutes,
                currentTrack = active.currentTrack,
                snoozeUntilMs = r.prefs.earRestSnoozeUntilMs,
                dismissedSessionStartMs = r.prefs.earRestDismissedSessionStartMs,
                prevState = EarRestState()
            )
            MainUiState(
                settings = curSettings,
                metricMode = q.mode,
                period = q.period,
                periodOffset = q.offset,
                selectedDeviceId = q.id,
                activeState = active,
                todaySummary = h.stats.todaySummary(active),
                personalRecords = h.personalRecords,
                periodStats = h.periodStats,
                moodSummary = h.moodSummary,
                allDevices = h.allDevices,
                deviceDetailStats = h.deviceDetailStats,
                devicesMetricMode = q.devicesMode,
                devicesOverview = h.devicesOverview,
                deviceDetailPeriod = q.detailPeriod,
                deviceDetailOffset = q.detailOffset,
                deviceDetailMetricMode = q.detailMode,
                devicePeriodDetailStats = h.devicePeriodDetailStats,
                storageBytes = h.storageBytes,
                recentTracks = r.recentTracks(active.device?.deviceId, limit = 8),
                earEcho = h.earEcho,
                nightDriftCandidate = h.nightDriftCandidate,
                earRestStatus = restStatus
            )
        })
    }.flowOn(Dispatchers.IO)
    val uiState: StateFlow<MainUiState> = snapshots.onStart { emit(initial) }.combine(tab) { s,t -> s.copy(selectedTab=t) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initial)

    fun selectMood(mood: MoodType) = mutate { it.setManualMood(mood) }
    fun selectTab(index: Int) { tab.value=index.coerceIn(0,3) }
    fun setMetricMode(mode: MetricMode) { query.update { it.copy(mode=mode) } }
    fun setPeriod(period: StatsPeriod) { query.update { it.copy(period=period,offset=0) } }
    fun shiftPeriodOffset(delta: Int) { query.update { if(it.period==StatsPeriod.ALL) it else it.copy(offset=(it.offset.toLong()+delta).coerceIn(-1000,0).toInt()) } }
    fun setDevicesMetricMode(mode: MetricMode) { query.update { it.copy(devicesMode = mode) } }
    fun openDeviceDetail(deviceId: String) {
        query.update { it.copy(id = deviceId, detailOffset = 0, detailMode = it.devicesMode) }
    }
    fun setDeviceDetailPeriod(period: StatsPeriod) {
        query.update { it.copy(detailPeriod = period, detailOffset = 0) }
    }
    fun shiftDeviceDetailOffset(delta: Int) {
        query.update {
            if (it.detailPeriod == StatsPeriod.ALL) it
            else it.copy(detailOffset = (it.detailOffset.toLong() + delta).coerceIn(-1000, 0).toInt())
        }
    }
    fun setDeviceDetailMetricMode(mode: MetricMode) { query.update { it.copy(detailMode = mode) } }
    fun closeDeviceDetail() { query.update { it.copy(id=null) } }
    private fun mutate(block: (EarStatsRepository)->Unit) { viewModelScope.launch { writeLock.withLock { withContext(Dispatchers.IO) { block(repo.await()) } } } }
    fun updateDeviceInfo(deviceId: String, customName: String?, iconKey: DeviceIconKey) = mutate { it.updateDevice(deviceId,customName,iconKey) }
    fun updateDeviceProfile(
        deviceId: String, customName: String?, iconKey: DeviceIconKey, deviceType: DeviceType,
        accentColorHex: String?, customPhotoPath: String?,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val saved = writeLock.withLock {
                withContext(Dispatchers.IO) {
                    runCatching {
                        val r = repo.await()
                        val oldPhoto = r.devices().firstOrNull { it.deviceId == deviceId }?.customPhotoPath
                        r.updateDeviceProfile(deviceId, customName, iconKey, deviceType, accentColorHex, customPhotoPath)
                        if (!oldPhoto.isNullOrBlank() && oldPhoto != customPhotoPath) {
                            com.earstats.app.ui.components.DevicePhotoStore.deletePhotoBlocking(oldPhoto)
                        }
                        true
                    }.getOrDefault(false)
                }
            }
            onResult?.invoke(saved)
        }
    }
    fun updateDeviceAccentColor(
        deviceId: String,
        accentColorHex: String?,
        onResult: ((Boolean) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val saved = writeLock.withLock {
                withContext(Dispatchers.IO) {
                    runCatching {
                        repo.await().updateDeviceAccentColor(deviceId, accentColorHex)
                    }.getOrDefault(false)
                }
            }
            onResult?.invoke(saved)
        }
    }
    private fun setting(change: AppSettingsState.()->AppSettingsState) = mutate { it.updateSettings(it.prefs.settings().change()) }
    fun updateShowInSystemSettings(enabled: Boolean) = setting { copy(showInSystemSettings=enabled) }
    fun updateSettingsMountTarget(target: SettingsMountTarget) = setting { copy(settingsMountTarget=target) }
    fun updateHideLauncherIcon(hidden: Boolean) = setting { copy(hideLauncherIcon=hidden) }
    fun updateThemeMode(mode: ThemeMode) = setting { copy(themeMode=mode) }
    fun updateAppThemeStyle(style: AppThemeStyle) = setting { copy(appThemeStyle = style) }
    fun updateUseXposedSystemCollector(enabled: Boolean) = setting { copy(useXposedSystemCollector=enabled) }
    fun updateBackgroundServiceEnabled(enabled: Boolean) = mutate {
        it.updateSettings(it.prefs.settings().copy(backgroundServiceEnabled=enabled)); applyMonitorSetting(getApplication(),enabled)
    }
    fun updateTrackAllMediaAsMusic(enabled: Boolean) = setting { copy(trackAllMediaAsMusic=enabled) }
    fun updateDemoModeEnabled(enabled: Boolean) = mutate { it.setDemoModeEnabled(enabled) }
    fun updateLiveNotificationRichStyle(enabled: Boolean) = setting { copy(liveNotificationRichStyle = enabled) }
    fun updateNotificationVisualizerStyle(style: NotificationVisualizerStyle) = setting { copy(notificationVisualizerStyle = style) }
    fun updateEarRestIntervalMinutes(minutes: Int) = mutate {
        val valid = if (minutes in setOf(0, 45, 60, 90)) minutes else 0
        it.prefs.earRestSnoozeUntilMs = 0L
        it.prefs.earRestDismissedSessionStartMs = 0L
        it.updateSettings(it.prefs.settings().copy(earRestIntervalMinutes = valid))
    }
    fun confirmNightDrift(candidate: NightDriftCandidate, onDone: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val ok = writeLock.withLock {
                withContext(Dispatchers.IO) { repo.await().confirmNightDriftDock(candidate) }
            }
            onDone(ok)
        }
    }
    fun dismissNightDrift() = mutate { it.dismissNightDriftCandidate() }
    fun updateAnimationSpeed(speed: Float) = setting { copy(animationSpeed = speed.coerceIn(0.4f, 1.5f)) }
    fun completeOnboarding() = setting { copy(onboardingCompleted = true) }
    fun restartOnboarding() = setting { copy(onboardingCompleted = false) }
    fun refreshNow() { refresh.update { it+1 } }
    fun compactStorage(onResult: (Result<StorageMaintenanceResult>) -> Unit) {
        viewModelScope.launch {
            val result = runCatching {
                writeLock.withLock {
                    withContext(Dispatchers.IO) { repo.await().compactStorageNow() }
                }
            }
            onResult(result)
        }
    }
    fun exportDeviceSummaryText(deviceId: String): String {
        val stats = uiState.value.devicePeriodDetailStats?.takeIf { it.device.deviceId == deviceId }
            ?: return "EarStats · 暂无设备统计"
        fun duration(ms: Long) = when {
            ms >= 3_600_000 -> "${ms / 3_600_000} 小时 ${ms / 60_000 % 60} 分钟"
            ms >= 60_000 -> "${ms / 60_000} 分钟"
            else -> "${ms / 1_000} 秒"
        }
        val mode = if (stats.metricMode == MetricMode.WEAR) "佩戴" else "听歌"
        return buildString {
            appendLine("EarStats · ${stats.device.displayName}")
            appendLine(stats.periodLabel)
            appendLine("本期佩戴 ${duration(stats.periodWearMs)} · 听歌 ${duration(stats.periodMusicMs)}")
            appendLine("累计佩戴 ${duration(stats.lifetimeWearMs)} · 听歌 ${duration(stats.lifetimeMusicMs)}")
            appendLine("$mode ${stats.sessionCount} 次 · 活跃 ${stats.activeDaysCount} 天")
            if (stats.validVolumeMs > 0) {
                appendLine("估算平均音量 %.1f dB · 低于 85 dB 的时长占 %.1f%%".format(stats.avgVolumeDb, stats.safeVolumePercent))
            } else appendLine("暂无音量记录")
            if (stats.peakHourRangeLabel.isNotEmpty()) appendLine("${mode}高峰 ${stats.peakHourRangeLabel}")
            stats.topTracks.firstOrNull()?.let {
                appendLine("本期最常听《${it.title}》" + if (it.artist.isBlank()) "" else " · ${it.artist}")
            }
        }.trimEnd()
    }

    fun exportSummaryText(): String = uiState.value.run {
        val s = periodStats ?: return@run "EarStats · 暂无统计"
        val mode = if(metricMode==MetricMode.WEAR) "佩戴" else "听歌"
        "EarStats · ${s.periodLabel}\n$mode ${s.totalDurationMs/3600000}h ${s.totalDurationMs/60000%60}min\n有记录 ${s.recordedDaysCount} 天"
    }
}
