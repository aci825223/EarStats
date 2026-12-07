package com.earstats.app.tracking

import android.app.*
import android.bluetooth.*
import android.content.*
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import com.earstats.app.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.android.asCoroutineDispatcher
import android.content.SharedPreferences

class HeadphoneMonitorService:Service() {
    companion object { const val ACTION_XPOSED_EVENT="com.earstats.app.ACTION_XPOSED_EVENT";private const val CHANNEL="earstats_monitor"
        fun start(context:Context){ val i=Intent(context,HeadphoneMonitorService::class.java);if(Build.VERSION.SDK_INT>=26) context.startForegroundService(i) else context.startService(i) }
    }
    private val worker=HandlerThread("EarStats-monitor");private lateinit var handler:Handler;private lateinit var scope:CoroutineScope
    private lateinit var audio:AudioManager;private lateinit var repo:EarStatsRepository
    private var ticker:Job?=null;private var bluetooth:BluetoothDevice?=null;private var battery:Int?=null
    private var hookDevice:HeadphoneDevice?=null;private var hookPackage:String?=null;private var hookPlaying:Boolean?=null;private var hookVolume:Float?=null;private var lastEvent=0L
    private var playbackMedia:Boolean?=null;private var currentId:String?=null
    private val prefListener=SharedPreferences.OnSharedPreferenceChangeListener { _,key -> if(key in setOf("background_service_enabled","use_xposed_system_collector","track_all_media_as_music","music_app_packages"))handler.post { refresh() } }
    private val deviceCallback=object:AudioDeviceCallback(){override fun onAudioDevicesAdded(addedDevices:Array<AudioDeviceInfo>){refresh()};override fun onAudioDevicesRemoved(removedDevices:Array<AudioDeviceInfo>){refresh()} }
    private val playback=object:AudioManager.AudioPlaybackCallback(){override fun onPlaybackConfigChanged(configs:MutableList<AudioPlaybackConfiguration>){playbackMedia=configs.any { it.audioAttributes.usage==AudioAttributes.USAGE_MEDIA };refresh()} }
    private fun allowed()=Build.VERSION.SDK_INT<31 || checkSelfPermission("android.permission.BLUETOOTH_CONNECT")==PackageManager.PERMISSION_GRANTED
    private val btReceiver=object:BroadcastReceiver(){override fun onReceive(context:Context,i:Intent){if(!allowed())return;val d=i.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        when(i.action){BluetoothDevice.ACTION_ACL_DISCONNECTED->if(bluetooth==d){bluetooth=null;battery=null};BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED->if(i.getIntExtra(BluetoothProfile.EXTRA_STATE,-1)==BluetoothProfile.STATE_CONNECTED)bluetooth=d else if(bluetooth==d)bluetooth=null;BluetoothDevice.ACTION_ACL_CONNECTED->if(runCatching { d.bluetoothClass?.majorDeviceClass==BluetoothClass.Device.Major.AUDIO_VIDEO }.getOrDefault(false))bluetooth=d};battery=bluetooth?.let { readBattery(it) };refresh()} }
    private fun readBattery(d:BluetoothDevice)=if(!allowed())null else runCatching { (BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int).takeIf { it in 0..100 } }.getOrNull()
    private val hooks=object:BroadcastReceiver(){override fun onReceive(context:Context,i:Intent){if(!repo.prefs.settings().useXposedSystemCollector)return;val now=System.currentTimeMillis();val stamp=i.getLongExtra("timestamp",now).coerceAtMost(now);if(stamp<lastEvent || stamp<now-60000)return
        val pkg=i.getStringExtra("package_name");val type=i.getStringExtra("event_type")?.lowercase() ?: return
        when(type){"connected","connect","device_connected","headphone_connected"->{val id=i.getStringExtra("device_id")?.takeIf { it.isNotBlank() } ?: return;val kind=DeviceType.values().find { it.name.equals(i.getStringExtra("device_type"),true) } ?: DeviceType.UNKNOWN;hookDevice=model("hook:$id",i.getStringExtra("device_name") ?: id,kind,stamp)}
            "disconnect","disconnected","device_disconnected","headphone_disconnected"->{val id=i.getStringExtra("device_id");if(id!=null && hookDevice?.deviceId!="hook:$id")return;hookDevice=null;hookPlaying=null;hookPackage=null;hookVolume=null}
            "music_start","music_started","playback_start","playback_started"->{hookPackage=pkg;hookPlaying=true}
            "music_stop","music_stopped","playback_stop","playback_stopped"->{hookPackage=null;hookPlaying=false}
            "track_metadata" -> {
                if (pkg.isNullOrBlank()) return
                lastEvent = stamp
                MediaTrackTracker.updateFromXposed(NowPlayingTrack(
                    title = i.getStringExtra("track_title").orEmpty(), artist = i.getStringExtra("track_artist").orEmpty(),
                    album = i.getStringExtra("track_album").orEmpty(), packageName = pkg, appLabel = MusicAppClassifier.label(pkg),
                    isPlaying = i.getBooleanExtra("is_playing", false), updatedAt = stamp))
                return
            }
            "volume","volume_changed"->Unit
            else->return }
        hookVolume=(i.extras?.get("volume_percent") as? Number)?.toFloat()?.takeIf { it.isFinite() }?.coerceIn(0f,100f);lastEvent=stamp;refresh(stamp)} }
    override fun onCreate(){super.onCreate();val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val builder=if(Build.VERSION.SDK_INT>=26){nm.createNotificationChannel(NotificationChannel(CHANNEL,"耳机时长记录",NotificationManager.IMPORTANCE_LOW).apply { setSound(null,null);enableVibration(false) });Notification.Builder(this,CHANNEL)}else Notification.Builder(this)
        val notification = builder.setSmallIcon(android.R.drawable.ic_lock_silent_mode_off).setContentTitle("耳机时长记录").setContentText("正在监测耳机连接和播放状态").setOngoing(true).setOnlyAlertOnce(true).build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                val fgsType = if (allowed()) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                startForeground(317, notification, fgsType)
            } else {
                startForeground(317, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
            return
        }
        worker.start();handler=Handler(worker.looper);scope=CoroutineScope(SupervisorJob()+handler.asCoroutineDispatcher());audio=getSystemService(AUDIO_SERVICE) as AudioManager
        handler.post { repo=EarStatsRepository.getInstance(this);if(!repo.prefs.settings().backgroundServiceEnabled){stopSelf();return@post};audio.registerAudioDeviceCallback(deviceCallback,handler);if(Build.VERSION.SDK_INT>=26)runCatching { audio.registerAudioPlaybackCallback(playback,handler) }
            scope.launch { MediaTrackTracker.currentTrack.collect { handler.post { if (scope.isActive) refresh() } } }
            val filter=IntentFilter().apply { addAction(BluetoothDevice.ACTION_ACL_CONNECTED);addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED) };if(Build.VERSION.SDK_INT>=33){registerReceiver(hooks,IntentFilter(ACTION_XPOSED_EVENT),null,handler,Context.RECEIVER_NOT_EXPORTED);registerReceiver(btReceiver,filter,null,handler,Context.RECEIVER_EXPORTED)}else {registerReceiver(hooks,IntentFilter(ACTION_XPOSED_EVENT),null,handler);registerReceiver(btReceiver,filter,null,handler)};refresh() }
    }
    private fun model(id:String,name:String,type:DeviceType,t:Long)=HeadphoneDevice(id,name,null,type,when(type){DeviceType.WIRED->DeviceIconKey.EARPODS;DeviceType.OVER_EAR->DeviceIconKey.OVER_EAR;else->DeviceIconKey.BUDS_CASE},"",t,t)
    private fun output(t:Long):HeadphoneDevice? {val outputs=audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.isSink && it.type in setOf(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,AudioDeviceInfo.TYPE_BLUETOOTH_SCO,AudioDeviceInfo.TYPE_BLE_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADSET,AudioDeviceInfo.TYPE_WIRED_HEADPHONES,AudioDeviceInfo.TYPE_USB_HEADSET,AudioDeviceInfo.TYPE_USB_DEVICE) };val route=outputs.firstOrNull() ?: return null;val bt=route.type in setOf(7,8,26);val name=route.productName.toString().ifBlank { if(bt) "蓝牙耳机" else "有线耳机" };val address=if(Build.VERSION.SDK_INT>=28)runCatching { route.address }.getOrNull() else null;return model("audio:${if(bt) "bt" else route.type.toString()}:${address?.takeIf { it.isNotBlank() } ?: name}",name,if(bt) DeviceType.UNKNOWN else DeviceType.WIRED,t) }
    private fun refresh(stamp:Long=System.currentTimeMillis()){val settings=repo.prefs.settings();if(!settings.backgroundServiceEnabled){stopSelf();return};if(!settings.useXposedSystemCollector){hookDevice=null;hookPackage=null;hookVolume=null;hookPlaying=null;MediaTrackTracker.updateFromXposed(null)};val device=hookDevice ?: output(stamp);val was=currentId;currentId=device?.deviceId;if(was!=null && currentId!=was){hookPlaying=null;hookPackage=null;hookVolume=null};val osPlaying=audio.isMusicActive && playbackMedia!=false;val playing=hookPlaying ?: osPlaying;val pkg=hookPackage
        val track=if(device!=null && playing && MusicAppClassifier.qualifies(pkg,repo.prefs))pkg.orEmpty() else null;val v=hookVolume ?: AudioVolumeEstimator.percent(audio);if(device!=null || was!=null) repo.sample(device,track,v,AudioVolumeEstimator.estimatedDb(v),if(device?.deviceType==DeviceType.WIRED)null else battery,device?.originalName.orEmpty(),if(hookDevice!=null || hookPlaying!=null)"xposed" else "android",stamp)
        if(device==null){ticker?.cancel();ticker=null}else if(ticker==null)ticker=scope.launch { while(isActive){delay(15000);bluetooth?.let { battery=readBattery(it) };refresh()} }
    }
    override fun onStartCommand(intent:Intent?,flags:Int,startId:Int)=START_STICKY
    override fun onBind(intent:Intent?):IBinder?=null
    override fun onDestroy(){if(::handler.isInitialized) handler.post { scope.cancel();runCatching { unregisterReceiver(btReceiver) };runCatching { unregisterReceiver(hooks) };runCatching { audio.unregisterAudioDeviceCallback(deviceCallback) };if(Build.VERSION.SDK_INT>=26)runCatching { audio.unregisterAudioPlaybackCallback(playback) };if(currentId!=null && ::repo.isInitialized)repo.sample(null,null,0f,0f,null,"","android");worker.quitSafely() };super.onDestroy()}
}
