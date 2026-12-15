package com.earstats.app.tracking

import com.earstats.app.data.NowPlayingTrack
import com.earstats.app.diagnostics.DiagLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates track metadata from 3 independent channels:
 * 1. Active MediaController via NotificationListenerService / MediaSessionManager (authoritative while playing)
 * 2. MediaStyle notification fallback for OEM players whose session isn't exposed by getActiveSessions
 * 3. LSPosed system-level MediaSessionRecord hook
 *
 * Actively playing tracks from the NotificationListener are NOT artificially expired after 60s
 * (songs routinely last 3-6+ minutes); they clear when PlaybackState leaves playing/buffering
 * or when the session/notification is removed.
 */
object MediaTrackTracker {
    private var notification: NowPlayingTrack? = null
    private var notificationFallback: NowPlayingTrack? = null
    private var xposed: NowPlayingTrack? = null
    private var pausedPackages: Set<String> = emptySet()
    private val state = MutableStateFlow<NowPlayingTrack?>(null)
    val currentTrack: StateFlow<NowPlayingTrack?> = state.asStateFlow()
    @Volatile var onTrackChanged: (() -> Unit)? = null

    private fun sameContent(a: NowPlayingTrack?, b: NowPlayingTrack?): Boolean {
        if (a === b) return true
        if (a == null || b == null) return false
        return a.title == b.title &&
            a.artist == b.artist &&
            a.album == b.album &&
            a.packageName == b.packageName &&
            a.appLabel == b.appLabel &&
            a.isPlaying == b.isPlaying
    }

    @Synchronized fun updateFromNotificationListener(
        track: NowPlayingTrack?,
        pausedPkgs: Set<String> = emptySet(),
        notify: Boolean = true
    ) {
        notification = track?.takeIf { it.isPlaying && it.title.isNotBlank() }
        pausedPackages = pausedPkgs
        recompute(notify = notify)
    }

    @Synchronized fun updateFromNotificationFallback(track: NowPlayingTrack?) {
        notificationFallback = track?.takeIf { it.isPlaying && it.title.isNotBlank() }
        recompute(notify = true)
    }

    @Synchronized fun clearNotificationSources(notify: Boolean = true) {
        notification = null
        notificationFallback = null
        pausedPackages = emptySet()
        recompute(notify = notify)
    }

    @Synchronized fun updateFromXposed(track: NowPlayingTrack?) {
        if (track != null && !track.isPlaying && track.packageName != xposed?.packageName) return
        xposed = track?.takeIf { it.isPlaying && it.title.isNotBlank() }
        recompute(notify = true)
    }

    private fun resolveTrack(allowFallback: Boolean): NowPlayingTrack? {
        val fallback = if (allowFallback) {
            notificationFallback?.takeUnless { it.packageName in pausedPackages }
        } else {
            null
        }
        return notification ?: fallback ?: xposed
    }

    @Synchronized private fun recompute(notify: Boolean): NowPlayingTrack? {
        val next = resolveTrack(allowFallback = true)
        val current = state.value
        if (!sameContent(next, current)) {
            state.value = next
            DiagLog.log(
                "MediaTrack",
                if (next == null) "track cleared" else "track active pkg=${next.packageName.ifBlank { "-" }} titleLen=${next.title.length}"
            )
            if (notify) runCatching { onTrackChanged?.invoke() }
            return next
        }
        return current
    }

    @Synchronized fun effectiveTrack(audioActive: Boolean = true): NowPlayingTrack? {
        // Notification fallback carries no PlaybackState; only trust it while audio is actually playing.
        val next = resolveTrack(allowFallback = audioActive)
        val current = state.value
        return if (sameContent(next, current)) current else next
    }
}
