package com.earstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tanh

data class TapSourceBounds(val rect: Rect, val cornerRadius: Dp = 22.dp)

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
val LocalRecordTapSource = staticCompositionLocalOf<(TapSourceBounds) -> Unit> { {} }

@Composable
fun MatteCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    cornerRadius: Dp = 22.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val backdrop = LocalGlassBackdrop.current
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
        Modifier.onGloballyPositioned { coords ->
            boundsInRoot = coords.boundsInRoot()
        }
    } else Modifier

    if (backdrop != null) {
        val scope = rememberCoroutineScope()
        val highlightEffect = remember(scope, onClick != null) {
            if (onClick != null) InteractiveHighlight(animationScope = scope) else null
        }
        val surfaceTint =
            if (isLight) Color(0xFFFAFAFC).copy(alpha = 0.54f)
            else Color(0xFF141418).copy(alpha = 0.50f)

        Column(
            modifier = modifier
                .then(positionModifier)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(14f.dp.toPx())
                        lens(
                            refractionHeight = 8f.dp.toPx(),
                            refractionAmount = 16f.dp.toPx(),
                            depthEffect = true
                        )
                    },
                    highlight = {
                        Highlight.Default.copy(
                            alpha = if (isLight) 0.85f else 0.44f
                        )
                    },
                    shadow = {
                        Shadow(
                            radius = 14f.dp,
                            color = Color.Black.copy(alpha = if (isLight) 0.065f else 0.32f)
                        )
                    },
                    innerShadow = null,
                    layerBlock = if (highlightEffect != null) {
                        {
                            val p = highlightEffect.pressProgress
                            val s = lerp(1f, 0.985f, p)
                            scaleX = s
                            scaleY = s
                        }
                    } else {
                        null
                    },
                    onDrawSurface = { drawRect(surfaceTint) }
                )
                .then(
                    if (wrappedClick != null && highlightEffect != null) {
                        Modifier
                            .clickable(
                                interactionSource = null,
                                indication = null,
                                role = Role.Button,
                                onClick = wrappedClick
                            )
                            .then(highlightEffect.modifier)
                            .then(highlightEffect.gestureModifier)
                    } else {
                        Modifier
                    }
                )
                .padding(16.dp),
            content = content
        )
    } else {
        Column(
            modifier = modifier
                .then(positionModifier)
                .clip(shape)
                .background(colors.cardSurface)
                .border(0.75.dp, colors.borderHairline, shape)
                .then(
                    if (wrappedClick != null) {
                        Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = wrappedClick
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(16.dp),
            content = content
        )
    }
}

@Composable
fun InnerWellCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val hasGlass = LocalGlassBackdrop.current != null
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val fillColor = when {
        hasGlass && isLight -> Color.Black.copy(alpha = 0.035f)
        hasGlass -> Color.White.copy(alpha = 0.045f)
        else -> colors.innerSurface
    }
    val strokeColor = when {
        hasGlass && isLight -> Color.Black.copy(alpha = 0.06f)
        hasGlass -> Color.White.copy(alpha = 0.08f)
        else -> colors.borderHairline
    }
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
            withStyle(unit) { append("h  ") }
            withStyle(number) { append("${minutes % 60}") }
            withStyle(unit) { append("min") }
        },
        maxLines = 1
    )
}

@Composable
fun FlatSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (options.isEmpty()) return
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val backdrop = LocalGlassBackdrop.current
    val count = options.size
    val clampedSelected = selectedIndex.coerceIn(0, count - 1)

    if (backdrop == null) {
        Row(
            modifier
                .selectableGroup()
                .clip(CircleShape)
                .background(colors.innerSurface)
                .border(0.75.dp, colors.borderHairline, CircleShape)
                .padding(3.dp)
        ) {
            options.forEachIndexed { i, title ->
                val selected = i == clampedSelected
                Box(
                    Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .background(if (selected) colors.pillSelectedBg else Color.Transparent)
                        .selectable(
                            selected = selected,
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab
                        ) { onSelect(i) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        title,
                        color = if (selected) colors.textPrimary else colors.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        return
    }

    val capsule = remember { Capsule() }
    val containerColor =
        if (isLight) Color(0xFFFAFAFA).copy(0.42f)
        else Color(0xFF121212).copy(0.42f)
    val baseTextColor = if (isLight) Color.Black.copy(0.65f) else Color.White.copy(0.72f)
    val activeLensTint = colors.musicAccent
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier.fillMaxWidth().selectableGroup(),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()).coerceAtLeast(1f) / count
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth.coerceAtLeast(1)).fastCoerceIn(-1f, 1f)
                with(density) {
                    3f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val latestSelected by rememberUpdatedState(clampedSelected)
        val latestOnSelect by rememberUpdatedState(onSelect)
        var currentIndex by remember(count) { mutableIntStateOf(clampedSelected) }

        val dampedDragAnimation = remember(animationScope, count) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = clampedSelected.toFloat(),
                valueRange = 0f..(count - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 48f / 36f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, count - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(0f, spring(1f, 300f, 0.5f))
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (count - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(count) {
            snapshotFlow { latestSelected }
                .collectLatest { index ->
                    currentIndex = index
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    latestOnSelect(index)
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffset,
                        size.height / 2f
                    )
                }
            )
        }

        val tabsRowContent: @Composable RowScope.(Boolean) -> Unit = { magnified ->
            options.forEachIndexed { index, title ->
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(capsule)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { latestOnSelect(index) }
                        )
                        .graphicsLayer {
                            if (magnified) {
                                val s = lerp(1f, 1.14f, dampedDragAnimation.pressProgress)
                                scaleX = s
                                scaleY = s
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = baseTextColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                }
            }
        }

        // Base outer liquid glass track
        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsule },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(18f.dp.toPx(), 18f.dp.toPx())
                    },
                    highlight = {
                        Highlight.Default.copy(alpha = if (isLight) 0.90f else 0.45f)
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 10f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(44f.dp)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabsRowContent(false)
        }

        // Hidden refracted accent layer captured for the sliding glass lens
        Row(
            Modifier
                .clearAndSetSemantics {}
                .alpha(0f)
                .layerBackdrop(tabsBackdrop)
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { capsule },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(18f.dp.toPx() * progress, 18f.dp.toPx() * progress)
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .height(36f.dp)
                .fillMaxWidth()
                .padding(horizontal = 4f.dp)
                .graphicsLayer(colorFilter = ColorFilter.tint(activeLensTint)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabsRowContent(true)
        }

        // Sliding liquid-glass lens capsule matching the bottom LiquidBottomTabs dock
        Box(
            Modifier
                .padding(horizontal = 4f.dp)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { capsule },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            8f.dp.toPx() * progress,
                            12f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = lerp(if (isLight) 0.72f else 0.38f, 1f, progress))
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = lerp(0.18f, 1f, progress))
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 6f.dp * progress,
                            alpha = progress
                        )
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(
                            if (isLight) Color.Black.copy(0.08f)
                            else Color.White.copy(0.11f),
                            alpha = 1f - progress
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(36f.dp)
                .fillMaxWidth(1f / count)
        )
    }
}

/**
 * Shared physical-drag Kyant0 Liquid Glass capsule container used by both
 * top-right circular icon buttons and capsule text action buttons (e.g. "编辑").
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
        if (isLight) Color(0xFFFAFAFC).copy(alpha = 0.50f)
        else Color(0xFF18181E).copy(alpha = 0.52f)

    val glassModifier = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { capsule },
            effects = {
                val p = pressProgress.value
                vibrancy()
                blur(lerp(3f.dp.toPx(), 5f.dp.toPx(), p))
                lens(
                    refractionHeight = lerp(10f.dp.toPx(), 16f.dp.toPx(), p),
                    refractionAmount = lerp(20f.dp.toPx(), 32f.dp.toPx(), p),
                    depthEffect = true,
                    chromaticAberration = p > 0.05f
                )
            },
            highlight = {
                val p = pressProgress.value
                Highlight.Default.copy(
                    alpha = lerp(if (isLight) 0.90f else 0.50f, 1f, p)
                )
            },
            shadow = {
                val p = pressProgress.value
                Shadow(
                    radius = lerp(10f.dp.value, 18f.dp.value, p).dp,
                    color = Color.Black.copy(alpha = lerp(if (isLight) 0.08f else 0.30f, if (isLight) 0.16f else 0.48f, p))
                )
            },
            innerShadow = {
                val p = pressProgress.value
                InnerShadow(
                    radius = lerp(3f.dp.value, 8f.dp.value, p).dp,
                    alpha = lerp(0f, 0.45f, p)
                )
            },
            layerBlock = {
                val p = pressProgress.value
                val baseScale = lerp(1f, 1.14f, p)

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
                    drawRect(
                        if (isLight) Color.White.copy(alpha = 0.12f * p)
                        else Color.White.copy(alpha = 0.08f * p)
                    )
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
    recordSource: Boolean = true
) {
    val colors = LocalEarStatsColors.current
    LiquidGlassDraggableContainer(
        onClick = onClick,
        recordSource = recordSource,
        modifier = Modifier.size(44.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp),
            tint = colors.textPrimary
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
    LiquidGlassDraggableContainer(
        onClick = onClick,
        enabled = enabled,
        recordSource = recordSource,
        onBoundsMeasured = onBoundsMeasured,
        modifier = modifier.height(40.dp)
    ) {
        Text(
            text = text,
            color = if (accent) colors.musicAccent else colors.textPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
    }
}
