package com.earstats.app.tracking

import android.content.Context
import com.earstats.app.data.EarStatsPrefs
import java.util.concurrent.ConcurrentHashMap

object MusicAppClassifier {
    private val labelCache = ConcurrentHashMap<String, String>()

    fun qualifies(pkg: String?, prefs: EarStatsPrefs) =
        prefs.settings().trackAllMediaAsMusic || pkg in prefs.musicAppPackages

    fun label(pkg: String, context: Context? = null): String {
        val known = when (pkg) {
            "com.netease.cloudmusic" -> "网易云音乐"
            "com.tencent.qqmusic" -> "QQ音乐"
            "com.luna.music" -> "汽水音乐"
            "com.apple.android.music" -> "Apple Music"
            "com.spotify.music" -> "Spotify"
            "com.miui.player" -> "小米音乐"
            "com.kugou.android", "com.kugou.android.lite" -> "酷狗音乐"
            "com.kuwo.player", "cn.kuwo.player" -> "酷我音乐"
            "com.huawei.music" -> "华为音乐"
            "com.heytap.music" -> "OPPO 音乐"
            "com.google.android.apps.youtube.music",
            "app.revanced.android.apps.youtube.music" -> "YouTube Music"
            "tv.danmaku.bili" -> "哔哩哔哩"
            "com.salt.music" -> "Salt Player"
            "com.maxmpz.audioplayer" -> "Poweramp"
            "com.hiby.music" -> "海贝音乐"
            "com.foobar2000.foobar2000" -> "foobar2000"
            "com.soundcloud.android" -> "SoundCloud"
            "com.aspiro.tidal" -> "TIDAL"
            "com.amazon.mp3" -> "Amazon Music"
            "com.ximalaya.ting.android" -> "喜马拉雅"
            "com.tencent.karaoke" -> "全民K歌"
            "" -> "媒体播放"
            else -> null
        }
        if (known != null) return known
        labelCache[pkg]?.let { return it }
        if (context != null) {
            val resolved = runCatching {
                val pm = context.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrNull()
            if (!resolved.isNullOrBlank()) {
                labelCache[pkg] = resolved
                return resolved
            }
        }
        return pkg
    }
}
