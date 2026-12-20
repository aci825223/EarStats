package com.earstats.app.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.TrackPlay
import com.earstats.app.tracking.MusicAppClassifier
import com.earstats.app.ui.theme.LocalEarStatsColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val trackClock = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

private fun TrackPlay.copyLabel() = listOf(title.trim(), artist.trim()).filter { it.isNotEmpty() }.joinToString(" · ")

@Composable
fun RecentTracksDialog(
    tracks: List<TrackPlay>,
    activeDeviceName: String?,
    onCopyTrack: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalEarStatsColors.current
    val recent = remember(tracks) {
        tracks.filter { it.title.isNotBlank() }.sortedByDescending { it.startTime }.take(7)
    }
    ListeningDialog("刚才那首", onDismiss) {
        activeDeviceName?.takeIf { it.isNotBlank() }?.let {
            LiquidGlassBadge(it, accentColor = colors.musicAccent)
            Spacer(Modifier.height(12.dp))
        }
        val latest = recent.firstOrNull()
        if (latest == null) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.MusicNote, null, Modifier.size(38.dp), tint = colors.musicAccent)
                Text("还没有听歌记录", fontWeight = FontWeight.SemiBold)
                Text("识别到歌曲后，就能在这里找回歌名。", color = colors.textSecondary, fontSize = 13.sp)
            }
            return@ListeningDialog
        }
        Text(latest.title, fontSize = 25.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(latest.artist.ifBlank { "未知歌手" }, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(6.dp))
        TrackMetadataLine(latest)
        Spacer(Modifier.height(14.dp))
        LiquidGlassPillButton(
            "复制歌名 · 歌手", { onCopyTrack(latest.copyLabel()) }, Modifier.fillMaxWidth(), accent = true
        )
        if (recent.size > 1) {
            Spacer(Modifier.height(20.dp))
            Text("此前听过", color = colors.textSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        recent.drop(1).forEach { track ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(track.copyLabel(), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TrackMetadataLine(track)
                }
                LiquidGlassMiniIconButton(
                    Icons.Rounded.ContentCopy, "复制${track.title}", { onCopyTrack(track.copyLabel()) }, size = 44.dp
                )
            }
            if (track !== recent.last()) HorizontalDivider(color = colors.borderHairline)
        }
    }
}

@Composable
private fun TrackMetadataLine(track: TrackPlay) {
    val context = LocalContext.current
    val app = remember(track.packageName, context) { MusicAppClassifier.label(track.packageName, context) }
    val time = trackClock.format(Instant.ofEpochMilli(track.startTime).atZone(ZoneId.systemDefault()))
    val seconds = track.durationMs.coerceAtLeast(0L) / 1000
    val duration = String.format(Locale.US, "%d:%02d", seconds / 60, seconds % 60)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        val color = LocalEarStatsColors.current.textSecondary
        Text("$time ·", fontSize = 12.sp, color = color)
        Text(app, Modifier.weight(1f, fill = false), fontSize = 12.sp, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("· $duration", fontSize = 12.sp, color = color)
    }
}
