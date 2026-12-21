package com.earstats.app.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.PowerManager
import com.earstats.app.R
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.DeviceIdentityResolver
import com.earstats.app.data.DeviceType
import com.earstats.app.data.EarStatsRepository
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.NowPlayingTrack
import com.earstats.app.diagnostics.DiagLog
import com.earstats.app.features.EarRestController
import com.earstats.app.features.EarRestPhase
import com.earstats.app.features.EarRestState
import com.earstats.app.features.EarRestStatus
import com.earstats.app.features.NightDriftDetector
import com.earstats.app.features.NightDriftTrackerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class HeadphoneMonitorService : Service() {
    companion object {
        const val ACTION_XPOSED_EVENT = "com.earstats.app.ACTION_XPOSED_EVENT"
        private const val CHANNEL = "earstats_monitor"
        private const val CHANNEL_REST = "earstats_ear_rest"
        private const val NOTIF_ID_LIVE = 317
        private const val NOTIF_ID_REST = 318

        fun start(context: Context) {
            val i = Intent(context, HeadphoneMonitorService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(i) else context.startService(i)
        }
    }

    private val worker = HandlerThread("EarStats-monitor")
    private lateinit var handler: Handler
    private lateinit var scope: CoroutineScope
    private lateinit var audio: AudioManager
    private lateinit var repo: EarStatsRepository
    private var sharedPrefs: SharedPreferences? = null
    private var ticker: Job? = null
    private var bluetooth: BluetoothDevice? = null
    private var battery: Int? = null
    private var hookDevice: HeadphoneDevice? = null
    private var hookPackage: String? = null
    private var hookPlaying: Boolean? = null
    private var hookVolume: Float? = null
    private var lastEvent = 0L
    private var playbackMedia: Boolean? = null
    private var currentId: String? = null
    private var earRestState = EarRestState()
    private var nightDriftState = NightDriftTrackerState()
    private var lastNotificationFingerprint: String? = null

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in setOf(
                "background_service_enabled",
                "use_xposed_system_collector",
                "track_all_media_as_music",
                "music_app_packages",
                "live_notification_rich_style",
                "notification_visualizer_style",
                "ear_rest_interval_minutes",
                "ear_rest_snooze_until_ms",
                "ear_rest_dismissed_session_start_ms"
            )
        ) {
            handler.post { refresh() }
        }
    }

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<AudioDeviceInfo>) {
            refresh()
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<AudioDeviceInfo>) {
            refresh()
        }
    }

    private val playback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            playbackMedia = configs.any { it.audioAttributes.usage == AudioAttributes.USAGE_MEDIA }
            refresh()
        }
    }

    private fun allowed() =
        Build.VERSION.SDK_INT < 31 ||
            checkSelfPermission("android.permission.BLUETOOTH_CONNECT") == PackageManager.PERMISSION_GRANTED

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, i: Intent) {
            if (!allowed()) return
            val d = if (Build.VERSION.SDK_INT >= 33) {
                i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
            } ?: return
            when (i.action) {
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> if (bluetooth == d) {
                    bluetooth = null
                    battery = null
                }

                BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ->
                    if (i.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED) {
                        bluetooth = d
                    } else if (bluetooth == d) {
                        bluetooth = null
                        battery = null
                    }

                BluetoothDevice.ACTION_ACL_CONNECTED ->
                    if (runCatching { d.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO }
                            .getOrDefault(false)
                    ) {
                        bluetooth = d
                    }
            }
            battery = bluetooth?.let { readBattery(it) }
            refresh()
        }
    }

    private fun readBattery(d: BluetoothDevice): Int? =
        if (!allowed()) null else runCatching {
            (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int).takeIf { it in 0..100 }
        }.getOrNull()

    private val hooks = object : BroadcastReceiver() {
        override fun onReceive(context: Context, i: Intent) {
            if (!repo.prefs.settings().useXposedSystemCollector) return
            val now = System.currentTimeMillis()
            val stamp = i.getLongExtra("timestamp", now).coerceAtMost(now)
            if (stamp < lastEvent || stamp < now - 60_000L) return
            val pkg = i.getStringExtra("package_name")
            val type = i.getStringExtra("event_type")?.lowercase() ?: return
            when (type) {
                "connected", "connect", "device_connected", "headphone_connected" -> {
                    val rawId = i.getStringExtra("device_id")?.takeIf { it.isNotBlank() } ?: return
                    val rawName = i.getStringExtra("device_name").orEmpty().ifBlank { rawId }
                    val explicitKind = DeviceType.entries.find {
                        it.name.equals(i.getStringExtra("device_type"), true)
                    }
                    val isBt = explicitKind != DeviceType.WIRED
                    val norm = DeviceIdentityResolver.normalizeBluetoothName(rawName)
                    val (inferredType, iconKey) = DeviceIdentityResolver.inferDeviceTypeAndIcon(norm, isBt, isUsb = false)
                    val kind = explicitKind?.takeUnless { it == DeviceType.UNKNOWN } ?: inferredType
                    val canonicalId = if (isBt) {
                        DeviceIdentityResolver.canonicalBluetoothId(norm, rawId.takeIf { DeviceIdentityResolver.isValidMac(it) })
                    } else {
                        DeviceIdentityResolver.canonicalWiredId(norm, isUsb = false)
                    }
                    val vendorMac = DeviceIdentityResolver.mergeVendorMacs("", rawId)
                    hookDevice = HeadphoneDevice(canonicalId, norm.ifBlank { rawName }, null, kind, iconKey, vendorMac, stamp, stamp)
                }

                "disconnect", "disconnected", "device_disconnected", "headphone_disconnected" -> {
                    hookDevice = null
                    hookPlaying = null
                    hookPackage = null
                    hookVolume = null
                }

                "music_start", "music_started", "playback_start", "playback_started" -> {
                    hookPackage = pkg
                    hookPlaying = true
                }

                "music_stop", "music_stopped", "playback_stop", "playback_stopped" -> {
                    hookPackage = null
                    hookPlaying = false
                }

                "track_metadata" -> {
                    if (pkg.isNullOrBlank()) return
                    lastEvent = stamp
                    MediaTrackTracker.updateFromXposed(
                        NowPlayingTrack(
                            title = i.getStringExtra("track_title").orEmpty(),
                            artist = i.getStringExtra("track_artist").orEmpty(),
                            album = i.getStringExtra("track_album").orEmpty(),
                            packageName = pkg,
                            appLabel = MusicAppClassifier.label(pkg, this@HeadphoneMonitorService),
                            isPlaying = i.getBooleanExtra("is_playing", false),
                            updatedAt = stamp
                        )
                    )
                    return
                }

                "volume", "volume_changed" -> Unit
                else -> return
            }
            hookVolume = if (i.hasExtra("volume_percent")) {
                i.getFloatExtra("volume_percent", Float.NaN)
                    .takeIf { it.isFinite() }
                    ?: i.getDoubleExtra("volume_percent", Double.NaN).takeIf { it.isFinite() }?.toFloat()
                    ?: i.getIntExtra("volume_percent", -1).takeIf { it >= 0 }?.toFloat()
            } else {
                null
            }?.coerceIn(0f, 100f)
            lastEvent = stamp
            refresh(stamp)
        }
    }

    override fun onCreate() {
        super.onCreate()
        DiagLog.log("Monitor", "HeadphoneMonitorService onCreate")
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val builder = if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "耳机实时状态栏", NotificationManager.IMPORTANCE_LOW).apply {
                    setSound(null, null)
                    enableVibration(false)
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_REST, "听息 · 护耳休息提醒", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    enableVibration(true)
                }
            )
            Notification.Builder(this, CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        val notification = builder
            .setSmallIcon(R.drawable.ic_stat_earstats)
            .setContentTitle("耳迹 · 后台监测中")
            .setContentText("戴上耳机后自动展示实时佩戴卡片")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val fgsType = if (allowed()) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                }
                startForeground(NOTIF_ID_LIVE, notification, fgsType)
            } else {
                startForeground(NOTIF_ID_LIVE, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
            return
        }
        EarStatsMediaListenerService.requestRebindIfGranted(this)
        worker.start()
        handler = Handler(worker.looper)
        scope = CoroutineScope(SupervisorJob() + handler.asCoroutineDispatcher())
        audio = getSystemService(AUDIO_SERVICE) as AudioManager
        handler.post {
            repo = EarStatsRepository.getInstance(this)
            if (!repo.prefs.settings().backgroundServiceEnabled) {
                stopSelf()
                return@post
            }
            sharedPrefs = getSharedPreferences("earstats_prefs", Context.MODE_PRIVATE).also {
                it.registerOnSharedPreferenceChangeListener(prefListener)
            }
            audio.registerAudioDeviceCallback(deviceCallback, handler)
            if (Build.VERSION.SDK_INT >= 26) runCatching { audio.registerAudioPlaybackCallback(playback, handler) }
            scope.launch {
                MediaTrackTracker.currentTrack.collect {
                    handler.post { if (scope.isActive) refresh() }
                }
            }
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(hooks, IntentFilter(ACTION_XPOSED_EVENT), null, handler, Context.RECEIVER_NOT_EXPORTED)
                registerReceiver(btReceiver, filter, null, handler, Context.RECEIVER_EXPORTED)
            } else {
                registerReceiver(hooks, IntentFilter(ACTION_XPOSED_EVENT), null, handler)
                registerReceiver(btReceiver, filter, null, handler)
            }
            refresh()
        }
    }

    private fun output(t: Long): HeadphoneDevice? {
        val supportedTypes = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_USB_DEVICE
        )
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { it.isSink && it.type in supportedTypes }
            .sortedBy { DeviceIdentityResolver.routePriority(it.type) }
        val route = outputs.firstOrNull() ?: return null
        val btTypes = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLE_HEADSET
        )
        val isBt = route.type in btTypes
        val isUsb = route.type == AudioDeviceInfo.TYPE_USB_HEADSET || route.type == AudioDeviceInfo.TYPE_USB_DEVICE
        val rawName = route.productName?.toString().orEmpty().trim()
        val normalizedName = DeviceIdentityResolver.normalizeBluetoothName(rawName)
            .ifBlank { if (isBt) "蓝牙耳机" else if (isUsb) "USB-C 耳机" else "有线耳机" }

        // Collect all valid MAC addresses belonging to this physical Bluetooth headset (A2DP + BLE + L/R buds)
        var vendorInfo = ""
        var primaryMac: String? = null
        val routeHasRealName = !DeviceIdentityResolver.isGenericDeviceName(normalizedName)
        if (isBt && Build.VERSION.SDK_INT >= 28) {
            for (candidate in outputs) {
                if (candidate.type !in btTypes) continue
                val candNorm = DeviceIdentityResolver.normalizeBluetoothName(candidate.productName?.toString())
                val sameLogicalDevice = candidate === route ||
                    (routeHasRealName && !DeviceIdentityResolver.isGenericDeviceName(candNorm) &&
                        candNorm.equals(normalizedName, ignoreCase = true))
                if (sameLogicalDevice) {
                    val addr = runCatching { candidate.address }.getOrNull()
                    if (DeviceIdentityResolver.isValidMac(addr)) {
                        if (primaryMac == null) primaryMac = addr
                        vendorInfo = DeviceIdentityResolver.mergeVendorMacs(vendorInfo, addr)
                    }
                }
            }
            if (allowed()) {
                val btAddr = runCatching { bluetooth?.address }.getOrNull()
                val btName = runCatching { bluetooth?.name }.getOrNull()
                val btNorm = DeviceIdentityResolver.normalizeBluetoothName(btName)
                val btMatches = routeHasRealName && !DeviceIdentityResolver.isGenericDeviceName(btNorm) &&
                    btNorm.equals(normalizedName, ignoreCase = true)
                if (DeviceIdentityResolver.isValidMac(btAddr) && (btMatches || primaryMac == null && !routeHasRealName)) {
                    if (primaryMac == null) primaryMac = btAddr
                    vendorInfo = DeviceIdentityResolver.mergeVendorMacs(vendorInfo, btAddr)
                }
            }
        }

        val canonicalId = if (isBt) {
            DeviceIdentityResolver.canonicalBluetoothId(normalizedName, primaryMac)
        } else {
            DeviceIdentityResolver.canonicalWiredId(normalizedName, isUsb)
        }
        val (deviceType, iconKey) = DeviceIdentityResolver.inferDeviceTypeAndIcon(normalizedName, isBt, isUsb)
        return HeadphoneDevice(
            deviceId = canonicalId,
            originalName = normalizedName,
            customName = null,
            deviceType = deviceType,
            iconKey = iconKey,
            vendorInfo = vendorInfo,
            firstSeenAt = t,
            lastSeenAt = t
        )
    }

    private fun refresh(stamp: Long = System.currentTimeMillis()) {
        val settings = repo.prefs.settings()
        if (!settings.backgroundServiceEnabled) {
            stopSelf()
            return
        }
        if (!settings.useXposedSystemCollector) {
            hookDevice = null
            hookPackage = null
            hookVolume = null
            hookPlaying = null
            MediaTrackTracker.updateFromXposed(null)
        }
        // Belt-and-suspenders active MediaSession poll so song recognition works reliably on HyperOS/Android
        EarStatsMediaListenerService.pollActiveSessions(this)
        val audioActive = audio.isMusicActive && playbackMedia != false
        val currentTrack = MediaTrackTracker.effectiveTrack(audioActive = audioActive)
        val device = hookDevice ?: output(stamp)
        val was = currentId
        currentId = device?.deviceId
        if (currentId != was) {
            DiagLog.log(
                "Monitor",
                "device change: ${was ?: "none"} -> ${currentId ?: "none"} name=${device?.originalName ?: "-"} type=${device?.deviceType ?: "-"}"
            )
        }
        if (was != null && currentId != was) {
            hookPlaying = null
            hookPackage = null
            hookVolume = null
        }
        val osPlaying = audioActive || (currentTrack?.isPlaying == true)
        val playing = hookPlaying ?: osPlaying
        val pkg = hookPackage ?: currentTrack?.packageName
        val trackPkg = if (device != null && playing && MusicAppClassifier.qualifies(pkg, repo.prefs)) {
            pkg.orEmpty()
        } else null
        val qualifiedTrack = currentTrack?.takeIf {
            device != null && playing && MusicAppClassifier.qualifies(it.packageName, repo.prefs)
        }
        val v = hookVolume ?: AudioVolumeEstimator.percent(audio)
        if (device != null || was != null) {
            repo.sample(
                device = device,
                playingPackage = trackPkg,
                volume = v,
                dbLevel = AudioVolumeEstimator.estimatedDb(v),
                battery = if (device?.deviceType == DeviceType.WIRED) null else battery,
                route = device?.originalName.orEmpty(),
                source = if (hookDevice != null || hookPlaying != null) "xposed" else "android",
                at = stamp,
                currentTrack = qualifiedTrack,
                cleanDisconnect = true
            )
        }

        // 1. Evaluate 「听息 · 歌毕轻歇」 ear-rest state machine
        val activeState = repo.activeState.value
        val (restStatus, nextRestState) = EarRestController.evaluate(
            isConnected = activeState.isConnected,
            sessionStartMs = activeState.wearStartTime,
            nowMs = stamp,
            intervalMinutes = settings.earRestIntervalMinutes,
            currentTrack = activeState.currentTrack,
            snoozeUntilMs = repo.prefs.earRestSnoozeUntilMs,
            dismissedSessionStartMs = repo.prefs.earRestDismissedSessionStartMs,
            prevState = earRestState
        )
        earRestState = nextRestState
        if (restStatus.shouldNotifyNow) {
            postEarRestReminder(restStatus.elapsedMs)
        }

        // 2. Evaluate 「夜航靠岸」 night sleep-drift detector
        val pm = getSystemService(PowerManager::class.java)
        val screenInteractive = pm?.isInteractive ?: true
        val (driftCandidate, nextDriftState) = NightDriftDetector.evaluate(
            isConnected = activeState.isConnected,
            isScreenInteractive = screenInteractive,
            isPlayingMusic = activeState.isPlayingMusic,
            wearSessionId = repo.currentWearSessionId(),
            deviceId = activeState.device?.deviceId.orEmpty(),
            deviceName = activeState.device?.displayName.orEmpty(),
            sessionStartMs = activeState.wearStartTime,
            trackCount = repo.currentSessionTrackCount(),
            nowMs = stamp,
            prevState = nightDriftState
        )
        nightDriftState = nextDriftState
        if (driftCandidate != null) {
            repo.recordNightDriftCandidate(driftCandidate)
        }

        // 3. Refresh flagship persistent live notification (deduped by fingerprint; zero spam)
        updateLiveNotification(
            activeState = activeState,
            restStatus = restStatus,
            richStyle = settings.liveNotificationRichStyle,
            visualizerStyle = settings.notificationVisualizerStyle,
            nowMs = stamp
        )

        if (device == null) {
            ticker?.cancel()
            ticker = null
        } else if (ticker == null) {
            ticker = scope.launch {
                while (isActive) {
                    delay(15_000L)
                    bluetooth?.let { battery = readBattery(it) }
                    refresh()
                }
            }
        }
    }

    private fun updateLiveNotification(
        activeState: com.earstats.app.data.ActiveConnectionState,
        restStatus: EarRestStatus,
        richStyle: Boolean,
        visualizerStyle: com.earstats.app.data.NotificationVisualizerStyle,
        nowMs: Long
    ) {
        runCatching {
            val today = repo.todaySummary()
            val hasRecent = repo.recentTracks(activeState.device?.deviceId, limit = 1).isNotEmpty()
            val model = LiveNotificationModel(
                active = activeState,
                todayWearMs = today.todayWearMs,
                todayMusicMs = today.todayMusicMs,
                timelineSegments = today.timelineSegments,
                hasRecentTracks = hasRecent,
                earRestProgress = if (restStatus.phase == EarRestPhase.OFF) 0f else restStatus.progress,
                earRestPending = restStatus.phase == EarRestPhase.PENDING_SONG_END,
                richStyle = richStyle,
                visualizerStyle = visualizerStyle
            )
            val fp = LiveNotificationRenderer.buildFingerprint(this, model, nowMs)
            if (fp == lastNotificationFingerprint) return
            lastNotificationFingerprint = fp
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID_LIVE, LiveNotificationRenderer.build(this, CHANNEL, model, nowMs))
        }
    }

    private fun postEarRestReminder(elapsedMs: Long) {
        runCatching {
            val (title, body) = EarRestController.reminderCopy(elapsedMs)
            val snoozeIntent = PendingIntent.getService(
                this,
                201,
                Intent(this, HeadphoneMonitorService::class.java).apply { action = LiveNotificationRenderer.ACTION_REST_SNOOZE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val dismissIntent = PendingIntent.getService(
                this,
                202,
                Intent(this, HeadphoneMonitorService::class.java).apply { action = LiveNotificationRenderer.ACTION_REST_DISMISS },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(this, CHANNEL_REST)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(this)
            }
            @Suppress("DEPRECATION")
            val notif = builder
                .setSmallIcon(R.drawable.ic_stat_earstats)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .addAction(0, "稍后 15 分钟", snoozeIntent)
                .addAction(0, "本次不再提醒", dismissIntent)
                .build()
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIF_ID_REST, notif)
            DiagLog.log("EarRest", "reminder notified elapsedMin=${elapsedMs / 60_000L}")
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == LiveNotificationRenderer.ACTION_REST_SNOOZE || action == LiveNotificationRenderer.ACTION_REST_DISMISS) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(NOTIF_ID_REST)
            if (::handler.isInitialized) {
                handler.post {
                    if (!::repo.isInitialized) return@post
                    val now = System.currentTimeMillis()
                    if (action == LiveNotificationRenderer.ACTION_REST_SNOOZE) {
                        // Reset EarRestState so snooze takes effect rather than staying DISMISSED
                        earRestState = EarRestState()
                        repo.prefs.earRestSnoozeUntilMs = now + EarRestController.SNOOZE_DURATION_MS
                        DiagLog.log("EarRest", "snoozed 15m")
                    } else {
                        val start = repo.activeState.value.wearStartTime
                        if (start > 0L) repo.prefs.earRestDismissedSessionStartMs = start
                        DiagLog.log("EarRest", "dismissed for current session")
                    }
                    lastNotificationFingerprint = null
                    refresh(now)
                }
            }
        }
        return START_STICKY
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTaskRemoved(rootIntent: Intent?) {
        // User swiped the app away from recents: flush checkpoint to disk WITHOUT clearing currentId
        // or marking headphone unplugged, so real disconnects still register if the service survives,
        // and process kills still seamlessly resume the same WearSession!
        DiagLog.log("Monitor", "onTaskRemoved currentId=${currentId ?: "none"}")
        if (::handler.isInitialized) {
            handler.post {
                if (currentId != null && ::repo.isInitialized) {
                    repo.checkpointActiveSession()
                }
            }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        DiagLog.log("Monitor", "onDestroy currentId=${currentId ?: "none"}")
        if (::handler.isInitialized) {
            handler.post {
                scope.cancel()
                runCatching { sharedPrefs?.unregisterOnSharedPreferenceChangeListener(prefListener) }
                runCatching { unregisterReceiver(btReceiver) }
                runCatching { unregisterReceiver(hooks) }
                runCatching { audio.unregisterAudioDeviceCallback(deviceCallback) }
                if (Build.VERSION.SDK_INT >= 26) runCatching { audio.unregisterAudioPlaybackCallback(playback) }
                // Service destroyed by system/kill — preserve session continuity rather than fragmenting records
                if (currentId != null && ::repo.isInitialized) {
                    repo.sample(
                        device = null,
                        playingPackage = null,
                        volume = 0f,
                        dbLevel = 0f,
                        battery = null,
                        route = "",
                        source = "android",
                        cleanDisconnect = false
                    )
                }
                worker.quitSafely()
            }
        }
        super.onDestroy()
    }
}
