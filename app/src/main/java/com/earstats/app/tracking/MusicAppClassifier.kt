package com.earstats.app.tracking

import com.earstats.app.data.EarStatsPrefs

object MusicAppClassifier {
    fun qualifies(pkg: String?, prefs: EarStatsPrefs) = prefs.settings().trackAllMediaAsMusic || pkg in prefs.musicAppPackages
    fun label(pkg: String) = when(pkg) {
        "com.netease.cloudmusic" -> "网易云音乐"
        "com.apple.android.music" -> "Apple Music"
        "com.tencent.qqmusic" -> "QQ音乐"
        "com.spotify.music" -> "Spotify"
        "" -> "媒体播放"
        else -> pkg
    }
}
