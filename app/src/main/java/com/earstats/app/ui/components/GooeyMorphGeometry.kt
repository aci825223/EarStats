package com.earstats.app.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

// Geometry in physical pixels, time in seconds. Keep the shader's distance field in sync.
internal fun smoothMin(a: Float, b: Float, blend: Float): Float {
    if (blend <= 0f) return min(a, b)
    val h = (0.5f + 0.5f * (b - a) / blend).coerceIn(0f, 1f)
    return lerp(b, a, h) - blend * h * (1f - h)
}

private val Rect.halfShortSide get() = max(0f, min(width, height) / 2f)

internal fun roundedRectDistance(rect: Rect, radius: Float, point: Offset): Float {
    val r = radius.coerceIn(0f, rect.halfShortSide)
    val delta = point - rect.center
    val x = abs(delta.x) - rect.width / 2f + r
    val y = abs(delta.y) - rect.height / 2f + r
    return hypot(max(x, 0f), max(y, 0f)) + min(max(x, y), 0f) - r
}

internal fun pillDistance(rect: Rect, point: Offset) =
    roundedRectDistance(rect, rect.halfShortSide, point)

internal fun gooPairDepth(a: Rect, radius: Float, b: Rect, blend: Float): Float {
    val corner = Offset(
        if (b.center.x < a.center.x) b.left else b.right,
        if (b.center.y < a.center.y) b.top else b.bottom
    )
    // The rounded-box field increases monotonically in both absolute coordinates.
    return -roundedRectDistance(a, radius, corner) - blend
}

internal fun Rect.roundedPath(radius: Float) = Path().apply {
    if (!this@roundedPath.isEmpty) {
        addRoundRect(RoundRect(this@roundedPath, CornerRadius(radius.coerceIn(0f, halfShortSide))))
    }
}

internal fun gooPairOutline(
    a: Rect,
    radius: Float,
    b: Rect,
    blend: Float,
    coarse: Boolean = false
): Path {
    if (b.isEmpty || gooPairDepth(a, radius, b, blend) >= 0f) return a.roundedPath(radius)
    if (a.isEmpty || gooPairDepth(b, b.halfShortSide, a, blend) >= 0f) return b.roundedPath(b.halfShortSide)
    val outline = a.roundedPath(radius)
    val pill = b.roundedPath(b.halfShortSide)
    if (blend <= 0f || !a.inflate(blend).overlaps(b)) {
        return Path.combine(PathOperation.Union, outline, pill)
    }
    val bridge = Bridge(a, radius, b, blend, coarse).trace()
    if (bridge.isEmpty) return Path.combine(PathOperation.Union, outline, pill)
    outline.addPath(pill)
    return Path.combine(PathOperation.Union, outline, bridge)
}

// Sample only the sectors where the polynomial union can extend past either primitive.
// Ordered adaptive samples avoid building a full radial mesh on every animation frame.
private class Bridge(
    val a: Rect,
    val radius: Float,
    val b: Rect,
    val blend: Float,
    coarse: Boolean
) {
    private val turns = if (coarse) 64 else 128
    private val tolerance = if (coarse) 0.15f else 0.05f
    private val limit = b.size.maxDimension * 0.5f + a.size.maxDimension + blend
    private val center = b.center
    private val samples = ArrayList<Ray>(turns)

    private enum class Region { Interior, Neck, Exterior }
    private class Ray(val point: Offset, val region: Region)

    private fun cast(turn: Int): Ray {
        val angle = turn * (2.0 * PI / turns)
        val direction = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        var inside = 0f
        var distance = 0f
        while (distance < limit) {
            val p = center + direction * distance
            val d = roundedRectDistance(a, radius, p)
            if (d < -blend) return Ray(p, Region.Interior)
            val field = smoothMin(d, pillDistance(b, p), blend)
            if (field >= 0f) {
                repeat(4) {
                    val mid = (inside + distance) * 0.5f
                    val q = center + direction * mid
                    if (smoothMin(roundedRectDistance(a, radius, q), pillDistance(b, q), blend) < 0f) {
                        inside = mid
                    } else {
                        distance = mid
                    }
                }
                break
            }
            inside = distance
            distance += max(0.5f, min(-field, d + blend))
        }
        val end = center + direction * inside
        return Ray(end, if (roundedRectDistance(a, radius, end) < blend) Region.Neck else Region.Exterior)
    }

    private fun sample(turn: Int, span: Int, left: Ray, right: Ray) {
        val same = left.region == right.region
        if (span > 1 && (!same || left.region == Region.Neck)) {
            val half = span / 2
            val mid = cast(turn + half)
            if (!same || mid.region != left.region || offChord(left.point, right.point, mid.point) > tolerance) {
                sample(turn, half, left, mid)
                sample(turn + half, half, mid, right)
                return
            }
        }
        samples.add(left)
    }

    fun trace(): Path {
        val first = cast(0)
        var left = first
        for (turn in 0 until turns step 4) {
            val right = if (turn + 4 == turns) first else cast(turn + 4)
            sample(turn, 4, left, right)
            left = right
        }

        val path = Path()
        val start = samples.indexOfFirst { it.region == Region.Exterior }.coerceAtLeast(0)
        val rim = ArrayList<Offset>()
        fun flush() {
            if (rim.size >= 2) {
                path.moveTo(center.x, center.y)
                val head = rim.first()
                path.lineTo(head.x, head.y)
                path.simplifiedLines(rim, 0, rim.lastIndex, tolerance)
                path.close()
            }
            rim.clear()
        }
        for (i in 0..samples.size) {
            val index = (start + i) % samples.size
            val ray = samples[index]
            if (ray.region == Region.Exterior) {
                flush()
            } else {
                // A chord between two deep samples stays inside the convex platter.
                if (ray.region == Region.Interior && i in 1 until samples.size &&
                    samples[(index + samples.lastIndex) % samples.size].region == Region.Interior &&
                    samples[(index + 1) % samples.size].region == Region.Interior
                ) continue
                rim.add(ray.point)
            }
        }
        flush()
        return path
    }
}

private fun offChord(a: Offset, b: Offset, point: Offset): Float {
    val chord = b - a
    val length = chord.getDistance()
    val delta = point - a
    return if (length == 0f) delta.getDistance()
    else abs(delta.x * chord.y - delta.y * chord.x) / length
}

// Douglas-Peucker, emitting directly to the path in winding order.
private fun Path.simplifiedLines(points: List<Offset>, first: Int, last: Int, tolerance: Float) {
    var split = first
    var error = tolerance
    for (i in first + 1 until last) {
        val d = offChord(points[first], points[last], points[i])
        if (d > error) {
            error = d
            split = i
        }
    }
    if (split == first) {
        lineTo(points[last].x, points[last].y)
    } else {
        simplifiedLines(points, first, split, tolerance)
        simplifiedLines(points, split, last, tolerance)
    }
}

internal fun riseAndFall(time: Float, peak: Float, sharpness: Float): Float {
    if (time <= 0f) return 0f
    val x = time / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

/** Closed-form displacement with zero initial velocity. */
internal class DampedSpringSimulation(
    mass: Float = 1f,
    stiffness: Float,
    private val dampingRatio: Float,
    private val start: Float = 0f,
    private val end: Float = 1f
) {
    init {
        require(mass > 0f && stiffness > 0f && dampingRatio >= 0f)
    }

    private val omega = sqrt(stiffness / mass)
    private val decay = omega * dampingRatio
    private val frequency = omega * sqrt(abs(1f - dampingRatio * dampingRatio))

    fun x(timeSec: Float): Float {
        if (timeSec <= 0f) return start
        val t = timeSec
        val residual = when {
            dampingRatio < 1f -> exp(-decay * t) *
                (cos(frequency * t) + decay / frequency * sin(frequency * t))
            dampingRatio == 1f -> exp(-omega * t) * (1f + omega * t)
            else -> {
                val slow = -decay + frequency
                val fast = -decay - frequency
                (slow * exp(fast * t) - fast * exp(slow * t)) / (slow - fast)
            }
        }
        return end + (start - end) * residual
    }
}

internal const val openDuration = 0.42f
internal const val dismissDuration = 0.48f
private const val cornersDelay = 0.07f
private const val cornersReachPerWidth = 0.48f
private const val dropletBlendDp = 28f
private const val platterInControl = 0.41f
private const val dropletShare = 0.25f
private const val openContentBlurDp = 4f
private const val openBlurBumpDp = 1.9f
private const val dismissContentOut = 0.14f
private const val dismissGlyphIn = 0.44f

private val OpenSpring = DampedSpringSimulation(stiffness = 400f, dampingRatio = 0.754f)
private val CornersSpring = DampedSpringSimulation(stiffness = 324f, dampingRatio = 0.75f, start = 1f, end = 0f)
private val DropletSpring = DampedSpringSimulation(stiffness = 165f, dampingRatio = 0.80f)
private val EaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val EaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val GlyphIn = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

internal data class GooeyMorphFrame(
    val platter: Rect,
    val platterRadius: Float,
    val droplet: Rect?,
    val blendPx: Float,
    val progress: Float,
    val merged: Boolean,
    val contentAlpha: Float,
    val contentBlurDp: Float,
    val sourceGlyphAlpha: Float,
    val sourceGlyphBlurDp: Float
)

private fun Float.unit() = coerceIn(0f, 1f)

private fun centered(center: Offset, width: Float, height: Float): Rect {
    val half = Offset(max(0f, width) / 2f, max(0f, height) / 2f)
    return Rect(center - half, center + half)
}

private fun Rect.dropAt(center: Offset, scale: Float) = centered(center, width * scale, height * scale)

private fun sunkCenter(anchor: Rect, card: Rect, density: Float): Offset {
    val inset = anchor.size.maxDimension * dropletShare / 2f + (dropletBlendDp + 8f) * density
    val inner = card.deflate(inset)
    if (inner.isEmpty) return card.center
    val target = lerp(anchor.center, card.center, dropletShare)
    return Offset(target.x.coerceIn(inner.left, inner.right), target.y.coerceIn(inner.top, inner.bottom))
}

internal fun computeOpeningMorphFrame(
    anchor: Rect,
    cardRect: Rect,
    timeSec: Float,
    density: Float = 1f,
    cardRadius: Float = 24f * density
): GooeyMorphFrame {
    val t = timeSec.coerceIn(0f, openDuration)
    val radius = cardRadius.coerceIn(0f, cardRect.halfShortSide)
    if (t >= openDuration || cardRect.isEmpty || anchor.isEmpty) {
        return GooeyMorphFrame(cardRect, radius, null, 0f, 1f, true, 1f, 0f, 0f, 0f)
    }
    val p = OpenSpring.x(t)
    val settled = p.unit()
    val size = anchor.size.minDimension
    val scale = lerp(platterInControl * size / cardRect.width, 1f, p)
    val height = lerp(cardRect.width, cardRect.height, p)
    val dy = cardRect.center.y - anchor.center.y
    val dip = (min(1f, abs(dy) / (30f * density)) * 23f * density + 0.124f * abs(dy)) *
        riseAndFall(t, 0.098f, 3.3f)
    val platter = centered(
        lerp(anchor.center, cardRect.center, p) + Offset(0f, sign(dy) * dip),
        cardRect.width * scale + (anchor.width - size) * (1f - settled),
        height * scale + (anchor.height - size) * (1f - settled)
    )
    val corners = radius + cardRect.width * cornersReachPerWidth * CornersSpring.x(t - cornersDelay)
    val r = (min(height / 2f, corners) * scale).coerceIn(0f, platter.halfShortSide)
    val drop = anchor.dropAt(
        lerp(anchor.center, sunkCenter(anchor, cardRect, density), p),
        lerp(1f, dropletShare, p)
    )
    val blend = dropletBlendDp * density
    val under = (settled / 0.25f).unit()
    return GooeyMorphFrame(
        platter, r, drop, blend, settled, gooPairDepth(platter, r, drop, blend) >= 0f,
        contentAlpha = settled,
        contentBlurDp = hypot(openContentBlurDp * (1f - settled), openBlurBumpDp * riseAndFall(t, 0.069f, 2.1f)),
        sourceGlyphAlpha = 1f - under,
        sourceGlyphBlurDp = openContentBlurDp * under
    )
}

// A rounded box is a smaller rectangle expanded by a disk. The distance between
// the two core rectangles therefore gives the exact gap even for long pills.
// Smooth-min connects the surfaces only while that gap is below half the blend.
private fun connectedDrop(platter: Rect, radius: Float, drop: Rect, blend: Float): Rect {
    val delta = drop.center - platter.center
    val radii = radius + drop.halfShortSide
    val dx = max(0f, abs(delta.x) - (platter.width + drop.width) / 2f + radii)
    val dy = max(0f, abs(delta.y) - (platter.height + drop.height) / 2f + radii)
    val distance = hypot(dx, dy)
    val reach = radii + 0.44f * blend
    if (distance <= reach) return drop
    val normal = Offset(sign(delta.x) * dx, sign(delta.y) * dy) / distance
    return drop.translate(normal * (reach - distance))
}

internal fun computeReturnMorphFrame(
    anchor: Rect,
    cardRect: Rect,
    timeSec: Float,
    density: Float = 1f,
    cardRadius: Float = 24f * density,
    opening: GooeyMorphFrame? = null
): GooeyMorphFrame {
    val t = timeSec.coerceIn(0f, dismissDuration)
    val from = opening?.platter ?: cardRect
    val fromRadius = opening?.platterRadius ?: cardRadius.coerceIn(0f, from.halfShortSide)
    if (t >= dismissDuration || from.isEmpty || anchor.isEmpty) {
        val circle = anchor.dropAt(anchor.center, platterInControl)
        return GooeyMorphFrame(circle, circle.halfShortSide, anchor, 0f, 1f, true, 0f, 8f, 1f, 0f)
    }
    val seed = lerp(anchor.center, from.center, dropletShare)
    val drop = opening?.droplet ?: anchor.dropAt(
        if (roundedRectDistance(from, fromRadius, seed) > -anchor.halfShortSide * dropletShare) {
            sunkCenter(anchor, from, density)
        } else seed,
        dropletShare
    )
    val ringing = 1f - EaseIn.transform(((t - 0.4f) / (dismissDuration - 0.4f)).unit())
    val p = 1f + (DropletSpring.x(t) - 1f) * ringing
    val dy = from.center.y - anchor.center.y
    val away = sign(dy) * ringing
    val dip = min(0.21f * abs(dy), 22f * density) * riseAndFall(t, 0.072f, 2.4f)
    val lift = min(0.25f * abs(dy), 19f * density) * riseAndFall(t, 0.176f, 4.9f)
    val size = anchor.size.minDimension
    val scale = lerp(1f, platterInControl * size / from.size.maxDimension, p)
    val platter = centered(
        lerp(from.center, anchor.center, p) + Offset(0f, away * dip),
        from.width * scale + (anchor.width - size) * p.unit(),
        lerp(from.height, from.width, p) * scale + (anchor.height - size) * p.unit()
    )
    val r = (lerp(fromRadius, from.width / 2f, p) * scale).coerceIn(0f, platter.halfShortSide)
    val lifted = lerp(drop, anchor, p).translate(Offset(0f, -away * lift))
    val absorbed = EaseInOut.transform(((t / dismissDuration - 0.6f) / 0.3f).unit())
    // Preserve an already visible neck when the opening spring is interrupted.
    val startBlend = if (opening?.merged == false) opening.blendPx else 0f
    val blend = lerp(startBlend, dropletBlendDp * density, (t / 0.05f).unit()) * (1f - absorbed)
    val droplet = connectedDrop(platter, r, lifted, blend)
    val fade = EaseOut.transform((t / dismissContentOut).unit())
    val glyph = GlyphIn.transform((t / dismissGlyphIn).unit())
    return GooeyMorphFrame(
        platter, r, droplet, blend, p.unit(),
        gooPairDepth(droplet, droplet.halfShortSide, platter, blend) >= 0f,
        contentAlpha = (opening?.contentAlpha ?: 1f) * (1f - fade),
        contentBlurDp = lerp(opening?.contentBlurDp ?: 0f, 8f, fade),
        sourceGlyphAlpha = lerp(opening?.sourceGlyphAlpha ?: 0.2f, 1f, glyph),
        sourceGlyphBlurDp = (opening?.sourceGlyphBlurDp ?: 0f) * (1f - glyph)
    )
}
