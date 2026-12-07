package com.earstats.app.tracking

import com.earstats.app.data.NowPlayingTrack
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object MediaTrackTracker {
    private var notification: NowPlayingTrack? = null
    private var xposed: NowPlayingTrack? = null
    private val state = MutableStateFlow<NowPlayingTrack?>(null)
    val currentTrack: StateFlow<NowPlayingTrack?> = state.asStateFlow()
    @Volatile var onTrackChanged: (() -> Unit)? = null

    @Synchronized fun updateFromNotificationListener(track: NowPlayingTrack?) {
        notification = track?.takeIf { it.isPlaying && it.title.isNotBlank() }
        effectiveTrack()
    }
    @Synchronized fun updateFromXposed(track: NowPlayingTrack?) {
        if (track != null && !track.isPlaying && track.packageName != xposed?.packageName) return
        xposed = track?.takeIf { it.isPlaying && it.title.isNotBlank() }
        effectiveTrack()
    }
    @Synchronized fun effectiveTrack(): NowPlayingTrack? {
        val next = notification?.takeIf { System.currentTimeMillis() - it.updatedAt <= 60_000 } ?: xposed ?: notification
        if (next != state.value) {
            state.value = next
            runCatching { onTrackChanged?.invoke() }
        }
        return next
    }
}
