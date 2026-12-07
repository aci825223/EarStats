package com.earstats.app.tracking

import android.media.AudioManager

/** Stream gain proxy, not calibrated sound-pressure measurement. */
object AudioVolumeEstimator {
    fun percent(audio: AudioManager): Float = (100f * audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)).coerceIn(0f,100f)
    fun estimatedDb(percent: Float) = if (percent <= 0f) 0f else 45f + 0.55f * percent.coerceIn(0f,100f)
}
