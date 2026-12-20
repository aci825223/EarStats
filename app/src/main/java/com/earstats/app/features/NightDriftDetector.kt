package com.earstats.app.features

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

data class NightDriftCandidate(
    val wearSessionId: Long,
    val deviceId: String,
    val deviceName: String,
    val sessionStartMs: Long,
    val dockedAtMs: Long,
    val detectedAtMs: Long,
    val nightDurationMs: Long,
    val trackCount: Int
)

data class NightDriftTrackerState(
    val lastActiveMediaMs: Long = 0L,
    val screenOffSinceMs: Long = 0L,
    val candidateRecordedForSessionId: Long = 0L
)

/**
 * Pure state machine that detects when a listener likely drifted off to sleep mid-session:
 * inside the 22:30-05:30 night window, screen off and no media activity for 20+ minutes.
 * Emits at most one candidate per wear session.
 */
object NightDriftDetector {
    const val SILENCE_THRESHOLD_MS = 20 * 60_000L

    private val NIGHT_START: LocalTime = LocalTime.of(22, 30)
    private val NIGHT_END: LocalTime = LocalTime.of(5, 30)

    fun isNightWindow(nowMs: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean {
        val localTime = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalTime()
        return !localTime.isBefore(NIGHT_START) || localTime.isBefore(NIGHT_END)
    }

    fun evaluate(
        isConnected: Boolean,
        isScreenInteractive: Boolean,
        isPlayingMusic: Boolean,
        wearSessionId: Long,
        deviceId: String,
        deviceName: String,
        sessionStartMs: Long,
        trackCount: Int,
        nowMs: Long,
        prevState: NightDriftTrackerState,
        zone: ZoneId = ZoneId.systemDefault()
    ): Pair<NightDriftCandidate?, NightDriftTrackerState> {
        if (!isConnected || wearSessionId <= 0L) {
            return null to NightDriftTrackerState()
        }

        val lastActiveMediaMs = when {
            isPlayingMusic -> nowMs
            prevState.lastActiveMediaMs > 0L -> maxOf(prevState.lastActiveMediaMs, sessionStartMs)
            else -> sessionStartMs
        }
        val screenOffSinceMs = when {
            isScreenInteractive -> 0L
            prevState.screenOffSinceMs > 0L && prevState.screenOffSinceMs <= nowMs -> prevState.screenOffSinceMs
            else -> nowMs
        }

        val shouldDock = isNightWindow(nowMs, zone) &&
            !isScreenInteractive &&
            !isPlayingMusic &&
            prevState.candidateRecordedForSessionId != wearSessionId &&
            screenOffSinceMs > 0L &&
            (nowMs - screenOffSinceMs) >= SILENCE_THRESHOLD_MS &&
            (nowMs - lastActiveMediaMs) >= SILENCE_THRESHOLD_MS

        if (!shouldDock) {
            return null to NightDriftTrackerState(
                lastActiveMediaMs = lastActiveMediaMs,
                screenOffSinceMs = screenOffSinceMs,
                candidateRecordedForSessionId = prevState.candidateRecordedForSessionId
            )
        }

        val dockedAtMs = maxOf(sessionStartMs, lastActiveMediaMs)
        val candidate = NightDriftCandidate(
            wearSessionId = wearSessionId,
            deviceId = deviceId,
            deviceName = deviceName,
            sessionStartMs = sessionStartMs,
            dockedAtMs = dockedAtMs,
            detectedAtMs = nowMs,
            nightDurationMs = (dockedAtMs - sessionStartMs).coerceAtLeast(0L),
            trackCount = trackCount
        )
        return candidate to NightDriftTrackerState(
            lastActiveMediaMs = lastActiveMediaMs,
            screenOffSinceMs = screenOffSinceMs,
            candidateRecordedForSessionId = wearSessionId
        )
    }
}
