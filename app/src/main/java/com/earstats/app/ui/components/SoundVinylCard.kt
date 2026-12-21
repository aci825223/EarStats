package com.earstats.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.earstats.app.data.DeviceIconKey
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.MoodSummary
import com.earstats.app.data.TodaySummary
import com.earstats.app.features.*
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EarRestProgressStrip(status: EarRestStatus, modifier: Modifier = Modifier) {
    if (status.phase == EarRestPhase.OFF || status.phase == EarRestPhase.DISMISSED) return
    val colors = LocalEarStatsColors.current
    val progress = status.progress.coerceIn(0f, 1f)
    val label = when (status.phase) {
        EarRestPhase.PENDING_SONG_END -> "听完这首再提醒"
        EarRestPhase.SNOOZED -> "听息提醒已稍后"
        EarRestPhase.READY_TO_NOTIFY -> "听息时间到了"
        else -> "听息进度 ${(progress * 100).roundToInt()}%"
    }
    Canvas(modifier.widthIn(max = 176.dp).fillMaxWidth().height(12.dp).semantics { contentDescription = label }) {
        val step = size.width / 24
        val r = minOf(step * 0.28f, 2.dp.toPx())
        repeat(24) { i ->
            val lit = (progress * 24 - i).coerceIn(0f, 1f)
            val tint = lerp(colors.textTertiary.copy(alpha = 0.28f), colors.warnAmber, lit)
            drawCircle(tint, r, Offset((i + 0.5f) * step, center.y))
        }
    }
}

@Composable
fun SoundVinylCard(
    today: TodaySummary,
    devices: List<HeadphoneDevice>,
    moodSummary: MoodSummary?,
    onSharePoster: (File) -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val date = LocalDate.now()
    val model = remember(today, devices, moodSummary?.current?.mood, date, colors) {
        val record = buildVinylRecord(today, devices, moodSummary, colors.musicAccent.toArgb(), date)
        val device = record.primaryDevice
        if (device == null) record else record.copy(
            accentColorInt = DeviceAccentPalette.resolve(device.deviceId, device.accentColorHex, false).toArgb()
        )
    }
    val accent = model.primaryDevice?.let {
        DeviceAccentPalette.resolve(it.deviceId, it.accentColorHex, colors == EarStatsLightColors)
    } ?: colors.musicAccent
    var preview by remember { mutableStateOf<VinylRecordModel?>(null) }
    MatteCard(modifier.fillMaxWidth(), ambientGlow = accent, contentPadding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("声纹唱片", Modifier.weight(1f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            LiquidGlassBadge("${model.uniqueTrackCount} 首 · ${model.moodLabel}", accentColor = accent)
        }
        VinylDisc(model, accent)
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("● 佩戴 ${formatCompactDuration(model.totalWearMs)}", color = colors.wearAccent, fontSize = 12.sp)
                Text("● 听歌 ${formatCompactDuration(model.totalMusicMs)}", color = accent, fontSize = 12.sp)
            }
            LiquidGlassPillButton("导出声纹海报", { preview = model }, accent = true)
        }
    }
    preview?.let { PosterDialog(it, onSharePoster, onToast) { preview = null } }
}

private val discPoints = vinylRings.flatten()

/**
 * Pre-projected 276-point vinyl dot field: unit circle vectors (x, y) and static dot-state
 * ordinals, so scrolling past the card never recomputes polar math or per-dot collections.
 */
private class VinylDotField(
    val count: Int,
    val unitX: FloatArray,
    val unitY: FloatArray,
    val stateOrdinal: IntArray
)

private fun buildVinylDotField(model: VinylRecordModel): VinylDotField {
    val count = discPoints.size
    val ux = FloatArray(count)
    val uy = FloatArray(count)
    val states = IntArray(count)
    for (i in 0 until count) {
        val p = discPoints[i]
        ux[i] = p.x
        uy[i] = p.y
        states[i] = model.slots.getOrNull(i)?.state?.ordinal ?: VinylDotState.EMPTY.ordinal
    }
    return VinylDotField(count, ux, uy, states)
}

@Composable
private fun ColumnScope.VinylDisc(model: VinylRecordModel, accent: Color) {
    val colors = LocalEarStatsColors.current
    val selectedState = remember(model.dateLabel) { mutableIntStateOf(-1) }
    val selected = selectedState.intValue
    val slot = model.slots.getOrNull(selected)
    val caption = if (slot == null) "从零点顺时针 · 轻点唱片查看记录" else {
        val time = String.format(Locale.US, "%02d:%02d", slot.hour, slot.minute)
        val track = slot.trackTitle ?: when (slot.state) {
            VinylDotState.EMPTY -> "未佩戴"
            VinylDotState.WEAR -> "佩戴中"
            VinylDotState.MUSIC -> "听歌中"
        }
        listOfNotNull(time, slot.deviceName, track, slot.trackArtist?.takeIf { it.isNotBlank() }).joinToString(" · ")
    }
    val dotField = remember(model) { buildVinylDotField(model) }
    val orderedActiveSlots = remember(model) {
        model.slots.filter { it.state != VinylDotState.EMPTY }.sortedBy { it.hour * 60 + it.minute }
    }
    BoxWithConstraints(
        Modifier.align(Alignment.CenterHorizontally).widthIn(max = 310.dp).fillMaxWidth().aspectRatio(1f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            Modifier
                .fillMaxSize()
                .pointerInput(dotField, selectedState) {
                    detectTapGestures { tap ->
                        val delta = (tap - Offset(size.width / 2f, size.height / 2f)) / (size.width * 0.47f)
                        if (delta.getDistance() < 0.44f) {
                            selectedState.intValue = -1
                        } else {
                            var best = -1
                            var bestDist = Float.MAX_VALUE
                            val dx = delta.x
                            val dy = delta.y
                            for (i in 0 until dotField.count) {
                                val ox = dx - dotField.unitX[i]
                                val oy = dy - dotField.unitY[i]
                                val d2 = ox * ox + oy * oy
                                if (d2 < bestDist) {
                                    bestDist = d2
                                    best = i
                                }
                            }
                            selectedState.intValue = best
                        }
                    }
                }
                .semantics {
                    contentDescription = "声纹唱片，$caption"
                    onClick("查看下一条记录") {
                        val current = selectedState.intValue
                        val index = orderedActiveSlots.indexOfFirst { it.slotIndex == current }
                        selectedState.intValue =
                            (orderedActiveSlots.getOrNull(index + 1) ?: orderedActiveSlots.firstOrNull())?.slotIndex ?: -1
                        true
                    }
                }
                .drawWithCache {
                    val radius = size.minDimension * 0.47f
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val dialCenter = Offset(cx, cy)
                    val count = dotField.count
                    val posX = FloatArray(count)
                    val posY = FloatArray(count)
                    val dotRadius = FloatArray(count)
                    // Static color mapping indexed by VinylDotState.ordinal (EMPTY=0, WEAR=1, MUSIC=2)
                    val tintByState = arrayOf(
                        colors.textTertiary.copy(alpha = 0.32f),
                        colors.wearAccent,
                        accent
                    )
                    val musicOrdinal = VinylDotState.MUSIC.ordinal
                    val emptyOrdinal = VinylDotState.EMPTY.ordinal
                    val baseDotRadius = radius * 0.024f
                    val emptyDotRadius = radius * 0.014f
                    for (i in 0 until count) {
                        posX[i] = cx + dotField.unitX[i] * radius
                        posY[i] = cy + dotField.unitY[i] * radius
                        dotRadius[i] = if (dotField.stateOrdinal[i] == emptyOrdinal) emptyDotRadius else baseDotRadius
                    }
                    val glowRadius = radius * 0.038f
                    val glowColor = accent.copy(alpha = 0.15f)
                    val ringDrawStyle = Stroke(0.6.dp.toPx())
                    val ringRadii = FloatArray(19) { i -> radius * (0.46f + i * 0.03f) }
                    val ringColor = colors.textPrimary.copy(alpha = 0.045f)
                    val bgBrush = Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.24f), Color.Transparent),
                        center = dialCenter,
                        radius = radius
                    )
                    val selectedLineColor = colors.textSecondary.copy(alpha = 0.6f)
                    val selectedRingColor = colors.textPrimary
                    val selectedRingRadius = radius * 0.043f
                    val selectedRingStyle = Stroke(1.4.dp.toPx())

                    onDrawBehind {
                        val sel = selectedState.intValue
                        drawCircle(brush = bgBrush, radius = radius, center = dialCenter)
                        for (r in ringRadii) {
                            drawCircle(color = ringColor, radius = r, center = dialCenter, style = ringDrawStyle)
                        }
                        for (index in 0 until count) {
                            val pos = Offset(posX[index], posY[index])
                            val stateOrd = dotField.stateOrdinal[index]
                            if (index == sel) {
                                drawLine(selectedLineColor, dialCenter + (pos - dialCenter) * 0.84f, pos)
                                drawCircle(selectedRingColor, selectedRingRadius, pos, style = selectedRingStyle)
                            }
                            if (stateOrd == musicOrdinal) drawCircle(glowColor, glowRadius, pos)
                            drawCircle(tintByState[stateOrd], dotRadius[index], pos)
                        }
                    }
                }
        ) { }
        DeviceVisual(
            model.primaryDevice?.iconKey ?: DeviceIconKey.OVER_EAR,
            model.primaryDevice?.customPhotoPath, accent, size = maxWidth * 0.37f, cornerRadius = maxWidth * 0.19f
        )
    }
    LiquidGlassBadge(caption, Modifier.align(Alignment.CenterHorizontally))
}

// A Dialog has its own window. Capture a local backdrop instead of sampling the activity layer.
@Composable
internal fun ListeningDialog(
    title: String,
    onDismiss: () -> Unit,
    busy: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    Dialog(onDismissRequest = { if (!busy) onDismiss() }) {
        val backdrop = rememberLayerBackdrop()
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp))) {
            Box(Modifier.matchParentSize().layerBackdrop(backdrop).background(
                Brush.linearGradient(listOf(colors.elevatedSurface, colors.background, colors.innerSurface))
            ))
            CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                MatteCard(Modifier.fillMaxWidth(), ambientGlow = colors.musicAccent) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(title, Modifier.weight(1f), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                        LiquidGlassMiniIconButton(Icons.Rounded.Close, "关闭", onDismiss, enabled = !busy, size = 42.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
                }
            }
        }
    }
}

@Composable
private fun PosterDialog(
    model: VinylRecordModel,
    onSharePoster: (File) -> Unit,
    onToast: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var options by remember { mutableStateOf(VinylExportOptions()) }
    var saving by remember { mutableStateOf(false) }
    ListeningDialog("声纹海报", onDismiss, saving) {
        val current = options
        val bitmap = key(current) {
            produceState<ImageBitmap?>(null, model, current) {
                try {
                    value = withContext(Dispatchers.IO) {
                        VinylPosterExporter.render(context, model, current, 540).asImageBitmap()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    onToast("无法生成预览，请稍后再试")
                    onDismiss()
                }
            }.value
        }
        Box(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 234.dp).fillMaxWidth()
                .aspectRatio(0.75f).clip(RoundedCornerShape(14.dp)).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap == null) CircularProgressIndicator() else Image(bitmap, "海报预览", Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(8.dp))
        PrivacyToggle("显示设备名称", current.showDeviceName, !saving) { options = current.copy(showDeviceName = it) }
        PrivacyToggle("显示听过的歌", current.showTracks, !saving) { options = current.copy(showTracks = it) }
        Spacer(Modifier.height(10.dp))
        LiquidGlassPillButton(
            if (saving) "正在生成…" else "分享海报",
            onClick = {
                saving = true
                scope.launch {
                    try {
                        val file = withContext(Dispatchers.IO) {
                            VinylPosterExporter.renderAndSavePoster(context, model, current)
                        }
                        onSharePoster(file)
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        onToast("分享失败，请检查存储空间和分享应用")
                    } finally {
                        saving = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(), enabled = !saving && bitmap != null, accent = true
        )
    }
}

@Composable
private fun PrivacyToggle(text: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, enabled, Role.Switch, onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), fontSize = 15.sp)
        LiquidToggle({ checked }, onChange, LocalGlassBackdrop.current, Modifier.clearAndSetSemantics {}, enabled)
    }
}
