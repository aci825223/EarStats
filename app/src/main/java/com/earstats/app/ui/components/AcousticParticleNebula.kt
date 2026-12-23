package com.earstats.app.ui.components

import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class NebulaMode { ORBITAL_HALO, AMBIENT_MIST }

/**
 * Pure, airy, museum-grade 3D micro-starlight nebula:
 * - Zero giant soap bubbles, zero harsh orbit ellipses, zero bottom oval puddles.
 * - 220 razor-fine pinpoint stars (0.55dp..1.85dp) distributed on a soft 3D spherical cloud
 *   with a gentle breathing center clearing so hero typography stays effortlessly legible.
 * - Finger-coupled 3D spherical rotation & subtle radial breathing wave as you swipe between headphones.
 * - Full-bleed smooth radial aurora wash behind the starlight that morphs chroma seamlessly.
 * - Zero per-frame particle allocations, single frame clock read strictly in draw phase (0 recompositions/sec).
 */
@Composable
fun AcousticParticleNebula(
    accentColor: Color,
    swipeProgress: Float = 0f,
    mode: NebulaMode = NebulaMode.ORBITAL_HALO,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val themeStyle = LocalEarStatsThemeStyle.current
    val isLight = colors.isLight
    val isPaper = themeStyle == AppThemeStyle.PAPER

    val cloud = remember(mode) { buildMicroStarCloud(if (mode == NebulaMode.ORBITAL_HALO) 220 else 64) }
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var origin = 0L
        while (true) {
            withFrameNanos { nanos ->
                if (origin == 0L) origin = nanos
                clock.floatValue = (nanos - origin) * 1e-9f
            }
        }
    }

    val animatedAccent = remember {
        Animatable(accentColor, Color.VectorConverter(ColorSpaces.Srgb))
    }
    LaunchedEffect(accentColor) {
        animatedAccent.animateTo(
            targetValue = accentColor,
            animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing)
        )
    }

    val swipeState = rememberUpdatedState(swipeProgress)
    val density = LocalDensity.current
    val pxPerDp = density.density

    Canvas(modifier = modifier.clipToBounds()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val t = clock.floatValue
        val sw = swipeState.value
        val accent = animatedAccent.value
        val cx = w * 0.5f
        val cy = h * 0.48f
        val cloudR = minOf(w * 0.48f, h * 0.49f)

        // 1. Silky full-bleed atmospheric aurora wash (zero oval edges, fades smoothly to transparent)
        val auroraR = maxOf(w, h) * 0.72f
        val auroraCenter = Offset(cx + sin(t * 0.22f) * w * 0.04f, cy - h * 0.04f)
        val auroraBrush = if (isPaper) {
            Brush.radialGradient(
                0.00f to Color(0xFF8F5410).copy(alpha = 0.07f),
                0.55f to Color(0xFF8F5410).copy(alpha = 0.02f),
                1.00f to Color.Transparent,
                center = auroraCenter,
                radius = auroraR
            )
        } else {
            Brush.radialGradient(
                0.00f to accent.copy(alpha = if (isLight) 0.16f else 0.28f),
                0.42f to accent.copy(alpha = if (isLight) 0.07f else 0.13f),
                0.78f to accent.copy(alpha = if (isLight) 0.02f else 0.03f),
                1.00f to Color.Transparent,
                center = auroraCenter,
                radius = auroraR
            )
        }
        drawCircle(brush = auroraBrush, radius = auroraR, center = auroraCenter)

        // Pre-build ONE smooth unit glow brush for the ~18 brightest pinpoint stars (tiny 3.5dp soft sparkle)
        val sparkleBrush = Brush.radialGradient(
            0.00f to (if (isPaper) Color(0xFF8F5410) else Color.White).copy(alpha = if (isLight) 0.55f else 0.80f),
            0.40f to accent.copy(alpha = if (isLight) 0.22f else 0.34f),
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f
        )

        // Smooth 3D spherical rotation coupled directly to finger swipe + slow celestial drift
        val yaw = sw * 0.85f + t * 0.065f
        val pitch = 0.24f + 0.06f * sin(t * 0.18f)
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosP = cos(pitch)
        val sinP = sin(pitch)

        // Subtle radial breath expansion while swiping between cards
        val swipeFrac = sw - kotlin.math.floor(sw)
        val swipeEnergy = sin(swipeFrac * PI.toFloat()).pow(1.4f) // peaks smoothly mid-swipe (0 at rest)
        val radialPulse = 1f + 0.08f * swipeEnergy + 0.02f * sin(t * 0.7f)

        val pureStarColor = when {
            isPaper -> Color(0xFF3A281E)
            isLight -> lerp(accent, Color(0xFF23171B), 0.35f)
            else -> Color(0xFFF6F9FF)
        }
        val tintedStarColor = when {
            isPaper -> Color(0xFF8F5410)
            isLight -> accent
            else -> lerp(accent, Color.White, 0.42f)
        }

        val count = cloud.count
        for (i in 0 until count) {
            val ox = cloud.x[i] * radialPulse
            val oy = cloud.y[i] * radialPulse
            val oz = cloud.z[i] * radialPulse

            // Rotate in 3D (Y-axis from swipe + drift, gentle X-axis tilt)
            val rx = ox * cosY + oz * sinY
            val rz1 = -ox * sinY + oz * cosY
            val ry = oy * cosP - rz1 * sinP
            val rz = oy * sinP + rz1 * cosP

            // Gentle perspective projection
            val persp = 1.65f / (2.35f - rz)
            val px = cx + rx * cloudR * persp * 1.12f
            val py = cy + ry * cloudR * persp * 0.88f

            if (px < -10f || px > w + 10f || py < -10f || py > h + 10f) continue

            // Depth alpha (front stars crisp & bright, back stars faint cosmic dust)
            val depthNorm = ((rz + 1f) * 0.5f).coerceIn(0f, 1f)
            val twinkle = 0.62f + 0.38f * sin(t * cloud.twinkleSpeed[i] + cloud.phase[i])

            // Soft vignette near outer cloud boundary
            val distFromCenter = sqrt(((px - cx) / (cloudR * 1.18f)).pow(2) + ((py - cy) / (cloudR * 0.94f)).pow(2))
            val edgeFade = exp(-(distFromCenter * distFromCenter * 1.35f))

            // Gentle legibility hush directly behind center typography (keeps numbers ultra-clean!)
            val textClearing = if (mode == NebulaMode.ORBITAL_HALO) {
                val tx = (px - cx) / (w * 0.28f)
                val ty = (py - cy) / (h * 0.14f)
                val d2 = tx * tx + ty * ty
                if (d2 < 1.0f) 0.22f + 0.78f * d2 else 1.0f
            } else 1.0f

            val baseAlpha = (0.14f + 0.72f * depthNorm) * twinkle * edgeFade * textClearing * (if (isLight) 0.72f else 0.95f)
            if (baseAlpha < 0.025f) continue

            val rPx = cloud.radiusDp[i] * pxPerDp * (0.72f + 0.42f * depthNorm)
            val starColor = if (cloud.tintMix[i] > 0.52f) pureStarColor else tintedStarColor

            // Tiny smooth halo ONLY on the top ~10% brightest foreground stars (never big soap bubbles!)
            if (cloud.isBright[i] && depthNorm > 0.55f) {
                val glowR = (rPx * 3.4f).coerceAtLeast(1.5f)
                translate(px, py) {
                    scale(glowR, glowR, pivot = Offset.Zero) {
                        drawCircle(
                            brush = sparkleBrush,
                            radius = 1f,
                            center = Offset.Zero,
                            alpha = (baseAlpha * 0.48f).coerceIn(0f, 1f)
                        )
                    }
                }
            }

            drawCircle(
                color = starColor,
                radius = rPx,
                center = Offset(px, py),
                alpha = baseAlpha.coerceIn(0f, 1f)
            )
        }
    }
}

private class MicroStarCloud(
    val count: Int,
    val x: FloatArray,
    val y: FloatArray,
    val z: FloatArray,
    val radiusDp: FloatArray,
    val phase: FloatArray,
    val twinkleSpeed: FloatArray,
    val tintMix: FloatArray,
    val isBright: BooleanArray
)

private fun buildMicroStarCloud(count: Int): MicroStarCloud {
    val rnd = Random(20261224)
    val x = FloatArray(count)
    val y = FloatArray(count)
    val z = FloatArray(count)
    val radiusDp = FloatArray(count)
    val phase = FloatArray(count)
    val twinkleSpeed = FloatArray(count)
    val tintMix = FloatArray(count)
    val isBright = BooleanArray(count)

    for (i in 0 until count) {
        // Organic spherical star-cloud distribution: denser in a soft halo shell (r ~ 0.48..1.02)
        val u = rnd.nextFloat() * 2f - 1f
        val theta = rnd.nextFloat() * (2f * PI.toFloat())
        val sqrtOneMinusU2 = sqrt((1f - u * u).coerceAtLeast(0f))
        val shellBias = if (rnd.nextFloat() < 0.72f) {
            0.52f + rnd.nextFloat() * 0.50f
        } else {
            0.22f + rnd.nextFloat() * 0.90f
        }
        x[i] = sqrtOneMinusU2 * cos(theta) * shellBias
        y[i] = u * shellBias * 0.86f
        z[i] = sqrtOneMinusU2 * sin(theta) * shellBias

        // Ultra-fine pinpoint star radii: 0.55dp..1.75dp (NEVER huge bubbles!)
        val bright = i % 11 == 0
        isBright[i] = bright
        radiusDp[i] = if (bright) {
            1.30f + rnd.nextFloat() * 0.55f
        } else {
            0.55f + rnd.nextFloat() * rnd.nextFloat() * 0.95f
        }
        phase[i] = rnd.nextFloat() * (2f * PI.toFloat())
        twinkleSpeed[i] = 0.65f + rnd.nextFloat() * 1.45f
        tintMix[i] = rnd.nextFloat()
    }
    return MicroStarCloud(count, x, y, z, radiusDp, phase, twinkleSpeed, tintMix, isBright)
}
