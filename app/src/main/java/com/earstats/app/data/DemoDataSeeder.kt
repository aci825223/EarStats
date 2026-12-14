package com.earstats.app.data

import android.database.sqlite.SQLiteDatabase
import java.time.Instant
import java.time.ZoneId
import kotlin.random.Random

object DemoDataSeeder {
    private data class Profile(val name: String, val type: DeviceType, val icon: DeviceIconKey,
                               val vendor: String, val color: String, val weight: Int)

    private val profiles = listOf(
        Profile("HUAWEI FreeClip 2", DeviceType.TWS, DeviceIconKey.OPEN_EAR_CLIP, "HUAWEI", "#7C6BFF", 52),
        Profile("WH-1000XM5", DeviceType.OVER_EAR, DeviceIconKey.OVER_EAR, "Sony", "#FF8A3D", 22),
        Profile("AirPods 4 (ANC)", DeviceType.TWS, DeviceIconKey.AIRPODS_PRO, "Apple", "#A78BFA", 13),
        Profile("HUAWEI FreeBuds 5i", DeviceType.TWS, DeviceIconKey.BUDS_CASE, "HUAWEI", "#2DD4BF", 8),
        Profile("EarPods USB-C", DeviceType.WIRED, DeviceIconKey.USB_C, "Apple", "#F472B6", 5)
    )
    private val apps = listOf("com.netease.cloudmusic", "com.apple.android.music", "com.tencent.qqmusic", "com.spotify.music")
    private val playlist = listOf(
        "晴天" to "周杰伦", "水星记" to "郭顶", "红豆" to "王菲", "起风了" to "买辣椒也用券",
        "旅行的意义" to "陈绮贞", "十年" to "陈奕迅", "Yellow" to "Coldplay", "Sunset Lover" to "Petit Biscuit",
        "Cruel Summer" to "Taylor Swift", "Blinding Lights" to "The Weeknd", "Ocean Eyes" to "Billie Eilish"
    )

    // A real child of a demo row would be removed by ON DELETE CASCADE. Leave such a mixed database intact.
    private fun canReseed(sql: SQLiteDatabase): Boolean {
        val conflict = """
            SELECT 1 FROM devices WHERE is_demo=0 AND device_id IN ('demo:0','demo:1','demo:2','demo:3','demo:4')
            UNION ALL SELECT 1 FROM wear_sessions WHERE is_demo=0 AND device_id IN (SELECT device_id FROM devices WHERE is_demo=1)
            UNION ALL SELECT 1 FROM music_sessions WHERE is_demo=0 AND
                (device_id IN (SELECT device_id FROM devices WHERE is_demo=1) OR wear_id IN (SELECT id FROM wear_sessions WHERE is_demo=1))
            UNION ALL SELECT 1 FROM track_plays WHERE is_demo=0 AND
                (device_id IN (SELECT device_id FROM devices WHERE is_demo=1) OR wear_id IN (SELECT id FROM wear_sessions WHERE is_demo=1))
            LIMIT 1
        """.trimIndent()
        return sql.rawQuery(conflict, null).use { !it.moveToFirst() }
    }

    fun seedIfNeeded(db: EarStatsDatabaseHelper, now: Long = System.currentTimeMillis()) = db.transaction {
        val sql = db.writableDatabase
        val ready = sql.rawQuery(
            "SELECT COUNT(*) >= 5 AND EXISTS(SELECT 1 FROM track_plays WHERE is_demo=1) FROM devices WHERE is_demo=1", null
        ).use { it.moveToFirst(); it.getInt(0) != 0 }
        if (ready || !canReseed(sql)) return@transaction
        for (table in listOf("track_plays", "music_sessions", "wear_sessions", "devices")) {
            sql.delete(table, "is_demo=1", null)
        }

        generate(now, ZoneId.systemDefault(), db::saveDevice, db::saveWear, db::saveMusic, db::saveTrackPlay)
    }

    internal fun generate(
        now: Long, zone: ZoneId, saveDevice: (HeadphoneDevice) -> Unit, saveWear: (WearSession) -> Long,
        saveMusic: (MusicSession) -> Unit, saveTrack: (TrackPlay) -> Unit
    ) {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val random = Random(20250101)
        val devices = profiles.mapIndexed { i, p ->
            HeadphoneDevice("demo:$i", p.name, null, p.type, p.icon, p.vendor, now, now, true, p.color)
        }
        devices.forEach(saveDevice)
        val first = LongArray(devices.size) { now }
        val last = LongArray(devices.size)
        val totals = LongArray(devices.size)
        var elapsed = 0L

        // Work backwards from a recent listen. Balance actual wear time, not just the number of visits.
        fun addSession(end: Long) {
            val duration = random.nextInt(23, 108) * 60_000L
            val start = end - duration
            elapsed += duration
            val i = profiles.indices.maxBy { elapsed * profiles[it].weight - totals[it] * 100 }
            totals[i] += duration
            first[i] = minOf(first[i], start)
            last[i] = maxOf(last[i], end)
            val id = devices[i].deviceId
            val volume = random.nextInt(32, 78).toFloat()
            val level = 45f + .55f * volume
            val wearId = saveWear(WearSession(0, id, start, end, duration, volume, level, "demo", true))
            val pkg = apps.random(random)
            val musicMs = duration * random.nextInt(52, 92) / 100
            val begin = start + (duration - musicMs) / 2
            saveMusic(MusicSession(0, id, wearId, pkg, "music", begin, begin + musicMs, musicMs, volume, level, "demo", true))
            var songEnd = begin + musicMs
            val song = random.nextInt(playlist.size)
            repeat(random.nextInt(1, 3)) { n ->
                val (title, artist) = playlist[(song + n) % playlist.size]
                val length = random.nextInt(165, 285) * 1_000L
                saveTrack(TrackPlay(0, id, wearId, pkg, title, artist, "", songEnd - length, songEnd, length, true))
                songEnd -= length
            }
        }

        addSession(now)
        for (daysAgo in 0L..119L) {
            if (daysAgo > 2 && random.nextInt(9) == 0) continue
            val day = today.minusDays(daysAgo)
            for (hour in listOf(21, 14, 9)) {
                if (hour != 9 && random.nextBoolean()) continue
                val end = day.atTime(hour, random.nextInt(60)).atZone(zone).toInstant().toEpochMilli()
                if (end <= now - 2 * 3_600_000L) addSession(end)
            }
        }
        devices.forEachIndexed { i, device -> saveDevice(device.copy(firstSeenAt = first[i], lastSeenAt = last[i])) }
    }
}
