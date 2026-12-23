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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class NebulaMode { ORBITAL_HALO, AMBIENT_MIST }

/**
 * Full-bleed edge-to-edge 3D micro-starlight galaxy & seamless atmospheric aurora:
 * - ZERO rectangular clip seams: both aurora wash and starlight field smoothly attenuate to alpha=0
 *   well inside the canvas bottom edge and extend continuously right behind the status bar (y = 0).
 * - Expansive 340-star spherical 3D cloud spanning ~95% screen width with delicate anamorphic
 *   4-point diamond glints on the brightest stars and silky finger-coupled 3D spherical parallax.
 * - Zero per-frame particle allocations; single frame clock read strictly in draw phase (0 recompositions/sec).
 */
@Composable
fun AcousticParticleNebula(
    accentColor: Color,
    swipeProgress: Float = 0f,
    mode: NebulaMode = NebulaMode.ORBITAL_HALO,
    showStars: Boolean = true,
    starCenterYFraction: Float = 0.44f,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val themeStyle = LocalEarStatsThemeStyle.current
    val isLight = colors.isLight
    val isPaper = themeStyle == AppThemeStyle.PAPER

    val cloud = remember(mode) { buildMicroStarCloud(if (mode == NebulaMode.ORBITAL_HALO) 340 else 72) }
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
            animationSpec = tween(durationMillis = 460, easing = FastOutSlowInEasing)
        )
    }

    val swipeState = rememberUpdatedState(swipeProgress)
    val density = LocalDensity.current
    val pxPerDp = density.density
    val glintStrokePx = with(density) { 0.75.dp.toPx() }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        val t = clock.floatValue
        val sw = swipeState.value
        val accent = animatedAccent.value
        val cx = w * 0.5f
        val cy = h * starCenterYFraction

        // 1. Full-bleed edge-to-edge vertical atmospheric wash (starts right at y = 0 behind status bar,
        //    fades cleanly to 100% transparent before bottom edge — ZERO horizontal black seam ever!).
        val topWashBrush = if (isPaper) {
            Brush.verticalGradient(
                0.00f to Color(0xFF8F5410).copy(alpha = 0.08f),
                0.42f to Color(0xFF8F5410).copy(alpha = 0.04f),
                0.85f to Color.Transparent,
                startY = 0f,
                endY = h
            )
        } else {
            Brush.verticalGradient(
                0.00f to accent.copy(alpha = if (isLight) 0.17f else 0.28f),
                0.34f to accent.copy(alpha = if (isLight) 0.12f else 0.22f),
                0.68f to accent.copy(alpha = if (isLight) 0.04f else 0.08f),
                0.96f to Color.Transparent,
                startY = 0f,
                endY = h
            )
        }
        drawRect(brush = topWashBrush)

        // Secondary breathing asymmetric aurora bloom drifting softly across the upper sky
        val driftX = sin(t * 0.24f) * w * 0.09f
        val driftY = cos(t * 0.19f) * h * 0.03f
        val bloomCenter = Offset(cx + driftX, cy * 0.88f + driftY)
        val bloomR = (minOf(w * 0.62f, (h - bloomCenter.y).coerceAtLeast(1f))).coerceAtLeast(1f)
        if (!isPaper) {
            val bloomBrush = Brush.radialGradient(
                0.00f to lerp(accent, Color.White, if (isLight) 0.22f else 0.14f).copy(alpha = if (isLight) 0.14f else 0.22f),
                0.48f to accent.copy(alpha = if (isLight) 0.05f else 0.09f),
                1.00f to Color.Transparent,
                center = bloomCenter,
                radius = bloomR
            )
            drawCircle(brush = bloomBrush, radius = bloomR, center = bloomCenter)
        }

        if (!showStars) return@Canvas

        // Pre-build ONE smooth unit-radius sparkle glow brush for the brightest stars
        val sparkleBrush = Brush.radialGradient(
            0.00f to (if (isPaper) Color(0xFF8F5410) else Color.White).copy(alpha = if (isLight) 0.62f else 0.88f),
            0.35f to accent.copy(alpha = if (isLight) 0.26f else 0.42f),
            1.00f to Color.Transparent,
            center = Offset.Zero,
            radius = 1f
        )

        // Expansive galaxy radius filling ~94% of screen width and extending gently up & down
        val cloudRx = w * 0.56f
        val cloudRy = h * 0.42f

        // Smooth 3D spherical rotation coupled directly to finger swipe + slow celestial drift
        val yaw = sw * 1.05f + t * 0.085f
        val pitch = 0.26f + 0.07f * sin(t * 0.21f)
        val cosY = cos(yaw)
        val sinY = sin(yaw)
        val cosP = cos(pitch)
        val sinP = sin(pitch)

        // Elastic outward expansion wave peaking mid-swipe between headphone cards
        val swipeFrac = sw - floor(sw)
        val swipeEnergy = sin(swipeFrac * PI.toFloat()).pow(1.35f)
        val radialPulse = 1f + 0.11f * swipeEnergy + 0.025f * sin(t * 0.72f)

        val pureStarColor = when {
            isPaper -> Color(0xFF3A281E)
            isLight -> lerp(accent, Color(0xFF23171B), 0.30f)
            else -> Color(0xFFF8FAFF)
        }
        val tintedStarColor = when {
            isPaper -> Color(0xFF8F5410)
            isLight -> accent
            else -> lerp(accent, Color.White, 0.36f)
        }
        val glintColor = if (isPaper) Color(0xFF8F5410) else lerp(accent, Color.White, 0.72f)

        val count = cloud.count
        for (i in 0 until count) {
            val ox = cloud.x[i] * radialPulse
            val oy = cloud.y[i] * radialPulse
            val oz = cloud.z[i] * radialPulse

            // 3D spherical rotation + subtle individual vertical float
            val floatY = sin(t * cloud.floatSpeed[i] + cloud.phase[i]) * 0.022f
            val rx = ox * cosY + oz * sinY
            val rz1 = -ox * sinY + oz * cosY
            val ry = (oy + floatY) * cosP - rz1 * sinP
            val rz = (oy + floatY) * sinP + rz1 * cosP

            // Perspective projection
            val persp = 1.62f / (2.32f - rz)
            val px = cx + rx * cloudRx * persp
            val py = cy + ry * cloudRy * persp

            if (px < -12f || px > w + 12f || py < -12f || py > h * 0.96f) continue

            val depthNorm = ((rz + 1f) * 0.5f).coerceIn(0f, 1f)
            val twinkle = 0.55f + 0.45f * sin(t * cloud.twinkleSpeed[i] + cloud.phase[i])

            // Smooth organic radial + bottom falloff (zero hard edge anywhere!)
            val nx = (px - cx) / (w * 0.62f)
            val ny = (py - cy) / (h * 0.48f)
            val radialFalloff = exp(-(nx * nx * 0.95f + ny * ny * 1.15f))
            val bottomFade = ((h * 0.95f - py) / (h * 0.22f)).coerceIn(0f, 1f)

            // Gentle legibility hush strictly behind the central duration text
            val textClearing = if (mode == NebulaMode.ORBITAL_HALO) {
                val tx = (px - cx) / (w * 0.27f)
                val ty = (py - cy) / (h * 0.105f)
                val d2 = tx * tx + ty * ty
                if (d2 < 1.0f) 0.18f + 0.82f * d2 else 1.0f
            } else 1.0f

            val swipeBoost = 1f + 0.22f * swipeEnergy * depthNorm
            val baseAlpha = (0.16f + 0.78f * depthNorm) * twinkle * radialFalloff * bottomFade *
                textClearing * swipeBoost * (if (isLight) 0.78f else 0.98f)
            if (baseAlpha < 0.02f) continue

            val rPx = cloud.radiusDp[i] * pxPerDp * (0.72f + 0.48f * depthNorm)
            val starColor = if (cloud.tintMix[i] > 0.48f) pureStarColor else tintedStarColor

            // Soft feathered halo + delicate 4-point anamorphic diamond glint on top foreground stars
            if (cloud.isBright[i] && depthNorm > 0.45f) {
                val glowR = (rPx * 3.8f).coerceAtLeast(2f)
                translate(px, py) {
                    scale(glowR, glowR, pivot = Offset.Zero) {
                        drawCircle(
                            brush = sparkleBrush,
                            radius = 1f,
                            center = Offset.Zero,
                            alpha = (baseAlpha * 0.56f).coerceIn(0f, 1f)
                        )
                    }
                }
                if (twinkle > 0.72f) {
                    val rayLen = rPx * (3.2f + 2.4f * twinkle)
                    val rayAlpha = (baseAlpha * 0.45f * ((twinkle - 0.72f) / 0.28f)).coerceIn(0f, 1f)
                    drawLine(glintColor, Offset(px - rayLen, py), Offset(px + rayLen, py), glintStrokePx, StrokeCap.Round, alpha = rayAlpha)
                    drawLine(glintColor, Offset(px, py - rayLen * 0.82f), Offset(px, py + rayLen * 0.82f), glintStrokePx, StrokeCap.Round, alpha = rayAlpha)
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
    val floatSpeed: FloatArray,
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
    val floatSpeed = FloatArray(count)
    val tintMix = FloatArray(count)
    val isBright = BooleanArray(count)

    for (i in 0 until count) {
        // Expansive organic 3D galaxy shell: rich starry halo with sweeping outer dust
        val u = rnd.nextFloat() * 2f - 1f
        val theta = rnd.nextFloat() * (2f * PI.toFloat())
        val sqrtOneMinusU2 = sqrt((1f - u * u).coerceAtLeast(0f))
        val shellBias = when {
            rnd.nextFloat() < 0.62f -> 0.56f + rnd.nextFloat() * 0.56f
            rnd.nextFloat() < 0.85f -> 0.28f + rnd.nextFloat() * 0.34f
            else -> 0.92f + rnd.nextFloat() * 0.32f
        }
        x[i] = sqrtOneMinusU2 * cos(theta) * shellBias
        y[i] = u * shellBias * 0.90f
        z[i] = sqrtOneMinusU2 * sin(theta) * shellBias

        val bright = i % 14 == 0
        isBright[i] = bright
        radiusDp[i] = if (bright) {
            1.45f + rnd.nextFloat() * 0.65f
        } else {
            0.55f + rnd.nextFloat() * rnd.nextFloat() * 1.15f
        }
        phase[i] = rnd.nextFloat() * (2f * PI.toFloat())
        twinkleSpeed[i] = 0.70f + rnd.nextFloat() * 1.65f
        floatSpeed[i] = 0.30f + rnd.nextFloat() * 0.55f
        tintMix[i] = rnd.nextFloat()
    }
    return MicroStarCloud(count, x, y, z, radiusDp, phase, twinkleSpeed, floatSpeed, tintMix, isBright)
}
