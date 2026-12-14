package com.earstats.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class GooeyMenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector? = null,
    val accentDot: Color? = null,
    val selected: Boolean = false,
    val subtitle: String? = null,
    val destructive: Boolean = false,
    val submenuTitle: String? = null,
    val submenuItems: List<GooeyMenuItem> = emptyList(),
    val runImmediately: Boolean = true,
    val onClick: (() -> Unit)? = null
)

enum class GooeyMenuAlignment { End, Start, Center }

data class GooeyPopupRequest(
    val triggerId: String,
    val anchorBoundsInRoot: Rect,
    val anchorCornerRadius: Dp = 20.dp,
    val triggerIcon: ImageVector? = null,
    val triggerIconTint: Color? = null,
    val triggerLabel: String? = null,
    val items: List<GooeyMenuItem>,
    val alignment: GooeyMenuAlignment = GooeyMenuAlignment.End,
    val minWidth: Dp = 196.dp,
    val maxWidth: Dp = 268.dp
)

internal class PopupSession(val request: GooeyPopupRequest) {
    var closing by mutableStateOf(false)
    var afterClosed: (() -> Unit)? = null
}

@Stable
class GooeyPopupHostState {
    internal var session by mutableStateOf<PopupSession?>(null)
        private set

    val activeTriggerId: String? get() = session?.request?.triggerId

    fun show(request: GooeyPopupRequest) {
        if (session != null || request.items.isEmpty() || request.anchorBoundsInRoot.isEmpty) return
        session = PopupSession(request)
    }

    fun dismiss(afterClosed: (() -> Unit)? = null) {
        val current = session ?: return
        if (current.closing) return
        current.afterClosed = afterClosed
        current.closing = true
    }

    fun dismissIfTrigger(triggerId: String) {
        val current = session ?: return
        if (current.request.triggerId == triggerId) {
            current.afterClosed = null
            session = null
        }
    }

    internal fun finish(current: PopupSession) {
        if (session !== current) return
        session = null
        current.afterClosed?.invoke()
    }
}

@Composable
fun rememberGooeyPopupHostState() = remember { GooeyPopupHostState() }

val LocalGooeyPopupHost = staticCompositionLocalOf<GooeyPopupHostState?> { null }

@Composable
fun GooeyPopupTriggerAnchor(
    triggerId: String,
    modifier: Modifier = Modifier,
    content: @Composable (
        openMenu: (
            items: List<GooeyMenuItem>,
            icon: ImageVector?,
            iconTint: Color?,
            label: String?,
            alignment: GooeyMenuAlignment
        ) -> Unit,
        isHiddenByMorph: Boolean
    ) -> Unit
) {
    val host = LocalGooeyPopupHost.current
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val hidden = host?.activeTriggerId == triggerId
    DisposableEffect(host, triggerId) {
        onDispose { host?.dismissIfTrigger(triggerId) }
    }
    Box(
        modifier.onGloballyPositioned { bounds = it.boundsInRoot() }
            .then(if (hidden) Modifier.alpha(0f).clearAndSetSemantics {} else Modifier)
    ) {
        content({ items, icon, tint, label, alignment ->
            host?.show(
                GooeyPopupRequest(
                    triggerId, bounds, triggerIcon = icon, triggerIconTint = tint,
                    triggerLabel = label, items = items, alignment = alignment
                )
            )
        }, hidden)
    }
}

private typealias MenuStack = List<GooeyMenuItem>

private fun MenuStack.rows(request: GooeyPopupRequest) = lastOrNull()?.submenuItems ?: request.items

private class PageChange(val from: MenuStack, val to: MenuStack, val initial: Float = 0f) {
    var fraction by mutableFloatStateOf(if (from == to) 1f else initial)

    fun pop(): PageChange {
        val parent = to.dropLast(1)
        return PageChange(to, parent, if (parent == from) 1f - fraction else 0f)
    }
}

private suspend fun runFrames(duration: Float, speed: Float, update: (Float) -> Unit) {
    val start = withFrameNanos { it }
    var seconds = 0f
    while (seconds < duration) {
        seconds = withFrameNanos { ((it - start) * 1e-9f * speed).coerceAtMost(duration) }
        update(seconds)
    }
}

@Composable
fun GooeyPopupHostOverlay(
    hostState: GooeyPopupHostState,
    backdrop: Backdrop?,
    animationSpeed: Float = 0.75f,
    modifier: Modifier = Modifier
) {
    val session = hostState.session ?: return
    key(session) {
        val request = session.request
        val speed = animationSpeed.coerceIn(0.4f, 1.5f)
        var page by remember { mutableStateOf(PageChange(emptyList(), emptyList())) }
        val closing = session.closing
        var opened by remember { mutableFloatStateOf(0f) }
        var returned by remember { mutableFloatStateOf(0f) }
        LaunchedEffect(closing) {
            if (closing) {
                runFrames(dismissDuration, speed) { returned = it }
                hostState.finish(session)
            } else {
                runFrames(openDuration, speed) { opened = it }
            }
        }
        LaunchedEffect(page, closing) {
            val slide = page
            if (!closing && slide.fraction < 1f) {
                val duration = (if (slide.to.size > slide.from.size) 0.32f else 0.26f) * (1f - slide.initial)
                runFrames(duration, speed) {
                    slide.fraction = lerp(slide.initial, 1f, FastOutSlowInEasing.transform(it / duration))
                }
            }
        }
        fun back() {
            if (session.closing) return
            if (page.to.isEmpty()) hostState.dismiss()
            else page = page.pop()
        }
        BackHandler { back() }

        var origin by remember { mutableStateOf(Offset.Zero) }
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val insets = WindowInsets.safeDrawing
        val desiredWidth = menuWidth(request)
        BoxWithConstraints(
            modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }
                .semantics {
                    paneTitle = "菜单"
                    dismiss(label = "关闭菜单") {
                        hostState.dismiss()
                        true
                    }
                },
            contentAlignment = AbsoluteAlignment.TopLeft
        ) {
            val margin = with(density) { 16.dp.toPx() }
            val safe = Rect(
                insets.getLeft(density, direction) + margin,
                insets.getTop(density) + margin,
                constraints.maxWidth - insets.getRight(density, direction) - margin,
                constraints.maxHeight - insets.getBottom(density) - margin
            )
            val anchor = request.anchorBoundsInRoot.translate(-origin)
            val card = with(density) { placeCard(request, page, anchor, safe, desiredWidth, direction) }
            val opening = computeOpeningMorphFrame(anchor, card, opened, density.density)
            val frame = if (closing) {
                computeReturnMorphFrame(anchor, card, returned, density.density, opening = opening.takeIf { opened < openDuration })
            } else opening

            val currentFrame by rememberUpdatedState(frame)
            Box(Modifier.fillMaxSize().pointerInput(session) {
                detectTapGestures { point ->
                    val f = currentFrame
                    if (roundedRectDistance(f.platter, f.platterRadius, point) > 0f) hostState.dismiss()
                }
            })
            if (!card.isEmpty) {
                DropletGlass(frame, backdrop, closing, request.anchorCornerRadius)
                if (frame.contentAlpha > 0f) {
                    MenuContent(
                        request, page, frame, card, closing, ::back,
                        onPick = { item ->
                            if (!session.closing && page.fraction == 1f) {
                                if (item.submenuItems.isEmpty()) {
                                    if (item.runImmediately) {
                                        item.onClick?.invoke()
                                        hostState.dismiss()
                                    } else {
                                        hostState.dismiss(afterClosed = item.onClick)
                                    }
                                } else {
                                    page = PageChange(page.to, page.to + item)
                                }
                            }
                        }
                    )
                }
                if (frame.sourceGlyphAlpha > 0f && frame.droplet != null) {
                    TriggerGlyph(request, frame, frame.droplet)
                }
            }
        }
    }
}

private val LabelStyle = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
private val DetailStyle = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)

@Composable
private fun menuWidth(request: GooeyPopupRequest): Float {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(request, density, measurer) {
        with(density) {
            val maxWidth = request.maxWidth.toPx().coerceAtLeast(1f)
            var width = request.minWidth.toPx().coerceIn(1f, maxWidth)
            fun measure(items: List<GooeyMenuItem>) {
                for (item in items) {
                    if (width >= maxWidth) break
                    val leading = if (item.icon != null || item.accentDot != null) 32.dp else 0.dp
                    val trailing = if (item.selected || item.submenuItems.isNotEmpty()) 28.dp else 0.dp
                    val label = measurer.measure(item.label, LabelStyle, maxLines = 1).size.width
                    val subtitle = item.subtitle?.let { measurer.measure(it, DetailStyle, maxLines = 1).size.width } ?: 0
                    width = max(width, (40.dp + leading + trailing).toPx() + max(label, subtitle))
                    measure(item.submenuItems)
                }
            }
            measure(request.items)
            min(width, maxWidth)
        }
    }
}

private fun Density.rowHeight(detail: Boolean): Dp =
    if (detail) maxOf(62.dp, 36.sp.toDp() + 18.dp) else maxOf(48.dp, 20.sp.toDp() + 16.dp)

private fun Density.placeCard(
    request: GooeyPopupRequest,
    page: PageChange,
    anchor: Rect,
    safe: Rect,
    desiredWidth: Float,
    direction: LayoutDirection
): Rect {
    if (safe.isEmpty) return Rect.Zero
    fun height(stack: MenuStack): Float {
        val header = if (stack.isEmpty()) 0 else rowHeight(false).roundToPx()
        return (2 * 8.dp.roundToPx() + header + stack.rows(request).sumOf {
            rowHeight(it.subtitle != null).roundToPx()
        }).toFloat()
    }
    val width = min(safe.width, desiredWidth)
    val rightAligned = (request.alignment == GooeyMenuAlignment.End) == (direction == LayoutDirection.Ltr)
    val left = when {
        request.alignment == GooeyMenuAlignment.Center -> anchor.center.x - width / 2f
        rightAligned -> anchor.right - width
        else -> anchor.left
    }.coerceIn(safe.left, max(safe.left, safe.right - width))
    val gap = 8.dp.toPx()
    val below = safe.bottom - anchor.bottom - gap
    val above = anchor.top - gap - safe.top
    // Keep the anchored edge fixed across page changes. Long menus scroll within this side.
    val down = below >= height(emptyList()) || below >= above
    val available = (if (down) below else above).coerceIn(min(safe.height, 80.dp.toPx()), safe.height)
    val h = lerp(min(available, height(page.from)), min(available, height(page.to)), page.fraction)
    val top = if (down) anchor.bottom + gap else anchor.top - gap - h
    return Rect(Offset(left, top.coerceIn(safe.top, max(safe.top, safe.bottom - h))), Size(width, h))
}

private fun Modifier.centeredAt(center: Offset, size: Size, density: Density) = with(density) {
    absoluteOffset {
        IntOffset((center.x - size.width / 2f).roundToInt(), (center.y - size.height / 2f).roundToInt())
    }.requiredSize(size.width.toDp(), size.height.toDp())
}

private fun Modifier.frosted(blur: Float) = if (blur > 0.1f) blur(blur.dp) else this

@Composable
private fun MenuContent(
    request: GooeyPopupRequest,
    page: PageChange,
    frame: GooeyMorphFrame,
    card: Rect,
    closing: Boolean,
    onBack: () -> Unit,
    onPick: (GooeyMenuItem) -> Unit
) {
    val density = LocalDensity.current
    val platter = frame.platter
    val scale = if (closing) min(platter.width / card.width, platter.height / card.height) else platter.width / card.width
    val clip = remember(platter, frame.platterRadius) { platter.roundedPath(frame.platterRadius) }
    val sign = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1f else -1f
    val direction = if (page.to.size > page.from.size) sign else -sign
    Box(
        Modifier.fillMaxSize().drawWithContent { clipPath(clip) { this@drawWithContent.drawContent() } },
        contentAlignment = AbsoluteAlignment.TopLeft
    ) {
        Box(
            Modifier.centeredAt(platter.center, card.size, density)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = frame.contentAlpha
                    shape = RoundedCornerShape(frame.platterRadius / scale)
                    this.clip = true
                }
                .frosted(frame.contentBlurDp)
        ) {
            if (page.fraction < 1f) {
                key(page.from) {
                    MenuPage(request, page.from, 1f - page.fraction, -direction, false, onBack, onPick)
                }
            }
            key(page.to) {
                MenuPage(request, page.to, page.fraction, direction, !closing && page.fraction == 1f, onBack, onPick)
            }
        }
    }
}

@Composable
private fun MenuPage(
    request: GooeyPopupRequest,
    stack: MenuStack,
    visibility: Float,
    direction: Float,
    enabled: Boolean,
    onBack: () -> Unit,
    onPick: (GooeyMenuItem) -> Unit
) {
    val colors = LocalEarStatsColors.current
    val density = LocalDensity.current
    Column(
        Modifier.fillMaxSize().graphicsLayer {
            translationX = direction * (1f - visibility) * size.width * 0.32f
            alpha = visibility
        }.frosted(4f * (1f - visibility))
            .then(if (enabled) Modifier else Modifier.clearAndSetSemantics {})
            .verticalScroll(rememberScrollState(), enabled = enabled)
            .padding(8.dp)
    ) {
        stack.lastOrNull()?.let { parent ->
            MenuRow(with(density) { rowHeight(false) }, enabled, onBack) {
                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(20.dp), colors.musicAccent)
                Text("返回", color = colors.musicAccent, style = LabelStyle)
                Spacer(Modifier.width(12.dp))
                Text(
                    parent.submenuTitle ?: parent.label, color = colors.textPrimary,
                    style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        stack.rows(request).forEach { item ->
            key(item.id) {
                MenuRow(with(density) { rowHeight(item.subtitle != null) }, enabled, { onPick(item) }) {
                    val tint = if (item.destructive) Color(0xFFFF453A) else colors.textPrimary
                    if (item.icon != null || item.accentDot != null) {
                        Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                            if (item.icon != null) {
                                Icon(item.icon, null, Modifier.fillMaxSize(), tint)
                            } else if (item.accentDot != null) {
                                Spacer(Modifier.fillMaxSize().drawBehind {
                                    val dot = item.accentDot
                                    drawCircle(Brush.radialGradient(listOf(dot.copy(alpha = 0.36f), Color.Transparent)))
                                    drawCircle(dot, 4.dp.toPx())
                                })
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(item.label, color = tint, style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        item.subtitle?.let {
                            Text(it, color = colors.textSecondary, style = DetailStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (item.submenuItems.isNotEmpty() || item.selected) {
                        Spacer(Modifier.width(8.dp))
                        if (item.submenuItems.isNotEmpty()) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(20.dp), colors.textSecondary)
                        } else {
                            Icon(Icons.Rounded.Check, "已选择", Modifier.size(20.dp), colors.musicAccent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuRow(
    height: Dp,
    enabled: Boolean,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit
) {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val color = LocalEarStatsColors.current.textPrimary.copy(alpha = if (pressed) 0.11f else 0f)
    Row(
        Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(16.dp))
            .background(color)
            .clickable(interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )
}

@Composable
private fun TriggerGlyph(request: GooeyPopupRequest, frame: GooeyMorphFrame, drop: Rect) {
    val tint = request.triggerIconTint ?: LocalEarStatsColors.current.textPrimary
    val size = request.anchorBoundsInRoot.size
    Row(
        Modifier.centeredAt(drop.center, size, LocalDensity.current)
            .graphicsLayer {
                scaleX = drop.width / size.width
                scaleY = drop.height / size.height
                alpha = frame.sourceGlyphAlpha
            }
            .frosted(frame.sourceGlyphBlurDp).clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        request.triggerIcon?.let { Icon(it, null, Modifier.size(20.dp), tint) }
        request.triggerLabel?.let {
            Text(it, color = tint, style = LabelStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private class MorphShape(val path: Path) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Generic(path)
}

@Composable
private fun DropletGlass(
    frame: GooeyMorphFrame,
    backdrop: Backdrop?,
    closing: Boolean,
    anchorRadius: Dp
) {
    val density = LocalDensity.current
    val colors = LocalEarStatsColors.current
    val light = colors == EarStatsLightColors
    val shader = backdrop != null && isRuntimeShaderSupported()
    val singleDrop = closing && frame.merged && frame.droplet != null
    val body = if (singleDrop) requireNotNull(frame.droplet) else frame.platter
    val radius = if (singleDrop) {
        val half = body.size.minDimension / 2f
        lerp(half, with(density) { anchorRadius.toPx() }.coerceIn(0f, half), frame.sourceGlyphAlpha)
    } else frame.platterRadius
    val drop = frame.droplet?.takeUnless { frame.merged }
    val path = remember(body, radius, drop, frame.blendPx) {
        if (drop == null) body.roundedPath(radius) else gooPairOutline(body, radius, drop, frame.blendPx)
    }
    val bounds = path.getBounds()
    if (bounds.isEmpty) return
    val origin = Offset(floor(bounds.left), floor(bounds.top))
    val size = Size(ceil(bounds.right) - origin.x, ceil(bounds.bottom) - origin.y)
    val shape = remember(path) { MorphShape(Path().apply { addPath(path, -origin) }) }
    val local = body.translate(-origin)
    val pill = drop?.translate(-origin)
    val tint = if (light) Color(0xFFFDFEFF).copy(alpha = 0.66f) else Color(0xFF22232B).copy(alpha = 0.56f)
    val surface = if (backdrop != null) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(14.dp.toPx())
                // Backdrop records blur into a padded layer. The SDF is local to the unpadded box.
                val inset = padding
                val px = 1.dp.toPx()
                runtimeShaderEffect("GooeyDropletGlass", GOOEY_LIQUID_GLASS_AGSL, "content") {
                    setFloatUniform("platter", local.center.x, local.center.y, local.width / 2f, local.height / 2f)
                    val b = pill ?: Rect.Zero
                    setFloatUniform("droplet", b.center.x, b.center.y, b.width / 2f, b.height / 2f)
                    setFloatUniform("radius", radius)
                    setFloatUniform("blend", frame.blendPx)
                    setFloatUniform("inset", inset)
                    setFloatUniform("px", px)
                    setFloatUniform("light", if (light) 1f else 0f)
                    setColorUniform("tint", tint)
                }
            },
            highlight = null,
            shadow = null,
            innerShadow = null,
            onDrawSurface = {
                if (!shader) drawPath(shape.path, colors.cardSurface.copy(alpha = 0.86f))
            }
        )
    } else Modifier.drawBehind { drawPath(shape.path, colors.cardSurface.copy(alpha = 0.96f)) }

    Box(
        Modifier.absoluteOffset { IntOffset(origin.x.toInt(), origin.y.toInt()) }
            .requiredSize(with(density) { size.width.toDp() }, with(density) { size.height.toDp() })
            .drawWithContent {
                // Concentric translucent strokes work on hardware canvases all the way back to API 26.
                clipPath(shape.path, ClipOp.Difference) {
                    translate(top = 4.dp.toPx()) {
                        for (i in 1..8) {
                            val opacity = (9 - i) * if (light) 0.0045f else 0.009f
                            drawPath(shape.path, Color.Black.copy(alpha = opacity), style = Stroke(i * 4.dp.toPx()))
                        }
                    }
                }
                drawContent()
                if (!shader) {
                    drawPath(
                        shape.path,
                        Brush.linearGradient(
                            listOf(Color.White.copy(0.6f), colors.borderHairline.copy(0.52f), Color.White.copy(0.35f))
                        ),
                        style = Stroke(1.dp.toPx())
                    )
                }
            }
            .then(surface)
    )
}

private const val GOOEY_LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float4 platter;
uniform float4 droplet;
uniform float radius;
uniform float blend;
uniform float inset;
uniform float px;
uniform float light;
layout(color) uniform half4 tint;

float roundedBox(float2 p, float4 box, float r) {
    float2 q = abs(p - box.xy) - box.zw + r;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float field(float2 p) {
    float a = roundedBox(p, platter, radius);
    if (droplet.z <= 0.0) return a;
    float b = roundedBox(p, droplet, min(droplet.z, droplet.w));
    if (blend <= 0.0) return min(a, b);
    float h = clamp(0.5 + 0.5 * (b - a) / blend, 0.0, 1.0);
    return mix(b, a, h) - blend * h * (1.0 - h);
}

half4 main(float2 coord) {
    float2 p = coord - float2(inset);
    float d = max(0.0, -field(p)) / px;
    float2 normal = float2(0.0);
    if (d < 10.0) {
        float2 dx = float2(0.5, 0.0);
        float2 grad = float2(field(p + dx) - field(p - dx),
                             field(p + dx.yx) - field(p - dx.yx));
        normal = grad / max(length(grad), 0.0001);
    }
    float bevel = 1.0 - smoothstep(0.0, 10.0, d);
    float depth = 7.5 * px * bevel * bevel;
    float2 uv = coord - normal * depth;
    float2 split = normal.yx * (0.65 * px * bevel);
    float4 base = content.eval(uv);
    if (bevel > 0.0) {
        base.r = content.eval(uv + split).r;
        base.b = content.eval(uv - split).b;
    }
    float3 glass = mix(base.rgb + tint.rgb * (1.0 - base.a), tint.rgb, tint.a);
    float facing = dot(normal, float2(-0.6, -0.8));
    float fresnel = pow(abs(facing), 3.0);
    float rim = 1.0 - smoothstep(0.2, 1.25, d);
    float spec = (0.12 + fresnel * (facing > 0.0 ? 0.62 : 0.40)) * rim;
    glass *= 1.0 - (0.12 + 0.08 * light) * (1.0 - smoothstep(0.0, 0.55, d));
    glass = mix(glass, float3(1.0), spec + 0.055 * bevel * fresnel);
    return half4(glass, 1.0);
}
"""
