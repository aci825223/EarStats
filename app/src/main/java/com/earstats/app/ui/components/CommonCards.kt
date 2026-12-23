package com.earstats.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.lerp
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tanh

data class TapSourceBounds(val rect: Rect, val cornerRadius: Dp = 22.dp)

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalRecordTapSource = staticCompositionLocalOf<(TapSourceBounds) -> Unit> { {} }

/**
 * Pure OLED Obsidian canvas with multi-pole atmospheric nebula blooms so every optical GlassCard,
 * GlassTabs lens, and GooeyPopupMenu refracts genuine luminous depth without muddy flatness.
 */
@Composable
fun AmbientObsidianBackdrop(
    background: Color,
    isLight: Boolean,
    ambientTint: Color = Color(0xFF7C6BFF),
    modifier: Modifier = Modifier
) {
    val themeStyle = LocalEarStatsThemeStyle.current
    val animatedTint by animateColorAsState(
        targetValue = ambientTint,
        animationSpec = tween(durationMillis = 520),
        label = "ambient_backdrop_tint"
    )
    val harmonicTint = remember(animatedTint, isLight) {
        if (isLight) Color(0xFF38BDF8) else Color(0xFF2DD4BF)
    }
    Box(
        modifier = modifier.drawWithCache {
            when (themeStyle) {
                AppThemeStyle.LUMEN -> {
                    val p1Center = Offset(size.width * 0.96f, size.height * 0.10f)
                    val p1R = (size.width * 0.98f).coerceAtLeast(1f)
                    val p1 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF7A4D).copy(alpha = 0.34f),
                            animatedTint.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = p1Center,
                        radius = p1R
                    )
                    val p2Center = Offset(-size.width * 0.06f, size.height * 0.42f)
                    val p2R = (size.width * 0.95f).coerceAtLeast(1f)
                    val p2 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE64E86).copy(alpha = 0.16f),
                            Color.Transparent
                        ),
                        center = p2Center,
                        radius = p2R
                    )
                    val p3Center = Offset(size.width * 0.96f, size.height * 0.80f)
                    val p3R = (size.width * 1.05f).coerceAtLeast(1f)
                    val p3 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFC496).copy(alpha = 0.36f),
                            Color.Transparent
                        ),
                        center = p3Center,
                        radius = p3R
                    )
                    onDrawBehind {
                        drawRect(background)
                        drawCircle(brush = p1, radius = p1R, center = p1Center)
                        drawCircle(brush = p2, radius = p2R, center = p2Center)
                        drawCircle(brush = p3, radius = p3R, center = p3Center)
                    }
                }
                AppThemeStyle.NOCTURNE -> {
                    val p1Center = Offset(size.width * 0.50f, size.height * 0.19f)
                    val p1R = (size.width * 0.78f).coerceAtLeast(1f)
                    val p1 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFF7054).copy(alpha = 0.30f),
                            animatedTint.copy(alpha = 0.12f),
                            Color.Transparent
                        ),
                        center = p1Center,
                        radius = p1R
                    )
                    val p2Center = Offset(size.width * 0.56f, size.height * 0.54f)
                    val p2R = (size.width * 0.98f).coerceAtLeast(1f)
                    val p2 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFF04C8E).copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = p2Center,
                        radius = p2R
                    )
                    val p3Center = Offset(size.width * 0.04f, size.height * 0.96f)
                    val p3R = (size.width * 0.82f).coerceAtLeast(1f)
                    val p3 = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6E46D2).copy(alpha = 0.13f),
                            Color.Transparent
                        ),
                        center = p3Center,
                        radius = p3R
                    )
                    onDrawBehind {
                        drawRect(background)
                        drawCircle(brush = p1, radius = p1R, center = p1Center)
                        drawCircle(brush = p2, radius = p2R, center = p2Center)
                        drawCircle(brush = p3, radius = p3R, center = p3Center)
                    }
                }
                AppThemeStyle.PAPER -> {
                    val warmWash = Brush.verticalGradient(
                        0f to Color(0xFFF7F1E5),
                        0.55f to background,
                        1f to Color(0xFFECE2D0)
                    )
                    val grainCount = 160
                    val gx = FloatArray(grainCount)
                    val gy = FloatArray(grainCount)
                    val gr = FloatArray(grainCount)
                    var seed = 0x51A7E29
                    for (i in 0 until grainCount) {
                        seed = seed * 1664525 + 1013904223
                        val rx = ((seed ushr 16) and 0xFFFF) / 65535f
                        seed = seed * 1664525 + 1013904223
                        val ry = ((seed ushr 16) and 0xFFFF) / 65535f
                        gx[i] = rx * size.width
                        gy[i] = ry * size.height
                        gr[i] = 0.7f + (i % 3) * 0.35f
                    }
                    val grainColor = Color(0xFF4A3525).copy(alpha = 0.035f)
                    onDrawBehind {
                        drawRect(brush = warmWash)
                        for (i in 0 until grainCount) {
                            drawCircle(grainColor, radius = gr[i], center = Offset(gx[i], gy[i]))
                        }
                    }
                }
                AppThemeStyle.CLASSIC -> {
                    val topBloomCenter = Offset(size.width * 0.28f, size.height * 0.14f)
                    val topRadius = (size.width * 0.92f).coerceAtLeast(1f)
                    val topBrush = Brush.radialGradient(
                        colors = listOf(
                            animatedTint.copy(alpha = if (isLight) 0.12f else 0.17f),
                            animatedTint.copy(alpha = if (isLight) 0.04f else 0.055f),
                            Color.Transparent
                        ),
                        center = topBloomCenter,
                        radius = topRadius
                    )
                    val midBloomCenter = Offset(size.width * 0.86f, size.height * 0.50f)
                    val midRadius = (size.width * 0.80f).coerceAtLeast(1f)
                    val midBrush = Brush.radialGradient(
                        colors = listOf(
                            harmonicTint.copy(alpha = if (isLight) 0.08f else 0.10f),
                            animatedTint.copy(alpha = if (isLight) 0.03f else 0.04f),
                            Color.Transparent
                        ),
                        center = midBloomCenter,
                        radius = midRadius
                    )
                    val bottomBloomCenter = Offset(size.width * 0.45f, size.height * 0.92f)
                    val bottomRadius = (size.width * 0.78f).coerceAtLeast(1f)
                    val bottomBrush = Brush.radialGradient(
                        colors = listOf(
                            animatedTint.copy(alpha = if (isLight) 0.085f else 0.125f),
                            Color.Transparent
                        ),
                        center = bottomBloomCenter,
                        radius = bottomRadius
                    )
                    onDrawBehind {
                        drawRect(background)
                        drawCircle(brush = topBrush, radius = topRadius, center = topBloomCenter)
                        drawCircle(brush = midBrush, radius = midRadius, center = midBloomCenter)
                        drawCircle(brush = bottomBrush, radius = bottomRadius, center = bottomBloomCenter)
                    }
                }
            }
        }
    )
}

/**
 * Liquid Glass Card inspired by bilalgursen/liquid-glass (`GlassCard` CARD_OPTICS):
 * Edge-hugging optical rim refraction (`lens` without center distortion), crisp 4.5dp frosted
 * saturation (`vibrancy`), translucent dark charcoal / porcelain glass tint, 0.95dp specular
 * top-lit inner rim + hairline outer outline, optional nebula [ambientGlow], and elastic press feedback.
 */
@Composable
fun MatteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 24.dp,
    ambientGlow: Color? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val themeStyle = LocalEarStatsThemeStyle.current
    val recordSource = LocalRecordTapSource.current
    val isLight = colors.isLight
    val effectiveRadius = when (themeStyle) {
        AppThemeStyle.PAPER -> cornerRadius.coerceAtMost(12.dp)
        AppThemeStyle.LUMEN -> cornerRadius.coerceAtLeast(24.dp)
        else -> cornerRadius
    }
    val shape = remember(effectiveRadius) { RoundedCornerShape(effectiveRadius) }

    val interactionSource = if (onClick != null) remember { MutableInteractionSource() } else null
    val isPressed = if (interactionSource != null) interactionSource.collectIsPressedAsState().value else false
    val pressScaleState = if (onClick != null) {
        animateFloatAsState(
            targetValue = if (isPressed) 0.985f else 1f,
            animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f),
            label = "glass_card_press_scale"
        )
    } else null
    val pressGlowState = if (onClick != null) {
        animateFloatAsState(
            targetValue = if (isPressed) 1f else 0f,
            animationSpec = tween(140),
            label = "glass_card_press_glow"
        )
    } else null

    var boundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val latestOnClick by rememberUpdatedState(onClick)
    val wrappedClick: (() -> Unit)? = if (onClick != null) {
        remember(recordSource, cornerRadius) {
            {
                boundsInRoot?.let { recordSource(TapSourceBounds(it, cornerRadius)) }
                latestOnClick?.invoke()
            }
        }
    } else null

    val positionModifier = if (onClick != null) {
        Modifier.onGloballyPositioned { coords -> boundsInRoot = coords.boundsInRoot() }
    } else Modifier

    val innerRimBrush = remember(themeStyle, isLight, ambientGlow) {
        when (themeStyle) {
            AppThemeStyle.PAPER -> Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF2A1D16).copy(alpha = 0.15f),
                    Color(0xFF2A1D16).copy(alpha = 0.11f)
                )
            )
            AppThemeStyle.LUMEN -> Brush.linearGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.95f),
                    Color(0xFFFF7A4D).copy(alpha = if (ambientGlow != null) 0.28f else 0.14f),
                    (ambientGlow ?: Color(0xFFDE3F84)).copy(alpha = 0.22f)
                )
            )
            AppThemeStyle.NOCTURNE -> Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFFF5F0).copy(alpha = 0.16f),
                    Color(0xFFFFF5F0).copy(alpha = 0.05f),
                    (ambientGlow ?: Color(0xFFFF8A5C)).copy(alpha = 0.24f)
                )
            )
            AppThemeStyle.CLASSIC -> if (ambientGlow != null) {
                Brush.linearGradient(
                    colors = listOf(
                        if (isLight) Color.White.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.30f),
                        if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.07f),
                        ambientGlow.copy(alpha = if (isLight) 0.36f else 0.52f)
                    )
                )
            } else {
                Brush.linearGradient(
                    colors = listOf(
                        if (isLight) Color.White.copy(alpha = 0.94f) else Color.White.copy(alpha = 0.25f),
                        if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.055f),
                        if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.12f)
                    )
                )
            }
        }
    }

    val glassTint = when (themeStyle) {
        AppThemeStyle.PAPER -> Color(0xFFFBF6EC)
        AppThemeStyle.LUMEN -> Color(0xFFFFFCFA).copy(alpha = 0.76f)
        AppThemeStyle.NOCTURNE -> Color(0xFF171014).copy(alpha = 0.72f)
        AppThemeStyle.CLASSIC -> if (isLight) Color(0xFFFFFFFF).copy(alpha = 0.78f) else Color(0xFF191A22).copy(alpha = 0.66f)
    }

    val cardElevation = when (themeStyle) {
        AppThemeStyle.PAPER -> 2.dp
        AppThemeStyle.LUMEN -> 10.dp
        AppThemeStyle.NOCTURNE -> 12.dp
        AppThemeStyle.CLASSIC -> if (isLight) 8.dp else 12.dp
    }
    val cardShadowColor = when (themeStyle) {
        AppThemeStyle.PAPER -> Color(0xFF2A1D16).copy(alpha = 0.10f)
        AppThemeStyle.LUMEN -> Color(0xFFBE4654).copy(alpha = 0.14f)
        AppThemeStyle.NOCTURNE -> Color.Black.copy(alpha = 0.45f)
        AppThemeStyle.CLASSIC -> Color.Black.copy(alpha = if (isLight) 0.09f else 0.38f)
    }

    val surfaceModifier = Modifier
        .shadow(
            elevation = cardElevation,
            shape = shape,
            ambientColor = cardShadowColor,
            spotColor = cardShadowColor
        )
        .clip(shape)
        .drawWithCache {
            val sheenBrush = when (themeStyle) {
                AppThemeStyle.PAPER -> null
                AppThemeStyle.LUMEN -> Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.42f),
                    0.38f to Color.Transparent,
                    1f to Color(0xFFFF7A4D).copy(alpha = 0.045f)
                )
                AppThemeStyle.NOCTURNE -> Brush.verticalGradient(
                    0f to Color(0xFFFFF5F0).copy(alpha = 0.065f),
                    0.35f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.14f)
                )
                AppThemeStyle.CLASSIC -> Brush.verticalGradient(
                    0f to Color.White.copy(alpha = if (isLight) 0.30f else 0.085f),
                    0.32f to Color.Transparent,
                    1f to Color.Black.copy(alpha = if (isLight) 0.02f else 0.11f)
                )
            }
            val glowRadius = (size.width * 0.88f).coerceAtLeast(1f)
            val glowCenter = Offset(size.width * 0.74f, size.height * 1.06f)
            val glowBrush = if (themeStyle == AppThemeStyle.PAPER) null else ambientGlow?.let { glow ->
                Brush.radialGradient(
                    colors = listOf(
                        glow.copy(alpha = if (isLight) 0.19f else 0.32f),
                        glow.copy(alpha = if (isLight) 0.055f else 0.095f),
                        Color.Transparent
                    ),
                    center = glowCenter,
                    radius = glowRadius
                )
            }
            onDrawBehind {
                drawRect(glassTint)
                if (sheenBrush != null) drawRect(brush = sheenBrush)
                if (glowBrush != null) {
                    drawCircle(brush = glowBrush, radius = glowRadius, center = glowCenter)
                }
                val glowAlpha = pressGlowState?.value ?: 0f
                if (glowAlpha > 0.005f) {
                    drawRect(
                        if (themeStyle == AppThemeStyle.PAPER) Color(0xFF2A1D16).copy(alpha = 0.05f * glowAlpha)
                        else Color.White.copy(alpha = (if (isLight) 0.12f else 0.065f) * glowAlpha)
                    )
                }
            }
        }

    val scaleMod = if (pressScaleState != null) {
        Modifier.graphicsLayer {
            val s = pressScaleState.value
            scaleX = s
            scaleY = s
        }
    } else Modifier

    Column(
        modifier = modifier
            .then(positionModifier)
            .then(scaleMod)
            .then(surfaceModifier)
            .border(0.95.dp, innerRimBrush, shape)
            .then(
                if (wrappedClick != null && interactionSource != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = wrappedClick
                    )
                } else Modifier
            )
            .padding(contentPadding),
        content = content
    )
}

/**
 * Recessed optical glass well matching bilalgursen/liquid-glass `tokens.well`:
 * slightly deeper translucent interior with crisp subtle bottom-edge catchlight.
 */
@Composable
fun InnerWellCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fillColor = if (isLight) Color(0xFF0E1018).copy(alpha = 0.042f) else Color(0xFF090A0E).copy(alpha = 0.56f)
    val rimBrush = remember(isLight) {
        Brush.verticalGradient(
            colors = listOf(
                if (isLight) Color.Black.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.38f),
                if (isLight) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.09f)
            )
        )
    }
    Column(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(0.8.dp, rimBrush, shape)
            .padding(14.dp),
        content = content
    )
}

@Composable
fun DurationText(
    durationMs: Long,
    numberSize: TextUnit = 32.sp,
    unitSize: TextUnit = 14.sp,
    color: Color = LocalEarStatsColors.current.textPrimary,
    mutedUnitColor: Color = LocalEarStatsColors.current.textSecondary
) {
    val minutes = durationMs.coerceAtLeast(0) / 60000
    val number = SpanStyle(
        color = color,
        fontSize = numberSize,
        fontWeight = FontWeight.Bold,
        fontFeatureSettings = "tnum"
    )
    val unit = SpanStyle(
        color = mutedUnitColor,
        fontSize = unitSize,
        fontWeight = FontWeight.Medium
    )
    Text(
        buildAnnotatedString {
            withStyle(number) { append("${minutes / 60}") }
            withStyle(unit) { append(" h ") }
            withStyle(number) { append("${minutes % 60}") }
            withStyle(unit) { append(" min") }
        },
        maxLines = 1
    )
}

/**
 * Liquid Glass Tabs / Segmented Control inspired by bilalgursen/liquid-glass (`GlassTabs`):
 * Frosted glass capsule track + a draggable, spring-bouncing refractive Liquid Glass Lens pill
 * that inflates with chromatic aberration and velocity squash-stretch as you drag or tap between tabs,
 * while settling into a crisp high-contrast pill for effortless legibility.
 */
@Composable
fun ObsidianSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp
) {
    if (options.isEmpty()) return
    val colors = LocalEarStatsColors.current
    val backdrop = LocalGlassBackdrop.current
    val isLight = colors.isLight
    val count = options.size
    val clamped = selectedIndex.coerceIn(0, count - 1)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestSelected by rememberUpdatedState(clamped)
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val capsule = remember { Capsule() }
    val scope = rememberCoroutineScope()

    val trackTint = if (isLight) Color(0xFFFFFFFF).copy(alpha = 0.62f) else Color(0xFF17181E).copy(alpha = 0.66f)
    val trackRim = remember(isLight) {
        Brush.verticalGradient(
            colors = listOf(
                if (isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.22f),
                if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.06f)
            )
        )
    }
    val activePillBg = if (isLight) Color(0xFF14151B) else Color(0xFFF6F7FB)
    val activeTextColor = if (isLight) Color.White else Color(0xFF0A0A0E)
    val inactiveTextColor = if (isLight) Color(0xFF555562) else Color(0xFFA0A1B0)

    val trackGlassModifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { capsule },
            effects = {
                vibrancy()
                blur(6.dp.toPx())
                lens(
                    refractionHeight = 7.dp.toPx(),
                    refractionAmount = 10.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = false
                )
            },
            highlight = { Highlight.Default.copy(alpha = if (isLight) 0.55f else 0.28f) },
            shadow = { Shadow(radius = 8.dp, color = Color.Black.copy(alpha = if (isLight) 0.05f else 0.28f)) },
            onDrawSurface = { drawRect(trackTint) }
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(if (isLight) Color(0xFFE9E9F0) else Color(0xFF14141A))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .selectableGroup()
            .then(trackGlassModifier)
            .border(0.85.dp, trackRim, CircleShape)
            .padding(3.dp)
    ) {
        val density = LocalDensity.current
        val innerWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val segWidth = maxWidth / count
        val segWidthPx = innerWidthPx / count
        val maxIdxFloat = (count - 1).coerceAtLeast(1).toFloat()

        val touchSlopPx = LocalViewConfiguration.current.touchSlop
        var dragIndex by remember(count) { mutableFloatStateOf(clamped.toFloat()) }
        var didDrag by remember(count) { mutableStateOf(false) }
        var verticalCancelled by remember(count) { mutableStateOf(false) }
        var cumulativeDragX by remember(count) { mutableFloatStateOf(0f) }
        var cumulativeDragY by remember(count) { mutableFloatStateOf(0f) }
        var tappedStartIdx by remember(count) { mutableStateOf(clamped) }

        val dampedDrag = remember(scope, count, segWidthPx, isLtr, touchSlopPx) {
            DampedDragAnimation(
                animationScope = scope,
                initialValue = clamped.toFloat(),
                valueRange = 0f..maxIdxFloat,
                visibilityThreshold = 0.002f,
                initialScale = 1f,
                pressedScale = 1.07f,
                onDragStarted = { pos ->
                    didDrag = false
                    verticalCancelled = false
                    cumulativeDragX = 0f
                    cumulativeDragY = 0f
                    val rawIdx = (pos.x / segWidthPx).toInt().coerceIn(0, count - 1)
                    tappedStartIdx = if (isLtr) rawIdx else (count - 1 - rawIdx)
                    dragIndex = latestSelected.toFloat()
                },
                onDragStopped = {
                    if (verticalCancelled) {
                        dragIndex = latestSelected.toFloat()
                        updateValue(latestSelected.toFloat())
                    } else {
                        val finalIdx = if (didDrag) {
                            dragIndex.roundToInt().coerceIn(0, count - 1)
                        } else if (hypot(cumulativeDragX, cumulativeDragY) <= touchSlopPx) {
                            tappedStartIdx
                        } else {
                            latestSelected
                        }
                        dragIndex = finalIdx.toFloat()
                        updateValue(finalIdx.toFloat())
                        if (finalIdx != latestSelected) {
                            latestOnSelect(finalIdx)
                        }
                    }
                    didDrag = false
                    verticalCancelled = false
                    cumulativeDragX = 0f
                    cumulativeDragY = 0f
                },
                onDragCancelled = {
                    dragIndex = latestSelected.toFloat()
                    updateValue(latestSelected.toFloat())
                    didDrag = false
                    verticalCancelled = false
                    cumulativeDragX = 0f
                    cumulativeDragY = 0f
                },
                onDrag = { _, dragAmount ->
                    if (verticalCancelled) return@DampedDragAnimation
                    cumulativeDragX += dragAmount.x
                    cumulativeDragY += dragAmount.y
                    if (!didDrag) {
                        val absX = abs(cumulativeDragX)
                        val absY = abs(cumulativeDragY)
                        if (absY >= touchSlopPx && absY > absX) {
                            // Vertical scroll intent: relinquish gesture without changing selection
                            verticalCancelled = true
                            dragIndex = latestSelected.toFloat()
                            updateValue(latestSelected.toFloat())
                            return@DampedDragAnimation
                        }
                        if (absX >= touchSlopPx && absX >= absY) {
                            didDrag = true
                            dragIndex = latestSelected.toFloat()
                        }
                    }
                    if (didDrag) {
                        val delta = (if (isLtr) dragAmount.x else -dragAmount.x) / segWidthPx
                        val next = (dragIndex + delta).fastCoerceIn(0f, maxIdxFloat)
                        dragIndex = next
                        updateValue(next)
                    }
                }
            )
        }

        LaunchedEffect(dampedDrag) {
            snapshotFlow { latestSelected }
                .collectLatest { idx ->
                    val target = idx.toFloat()
                    if (abs(dampedDrag.targetValue - target) > 0.01f && !didDrag) {
                        dragIndex = target
                        dampedDrag.animateToValue(target)
                    }
                }
        }

        // Sliding Refractive Liquid Glass Pill Lens
        val pillGlassModifier = if (backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { capsule },
                effects = {
                    val p = dampedDrag.pressProgress
                    vibrancy()
                    blur(lerp(2.dp.toPx(), 4.dp.toPx(), p))
                    lens(
                        refractionHeight = lerp(4.dp.toPx(), 12.dp.toPx(), p),
                        refractionAmount = lerp(8.dp.toPx(), 22.dp.toPx(), p),
                        depthEffect = true,
                        chromaticAberration = p > 0.08f
                    )
                },
                highlight = {
                    Highlight.Default.copy(alpha = lerp(0.50f, 0.92f, dampedDrag.pressProgress))
                },
                shadow = {
                    Shadow(
                        radius = lerp(4f, 10f, dampedDrag.pressProgress).dp,
                        color = Color.Black.copy(alpha = if (isLight) 0.14f else 0.34f)
                    )
                },
                layerBlock = {
                    val v = (dampedDrag.velocity / 16f).fastCoerceIn(-0.18f, 0.18f)
                    scaleX = dampedDrag.scaleX * (1f + abs(v) * 0.55f)
                    scaleY = dampedDrag.scaleY * (1f - abs(v) * 0.25f)
                    translationX = dampedDrag.value * segWidthPx * (if (isLtr) 1f else -1f)
                },
                onDrawSurface = {
                    // Stays crisp high-contrast at rest; turns clearer refractive lens while dragged!
                    val p = dampedDrag.pressProgress
                    drawRect(activePillBg.copy(alpha = lerp(0.95f, if (isLight) 0.72f else 0.42f, p)))
                }
            )
        } else {
            Modifier
                .graphicsLayer {
                    translationX = dampedDrag.value * segWidthPx * (if (isLtr) 1f else -1f)
                    scaleX = dampedDrag.scaleX
                    scaleY = dampedDrag.scaleY
                }
                .clip(CircleShape)
                .background(activePillBg)
        }

        Box(
            Modifier
                .width(segWidth)
                .fillMaxHeight()
                .then(pillGlassModifier)
        )

        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .then(dampedDrag.modifier)
        ) {
            options.forEachIndexed { idx, label ->
                val activeFocus = (1f - abs(dampedDrag.value - idx)).coerceIn(0f, 1f)
                val selected = idx == clamped
                val textColor by animateColorAsState(
                    targetValue = if (activeFocus > 0.5f) {
                        if (dampedDrag.pressProgress > 0.45f && !isLight) Color.White else activeTextColor
                    } else {
                        inactiveTextColor
                    },
                    animationSpec = tween(140),
                    label = "obsidian_seg_txt"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .semantics {
                            this.selected = selected
                            role = Role.Tab
                            onClick(label = label) {
                                dragIndex = idx.toFloat()
                                dampedDrag.animateToValue(idx.toFloat())
                                latestOnSelect(idx)
                                true
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = textColor,
                        fontSize = 13.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Delegates existing FlatSegmentedControl callers to the Liquid Glass Tabs control
 * for unified high-contrast refractive physics across every screen.
 */
@Composable
fun FlatSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) = ObsidianSegmentedControl(options, selectedIndex, onSelect, modifier)

/**
 * Shared physical-drag Kyant0 Liquid Glass capsule container used by floating top bar buttons.
 * Preserves authentic elastic drag pull & damped rebound untouched.
 */
@Composable
private fun LiquidGlassDraggableContainer(
    onClick: () -> Unit,
    enabled: Boolean = true,
    recordSource: Boolean = true,
    onBoundsMeasured: ((Rect) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val backdrop = LocalGlassBackdrop.current
    val recordTapSource = LocalRecordTapSource.current
    val scope = rememberCoroutineScope()
    val latestOnClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestRecordSource by rememberUpdatedState(recordSource)
    val density = LocalDensity.current
    val tapSlopPx = with(density) { 18.dp.toPx() }
    var boundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val pressProgress = remember { Animatable(0f, 0.001f) }
    val dragOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold) }
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
    val capsule = remember { Capsule() }

    val dragGestureModifier = if (enabled) {
        Modifier.pointerInput(tapSlopPx) {
            var maxPullDistance = 0f
            inspectDragGestures(
                onDragStart = {
                    maxPullDistance = 0f
                    scope.launch {
                        pressProgress.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 500f))
                    }
                },
                onDragEnd = {
                    val peakPull = maxOf(maxPullDistance, hypot(dragOffset.value.x, dragOffset.value.y))
                    scope.launch {
                        launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f)) }
                        launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 320f)) }
                    }
                    if (latestEnabled && peakPull <= tapSlopPx) {
                        if (latestRecordSource) {
                            boundsInRoot?.let { recordTapSource(TapSourceBounds(it, 24.dp)) }
                        }
                        latestOnClick()
                    }
                },
                onDragCancel = {
                    maxPullDistance = Float.MAX_VALUE
                    scope.launch {
                        launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f)) }
                        launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 320f)) }
                    }
                }
            ) { _, dragAmount ->
                val next = dragOffset.value + dragAmount
                val dist = hypot(next.x, next.y)
                if (dist > maxPullDistance) maxPullDistance = dist
                scope.launch {
                    dragOffset.snapTo(next)
                }
            }
        }
    } else Modifier

    val surfaceTint =
        if (isLight) Color(0xFFFFFFFF).copy(alpha = 0.62f)
        else Color(0xFF16161C).copy(alpha = 0.68f)

    val glassModifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { capsule },
            effects = {
                val p = pressProgress.value
                if (p > 0.002f) {
                    vibrancy()
                    blur(lerp(4f.dp.toPx(), 6f.dp.toPx(), p))
                    lens(
                        refractionHeight = lerp(8f.dp.toPx(), 14f.dp.toPx(), p),
                        refractionAmount = lerp(16f.dp.toPx(), 28f.dp.toPx(), p),
                        depthEffect = true,
                        chromaticAberration = p > 0.05f
                    )
                }
            },
            highlight = {
                val p = pressProgress.value
                Highlight.Default.copy(
                    alpha = lerp(if (isLight) 0.85f else 0.36f, 0.90f, p)
                )
            },
            shadow = {
                val p = pressProgress.value
                Shadow(
                    radius = lerp(8f.dp.value, 16f.dp.value, p).dp,
                    color = Color.Black.copy(alpha = lerp(if (isLight) 0.07f else 0.35f, if (isLight) 0.14f else 0.52f, p))
                )
            },
            innerShadow = {
                val p = pressProgress.value
                InnerShadow(
                    radius = lerp(2f.dp.value, 6f.dp.value, p).dp,
                    alpha = lerp(0f, 0.40f, p)
                )
            },
            layerBlock = {
                val p = pressProgress.value
                val baseScale = lerp(1f, 1.12f, p)

                val offset = dragOffset.value
                val maxTravel = size.minDimension * 0.44f
                val tx = maxTravel * tanh(0.45f * offset.x / maxTravel)
                val ty = maxTravel * tanh(0.45f * offset.y / maxTravel)
                translationX = tx
                translationY = ty

                val pullNorm = (hypot(tx, ty) / maxTravel).coerceIn(0f, 1f)
                val angle = atan2(ty, tx)
                val stretch = 0.14f * pullNorm
                val squash = 0.06f * pullNorm
                val cosA = abs(cos(angle))
                val sinA = abs(sin(angle))
                scaleX = baseScale * (1f + stretch * cosA - squash * sinA)
                scaleY = baseScale * (1f + stretch * sinA - squash * cosA)
            },
            onDrawSurface = {
                val p = pressProgress.value
                drawRect(surfaceTint)
                if (p > 0f) {
                    drawRect(Color.White.copy(alpha = (if (isLight) 0.14f else 0.08f) * p))
                }
            }
        )
    } else {
        Modifier
            .clip(CircleShape)
            .background(colors.innerSurface)
            .border(0.75.dp, colors.borderHairline, CircleShape)
    }

    Box(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.45f)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                if (!enabled) disabled()
                onClick {
                    if (latestEnabled) {
                        if (latestRecordSource) {
                            boundsInRoot?.let { recordTapSource(TapSourceBounds(it, 24.dp)) }
                        }
                        latestOnClick()
                        true
                    } else {
                        false
                    }
                }
            }
            .onGloballyPositioned { coords ->
                val rect = coords.boundsInRoot()
                boundsInRoot = rect
                onBoundsMeasured?.invoke(rect)
            }
            .then(glassModifier)
            .then(interactiveHighlight.modifier)
            .then(if (enabled) interactiveHighlight.gestureModifier else Modifier)
            .then(dragGestureModifier),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
fun CircularIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    recordSource: Boolean = true,
    tint: Color? = null,
    enabled: Boolean = true,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier,
    onBoundsMeasured: ((Rect) -> Unit)? = null
) {
    val colors = LocalEarStatsColors.current
    LiquidGlassDraggableContainer(
        onClick = onClick,
        enabled = enabled,
        recordSource = recordSource,
        onBoundsMeasured = onBoundsMeasured,
        modifier = modifier.size(size)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(if (size <= 36.dp) 18.dp else 19.dp),
            tint = tint ?: colors.textPrimary
        )
    }
}

/**
 * Compact optical Liquid Glass icon button (for inline controls like `<` / `>` period steppers)
 * with bilalgursen/liquid-glass rim refraction, specular touch highlight, and spring press physics.
 */
@Composable
fun LiquidGlassMiniIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color? = null,
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val backdrop = LocalGlassBackdrop.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.52f, stiffness = 460f),
        label = "mini_glass_btn_scale"
    )
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
    val capsule = remember { Capsule() }
    val surfaceTint = if (isLight) Color.White.copy(alpha = 0.68f) else Color(0xFF1B1C23).copy(alpha = 0.66f)
    val rimBrush = remember(isLight) {
        Brush.verticalGradient(
            colors = listOf(
                if (isLight) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.24f),
                if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.06f)
            )
        )
    }

    val glassMod = Modifier
        .shadow(
            elevation = if (isLight) 4.dp else 6.dp,
            shape = CircleShape,
            ambientColor = Color.Black.copy(alpha = if (isLight) 0.06f else 0.28f),
            spotColor = Color.Black.copy(alpha = if (isLight) 0.08f else 0.30f)
        )
        .clip(CircleShape)
        .drawWithCache {
            val sheen = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (isLight) 0.28f else 0.09f),
                0.48f to Color.Transparent
            )
            onDrawBehind {
                drawRect(surfaceTint)
                drawRect(sheen)
            }
        }

    Box(
        modifier = modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.36f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glassMod)
            .border(0.85.dp, rimBrush, CircleShape)
            .then(interactiveHighlight.modifier)
            .then(if (enabled) interactiveHighlight.gestureModifier else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            tint = tint ?: colors.textPrimary
        )
    }
}

/**
 * Optical Liquid Glass Chip inspired by bilalgursen/liquid-glass (`GlassButton` clear/tinted):
 * Used for toggles, filter pills, device selector chips, and inline actions.
 */
@Composable
fun LiquidGlassChip(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color = LocalEarStatsColors.current.musicAccent,
    enabled: Boolean = true,
    height: Dp = 34.dp,
    horizontalPadding: Dp = 12.dp,
    onBoundsMeasured: ((Rect) -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    val backdrop = LocalGlassBackdrop.current
    val scope = rememberCoroutineScope()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (enabled && pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.54f, stiffness = 460f),
        label = "glass_chip_scale"
    )
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
    val capsule = remember { Capsule() }

    val tintOverlay = when {
        selected -> accentColor.copy(alpha = if (isLight) 0.20f else 0.30f)
        isLight -> Color.White.copy(alpha = 0.68f)
        else -> Color(0xFF1A1B22).copy(alpha = 0.66f)
    }
    val rimBrush = remember(selected, accentColor, isLight) {
        if (selected) {
            Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.72f),
                    accentColor.copy(alpha = 0.32f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    if (isLight) Color.White.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.24f),
                    if (isLight) Color.Black.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.07f)
                )
            )
        }
    }

    val glassMod = Modifier
        .shadow(
            elevation = if (isLight) 4.dp else 6.dp,
            shape = CircleShape,
            ambientColor = Color.Black.copy(alpha = if (isLight) 0.06f else 0.26f),
            spotColor = Color.Black.copy(alpha = if (isLight) 0.07f else 0.28f)
        )
        .clip(CircleShape)
        .drawWithCache {
            val sheen = Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (isLight) 0.26f else 0.08f),
                0.45f to Color.Transparent
            )
            onDrawBehind {
                drawRect(tintOverlay)
                drawRect(sheen)
            }
        }

    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.42f)
            .onGloballyPositioned { onBoundsMeasured?.invoke(it.boundsInRoot()) }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glassMod)
            .border(if (selected) 1.dp else 0.85.dp, rimBrush, CircleShape)
            .then(interactiveHighlight.modifier)
            .then(if (enabled) interactiveHighlight.gestureModifier else Modifier)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        content = content
    )
}

/**
 * Translucent glass pill badge inspired by bilalgursen/liquid-glass (`GlassBadge`) for compact metadata tags.
 */
@Composable
fun LiquidGlassBadge(
    text: String,
    modifier: Modifier = Modifier,
    accentColor: Color? = null
) {
    val c = LocalEarStatsColors.current
    val isLight = c.isLight
    val fill = when {
        accentColor != null -> accentColor.copy(alpha = if (isLight) 0.13f else 0.20f)
        isLight -> Color.White.copy(alpha = 0.72f)
        else -> Color(0xFF1F2029).copy(alpha = 0.72f)
    }
    val stroke = when {
        accentColor != null -> accentColor.copy(alpha = if (isLight) 0.26f else 0.36f)
        isLight -> Color.Black.copy(alpha = 0.07f)
        else -> Color.White.copy(alpha = 0.13f)
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(fill)
            .border(0.75.dp, stroke, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = accentColor ?: c.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = if (accentColor != null) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun LiquidGlassPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Boolean = false,
    recordSource: Boolean = false,
    onBoundsMeasured: ((Rect) -> Unit)? = null
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors.isLight
    if (accent) {
        // High-contrast Solid CTA pill adhering to Solid CTA Rule + bilalgursen elastic press & specular sheen
        val scope = rememberCoroutineScope()
        val interactionSource = remember { MutableInteractionSource() }
        val pressed by interactionSource.collectIsPressedAsState()
        val pressScale by animateFloatAsState(
            targetValue = if (enabled && pressed) 0.955f else 1f,
            animationSpec = spring(dampingRatio = 0.56f, stiffness = 460f),
            label = "cta_press_scale"
        )
        val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }
        val bg = if (isLight) Color(0xFF121218) else Color(0xFFFFFFFF)
        val rim = remember(isLight) {
            Brush.verticalGradient(
                colors = listOf(
                    if (isLight) Color.White.copy(alpha = 0.28f) else Color.White,
                    if (isLight) Color.Black.copy(alpha = 0.25f) else Color(0xFFD6D8E4)
                )
            )
        }
        Box(
            modifier = modifier
                .height(42.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .onGloballyPositioned { onBoundsMeasured?.invoke(it.boundsInRoot()) }
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    shadowElevation = if (pressed) 4f else 10f
                    shape = CircleShape
                    clip = true
                }
                .background(bg)
                .drawWithContent {
                    drawContent()
                    // Subtle optical top-edge catchlight
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.White.copy(alpha = if (isLight) 0.14f else 0.35f),
                            0.42f to Color.Transparent
                        )
                    )
                }
                .border(0.9.dp, rim, CircleShape)
                .then(interactiveHighlight.modifier)
                .then(if (enabled) interactiveHighlight.gestureModifier else Modifier)
                .clickable(
                    enabled = enabled,
                    interactionSource = interactionSource,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = text,
                color = if (isLight) Color.White else Color(0xFF0A0A0E),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    } else {
        LiquidGlassDraggableContainer(
            onClick = onClick,
            enabled = enabled,
            recordSource = recordSource,
            onBoundsMeasured = onBoundsMeasured,
            modifier = modifier.height(42.dp)
        ) {
            Text(
                text = text,
                color = colors.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}
