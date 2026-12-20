package com.earstats.app.features

import com.earstats.app.data.NowPlayingTrack

enum class EarRestPhase { OFF, COUNTING, PENDING_SONG_END, READY_TO_NOTIFY, SNOOZED, DISMISSED }

data class EarRestStatus(
    val phase: EarRestPhase,
    val elapsedMs: Long,
    val thresholdMs: Long,
    val progress: Float,
    val pendingRemainingMs: Long = 0L,
    val shouldNotifyNow: Boolean = false
)

data class EarRestState(
    val sessionStartMs: Long = 0L,
    val pendingSinceMs: Long = 0L,
    val pendingTrackKey: String? = null,
    val notifiedForSessionStartMs: Long = 0L
)

object EarRestController {
    const val MAX_SONG_GRACE_MS = 3 * 60_000L
    const val SNOOZE_DURATION_MS = 15 * 60_000L
    val ALLOWED_INTERVALS_MINUTES = listOf(0, 45, 60, 90)

    fun evaluate(
        isConnected: Boolean,
        sessionStartMs: Long,
        nowMs: Long,
        intervalMinutes: Int,
        currentTrack: NowPlayingTrack?,
        snoozeUntilMs: Long,
        dismissedSessionStartMs: Long,
        prevState: EarRestState
    ): Pair<EarRestStatus, EarRestState> {
        if (!isConnected || intervalMinutes <= 0 || sessionStartMs <= 0L) {
            return EarRestStatus(EarRestPhase.OFF, 0L, 0L, 0f) to EarRestState()
        }
        val elapsed = (nowMs - sessionStartMs).coerceAtLeast(0L)
        val threshold = intervalMinutes * 60_000L
        val progress = (elapsed.toFloat() / threshold).coerceIn(0f, 1f)
        val fresh = EarRestState(sessionStartMs)
        fun status(phase: EarRestPhase, remaining: Long = 0L) = EarRestStatus(
            phase, elapsed, threshold, progress, remaining, phase == EarRestPhase.READY_TO_NOTIFY
        )

        if (dismissedSessionStartMs == sessionStartMs || prevState.notifiedForSessionStartMs == sessionStartMs) {
            return status(EarRestPhase.DISMISSED) to fresh.copy(notifiedForSessionStartMs = sessionStartMs)
        }
        if (nowMs < snoozeUntilMs) return status(EarRestPhase.SNOOZED) to fresh
        if (elapsed < threshold) return status(EarRestPhase.COUNTING) to fresh

        val key = currentTrack?.takeIf { it.isPlaying && it.title.isNotBlank() }
            ?.let { "${it.packageName}|${it.title}|${it.artist}" }
        val pending = prevState.sessionStartMs == sessionStartMs && prevState.pendingSinceMs > 0L
        if (key != null && !pending) {
            return status(EarRestPhase.PENDING_SONG_END, MAX_SONG_GRACE_MS) to
                fresh.copy(pendingSinceMs = nowMs, pendingTrackKey = key)
        }
        if (key != null && key == prevState.pendingTrackKey) {
            val waited = (nowMs - prevState.pendingSinceMs).coerceAtLeast(0L)
            if (waited < MAX_SONG_GRACE_MS) {
                return status(EarRestPhase.PENDING_SONG_END, MAX_SONG_GRACE_MS - waited) to prevState
            }
        }
        return status(EarRestPhase.READY_TO_NOTIFY) to fresh.copy(notifiedForSessionStartMs = sessionStartMs)
    }

    fun reminderCopy(elapsedMs: Long): Pair<String, String> {
        val minutes = elapsedMs.coerceAtLeast(0L) / 60_000L
        val duration = buildString {
            if (minutes >= 60) append("${minutes / 60} 小时")
            if (minutes < 60 || minutes % 60 != 0L) append("${minutes % 60} 分钟")
        }
        return "听息 · 让耳朵歇一歇" to "已经陪你听了 $duration。下一首之前，听听身边的声音吧。"
    }
}
