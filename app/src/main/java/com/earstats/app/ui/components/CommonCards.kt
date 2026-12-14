package com.earstats.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tanh

data class TapSourceBounds(val rect: Rect, val cornerRadius: Dp = 22.dp)

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalRecordTapSource = staticCompositionLocalOf<(TapSourceBounds) -> Unit> { {} }

/**
 * Pure OLED Obsidian canvas with an ultra-subtle atmospheric acoustic bloom.
 * Replaces the old noisy drafting grid so glowing dot matrices, aurora cards, and typography pop like hardware jewels.
 */
@Composable
fun AmbientObsidianBackdrop(
    background: Color,
    isLight: Boolean,
    ambientTint: Color = Color(0xFF7C6BFF),
    modifier: Modifier = Modifier
) {
    val animatedTint by animateColorAsState(
        targetValue = ambientTint,
        animationSpec = tween(durationMillis = 520),
        label = "ambient_backdrop_tint"
    )
    Box(
        modifier = modifier.drawBehind {
            drawRect(background)
            // Soft atmospheric bloom near the upper-center to give floating glass controls real colored light to refract
            val topBloomCenter = Offset(size.width * 0.50f, size.height * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedTint.copy(alpha = if (isLight) 0.085f else 0.095f),
                        animatedTint.copy(alpha = if (isLight) 0.025f else 0.03f),
                        Color.Transparent
                    ),
                    center = topBloomCenter,
                    radius = size.width * 0.92f
                ),
                radius = size.width * 0.92f,
                center = topBloomCenter
            )
            // Subtle counter-balanced bottom warmth for the floating dock to catch
            val bottomBloomCenter = Offset(size.width * 0.50f, size.height * 0.96f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        animatedTint.copy(alpha = if (isLight) 0.055f else 0.065f),
                        Color.Transparent
                    ),
                    center = bottomBloomCenter,
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = bottomBloomCenter
            )
        }
    )
}

/**
 * Obsidian Acoustic 2.0 Surface Card:
 * Crisp architectural obsidian finish with a 1px specular top-edge highlight (no muddy milky blur on content cards).
 * Optionally accepts an [ambientGlow] color for hero cards that radiate soft bottom-edge nebula light.
 */
@Composable
fun MatteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 22.dp,
    ambientGlow: Color? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val recordSource = LocalRecordTapSource.current
    val isLight = colors == EarStatsLightColors
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    var boundsInRoot by remember { mutableStateOf<Rect?>(null) }

    val wrappedClick: (() -> Unit)? = if (onClick != null) {
        {
            boundsInRoot?.let { recordSource(TapSourceBounds(it, cornerRadius)) }
            onClick()
        }
    } else null

    val positionModifier = if (onClick != null) {
        Modifier.onGloballyPositioned { coords -> boundsInRoot = coords.boundsInRoot() }
    } else Modifier

    val borderBrush = remember(isLight, ambientGlow) {
        if (ambientGlow != null) {
            Brush.verticalGradient(
                colors = listOf(
                    if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.13f),
                    ambientGlow.copy(alpha = if (isLight) 0.34f else 0.44f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    if (isLight) Color.Black.copy(alpha = 0.07f) else Color.White.copy(alpha = 0.11f),
                    if (isLight) Color.Black.copy(alpha = 0.03f) else Color.White.copy(alpha = 0.025f)
                )
            )
        }
    }

    val surfaceFill = if (isLight) colors.cardSurface else Color(0xFF101015)

    Column(
        modifier = modifier
            .then(positionModifier)
            .clip(shape)
            .background(surfaceFill)
            .then(
                if (ambientGlow != null) {
                    Modifier.drawBehind {
                        val r = size.width * 0.85f
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ambientGlow.copy(alpha = if (isLight) 0.18f else 0.30f),
                                    ambientGlow.copy(alpha = if (isLight) 0.04f else 0.08f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.72f, size.height * 1.08f),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(size.width * 0.72f, size.height * 1.08f)
                        )
                    }
                } else Modifier
            )
            .border(0.85.dp, borderBrush, shape)
            .then(
                if (wrappedClick != null) {
                    Modifier.clickable(
                        role = Role.Button,
                        onClick = wrappedClick
                    )
                } else Modifier
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun InnerWellCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fillColor = if (isLight) Color.Black.copy(alpha = 0.03f) else Color(0xFF16161D)
    val strokeColor = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.06f)
    Column(
        modifier = modifier
            .clip(shape)
            .background(fillColor)
            .border(0.75.dp, strokeColor, shape)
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
 * High-contrast architectural Obsidian Segmented Control:
 * Crisp pure-white sliding capsule with pure-black bold text in Dark Mode (matching the video's
 * iconic周/月/年/总计 selector!), and deep obsidian sliding capsule with white text in Light Mode.
 */
@Composable
fun ObsidianSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp
) {
    if (options.isEmpty()) return
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val count = options.size
    val clamped = selectedIndex.coerceIn(0, count - 1)
    val trackBg = if (isLight) Color(0xFFE9E9F0) else Color(0xFF14141A)
    val trackBorder = if (isLight) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.09f)
    val activePillBg = if (isLight) Color(0xFF121218) else Color(0xFFFFFFFF)
    val activeTextColor = if (isLight) Color.White else Color(0xFF0A0A0E)
    val inactiveTextColor = if (isLight) Color(0xFF555562) else Color(0xFF9A9AA8)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .selectableGroup()
            .clip(CircleShape)
            .background(trackBg)
            .border(0.8.dp, trackBorder, CircleShape)
            .padding(3.dp)
    ) {
        val segWidth = maxWidth / count
        val indicatorOffset by animateDpAsState(
            targetValue = segWidth * clamped,
            animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
            label = "obsidian_seg_offset"
        )

        // Sliding solid high-contrast active pill
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(segWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(activePillBg)
        )

        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            options.forEachIndexed { idx, label ->
                val selected = idx == clamped
                val textColor by animateColorAsState(
                    targetValue = if (selected) activeTextColor else inactiveTextColor,
                    animationSpec = tween(180),
                    label = "obsidian_seg_txt"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .selectable(
                            selected = selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(idx) },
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
 * Delegates existing FlatSegmentedControl callers to the crisp ObsidianSegmentedControl
 * for unified high-contrast typography across every screen.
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
    val isLight = colors == EarStatsLightColors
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
            inspectDragGestures(
                onDragStart = {
                    scope.launch {
                        pressProgress.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 500f))
                    }
                },
                onDragEnd = {
                    val pulledDistance = hypot(dragOffset.value.x, dragOffset.value.y)
                    scope.launch {
                        launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f)) }
                        launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 320f)) }
                    }
                    if (latestEnabled && pulledDistance <= tapSlopPx) {
                        if (latestRecordSource) {
                            boundsInRoot?.let { recordTapSource(TapSourceBounds(it, 24.dp)) }
                        }
                        latestOnClick()
                    }
                },
                onDragCancel = {
                    scope.launch {
                        launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 400f)) }
                        launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.42f, stiffness = 320f)) }
                    }
                }
            ) { _, dragAmount ->
                scope.launch {
                    dragOffset.snapTo(dragOffset.value + dragAmount)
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
                vibrancy()
                blur(lerp(4f.dp.toPx(), 6f.dp.toPx(), p))
                lens(
                    refractionHeight = lerp(8f.dp.toPx(), 14f.dp.toPx(), p),
                    refractionAmount = lerp(16f.dp.toPx(), 28f.dp.toPx(), p),
                    depthEffect = true,
                    chromaticAberration = p > 0.05f
                )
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
    tint: Color? = null
) {
    val colors = LocalEarStatsColors.current
    LiquidGlassDraggableContainer(
        onClick = onClick,
        recordSource = recordSource,
        modifier = Modifier.size(40.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(19.dp),
            tint = tint ?: colors.textPrimary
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
    val isLight = colors == EarStatsLightColors
    if (accent) {
        // High-contrast Solid CTA pill adhering to the glassmorphism Solid CTA rule
        Box(
            modifier = modifier
                .height(40.dp)
                .alpha(if (enabled) 1f else 0.45f)
                .onGloballyPositioned { onBoundsMeasured?.invoke(it.boundsInRoot()) }
                .clip(CircleShape)
                .background(if (isLight) Color(0xFF121218) else Color(0xFFFFFFFF))
                .clickable(enabled = enabled, onClick = onClick)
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
            modifier = modifier.height(40.dp)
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
