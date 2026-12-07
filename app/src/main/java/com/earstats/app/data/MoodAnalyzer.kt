package com.earstats.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object MoodAnalyzer {
    private val nightKeywords = listOf(
        "夜", "雨", "晚安", "失眠", "孤独", "寂寞", "泪", "哭", "痛", "忘", "散", "离", "别",
        "遗憾", "回忆", "告别", "梦", "黑", "暗", "空", "碎", "星", "月", "深海", "孤岛", "心事",
        "moon", "night", "rain", "sad", "emo", "lonely", "cry", "miss", "broken", "midnight",
        "blue", "hurt", "goodbye", "tear", "alone", "dark", "sleep", "dream", "fade"
    )
    private val nightArtists = listOf(
        "薛之谦", "陈奕迅", "林宥嘉", "周兴哲", "毛不易", "郭顶", "陈粒", "李荣浩",
        "joji", "adele", "billie eilish", "frank ocean", "cigarettes after sex", "lana del rey", "keshi"
    )

    private val focusKeywords = listOf(
        "钢琴", "纯音乐", "轻音乐", "白噪音", "雨声", "冥想", "自习", "作业", "原声", "配乐", "协奏", "交响", "古典",
        "bgm", "ost", "instrumental", "piano", "lofi", "lo-fi", "ambient", "study", "focus", "work",
        "classical", "meditation", "nocturne", "sonata", "concerto", "soundtrack", "score"
    )
    private val focusArtists = listOf(
        "坂本龙一", "久石让", "ludovico einaudi", "max richter", "yiruma", "hans zimmer",
        "chopin", "debussy", "bach", "mozart", "nujabes"
    )

    private val calmKeywords = listOf(
        "风", "海", "云", "温柔", "治愈", "慢", "微风", "晴天", "时光", "花", "春", "暖", "森林", "午后",
        "散步", "咖啡", "茶", "日落", "黄昏", "宁静", "轻", "淡", "白日梦",
        "chill", "acoustic", "jazz", "soft", "warm", "breeze", "ocean", "flower", "sweet",
        "sunset", "coffee", "slow", "peace", "calm", "gentle", "bloom", "bossa"
    )
    private val calmArtists = listOf(
        "房东的猫", "陈绮贞", "方大同", "陶喆", "周深", "王菲", "落日飞车", "告五人", "魏如萱", "梁静茹",
        "norah jones", "laufey", "john mayer", "chet baker", "mac demarco", "clairo"
    )

    private val upbeatKeywords = listOf(
        "燃", "蹦", "快乐", "阳光", "夏", "舞", "跳", "爱", "心动", "奔跑", "节奏", "冲", "热", "狂欢", "派对", "闪耀",
        "rock", "dj", "remix", "live", "party", "dance", "summer", "funk", "pop", "happy", "sun",
        "star", "fly", "fire", "beat", "groove", "vibe", "disco", "electro", "hiphop", "rap", "trap", "hyper", "speed"
    )
    private val upbeatArtists = listOf(
        "新裤子", "五月天", "邓紫棋", "周杰伦", "蔡依林", "林俊杰", "王嘉尔", "张艺兴",
        "bruno mars", "dua lipa", "the weeknd", "taylor swift", "newjeans", "yoasobi", "radwimps",
        "daft punk", "blackpink", "aespa", "kanye", "kendrick", "post malone", "ed sheeran", "coldplay"
    )

    private fun scoreTrack(title: String, artist: String, album: String): Pair<MoodType, Float>? {
        val text = "$title $artist $album".lowercase()
        if (text.isBlank()) return null

        var nightScore = 0f
        var focusScore = 0f
        var calmScore = 0f
        var upbeatScore = 0f

        nightKeywords.forEach { if (text.contains(it)) nightScore += 2.2f }
        nightArtists.forEach { if (text.contains(it)) nightScore += 1.6f }

        focusKeywords.forEach { if (text.contains(it)) focusScore += 2.6f }
        focusArtists.forEach { if (text.contains(it)) focusScore += 2.0f }

        calmKeywords.forEach { if (text.contains(it)) calmScore += 2.0f }
        calmArtists.forEach { if (text.contains(it)) calmScore += 1.5f }

        upbeatKeywords.forEach { if (text.contains(it)) upbeatScore += 2.2f }
        upbeatArtists.forEach { if (text.contains(it)) upbeatScore += 1.4f }

        val best = listOf(
            MoodType.FOCUS to focusScore,
            MoodType.NIGHT_OWL to nightScore,
            MoodType.UPBEAT to upbeatScore,
            MoodType.CALM to calmScore
        ).maxByOrNull { it.second } ?: return null

        return if (best.second > 0f) best else null
    }

    private fun inferFromTrackCollection(
        liveTrack: NowPlayingTrack?,
        dayTracks: List<TrackPlay>,
        todayWearMs: Long,
        todayMusicMs: Long,
        avgDb: Float,
        hourOfDay: Int,
        isConnected: Boolean,
        isPlayingMusic: Boolean
    ): MoodSnapshot {
        val activeSong = liveTrack?.takeIf { it.isPlaying && (it.title.isNotBlank() || it.artist.isNotBlank()) }
        val latestTrack = dayTracks.maxByOrNull { it.endTime }
        val displayTitle = activeSong?.title?.takeIf { it.isNotBlank() } ?: latestTrack?.title.orEmpty()
        val displayArtist = activeSong?.artist?.takeIf { it.isNotBlank() } ?: latestTrack?.artist.orEmpty()
        val label = listOf(displayTitle, displayArtist).filter { it.isNotBlank() }.joinToString(" · ")

        // 1. Hearing protection check first when volume or continuous wear is intense
        if (avgDb >= 83f && (todayWearMs >= 15 * 60_000L || isPlayingMusic) || todayWearMs >= 4 * 3600_000L) {
            val reason = if (avgDb >= 83f) "音量偏高（约 ${avgDb.toInt()} dB），建议调低一格护耳" else "今日累计佩戴已超 4 小时，记得让耳朵歇一歇"
            return MoodSnapshot(
                mood = MoodType.OVERLOAD,
                caption = if (displayTitle.isBlank()) "音量或时长有点猛啦，先摘下耳机透口气吧。" else "《$displayTitle》先暂停半分钟，让耳朵喘口气。",
                reason = reason,
                isManual = false,
                currentTrackLabel = label
            )
        }

        // 2. Aggregate automatic mood scores from today's recognized songs + live playing track
        val votes = mutableMapOf(
            MoodType.UPBEAT to 0.0,
            MoodType.CALM to 0.0,
            MoodType.FOCUS to 0.0,
            MoodType.NIGHT_OWL to 0.0
        )
        var matchedTrackCount = 0

        dayTracks.forEach { tr ->
            val weight = (tr.durationMs.coerceAtLeast(15_000L) / 60_000.0).coerceIn(0.25, 12.0)
            val hit = scoreTrack(tr.title, tr.artist, tr.album)
            if (hit != null) {
                votes[hit.first] = (votes[hit.first] ?: 0.0) + hit.second * weight
                matchedTrackCount++
            }
        }

        // Give the currently playing song strong live weight so the ball responds immediately on track switch!
        if (activeSong != null) {
            val liveHit = scoreTrack(activeSong.title, activeSong.artist, activeSong.album)
            if (liveHit != null) {
                votes[liveHit.first] = (votes[liveHit.first] ?: 0.0) + liveHit.second * 4.5
                matchedTrackCount++
            }
        }

        // Contextual acoustic priors (gentle weight so explicit song mood always wins)
        if (hourOfDay >= 23 || hourOfDay < 5) {
            votes[MoodType.NIGHT_OWL] = (votes[MoodType.NIGHT_OWL] ?: 0.0) + 2.4
        } else if (hourOfDay in 9..18 && todayWearMs >= 35 * 60_000L) {
            votes[MoodType.FOCUS] = (votes[MoodType.FOCUS] ?: 0.0) + 1.2
        }
        if (avgDb in 73f..82f && isPlayingMusic) {
            votes[MoodType.UPBEAT] = (votes[MoodType.UPBEAT] ?: 0.0) + 1.1
        } else if (avgDb in 45f..68f && (isPlayingMusic || dayTracks.isNotEmpty())) {
            votes[MoodType.CALM] = (votes[MoodType.CALM] ?: 0.0) + 1.0
        }

        val totalDistinctTracks = dayTracks.map { "${it.title}|${it.artist}" }.toMutableSet().apply {
            if (activeSong != null && activeSong.title.isNotBlank()) add("${activeSong.title}|${activeSong.artist}")
        }.size

        val bestVote = votes.maxByOrNull { it.value }
        val (mood, reason) = when {
            totalDistinctTracks > 0 && bestVote != null && bestVote.value > 0.0 -> {
                val trackBasis = if (activeSong != null && activeSong.title.isNotBlank()) {
                    "正在听《${activeSong.title}》 · 今日共 $totalDistinctTracks 首"
                } else {
                    "基于今日 $totalDistinctTracks 首已听曲目自动识别"
                }
                bestVote.key to trackBasis
            }
            (hourOfDay >= 23 || hourOfDay < 5) && (isConnected || todayMusicMs > 0) ->
                MoodType.NIGHT_OWL to "深夜还有耳机相伴"
            isPlayingMusic ->
                (if (avgDb >= 72f || hourOfDay in 7..18) MoodType.UPBEAT else MoodType.CALM) to "音乐播放中 · 自动感知律动"
            isConnected && todayWearMs >= 40 * 60_000L && hourOfDay in 9..18 ->
                MoodType.FOCUS to "白天持续佩戴专注中"
            todayWearMs > 0 || todayMusicMs > 0 ->
                MoodType.CALM to "今日已有 ${todayWearMs / 60_000} 分钟耳机陪伴"
            else ->
                MoodType.IDLE to "连上耳机放首歌，小球会自动感应今天的情绪"
        }

        val quoted = if (displayTitle.isBlank()) "" else "《$displayTitle》"
        val caption = when (mood) {
            MoodType.UPBEAT -> if (quoted.isEmpty()) "今天听的歌都挺有律动，步子也跟着轻快起来。" else "被${quoted}带起节奏，今天状态很在线。"
            MoodType.CALM -> if (quoted.isEmpty()) "今天的听歌氛围松弛柔和，适合慢慢晃悠。" else "${quoted}很温柔，给今天留了一段松弛时间。"
            MoodType.FOCUS -> if (quoted.isEmpty()) "安静沉浸的频率，正适合专心做手头的事。" else "在${quoted}的陪伴下，进入专注心流。"
            MoodType.IDLE -> if (quoted.isEmpty()) "安静待机放空中，放一首歌唤醒我吧。" else "刚刚听过${quoted}，现在先放空一会儿。"
            MoodType.NIGHT_OWL -> if (quoted.isEmpty()) "夜色渐深，戴着耳机独享这一刻的安静。" else "把${quoted}收进今晚的夜色里，不必着急切歌。"
            MoodType.OVERLOAD -> if (quoted.isEmpty()) "摘下耳机歇一会儿，听听窗外吧。" else "${quoted}先歇半分钟，让耳朵透透气。"
        }
        return MoodSnapshot(mood, caption, reason, isManual = false, currentTrackLabel = label)
    }

    fun inferMood(
        active: ActiveConnectionState,
        todayWearMs: Long,
        todayMusicMs: Long,
        todayAvgDb: Float,
        recentTrack: TrackPlay?,
        hourOfDay: Int,
        manualToday: MoodEntry?
    ): MoodSnapshot = inferFromTrackCollection(
        liveTrack = active.currentTrack,
        dayTracks = listOfNotNull(recentTrack),
        todayWearMs = todayWearMs,
        todayMusicMs = todayMusicMs,
        avgDb = if (active.currentEstimatedDb > 0f) active.currentEstimatedDb else todayAvgDb,
        hourOfDay = hourOfDay,
        isConnected = active.isConnected,
        isPlayingMusic = active.isPlayingMusic
    )

    fun pokeCaption(mood: MoodType, todayWearMs: Long, trackTitle: String): String {
        val shortTitle = trackTitle.substringBefore(" · ").trim()
        val lines = listOf(
            if (shortTitle.isBlank()) "转一圈给你看！今天的情绪是「${mood.label}」。" else "转个圈！《$shortTitle》听起来很「${mood.label}」。",
            "甩一圈彩带～今天耳机已经陪你 ${todayWearMs / 60_000} 分钟啦。",
            if (mood == MoodType.OVERLOAD) "别戳啦，快把音量拧小一格休息会～" else "收到你的戳戳，继续帮你听歌记心情。"
        )
        return lines[((System.currentTimeMillis() / 1000) % lines.size).toInt()]
    }

    fun shakeCaption(mood: MoodType): String =
        if (mood == MoodType.OVERLOAD) "晃晕啦！耳机先放桌上歇会吧。" else "晃了两圈彩带，今天依然是「${mood.label}」频率。"

    fun dragCaption(mood: MoodType): String = "拉得太远要弹回去啦～（当前：${mood.label}）"

    private class Activity {
        var ms = 0L
        var dbMs = 0L
        var weighted = 0.0
        val hours = LongArray(24)
        val avgDb get() = (weighted / dbMs.coerceAtLeast(1)).toFloat()
    }

    fun buildSummary(
        active: ActiveConnectionState,
        todayWearMs: Long,
        todayMusicMs: Long,
        todayAvgDb: Float,
        recentTracks: List<TrackPlay>,
        wearSessions: List<WearSession>,
        musicSessions: List<MusicSession>,
        storedEntries: List<MoodEntry>,
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault()
    ): MoodSummary {
        fun time(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone)
        val clock = time(now)
        val today = clock.toLocalDate()
        val start = today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli()
        val wear = mutableMapOf<LocalDate, Activity>()
        val music = mutableMapOf<LocalDate, Activity>()

        fun record(days: MutableMap<LocalDate, Activity>, from: Long, until: Long, db: Float) {
            var t = maxOf(start, from)
            val end = minOf(now, until)
            while (t < end) {
                val local = time(t)
                val next = minOf(end, local.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli())
                val n = next - t
                days.getOrPut(local.toLocalDate()) { Activity() }.apply {
                    ms += n
                    hours[local.hour] += n
                    if (db > 0) {
                        dbMs += n
                        weighted += db.toDouble() * n
                    }
                }
                t = next
            }
        }
        wearSessions.forEach { record(wear, it.startTime, it.endTime, it.estimatedDb) }
        musicSessions.forEach { record(music, it.startTime, it.endTime, it.estimatedDb) }

        val entries = storedEntries.groupBy { it.dateKey }.mapValues { (_, rows) ->
            rows.maxWith(compareBy<MoodEntry> { it.timestamp }.thenBy { it.id })
        }

        val plays = recentTracks.filter { it.endTime >= start && it.startTime <= now && it.durationMs > 0 }
        val todayStart = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val todayTracks = plays.filter { it.endTime > todayStart && it.startTime <= now }

        val current = inferFromTrackCollection(
            liveTrack = active.currentTrack,
            dayTracks = todayTracks,
            todayWearMs = todayWearMs,
            todayMusicMs = todayMusicMs,
            avgDb = if (active.currentEstimatedDb > 0f) active.currentEstimatedDb else todayAvgDb,
            hourOfDay = clock.hour,
            isConnected = active.isConnected,
            isPlayingMusic = active.isPlayingMusic
        )

        val month = (29 downTo 0).map { offset ->
            val day = today.minusDays(offset.toLong())
            val key = day.toString()
            val e = entries[key]
            val w = wear[day]
            val m = music[day]
            val wMs = if (offset == 0) todayWearMs else w?.ms ?: 0L
            val mMs = if (offset == 0) todayMusicMs else m?.ms ?: 0L
            val lo = day.atStartOfDay(zone).toInstant().toEpochMilli()
            val hi = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val dayTracks = plays.filter { it.startTime < hi && it.endTime > lo }
            val topDayTrack = dayTracks.maxByOrNull { it.durationMs }

            val mood = when {
                offset == 0 && (wMs > 0L || mMs > 0L || todayTracks.isNotEmpty() || active.isConnected) -> current.mood
                dayTracks.isNotEmpty() || wMs > 0L || mMs > 0L -> {
                    val hours = (w ?: m)?.hours
                    val peak = hours?.indices?.maxByOrNull { hours[it] } ?: topDayTrack?.let { time(it.startTime).hour } ?: 12
                    inferFromTrackCollection(
                        liveTrack = null,
                        dayTracks = dayTracks,
                        todayWearMs = wMs,
                        todayMusicMs = mMs,
                        avgDb = w?.avgDb?.takeIf { it > 0 } ?: m?.avgDb ?: 0f,
                        hourOfDay = peak,
                        isConnected = wMs > 0L,
                        isPlayingMusic = mMs > 0L || dayTracks.isNotEmpty()
                    ).mood
                }
                e != null -> e.mood
                else -> null
            }
            val displayTrack = when {
                offset == 0 && current.currentTrackLabel.isNotBlank() -> current.currentTrackLabel.substringBefore(" · ")
                topDayTrack != null -> topDayTrack.title
                else -> e?.trackTitle.orEmpty()
            }
            DailyMoodPoint(
                dateKey = key,
                shortLabel = "${day.monthValue}/${day.dayOfMonth}",
                mood = mood,
                score = mood?.score,
                isManual = false,
                trackTitle = displayTrack,
                wearMs = wMs,
                musicMs = mMs
            )
        }
        val week = month.takeLast(7).map { point ->
            val date = LocalDate.parse(point.dateKey)
            point.copy(shortLabel = if (date == today) "今天" else "周${"一二三四五六日"[date.dayOfWeek.value - 1]}")
        }
        val scores = week.mapNotNull { it.score }
        return MoodSummary(
            current = current,
            weekPoints = week,
            monthPoints = month,
            moodCounts30d = month.mapNotNull { it.mood }.groupingBy { it }.eachCount(),
            avgScore7d = if (scores.isEmpty()) 0f else scores.average().toFloat()
        )
    }
}
