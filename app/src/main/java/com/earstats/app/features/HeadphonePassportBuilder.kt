package com.earstats.app.features

import com.earstats.app.data.DevicePeriodDetailStats

data class PassportStamp(
    val id: String,
    val title: String,
    val subtitle: String,
    val unlocked: Boolean
)

data class HeadphonePassport(
    val deviceName: String,
    val titleBadge: String,
    val firstMetDate: String,
    val companionDays: Int,
    val lifetimeWearMs: Long,
    val lifetimeMusicMs: Long,
    val peakTimeLabel: String,
    val favoriteTrackLabel: String?,
    val longestSessionMs: Long,
    val stamps: List<PassportStamp>,
    val unlockedCount: Int
)

/**
 * Builds the collectible "Headphone Passport" profile from a device's period detail stats:
 * a poetic companion title badge, lifetime metadata, and six milestone stamps.
 */
object HeadphonePassportBuilder {
    private const val HOUR_MS = 3_600_000L
    private const val TEN_HOURS_MS = 10 * HOUR_MS
    private const val HUNDRED_HOURS_MS = 100 * HOUR_MS
    private const val TWO_HOURS_MS = 2 * HOUR_MS
    private const val NIGHT_COMPANION_MS = 30 * 60_000L

    fun build(stats: DevicePeriodDetailStats): HeadphonePassport {
        val peakHour = stats.peakHour
        val hasPeriodData = stats.periodDurationMs > 0L || stats.hourlyBuckets.any { it.durationMs > 0L }
        val isNightOwl = hasPeriodData && (peakHour in 22..23 || peakHour in 0..4)
        val isCommuter = hasPeriodData && (peakHour in 7..9 || peakHour in 17..19)
        val lateNightMs = stats.hourlyBuckets
            .filter { it.hour >= 22 || it.hour <= 4 }
            .sumOf { it.durationMs }

        val titleBadge = when {
            isNightOwl -> "深夜独行者"
            isCommuter -> "通勤老友"
            stats.lifetimeWearMs >= HUNDRED_HOURS_MS -> "百小时挚友"
            stats.safeVolumePercent >= 95f && stats.validVolumeMs > 0L -> "护耳典范"
            else -> "随行声伴"
        }

        val stamps = listOf(
            PassportStamp(
                id = "first_meet",
                title = "初见",
                subtitle = "开启第一次佩戴",
                unlocked = stats.lifetimeWearMs > 0L
            ),
            PassportStamp(
                id = "ten_hours",
                title = "十小时",
                subtitle = "累计佩戴满 10 小时",
                unlocked = stats.lifetimeWearMs >= TEN_HOURS_MS
            ),
            PassportStamp(
                id = "hundred_hours",
                title = "百小时",
                subtitle = "累计佩戴满 100 小时",
                unlocked = stats.lifetimeWearMs >= HUNDRED_HOURS_MS
            ),
            PassportStamp(
                id = "night_companion",
                title = "深夜陪伴",
                subtitle = "深夜 22:00 后佩戴超 30 分钟",
                unlocked = isNightOwl || lateNightMs > NIGHT_COMPANION_MS
            ),
            PassportStamp(
                id = "long_journey",
                title = "长途同行",
                subtitle = "单次连续佩戴满 2 小时",
                unlocked = stats.longestSessionMs >= TWO_HOURS_MS
            ),
            PassportStamp(
                id = "ear_guard",
                title = "护耳模范",
                subtitle = "安全音量占比达 90%",
                unlocked = stats.validVolumeMs > 0L && stats.safeVolumePercent >= 90f
            )
        )

        val favoriteTrackLabel = stats.topTracks.firstOrNull()?.let { track ->
            val title = track.title.trim()
            if (title.isEmpty()) {
                null
            } else {
                val artist = track.artist.trim()
                if (artist.isEmpty()) "《$title》" else "《$title》 · $artist"
            }
        }

        val peakTimeLabel = stats.peakHourRangeLabel.ifBlank {
            stats.peakTimeOfDay?.label?.takeIf { it.isNotBlank() } ?: "暂无记录"
        }

        return HeadphonePassport(
            deviceName = stats.device.displayName,
            titleBadge = titleBadge,
            firstMetDate = stats.firstUsedDateLabel,
            companionDays = stats.spanDays.coerceAtLeast(0),
            lifetimeWearMs = stats.lifetimeWearMs,
            lifetimeMusicMs = stats.lifetimeMusicMs,
            peakTimeLabel = peakTimeLabel,
            favoriteTrackLabel = favoriteTrackLabel,
            longestSessionMs = stats.longestSessionMs,
            stamps = stamps,
            unlockedCount = stamps.count { it.unlocked }
        )
    }
}
