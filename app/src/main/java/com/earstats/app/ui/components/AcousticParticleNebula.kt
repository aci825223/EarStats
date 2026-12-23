package com.earstats.app.ui.components

import androidx.compose.animation.VectorConverter
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.colorspace.ColorSpaces
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.earstats.app.data.AppThemeStyle
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.earstats.app.ui.theme.LocalEarStatsThemeStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/**
 * Rendering personality of [AcousticParticleNebula].
 * - [ORBITAL_HALO]: a slightly tilted 3D elliptical "acoustic ring" of 92 layered stardust particles with
 *   foreground velvet bokeh beads, crisp mid-ground dust, far micro dust, drifting comet tails and two
 *   breathing hairline orbit tracks. Swiping pages glides each depth layer at its own speed and adds a
 *   gentle vortex angular momentum.
 * - [AMBIENT_MIST]: a restrained, slow, sparse floating dust mist for quieter hero headers.
 */
enum class NebulaMode { ORBITAL_HALO, AMBIENT_MIST }

/**
 * Original "Acoustic Particle Nebula" — a 120fps-friendly, zero-recomposition canvas ornament.
 *
 * Performance contract:
 * - All particle parameters live in flat [FloatArray]s built once inside `remember` (deterministic seed).
 * - A single `LaunchedEffect` + `withFrameNanos` writes a [mutableFloatStateOf] clock that is read ONLY inside
 *   the `Canvas` draw lambda, so the composable tree performs 0 recompositions per second.
 * - [swipeProgress] is forwarded via `rememberUpdatedState` and read in draw, so page drags do not recompose.
 * - [accentColor] is interpolated by an [Animatable] whose value is also read only in draw.
 * - The draw phase allocates nothing: no `Brush`, `Path` or `List` is created per frame; velvet bokeh glows are
 *   stacked concentric low-alpha circles and all strokes are cached.
 */
@Composable
fun AcousticParticleNebula(
    accentColor: Color,
    swipeProgress: Float = 0f,
    mode: NebulaMode = NebulaMode.ORBITAL_HALO,
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val style = LocalEarStatsThemeStyle.current
    val palette = remember(style, colors.isLight) { resolveNebulaPalette(style, colors.isLight) }

    // Smooth chromatic glide: accentColor changes are interpolated on the draw clock, never hard-cut.
    val colorConverter = remember { Color.VectorConverter(ColorSpaces.Srgb) }
    val smoothAccent = remember { Animatable(accentColor, colorConverter) }
    LaunchedEffect(accentColor) {
        smoothAccent.animateTo(accentColor, tween(durationMillis = 560, easing = FastOutSlowInEasing))
    }

    // Continuous pager offset travels as State so dragging never recomposes the nebula.
    val swipeState = rememberUpdatedState(swipeProgress)

    // Single frame clock: written once per frame, read strictly inside Canvas draw.
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { frameNanos ->
                clock.floatValue = (frameNanos - startNanos) / 1_000_000_000f
            }
        }
    }

    val haloField = remember { buildHaloField() }
    val mistField = remember { buildMistField() }
    val density = LocalDensity.current
    val strokes = remember(density) {
        NebulaStrokes(
            hair = Stroke(width = with(density) { 0.75.dp.toPx() }, cap = StrokeCap.Round),
            thin = Stroke(width = with(density) { 1.25.dp.toPx() }, cap = StrokeCap.Round)
        )
    }

    // clipToBounds hides parallax wrap-around at the canvas seam (which sits just outside the bounds).
    Canvas(modifier.clipToBounds()) {
        val t = clock.floatValue
        val rawSwipe = swipeState.value
        val sw = if (rawSwipe.isFinite()) rawSwipe else 0f
        val accent = smoothAccent.value
        when (mode) {
            NebulaMode.ORBITAL_HALO -> drawOrbitalHalo(t, sw, accent, palette, haloField, strokes)
            NebulaMode.AMBIENT_MIST -> drawAmbientMist(t, sw, accent, palette, mistField, strokes)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Palette (four-theme adaptive material)
// ---------------------------------------------------------------------------------------------

private enum class NebulaFlavor { DARK, LIGHT, PAPER }

@Immutable
private data class NebulaPalette(
    val flavor: NebulaFlavor,
    val core: Color,
    val warm: Color,
    val cool: Color,
    val ink: Color,
    val gold: Color,
    val alphaScale: Float
)

private fun resolveNebulaPalette(style: AppThemeStyle, isLight: Boolean): NebulaPalette = when {
    // Paper: warm gold-foil dust + archival ink star-chart lines.
    style == AppThemeStyle.PAPER -> NebulaPalette(
        flavor = NebulaFlavor.PAPER,
        core = Color(0xFFD9A24A),
        warm = Color(0xFFB37A28),
        cool = Color(0xFF4A3527),
        ink = Color(0xFF2A1D16),
        gold = Color(0xFF8F5410),
        alphaScale = 0.95f
    )
    // Nocturne: velvet obsidian with warm ember and moon-warm core.
    style == AppThemeStyle.NOCTURNE -> NebulaPalette(
        flavor = NebulaFlavor.DARK,
        core = Color(0xFFFFF5EF),
        warm = Color(0xFFFF9B70),
        cool = Color(0xFFFFD9C7),
        ink = Color(0xFF000000),
        gold = Color(0xFFFF8A5C),
        alphaScale = 1f
    )
    // Classic dark: deep-space moonlight cloud.
    !isLight -> NebulaPalette(
        flavor = NebulaFlavor.DARK,
        core = Color(0xFFF6F7FF),
        warm = Color(0xFFFFE0B2),
        cool = Color(0xFFC9D6FF),
        ink = Color(0xFF000000),
        gold = Color(0xFFF5A623),
        alphaScale = 1f
    )
    // Lumen: low-saturation coral, champagne and porcelain mist.
    style == AppThemeStyle.LUMEN -> NebulaPalette(
        flavor = NebulaFlavor.LIGHT,
        core = Color(0xFFFFFDFB),
        warm = Color(0xFFFFB59F),
        cool = Color(0xFFF2D3BF),
        ink = Color(0xFF23171B),
        gold = Color(0xFFE8590C),
        alphaScale = 0.78f
    )
    // Classic light: champagne + ice mist dust, never muddies the porcelain canvas.
    else -> NebulaPalette(
        flavor = NebulaFlavor.LIGHT,
        core = Color(0xFFFFFFFF),
        warm = Color(0xFFF1D1AC),
        cool = Color(0xFFC4D6EC),
        ink = Color(0xFF0D0D12),
        gold = Color(0xFFD97706),
        alphaScale = 0.78f
    )
}

private class NebulaStrokes(val hair: Stroke, val thin: Stroke)

private const val NEBULA_TAU = 6.2831855f
private const val LAYER_FAR = 0
private const val LAYER_MID = 1
private const val LAYER_BOKEH = 2

// ---------------------------------------------------------------------------------------------
// Pre-baked particle fields (flat FloatArrays, deterministic so every launch shows the same sky)
// ---------------------------------------------------------------------------------------------

private class HaloField(
    val count: Int,
    val bokehCount: Int,
    val midCount: Int,
    val angle: FloatArray,
    val radial: FloatArray,
    val baseDepth: FloatArray,
    val size: FloatArray,
    val phase: FloatArray,
    val twinkleSpeed: FloatArray,
    val drift: FloatArray,
    val mix: FloatArray,
    val comet: BooleanArray
)

/** 92 particles: 14 foreground bokeh beads + 60 mid-ground stardust + 18 far micro dust. */
private const val HALO_COUNT = 92
private const val HALO_BOKEH = 14
private const val HALO_MID = 60

private fun buildHaloField(): HaloField {
    val rnd = Random(20261223)
    val angle = FloatArray(HALO_COUNT)
    val radial = FloatArray(HALO_COUNT)
    val baseDepth = FloatArray(HALO_COUNT)
    val size = FloatArray(HALO_COUNT)
    val phase = FloatArray(HALO_COUNT)
    val twinkleSpeed = FloatArray(HALO_COUNT)
    val drift = FloatArray(HALO_COUNT)
    val mix = FloatArray(HALO_COUNT)
    val comet = BooleanArray(HALO_COUNT)
    for (i in 0 until HALO_COUNT) {
        when {
            i < HALO_BOKEH -> {
                // Foreground soft-focus bokeh beads hugging the outer ring band.
                val f = i / HALO_BOKEH.toFloat()
                angle[i] = (f + rnd.nextFloat() * 0.40f / HALO_BOKEH) * NEBULA_TAU
                radial[i] = 0.86f + rnd.nextFloat() * 0.34f
                baseDepth[i] = 0.42f + rnd.nextFloat() * 0.50f
                size[i] = 0.046f + rnd.nextFloat() * 0.038f
                drift[i] = 0.050f * (0.80f + rnd.nextFloat() * 0.45f)
                twinkleSpeed[i] = 0.35f + rnd.nextFloat() * 0.70f
                phase[i] = rnd.nextFloat() * NEBULA_TAU
                mix[i] = rnd.nextFloat()
                comet[i] = i % 5 == 0
            }
            i < HALO_BOKEH + HALO_MID -> {
                // Mid-ground clear stardust: dense in the ring band, sparse haze inside and outside.
                val j = i - HALO_BOKEH
                val f = j / HALO_MID.toFloat()
                angle[i] = (f + rnd.nextFloat() * 0.80f / HALO_MID) * NEBULA_TAU
                val scatter = rnd.nextFloat()
                radial[i] = when {
                    scatter < 0.66f -> 0.80f + rnd.nextFloat() * 0.26f
                    scatter < 0.86f -> 0.55f + rnd.nextFloat() * 0.25f
                    else -> 1.06f + rnd.nextFloat() * 0.28f
                }
                baseDepth[i] = -0.20f + rnd.nextFloat() * 0.55f
                size[i] = 0.010f + rnd.nextFloat() * rnd.nextFloat() * 0.024f
                drift[i] = 0.062f * (0.85f + rnd.nextFloat() * 0.35f) / (0.75f + radial[i])
                twinkleSpeed[i] = 0.50f + rnd.nextFloat() * 1.15f
                phase[i] = rnd.nextFloat() * NEBULA_TAU
                mix[i] = rnd.nextFloat()
                comet[i] = j % 6 == 0 || j % 17 == 0
            }
            else -> {
                // Far micro dust: deep-background pinpricks scattered across the whole halo.
                val j = i - HALO_BOKEH - HALO_MID
                angle[i] = rnd.nextFloat() * NEBULA_TAU
                radial[i] = 0.42f + rnd.nextFloat() * 1.04f
                baseDepth[i] = -0.92f + rnd.nextFloat() * 0.45f
                size[i] = 0.0055f + rnd.nextFloat() * 0.0065f
                drift[i] = 0.040f * (0.80f + rnd.nextFloat() * 0.40f) / (0.70f + radial[i] * 0.60f)
                twinkleSpeed[i] = 0.40f + rnd.nextFloat() * 1.00f
                phase[i] = rnd.nextFloat() * NEBULA_TAU
                mix[i] = rnd.nextFloat()
                comet[i] = j % 4 == 0
            }
        }
    }
    return HaloField(
        count = HALO_COUNT,
        bokehCount = HALO_BOKEH,
        midCount = HALO_MID,
        angle = angle,
        radial = radial,
        baseDepth = baseDepth,
        size = size,
        phase = phase,
        twinkleSpeed = twinkleSpeed,
        drift = drift,
        mix = mix,
        comet = comet
    )
}

private const val MIST_COUNT = 26

private class MistField(
    val count: Int,
    val x: FloatArray,
    val y: FloatArray,
    val vx: FloatArray,
    val vy: FloatArray,
    val size: FloatArray,
    val phase: FloatArray,
    val twinkleSpeed: FloatArray,
    val depth: FloatArray,
    val mix: FloatArray,
    val bokeh: BooleanArray
)

private fun buildMistField(): MistField {
    val rnd = Random(7321)
    val x = FloatArray(MIST_COUNT)
    val y = FloatArray(MIST_COUNT)
    val vx = FloatArray(MIST_COUNT)
    val vy = FloatArray(MIST_COUNT)
    val size = FloatArray(MIST_COUNT)
    val phase = FloatArray(MIST_COUNT)
    val twinkleSpeed = FloatArray(MIST_COUNT)
    val depth = FloatArray(MIST_COUNT)
    val mix = FloatArray(MIST_COUNT)
    val bokeh = BooleanArray(MIST_COUNT)
    for (i in 0 until MIST_COUNT) {
        x[i] = rnd.nextFloat() * 1.24f
        y[i] = rnd.nextFloat() * 1.24f
        vx[i] = (rnd.nextFloat() - 0.5f) * 0.012f
        vy[i] = -0.004f - rnd.nextFloat() * 0.008f
        depth[i] = -0.75f + rnd.nextFloat() * 1.55f
        bokeh[i] = i % 5 == 0
        size[i] = if (bokeh[i]) 0.030f + rnd.nextFloat() * 0.036f else 0.007f + rnd.nextFloat() * 0.011f
        phase[i] = rnd.nextFloat() * NEBULA_TAU
        twinkleSpeed[i] = 0.25f + rnd.nextFloat() * 0.55f
        mix[i] = rnd.nextFloat()
    }
    return MistField(MIST_COUNT, x, y, vx, vy, size, phase, twinkleSpeed, depth, mix, bokeh)
}

// ---------------------------------------------------------------------------------------------
// ORBITAL_HALO scene
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawOrbitalHalo(
    t: Float,
    sw: Float,
    accent: Color,
    palette: NebulaPalette,
    field: HaloField,
    strokes: NebulaStrokes
) {
    val w = size.width
    val h = size.height
    if (w < 12f || h < 12f) return
    val flavor = palette.flavor
    val rx = minOf(w * 0.345f, h * 0.98f)
    val ryRatio = 0.36f
    val cx = w * 0.5f
    val cy = h * 0.49f

    // Accent is blended per material so light themes stay pastel and paper turns into gold foil.
    val primary = when (flavor) {
        NebulaFlavor.DARK -> accent
        NebulaFlavor.LIGHT -> lerp(accent, Color.White, 0.40f)
        NebulaFlavor.PAPER -> lerp(palette.gold, accent, 0.22f)
    }
    val core = when (flavor) {
        NebulaFlavor.DARK -> palette.core
        NebulaFlavor.LIGHT -> lerp(primary, Color.White, 0.58f)
        NebulaFlavor.PAPER -> palette.core
    }
    val alphaScale = palette.alphaScale
    val breath = 0.5f + 0.5f * sin(t * 0.58f)
    val tiltRad = -0.17f + 0.035f * sin(t * 0.21f)
    val tiltDeg = tiltRad * (180f / PI.toFloat())
    val cosT = cos(tiltRad)
    val sinT = sin(tiltRad)
    // Horizontal wrap band always reaches past the canvas edges, so parallax wrap-around stays invisible.
    val wrapHalf = maxOf(rx * 1.56f, w * 0.52f)
    val wrapPeriod = wrapHalf * 2f

    // 1 · Bottom diffuse nebula pools (accent-tinted, drifting slowly against each other).
    drawNebulaMistPools(t, cx, h, rx, primary, palette, alphaScale)

    // 2 · Soft moonlit heart glow floating behind the ring.
    if (flavor != NebulaFlavor.PAPER) {
        val heart = Offset(cx, cy + rx * 0.02f)
        drawCircle(primary, radius = rx * 0.62f, center = heart, alpha = 0.045f * alphaScale)
        drawCircle(primary, radius = rx * 0.40f, center = heart, alpha = 0.050f * alphaScale)
        drawCircle(core, radius = rx * 0.20f, center = heart, alpha = 0.055f * alphaScale * (0.80f + 0.20f * breath))
    }

    // 3 · Two ultra-fine orbit tracks (or archival ink astrolabe rings on Paper).
    drawOrbitTracks(t, cx, cy, rx, ryRatio, tiltDeg, breath, primary, core, palette, strokes)

    // 4 · Layered stardust, far to near, so near layers naturally overlap far ones.
    drawHaloLayer(t, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod, primary, core, palette, field, strokes, LAYER_FAR)
    drawHaloLayer(t, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod, primary, core, palette, field, strokes, LAYER_MID)
    drawHaloLayer(t, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod, primary, core, palette, field, strokes, LAYER_BOKEH)
}

private fun DrawScope.drawNebulaMistPools(
    t: Float,
    cx: Float,
    h: Float,
    rx: Float,
    primary: Color,
    palette: NebulaPalette,
    alphaScale: Float
) {
    val baseY = h * 0.90f
    when (palette.flavor) {
        NebulaFlavor.PAPER -> {
            // Warm archival stain instead of glowing fog.
            for (k in 0 until 3) {
                val f = 1f - k * 0.26f
                val ww = rx * 2.5f * f
                val hh = rx * 0.56f * f
                drawOval(
                    color = palette.gold,
                    topLeft = Offset(cx - ww * 0.5f + rx * 0.04f * k, baseY - hh * 0.45f),
                    size = Size(ww, hh),
                    alpha = (0.028f + 0.012f * k) * alphaScale
                )
            }
        }
        NebulaFlavor.LIGHT -> {
            // Barely-there champagne & ice mist washes so porcelain canvases never turn muddy.
            val driftA = sin(t * 0.17f) * rx * 0.09f
            drawOval(palette.warm, Offset(cx - rx * 1.30f + driftA, baseY - rx * 0.30f), Size(rx * 2.60f, rx * 0.60f), alpha = 0.060f * alphaScale)
            drawOval(palette.warm, Offset(cx - rx * 0.90f + driftA, baseY - rx * 0.20f), Size(rx * 1.80f, rx * 0.40f), alpha = 0.055f * alphaScale)
            drawOval(palette.cool, Offset(cx - rx * 0.20f - driftA, baseY - rx * 0.24f), Size(rx * 1.90f, rx * 0.46f), alpha = 0.050f * alphaScale)
            drawOval(primary, Offset(cx - rx * 0.78f, baseY - rx * 0.19f), Size(rx * 1.56f, rx * 0.38f), alpha = 0.060f * alphaScale)
        }
        NebulaFlavor.DARK -> {
            val driftA = sin(t * 0.19f) * rx * 0.10f
            val driftB = cos(t * 0.16f + 1.3f) * rx * 0.08f
            val driftC = sin(t * 0.21f + 2.5f) * rx * 0.07f
            // Pool A · accent cloud under the ring.
            drawOval(primary, Offset(cx - rx * 1.45f + driftA, baseY - rx * 0.34f), Size(rx * 2.90f, rx * 0.68f), alpha = 0.050f * alphaScale)
            drawOval(primary, Offset(cx - rx * 1.05f + driftA, baseY - rx * 0.24f), Size(rx * 2.10f, rx * 0.48f), alpha = 0.060f * alphaScale)
            drawOval(primary, Offset(cx - rx * 0.62f + driftA, baseY - rx * 0.14f), Size(rx * 1.24f, rx * 0.28f), alpha = 0.070f * alphaScale)
            // Pool B · warm ember on the left.
            drawOval(palette.warm, Offset(cx - rx * 1.42f + driftB, baseY - rx * 0.30f), Size(rx * 1.76f, rx * 0.44f), alpha = 0.042f * alphaScale)
            drawOval(palette.warm, Offset(cx - rx * 1.06f + driftB, baseY - rx * 0.20f), Size(rx * 1.04f, rx * 0.26f), alpha = 0.050f * alphaScale)
            // Pool C · cool moonlight on the right.
            drawOval(palette.cool, Offset(cx + rx * 0.08f + driftC, baseY - rx * 0.28f), Size(rx * 1.64f, rx * 0.40f), alpha = 0.036f * alphaScale)
            drawOval(palette.cool, Offset(cx + rx * 0.36f + driftC, baseY - rx * 0.19f), Size(rx * 0.96f, rx * 0.24f), alpha = 0.042f * alphaScale)
        }
    }
}

private fun DrawScope.drawOrbitTracks(
    t: Float,
    cx: Float,
    cy: Float,
    rx: Float,
    ryRatio: Float,
    tiltDeg: Float,
    breath: Float,
    primary: Color,
    core: Color,
    palette: NebulaPalette,
    strokes: NebulaStrokes
) {
    val r1 = rx * 0.98f
    val r2 = rx * 1.17f
    val ink = palette.ink
    val gold = lerp(palette.gold, palette.core, 0.45f)
    rotate(tiltDeg, pivot = Offset(cx, cy)) {
        when (palette.flavor) {
            NebulaFlavor.PAPER -> {
                // Ancient star-chart ink ellipses.
                drawOval(ink, Offset(cx - r1, cy - r1 * ryRatio), Size(r1 * 2f, r1 * ryRatio * 2f), alpha = 0.24f, style = strokes.hair)
                drawOval(ink, Offset(cx - r2, cy - r2 * ryRatio), Size(r2 * 2f, r2 * ryRatio * 2f), alpha = 0.13f, style = strokes.hair)
                // Slow astrolabe graduations.
                val tickRot = t * 0.025f
                val majorWidth = strokes.thin.width * 0.72f
                val minorWidth = strokes.hair.width * 0.72f
                for (k in 0 until 24) {
                    val a = k * (NEBULA_TAU / 24f) + tickRot
                    val major = k % 6 == 0
                    val ca = cos(a)
                    val sa = sin(a)
                    val inner = r1 * 0.97f
                    val outer = r1 * (if (major) 1.085f else 1.04f)
                    drawLine(
                        color = ink,
                        start = Offset(cx + ca * inner, cy + sa * inner * ryRatio),
                        end = Offset(cx + ca * outer, cy + sa * outer * ryRatio),
                        strokeWidth = if (major) majorWidth else minorWidth,
                        alpha = if (major) 0.34f else 0.18f,
                        cap = StrokeCap.Round
                    )
                    if (major) {
                        drawCircle(
                            color = gold,
                            radius = strokes.thin.width * 1.10f,
                            center = Offset(cx + ca * outer * 1.05f, cy + sa * outer * ryRatio * 1.05f),
                            alpha = 0.42f + 0.30f * breath
                        )
                    }
                }
                // Calligraphic gold-foil arc sweeping along the outer orbit.
                val start = (t * 6.5f) % 360f
                drawArc(
                    color = gold,
                    startAngle = start,
                    sweepAngle = 54f,
                    useCenter = false,
                    topLeft = Offset(cx - r2, cy - r2 * ryRatio),
                    size = Size(r2 * 2f, r2 * ryRatio * 2f),
                    alpha = 0.16f,
                    style = strokes.thin
                )
                drawArc(
                    color = gold,
                    startAngle = start + 26f,
                    sweepAngle = 18f,
                    useCenter = false,
                    topLeft = Offset(cx - r2, cy - r2 * ryRatio),
                    size = Size(r2 * 2f, r2 * ryRatio * 2f),
                    alpha = 0.55f + 0.20f * breath,
                    style = strokes.hair
                )
            }
            else -> {
                val light = palette.flavor == NebulaFlavor.LIGHT
                val baseA = if (light) 0.86f else 1f
                val box1 = Offset(cx - r1, cy - r1 * ryRatio)
                val size1 = Size(r1 * 2f, r1 * ryRatio * 2f)
                val box2 = Offset(cx - r2, cy - r2 * ryRatio)
                val size2 = Size(r2 * 2f, r2 * ryRatio * 2f)
                // Two breathing hairline ellipses (~8%–12% opacity).
                drawOval(
                    color = primary,
                    topLeft = box1,
                    size = size1,
                    alpha = (0.090f + 0.035f * breath) * baseA,
                    style = strokes.hair
                )
                drawOval(
                    color = primary,
                    topLeft = box2,
                    size = size2,
                    alpha = (0.080f + 0.030f * (1f - breath)) * baseA,
                    style = strokes.hair
                )
                // Travelling light arcs: inner orbit drifts forward, outer orbit drifts in reverse.
                val s1 = (t * 10.5f) % 360f
                drawArc(lerp(primary, core, 0.35f), startAngle = s1, sweepAngle = 56f, useCenter = false, topLeft = box1, size = size1, alpha = 0.15f * baseA, style = strokes.thin)
                drawArc(lerp(primary, core, 0.55f), startAngle = s1 + 24f, sweepAngle = 20f, useCenter = false, topLeft = box1, size = size1, alpha = (0.15f + 0.08f * breath) * baseA, style = strokes.hair)
                val s2 = (150f - t * 7.5f) % 360f
                drawArc(primary, startAngle = s2, sweepAngle = 46f, useCenter = false, topLeft = box2, size = size2, alpha = 0.13f * baseA, style = strokes.thin)
                drawArc(lerp(primary, core, 0.5f), startAngle = s2 + 30f, sweepAngle = 16f, useCenter = false, topLeft = box2, size = size2, alpha = 0.14f * baseA, style = strokes.hair)
            }
        }
    }
}

/**
 * Draws one depth band of the halo field. Each particle orbits a tilted disc in 3D:
 * - `theta` = base angle + personal drift + swirl angular momentum proportional to swipe & depth.
 * - depth `z` mixes the particle's baked depth with its orbital front/back position.
 * - horizontal parallax glides near layers faster than far layers, wrapping around a hidden cylinder
 *   whose seam sits outside the canvas.
 */
private fun DrawScope.drawHaloLayer(
    t: Float,
    sw: Float,
    cx: Float,
    cy: Float,
    rx: Float,
    ryRatio: Float,
    cosT: Float,
    sinT: Float,
    wrapHalf: Float,
    wrapPeriod: Float,
    primary: Color,
    core: Color,
    palette: NebulaPalette,
    field: HaloField,
    strokes: NebulaStrokes,
    layer: Int
) {
    val flavor = palette.flavor
    val light = flavor == NebulaFlavor.LIGHT
    val paper = flavor == NebulaFlavor.PAPER
    val from: Int
    val to: Int
    when (layer) {
        LAYER_FAR -> {
            from = field.bokehCount + field.midCount
            to = field.count
        }
        LAYER_MID -> {
            from = field.bokehCount
            to = field.bokehCount + field.midCount
        }
        else -> {
            from = 0
            to = field.bokehCount
        }
    }
    val globalTw = 0.86f + 0.14f * sin(t * 0.58f)
    val baseAlpha = palette.alphaScale * globalTw
    val cull = rx * 0.3f
    val w = size.width
    val glintWidth = strokes.hair.width * 0.80f

    for (i in from until to) {
        val zBase = field.baseDepth[i]
        val dfBase = (zBase + 1f) * 0.5f
        val rr = field.radial[i] * (1f + 0.035f * sin(t * 0.42f + field.phase[i] * 1.7f))
        // Swipe imparts a vortex: deeper (nearer) layers gain more angular momentum than far dust.
        val swirl = sw * (0.40f + 0.36f * dfBase)
        val theta = field.angle[i] + t * field.drift[i] + swirl
        val ct = cos(theta)
        val st = sin(theta)
        val z = (zBase * 0.58f + st * 0.70f).coerceIn(-1f, 1f)
        val df = (z + 1f) * 0.5f
        val dx = ct * rr * rx
        val dy = st * rr * rx * ryRatio
        var px = cx + dx * cosT - dy * sinT
        val py = cy + dx * sinT + dy * cosT
        // 3D parallax glide: near layers travel faster than far layers as pages swipe.
        px -= sw * (0.11f + 0.50f * df) * rx
        val rel = (px - cx) - wrapPeriod * floor(((px - cx) + wrapHalf) / wrapPeriod)
        px = cx + rel
        if (px < -cull || px > w + cull) continue

        val persp = 0.66f + 0.56f * df
        val depthFade = 0.42f + 0.58f * df
        val tw = 0.60f + 0.40f * sin(t * field.twinkleSpeed[i] + field.phase[i])
        val mix = field.mix[i]
        val comet = field.comet[i]
        val center = Offset(px, py)

        when (layer) {
            LAYER_FAR -> {
                val col = when {
                    paper -> if (mix < 0.42f) primary else if (mix < 0.80f) palette.cool else core
                    light -> if (mix < 0.50f) palette.cool else if (mix < 0.82f) palette.warm else core
                    else -> if (mix < 0.42f) palette.cool else if (mix < 0.78f) core else primary
                }
                val r = field.size[i] * rx * persp * (if (paper) 1.25f else 1f)
                val a = (0.22f + 0.48f * tw) * depthFade * baseAlpha * when {
                    paper -> 1.05f
                    light -> 0.86f
                    else -> 0.95f
                }
                drawCircle(col, radius = r * 2.6f, center = center, alpha = a * 0.14f)
                drawCircle(col, radius = r, center = center, alpha = a)
                if (comet) {
                    drawCometTail(
                        theta, rr, zBase, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod,
                        color = col, baseR = r, alpha = a * 0.42f, steps = 2, spread = 0.026f, outward = 0.010f
                    )
                }
            }
            LAYER_MID -> {
                val col = when {
                    paper -> if (mix < 0.62f) primary else if (mix < 0.86f) palette.cool else core
                    light -> if (mix < 0.40f) primary else if (mix < 0.70f) palette.warm else if (mix < 0.90f) palette.cool else core
                    else -> if (mix < 0.56f) primary else if (mix < 0.80f) palette.cool else if (mix < 0.92f) palette.warm else core
                }
                val r = field.size[i] * rx * persp * (if (paper) 1.10f else 1f)
                val a = (0.50f + 0.50f * tw) * (0.38f + 0.62f * depthFade) * baseAlpha * when {
                    paper -> 1.00f
                    light -> 0.80f
                    else -> 1.00f
                }
                if (paper) {
                    drawCircle(col, radius = r * 2.1f, center = center, alpha = a * 0.12f)
                    drawCircle(col, radius = r, center = center, alpha = a * 0.94f)
                } else {
                    drawCircle(col, radius = r * 3.1f, center = center, alpha = a * 0.11f)
                    drawCircle(col, radius = r * 1.65f, center = center, alpha = a * 0.22f)
                    drawCircle(col, radius = r, center = center, alpha = a)
                }
                // Four-point diamond glint on the brightest sparkles.
                if (mix > 0.90f) {
                    val glint = r * (if (light) 3.4f else 4.2f) * (0.55f + 0.45f * tw)
                    val glintA = a * (if (light) 0.24f else 0.34f)
                    val glintCol = lerp(col, Color.White, 0.50f)
                    drawLine(glintCol, Offset(px - glint, py), Offset(px + glint, py), glintWidth, StrokeCap.Round, alpha = glintA)
                    drawLine(glintCol, Offset(px, py - glint * 0.72f), Offset(px, py + glint * 0.72f), glintWidth, StrokeCap.Round, alpha = glintA)
                }
                if (comet) {
                    drawCometTail(
                        theta, rr, zBase, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod,
                        color = col, baseR = r, alpha = a * 0.44f, steps = 3, spread = 0.030f, outward = 0.012f
                    )
                }
            }
            else -> {
                // Foreground soft-focus bokeh beads built from stacked concentric low-alpha circles.
                val col = when {
                    paper -> primary
                    light -> if (mix < 0.55f) primary else if (mix < 0.82f) palette.warm else palette.cool
                    else -> if (mix < 0.72f) primary else if (mix < 0.90f) palette.cool else palette.warm
                }
                val r = field.size[i] * rx * persp * (if (paper) 0.62f else 1f)
                val a = (0.62f + 0.38f * tw) * (0.45f + 0.55f * df) * baseAlpha
                when {
                    paper -> {
                        drawCircle(col, radius = r * 2.00f, center = center, alpha = a * 0.055f)
                        drawCircle(col, radius = r * 1.25f, center = center, alpha = a * 0.120f)
                        drawCircle(col, radius = r * 0.74f, center = center, alpha = a * 0.300f)
                        drawCircle(lerp(col, core, 0.55f), radius = r * 0.36f, center = center, alpha = a * 0.680f)
                    }
                    light -> {
                        drawCircle(col, radius = r * 2.45f, center = center, alpha = a * 0.034f)
                        drawCircle(col, radius = r * 1.72f, center = center, alpha = a * 0.050f)
                        drawCircle(col, radius = r * 1.18f, center = center, alpha = a * 0.075f)
                        drawCircle(col, radius = r * 0.68f, center = center, alpha = a * 0.135f)
                        drawCircle(lerp(col, core, 0.55f), radius = r * 0.30f, center = center, alpha = a * 0.320f)
                    }
                    else -> {
                        drawCircle(col, radius = r * 2.70f, center = center, alpha = a * 0.042f)
                        drawCircle(col, radius = r * 1.95f, center = center, alpha = a * 0.070f)
                        drawCircle(col, radius = r * 1.36f, center = center, alpha = a * 0.115f)
                        drawCircle(col, radius = r * 0.84f, center = center, alpha = a * 0.230f)
                        drawCircle(lerp(col, core, 0.78f), radius = r * 0.36f, center = center, alpha = a * 0.660f)
                    }
                }
                if (comet) {
                    drawCometTail(
                        theta, rr, zBase, sw, cx, cy, rx, ryRatio, cosT, sinT, wrapHalf, wrapPeriod,
                        color = col, baseR = r, alpha = a * (if (paper) 0.35f else 0.42f), steps = 3, spread = 0.034f, outward = 0.016f
                    )
                }
            }
        }
    }
}

/** Fading ghost beads trailing behind a comet particle, drifting slightly outward from the ring. */
private fun DrawScope.drawCometTail(
    theta: Float,
    rr: Float,
    zBase: Float,
    sw: Float,
    cx: Float,
    cy: Float,
    rx: Float,
    ryRatio: Float,
    cosT: Float,
    sinT: Float,
    wrapHalf: Float,
    wrapPeriod: Float,
    color: Color,
    baseR: Float,
    alpha: Float,
    steps: Int,
    spread: Float,
    outward: Float
) {
    var tailR = rr
    for (k in 1..steps) {
        val tk = theta - k * spread
        tailR += outward
        val ctk = cos(tk)
        val stk = sin(tk)
        val zk = (zBase * 0.58f + stk * 0.70f).coerceIn(-1f, 1f)
        val dfk = (zk + 1f) * 0.5f
        val dxk = ctk * tailR * rx
        val dyk = stk * tailR * rx * ryRatio
        var pxk = cx + dxk * cosT - dyk * sinT
        val pyk = cy + dxk * sinT + dyk * cosT
        pxk -= sw * (0.11f + 0.50f * dfk) * rx
        pxk = cx + (pxk - cx) - wrapPeriod * floor(((pxk - cx) + wrapHalf) / wrapPeriod)
        val f = 1f - k / (steps + 1f)
        drawCircle(
            color = color,
            radius = baseR * (0.66f + 0.56f * dfk) * (0.42f + 0.34f * f),
            center = Offset(pxk, pyk),
            alpha = alpha * f * f
        )
    }
}

// ---------------------------------------------------------------------------------------------
// AMBIENT_MIST scene
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawAmbientMist(
    t: Float,
    sw: Float,
    accent: Color,
    palette: NebulaPalette,
    field: MistField,
    strokes: NebulaStrokes
) {
    val w = size.width
    val h = size.height
    if (w < 12f || h < 12f) return
    val unit = minOf(w, h)
    val flavor = palette.flavor
    val light = flavor == NebulaFlavor.LIGHT
    val paper = flavor == NebulaFlavor.PAPER
    val primary = when (flavor) {
        NebulaFlavor.DARK -> accent
        NebulaFlavor.LIGHT -> lerp(accent, Color.White, 0.42f)
        NebulaFlavor.PAPER -> lerp(palette.gold, accent, 0.22f)
    }
    val core = when (flavor) {
        NebulaFlavor.DARK -> palette.core
        NebulaFlavor.LIGHT -> lerp(primary, Color.White, 0.60f)
        NebulaFlavor.PAPER -> palette.core
    }
    val alphaScale = palette.alphaScale * 0.82f

    // Single restrained haze pool hugging the lower edge.
    val hazeColor = if (paper) palette.gold else primary
    val hazeX = w * 0.5f + sin(t * 0.14f) * w * 0.06f
    val hazeY = h * 0.92f
    val hazeAlpha = when {
        paper -> 0.035f
        light -> 0.055f
        else -> 0.060f
    }
    drawOval(hazeColor, Offset(hazeX - w * 0.55f, hazeY - h * 0.20f), Size(w * 1.10f, h * 0.40f), alpha = hazeAlpha * alphaScale)
    drawOval(hazeColor, Offset(hazeX - w * 0.34f, hazeY - h * 0.12f), Size(w * 0.68f, h * 0.24f), alpha = (hazeAlpha + 0.010f) * alphaScale)

    val glintWidth = strokes.hair.width * 0.80f
    for (i in 0 until field.count) {
        val df = (field.depth[i] + 1f) * 0.5f
        val phase = field.phase[i]
        // Slow upward drift with lazy lateral meander, wrapped through off-canvas margins.
        var nx = field.x[i] + t * field.vx[i] + 0.040f * sin(t * 0.15f + phase) - sw * (0.020f + 0.070f * df)
        nx -= 1.24f * floor(nx / 1.24f)
        var ny = field.y[i] + t * field.vy[i] + 0.032f * cos(t * 0.12f + phase * 1.3f)
        ny -= 1.24f * floor(ny / 1.24f)
        val px = (nx - 0.12f) * w
        val py = (ny - 0.12f) * h
        val tw = 0.56f + 0.44f * sin(t * field.twinkleSpeed[i] + phase)
        val mix = field.mix[i]
        val col = when {
            paper -> if (mix < 0.70f) primary else palette.ink
            light -> if (mix < 0.42f) primary else if (mix < 0.72f) palette.warm else palette.cool
            else -> if (mix < 0.52f) primary else if (mix < 0.82f) palette.cool else palette.warm
        }
        val r = field.size[i] * unit * (0.74f + 0.46f * df)
        val a = (0.42f + 0.46f * tw) * (0.42f + 0.58f * df) * alphaScale
        val center = Offset(px, py)
        if (field.bokeh[i]) {
            drawCircle(col, radius = r * 2.50f, center = center, alpha = a * 0.050f)
            drawCircle(col, radius = r * 1.60f, center = center, alpha = a * 0.080f)
            drawCircle(col, radius = r * 0.95f, center = center, alpha = a * 0.150f)
            drawCircle(lerp(col, core, 0.50f), radius = r * 0.36f, center = center, alpha = a * (if (light) 0.34f else 0.58f))
        } else {
            drawCircle(col, radius = r * 2.40f, center = center, alpha = a * 0.140f)
            drawCircle(col, radius = r, center = center, alpha = a * 0.900f)
            if (mix > 0.86f && !paper) {
                val glint = r * 4.00f * (0.50f + 0.50f * tw)
                val glintCol = lerp(col, Color.White, 0.50f)
                drawLine(glintCol, Offset(px - glint, py), Offset(px + glint, py), glintWidth, StrokeCap.Round, alpha = a * 0.30f)
                drawLine(glintCol, Offset(px, py - glint * 0.70f), Offset(px, py + glint * 0.70f), glintWidth, StrokeCap.Round, alpha = a * 0.30f)
            }
        }
    }
}
