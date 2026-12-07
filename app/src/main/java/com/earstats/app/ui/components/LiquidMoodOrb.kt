package com.earstats.app.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.earstats.app.data.DailyMoodPoint
import com.earstats.app.data.MoodAnalyzer
import com.earstats.app.data.MoodSummary
import com.earstats.app.data.MoodType
import com.earstats.app.ui.theme.EarStatsLightColors
import com.earstats.app.ui.theme.LocalEarStatsColors
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

fun moodAccentColor(mood: MoodType): Color = when (mood) {
    MoodType.UPBEAT -> Color(0xFFE5A93C)
    MoodType.CALM -> Color(0xFF34C77B)
    MoodType.FOCUS -> Color(0xFF4A9EFF)
    MoodType.IDLE -> Color(0xFF8E95A6)
    MoodType.NIGHT_OWL -> Color(0xFF8B93D8)
    MoodType.OVERLOAD -> Color(0xFFE06C65)
}

/** Exact 96-point Kianaria organic blob body silhouette as a Compose Shape. */
private object KianariaBlobShape : Shape {
    private val minX: Float
    private val maxX: Float
    private val minY: Float
    private val maxY: Float

    init {
        val ring = KianariaRings.BLOB_BODY
        var x0 = Float.MAX_VALUE
        var x1 = -Float.MAX_VALUE
        var y0 = Float.MAX_VALUE
        var y1 = -Float.MAX_VALUE
        for (i in ring.indices step 2) {
            val x = ring[i]
            val y = ring[i + 1]
            if (x < x0) x0 = x
            if (x > x1) x1 = x
            if (y < y0) y0 = y
            if (y > y1) y1 = y
        }
        minX = x0; maxX = x1; minY = y0; maxY = y1
    }

    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val ring = KianariaRings.BLOB_BODY
        val sx = size.width / (maxX - minX)
        val sy = size.height / (maxY - minY)
        val path = Path().apply {
            for (i in ring.indices step 2) {
                val px = (ring[i] - minX) * sx
                val py = (ring[i + 1] - minY) * sy
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        return Outline.Generic(path)
    }
}

/** Precomputed 2px-stepped horizontal silhouette table matching Kianaria ball.js `silAt(y)`. */
private object BlobSilhouetteTable {
    private const val STEP = 2f
    val minY: Float
    val maxY: Float
    private val rows: Array<FloatArray>

    init {
        val ring = KianariaRings.BLOB_BODY
        val count = ring.size / 2
        var loY = Float.MAX_VALUE
        var hiY = -Float.MAX_VALUE
        for (i in 0 until count) {
            val y = ring[i * 2 + 1]
            if (y < loY) loY = y
            if (y > hiY) hiY = y
        }
        minY = loY
        maxY = hiY
        val rowCount = ((maxY - minY) / STEP).toInt() + 2
        rows = Array(rowCount) { r ->
            val y = minY + r * STEP
            var lo = Float.MAX_VALUE
            var hi = -Float.MAX_VALUE
            for (e in 0 until count) {
                val next = (e + 1) % count
                val x0 = ring[e * 2]; val y0 = ring[e * 2 + 1]
                val x1 = ring[next * 2]; val y1 = ring[next * 2 + 1]
                if ((y0 <= y && y1 >= y) || (y1 <= y && y0 >= y)) {
                    val t = if (y1 == y0) 0f else (y - y0) / (y1 - y0)
                    val x = x0 + (x1 - x0) * t
                    if (x < lo) lo = x
                    if (x > hi) hi = x
                }
            }
            if (lo > hi) floatArrayOf(KianariaRings.HEAD_C - 4f, KianariaRings.HEAD_C + 4f)
            else floatArrayOf(lo, hi)
        }
    }

    fun silAt(y: Float): FloatArray {
        val idx = ((y.coerceIn(minY, maxY) - minY) / STEP).roundToInt().coerceIn(0, rows.lastIndex)
        return rows[idx]
    }
}

private enum class OrbReaction { NONE, POKED, SHAKEN, DRAGGING }

private data class EyeRingPair(val left: FloatArray, val right: FloatArray)

private data class ConfettiParticle(
    val angle: Float,
    val speed: Float,
    val startDist: Float,
    val radius: Float,
    val isStar: Boolean,
    val isPill: Boolean,
    val color: Color,
    val rotSpeed: Float,
    val startRot: Float,
    val maxLife: Float
)

private data class OrbitRibbonSpec(
    val tilt: Float,
    val roll: Float,
    val radiusScale: Float,
    val phaseOffset: Float,
    val arcSpan: Float,
    val widthDp: Float,
    val hueStart: Float,
    val hueSpan: Float
)

private val ConfettiPalette = listOf(
    Color(0xFFF9705C),
    Color(0xFF5B95F0),
    Color(0xFF3FBE86),
    Color(0xFFF5B13F),
    Color(0xFF9A72EE),
    Color(0xFF35C3BD)
)

private fun ringCentroid(ring: FloatArray): Offset {
    var sx = 0f
    var sy = 0f
    val n = ring.size / 2
    for (i in 0 until n) {
        sx += ring[i * 2]
        sy += ring[i * 2 + 1]
    }
    return Offset(sx / n, sy / n)
}

private fun lerpRing(a: FloatArray, b: FloatArray, t: Float, out: FloatArray) {
    val f = t.coerceIn(0f, 1f)
    for (i in out.indices) {
        out[i] = a[i] + (b[i] - a[i]) * f
    }
}

private fun pickExpressionPool(mood: MoodType, reaction: OrbReaction, poolAlt: Boolean): EyeRingPair = when {
    reaction == OrbReaction.SHAKEN -> EyeRingPair(KianariaRings.DIZZY_L, KianariaRings.DIZZY_R)
    reaction == OrbReaction.POKED -> EyeRingPair(KianariaRings.POKE_L, KianariaRings.POKE_R)
    mood == MoodType.NIGHT_OWL -> EyeRingPair(KianariaRings.SLEEP_L, KianariaRings.SLEEP_R)
    mood == MoodType.OVERLOAD -> EyeRingPair(KianariaRings.STRAIN_L, KianariaRings.STRAIN_R)
    mood == MoodType.CALM -> if (poolAlt) EyeRingPair(KianariaRings.SMILE_B_L, KianariaRings.SMILE_B_R) else EyeRingPair(KianariaRings.SMILE_A_L, KianariaRings.SMILE_A_R)
    mood == MoodType.UPBEAT -> if (poolAlt) EyeRingPair(KianariaRings.WIDE_B_L, KianariaRings.WIDE_B_R) else EyeRingPair(KianariaRings.WIDE_A_L, KianariaRings.WIDE_A_R)
    mood == MoodType.FOCUS -> if (poolAlt) EyeRingPair(KianariaRings.FOCUS_B_L, KianariaRings.FOCUS_B_R) else EyeRingPair(KianariaRings.FOCUS_A_L, KianariaRings.FOCUS_A_R)
    else -> if (poolAlt) EyeRingPair(KianariaRings.IDLE_B_L, KianariaRings.IDLE_B_R) else EyeRingPair(KianariaRings.IDLE_A_L, KianariaRings.IDLE_A_R)
}

@Composable
fun LiquidMoodOrbCard(
    summary: MoodSummary,
    todayWearMs: Long,
    onSelectMood: (MoodType) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = LocalEarStatsColors.current
    val isLight = colors == EarStatsLightColors
    val orbStageBackdrop = rememberLayerBackdrop()
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val pokeSlopPx = with(density) { 14.dp.toPx() }

    val current = summary.current
    val mood = current.mood
    val accent = moodAccentColor(mood)
    val latestMood by rememberUpdatedState(mood)
    val latestWearMs by rememberUpdatedState(todayWearMs)
    val latestTrack by rememberUpdatedState(current.currentTrackLabel)

    var reaction by remember { mutableStateOf(OrbReaction.NONE) }
    var reactionVersion by remember { mutableIntStateOf(0) }
    var customCaption by remember { mutableStateOf<String?>(null) }
    var lastShakeMs by remember { mutableLongStateOf(0L) }
    var poolAlt by remember { mutableStateOf(false) }

    // Rotate gently between Kianaria's pool variants every few seconds (like Kianaria engine.js poolMs)
    LaunchedEffect(mood) {
        while (true) {
            delay(4800L)
            poolAlt = !poolAlt
        }
    }

    // Smooth 48-point contour spring morphing between Kianaria eye expressions
    val targetPair = pickExpressionPool(mood, reaction, poolAlt)
    var fromPair by remember { mutableStateOf(targetPair) }
    var activeTargetPair by remember { mutableStateOf(targetPair) }
    val morphProgress = remember { Animatable(1f) }
    val morphedLeft = remember { FloatArray(96) }
    val morphedRight = remember { FloatArray(96) }

    LaunchedEffect(targetPair) {
        if (targetPair !== activeTargetPair) {
            // Snapshot current morphed state as the new starting contour so mid-flight switches never jump
            lerpRing(fromPair.left, activeTargetPair.left, morphProgress.value, morphedLeft)
            lerpRing(fromPair.right, activeTargetPair.right, morphProgress.value, morphedRight)
            fromPair = EyeRingPair(morphedLeft.copyOf(), morphedRight.copyOf())
            activeTargetPair = targetPair
            morphProgress.snapTo(0f)
            morphProgress.animateTo(1f, spring(dampingRatio = 0.78f, stiffness = 220f))
        }
    }

    // 3D spherical yaw spin, orbital ribbons, eye openness, rubber-band drag, jelly physics
    val spinYaw = remember { Animatable(0f) }
    val ribbonProgress = remember { Animatable(0f) }
    val eyeOpenness = remember { Animatable(1f) }
    val dragOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter, Offset.VisibilityThreshold) }
    val sloshX = remember { Animatable(0f) }
    val squishX = remember { Animatable(1f) }
    val squishY = remember { Animatable(1f) }
    val pressProgress = remember { Animatable(0f, 0.001f) }
    val interactiveHighlight = remember(scope) { InteractiveHighlight(animationScope = scope) }

    // One-shot confetti stars & pills burst
    var confettiParticles by remember { mutableStateOf<List<ConfettiParticle>>(emptyList()) }
    var confettiElapsed by remember { mutableFloatStateOf(0f) }
    var confettiTrigger by remember { mutableIntStateOf(0) }

    LaunchedEffect(confettiTrigger) {
        if (confettiTrigger == 0) return@LaunchedEffect
        confettiParticles = List(20) { i ->
            val baseAngle = (i.toFloat() / 20f) * (2f * PI.toFloat()) + Random.nextFloat() * 0.4f - 0.2f
            val isStar = Random.nextFloat() < 0.24f
            val isPill = !isStar && Random.nextFloat() < 0.62f
            ConfettiParticle(
                angle = baseAngle,
                speed = lerp(56f, 126f, Random.nextFloat()),
                startDist = lerp(42f, 52f, Random.nextFloat()),
                radius = if (isStar) lerp(3.6f, 5.8f, Random.nextFloat()) else lerp(2.8f, 4.8f, Random.nextFloat()),
                isStar = isStar,
                isPill = isPill,
                color = if (isStar) Color(0xFFF4C34E) else ConfettiPalette[Random.nextInt(ConfettiPalette.size)],
                rotSpeed = lerp(-260f, 260f, Random.nextFloat()),
                startRot = Random.nextFloat() * 360f,
                maxLife = lerp(0.55f, 0.90f, Random.nextFloat())
            )
        }
        confettiElapsed = 0f
        var lastNs = withFrameNanos { it }
        while (confettiElapsed < 0.92f) {
            val nowNs = withFrameNanos { it }
            confettiElapsed += ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.05f)
            lastNs = nowNs
        }
        confettiParticles = emptyList()
    }

    // Continuous smooth clocks kept as State<Float> so reads stay strictly in draw / graphicsLayer phases (0 recompositions/sec)
    val infinite = rememberInfiniteTransition(label = "kianaria_exact_clock")
    val breathPhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "breath"
    )
    val glancePhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4800, easing = LinearEasing), RepeatMode.Restart),
        label = "glance"
    )
    val orbitAngleState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart),
        label = "orbit"
    )
    val zzzPhaseState = infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart),
        label = "zzz"
    )

    // Natural blink loop (disabled while sleeping in NIGHT_OWL)
    LaunchedEffect(mood) {
        val baseOpen = when (mood) {
            MoodType.NIGHT_OWL -> 0.14f
            MoodType.OVERLOAD -> 0.80f
            else -> 1f
        }
        eyeOpenness.animateTo(baseOpen, spring(dampingRatio = 0.78f, stiffness = 240f))
        if (mood == MoodType.NIGHT_OWL) return@LaunchedEffect
        var tick = 0
        while (true) {
            delay(if (tick % 3 == 0) 4800L else 3300L)
            eyeOpenness.animateTo(0.06f, tween(70, easing = FastOutSlowInEasing))
            eyeOpenness.animateTo(baseOpen, spring(dampingRatio = 0.65f, stiffness = 420f))
            tick++
        }
    }

    // Celebrate automatically with a subtle spin whenever detected mood changes!
    var prevMood by remember { mutableStateOf(mood) }
    LaunchedEffect(mood) {
        if (mood != prevMood) {
            prevMood = mood
            customCaption = null
            launch {
                spinYaw.snapTo(0f)
                spinYaw.animateTo((2.0 * PI).toFloat(), spring(dampingRatio = 0.78f, stiffness = 145f))
                spinYaw.snapTo(0f)
            }
            launch {
                ribbonProgress.snapTo(0f)
                ribbonProgress.animateTo(1f, tween(760, easing = FastOutSlowInEasing))
                ribbonProgress.snapTo(0f)
            }
        }
    }

    LaunchedEffect(reactionVersion) {
        if (reactionVersion == 0) return@LaunchedEffect
        delay(2000L)
        if (reaction != OrbReaction.DRAGGING) {
            reaction = OrbReaction.NONE
        }
        delay(2600L)
        if (reaction == OrbReaction.NONE) {
            customCaption = null
        }
    }

    LaunchedEffect(current.currentTrackLabel) {
        customCaption = null
    }

    fun launchSpinRibbons(turns: Int = 1) {
        val targetYaw = (2.0 * PI * turns).toFloat()
        scope.launch {
            launch {
                spinYaw.snapTo(0f)
                spinYaw.animateTo(
                    targetValue = targetYaw,
                    animationSpec = spring(dampingRatio = 0.76f, stiffness = if (turns > 1) 115f else 145f)
                )
                spinYaw.snapTo(0f)
            }
            launch {
                ribbonProgress.snapTo(0f)
                ribbonProgress.animateTo(1f, tween(if (turns > 1) 1050 else 780, easing = FastOutSlowInEasing))
                ribbonProgress.snapTo(0f)
            }
        }
    }

    fun triggerPoke() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        reaction = OrbReaction.POKED
        customCaption = MoodAnalyzer.pokeCaption(latestMood, latestWearMs, latestTrack)
        reactionVersion++
        confettiTrigger++
        launchSpinRibbons(turns = 1)
        scope.launch {
            launch {
                squishX.snapTo(1.18f)
                squishX.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 360f))
            }
            launch {
                squishY.snapTo(0.84f)
                squishY.animateTo(1f, spring(dampingRatio = 0.36f, stiffness = 360f))
            }
        }
    }

    fun triggerShake() {
        val now = System.currentTimeMillis()
        if (now - lastShakeMs < 1000L) return
        lastShakeMs = now
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        reaction = OrbReaction.SHAKEN
        customCaption = MoodAnalyzer.shakeCaption(latestMood)
        reactionVersion++
        confettiTrigger++
        launchSpinRibbons(turns = 2)
        scope.launch {
            launch {
                sloshX.snapTo(20f)
                sloshX.animateTo(-14f, spring(dampingRatio = 0.45f, stiffness = 460f))
                sloshX.animateTo(0f, spring(dampingRatio = 0.30f, stiffness = 260f))
            }
            launch {
                squishX.snapTo(1.16f)
                squishX.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 300f))
            }
            launch {
                squishY.snapTo(0.86f)
                squishY.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = 300f))
            }
        }
    }

    // Real hardware accelerometer shake listener
    DisposableEffect(context) {
        val sm = runCatching { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }.getOrNull()
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = if (sm != null && accel != null) {
            object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val x = event.values[0]
                    val y = event.values[1]
                    val z = event.values[2]
                    val mag = sqrt((x * x + y * y + z * z).toDouble()).toFloat()
                    if (abs(mag - SensorManager.GRAVITY_EARTH) > 12.5f) {
                        triggerShake()
                    }
                }
                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }
        } else null
        if (sm != null && accel != null && listener != null) {
            runCatching { sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI) }
        }
        onDispose {
            if (sm != null && listener != null) {
                runCatching { sm.unregisterListener(listener) }
            }
        }
    }

    // Physical rubber-band drag + tap poke + underdamped spring recoil
    val dragGestureModifier = Modifier.pointerInput(pokeSlopPx) {
        var maxPull = 0f
        inspectDragGestures(
            onDragStart = {
                maxPull = 0f
                scope.launch {
                    pressProgress.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = 500f))
                }
            },
            onDragEnd = {
                val wasPoke = maxPull <= pokeSlopPx
                scope.launch {
                    launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
                    launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.38f, stiffness = 260f)) }
                }
                if (wasPoke) {
                    triggerPoke()
                } else {
                    reaction = OrbReaction.NONE
                    reactionVersion++
                }
            },
            onDragCancel = {
                scope.launch {
                    launch { pressProgress.animateTo(0f, spring(dampingRatio = 0.55f, stiffness = 380f)) }
                    launch { dragOffset.animateTo(Offset.Zero, spring(dampingRatio = 0.38f, stiffness = 260f)) }
                }
                reaction = OrbReaction.NONE
            }
        ) { _, dragAmount ->
            scope.launch {
                val next = dragOffset.value + dragAmount
                dragOffset.snapTo(next)
                val dist = hypot(next.x, next.y)
                if (dist > maxPull) maxPull = dist
                if (dist > pokeSlopPx && reaction != OrbReaction.DRAGGING) {
                    reaction = OrbReaction.DRAGGING
                    customCaption = MoodAnalyzer.dragCaption(latestMood)
                }
            }
        }
    }

    // Kianaria hue-drifting 3D orbital ribbons (4-tier swoosh on spin + calm halo on FOCUS)
    val spinRibbons = remember {
        listOf(
            OrbitRibbonSpec(tilt = 0.28f, roll = -0.32f, radiusScale = 1.08f, phaseOffset = 0.0f, arcSpan = 2.7f, widthDp = 4.6f, hueStart = 205f, hueSpan = 65f),
            OrbitRibbonSpec(tilt = 0.24f, roll = -0.26f, radiusScale = 1.19f, phaseOffset = 1.9f, arcSpan = 2.3f, widthDp = 3.8f, hueStart = 42f, hueSpan = 55f),
            OrbitRibbonSpec(tilt = 0.34f, roll = -0.38f, radiusScale = 1.29f, phaseOffset = 3.7f, arcSpan = 2.0f, widthDp = 3.0f, hueStart = 148f, hueSpan = 60f)
        )
    }
    val focusHalo = remember {
        listOf(
            OrbitRibbonSpec(tilt = 0.18f, roll = -0.10f, radiusScale = 1.14f, phaseOffset = 0f, arcSpan = 2.8f, widthDp = 3.2f, hueStart = 205f, hueSpan = 50f)
        )
    }

    // Kianaria warm ceramic ivory pearl tint fused with Kyant0 Liquid Glass optics
    val bodySurfaceTint = when {
        isLight -> Color(0xFFF6F4EE).copy(alpha = 0.80f)
        else -> Color(0xFFECEAE3).copy(alpha = 0.88f)
    }
    val moodTintAlpha = if (isLight) 0.12f else 0.16f
    val eyeInk = Color(0xFF1A1A1D)
    val measurer = rememberTextMeasurer()

    val orbGlassModifier = Modifier.drawBackdrop(
        backdrop = orbStageBackdrop,
        shape = { CircleShape },
        effects = {
            val p = pressProgress.value
            vibrancy()
            blur(lerp(4f.dp.toPx(), 6f.dp.toPx(), p))
            lens(
                refractionHeight = lerp(10f.dp.toPx(), 18f.dp.toPx(), p),
                refractionAmount = lerp(20f.dp.toPx(), 34f.dp.toPx(), p),
                depthEffect = true,
                chromaticAberration = true
            )
        },
        highlight = {
            val p = pressProgress.value
            Highlight.Default.copy(alpha = lerp(0.92f, 1f, p))
        },
        shadow = {
            val p = pressProgress.value
            Shadow(
                radius = lerp(12f.dp.value, 20f.dp.value, p).dp,
                color = Color.Black.copy(alpha = lerp(if (isLight) 0.12f else 0.42f, if (isLight) 0.20f else 0.56f, p))
            )
        },
        innerShadow = {
            val p = pressProgress.value
            InnerShadow(
                radius = lerp(4f.dp.value, 9f.dp.value, p).dp,
                alpha = lerp(0.14f, 0.34f, p)
            )
        },
        layerBlock = {
            val p = pressProgress.value
            val breath = breathPhaseState.value
            val breathScale = 1f + sin(breath) * 0.015f
            val breathBobPx = (sin(breath - 0.6f) * 2.2f).dp.toPx()
            val headTiltDeg = when (mood) {
                MoodType.NIGHT_OWL -> -4f
                MoodType.FOCUS -> 2.5f
                MoodType.UPBEAT -> sin(breath) * 3.2f
                MoodType.OVERLOAD -> sin(breath * 4f) * 2.0f
                else -> 0f
            }
            val baseScale = lerp(1f, 1.10f, p) * breathScale

            val rawOffset = dragOffset.value
            val maxTravel = size.minDimension * 0.30f
            val tx = maxTravel * tanh(0.45f * rawOffset.x / maxTravel) + sloshX.value
            val ty = maxTravel * tanh(0.45f * rawOffset.y / maxTravel) + breathBobPx
            translationX = tx
            translationY = ty
            rotationZ = headTiltDeg + (tx / maxTravel).coerceIn(-1f, 1f) * 9f

            val pullNorm = (hypot(tx, ty) / maxTravel).coerceIn(0f, 1f)
            val angle = atan2(ty, tx)
            val stretch = 0.15f * pullNorm
            val squash = 0.06f * pullNorm
            val cosA = abs(cos(angle))
            val sinA = abs(sin(angle))
            // Kianaria natural 321.4:313.8 (1.024:1) soft organic proportion + rubber-band stretch
            scaleX = baseScale * 1.024f * squishX.value * (1f + stretch * cosA - squash * sinA)
            scaleY = baseScale * squishY.value * (1f + stretch * sinA - squash * cosA)
        },
        onDrawSurface = {
            drawRect(bodySurfaceTint)
            drawRect(accent.copy(alpha = moodTintAlpha))
        }
    )

    MatteCard(modifier.fillMaxWidth()) {
        // Header Row (pure automatic song-driven daily mood — no manual buttons)
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("今日听歌情绪", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (isLight) 0.15f else 0.22f))
                    .border(0.75.dp, accent.copy(alpha = 0.42f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            ) {
                Text(
                    "${mood.label} · 曲目自动识别",
                    color = if (isLight) colors.textPrimary else accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.weight(1f))
            Text("点 · 拽 · 摇", color = colors.textTertiary, fontSize = 11.sp)
        }

        Spacer(Modifier.height(12.dp))

        // Interactive Kianaria Emotion Ball Stage + Song-Driven Speech Bubble
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                Modifier.size(130.dp),
                contentAlignment = Alignment.Center
            ) {
                // Layer 1 (Rear z < 0 + backdrop source): captured by orbStageBackdrop so the liquid glass orb refracts passing ribbons
                Canvas(
                    Modifier
                        .fillMaxSize()
                        .layerBackdrop(orbStageBackdrop)
                ) {
                    val spinP = ribbonProgress.value
                    val showSpinRibbons = spinP > 0.01f && spinP < 0.99f
                    val showFocusHalo = mood == MoodType.FOCUS && !showSpinRibbons
                    val sphereR = 50.dp.toPx()
                    if (showSpinRibbons) {
                        val alpha = sin(spinP * PI.toFloat()).coerceIn(0f, 1f)
                        spinRibbons.forEach { spec ->
                            drawHueOrbitalRibbonHalf(
                                spec = spec,
                                sphereR = sphereR,
                                headAngle = spinYaw.value * 0.94f + spec.phaseOffset,
                                alpha = alpha * 0.90f,
                                drawFront = false
                            )
                        }
                    } else if (showFocusHalo) {
                        focusHalo.forEach { spec ->
                            drawHueOrbitalRibbonHalf(
                                spec = spec,
                                sphereR = sphereR,
                                headAngle = orbitAngleState.value + spec.phaseOffset,
                                alpha = 0.72f,
                                drawFront = false
                            )
                        }
                    }
                }

                // Layer 2 (Sphere): Kyant0 Liquid Glass orb + exact Kianaria 48-pt morphed eyes (draw-phase animated)
                Box(
                    Modifier
                        .size(100.dp)
                        .then(orbGlassModifier)
                        .then(interactiveHighlight.modifier)
                        .then(interactiveHighlight.gestureModifier)
                        .then(dragGestureModifier),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        val mp = morphProgress.value
                        lerpRing(fromPair.left, activeTargetPair.left, mp, morphedLeft)
                        lerpRing(fromPair.right, activeTargetPair.right, mp, morphedRight)

                        val glance = glancePhaseState.value
                        val idleLookX = when {
                            mood == MoodType.NIGHT_OWL -> 0f
                            reaction == OrbReaction.DRAGGING -> 0f
                            else -> {
                                val s = sin(glance)
                                (s * s * s) * 14f
                            }
                        }
                        val idleLookY = if (mood == MoodType.NIGHT_OWL) 6f else sin(glance * 0.7f + 1.1f) * 2.5f
                        val rawDrag = dragOffset.value
                        val lookX = idleLookX + (rawDrag.x / 6.5f).coerceIn(-34f, 34f)
                        val lookY = idleLookY + (rawDrag.y / 8.0f).coerceIn(-22f, 22f)

                        drawKianariaExactEyes(
                            leftRing = morphedLeft,
                            rightRing = morphedRight,
                            yaw = spinYaw.value,
                            lookX = lookX,
                            lookY = lookY,
                            openness = eyeOpenness.value,
                            ink = eyeInk
                        )
                    }
                }

                // Layer 3 (Front z >= 0): 3D orbital ribbons in front + confetti stars + Night Owl Zzz
                Canvas(Modifier.fillMaxSize()) {
                    val spinP = ribbonProgress.value
                    val showSpinRibbons = spinP > 0.01f && spinP < 0.99f
                    val showFocusHalo = mood == MoodType.FOCUS && !showSpinRibbons
                    val sphereR = 50.dp.toPx()
                    if (showSpinRibbons) {
                        val alpha = sin(spinP * PI.toFloat()).coerceIn(0f, 1f)
                        spinRibbons.forEach { spec ->
                            drawHueOrbitalRibbonHalf(
                                spec = spec,
                                sphereR = sphereR,
                                headAngle = spinYaw.value * 0.94f + spec.phaseOffset,
                                alpha = alpha * 0.96f,
                                drawFront = true
                            )
                        }
                    } else if (showFocusHalo) {
                        focusHalo.forEach { spec ->
                            drawHueOrbitalRibbonHalf(
                                spec = spec,
                                sphereR = sphereR,
                                headAngle = orbitAngleState.value + spec.phaseOffset,
                                alpha = 0.88f,
                                drawFront = true
                            )
                        }
                    }

                    // Kianaria confetti burst (stars + pills + dots)
                    if (confettiParticles.isNotEmpty()) {
                        val elapsed = confettiElapsed
                        confettiParticles.forEach { pc ->
                            val u = (elapsed / pc.maxLife).coerceIn(0f, 1f)
                            if (u < 1f) {
                                val dist = pc.startDist.dp.toPx() + pc.speed.dp.toPx() * (1f - (1f - u).pow(2.4f)) * 0.55f
                                val gravityY = 26.dp.toPx() * u * u
                                val px = center.x + cos(pc.angle) * dist
                                val py = center.y + sin(pc.angle) * dist + gravityY
                                val fade = if (u < 0.12f) u / 0.12f else (1f - (u - 0.12f) / 0.88f).pow(1.6f)
                                val rPx = (pc.radius * (1f - 0.35f * u)).coerceAtLeast(1f).dp.toPx()
                                val rot = pc.startRot + pc.rotSpeed * elapsed
                                val cWithAlpha = pc.color.copy(alpha = fade.coerceIn(0f, 1f))
                                if (pc.isStar) {
                                    drawStar(Offset(px, py), rPx * 1.15f, rot, cWithAlpha)
                                } else if (pc.isPill) {
                                    rotate(rot, pivot = Offset(px, py)) {
                                        drawRoundRect(
                                            color = cWithAlpha,
                                            topLeft = Offset(px - rPx * 0.55f, py - rPx * 1.1f),
                                            size = Size(rPx * 1.1f, rPx * 2.2f),
                                            cornerRadius = CornerRadius(rPx * 0.55f, rPx * 0.55f)
                                        )
                                    }
                                } else {
                                    drawCircle(cWithAlpha, radius = rPx * 0.72f, center = Offset(px, py))
                                }
                            }
                        }
                    }

                    // Kianaria sleeping italic zzz drifting up-right in NIGHT_OWL mode
                    if (mood == MoodType.NIGHT_OWL) {
                        val zPhase = zzzPhaseState.value
                        for (zi in 0..2) {
                            val u = (zPhase + zi / 3f) % 1f
                            val fade = if (u < 0.2f) u / 0.2f else (1f - (u - 0.2f) / 0.8f).pow(1.4f)
                            val zx = center.x + sphereR * (0.64f + u * 0.52f)
                            val zy = center.y - sphereR * (0.56f + u * 0.62f)
                            val fontSizeSp = (9f + u * 6f).sp
                            val layout = measurer.measure(
                                text = "z",
                                style = TextStyle(
                                    color = accent.copy(alpha = (fade * 0.88f).coerceIn(0f, 1f)),
                                    fontSize = fontSizeSp,
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic
                                )
                            )
                            drawText(layout, topLeft = Offset(zx - layout.size.width / 2f, zy - layout.size.height / 2f))
                        }
                    }
                }
            }

            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InnerWellCard(Modifier.fillMaxWidth(), cornerRadius = 16.dp) {
                    val activeCaption = customCaption ?: current.caption
                    AnimatedContent(
                        targetState = activeCaption,
                        transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                        label = "mood_caption"
                    ) { text ->
                        Text(
                            text = text,
                            color = colors.textPrimary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = current.reason,
                        color = colors.textSecondary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (current.currentTrackLabel.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "曲目 · ${current.currentTrackLabel}",
                            color = accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Compact 7-day automatic mood sparkline footer
        if (summary.weekPoints.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            WeeklyMoodMiniStrip(summary.weekPoints)
        }
    }
}

/**
 * Renders Kianaria Emotion Ball's exact 48-point morphed left & right eye contours
 * using the verbatim spherical projection & silhouette-clamping math from `ball.js::setEye`.
 */
private fun DrawScope.drawKianariaExactEyes(
    leftRing: FloatArray,
    rightRing: FloatArray,
    yaw: Float,
    lookX: Float,
    lookY: Float,
    openness: Float,
    ink: Color
) {
    val scaleToPx = size.minDimension / (KianariaRings.HEAD_C * 2f)
    val open = openness.coerceIn(0.05f, 1.4f)
    val sy = (open * KianariaRings.FACE_EYE).coerceIn(0.04f, 2.0f)
    val sxBase = KianariaRings.FACE_EYE

    fun drawProjectedEye(ring: FloatArray) {
        val base = ringCentroid(ring)
        val halfH = KianariaRings.EYE_HALF * sy + 2f
        val ey0 = (KianariaRings.HEAD_C + KianariaRings.FACE_Y +
            (base.y - KianariaRings.HEAD_C) * KianariaRings.FACE_SY + lookY)
            .coerceIn(BlobSilhouetteTable.minY + halfH, BlobSilhouetteTable.maxY - halfH)

        val sil = BlobSilhouetteTable.silAt(ey0)
        val cx0 = (sil[0] + sil[1]) / 2f
        val hw = ((sil[1] - sil[0]) / 2f).coerceAtLeast(12f)

        val ox = KianariaRings.FACE_X + (base.x - KianariaRings.HEAD_C) * KianariaRings.FACE_SX + lookX
        val theta = (ox / hw).coerceIn(-1.15f, 1.15f)
        var total = (theta + yaw) % (2f * PI.toFloat())
        if (total > PI.toFloat()) total -= 2f * PI.toFloat()
        if (total < -PI.toFloat()) total += 2f * PI.toFloat()

        val cn = cos(total)
        if (cn <= 0.02f) return // Eye rotated behind 3D sphere

        val ex = cx0 + hw * sin(total) * 0.985f
        val dyN = (ey0 - KianariaRings.HEAD_C) / 130f
        val fy = sqrt((1f - dyN * dyN * 0.22f).coerceAtLeast(0.4f))

        val sx = sxBase * cn
        val syFinal = sy * fy
        val path = Path().apply {
            for (i in ring.indices step 2) {
                val px = (ex + (ring[i] - base.x) * sx) * scaleToPx
                val py = (ey0 + (ring[i + 1] - base.y) * syFinal) * scaleToPx
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }
        drawPath(path, ink)
    }

    drawProjectedEye(leftRing)
    drawProjectedEye(rightRing)
}

/**
 * Draws Kianaria's 3D orbital ribbon split by z >= 0 (front) and z < 0 (rear),
 * with head-wide tapered stroke and smooth HSL hue drift along the arc.
 */
private fun DrawScope.drawHueOrbitalRibbonHalf(
    spec: OrbitRibbonSpec,
    sphereR: Float,
    headAngle: Float,
    alpha: Float,
    drawFront: Boolean
) {
    if (alpha <= 0.01f) return
    val steps = 28
    val rad = sphereR * spec.radiusScale
    val cosRoll = cos(spec.roll)
    val sinRoll = sin(spec.roll)
    val sinTilt = sin(spec.tilt)
    val cosTilt = cos(spec.tilt)
    val maxW = spec.widthDp.dp.toPx()

    var prevPos: Offset? = null
    for (i in 0..steps) {
        val t = i.toFloat() / steps // 0 = tail, 1 = head
        val lam = headAngle - (1f - t) * spec.arcSpan
        val hx = rad * sin(lam)
        val hy = -rad * cos(lam) * sinTilt
        val z = cos(lam) * cosTilt
        val x = center.x + hx * cosRoll - hy * sinRoll
        val y = center.y + hx * sinRoll + hy * cosRoll
        val pos = Offset(x, y)
        val isFront = z >= 0f

        if (isFront == drawFront) {
            prevPos?.let { p ->
                val segW = maxW * (0.20f + 0.80f * t)
                val segAlpha = alpha * (0.22f + 0.78f * t)
                val hue = ((spec.hueStart + spec.hueSpan * t) % 360f + 360f) % 360f
                val segColor = Color.hsl(hue, 0.78f, 0.62f, segAlpha.coerceIn(0f, 1f))
                drawLine(
                    color = segColor,
                    start = p,
                    end = pos,
                    strokeWidth = segW,
                    cap = StrokeCap.Round
                )
            }
            prevPos = pos
        } else {
            prevPos = null
        }
    }
}

private fun DrawScope.drawStar(centerPos: Offset, outerR: Float, rotationDeg: Float, color: Color) {
    val innerR = outerR * 0.42f
    val path = Path().apply {
        for (i in 0 until 10) {
            val a = (-PI / 2.0 + i * PI / 5.0).toFloat()
            val rad = if (i % 2 == 0) outerR else innerR
            val x = cos(a) * rad
            val y = sin(a) * rad
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }
    translate(centerPos.x, centerPos.y) {
        rotate(rotationDeg, pivot = Offset.Zero) {
            drawPath(path, color)
        }
    }
}

@Composable
private fun WeeklyMoodMiniStrip(points: List<DailyMoodPoint>) {
    val colors = LocalEarStatsColors.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.barTrack.copy(alpha = 0.42f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            if (points.isEmpty()) return@Canvas
            val n = points.size
            val padX = 12.dp.toPx()
            val padY = 6.dp.toPx()
            val usableW = (size.width - padX * 2).coerceAtLeast(1f)
            val usableH = (size.height - padY * 2).coerceAtLeast(1f)
            val stepX = if (n > 1) usableW / (n - 1) else 0f

            var prev: Offset? = null
            points.forEachIndexed { i, pt ->
                val x = padX + i * stepX
                val score = pt.score
                if (score != null && pt.mood != null) {
                    val norm = ((score - 1f) / 4f).coerceIn(0f, 1f)
                    val y = padY + usableH * (1f - norm)
                    val pos = Offset(x, y)
                    prev?.let { p ->
                        drawLine(colors.borderHairline, p, pos, strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                    }
                    prev = pos
                    drawCircle(moodAccentColor(pt.mood), radius = 4.dp.toPx(), center = pos)
                } else {
                    prev = null
                    drawCircle(colors.borderHairline, radius = 2.2.dp.toPx(), center = Offset(x, size.height / 2f))
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            points.forEach { pt ->
                Text(
                    pt.shortLabel,
                    color = if (pt.shortLabel == "今天") colors.textPrimary else colors.textTertiary,
                    fontSize = 10.sp,
                    fontWeight = if (pt.shortLabel == "今天") FontWeight.SemiBold else FontWeight.Normal
                )
            }
        }
    }
}
