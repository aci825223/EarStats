package com.earstats.app.xposed

import android.content.Context
import android.media.MediaMetadata
import android.media.session.PlaybackState
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import de.robv.android.xposed.*
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam
import java.util.concurrent.*

internal object SystemAudioHook {
    private val provider = Uri.parse("content://com.earstats.app.provider")
    private val worker = ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, ArrayBlockingQueue<Runnable>(32), { task -> Thread(task, "EarStats-audio").apply { isDaemon = true } }, ThreadPoolExecutor.DiscardPolicy())
    // Accessed exclusively by worker. A failed provider read is cached as disabled.
    private var refreshAt = 0L
    private var enabled = false
    private var context: Context? = null
    private val recent = LinkedHashMap<String, Pair<String, Long>>()

    fun install(lp: LoadPackageParam) {
        for ((owner, name) in listOf("PlaybackActivityMonitor" to "playerEvent", "AudioService" to "setWiredDeviceConnectionState", "AudioDeviceBroker" to "setWiredDeviceConnectionState")) runCatching {
            val cls = XposedHelpers.findClass("com.android.server.audio.$owner", lp.classLoader)
            XposedBridge.hookAllMethods(cls, name, object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    try {
                        if (param.hasThrowable()) return
                        val args = param.args
                        val playback = name == "playerEvent"
                        val first = args.getOrNull(0) as? Int ?: return // Unknown/OEM signature.
                        val state = args.getOrNull(1) as? Int ?: return
                        val type = if (playback) when (state) { 2 -> "playback_started"; 3 -> "playback_paused"; 4 -> "playback_stopped"; else -> return } else {
                            if (first !in listOf(4, 8)) return // AUDIO_DEVICE_OUT_WIRED_{HEADSET,HEADPHONE}
                            when (state) { 0 -> "device_disconnected"; 1 -> "device_connected"; else -> return }
                        }
                        val address = if (playback) null else args.getOrNull(2) as? String
                        val label = if (playback) null else args.getOrNull(3) as? String
                        val timestamp = System.currentTimeMillis()
                        worker.execute { runCatching {
                            val now = SystemClock.elapsedRealtime()
                            if (now >= refreshAt) {
                                refreshAt = now + 60_000
                                enabled = false
                                if (context == null) {
                                    val at = XposedHelpers.findClass("android.app.ActivityThread", lp.classLoader)
                                    val thread = XposedHelpers.callStaticMethod(at, "currentActivityThread")
                                    context = XposedHelpers.callMethod(thread, "getSystemContext") as? Context
                                }
                                enabled = context?.contentResolver?.call(provider, "get_config", null, null)?.getBoolean("use_xposed_system_collector") == true
                            }
                            if (!enabled) return@runCatching
                            val key = "$playback:$first:${address.orEmpty()}"
                            val last = recent[key]
                            if (last?.first == type && now - last.second < 400) return@runCatching
                            recent.remove(key)
                            if (recent.size >= 64) recent.remove(recent.keys.first())
                            recent[key] = type to now
                            context?.contentResolver?.call(provider, "record_xposed_event", null, Bundle().apply {
                                putString("event_type", type); putLong("timestamp", timestamp)
                                if (!playback) { putString("device_type", "WIRED"); putString("device_id", address); putString("device_name", label) }
                            })
                        }; Unit }
                    } catch (_: Throwable) { /* Never interrupt an audio service call. */ }
                }
            })
        }
        installMediaSessionHook(lp)
    }

    private fun installMediaSessionHook(lp: LoadPackageParam) {
        val cls = runCatching {
            XposedHelpers.findClass("com.android.server.media.MediaSessionRecord", lp.classLoader)
        }.getOrNull() ?: return
        for (methodName in listOf("setMetadata", "updateMetadata", "setPlaybackState", "pushMetadataUpdate")) {
            runCatching {
                XposedBridge.hookAllMethods(cls, methodName, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        try {
                            if (param.hasThrowable()) return
                            val rec = param.thisObject ?: return
                            val pkg = (runCatching { XposedHelpers.callMethod(rec, "getPackageName") }.getOrNull()
                                ?: runCatching { XposedHelpers.getObjectField(rec, "mPackageName") }.getOrNull()) as? String ?: return
                            val meta = (runCatching { XposedHelpers.getObjectField(rec, "mMetadata") }.getOrNull()
                                ?: param.args.firstOrNull { it is MediaMetadata }) as? MediaMetadata ?: return
                            val title = (meta.getString(MediaMetadata.METADATA_KEY_TITLE)
                                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))?.trim().orEmpty()
                            if (title.isBlank()) return
                            val artist = (meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
                                ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                                ?: meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE))?.trim().orEmpty()
                            val album = meta.getString(MediaMetadata.METADATA_KEY_ALBUM)?.trim().orEmpty()
                            val state = (runCatching { XposedHelpers.getObjectField(rec, "mPlaybackState") }.getOrNull()
                                ?: param.args.firstOrNull { it is PlaybackState }) as? PlaybackState
                            val isPlaying = state?.state == PlaybackState.STATE_PLAYING
                            val timestamp = System.currentTimeMillis()
                            worker.execute {
                                runCatching {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now >= refreshAt) {
                                        refreshAt = now + 60_000
                                        enabled = false
                                        if (context == null) {
                                            val at = XposedHelpers.findClass("android.app.ActivityThread", lp.classLoader)
                                            val thread = XposedHelpers.callStaticMethod(at, "currentActivityThread")
                                            context = XposedHelpers.callMethod(thread, "getSystemContext") as? Context
                                        }
                                        enabled = context?.contentResolver?.call(provider, "get_config", null, null)?.getBoolean("use_xposed_system_collector") == true
                                    }
                                    if (!enabled) return@runCatching
                                    val key = "track:$pkg"
                                    val sig = "$title|$artist|$isPlaying"
                                    val last = recent[key]
                                    if (last?.first == sig && now - last.second < 1500) return@runCatching
                                    recent.remove(key)
                                    if (recent.size >= 64) recent.remove(recent.keys.first())
                                    recent[key] = sig to now
                                    context?.contentResolver?.call(provider, "record_xposed_event", null, Bundle().apply {
                                        putString("event_type", "track_metadata")
                                        putString("package_name", pkg)
                                        putString("track_title", title)
                                        putString("track_artist", artist)
                                        putString("track_album", album)
                                        putBoolean("is_playing", isPlaying)
                                        putLong("timestamp", timestamp)
                                    })
                                }
                            }
                        } catch (_: Throwable) { /* Never interrupt MediaSessionRecord. */ }
                    }
                })
            }
        }
    }
}
