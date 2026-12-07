package com.earstats.app.ui.screens

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.earstats.app.data.*
import com.earstats.app.ui.MainUiState
import com.earstats.app.ui.components.*
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt

internal fun deviceDuration(ms: Long) = "${ms / 3600000}h ${ms / 60000 % 60}min"
internal val DeviceType.caption get() = when (this) {
    DeviceType.TWS -> "TWS"; DeviceType.OVER_EAR -> "头戴式"; DeviceType.WIRED -> "有线耳机"
    DeviceType.NECKBAND -> "颈挂式"; DeviceType.UNKNOWN -> "其他"
}

@Composable internal fun DeviceBadge(label: String, live: Boolean = false) {
    val c = LocalEarStatsColors.current
    Text(label, Modifier.background(c.innerSurface, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
        color = if (live) c.safeGreen else c.textSecondary, fontSize = 12.sp)
}

@Composable fun DevicesScreen(uiState: MainUiState, onOpenSettings: () -> Unit, onOpenDevice: (String) -> Unit, modifier: Modifier = Modifier) {
    val c = LocalEarStatsColors.current
    val context = LocalContext.current.applicationContext
    val devices = uiState.allDevices
    val totals by produceState<Map<String, Pair<Long, Long>>>(emptyMap(), context) {
        val repo = withContext(Dispatchers.IO) { EarStatsRepository.getInstance(context) }
        repo.changeTick.collectLatest {
            value = withContext(Dispatchers.IO) {
                val snapshot = repo.analytics()
                repo.devices().associate { d -> val s = snapshot.deviceDetailStats(d.deviceId)
                    d.deviceId to ((s?.totalWearMs ?: 0L) to (s?.totalMusicMs ?: 0L)) }
            }
        }
    }
    val totalWear = devices.sumOf { totals[it.deviceId]?.first ?: 0L }
    val totalMusic = devices.sumOf { totals[it.deviceId]?.second ?: 0L }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = filter?.takeIf { id -> devices.any { it.deviceId == id } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start=20.dp, end=20.dp, top=20.dp, bottom=116.dp), verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item { Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            Text("设备", fontSize=36.sp, fontWeight=FontWeight.Bold); CircularIconButton(Icons.Rounded.Settings, "设置", onOpenSettings)
        } }
        item { MatteCard(Modifier.fillMaxWidth()) {
            Text("全部耳机 · ${devices.size} 台", fontWeight=FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp)); DurationText(totalWear)
            Text("累计佩戴   /   听歌 ${deviceDuration(totalMusic)}", color=c.textSecondary)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                FilterChip(selected == null, { filter=null }, { Text("全部") })
                devices.forEach { d -> FilterChip(selected == d.deviceId, { filter=d.deviceId }, { Text(d.displayName) }) }
            }
        } }
        if (devices.isEmpty()) item { Text("暂无设备，连接耳机后将在这里显示。", color=c.textSecondary) }
        items(devices.filter { selected == null || it.deviceId == selected }, key={ it.deviceId }) { d ->
            val (wear, music) = totals[d.deviceId] ?: (0L to 0L)
            val share = (wear.toFloat()/totalWear.coerceAtLeast(1L)).coerceIn(0f,1f)
            MatteCard(Modifier.fillMaxWidth(), onClick={ onOpenDevice(d.deviceId) }) {
                Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                    InnerWellCard { DeviceIcon(d.iconKey, Modifier.size(42.dp)) }
                    Column { Text(d.displayName, fontWeight=FontWeight.Bold, fontSize=19.sp)
                        Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) { DeviceBadge(d.deviceType.caption)
                            if (uiState.activeState.isConnected && uiState.activeState.device?.deviceId == d.deviceId) DeviceBadge("已连接", true)
                        }
                    }
                }
                Spacer(Modifier.height(16.dp)); Text("佩戴 ${deviceDuration(wear)}   ·   听歌 ${deviceDuration(music)}")
                Text("占全部佩戴时长 ${(share*100).roundToInt()}%", color=c.textSecondary, fontSize=12.sp)
                Spacer(Modifier.height(6.dp)); LinearProgressIndicator(progress={ share }, modifier=Modifier.fillMaxWidth(), color=c.wearAccent, trackColor=c.barTrack)
            }
        }
    }
}
