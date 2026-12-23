package com.earstats.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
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

internal val LocalLiquidBottomTabScale =
    staticCompositionLocalOf { { 1f } }

@Composable
fun RowScope.LiquidBottomTab(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val scale = LocalLiquidBottomTabScale.current
    Column(
        modifier
            .clip(Capsule())
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content
    )
}

@Composable
fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (index: Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    isLightTheme: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val containerColor = (if (isLightTheme) Color.White else Color(0xFF131318)).copy(alpha = 0.78f)
    val rim = remember(isLightTheme) {
        val edge = if (isLightTheme) Color.Black else Color.White
        Brush.verticalGradient(
            listOf(edge.copy(alpha = if (isLightTheme) 0.12f else 0.30f), edge.copy(alpha = 0.04f))
        )
    }
    val dockHeight = 62.dp
    val lensHeight = dockHeight - 8.dp
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8f.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffset by remember(density, constraints.maxWidth) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val latestSelectedTab by rememberUpdatedState(selectedTabIndex)
        val latestOnTabSelected by rememberUpdatedState(onTabSelected)
        var currentIndex by remember {
            mutableIntStateOf(selectedTabIndex())
        }
        val dampedDragAnimation = remember(animationScope, tabWidth, isLtr, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 76f / 54f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            spring(1f, 300f, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }
        LaunchedEffect(Unit) {
            snapshotFlow { latestSelectedTab() }
                .collectLatest { index ->
                    currentIndex = index
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dampedDragAnimation.animateToValue(index.toFloat())
                    latestOnTabSelected(index)
                }
        }

        val interactiveHighlight = remember(animationScope, dampedDragAnimation) {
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

        Row(
            Modifier
                .graphicsLayer {
                    translationX = panelOffset
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { Capsule() },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) }
                )
                .then(interactiveHighlight.modifier)
                .border(Dp.Hairline, rim, Capsule())
                .selectableGroup()
                .height(dockHeight)
                .fillMaxWidth()
                .padding(4f.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )

        CompositionLocalProvider(
            LocalLiquidBottomTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer {
                        translationX = panelOffset
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { Capsule() },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(
                                24f.dp.toPx() * progress,
                                24f.dp.toPx() * progress
                            )
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) }
                    )
                    .then(interactiveHighlight.modifier)
                    .height(lensHeight)
                    .fillMaxWidth()
                    .padding(horizontal = 4f.dp)
                    .graphicsLayer(colorFilter = ColorFilter.tint(accentColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }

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
                    shape = { Capsule() },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(
                            radius = 8f.dp * progress,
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
                        drawRect(accentColor.copy(alpha = 0.12f * (1f - progress)))
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    }
                )
                .height(lensHeight)
                .fillMaxWidth(1f / tabsCount)
        )
    }
}

private data class EarStatsTabItem(
    val label: String,
    val icon: ImageVector
)

private val EarStatsTabs = listOf(
    EarStatsTabItem("今天", Icons.Rounded.GridView),
    EarStatsTabItem("趋势", Icons.Rounded.Equalizer),
    EarStatsTabItem("设备", Icons.Rounded.Headphones),
    EarStatsTabItem("设置", Icons.Rounded.Tune)
)

@Composable
fun EarStatsLiquidBottomBar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val themeStyle = LocalEarStatsThemeStyle.current

    if (themeStyle != AppThemeStyle.CLASSIC) {
        ThemedFloatingBottomBar(
            themeStyle = themeStyle,
            selectedTab = selectedTab,
            onTabSelected = onTabSelected,
            backdrop = backdrop,
            modifier = modifier
        )
        return
    }

    val isLightTheme = colors.isLight
    val inactiveColor = if (isLightTheme) Color(0xFF6B6B7A) else Color(0xFF8A8A98)

    LiquidBottomTabs(
        selectedTabIndex = { selectedTab },
        onTabSelected = onTabSelected,
        backdrop = backdrop,
        tabsCount = EarStatsTabs.size,
        isLightTheme = isLightTheme,
        accentColor = colors.dockAccent,
        modifier = modifier
    ) {
        EarStatsTabs.forEachIndexed { index, tab ->
            val painter = rememberVectorPainter(tab.icon)
            val selected = index == selectedTab
            val contentColor = if (selected) colors.dockAccent else inactiveColor
            val iconColorFilter = remember(contentColor) { ColorFilter.tint(contentColor) }
            LiquidBottomTab(selected = selected, onClick = { onTabSelected(index) }) {
                Box(
                    Modifier
                        .size(24f.dp)
                        .paint(painter, colorFilter = iconColorFilter)
                )
                BasicText(
                    text = tab.label,
                    style = TextStyle(
                        color = contentColor,
                        fontSize = 11f.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                )
            }
        }
    }
}

@Composable
private fun ThemedFloatingBottomBar(
    themeStyle: AppThemeStyle,
    selectedTab: Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val isPaper = themeStyle == AppThemeStyle.PAPER
    val isLumen = themeStyle == AppThemeStyle.LUMEN
    val dockHeight = if (isPaper) 60.dp else 64.dp
    val innerPad = 5.dp
    val pillHeight = dockHeight - innerPad * 2

    val capsule = remember { Capsule() }
    val lumenPillBrush = remember {
        Brush.horizontalGradient(listOf(Color(0xFFFF7A4D), Color(0xFFE0407F)))
    }
    val containerSurface = when (themeStyle) {
        AppThemeStyle.LUMEN -> Color(0xFFFFFCFA).copy(alpha = 0.80f)
        AppThemeStyle.NOCTURNE -> Color(0xFF1E1317).copy(alpha = 0.72f)
        AppThemeStyle.PAPER -> Color(0xFF2A1D16)
        AppThemeStyle.CLASSIC -> Color(0xFF131318).copy(alpha = 0.78f)
    }
    val rimBrush = remember(themeStyle) {
        when (themeStyle) {
            AppThemeStyle.LUMEN -> Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.95f), Color(0xFFFF7A4D).copy(alpha = 0.16f))
            )
            AppThemeStyle.NOCTURNE -> Brush.verticalGradient(
                listOf(Color(0xFFFFF5F0).copy(alpha = 0.16f), Color(0xFFFFF5F0).copy(alpha = 0.05f))
            )
            AppThemeStyle.PAPER -> Brush.verticalGradient(
                listOf(Color(0xFFF3ECDF).copy(alpha = 0.18f), Color.Transparent)
            )
            AppThemeStyle.CLASSIC -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.2f), Color.Transparent))
        }
    }
    val shadowColor = when (themeStyle) {
        AppThemeStyle.LUMEN -> Color(0xFFBE4654).copy(alpha = 0.24f)
        AppThemeStyle.NOCTURNE -> Color.Black.copy(alpha = 0.65f)
        AppThemeStyle.PAPER -> Color(0xFF2A1D16).copy(alpha = 0.36f)
        AppThemeStyle.CLASSIC -> Color.Black.copy(alpha = 0.30f)
    }

    val containerMod = if (isPaper) {
        Modifier
            .shadow(elevation = 14.dp, shape = CircleShape, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(CircleShape)
            .background(containerSurface)
            .border(0.8.dp, rimBrush, CircleShape)
    } else {
        Modifier
            .drawBackdrop(
                backdrop = backdrop,
                shape = { capsule },
                effects = {
                    vibrancy()
                    blur(10.dp.toPx())
                    lens(12.dp.toPx(), 16.dp.toPx(), depthEffect = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (isLumen) 0.75f else 0.28f) },
                shadow = { Shadow(radius = 14.dp, color = shadowColor) },
                onDrawSurface = { drawRect(containerSurface) }
            )
            .border(0.9.dp, rimBrush, CircleShape)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(dockHeight)
            .then(containerMod)
            .padding(innerPad),
        contentAlignment = Alignment.CenterStart
    ) {
        val count = EarStatsTabs.size
        val slotWidth = maxWidth / count
        val targetOffset = slotWidth * selectedTab.coerceIn(0, count - 1)
        val indicatorOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
            label = "themed_dock_indicator"
        )

        // Silky spring-gliding active pill
        Box(
            Modifier
                .offset(x = indicatorOffset)
                .width(slotWidth)
                .height(pillHeight)
                .then(
                    when (themeStyle) {
                        AppThemeStyle.LUMEN -> Modifier
                            .shadow(8.dp, CircleShape, ambientColor = Color(0xFFE0407F).copy(alpha = 0.40f), spotColor = Color(0xFFE0407F).copy(alpha = 0.45f))
                            .clip(CircleShape)
                            .background(lumenPillBrush)
                        AppThemeStyle.NOCTURNE -> Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFFFF5F0).copy(alpha = 0.12f))
                            .border(0.8.dp, Color(0xFFFFF5F0).copy(alpha = 0.12f), CircleShape)
                        AppThemeStyle.PAPER -> Modifier
                            .clip(CircleShape)
                            .background(Color(0xFFF3ECDF))
                        AppThemeStyle.CLASSIC -> Modifier
                    }
                )
        )

        Row(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .selectableGroup(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            EarStatsTabs.forEachIndexed { index, tab ->
                val selected = index == selectedTab
                val contentColor = when (themeStyle) {
                    AppThemeStyle.LUMEN -> if (selected) Color.White else Color(0xFF6E5A5F)
                    AppThemeStyle.NOCTURNE -> if (selected) Color(0xFFFFF5F0) else Color(0xFFFFF5F0).copy(alpha = 0.42f)
                    AppThemeStyle.PAPER -> if (selected) Color(0xFF2A1D16) else Color(0xFFF3ECDF).copy(alpha = 0.76f)
                    AppThemeStyle.CLASSIC -> Color.White
                }
                val painter = rememberVectorPainter(tab.icon)
                val iconFilter = remember(contentColor) { ColorFilter.tint(contentColor) }

                if (isPaper) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                                onTabSelected(index)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                    ) {
                        Box(Modifier.size(17.dp).paint(painter, colorFilter = iconFilter))
                        BasicText(
                            text = tab.label,
                            style = TextStyle(
                                color = contentColor,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                                onTabSelected(index)
                            },
                        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(Modifier.size(22.dp).paint(painter, colorFilter = iconFilter))
                        BasicText(
                            text = tab.label,
                            style = TextStyle(
                                color = contentColor,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }
    }
}
