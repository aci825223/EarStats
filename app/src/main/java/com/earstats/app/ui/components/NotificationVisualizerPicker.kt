package com.earstats.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.HeadphoneDevice
import com.earstats.app.data.NotificationVisualizerStyle
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val TAU = 6.2831855f
private const val TIDE_SEGMENTS = 40
private const val VEIL_SEGMENTS = 36

/**
 * Live 60fps preview picker for the rich notification's acoustic visualizer styles.
 *
 * Performance contract:
 * - Exactly ONE shared frame clock ([LaunchedEffect] + [withFrameNanos]) drives the whole picker.
 * - The clock (and the preview energy spring) are ONLY read inside `Canvas` draw lambdas, so the
 *   composable tree experiences 0 recompositions per second while all five canvases animate.
 * - All [Path] instances are reused via [VisualizerScratch]; static [Brush] gradients are cached
 *   with `remember` per theme/style.
 */
@Composable
fun NotificationVisualizerPicker(
    selectedStyle: NotificationVisualizerStyle,
    activeDevice: HeadphoneDevice?,
    isPlayingNow: Boolean,
    onSelectStyle: (NotificationVisualizerStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val haptic = LocalHapticFeedback.current

    // Single shared time source: written once per frame, read only in draw scopes.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                clock.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    // Local preview state seeded from the real playback state; users can toggle to watch the
    // smooth rise (playing) and settle (idle) transition live.
    var previewPlaying by remember { mutableStateOf(isPlayingNow) }
    LaunchedEffect(isPlayingNow) { previewPlaying = isPlayingNow }
    val energyState = animateFloatAsState(
        targetValue = if (previewPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = 640, easing = FastOutSlowInEasing),
        label = "visualizer_preview_energy"
    )

    val selectedPalette = remember(selectedStyle, isLight) { paletteFor(selectedStyle, isLight) }
    val resolvedAccent = activeDevice?.let {
        DeviceAccentPalette.resolve(it.deviceId, it.accentColorHex, isLight)
    } ?: c.musicAccent
    val styleRows = remember { NotificationVisualizerStyle.entries.chunked(2) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Live simulated notification capsule preview
        InnerWellCard(Modifier.fillMaxWidth(), cornerRadius = 22.dp) {
            Box(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activeDevice != null) {
                        DeviceVisual(
                            iconKey = activeDevice.iconKey,
                            photoPath = activeDevice.customPhotoPath,
                            accentColor = resolvedAccent,
                            size = 42.dp,
                            cornerRadius = 14.dp,
                            framed = false
                        )
                    } else {
                        Box(
                            Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.06f))
                                .border(0.75.dp, c.borderHairline, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Headphones,
                                contentDescription = null,
                                tint = c.textSecondary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = activeDevice?.displayName ?: "耳迹 · 静默守候中",
                            color = c.textPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (previewPlaying) "♪ 听歌律动 · ${selectedStyle.label}声波" else "☾ 静默待机 · 轻柔呼吸",
                            color = c.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    LiveVisualizerCanvas(
                        style = selectedStyle,
                        clock = clock,
                        energy = energyState,
                        isLight = isLight,
                        modifier = Modifier
                            .width(98.dp)
                            .height(44.dp)
                    )
                }
            }
            Spacer(Modifier.height(9.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LiquidGlassBadge(
                    text = "${selectedStyle.label} · ${selectedStyle.englishTag}",
                    accentColor = selectedPalette.primary
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "实时通知栏预览",
                    color = c.textTertiary,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }
            Spacer(Modifier.height(8.dp))
            PreviewModeToggle(
                isPlaying = previewPlaying,
                onToggle = { playing ->
                    if (playing != previewPlaying) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        previewPlaying = playing
                    }
                }
            )
        }

        // 2x2 glass grid of all four visualizer styles, each with its own live demo canvas
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            styleRows.forEach { rowStyles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowStyles.forEach { style ->
                        VisualizerStyleCard(
                            style = style,
                            selected = style == selectedStyle,
                            clock = clock,
                            isLight = isLight,
                            palette = remember(style, isLight) { paletteFor(style, isLight) },
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectStyle(style)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewModeToggle(
    isPlaying: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    Row(
        modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(if (isLight) Color.Black.copy(alpha = 0.045f) else Color.White.copy(alpha = 0.055f))
            .border(0.75.dp, c.borderHairline, CircleShape)
            .padding(2.dp)
            .selectableGroup(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ModeToggleSegment(
            text = "♪ 听歌律动",
            selected = isPlaying,
            onClick = { onToggle(true) },
            modifier = Modifier.weight(1f)
        )
        ModeToggleSegment(
            text = "☾ 静默待机",
            selected = !isPlaying,
            onClick = { onToggle(false) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ModeToggleSegment(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c == EarStatsLightColors
    val selectedBg = if (isLight) Color(0xFF14151B) else Color(0xFFF6F7FB)
    val selectedFg = if (isLight) Color.White else Color(0xFF0A0A0E)
    Box(
        modifier
            .clip(CircleShape)
            .background(if (selected) selectedBg else Color.Transparent)
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (selected) selectedFg else c.textSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun VisualizerStyleCard(
    style: NotificationVisualizerStyle,
    selected: Boolean,
    clock: FloatState,
    isLight: Boolean,
    palette: VisualizerPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val accent = c.musicAccent
    val accentText = if (isLight) accent else lerp(accent, Color.White, 0.34f)
    val shape = remember { RoundedCornerShape(20.dp) }
    val wellShape = remember { RoundedCornerShape(14.dp) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.972f else 1f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
        label = "visualizer_card_scale"
    )
    val cardTint = if (isLight) Color.White.copy(alpha = 0.86f) else Color(0xFF1A1B23).copy(alpha = 0.82f)
    val borderBrush = remember(selected, isLight, accent, c.borderHairline) {
        if (selected) {
            Brush.linearGradient(
                colors = listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.34f), accent.copy(alpha = 0.72f)),
                start = Offset.Zero,
                end = Offset.Infinite
            )
        } else {
            Brush.linearGradient(
                colors = listOf(c.borderHairline, c.borderHairline),
                start = Offset.Zero,
                end = Offset.Infinite
            )
        }
    }

    Column(
        modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .background(cardTint)
            .drawWithCache {
                val glowBrush = Brush.radialGradient(
                    colors = listOf(
                        accent.copy(alpha = if (isLight) 0.16f else 0.26f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.04f),
                    radius = size.maxDimension * 0.95f
                )
                onDrawBehind { if (selected) drawRect(glowBrush) }
            }
            .border(if (selected) 1.2.dp else 0.8.dp, borderBrush, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(10.dp)
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(wellShape)
                .background(if (isLight) Color(0xFF0E1018).copy(alpha = 0.055f) else Color(0xFF07080C).copy(alpha = 0.66f))
                .border(0.7.dp, c.borderHairline.copy(alpha = 0.55f), wellShape)
        ) {
            LiveVisualizerCanvas(
                style = style,
                clock = clock,
                energy = null,
                isLight = isLight,
                modifier = Modifier.fillMaxSize()
            )
            if (selected) {
                Row(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (isLight) 0.16f else 0.24f))
                        .border(0.7.dp, accent.copy(alpha = 0.42f), CircleShape)
                        .padding(start = 4.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(10.dp)
                    )
                    Text(
                        text = "使用中",
                        color = accentText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = style.label,
                color = c.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = style.englishTag,
                color = if (selected) accentText else c.textTertiary,
                fontSize = 9.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.3.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(
            text = style.subtitle,
            color = c.textSecondary,
            fontSize = 10.5.sp,
            lineHeight = 14.sp,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Live Canvas rendering (zero per-frame allocations: cached paths, brushes & palette per theme)
// ---------------------------------------------------------------------------------------------

@Composable
private fun LiveVisualizerCanvas(
    style: NotificationVisualizerStyle,
    clock: FloatState,
    energy: State<Float>?,
    isLight: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = remember(style, isLight) { paletteFor(style, isLight) }
    val brushes = remember(style, isLight) { VisualizerBrushCache(palette, isLight) }
    val scratch = remember { VisualizerScratch() }
    Canvas(modifier) {
        val t = clock.floatValue
        val e = energy?.value ?: 1f
        when (style) {
            NotificationVisualizerStyle.MOONLIT_TIDE -> drawMoonlitTide(t, e, palette, brushes, scratch)
            NotificationVisualizerStyle.ETHEREAL_STAFF -> drawEtherealStaff(t, e, palette, brushes, scratch)
            NotificationVisualizerStyle.SILK_NOTES -> drawSilkNotes(t, e, palette)
            NotificationVisualizerStyle.AURORA_VEIL -> drawAuroraVeil(t, e, palette, brushes, scratch)
        }
    }
}

private data class VisualizerPalette(
    val primary: Color,
    val secondary: Color,
    val glow: Color,
    val core: Color,
    val veilA: Color,
    val veilB: Color
)

private fun paletteFor(style: NotificationVisualizerStyle, isLight: Boolean): VisualizerPalette = when (style) {
    NotificationVisualizerStyle.MOONLIT_TIDE -> if (isLight) VisualizerPalette(
        primary = Color(0xFF4C63C8),
        secondary = Color(0xFF7A67D8),
        glow = Color(0xFF5F78E8),
        core = Color(0xFFFFFFFF),
        veilA = Color(0xFF7C93F2),
        veilB = Color(0xFFB7A6F8)
    ) else VisualizerPalette(
        primary = Color(0xFFAFC4FF),
        secondary = Color(0xFFE2DCFF),
        glow = Color(0xFF8EA8FF),
        core = Color(0xFFFFFFFF),
        veilA = Color(0xFF9DB4FF),
        veilB = Color(0xFFD7C8FF)
    )

    NotificationVisualizerStyle.ETHEREAL_STAFF -> if (isLight) VisualizerPalette(
        primary = Color(0xFFB97418),
        secondary = Color(0xFFD9932E),
        glow = Color(0xFFE8A33A),
        core = Color(0xFFFFF7E8),
        veilA = Color(0xFFF0B55E),
        veilB = Color(0xFFF6D6A0)
    ) else VisualizerPalette(
        primary = Color(0xFFF3C583),
        secondary = Color(0xFFFFE2B8),
        glow = Color(0xFFFFB45E),
        core = Color(0xFFFFF8EA),
        veilA = Color(0xFFFFC98A),
        veilB = Color(0xFFFFE2B0)
    )

    NotificationVisualizerStyle.SILK_NOTES -> if (isLight) VisualizerPalette(
        primary = Color(0xFF5D6B84),
        secondary = Color(0xFF7A8BA8),
        glow = Color(0xFF2F5FA8),
        core = Color(0xFFFFFFFF),
        veilA = Color(0xFFC7D3EA),
        veilB = Color(0xFFA9C2FF)
    ) else VisualizerPalette(
        primary = Color(0xFFD5DDEC),
        secondary = Color(0xFFB8C8E8),
        glow = Color(0xFF9FBFFF),
        core = Color(0xFFFFFFFF),
        veilA = Color(0xFFC7D3EA),
        veilB = Color(0xFFA9C2FF)
    )

    NotificationVisualizerStyle.AURORA_VEIL -> if (isLight) VisualizerPalette(
        primary = Color(0xFF0E937E),
        secondary = Color(0xFFD9733F),
        glow = Color(0xFF5B4FCF),
        core = Color(0xFF3E3AA5),
        veilA = Color(0xFF2FAE96),
        veilB = Color(0xFFE88C5B)
    ) else VisualizerPalette(
        primary = Color(0xFF7CECD1),
        secondary = Color(0xFFFFB58F),
        glow = Color(0xFFB79CFF),
        core = Color(0xFFFFFFFF),
        veilA = Color(0xFF74E6CC),
        veilB = Color(0xFFFFAE86)
    )
}

private fun horizontalFadeBrush(color: Color): Brush = Brush.horizontalGradient(
    0f to Color.Transparent,
    0.08f to color.copy(alpha = 0.55f),
    0.22f to color,
    0.78f to color,
    0.92f to color.copy(alpha = 0.55f),
    1f to Color.Transparent
)

private fun previewFrameBrush(palette: VisualizerPalette, isLight: Boolean): Brush = Brush.verticalGradient(
    0f to palette.veilA.copy(alpha = if (isLight) 0.30f else 0.34f),
    0.5f to palette.glow.copy(alpha = if (isLight) 0.10f else 0.12f),
    1f to palette.veilB.copy(alpha = if (isLight) 0.28f else 0.32f)
)

private class VisualizerBrushCache(palette: VisualizerPalette, isLight: Boolean) {
    val primaryFade: Brush = horizontalFadeBrush(palette.primary)
    val secondaryFade: Brush = horizontalFadeBrush(palette.secondary)
    val veil: Brush = previewFrameBrush(palette, isLight)
}

private class VisualizerScratch {
    val pathA = Path()
    val pathB = Path()
    val veilPath = Path()
    val curveY1 = FloatArray(VEIL_SEGMENTS + 1)
    val curveY2 = FloatArray(VEIL_SEGMENTS + 1)
}

// --- 1. Moonlit Tide: three phase-offset silk ribbons + gliding moonlit glints ----------------

private fun moonlitY(
    nx: Float,
    cy: Float,
    yShift: Float,
    amp: Float,
    ampJ: Float,
    freq: Float,
    t: Float,
    speed: Float,
    phase: Float
): Float {
    val env = sin((nx * PI).toFloat()).coerceAtLeast(0f)
    return cy + yShift + amp * ampJ * (0.72f + 0.28f * env) * sin(freq * nx + t * speed + phase)
}

private fun DrawScope.drawMoonlitTide(
    t: Float,
    e: Float,
    p: VisualizerPalette,
    brushes: VisualizerBrushCache,
    scratch: VisualizerScratch
) {
    val w = size.width
    val h = size.height
    val cy = h * 0.52f
    val amp = h * 0.185f * (0.2f + 0.8f * e)
    val glowF = 0.3f + 0.7f * e
    val glowWidth = (w * 0.035f).coerceIn(3.2f, 5.5f)
    val mainWidth = (w * 0.0115f).coerceIn(1.15f, 1.85f)
    val softWidth = (w * 0.0085f).coerceIn(0.95f, 1.45f)
    val glintWidth = (w * 0.016f).coerceIn(1.5f, 2.5f)
    val glintGlowWidth = (w * 0.045f).coerceIn(4f, 7f)
    val glintRadius = (min(w, h) * 0.034f).coerceIn(1.1f, 2.1f)

    for (j in 0 until 3) {
        val ampJ = when (j) {
            0 -> 1f
            1 -> 0.82f
            else -> 0.64f
        }
        val freq = TAU * when (j) {
            0 -> 1.0f
            1 -> 1.28f
            else -> 0.82f
        }
        val speed = when (j) {
            0 -> 0.92f
            1 -> -0.68f
            else -> 0.52f
        }
        val phase = when (j) {
            0 -> 0.4f
            1 -> 2.5f
            else -> 4.6f
        }
        val yShift = when (j) {
            0 -> 0f
            1 -> amp * 0.12f
            else -> -amp * 0.10f
        }
        val color = if (j == 1) p.secondary else p.primary
        val fadeBrush = if (j == 1) brushes.secondaryFade else brushes.primaryFade
        val strokeW = if (j == 0) mainWidth else softWidth
        val alphaMul = when (j) {
            0 -> 1f
            1 -> 0.9f
            else -> 0.72f
        }

        val path = scratch.pathA
        path.reset()
        for (s in 0..TIDE_SEGMENTS) {
            val nx = s / TIDE_SEGMENTS.toFloat()
            val x = nx * w
            val y = moonlitY(nx, cy, yShift, amp, ampJ, freq, t, speed, phase)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = color.copy(alpha = 0.16f * glowF * alphaMul),
            style = Stroke(width = glowWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            brush = fadeBrush,
            alpha = alphaMul,
            style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Sliding moonlit sheen segment that follows the ribbon's tangent
        val uN = 0.5f + 0.34f * sin(t * (0.36f + 0.05f * j) + j * 2.15f)
        val halfLong = 0.17f
        val halfShort = 0.055f
        val glintPath = scratch.pathB
        glintPath.reset()
        for (s in 0..8) {
            val nx = (uN - halfLong) + 2f * halfLong * (s / 8f)
            val x = nx * w
            val y = moonlitY(nx, cy, yShift, amp, ampJ, freq, t, speed, phase)
            if (s == 0) glintPath.moveTo(x, y) else glintPath.lineTo(x, y)
        }
        drawPath(
            path = glintPath,
            color = p.core.copy(alpha = 0.14f * glowF * alphaMul),
            style = Stroke(width = glintGlowWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        glintPath.reset()
        for (s in 0..6) {
            val nx = (uN - halfShort) + 2f * halfShort * (s / 6f)
            val x = nx * w
            val y = moonlitY(nx, cy, yShift, amp, ampJ, freq, t, speed, phase)
            if (s == 0) glintPath.moveTo(x, y) else glintPath.lineTo(x, y)
        }
        drawPath(
            path = glintPath,
            color = p.core.copy(alpha = 0.88f * glowF * alphaMul),
            style = Stroke(width = glintWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val gx = uN * w
        val gy = moonlitY(uN, cy, yShift, amp, ampJ, freq, t, speed, phase)
        drawCircle(color = p.glow.copy(alpha = 0.35f * glowF * alphaMul), radius = glintRadius * 2.6f, center = Offset(gx, gy))
        drawCircle(color = p.core.copy(alpha = 0.92f * glowF * alphaMul), radius = glintRadius, center = Offset(gx, gy))
    }
}

// --- 2. Ethereal Staff: five flowing staff strings + champagne note with comet tail ----------

private fun staffStringY(
    x: Float,
    k: Float,
    t: Float,
    phase: Float,
    amp: Float,
    baseY: Float,
    bx: Float,
    invSigmaSq: Float,
    pull: Float,
    e: Float
): Float {
    val dx = x - bx
    val g = exp((-dx * dx * invSigmaSq).toDouble()).toFloat()
    return baseY + amp * sin(k * x * 1.15f + t * 1.05f + phase) + pull * 0.42f * e * g
}

private fun DrawScope.drawEtherealStaff(
    t: Float,
    e: Float,
    p: VisualizerPalette,
    brushes: VisualizerBrushCache,
    scratch: VisualizerScratch
) {
    val w = size.width
    val h = size.height
    val cy = h * 0.5f
    val glowF = 0.28f + 0.72f * e
    val amp = h * 0.042f * (0.18f + 0.82f * e)
    val spacing = h * 0.128f * (0.84f + 0.16f * sin(t * 0.62f))
    val k = TAU / w
    val lineW = (w * 0.0095f).coerceIn(1.05f, 1.7f)
    val glowW = (w * 0.034f).coerceIn(3.2f, 5.4f)
    val sigma = w * 0.10f
    val invSigmaSq = 1f / (sigma * sigma)

    val u = t * 0.58f
    val melodyAmp = h * 0.205f * (0.24f + 0.76f * e)
    val bx = (0.5f + 0.40f * sin(u)) * w
    val by = cy + melodyAmp * sin(1.75f * u + 0.9f)

    for (i in 0 until 5) {
        val baseY = cy + (i - 2) * spacing
        val phase = i * 0.74f
        val pull = (by - baseY).coerceIn(-spacing * 1.4f, spacing * 1.4f)
        val path = scratch.pathA
        path.reset()
        for (s in 0..32) {
            val x = (s / 32f) * w
            val y = staffStringY(x, k, t, phase, amp, baseY, bx, invSigmaSq, pull, e)
            if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        val isEven = i % 2 == 0
        val lineColor = if (isEven) p.primary else p.secondary
        val fade = if (isEven) brushes.primaryFade else brushes.secondaryFade
        drawPath(
            path = path,
            color = lineColor.copy(alpha = 0.13f * glowF),
            style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            brush = fade,
            alpha = 0.64f,
            style = Stroke(width = lineW, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Localized glow / touch highlight when the warm note brushes against this string
        val dy = by - baseY
        val touch = exp((-(dy * dy) / (spacing * spacing * 0.42f)).toDouble()).toFloat()
        if (touch > 0.08f) {
            val halfW = w * 0.07f
            val xa = (bx - halfW).coerceAtLeast(0f)
            val xb = (bx + halfW).coerceAtMost(w)
            val ya = staffStringY(xa, k, t, phase, amp, baseY, bx, invSigmaSq, pull, e)
            val yb = staffStringY(xb, k, t, phase, amp, baseY, bx, invSigmaSq, pull, e)
            drawLine(
                color = p.core.copy(alpha = (0.28f + 0.58f * touch) * glowF),
                start = Offset(xa, ya),
                end = Offset(xb, yb),
                strokeWidth = lineW * (1.25f + 0.6f * touch),
                cap = StrokeCap.Round
            )
        }
    }

    // Comet tail trailing along the melodic curve
    val beadRadius = (min(w, h) * 0.058f).coerceIn(2.4f, 4.6f)
    val trailCount = 9
    for (q in trailCount downTo 1) {
        val uq = u - q * 0.065f
        val f = 1f - q / (trailCount + 1f)
        val xq = (0.5f + 0.40f * sin(uq)) * w
        val yq = cy + melodyAmp * sin(1.75f * uq + 0.9f)
        val r = beadRadius * (0.30f + 0.62f * f)
        drawCircle(color = p.glow.copy(alpha = 0.20f * f * f * glowF), radius = r * 1.9f, center = Offset(xq, yq))
        drawCircle(color = p.secondary.copy(alpha = 0.34f * f * f * glowF), radius = r * 0.85f, center = Offset(xq, yq))
    }
    // Warm champagne bead
    val beadCenter = Offset(bx, by)
    drawCircle(color = p.glow.copy(alpha = 0.16f * glowF), radius = beadRadius * 3.8f, center = beadCenter)
    drawCircle(color = p.primary.copy(alpha = 0.34f * glowF), radius = beadRadius * 2.2f, center = beadCenter)
    drawCircle(color = p.secondary.copy(alpha = 0.72f * glowF), radius = beadRadius * 1.25f, center = beadCenter)
    drawCircle(color = p.core.copy(alpha = 0.96f * glowF), radius = beadRadius * 0.85f, center = beadCenter)
}

// --- 3. Silk Notes: ultra-fine silver short strings + sweeping double-Gaussian peaks ----------

private fun DrawScope.drawSilkNotes(
    t: Float,
    e: Float,
    p: VisualizerPalette
) {
    val w = size.width
    val h = size.height
    val cy = h * 0.5f
    val glowF = 0.25f + 0.75f * e
    val count = 20
    val margin = w * 0.05f
    val span = w - margin * 2f
    val strokeW = (w * 0.0072f).coerceIn(1.0f, 1.55f)
    val glowW = strokeW * 4.2f
    val bobAmp = h * 0.032f * (0.3f + 0.7f * e)
    val invSigma1 = 1f / (0.145f * 0.145f)
    val invSigma2 = 1f / (0.125f * 0.125f)

    for (i in 0 until count) {
        val nx = (margin + (i + 0.5f) / count * span) / w
        val dx1 = nx - 0.42f
        val dx2 = nx - 0.69f
        val g1 = exp((-dx1 * dx1 * invSigma1).toDouble()).toFloat()
        val g2 = 0.86f * exp((-dx2 * dx2 * invSigma2).toDouble()).toFloat()
        val gauss = max(g1, g2)
        val pulse = 0.70f + 0.30f * sin(t * 2.1f - nx * 8.5f)
        val lev = (gauss * pulse).coerceIn(0f, 1f) * (0.22f + 0.78f * e)
        val x = margin + (i + 0.5f) / count * span
        val yc = cy + bobAmp * sin(nx * 5.4f - t * 1.5f)
        val half = h * 0.075f + h * 0.355f * lev
        val top = Offset(x, yc - half)
        val bottom = Offset(x, yc + half)
        if (lev > 0.22f) {
            drawLine(
                color = p.glow.copy(alpha = 0.14f * lev * glowF),
                start = top,
                end = bottom,
                strokeWidth = glowW,
                cap = StrokeCap.Round
            )
        }
        val tint = lerp(p.primary, p.glow, (lev * 0.85f).coerceIn(0f, 1f))
        drawLine(
            color = tint.copy(alpha = (0.22f + 0.70f * lev) * glowF),
            start = top,
            end = bottom,
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
    }
}

// --- 4. Aurora Veil: two braided silk arcs + translucent mint/apricot refraction veil ---------

private fun DrawScope.drawAuroraVeil(
    t: Float,
    e: Float,
    p: VisualizerPalette,
    brushes: VisualizerBrushCache,
    scratch: VisualizerScratch
) {
    val w = size.width
    val h = size.height
    val cy = h * 0.5f
    val glowF = 0.28f + 0.72f * e
    val amp = h * 0.225f * (0.2f + 0.8f * e)
    val freq = TAU * 1.08f
    val lineW1 = (w * 0.0125f).coerceIn(1.25f, 1.95f)
    val lineW2 = (w * 0.0105f).coerceIn(1.05f, 1.65f)
    val glowW = (w * 0.038f).coerceIn(3.6f, 6f)
    val p1 = t * 0.52f
    val p2 = p1 + 2.35f

    val path1 = scratch.pathA
    val path2 = scratch.pathB
    val veil = scratch.veilPath
    path1.reset()
    path2.reset()
    for (s in 0..VEIL_SEGMENTS) {
        val nx = s / VEIL_SEGMENTS.toFloat()
        val x = nx * w
        val env = 0.78f + 0.22f * sin((nx * PI).toFloat())
        val y1 = cy + amp * env * (0.68f * sin(freq * nx + p1) + 0.32f * sin(freq * 1.85f * nx - t * 0.44f + 0.7f))
        val y2 = cy + amp * env * (0.68f * sin(freq * nx + p2) + 0.32f * sin(freq * 1.85f * nx + t * 0.38f + 2.6f))
        scratch.curveY1[s] = y1
        scratch.curveY2[s] = y2
        if (s == 0) {
            path1.moveTo(x, y1)
            path2.moveTo(x, y2)
        } else {
            path1.lineTo(x, y1)
            path2.lineTo(x, y2)
        }
    }

    veil.reset()
    veil.addPath(path1)
    for (s in VEIL_SEGMENTS downTo 0) {
        veil.lineTo((s / VEIL_SEGMENTS.toFloat()) * w, scratch.curveY2[s])
    }
    veil.close()
    drawPath(path = veil, brush = brushes.veil, alpha = 0.42f + 0.58f * e)

    drawPath(
        path = path1,
        color = p.primary.copy(alpha = 0.16f * glowF),
        style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path1,
        brush = brushes.primaryFade,
        style = Stroke(width = lineW1, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path2,
        color = p.secondary.copy(alpha = 0.15f * glowF),
        style = Stroke(width = glowW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = path2,
        brush = brushes.secondaryFade,
        style = Stroke(width = lineW2, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    // Refraction sparkles suspended inside the veil between the two silk arcs
    val sparkleRadius = (min(w, h) * 0.032f).coerceIn(1.0f, 1.9f)
    for (k in 0 until 3) {
        val nx = when (k) {
            0 -> 0.27f
            1 -> 0.55f
            else -> 0.80f
        }
        val idx = (nx * VEIL_SEGMENTS).toInt().coerceIn(0, VEIL_SEGMENTS)
        val gap = kotlin.math.abs(scratch.curveY1[idx] - scratch.curveY2[idx])
        val twinkle = 0.5f + 0.5f * sin(t * (1.1f + 0.23f * k) + k * 2.4f)
        val alpha = ((gap / (h * 0.30f)).coerceIn(0f, 1f) * (0.25f + 0.75f * twinkle) * glowF)
        if (alpha > 0.06f) {
            val midY = (scratch.curveY1[idx] + scratch.curveY2[idx]) * 0.5f
            val center = Offset(nx * w, midY)
            drawCircle(color = p.glow.copy(alpha = 0.30f * alpha), radius = sparkleRadius * 2.4f, center = center)
            drawCircle(color = p.core.copy(alpha = 0.85f * alpha), radius = sparkleRadius, center = center)
        }
    }
}
