package com.example.feature.aod

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import com.example.core.safeFinite
import com.example.core.safeUnitProgress
import com.example.data.AodBackgroundTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

private data class StreamParticle(
    val laneFraction: Float,
    val phaseOffset: Float,
    val speedScale: Float,
    val radiusDp: Float,
    val curveAmp: Float,
    val tintMix: Float,
)

private data class LiquidBubble(
    val xFraction: Float,
    val phaseOffset: Float,
    val speedScale: Float,
    val radiusDp: Float,
    val wobbleAmp: Float,
)

/**
 * 7 High-Craft, Meaningful 60fps Charging AOD Background Animations.
 *
 * - Reacts directly to live [batteryLevelPercent], [wattage], [isCharging], and [accentColor].
 * - Pure Jetpack Compose Canvas with remembered particle arrays and reusable [Path] -> 60fps on Snapdragon 685.
 * - [AodBackgroundTheme.PURE_AMOLED_BLACK] draws solid #000000 with ZERO active animation transitions.
 * - Careful dark-canvas luminance preserves crystal-clear legibility for the central Gauge,
 *   2-decimal percentage, Clock, and Music Player.
 */
@Composable
fun AodAnimatedBackground(
    theme: AodBackgroundTheme,
    accentColor: Color,
    modifier: Modifier = Modifier,
    batteryLevelPercent: Float = 74f,
    wattage: Float = 18.5f,
    isCharging: Boolean = true,
    chargingSpeedMultiplier: Float = 1.0f,
    compactMode: Boolean = false,
    powerSavingSlowAnim: Boolean = false,
) {
    if (theme == AodBackgroundTheme.PURE_AMOLED_BLACK) {
        Box(modifier = modifier.background(Color.Black))
        return
    }

    val safeWatts = abs(wattage.safeFinite(0f)).coerceIn(0f, 150f)
    val safeLevel = batteryLevelPercent.safeFinite(74f).coerceIn(0f, 100f)
    val wattSpeedScale = ((0.75f + (safeWatts / 22f)) * chargingSpeedMultiplier.safeFinite(1f))
        .coerceIn(0.65f, 2.6f)

    val baseCycleMs = when (theme) {
        AodBackgroundTheme.PURE_AMOLED_BLACK -> 10_000
        AodBackgroundTheme.POWER_STREAM -> (7_200f / wattSpeedScale).toInt().coerceIn(2_600, 10_000)
        AodBackgroundTheme.LIQUID_CHARGE_LEVEL -> (8_400f / wattSpeedScale.coerceIn(0.8f, 1.8f)).toInt().coerceIn(4_200, 11_000)
        AodBackgroundTheme.ELECTRIC_FLUX_ARCS -> (5_600f / wattSpeedScale.coerceIn(0.8f, 2.0f)).toInt().coerceIn(2_400, 7_800)
        AodBackgroundTheme.CINEMATIC_AURORA_RIBBON -> 14_500
        AodBackgroundTheme.ORBITAL_ENERGY_CORE -> (11_000f / wattSpeedScale.coerceIn(0.85f, 1.8f)).toInt().coerceIn(5_200, 14_000)
        AodBackgroundTheme.SONIC_PULSE_WAVES -> (4_800f / wattSpeedScale.coerceIn(0.85f, 1.9f)).toInt().coerceIn(2_300, 6_800)
    }
    val effectiveCycleMs = if (powerSavingSlowAnim) (baseCycleMs * 2.2f).toInt() else baseCycleMs

    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isResumed = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val phaseState = if (isResumed) {
        val transition = rememberInfiniteTransition(label = "aod_anim_${theme.storageKey}")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = effectiveCycleMs, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "aod_anim_phase",
        )
    } else {
        remember { mutableStateOf(0.25f) }
    }

    val streamParticles = remember(compactMode) { buildStreamParticles(if (compactMode) 16 else 32) }
    val bubbles = remember(compactMode) { buildLiquidBubbles(if (compactMode) 10 else 22) }
    val reusablePath = remember { Path() }
    val intensity = if (powerSavingSlowAnim) 0.72f else 1.0f

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        drawAodAnimationFrame(
            theme = theme,
            accentColor = accentColor,
            phase = phaseState.value.safeUnitProgress(0f),
            batteryLevelPercent = safeLevel,
            wattage = safeWatts,
            isCharging = isCharging,
            intensity = intensity,
            compactMode = compactMode,
            streamParticles = streamParticles,
            bubbles = bubbles,
            reusablePath = reusablePath,
        )
    }
}

/**
 * High-craft static representative thumbnail of any of the 7 [AodBackgroundTheme] animations
 * for the Design Studio picker strip (locked 60fps while scrolling).
 */
@Composable
fun MiniAodBackgroundPreview(
    theme: AodBackgroundTheme,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    if (theme == AodBackgroundTheme.PURE_AMOLED_BLACK) {
        Box(modifier = modifier.background(Color.Black))
        return
    }
    val streamParticles = remember { buildStreamParticles(14) }
    val bubbles = remember { buildLiquidBubbles(10) }
    val reusablePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        drawAodAnimationFrame(
            theme = theme,
            accentColor = accentColor,
            phase = 0.36f,
            batteryLevelPercent = 62f,
            wattage = 35f,
            isCharging = true,
            intensity = 1.18f,
            compactMode = true,
            streamParticles = streamParticles,
            bubbles = bubbles,
            reusablePath = reusablePath,
        )
    }
}

private fun DrawScope.drawAodAnimationFrame(
    theme: AodBackgroundTheme,
    accentColor: Color,
    phase: Float,
    batteryLevelPercent: Float,
    wattage: Float,
    isCharging: Boolean,
    intensity: Float,
    compactMode: Boolean,
    streamParticles: List<StreamParticle>,
    bubbles: List<LiquidBubble>,
    reusablePath: Path,
) {
    if (size.width <= 1f || size.height <= 1f) return
    val secondary = lerp(accentColor, Color(0xFF00E5FF), 0.45f)
    val tertiary = lerp(accentColor, Color(0xFF8B5CF6), 0.52f)

    when (theme) {
        AodBackgroundTheme.PURE_AMOLED_BLACK -> Unit

        AodBackgroundTheme.POWER_STREAM -> drawPowerStreamUsbCFlow(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            wattage = wattage,
            isCharging = isCharging,
            intensity = intensity,
            compactMode = compactMode,
            particles = streamParticles,
            path = reusablePath,
        )

        AodBackgroundTheme.LIQUID_CHARGE_LEVEL -> drawLiquidChargeLevel(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            levelPercent = batteryLevelPercent,
            intensity = intensity,
            compactMode = compactMode,
            bubbles = bubbles,
            path = reusablePath,
        )

        AodBackgroundTheme.ELECTRIC_FLUX_ARCS -> drawElectricFluxArcs(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            wattage = wattage,
            isCharging = isCharging,
            intensity = intensity,
            compactMode = compactMode,
            path = reusablePath,
        )

        AodBackgroundTheme.CINEMATIC_AURORA_RIBBON -> drawCinematicAuroraRibbon(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            tertiary = tertiary,
            intensity = intensity,
            compactMode = compactMode,
            path = reusablePath,
        )

        AodBackgroundTheme.ORBITAL_ENERGY_CORE -> drawOrbitalEnergyCore(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            tertiary = tertiary,
            intensity = intensity,
            compactMode = compactMode,
        )

        AodBackgroundTheme.SONIC_PULSE_WAVES -> drawSonicPulseWaves(
            phase = phase,
            accent = accentColor,
            secondary = secondary,
            tertiary = tertiary,
            intensity = intensity,
            compactMode = compactMode,
        )
    }
}

/**
 * 1. Power Stream (USB-C Flow):
 * Luminous charging port glow at bottom-center launching curved energy filaments and surging
 * luminous particles directly up into the center battery gauge; density & brightness scale with wattage.
 */
private fun DrawScope.drawPowerStreamUsbCFlow(
    phase: Float,
    accent: Color,
    secondary: Color,
    wattage: Float,
    isCharging: Boolean,
    intensity: Float,
    compactMode: Boolean,
    particles: List<StreamParticle>,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val portCenter = Offset(w * 0.5f, h * 0.99f)
    val gaugeCenter = Offset(w * 0.5f, h * 0.49f)
    val wattFactor = if (isCharging) (0.55f + (wattage / 32f)).coerceIn(0.55f, 1.45f) else 0.45f

    // Radiant USB-C bottom port bloom
    val portBloomRadius = (w * 0.62f).coerceAtLeast(16f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                lerp(accent, Color.White, 0.35f).copy(alpha = (0.42f * wattFactor * intensity).coerceIn(0f, 0.65f)),
                accent.copy(alpha = (0.20f * wattFactor * intensity).coerceIn(0f, 0.38f)),
                Color.Transparent,
            ),
            center = portCenter,
            radius = portBloomRadius,
        ),
        radius = portBloomRadius,
        center = portCenter,
    )

    // Crisp glowing USB-C dock indicator bar at bottom center
    val dockW = if (compactMode) w * 0.22f else w * 0.16f
    val dockH = if (compactMode) 2.2.dp.toPx() else 3.5.dp.toPx()
    drawRoundRect(
        color = lerp(accent, Color.White, 0.5f).copy(alpha = (0.72f * intensity).coerceIn(0f, 0.9f)),
        topLeft = Offset((w - dockW) * 0.5f, h - dockH * 1.6f),
        size = Size(dockW, dockH),
        cornerRadius = CornerRadius(dockH, dockH),
    )

    // Converging luminous light filaments flowing from bottom USB-C port into center gauge
    val filamentCount = if (compactMode) 5 else 7
    val baseStroke = if (compactMode) 1.2.dp.toPx() else 1.8.dp.toPx()
    for (i in 0 until filamentCount) {
        val norm = (i.toFloat() / (filamentCount - 1).coerceAtLeast(1)) * 2f - 1f // -1..1
        val spread = norm * w * 0.24f
        val waveShift = sin(phase * TWO_PI * 2f + i * 1.15f) * (w * 0.032f)

        path.reset()
        path.moveTo(w * 0.5f + norm * dockW * 0.42f, h)
        path.cubicTo(
            w * 0.5f + spread + waveShift,
            h * 0.82f,
            w * 0.5f + spread * 0.58f - waveShift,
            h * 0.64f,
            gaugeCenter.x + norm * (w * 0.06f),
            gaugeCenter.y + h * 0.06f,
        )

        val col = if (i % 2 == 0) accent else secondary
        val filamentAlpha = ((0.18f + 0.14f * (1f - abs(norm))) * wattFactor * intensity).coerceIn(0.05f, 0.44f)
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    col.copy(alpha = filamentAlpha),
                    lerp(col, Color.White, 0.25f).copy(alpha = (filamentAlpha * 1.35f).coerceIn(0f, 0.55f)),
                ),
                startY = gaugeCenter.y,
                endY = h,
            ),
            style = Stroke(width = baseStroke * 2.8f, cap = StrokeCap.Round),
        )
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    lerp(col, Color.White, 0.4f).copy(alpha = (filamentAlpha * 1.6f).coerceIn(0f, 0.65f)),
                ),
                startY = gaugeCenter.y,
                endY = h,
            ),
            style = Stroke(width = baseStroke * 0.85f, cap = StrokeCap.Round),
        )
    }

    // Surging luminous energy particles traveling up the funnel into the gauge
    val activeCount = (particles.size * wattFactor.coerceIn(0.55f, 1f)).toInt().coerceIn(6, particles.size)
    for (idx in 0 until activeCount) {
        val p = particles[idx]
        val progress = (phase * p.speedScale + p.phaseOffset) % 1f // 0 = bottom port, 1 = gauge core
        val y = h * (0.99f - progress * 0.51f)
        // Taper horizontal spread as particles converge into the central gauge
        val funnelEnvelope = sin(progress * PI.toFloat()).coerceIn(0f, 1f)
        val laneOffset = (p.laneFraction - 0.5f) * w * 0.44f * funnelEnvelope
        val sway = sin(progress * TWO_PI * 2f + p.phaseOffset * 8f) * w * p.curveAmp
        val x = w * 0.5f + laneOffset + sway

        val fade = sin(progress.coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
        val radPx = (p.radiusDp * density * (0.7f + 0.5f * fade)).coerceAtLeast(1.8f)
        val col = lerp(accent, secondary, p.tintMix)
        val tailLen = h * (0.045f + 0.035f * wattFactor) * fade

        // Luminous trailing streak
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    lerp(col, Color.White, 0.45f).copy(alpha = (0.68f * fade * intensity).coerceIn(0f, 0.85f)),
                    Color.Transparent,
                ),
                startY = y,
                endY = (y + tailLen).coerceAtMost(h),
            ),
            start = Offset(x, y),
            end = Offset(x, (y + tailLen).coerceAtMost(h)),
            strokeWidth = radPx * 1.05f,
            cap = StrokeCap.Round,
        )
        // Bright orb core
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    lerp(col, Color.White, 0.6f).copy(alpha = (0.78f * fade * intensity).coerceIn(0f, 0.92f)),
                    col.copy(alpha = (0.28f * fade * intensity).coerceIn(0f, 0.45f)),
                    Color.Transparent,
                ),
                center = Offset(x, y),
                radius = (radPx * 3.0f).coerceAtLeast(4f),
            ),
            radius = (radPx * 3.0f).coerceAtLeast(4f),
            center = Offset(x, y),
        )
    }

    // Subtle energy reception halo behind center gauge
    val coreRadius = (size.minDimension * 0.34f).coerceAtLeast(16f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.16f * wattFactor * intensity).coerceIn(0f, 0.28f)),
                Color.Transparent,
            ),
            center = gaugeCenter,
            radius = coreRadius,
        ),
        radius = coreRadius,
        center = gaugeCenter,
    )
}

/**
 * 2. Liquid Charge Level:
 * Realistic multi-layered animated liquid rising smoothly to match exact [levelPercent],
 * with dual counter-propagating waves, glowing meniscus highlight, and rising micro-bubbles.
 */
private fun DrawScope.drawLiquidChargeLevel(
    phase: Float,
    accent: Color,
    secondary: Color,
    levelPercent: Float,
    intensity: Float,
    compactMode: Boolean,
    bubbles: List<LiquidBubble>,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val clampedLevel = (levelPercent / 100f).safeUnitProgress(0.62f).coerceIn(0.08f, 0.93f)
    val surfaceY = h * (1f - clampedLevel)
    val waveAmp = (h * if (compactMode) 0.026f else 0.018f).coerceAtLeast(4f)
    val angle = phase * TWO_PI
    val steps = if (compactMode) 28 else 44

    // Back translucent secondary liquid wave layer
    path.reset()
    path.moveTo(0f, h)
    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val x = t * w
        val y = surfaceY - waveAmp * 0.4f +
            sin(t * TWO_PI * 1.4f - angle + 1.2f) * waveAmp * 0.95f +
            cos(t * TWO_PI * 2.4f + angle) * waveAmp * 0.35f
        path.lineTo(x, y.coerceIn(0f, h))
    }
    path.lineTo(w, h)
    path.close()

    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(
                secondary.copy(alpha = (0.28f * intensity).coerceIn(0f, 0.44f)),
                accent.copy(alpha = (0.14f * intensity).coerceIn(0f, 0.28f)),
                Color(0xFF03080D).copy(alpha = 0.72f),
            ),
            startY = (surfaceY - waveAmp * 2f).coerceAtLeast(0f),
            endY = h,
        ),
    )

    // Front rich primary liquid wave layer
    path.reset()
    path.moveTo(0f, h)
    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val x = t * w
        val y = surfaceY +
            sin(t * TWO_PI * 1.8f + angle) * waveAmp +
            cos(t * TWO_PI * 3.0f - angle * 1.5f) * (waveAmp * 0.32f)
        path.lineTo(x, y.coerceIn(0f, h))
    }
    path.lineTo(w, h)
    path.close()

    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(
                accent.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.50f)),
                lerp(accent, secondary, 0.4f).copy(alpha = (0.20f * intensity).coerceIn(0f, 0.34f)),
                accent.copy(alpha = (0.09f * intensity).coerceIn(0f, 0.18f)),
            ),
            startY = (surfaceY - waveAmp).coerceAtLeast(0f),
            endY = h,
        ),
    )

    // Crisp luminous top meniscus wave crest line
    path.reset()
    for (i in 0..steps) {
        val t = i.toFloat() / steps
        val x = t * w
        val y = surfaceY +
            sin(t * TWO_PI * 1.8f + angle) * waveAmp +
            cos(t * TWO_PI * 3.0f - angle * 1.5f) * (waveAmp * 0.32f)
        if (i == 0) path.moveTo(x, y.coerceIn(0f, h)) else path.lineTo(x, y.coerceIn(0f, h))
    }
    val crestStroke = if (compactMode) 1.5.dp.toPx() else 2.2.dp.toPx()
    drawPath(
        path = path,
        color = accent.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.55f)),
        style = Stroke(width = crestStroke * 3.4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = path,
        color = lerp(accent, Color.White, 0.55f).copy(alpha = (0.72f * intensity).coerceIn(0f, 0.90f)),
        style = Stroke(width = crestStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )

    // Subtle rising micro-bubbles strictly inside the liquid column
    val liquidHeight = (h - surfaceY).coerceAtLeast(12f)
    for (b in bubbles) {
        val prog = (phase * b.speedScale + b.phaseOffset) % 1f
        val bx = w * b.xFraction + sin(prog * TWO_PI * 2f + b.phaseOffset * 5f) * (w * b.wobbleAmp)
        val by = h - prog * (liquidHeight - waveAmp * 1.4f).coerceAtLeast(4f)
        if (by <= surfaceY + waveAmp) continue
        val fade = sin(prog * PI.toFloat()).coerceIn(0f, 1f)
        val rad = (b.radiusDp * density).coerceAtLeast(1.4f)
        drawCircle(
            color = lerp(accent, Color.White, 0.55f).copy(alpha = (0.42f * fade * intensity).coerceIn(0f, 0.65f)),
            radius = rad,
            center = Offset(bx, by),
            style = Stroke(width = 1.dp.toPx()),
        )
        drawCircle(
            color = Color.White.copy(alpha = (0.45f * fade * intensity).coerceIn(0f, 0.65f)),
            radius = rad * 0.35f,
            center = Offset(bx - rad * 0.25f, by - rad * 0.25f),
        )
    }
}

/**
 * 3. Electric Flux Arcs:
 * Dynamic glowing plasma/lightning arcs pulsing smoothly around the perimeter and firing
 * forked energy arcs inward toward the central gauge when fast charging.
 */
private fun DrawScope.drawElectricFluxArcs(
    phase: Float,
    accent: Color,
    secondary: Color,
    wattage: Float,
    isCharging: Boolean,
    intensity: Float,
    compactMode: Boolean,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val center = Offset(w * 0.5f, h * 0.50f)
    val fastBoost = if (isCharging) (0.70f + (wattage / 28f)).coerceIn(0.70f, 1.50f) else 0.55f
    val corner = if (compactMode) 18.dp.toPx() else 34.dp.toPx()
    val outerStroke = if (compactMode) 4.dp.toPx() else 10.dp.toPx()
    val crispStroke = if (compactMode) 1.2.dp.toPx() else 2.0.dp.toPx()

    // Pulsing plasma perimeter sweep
    rotate(degrees = phase * 360f, pivot = center) {
        val sweep = Brush.sweepGradient(
            colors = listOf(
                accent.copy(alpha = (0.42f * fastBoost * intensity).coerceIn(0f, 0.68f)),
                Color.Transparent,
                secondary.copy(alpha = (0.34f * fastBoost * intensity).coerceIn(0f, 0.56f)),
                Color.Transparent,
                accent.copy(alpha = (0.42f * fastBoost * intensity).coerceIn(0f, 0.68f)),
            ),
            center = center,
        )
        drawRoundRect(
            brush = sweep,
            topLeft = Offset(outerStroke * 0.4f, outerStroke * 0.4f),
            size = Size((w - outerStroke * 0.8f).coerceAtLeast(2f), (h - outerStroke * 0.8f).coerceAtLeast(2f)),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = outerStroke),
        )
    }

    // Converging plasma lightning arcs from outer edge hubs toward gauge perimeter
    val arcAnchors = listOf(
        Offset(w * 0.04f, h * 0.28f),
        Offset(w * 0.96f, h * 0.32f),
        Offset(w * 0.06f, h * 0.72f),
        Offset(w * 0.94f, h * 0.68f),
        Offset(w * 0.50f, h * 0.96f),
    )
    val targetRingR = size.minDimension * 0.30f
    val segments = if (compactMode) 8 else 13
    val seedTick = (phase * 14f).toInt()

    arcAnchors.forEachIndexed { idx, origin ->
        val localCycle = (phase * 1.5f + idx * 0.23f) % 1f
        val pulse = if (localCycle < 0.46f) {
            sin((localCycle / 0.46f) * PI.toFloat()).coerceIn(0f, 1f)
        } else {
            0.14f
        }
        val dx = center.x - origin.x
        val dy = center.y - origin.y
        val dist = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
        val stopRatio = ((dist - targetRingR) / dist).coerceIn(0.35f, 0.88f)
        val target = Offset(origin.x + dx * stopRatio, origin.y + dy * stopRatio)
        // Normal perpendicular vector for jagged plasma deflection
        val nx = -dy / dist
        val ny = dx / dist

        path.reset()
        for (s in 0..segments) {
            val t = s.toFloat() / segments
            val env = sin(t * PI.toFloat())
            val jitter = if (s == 0 || s == segments) {
                0f
            } else {
                val n = sin(s * 17.3f + idx * 9.7f + seedTick * 5.3f)
                n * (size.minDimension * 0.055f) * env
            }
            val px = origin.x + (target.x - origin.x) * t + nx * jitter
            val py = origin.y + (target.y - origin.y) * t + ny * jitter
            if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }

        val col = if (idx % 2 == 0) accent else secondary
        val alpha = (0.58f * pulse * fastBoost * intensity).coerceIn(0.06f, 0.85f)
        drawPath(
            path = path,
            color = col.copy(alpha = (alpha * 0.32f).coerceIn(0f, 0.45f)),
            style = Stroke(width = crispStroke * 4.2f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = lerp(col, Color.White, 0.52f).copy(alpha = alpha),
            style = Stroke(width = crispStroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        // Endpoint spark node
        drawCircle(
            color = lerp(col, Color.White, 0.65f).copy(alpha = (alpha * 0.9f).coerceIn(0f, 0.9f)),
            radius = crispStroke * 1.6f,
            center = target,
        )
    }
}

/**
 * 4. Cinematic Aurora Ribbon:
 * Multi-layered flowing silky aurora curtains with rich vertical gradient sweeps and luminous
 * silk crest highlights across pure AMOLED black.
 */
private fun DrawScope.drawCinematicAuroraRibbon(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    compactMode: Boolean,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val angle = phase * TWO_PI
    val steps = if (compactMode) 26 else 42

    // Ambient zenith northern lights wash
    val zenithCenter = Offset(w * (0.5f + 0.18f * cos(angle)), h * 0.24f)
    val zenithRadius = (size.maxDimension * 0.68f).coerceAtLeast(16f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.36f)),
                tertiary.copy(alpha = (0.11f * intensity).coerceIn(0f, 0.22f)),
                Color.Transparent,
            ),
            center = zenithCenter,
            radius = zenithRadius,
        ),
        radius = zenithRadius,
        center = zenithCenter,
    )

    val ribbonColors = listOf(accent, secondary, tertiary, lerp(accent, Color(0xFF10B981), 0.45f))
    val baseYs = listOf(0.20f, 0.34f, 0.56f, 0.72f)
    val strokePx = if (compactMode) 1.0.dp.toPx() else 1.6.dp.toPx()

    for (r in 0..3) {
        val baseY = h * baseYs[r]
        val amp = h * (0.048f + r * 0.010f)
        val curtainHeight = h * (0.12f - r * 0.012f)
        val freq = 1.35f + r * 0.38f
        val dir = if (r % 2 == 0) 1f else -1f

        path.reset()
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = baseY +
                sin(t * TWO_PI * freq + angle * dir + r * 1.5f) * amp +
                cos(t * TWO_PI * 0.65f - angle * 0.8f + r) * (amp * 0.4f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        // Highlight silky upper fold line before closing the curtain fill
        val c = ribbonColors[r]
        drawPath(
            path = path,
            color = lerp(c, Color.White, 0.35f).copy(alpha = (0.34f * intensity).coerceIn(0f, 0.52f)),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        for (i in steps downTo 0) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = baseY + curtainHeight +
                sin(t * TWO_PI * freq + angle * dir + r * 1.5f + 0.55f) * (amp * 0.75f)
            path.lineTo(x, y)
        }
        path.close()

        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    c.copy(alpha = (0.28f * intensity).coerceIn(0f, 0.44f)),
                    c.copy(alpha = (0.11f * intensity).coerceIn(0f, 0.22f)),
                    Color.Transparent,
                ),
                startY = (baseY - amp).coerceAtLeast(0f),
                endY = (baseY + curtainHeight + amp).coerceAtLeast(1f),
            ),
        )
    }
}

/**
 * 5. Orbital Energy Core:
 * 3D-perspective glowing tilted energy rings with luminous sweeping arcs and orbiting
 * high-energy charge nodes smoothly rotating behind the central gauge.
 */
private fun DrawScope.drawOrbitalEnergyCore(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.50f)
    val baseRx = size.minDimension * 0.46f
    val strokePx = if (compactMode) 1.3.dp.toPx() else 2.2.dp.toPx()

    // Soft nuclear core glow behind gauge
    val haloRadius = (size.minDimension * 0.52f).coerceAtLeast(16f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.34f)),
                tertiary.copy(alpha = (0.08f * intensity).coerceIn(0f, 0.18f)),
                Color.Transparent,
            ),
            center = center,
            radius = haloRadius,
        ),
        radius = haloRadius,
        center = center,
    )

    val ringSpecs = listOf(
        Triple(24f, 0.38f, accent),
        Triple(-34f, 0.44f, secondary),
        Triple(82f, 0.34f, tertiary),
    )

    ringSpecs.forEachIndexed { i, (baseTilt, squash, col) ->
        val tilt = baseTilt + phase * 360f * (if (i == 1) -0.5f else 0.5f)
        val rx = baseRx * (0.92f + i * 0.06f)
        val ry = rx * squash

        rotate(degrees = tilt, pivot = center) {
            // Soft outer glow ring
            drawOval(
                color = col.copy(alpha = (0.16f * intensity).coerceIn(0f, 0.30f)),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = strokePx * 4.0f),
            )
            // Crisp energy orbital ring
            drawOval(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        col.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.35f)),
                        lerp(col, Color.White, 0.45f).copy(alpha = (0.68f * intensity).coerceIn(0f, 0.85f)),
                        col.copy(alpha = (0.22f * intensity).coerceIn(0f, 0.40f)),
                        col.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.35f)),
                    ),
                    center = center,
                ),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = strokePx),
            )

            // 2 diametrically paired luminous orbiting charge nodes
            for (n in 0..1) {
                val nodeAngle = phase * TWO_PI * (1.0f + i * 0.5f) + n * PI.toFloat() + i * 1.4f
                val nx = center.x + rx * cos(nodeAngle)
                val ny = center.y + ry * sin(nodeAngle)
                val nodeRadius = if (compactMode) 2.8.dp.toPx() else 4.6.dp.toPx()
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = (0.90f * intensity).coerceIn(0f, 1f)),
                            col.copy(alpha = (0.45f * intensity).coerceIn(0f, 0.65f)),
                            Color.Transparent,
                        ),
                        center = Offset(nx, ny),
                        radius = (nodeRadius * 3.2f).coerceAtLeast(4f),
                    ),
                    radius = (nodeRadius * 3.2f).coerceAtLeast(4f),
                    center = Offset(nx, ny),
                )
            }
        }
    }
}

/**
 * 6. Sonic Pulse Waves:
 * Rich, layered glowing concentric energy shockwaves expanding from the central gauge
 * with luminous harmonic bands and smooth fade-out halos.
 */
private fun DrawScope.drawSonicPulseWaves(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.50f)
    val minR = size.minDimension * 0.16f
    val maxR = size.maxDimension * 0.64f
    val ringCount = if (compactMode) 4 else 5
    val baseStroke = if (compactMode) 1.6.dp.toPx() else 2.6.dp.toPx()

    // Central bass pulse bloom
    val beat = 0.85f + 0.15f * sin(phase * TWO_PI * 2f)
    val coreR = (minR * 2.5f * beat).coerceAtLeast(12f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.22f * intensity).coerceIn(0f, 0.36f)),
                secondary.copy(alpha = (0.09f * intensity).coerceIn(0f, 0.18f)),
                Color.Transparent,
            ),
            center = center,
            radius = coreR,
        ),
        radius = coreR,
        center = center,
    )

    val palette = listOf(accent, secondary, tertiary)
    for (i in 0 until ringCount) {
        val prog = (phase + i.toFloat() / ringCount) % 1f
        val eased = 1f - (1f - prog) * (1f - prog)
        val radius = minR + (maxR - minR) * eased
        val envelope = sin(prog.coerceIn(0f, 1f) * PI.toFloat()) * (1f - prog * 0.45f)
        val alpha = (envelope * 0.62f * intensity).coerceIn(0f, 0.78f)
        val col = palette[i % palette.size]

        // Wide translucent energy shockwave halo
        drawCircle(
            color = col.copy(alpha = (alpha * 0.24f).coerceIn(0f, 0.34f)),
            radius = radius,
            center = center,
            style = Stroke(width = baseStroke * 6.5f),
        )
        // Secondary harmonic trailing wave
        if (radius > baseStroke * 5f) {
            drawCircle(
                color = lerp(col, Color.White, 0.25f).copy(alpha = (alpha * 0.48f).coerceIn(0f, 0.65f)),
                radius = (radius - baseStroke * 3.5f).coerceAtLeast(1f),
                center = center,
                style = Stroke(width = baseStroke * 0.75f),
            )
        }
        // Bright leading sonic crest
        drawCircle(
            color = lerp(col, Color.White, 0.45f).copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = baseStroke),
        )
    }
}

private fun buildStreamParticles(count: Int): List<StreamParticle> = List(count) { i ->
    StreamParticle(
        laneFraction = 0.08f + ((i * 37 + 11) % 84) / 100f,
        phaseOffset = ((i * 23 + 7) % 100) / 100f,
        speedScale = 0.85f + ((i * 19) % 10) * 0.085f,
        radiusDp = 1.9f + (i % 4) * 0.85f,
        curveAmp = 0.014f + (i % 3) * 0.011f,
        tintMix = (i % 5) / 4f,
    )
}

private fun buildLiquidBubbles(count: Int): List<LiquidBubble> = List(count) { i ->
    LiquidBubble(
        xFraction = 0.08f + ((i * 41 + 13) % 84) / 100f,
        phaseOffset = ((i * 29 + 5) % 100) / 100f,
        speedScale = 0.70f + ((i * 13) % 8) * 0.09f,
        radiusDp = 2.0f + (i % 4) * 1.1f,
        wobbleAmp = 0.012f + (i % 3) * 0.008f,
    )
}
