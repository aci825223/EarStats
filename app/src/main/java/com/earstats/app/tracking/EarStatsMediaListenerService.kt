package com.earstats.app.tracking

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.MediaMetadata.METADATA_KEY_ALBUM
import android.media.MediaMetadata.METADATA_KEY_ALBUM_ARTIST
import android.media.MediaMetadata.METADATA_KEY_ARTIST
import android.media.MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION
import android.media.MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE
import android.media.MediaMetadata.METADATA_KEY_DISPLAY_TITLE
import android.media.MediaMetadata.METADATA_KEY_TITLE
import android.media.MediaMetadata.METADATA_KEY_WRITER
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.earstats.app.data.EarStatsPrefs
import com.earstats.app.data.NowPlayingTrack

class EarStatsMediaListenerService : NotificationListenerService() {
    companion object {
        fun isAccessGranted(context: Context): Boolean = runCatching {
            val component = ComponentName(context, EarStatsMediaListenerService::class.java)
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
                .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
        }.getOrDefault(false)

        fun requestRebindIfGranted(context: Context) {
            if (!isAccessGranted(context)) return
            runCatching {
                requestRebind(ComponentName(context, EarStatsMediaListenerService::class.java))
            }
        }

        private fun isActivePlaybackState(state: Int?): Boolean = when (state) {
            PlaybackState.STATE_PLAYING,
            PlaybackState.STATE_BUFFERING,
            PlaybackState.STATE_FAST_FORWARDING,
            PlaybackState.STATE_REWINDING -> true
            else -> false
        }

        internal fun extractTrackFromController(
            context: Context,
            controller: MediaController
        ): NowPlayingTrack? = runCatching {
            val pbState = controller.playbackState?.state
            if (!isActivePlaybackState(pbState)) return@runCatching null
            val metadata = controller.metadata ?: return@runCatching null
            fun text(vararg keys: String) = keys.asSequence()
                .mapNotNull { metadata.getText(it)?.toString()?.trim() }
                .firstOrNull { it.isNotEmpty() }
                .orEmpty()

            var title = text(METADATA_KEY_TITLE, METADATA_KEY_DISPLAY_TITLE)
            var artist = text(
                METADATA_KEY_ARTIST,
                METADATA_KEY_ALBUM_ARTIST,
                METADATA_KEY_DISPLAY_SUBTITLE,
                METADATA_KEY_WRITER,
                METADATA_KEY_DISPLAY_DESCRIPTION
            )
            if (title.isBlank()) return@runCatching null
            if (artist.isBlank() && " - " in title) {
                val parts = title.split(" - ", limit = 2)
                if (parts.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank()) {
                    title = parts[0].trim()
                    artist = parts[1].trim()
                }
            }
            val album = text(METADATA_KEY_ALBUM)
            val pkg = controller.packageName.orEmpty()
            val label = MusicAppClassifier.label(pkg, context)
            NowPlayingTrack(
                title = title,
                artist = artist,
                album = album,
                packageName = pkg,
                appLabel = label,
                isPlaying = true
            )
        }.getOrNull()

        /**
         * Direct belt-and-suspenders poll callable from HeadphoneMonitorService whenever
         * Notification Listener access is granted, guaranteeing instant track detection even
         * right after process restart or OEM delayed listener binding.
         */
        fun pollActiveSessions(context: Context): NowPlayingTrack? {
            if (!isAccessGranted(context)) {
                MediaTrackTracker.clearNotificationSources(notify = false)
                return null
            }
            val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
            val component = ComponentName(context, EarStatsMediaListenerService::class.java)
            val sessions = runCatching { manager.getActiveSessions(component) }.getOrNull() ?: return null
            val preferred = EarStatsPrefs(context).musicAppPackages
            val tracks = sessions.mapNotNull { extractTrackFromController(context, it) }
            val activePkgs = tracks.mapTo(hashSetOf()) { it.packageName }
            val pausedPkgs = sessions.mapNotNullTo(hashSetOf()) { controller ->
                val pkg = controller.packageName.orEmpty()
                if (pkg.isNotEmpty() && pkg !in activePkgs && !isActivePlaybackState(controller.playbackState?.state)) {
                    pkg
                } else null
            }
            val chosen = tracks.firstOrNull { it.packageName in preferred } ?: tracks.firstOrNull()
            // Update quietly (notify = false) so refresh() never self-triggers a tight polling loop.
            MediaTrackTracker.updateFromNotificationListener(chosen, pausedPkgs, notify = false)
            return chosen
        }
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private var manager: MediaSessionManager? = null
    private var listener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val controllers = linkedMapOf<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private val notificationTracks = linkedMapOf<String, NowPlayingTrack>()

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
            runCatching { activeNotifications?.forEach(::inspectNotification) }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn != null) runCatching { inspectNotification(sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        runCatching {
            if (notificationTracks.remove(sbn.key) != null) {
                publishNotificationFallback()
            }
        }
    }

    private fun inspectNotification(sbn: StatusBarNotification) {
        val notif = sbn.notification ?: return
        val extras = notif.extras ?: return
        val pkg = sbn.packageName.orEmpty()

        // 1. If notification carries a MediaSession token, attach a live MediaController to it directly
        val token = if (Build.VERSION.SDK_INT >= 33) {
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION, MediaSession.Token::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) as? MediaSession.Token
        }
        if (token != null && token !in controllers) {
            runCatching {
                val controller = MediaController(this, token)
                registerController(controller)
                publish()
            }
        }

        // 2. Fallback extraction strictly from ongoing MediaStyle / media-token notifications
        val isMediaTemplate = extras.getString(Notification.EXTRA_TEMPLATE)
            ?.contains("MediaStyle", ignoreCase = true) == true
        if ((token != null || isMediaTemplate) && sbn.isOngoing) {
            val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val rawArtist = (extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_SUB_TEXT))?.toString()?.trim().orEmpty()
            if (rawTitle.isNotBlank()) {
                notificationTracks[sbn.key] = NowPlayingTrack(
                    title = rawTitle,
                    artist = rawArtist,
                    album = "",
                    packageName = pkg,
                    appLabel = MusicAppClassifier.label(pkg, this),
                    isPlaying = true
                )
                publishNotificationFallback()
            }
        } else if (notificationTracks.remove(sbn.key) != null) {
            publishNotificationFallback()
        }
    }

    private fun publishNotificationFallback() {
        val preferred = EarStatsPrefs(this).musicAppPackages
        val list = notificationTracks.values.toList()
        val chosen = list.firstOrNull { it.packageName in preferred } ?: list.firstOrNull()
        MediaTrackTracker.updateFromNotificationFallback(chosen)
    }

    private fun detach(token: MediaSession.Token) {
        controllers.remove(token)?.let { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
    }

    private fun registerController(controller: MediaController) {
        val token = controller.sessionToken
        if (token in controllers) return
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
            override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
            override fun onSessionDestroyed() {
                if (controllers[token]?.second === this) {
                    detach(token)
                    publish()
                }
            }
        }
        controller.registerCallback(callback, main)
        controllers[token] = controller to callback
    }

    private fun attach(list: List<MediaController>) {
        val tokens = list.map { it.sessionToken }
        controllers.keys.filterNot { it in tokens }.forEach(::detach)
        for (controller in list) runCatching { registerController(controller) }
        publish()
    }

    private fun publish() {
        if (listener == null) return
        runCatching {
            val preferred = EarStatsPrefs(this).musicAppPackages
            val list = controllers.values.map { it.first }
            val tracks = list.mapNotNull { extractTrackFromController(this, it) }
            val activePkgs = tracks.mapTo(hashSetOf()) { it.packageName }
            val pausedPkgs = list.mapNotNullTo(hashSetOf()) { controller ->
                val pkg = controller.packageName.orEmpty()
                if (pkg.isNotEmpty() && pkg !in activePkgs && !isActivePlaybackState(controller.playbackState?.state)) {
                    pkg
                } else null
            }
            MediaTrackTracker.updateFromNotificationListener(
                tracks.firstOrNull { it.packageName in preferred } ?: tracks.firstOrNull(),
                pausedPkgs
            )
        }
    }

    private fun reset() {
        val old = listener
        listener = null
        if (old != null) runCatching { manager?.removeOnActiveSessionsChangedListener(old) }
        manager = null
        controllers.keys.toList().forEach(::detach)
        notificationTracks.clear()
        MediaTrackTracker.updateFromNotificationListener(null)
        MediaTrackTracker.updateFromNotificationFallback(null)
    }

    override fun onListenerDisconnected() {
        reset()
        runCatching { super.onListenerDisconnected() }
    }

    override fun onDestroy() {
        reset()
        runCatching { super.onDestroy() }
    }
}
