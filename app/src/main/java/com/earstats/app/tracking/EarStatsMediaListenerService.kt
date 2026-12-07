package com.earstats.app.tracking

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.MediaMetadata.*
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import com.earstats.app.data.EarStatsPrefs
import com.earstats.app.data.NowPlayingTrack

class EarStatsMediaListenerService : NotificationListenerService() {
    companion object {
        fun isAccessGranted(context: Context): Boolean = runCatching {
            val component = ComponentName(context, EarStatsMediaListenerService::class.java)
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
        }.getOrDefault(false)
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var manager: MediaSessionManager? = null
    private var listener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val controllers = linkedMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()

    override fun onListenerConnected() {
        runCatching {
            super.onListenerConnected()
            reset()
            val service = getSystemService(MediaSessionManager::class.java) ?: return
            val component = ComponentName(this, EarStatsMediaListenerService::class.java)
            val changes = object : MediaSessionManager.OnActiveSessionsChangedListener {
                override fun onActiveSessionsChanged(list: MutableList<MediaController>?) {
                    if (listener === this) runCatching { attach(list.orEmpty()) }
                }
            }
            manager = service
            listener = changes
            runCatching { service.addOnActiveSessionsChangedListener(changes, component, main) }
            attach(service.getActiveSessions(component))
        }
    }

    private fun detach(token: MediaSession.Token) {
        controllers.remove(token)?.let { (controller, callback) -> runCatching { controller.unregisterCallback(callback) } }
    }

    private fun attach(list: List<MediaController>) {
        val tokens = list.map { it.sessionToken }
        controllers.keys.filterNot { it in tokens }.forEach(::detach)
        for (controller in list) runCatching {
            val token = controller.sessionToken
            if (token !in controllers) {
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                    override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                    override fun onSessionDestroyed() {
                        if (controllers[token]?.second === this) { detach(token); publish() }
                    }
                }
                controller.registerCallback(callback, main)
                controllers[token] = controller to callback
            }
        }
        publish()
    }

    private fun publish() {
        if (listener == null) return
        runCatching {
            val preferred = EarStatsPrefs(this).musicAppPackages
            val tracks = controllers.values.mapNotNull { (controller, _) -> runCatching {
                val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
                val metadata = controller.metadata
                fun text(vararg keys: String) = keys.asSequence().mapNotNull { metadata?.getText(it)?.toString()?.trim() }.firstOrNull { it.isNotEmpty() }.orEmpty()
                val title = text(METADATA_KEY_TITLE, METADATA_KEY_DISPLAY_TITLE)
                if (!playing || title.isBlank()) null else {
                    val pkg = controller.packageName
                    val label = MusicAppClassifier.label(pkg).takeUnless { it == pkg } ?: runCatching {
                        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                    }.getOrDefault(pkg)
                    NowPlayingTrack(title, text(METADATA_KEY_ARTIST, METADATA_KEY_ALBUM_ARTIST, METADATA_KEY_DISPLAY_SUBTITLE),
                        text(METADATA_KEY_ALBUM), pkg, label, playing)
                }
            }.getOrNull() }
            MediaTrackTracker.updateFromNotificationListener(tracks.firstOrNull { it.packageName in preferred } ?: tracks.firstOrNull())
        }
    }

    private fun reset() {
        val old = listener
        listener = null
        if (old != null) runCatching { manager?.removeOnActiveSessionsChangedListener(old) }
        manager = null
        controllers.keys.toList().forEach(::detach)
        MediaTrackTracker.updateFromNotificationListener(null)
    }

    override fun onListenerDisconnected() { reset(); runCatching { super.onListenerDisconnected() } }
    override fun onDestroy() { reset(); runCatching { super.onDestroy() } }
}
