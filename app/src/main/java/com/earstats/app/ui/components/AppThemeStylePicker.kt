package com.earstats.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.ui.theme.EarStatsFonts
import com.earstats.app.ui.theme.LocalEarStatsColors
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/**
 * 2×2 visual theme picker for the four bundled app themes (Classic · Lumen · Nocturne · Paper).
 *
 * Every card embeds a miniature phone UI painted purely with Compose + Canvas (no bitmaps):
 * - Classic: pure-black / warm-porcelain diagonal cut, obsidian card, amber & indigo dual bars, smoked glass dock.
 * - Lumen: warm sunrise gradient, glass card, floating coral halo bead, coral→rose curve, gradient capsule dock.
 * - Nocturne: velvet obsidian, top ember glow, ultra-thin Outfit numerals, neon filament curve, frosted dark dock.
 * - Paper: archival book paper, deep-espresso specimen frame, Noto Serif numerals, ink curve, ink pill dock.
 *
 * Performance contract:
 * - ONE shared slow-breathing frame clock ([LaunchedEffect] + [withFrameNanos] → [mutableFloatStateOf]) drives
 *   all four mini previews. The clock is read only inside draw scopes, so the picker performs 0 recompositions
 *   per second while every preview keeps breathing.
 * - Per-preview gradients, paths, strokes and coordinates are cached in `drawWithCache`; the draw blocks
 *   allocate nothing per frame.
 */
@Composable
fun AppThemeStylePicker(
    selectedStyle: AppThemeStyle,
    onSelectStyle: (AppThemeStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val haptic = LocalHapticFeedback.current
    val measurer = rememberTextMeasurer()

    // Single shared breathing clock for every mini preview: written once per frame, read only in draw.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                clock.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    val rows = remember { AppThemeStyle.entries.chunked(2) }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            rows.forEach { rowStyles ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowStyles.forEach { style ->
                        ThemeStyleCard(
                            style = style,
                            selected = style == selectedStyle,
                            clock = clock,
                            measurer = measurer,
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
        Text(
            text = "「经典」跟随深色 / 浅色设置；「流光」「纸本」固定浅色氛围；「夜航」固定深色氛围",
            color = c.textTertiary,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            modifier = Modifier.padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun ThemeStyleCard(
    style: AppThemeStyle,
    selected: Boolean,
    clock: FloatState,
    measurer: TextMeasurer,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEarStatsColors.current
    val isLight = c.isLight
    val accent = c.musicAccent
    val accentAlt = c.wearAccent
    val accentText = if (isLight) accent else lerp(accent, Color.White, 0.36f)
    val shape = remember { RoundedCornerShape(22.dp) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.955f else 1f,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 460f),
        label = "theme_card_press"
    )
    val cardTint = if (isLight) Color.White.copy(alpha = 0.88f) else Color(0xFF1A1B23).copy(alpha = 0.84f)
    val borderBrush = remember(selected, isLight, accent, accentAlt, c.borderHairline) {
        if (selected) {
            Brush.linearGradient(
                colors = listOf(accent, accentAlt.copy(alpha = 0.72f), accent.copy(alpha = 0.92f)),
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
    val texts = remember(measurer, style) { measureThumbTexts(measurer, style) }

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
                        accent.copy(alpha = if (isLight) 0.18f else 0.30f),
                        accentAlt.copy(alpha = 0.06f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.5f, 0f),
                    radius = size.maxDimension * 0.95f
                )
                onDrawBehind { if (selected) drawRect(glowBrush) }
            }
            .border(if (selected) 1.25.dp else 0.8.dp, borderBrush, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick
            )
            .padding(8.dp)
    ) {
        ThemeMiniPreview(
            style = style,
            clock = clock,
            texts = texts,
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp)
        )
        Spacer(Modifier.height(9.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = style.label,
                color = c.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = style.englishTag,
                color = if (selected) accentText else c.textTertiary,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.2.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (selected) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accent.copy(alpha = if (isLight) 0.14f else 0.22f))
                        .border(0.7.dp, accent.copy(alpha = 0.42f), CircleShape)
                        .padding(start = 3.dp, end = 5.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = accentText,
                        modifier = Modifier.size(9.dp)
                    )
                    Text(
                        text = "使用中",
                        color = accentText,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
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
// Typography baked once per style (Outfit / Noto Serif / DM Mono give each thumbnail its identity)
// ---------------------------------------------------------------------------------------------

private class ThumbTexts(
    val hero: TextLayoutResult,
    val caption: TextLayoutResult,
    val index: TextLayoutResult
)

private fun measureThumbTexts(measurer: TextMeasurer, style: AppThemeStyle): ThumbTexts = when (style) {
    AppThemeStyle.CLASSIC -> ThumbTexts(
        hero = measurer.measure(
            "6h 42m",
            TextStyle(color = Color(0xFFFAFAFC), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum")
        ),
        caption = measurer.measure(
            "今日聆听",
            TextStyle(color = Color(0xFF5A5A68), fontSize = 8.5.sp)
        ),
        index = measurer.measure(
            "Classic",
            TextStyle(color = Color(0xFFB4B4C2), fontFamily = EarStatsFonts.DmMono, fontSize = 7.5.sp, letterSpacing = 0.3.sp)
        )
    )
    AppThemeStyle.LUMEN -> ThumbTexts(
        hero = measurer.measure(
            "6h 42m",
            TextStyle(
                color = Color(0xFF23171B),
                fontFamily = EarStatsFonts.OutfitDisplay,
                fontWeight = FontWeight.Light,
                fontSize = 16.sp,
                fontFeatureSettings = "tnum"
            )
        ),
        caption = measurer.measure(
            "晨光聆听",
            TextStyle(color = Color(0xFF6E5A5F), fontSize = 9.sp, letterSpacing = 0.4.sp)
        ),
        index = measurer.measure(
            "Lumen",
            TextStyle(
                color = Color(0xFFD12F73),
                fontFamily = EarStatsFonts.OutfitDisplay,
                fontWeight = FontWeight.Medium,
                fontSize = 8.sp,
                letterSpacing = 0.6.sp
            )
        )
    )
    AppThemeStyle.NOCTURNE -> ThumbTexts(
        hero = measurer.measure(
            "6h 42m",
            TextStyle(
                color = Color(0xFFFFF5F0),
                fontFamily = EarStatsFonts.OutfitDisplay,
                fontWeight = FontWeight.ExtraLight,
                fontSize = 21.sp,
                letterSpacing = 0.2.sp,
                fontFeatureSettings = "tnum"
            )
        ),
        caption = measurer.measure(
            "NIGHT SESSION",
            TextStyle(
                color = Color(0xFFC9BCB6),
                fontFamily = EarStatsFonts.DmMono,
                fontSize = 7.sp,
                letterSpacing = 1.2.sp
            )
        ),
        index = measurer.measure(
            "32%",
            TextStyle(
                color = Color(0xFFFF9A70),
                fontFamily = EarStatsFonts.OutfitDisplay,
                fontWeight = FontWeight.Light,
                fontSize = 8.5.sp,
                fontFeatureSettings = "tnum"
            )
        )
    )
    AppThemeStyle.PAPER -> ThumbTexts(
        hero = measurer.measure(
            "6h 42m",
            TextStyle(
                color = Color(0xFF2A1D16),
                fontFamily = EarStatsFonts.NotoSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 16.sp,
                fontFeatureSettings = "tnum"
            )
        ),
        caption = measurer.measure(
            "聆听卷宗",
            TextStyle(
                color = Color(0xFF6B5748),
                fontFamily = EarStatsFonts.NotoSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp
            )
        ),
        index = measurer.measure(
            "No.07",
            TextStyle(color = Color(0xFFF3ECDF), fontFamily = EarStatsFonts.DmMono, fontSize = 7.sp, letterSpacing = 0.4.sp)
        )
    )
}

// ---------------------------------------------------------------------------------------------
// Mini preview dispatcher + shared drawing helpers
// ---------------------------------------------------------------------------------------------

@Composable
private fun ThemeMiniPreview(
    style: AppThemeStyle,
    clock: FloatState,
    texts: ThumbTexts,
    modifier: Modifier = Modifier
) {
    val shape = remember { RoundedCornerShape(15.dp) }
    Spacer(
        modifier
            .clip(shape)
            .drawWithCache {
                when (style) {
                    AppThemeStyle.CLASSIC -> buildClassicThumb(texts, clock)
                    AppThemeStyle.LUMEN -> buildLumenThumb(texts, clock)
                    AppThemeStyle.NOCTURNE -> buildNocturneThumb(texts, clock)
                    AppThemeStyle.PAPER -> buildPaperThumb(texts, clock)
                }
            }
    )
}

private fun DrawScope.fillRounded(
    color: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: Float,
    alpha: Float = 1f
) {
    if (width <= 0f || height <= 0f) return
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(radius, radius),
        alpha = alpha
    )
}

private fun DrawScope.fillRounded(
    brush: Brush,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: Float,
    alpha: Float = 1f
) {
    if (width <= 0f || height <= 0f) return
    drawRoundRect(
        brush = brush,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(radius, radius),
        alpha = alpha
    )
}

private fun DrawScope.strokeRounded(
    color: Color,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    radius: Float,
    stroke: Stroke,
    alpha: Float = 1f
) {
    if (width <= 0f || height <= 0f) return
    drawRoundRect(
        color = color,
        topLeft = Offset(left, top),
        size = Size(width, height),
        cornerRadius = CornerRadius(radius, radius),
        style = stroke,
        alpha = alpha
    )
}

private fun bezierCoord(p0: Float, p1: Float, p2: Float, p3: Float, t: Float): Float {
    val u = 1f - t
    return u * u * u * p0 + 3f * u * u * t * p1 + 3f * u * t * t * p2 + t * t * t * p3
}

// ---------------------------------------------------------------------------------------------
// 1 · Classic — obsidian / porcelain diagonal cut, obsidian card, amber + indigo bars, smoked glass dock
// ---------------------------------------------------------------------------------------------

private fun CacheDrawScope.buildClassicThumb(texts: ThumbTexts, clock: FloatState): DrawResult {
    val w = size.width
    val h = size.height
    val one = 1.dp.toPx()
    val rCard = 7.dp.toPx()
    val rLine = 2.dp.toPx()
    val strokeCard = Stroke(0.8.dp.toPx())
    val strokeDock = Stroke(0.8.dp.toPx())
    val dotPx = 1.5.dp.toPx()
    val dotPxSmall = 1.45.dp.toPx()
    // Diagonal cut runs from (0.14w, 0) to (0.56w, h) — the angle adapts so the porcelain wedge keeps
    // the same proportion at any thumbnail aspect ratio. Boundary: x(y) = cutX + y * cutSlope.
    val cutX = w * 0.14f
    val cutSlope = (w * 0.56f - cutX) / h
    val cutDeg = -(atan(cutSlope) * 180f / PI.toFloat())
    val cardLeft = w * 0.455f
    val cardTop = h * 0.085f
    val cardW = w * 0.465f
    val cardH = h * 0.60f
    val innerLeft = cardLeft + cardW * 0.08f
    val innerW = cardW * 0.84f
    val indexY = cardTop + cardH * 0.085f
    val heroY = cardTop + cardH * 0.255f
    val barY1 = cardTop + cardH * 0.655f
    val barY2 = cardTop + cardH * 0.810f
    val barH = h * 0.050f
    val ringCx = w * 0.105f
    val ringCy = h * 0.200f
    val ringR = w * 0.060f
    val porcCapX = w * 0.055f
    val porcCapY = h * 0.580f
    val porcBarY1 = h * 0.700f
    val porcBarY2 = h * 0.750f
    val dockLeft = w * 0.19f
    val dockTop = h * 0.80f
    val dockW = w * 0.63f
    val dockH = h * 0.125f
    val dockR = dockH * 0.5f
    val dockCy = dockTop + dockH * 0.5f
    val capsuleLeft = dockLeft + dockW * 0.055f
    val capsuleW = dockW * 0.27f
    val capsuleH = dockH * 0.52f
    val capsuleTop = dockCy - capsuleH * 0.5f
    val pipX = cardLeft + cardW * 0.885f
    val pipY = indexY + texts.index.size.height * 0.55f

    return onDrawBehind {
        val t = clock.floatValue
        val breath = 0.5f + 0.5f * sin(t * 0.8f)
        // Warm porcelain base.
        drawRect(Color(0xFFF2F2F6))
        drawCircle(Color.White, radius = w * 0.55f, center = Offset(w * 0.05f, h * 0.95f), alpha = 0.70f)
        // Pure-black obsidian slab cut diagonally across the porcelain.
        rotate(degrees = cutDeg, pivot = Offset(cutX, 0f)) {
            drawRect(Color.Black, topLeft = Offset(cutX, -h * 2f), size = Size(w * 2.5f, h * 5f))
        }
        // Twinkling mini dot-matrix constellation on the porcelain wedge.
        for (k in 0 until 7) {
            val a = -2.5f + k * 0.42f + 0.05f * sin(t * 0.45f)
            val tw = 0.5f + 0.5f * sin(t * (0.85f + k * 0.09f) + k * 0.8f)
            val dotColor = when (k) {
                1, 5 -> Color(0xFFF5A623)
                3 -> Color(0xFF7C6BFF)
                else -> Color(0xFF0D0D12)
            }
            val dotAlpha = if (k == 1 || k == 3 || k == 5) 0.45f + 0.50f * tw else 0.20f + 0.30f * tw
            drawCircle(
                color = dotColor,
                radius = dotPx,
                center = Offset(ringCx + cos(a) * ringR, ringCy + sin(a) * ringR * 0.92f),
                alpha = dotAlpha
            )
        }
        // Porcelain-side editorial skeleton.
        drawText(texts.caption, topLeft = Offset(porcCapX, porcCapY))
        fillRounded(Color(0xFF0D0D12), porcCapX, porcBarY1, w * 0.23f, h * 0.034f, rLine, alpha = 0.88f)
        fillRounded(Color(0xFF0D0D12), porcCapX, porcBarY2, w * 0.14f, h * 0.028f, rLine, alpha = 0.36f)

        // Obsidian mini card.
        fillRounded(Color(0xFF0F0F13), cardLeft, cardTop, cardW, cardH, rCard)
        strokeRounded(Color(0xFF2C2C36), cardLeft, cardTop, cardW, cardH, rCard, strokeCard)
        drawText(texts.index, topLeft = Offset(innerLeft, indexY))
        drawCircle(Color(0xFF7C6BFF), radius = dotPxSmall, center = Offset(pipX, pipY), alpha = 0.95f)
        drawText(texts.hero, topLeft = Offset(innerLeft, heroY))
        // Amber + indigo dual bars breathing out of phase on obsidian tracks.
        fillRounded(Color(0xFF1E1E26), innerLeft, barY1, innerW, barH, rLine)
        fillRounded(Color(0xFFF5A623), innerLeft, barY1, innerW * (0.60f + 0.07f * breath), barH, rLine, alpha = 0.97f)
        fillRounded(Color(0xFF1E1E26), innerLeft, barY2, innerW, barH, rLine)
        fillRounded(Color(0xFF7C6BFF), innerLeft, barY2, innerW * (0.34f + 0.08f * (1f - breath)), barH, rLine, alpha = 0.97f)

        // Floating smoked-glass dock.
        fillRounded(Color.Black, dockLeft - w * 0.015f, dockTop + h * 0.022f, dockW + w * 0.03f, dockH, dockR, alpha = 0.26f)
        fillRounded(Color(0xFF14141A), dockLeft, dockTop, dockW, dockH, dockR, alpha = 0.82f)
        strokeRounded(Color.White, dockLeft, dockTop, dockW, dockH, dockR, strokeDock, alpha = 0.20f)
        fillRounded(Color.White, dockLeft + dockW * 0.10f, dockTop + one * 1.1f, dockW * 0.80f, dockH * 0.16f, rLine, alpha = 0.10f)
        fillRounded(Color(0xFFF5A623), capsuleLeft, capsuleTop, capsuleW, capsuleH, capsuleH * 0.5f, alpha = 0.95f)
        drawCircle(Color(0xFF14141A), radius = dotPxSmall * 0.8f, center = Offset(capsuleLeft + capsuleW * 0.5f, dockCy), alpha = 0.85f)
        drawCircle(Color(0xFFFAFAFC), radius = dotPxSmall, center = Offset(dockLeft + dockW * 0.52f, dockCy), alpha = 0.55f)
        drawCircle(Color(0xFFFAFAFC), radius = dotPxSmall, center = Offset(dockLeft + dockW * 0.82f, dockCy), alpha = 0.34f)
    }
}

// ---------------------------------------------------------------------------------------------
// 2 · Lumen — sunrise porcelain gradient, glass card, coral halo bead, coral→rose curve, gradient capsule dock
// ---------------------------------------------------------------------------------------------

private fun CacheDrawScope.buildLumenThumb(texts: ThumbTexts, clock: FloatState): DrawResult {
    val w = size.width
    val h = size.height
    val bgBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFFFFCF8), Color(0xFFFAF4EE), Color(0xFFF6E5DC)),
        start = Offset.Zero,
        end = Offset(w, h)
    )
    val sunsetBrush = Brush.radialGradient(
        colors = listOf(Color(0xFFFF8E63).copy(alpha = 0.62f), Color(0xFFFFC9AD).copy(alpha = 0.30f), Color.Transparent),
        center = Offset(w * 0.82f, h * 0.14f),
        radius = w * 0.52f
    )
    val peachBrush = Brush.radialGradient(
        colors = listOf(Color(0xFFFFB49C).copy(alpha = 0.38f), Color.Transparent),
        center = Offset(w * 0.08f, h * 0.94f),
        radius = w * 0.46f
    )
    val cardLeft = w * 0.07f
    val cardTop = h * 0.115f
    val cardW = w * 0.63f
    val cardH = h * 0.61f
    val cardR = 9.dp.toPx()
    val strokeCard = Stroke(0.8.dp.toPx())
    val strokeDock = Stroke(0.8.dp.toPx())
    val strokeGlow = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round)
    val strokeMain = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
    val x0 = cardLeft + cardW * 0.075f
    val x3 = cardLeft + cardW * 0.925f
    val y0 = cardTop + cardH * 0.70f
    val c1x = x0 + (x3 - x0) * 0.30f
    val c1y = cardTop + cardH * 0.80f
    val c2x = x0 + (x3 - x0) * 0.62f
    val c2y = cardTop + cardH * 0.98f
    val y3 = cardTop + cardH * 0.52f
    val areaBottom = cardTop + cardH * 0.95f
    val curvePath = Path().apply {
        moveTo(x0, y0)
        cubicTo(c1x, c1y, c2x, c2y, x3, y3)
    }
    val areaPath = Path().apply {
        moveTo(x0, y0)
        cubicTo(c1x, c1y, c2x, c2y, x3, y3)
        lineTo(x3, areaBottom)
        lineTo(x0, areaBottom)
        close()
    }
    val curveBrush = Brush.linearGradient(
        colors = listOf(Color(0xFFE8590C), Color(0xFFD12F73)),
        start = Offset(x0, y0),
        end = Offset(x3, y3)
    )
    val areaBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFE8590C).copy(alpha = 0.20f), Color(0xFFD12F73).copy(alpha = 0.02f)),
        startY = y3,
        endY = areaBottom
    )
    val dockLeft = w * 0.15f
    val dockTop = h * 0.79f
    val dockW = w * 0.70f
    val dockH = h * 0.13f
    val dockR = dockH * 0.5f
    val dockCy = dockTop + dockH * 0.5f
    val capsuleInset = h * 0.014f
    val capsuleW = dockW * 0.36f
    val capsuleH = dockH - capsuleInset * 2f
    val pillBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFE8590C), Color(0xFFD12F73)),
        startX = dockLeft,
        endX = dockLeft + capsuleInset + capsuleW
    )
    val haloR = w * 0.032f
    val dotPx = 1.5.dp.toPx()
    val glowHeadR = 5.2.dp.toPx()
    val beadR = 2.3.dp.toPx()
    val beadSpecR = 1.0.dp.toPx()
    val cargoDotR = 1.6.dp.toPx()
    val sheenH = 1.6.dp.toPx()
    val sheenR = 1.0.dp.toPx()

    return onDrawBehind {
        val t = clock.floatValue
        val breath = 0.5f + 0.5f * sin(t * 0.72f)
        // Warm morning gradient.
        drawRect(bgBrush)
        // Breathing coral & peach halos.
        drawRect(sunsetBrush, topLeft = Offset(w * 0.30f, -h * 0.30f), size = Size(w * 1.04f, h * 1.04f), alpha = 0.58f + 0.32f * breath)
        drawRect(peachBrush, topLeft = Offset(-w * 0.36f, h * 0.48f), size = Size(w * 0.92f, h * 0.92f), alpha = 0.50f + 0.28f * (1f - breath))
        // Floating liquid-glass coral bead.
        val bx = w * (0.80f + 0.028f * sin(t * 0.50f))
        val by = h * (0.22f + 0.032f * sin(t * 0.66f + 1.1f))
        val pulse = 1f + 0.10f * breath
        val beadCenter = Offset(bx, by)
        drawCircle(Color(0xFFFF7A59), radius = haloR * 3.4f * pulse, center = beadCenter, alpha = 0.16f)
        drawCircle(Color(0xFFFF8E6B), radius = haloR * 2.0f * pulse, center = beadCenter, alpha = 0.30f)
        drawCircle(Color(0xFFFF7A59), radius = haloR, center = beadCenter, alpha = 0.96f)
        drawCircle(Color(0xFFFFE1D6), radius = haloR * 0.42f, center = Offset(bx - haloR * 0.25f, by - haloR * 0.25f), alpha = 0.85f)

        // Warm-white glass card with soft rose shadow & top sheen.
        fillRounded(Color(0xFFD99A86), cardLeft + w * 0.012f, cardTop + h * 0.028f, cardW, cardH, cardR, alpha = 0.20f)
        fillRounded(Color(0xFFFFFCFA), cardLeft, cardTop, cardW, cardH, cardR, alpha = 0.90f)
        strokeRounded(Color(0xFF23171B), cardLeft, cardTop, cardW, cardH, cardR, strokeCard, alpha = 0.09f)
        fillRounded(Color.White, cardLeft + cardW * 0.08f, cardTop + 1.5.dp.toPx(), cardW * 0.84f, sheenH, sheenR, alpha = 0.70f)
        drawText(texts.caption, topLeft = Offset(x0, cardTop + cardH * 0.095f))
        drawText(texts.hero, topLeft = Offset(x0 - w * 0.006f, cardTop + cardH * 0.265f))
        // Coral → rose curve with glowing breath.
        drawPath(areaPath, brush = areaBrush, alpha = 0.55f + 0.35f * breath)
        drawPath(curvePath, color = Color(0xFFE8590C), alpha = 0.12f + 0.08f * breath, style = strokeGlow)
        drawPath(curvePath, brush = curveBrush, style = strokeMain, alpha = 0.96f)
        // Bead gliding along the curve.
        val s = 0.48f + 0.38f * sin(t * 0.82f + 0.4f)
        val gx = bezierCoord(x0, c1x, c2x, x3, s)
        val gy = bezierCoord(y0, c1y, c2y, y3, s)
        val beadPt = Offset(gx, gy)
        drawCircle(Color(0xFFE8590C), radius = glowHeadR * (0.90f + 0.25f * breath), center = beadPt, alpha = 0.22f)
        drawCircle(lerp(Color(0xFFE8590C), Color(0xFFD12F73), s), radius = beadR, center = beadPt, alpha = 0.96f)
        drawCircle(Color.White, radius = beadSpecR, center = Offset(gx - beadSpecR * 0.4f, gy - beadSpecR * 0.4f), alpha = 0.90f)

        // Floating glass dock with coral→rose selected capsule.
        fillRounded(Color(0xFFC9876F), dockLeft + w * 0.012f, dockTop + h * 0.022f, dockW, dockH, dockR, alpha = 0.22f)
        fillRounded(Color(0xFFFFFCFA), dockLeft, dockTop, dockW, dockH, dockR, alpha = 0.76f)
        strokeRounded(Color.White, dockLeft, dockTop, dockW, dockH, dockR, strokeDock, alpha = 0.85f)
        val glowGrow = 1.2.dp.toPx() + 1.0.dp.toPx() * breath
        fillRounded(
            Color(0xFFE8590C),
            dockLeft + capsuleInset - glowGrow,
            dockTop + capsuleInset - glowGrow,
            capsuleW + glowGrow * 2f,
            capsuleH + glowGrow * 2f,
            capsuleH * 0.5f + glowGrow,
            alpha = 0.15f + 0.08f * breath
        )
        fillRounded(pillBrush, dockLeft + capsuleInset, dockTop + capsuleInset, capsuleW, capsuleH, capsuleH * 0.5f)
        fillRounded(Color.White, dockLeft + capsuleInset + capsuleW * 0.16f, dockCy - capsuleH * 0.085f, capsuleW * 0.28f, capsuleH * 0.17f, capsuleH * 0.09f, alpha = 0.92f)
        drawCircle(Color.White, radius = cargoDotR, center = Offset(dockLeft + capsuleInset + capsuleW * 0.68f, dockCy), alpha = 0.88f)
        drawCircle(Color(0xFF23171B), radius = dotPx, center = Offset(dockLeft + dockW * 0.52f, dockCy), alpha = 0.28f)
        drawCircle(Color(0xFF23171B), radius = dotPx, center = Offset(dockLeft + dockW * 0.82f, dockCy), alpha = 0.16f)
    }
}

// ---------------------------------------------------------------------------------------------
// 3 · Nocturne — velvet obsidian, top ember halo, thin Outfit numerals, neon filament curve, frosted dark dock
// ---------------------------------------------------------------------------------------------

private fun CacheDrawScope.buildNocturneThumb(texts: ThumbTexts, clock: FloatState): DrawResult {
    val w = size.width
    val h = size.height
    val topGlow = Brush.radialGradient(
        colors = listOf(Color(0xFFFF8A5C).copy(alpha = 0.52f), Color(0xFFF04C8E).copy(alpha = 0.18f), Color.Transparent),
        center = Offset(w * 0.50f, h * 0.02f),
        radius = w * 0.62f
    )
    val bottomGlow = Brush.radialGradient(
        colors = listOf(Color(0xFFF04C8E).copy(alpha = 0.20f), Color.Transparent),
        center = Offset(w * 0.50f, h * 1.0f),
        radius = w * 0.52f
    )
    val captionX = (w - texts.caption.size.width) * 0.5f
    val capY = h * 0.062f
    val heroX = (w - texts.hero.size.width) * 0.5f
    val heroY = h * 0.158f
    val heroW = texts.hero.size.width.toFloat()
    val heroH = texts.hero.size.height.toFloat()
    val skelCx = w * 0.5f
    val skelY = heroY + heroH + h * 0.036f
    val skelGap = heroW * 0.5f + w * 0.035f
    val skelOuter = w * 0.86f * 0.5f
    val hairWidth = 0.7.dp.toPx()
    val indexX = w * 0.78f
    val indexY = h * 0.545f
    val indexR = 1.9.dp.toPx()
    // Filament curve: two chained cubic segments.
    val x0 = w * 0.09f
    val y0 = h * 0.745f
    val c1x = w * 0.28f
    val c1y = h * 0.775f
    val c2x = w * 0.40f
    val c2y = h * 0.585f
    val x3 = w * 0.64f
    val y3 = h * 0.675f
    val c4x = w * 0.78f
    val c4y = h * 0.735f
    val c5x = w * 0.85f
    val c5y = h * 0.615f
    val x6 = w * 0.91f
    val y6 = h * 0.585f
    val curvePath = Path().apply {
        moveTo(x0, y0)
        cubicTo(c1x, c1y, c2x, c2y, x3, y3)
        cubicTo(c4x, c4y, c5x, c5y, x6, y6)
    }
    val areaBottom = h * 0.815f
    val areaPath = Path().apply {
        moveTo(x0, y0)
        cubicTo(c1x, c1y, c2x, c2y, x3, y3)
        cubicTo(c4x, c4y, c5x, c5y, x6, y6)
        lineTo(x6, areaBottom)
        lineTo(x0, areaBottom)
        close()
    }
    val neonBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFFF8A5C), Color(0xFFF04C8E), Color(0xFFFF7DB1)),
        startX = x0,
        endX = x6
    )
    val areaBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFF04C8E).copy(alpha = 0.26f), Color(0xFFF04C8E).copy(alpha = 0.0f)),
        startY = y3 - h * 0.08f,
        endY = areaBottom
    )
    val strokeGlow = Stroke(4.6.dp.toPx(), cap = StrokeCap.Round)
    val strokeSoft = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
    val strokeCore = Stroke(1.15.dp.toPx(), cap = StrokeCap.Round)
    val strokeDock = Stroke(0.8.dp.toPx())
    val dockLeft = w * 0.15f
    val dockTop = h * 0.82f
    val dockW = w * 0.70f
    val dockH = h * 0.125f
    val dockR = dockH * 0.5f
    val dockCy = dockTop + dockH * 0.5f
    val capsuleInset = h * 0.014f
    val capsuleW = dockW * 0.34f
    val capsuleH = dockH - capsuleInset * 2f
    val pillBrush = Brush.horizontalGradient(
        colors = listOf(Color(0xFFFF8A5C), Color(0xFFF04C8E)),
        startX = dockLeft + capsuleInset,
        endX = dockLeft + capsuleInset + capsuleW
    )
    val dotPx = 1.5.dp.toPx()
    val pulseDotR = 1.4.dp.toPx()
    val beadCoreR = 1.9.dp.toPx()
    val beadGlowR = 5.4.dp.toPx()

    return onDrawBehind {
        val t = clock.floatValue
        val breath = 0.5f + 0.5f * sin(t * 0.68f)
        // Velvet obsidian void.
        drawRect(Color(0xFF0B0709))
        // Top-centred ember halo + low rose haze, breathing out of phase.
        drawRect(topGlow, topLeft = Offset(-w * 0.12f, -h * 0.58f), size = Size(w * 1.24f, h * 1.24f), alpha = 0.62f + 0.36f * breath)
        drawRect(bottomGlow, topLeft = Offset(-w * 0.02f, h * 0.52f), size = Size(w * 1.04f, h * 0.96f), alpha = 0.55f + 0.35f * (1f - breath))
        // Hairline skeleton flanking the thin numeral.
        drawLine(Color(0xFFFFF5F0), Offset(skelCx - skelOuter, skelY), Offset(skelCx - skelGap, skelY), hairWidth, StrokeCap.Round, alpha = 0.22f)
        drawLine(Color(0xFFFFF5F0), Offset(skelCx + skelGap, skelY), Offset(skelCx + skelOuter, skelY), hairWidth, StrokeCap.Round, alpha = 0.22f)
        drawCircle(Color(0xFFFF8A5C), radius = pulseDotR, center = Offset(skelCx, skelY), alpha = 0.62f + 0.32f * breath)
        drawText(texts.caption, topLeft = Offset(captionX, capY))
        drawText(texts.hero, topLeft = Offset(heroX, heroY))
        // Neon filament curve.
        drawPath(areaPath, brush = areaBrush, alpha = 0.70f + 0.28f * breath)
        drawPath(curvePath, color = Color(0xFFF04C8E), alpha = 0.14f + 0.08f * breath, style = strokeGlow)
        drawPath(curvePath, color = Color(0xFFFF8A5C), alpha = 0.30f, style = strokeSoft)
        drawPath(curvePath, brush = neonBrush, alpha = 0.95f, style = strokeCore)
        // Index figure + pulsing filament bead.
        drawText(texts.index, topLeft = Offset(indexX, indexY))
        drawCircle(
            color = Color(0xFFFF8A5C),
            radius = indexR * 0.85f,
            center = Offset(indexX + texts.index.size.width + 3.dp.toPx(), indexY + texts.index.size.height * 0.55f),
            alpha = 0.75f
        )
        val s = 0.30f + 0.62f * (0.5f + 0.5f * sin(t * 0.78f + 0.6f))
        val gx = bezierCoord(x3, c4x, c5x, x6, s)
        val gy = bezierCoord(y3, c4y, c5y, y6, s)
        val beadPt = Offset(gx, gy)
        drawCircle(Color(0xFFF04C8E), radius = beadGlowR * (0.85f + 0.30f * breath), center = beadPt, alpha = 0.24f)
        drawCircle(Color(0xFFFFD9E6), radius = beadCoreR, center = beadPt, alpha = 0.95f)
        // Frosted dark dock + ember→rose capsule.
        fillRounded(Color.Black, dockLeft - w * 0.012f, dockTop + h * 0.020f, dockW + w * 0.024f, dockH, dockR, alpha = 0.40f)
        fillRounded(Color(0xFF1E1519), dockLeft, dockTop, dockW, dockH, dockR, alpha = 0.90f)
        strokeRounded(Color(0xFFFFF5F0), dockLeft, dockTop, dockW, dockH, dockR, strokeDock, alpha = 0.13f)
        fillRounded(Color.White, dockLeft + dockW * 0.12f, dockTop + 1.2.dp.toPx(), dockW * 0.76f, dockH * 0.14f, 1.dp.toPx(), alpha = 0.06f)
        fillRounded(pillBrush, dockLeft + capsuleInset, dockTop + capsuleInset, capsuleW, capsuleH, capsuleH * 0.5f, alpha = 0.95f)
        fillRounded(Color(0xFF0B0709), dockLeft + capsuleInset + capsuleW * 0.22f, dockCy - capsuleH * 0.10f, capsuleW * 0.30f, capsuleH * 0.20f, capsuleH * 0.10f, alpha = 0.72f)
        drawCircle(Color(0xFFFFF5F0), radius = dotPx, center = Offset(dockLeft + dockW * 0.52f, dockCy), alpha = 0.42f)
        drawCircle(Color(0xFFFFF5F0), radius = dotPx, center = Offset(dockLeft + dockW * 0.82f, dockCy), alpha = 0.24f)
    }
}

// ---------------------------------------------------------------------------------------------
// 4 · Paper — archival paper, deep-coffee specimen frame, serif numerals, ink curve, ink pill dock
// ---------------------------------------------------------------------------------------------

private fun CacheDrawScope.buildPaperThumb(texts: ThumbTexts, clock: FloatState): DrawResult {
    val w = size.width
    val h = size.height
    val paperBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFFF8F2E7), Color(0xFFF3ECDF), Color(0xFFEDE3D1)),
        startY = 0f,
        endY = h
    )
    val strokeInset = Stroke(0.8.dp.toPx())
    val strokeFrameInner = Stroke(0.7.dp.toPx())
    val strokeGlyph = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
    val strokeGold = Stroke(3.0.dp.toPx(), cap = StrokeCap.Round)
    val strokeInk = Stroke(1.35.dp.toPx(), cap = StrokeCap.Round)
    val strokeDock = Stroke(0.8.dp.toPx())
    val hairline = 0.7.dp.toPx()
    val ruleStroke = 0.9.dp.toPx()
    // Deep-coffee specimen frame.
    val frameLeft = w * 0.635f
    val frameTop = h * 0.115f
    val frameW = w * 0.285f
    val frameH = h * 0.375f
    val frameR = 3.5.dp.toPx()
    val innerInset = 2.6.dp.toPx()
    val glyphCx = frameLeft + frameW * 0.5f
    val glyphW = frameW * 0.56f
    val glyphH = frameH * 0.40f
    val glyphTop = frameTop + frameH * 0.17f
    val arcSize = Size(glyphW, glyphW * 0.86f)
    val cupW = glyphW * 0.24f
    val cupH = glyphH * 0.42f
    val cupY = glyphTop + arcSize.height * 0.52f
    val indexX = frameLeft + frameW * 0.10f
    val indexY = frameTop + frameH - texts.index.size.height - frameH * 0.10f
    // Editorial left column.
    val capX = w * 0.07f
    val capY = h * 0.085f
    val heroX = w * 0.065f
    val heroY = h * 0.205f
    val ruleX0 = w * 0.07f
    val ruleX1 = w * 0.56f
    val ruleY = h * 0.485f
    val ruleTick = 2.8.dp.toPx()
    // Ink curve + archival nodes.
    val x0 = w * 0.07f
    val y0 = h * 0.685f
    val c1x = w * 0.21f
    val c1y = h * 0.605f
    val c2x = w * 0.36f
    val c2y = h * 0.715f
    val x3 = w * 0.555f
    val y3 = h * 0.545f
    val curvePath = Path().apply {
        moveTo(x0, y0)
        cubicTo(c1x, c1y, c2x, c2y, x3, y3)
    }
    val nodeX = FloatArray(4) { k ->
        when (k) {
            0 -> x0
            1 -> bezierCoord(x0, c1x, c2x, x3, 0.38f)
            2 -> bezierCoord(x0, c1x, c2x, x3, 0.70f)
            else -> x3
        }
    }
    val nodeY = FloatArray(4) { k ->
        when (k) {
            0 -> y0
            1 -> bezierCoord(y0, c1y, c2y, y3, 0.38f)
            2 -> bezierCoord(y0, c1y, c2y, y3, 0.70f)
            else -> y3
        }
    }
    val nodeR = 1.8.dp.toPx()
    val nodeRingR = nodeR + 0.9.dp.toPx()
    // Ink pill dock.
    val dockLeft = w * 0.12f
    val dockTop = h * 0.81f
    val dockW = w * 0.76f
    val dockH = h * 0.125f
    val dockR = dockH * 0.5f
    val dockCy = dockTop + dockH * 0.5f
    val capsuleInset = h * 0.014f
    val capsuleW = dockW * 0.31f
    val capsuleH = dockH - capsuleInset * 2f
    val dotPx = 1.5.dp.toPx()
    val activeDotR = 1.6.dp.toPx()
    val sparkGlowR = 2.4.dp.toPx()
    val sparkR = 1.9.dp.toPx()
    val beadGlowR = 4.4.dp.toPx()
    val beadR = 1.55.dp.toPx()

    return onDrawBehind {
        val t = clock.floatValue
        val breath = 0.5f + 0.5f * sin(t * 0.62f)
        // Archival paper with soft vertical shading.
        drawRect(paperBrush)
        strokeRounded(Color(0xFF2A1D16), 1.5.dp.toPx(), 1.5.dp.toPx(), w - 3.dp.toPx(), h - 3.dp.toPx(), 13.dp.toPx(), strokeInset, alpha = 0.10f)
        drawLine(Color(0xFF8F5410), Offset(ruleX0, h * 0.07f), Offset(ruleX1, h * 0.07f), hairline, StrokeCap.Round, alpha = 0.22f)
        // Serif caption + numeral.
        drawText(texts.caption, topLeft = Offset(capX, capY))
        drawText(texts.hero, topLeft = Offset(heroX, heroY))
        // Double rule with serif end ticks.
        drawLine(Color(0xFF2A1D16), Offset(ruleX0, ruleY), Offset(ruleX1, ruleY), ruleStroke, StrokeCap.Round, alpha = 0.30f)
        drawLine(Color(0xFF8F5410), Offset(ruleX0, ruleY + 2.4.dp.toPx()), Offset(ruleX0 + (ruleX1 - ruleX0) * 0.62f, ruleY + 2.4.dp.toPx()), hairline, StrokeCap.Round, alpha = 0.34f)
        drawLine(Color(0xFF2A1D16), Offset(ruleX0, ruleY - ruleTick), Offset(ruleX0, ruleY + ruleTick), ruleStroke, StrokeCap.Round, alpha = 0.42f)
        drawLine(Color(0xFF2A1D16), Offset(ruleX1, ruleY - ruleTick), Offset(ruleX1, ruleY + ruleTick), ruleStroke, StrokeCap.Round, alpha = 0.42f)
        // Ink curve with breathing gold-foil underglow and archival nodes.
        drawPath(curvePath, color = Color(0xFF8F5410), alpha = 0.10f + 0.06f * breath, style = strokeGold)
        drawPath(curvePath, color = Color(0xFF2A1D16), alpha = 0.88f, style = strokeInk)
        for (k in 0 until 4) {
            val pt = Offset(nodeX[k], nodeY[k])
            drawCircle(Color(0xFFFBF6EC), radius = nodeRingR, center = pt)
            drawCircle(Color(0xFF2A1D16), radius = nodeR, center = pt, alpha = 0.92f)
        }
        // Breathing gold-leaf spark on the final node + gilded bead drifting along the curve.
        val endPt = Offset(x3, y3)
        drawCircle(Color(0xFF8F5410), radius = sparkGlowR * (0.80f + 0.35f * breath) * 2.1f, center = endPt, alpha = 0.12f + 0.08f * breath)
        drawCircle(Color(0xFFC9933C), radius = sparkR, center = endPt, alpha = 0.94f)
        val s = 0.50f + 0.42f * sin(t * 0.70f + 0.3f)
        val gx = bezierCoord(x0, c1x, c2x, x3, s)
        val gy = bezierCoord(y0, c1y, c2y, y3, s)
        val beadPt = Offset(gx, gy)
        drawCircle(Color(0xFF8F5410), radius = beadGlowR, center = beadPt, alpha = 0.14f)
        drawCircle(Color(0xFFB07A2C), radius = beadR, center = beadPt, alpha = 0.94f)
        // Deep-coffee specimen frame with gilded headphone glyph and mono index.
        fillRounded(Color(0xFF2A1D16), frameLeft, frameTop, frameW, frameH, frameR, alpha = 0.96f)
        strokeRounded(
            Color(0xFFF3ECDF),
            frameLeft + innerInset,
            frameTop + innerInset,
            frameW - innerInset * 2f,
            frameH - innerInset * 2f,
            frameR * 0.6f,
            strokeFrameInner,
            alpha = 0.30f
        )
        drawArc(
            color = Color(0xFFD9A24A),
            startAngle = 188f,
            sweepAngle = 164f,
            useCenter = false,
            topLeft = Offset(glyphCx - glyphW * 0.5f, glyphTop),
            size = arcSize,
            alpha = 0.94f,
            style = strokeGlyph
        )
        fillRounded(Color(0xFFD9A24A), glyphCx - glyphW * 0.5f - cupW * 0.32f, cupY, cupW, cupH, cupW * 0.42f, alpha = 0.94f)
        fillRounded(Color(0xFFD9A24A), glyphCx + glyphW * 0.5f - cupW * 0.68f, cupY, cupW, cupH, cupW * 0.42f, alpha = 0.94f)
        drawText(texts.index, topLeft = Offset(indexX, indexY))
        // Ink pill dock with paper-coloured active capsule.
        fillRounded(Color(0xFF2A1D16), dockLeft, dockTop, dockW, dockH, dockR, alpha = 0.94f)
        strokeRounded(Color(0xFFF3ECDF), dockLeft, dockTop, dockW, dockH, dockR, strokeDock, alpha = 0.10f)
        fillRounded(Color(0xFFF3ECDF), dockLeft + capsuleInset, dockTop + capsuleInset, capsuleW, capsuleH, capsuleH * 0.5f, alpha = 0.94f)
        drawCircle(Color(0xFF8F5410), radius = activeDotR, center = Offset(dockLeft + capsuleInset + capsuleW * 0.50f, dockCy), alpha = 0.95f)
        drawCircle(Color(0xFFF3ECDF), radius = dotPx, center = Offset(dockLeft + dockW * 0.52f, dockCy), alpha = 0.55f)
        drawCircle(Color(0xFFD9A24A), radius = dotPx, center = Offset(dockLeft + dockW * 0.82f, dockCy), alpha = 0.72f)
    }
}
