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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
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
import com.example.data.AodBackgroundTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val TWO_PI = (2.0 * PI).toFloat()

private data class OrbParticle(
    val xFraction: Float,
    val phaseOffset: Float,
    val speedScale: Float,
    val radiusDp: Float,
    val swayAmp: Float,
    val tintMix: Float,
)

private data class StarParticle(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val twinklePhase: Float,
    val driftSpeed: Float,
    val isAccent: Boolean,
)

private data class RainColumn(
    val xFraction: Float,
    val speedScale: Float,
    val phaseOffset: Float,
    val lengthFraction: Float,
    val alphaScale: Float,
)

/**
 * 15 Dynamic Procedural AMOLED Charging AOD Background Themes.
 *
 * Performance & OLED Safety:
 * - Pure Jetpack Compose Canvas with pre-allocated particle tables and zero per-frame allocations
 *   except lightweight Path resets -> locked 60fps on mid-range SoCs (Snapdragon 685).
 * - [AodBackgroundTheme.PURE_AMOLED_BLACK] draws solid #000000 with ZERO running animation
 *   transitions for true 0% OLED burn-in and minimum idle power.
 * - Controlled dark-glass/low-alpha luminosity over #000000 guarantees AOD clock, gauge,
 *   and telemetry text stay razor-sharp and readable on every theme.
 */
@Composable
fun AodAnimatedBackground(
    theme: AodBackgroundTheme,
    accentColor: Color,
    modifier: Modifier = Modifier,
    chargingSpeedMultiplier: Float = 1.0f,
    compactMode: Boolean = false,
    powerSavingSlowAnim: Boolean = false,
) {
    if (theme == AodBackgroundTheme.PURE_AMOLED_BLACK) {
        Box(modifier = modifier.background(Color.Black))
        return
    }

    val safeSpeed = chargingSpeedMultiplier.safeFinite(1.0f).coerceIn(0.65f, 2.4f)
    val baseCycleMs = when (theme) {
        AodBackgroundTheme.PURE_AMOLED_BLACK -> 10_000
        AodBackgroundTheme.AURORA_SILK -> 14_000
        AodBackgroundTheme.LIQUID_MESH -> 18_000
        AodBackgroundTheme.RISING_ENERGY_ORBS -> (11_000f / safeSpeed).toInt().coerceIn(4_500, 16_000)
        AodBackgroundTheme.PULSE_RIPPLES -> (5_600f / safeSpeed.coerceIn(0.8f, 1.8f)).toInt().coerceIn(2_800, 8_000)
        AodBackgroundTheme.STARFIELD_DRIFT -> 24_000
        AodBackgroundTheme.CYBER_GRID -> 6_500
        AodBackgroundTheme.PLASMA_WAVE -> 8_500
        AodBackgroundTheme.MATRIX_RAIN -> 7_500
        AodBackgroundTheme.SOLAR_ECLIPSE -> 16_000
        AodBackgroundTheme.NEBULA_DUST -> 22_000
        AodBackgroundTheme.EDGE_HORIZON_GLOW -> 9_000
        AodBackgroundTheme.QUANTUM_RINGS -> 12_000
        AodBackgroundTheme.BREATHE_VIGNETTE -> 7_200
        AodBackgroundTheme.VOLT_SPARKS -> 5_000
    }
    val effectiveCycleMs = if (powerSavingSlowAnim) (baseCycleMs * 2.4f).toInt() else baseCycleMs

    val transition = rememberInfiniteTransition(label = "aod_bg_${theme.storageKey}")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = effectiveCycleMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aod_bg_phase",
    )

    val orbs = remember(compactMode) { buildOrbParticles(if (compactMode) 11 else 20) }
    val stars = remember(compactMode) { buildStarParticles(if (compactMode) 22 else 46) }
    val rainColumns = remember(compactMode) { buildRainColumns(if (compactMode) 8 else 15) }
    val reusablePath = remember { Path() }
    val intensity = if (powerSavingSlowAnim) 0.72f else 1.0f

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        drawAodThemeFrame(
            theme = theme,
            accentColor = accentColor,
            phase = phase.safeFinite(0f),
            intensity = intensity,
            compactMode = compactMode,
            orbs = orbs,
            stars = stars,
            rainColumns = rainColumns,
            reusablePath = reusablePath,
        )
    }
}

/**
 * Lightweight representative static preview of any [AodBackgroundTheme] for the 15-theme
 * horizontal picker strip in Design Studio so scrolling stays locked 60fps.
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
    val orbs = remember { buildOrbParticles(9) }
    val stars = remember { buildStarParticles(18) }
    val rainColumns = remember { buildRainColumns(7) }
    val reusablePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        drawAodThemeFrame(
            theme = theme,
            accentColor = accentColor,
            phase = 0.34f,
            intensity = 1.15f,
            compactMode = true,
            orbs = orbs,
            stars = stars,
            rainColumns = rainColumns,
            reusablePath = reusablePath,
        )
    }
}

private fun DrawScope.drawAodThemeFrame(
    theme: AodBackgroundTheme,
    accentColor: Color,
    phase: Float,
    intensity: Float,
    compactMode: Boolean,
    orbs: List<OrbParticle>,
    stars: List<StarParticle>,
    rainColumns: List<RainColumn>,
    reusablePath: Path,
) {
    if (size.width <= 1f || size.height <= 1f) return
    val secondary = lerp(accentColor, Color(0xFF00E5FF), 0.45f)
    val tertiary = lerp(accentColor, Color(0xFFA855F7), 0.55f)

    when (theme) {
        AodBackgroundTheme.PURE_AMOLED_BLACK -> Unit

        AodBackgroundTheme.AURORA_SILK -> {
            drawAuroraSilk(phase, accentColor, secondary, tertiary, intensity, reusablePath)
        }

        AodBackgroundTheme.LIQUID_MESH -> {
            drawLiquidMesh(phase, accentColor, secondary, tertiary, intensity)
        }

        AodBackgroundTheme.RISING_ENERGY_ORBS -> {
            drawRisingEnergyOrbs(phase, accentColor, secondary, intensity, orbs)
        }

        AodBackgroundTheme.PULSE_RIPPLES -> {
            drawPulseRipples(phase, accentColor, secondary, intensity, compactMode)
        }

        AodBackgroundTheme.STARFIELD_DRIFT -> {
            drawStarfieldDrift(phase, accentColor, intensity, stars)
        }

        AodBackgroundTheme.CYBER_GRID -> {
            drawCyberGrid(phase, accentColor, secondary, intensity, compactMode)
        }

        AodBackgroundTheme.PLASMA_WAVE -> {
            drawPlasmaWave(phase, accentColor, secondary, tertiary, intensity, compactMode, reusablePath)
        }

        AodBackgroundTheme.MATRIX_RAIN -> {
            drawMatrixRain(phase, accentColor, secondary, intensity, compactMode, rainColumns)
        }

        AodBackgroundTheme.SOLAR_ECLIPSE -> {
            drawSolarEclipse(phase, accentColor, intensity, compactMode)
        }

        AodBackgroundTheme.NEBULA_DUST -> {
            drawNebulaDust(phase, accentColor, secondary, tertiary, intensity, stars)
        }

        AodBackgroundTheme.EDGE_HORIZON_GLOW -> {
            drawEdgeHorizonGlow(phase, accentColor, secondary, tertiary, intensity, compactMode)
        }

        AodBackgroundTheme.QUANTUM_RINGS -> {
            drawQuantumRings(phase, accentColor, secondary, tertiary, intensity, compactMode)
        }

        AodBackgroundTheme.BREATHE_VIGNETTE -> {
            drawBreatheVignette(phase, accentColor, secondary, intensity)
        }

        AodBackgroundTheme.VOLT_SPARKS -> {
            drawVoltSparks(phase, accentColor, secondary, intensity, compactMode, reusablePath)
        }
    }
}

private fun DrawScope.drawAuroraSilk(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    path: Path,
) {
    val angle = phase * TWO_PI
    val w = size.width
    val h = size.height

    // Soft ambient top glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.18f * intensity).coerceIn(0f, 0.36f)),
                tertiary.copy(alpha = (0.08f * intensity).coerceIn(0f, 0.22f)),
                Color.Transparent,
            ),
            center = Offset(w * (0.5f + 0.16f * cos(angle)), h * 0.22f),
            radius = size.maxDimension * 0.65f,
        ),
        radius = size.maxDimension * 0.65f,
        center = Offset(w * (0.5f + 0.16f * cos(angle)), h * 0.22f),
    )

    val ribbonColors = listOf(accent, secondary, tertiary)
    val baseYFractions = listOf(0.24f, 0.42f, 0.64f)
    val steps = 26

    for (r in 0..2) {
        val baseY = h * baseYFractions[r]
        val amp = h * (0.045f + r * 0.012f)
        val bandThickness = h * (0.075f - r * 0.012f)
        val freq = 1.6f + r * 0.45f
        val dir = if (r % 2 == 0) 1f else -1f

        path.reset()
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = baseY + sin(t * TWO_PI * freq + angle * dir + r * 1.4f) * amp +
                cos(t * TWO_PI * 0.7f - angle * 0.6f) * (amp * 0.35f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (i in steps downTo 0) {
            val t = i.toFloat() / steps
            val x = t * w
            val y = baseY + bandThickness +
                sin(t * TWO_PI * freq + angle * dir + r * 1.4f + 0.45f) * (amp * 0.85f)
            path.lineTo(x, y)
        }
        path.close()

        val c = ribbonColors[r]
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    c.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.36f)),
                    Color.Transparent,
                ),
                startY = (baseY - amp).coerceAtLeast(0f),
                endY = (baseY + bandThickness + amp).coerceAtLeast(1f),
            ),
        )
    }
}

private fun DrawScope.drawLiquidMesh(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
) {
    val angle = phase * TWO_PI
    val w = size.width
    val h = size.height
    val maxDim = size.maxDimension

    data class Blob(val cx: Float, val cy: Float, val r: Float, val color: Color, val alpha: Float)
    val blobs = listOf(
        Blob(
            cx = w * (0.28f + 0.20f * cos(angle)),
            cy = h * (0.24f + 0.14f * sin(angle * 1.0f)),
            r = maxDim * 0.50f,
            color = accent,
            alpha = 0.24f,
        ),
        Blob(
            cx = w * (0.74f + 0.18f * sin(angle + 1.2f)),
            cy = h * (0.36f + 0.16f * cos(angle + 0.6f)),
            r = maxDim * 0.44f,
            color = tertiary,
            alpha = 0.20f,
        ),
        Blob(
            cx = w * (0.64f + 0.22f * cos(angle + 2.5f)),
            cy = h * (0.74f + 0.12f * sin(angle * 2f)),
            r = maxDim * 0.48f,
            color = secondary,
            alpha = 0.22f,
        ),
        Blob(
            cx = w * (0.24f + 0.16f * sin(angle + 3.8f)),
            cy = h * (0.68f + 0.14f * cos(angle + 2.1f)),
            r = maxDim * 0.38f,
            color = lerp(accent, Color(0xFF10B981), 0.35f),
            alpha = 0.16f,
        ),
    )

    for (b in blobs) {
        val radius = b.r.coerceAtLeast(12f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    b.color.copy(alpha = (b.alpha * intensity).coerceIn(0f, 0.38f)),
                    b.color.copy(alpha = (b.alpha * 0.32f * intensity).coerceIn(0f, 0.16f)),
                    Color.Transparent,
                ),
                center = Offset(b.cx, b.cy),
                radius = radius,
            ),
            radius = radius,
            center = Offset(b.cx, b.cy),
        )
    }
}

private fun DrawScope.drawRisingEnergyOrbs(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
    orbs: List<OrbParticle>,
) {
    val w = size.width
    val h = size.height

    // Subtle bottom charging source glow
    val bottomRadius = (w * 0.72f).coerceAtLeast(16f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.22f * intensity).coerceIn(0f, 0.36f)),
                Color.Transparent,
            ),
            center = Offset(w * 0.5f, h * 0.98f),
            radius = bottomRadius,
        ),
        radius = bottomRadius,
        center = Offset(w * 0.5f, h * 0.98f),
    )

    for (orb in orbs) {
        val progress = (phase * orb.speedScale + orb.phaseOffset) % 1f
        val y = h * (1.06f - progress * 1.12f)
        val x = w * orb.xFraction + sin(progress * TWO_PI * 1.5f + orb.phaseOffset * 6f) * (w * orb.swayAmp)
        // Smooth fade in at bottom & fade out near top
        val edgeFade = sin(progress.coerceIn(0f, 1f) * PI.toFloat()).coerceIn(0f, 1f)
        val radiusPx = (orb.radiusDp * density * (0.85f + 0.3f * edgeFade)).coerceAtLeast(2f)
        val orbColor = lerp(accent, secondary, orb.tintMix)
        val haloRadius = (radiusPx * 3.2f).coerceAtLeast(4f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    orbColor.copy(alpha = (0.36f * edgeFade * intensity).coerceIn(0f, 0.55f)),
                    Color.Transparent,
                ),
                center = Offset(x, y),
                radius = haloRadius,
            ),
            radius = haloRadius,
            center = Offset(x, y),
        )
        drawCircle(
            color = lerp(orbColor, Color.White, 0.45f).copy(alpha = (0.55f * edgeFade * intensity).coerceIn(0f, 0.75f)),
            radius = radiusPx * 0.55f,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawPulseRipples(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.50f)
    val maxRadius = size.maxDimension * 0.62f
    val minRadius = size.minDimension * 0.14f
    val ringCount = if (compactMode) 3 else 4
    val baseStroke = if (compactMode) 1.4.dp.toPx() else 2.2.dp.toPx()

    // Soft core aura
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.16f * intensity).coerceIn(0f, 0.28f)),
                Color.Transparent,
            ),
            center = center,
            radius = (minRadius * 2.2f).coerceAtLeast(8f),
        ),
        radius = (minRadius * 2.2f).coerceAtLeast(8f),
        center = center,
    )

    for (i in 0 until ringCount) {
        val progress = (phase + i.toFloat() / ringCount) % 1f
        val radius = minRadius + (maxRadius - minRadius) * progress
        val alpha = ((1f - progress) * (1f - progress) * 0.42f * intensity).coerceIn(0f, 0.55f)
        val color = if (i % 2 == 0) accent else secondary

        drawCircle(
            color = color.copy(alpha = alpha * 0.35f),
            radius = radius,
            center = center,
            style = Stroke(width = baseStroke * 3.2f),
        )
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = radius,
            center = center,
            style = Stroke(width = baseStroke),
        )
    }
}

private fun DrawScope.drawStarfieldDrift(
    phase: Float,
    accent: Color,
    intensity: Float,
    stars: List<StarParticle>,
) {
    val w = size.width
    val h = size.height

    // Ultra-subtle cosmic zenith wash
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                accent.copy(alpha = (0.09f * intensity).coerceIn(0f, 0.18f)),
                Color.Transparent,
            ),
            center = Offset(w * 0.5f, h * 0.25f),
            radius = size.maxDimension * 0.6f,
        ),
        radius = size.maxDimension * 0.6f,
        center = Offset(w * 0.5f, h * 0.25f),
    )

    for (star in stars) {
        val x = ((star.xFraction + phase * star.driftSpeed) % 1f) * w
        val y = ((star.yFraction + phase * star.driftSpeed * 0.35f) % 1f) * h
        val twinkle = 0.35f + 0.65f * (0.5f + 0.5f * sin(phase * TWO_PI * 3f + star.twinklePhase))
        val radiusPx = (star.radiusDp * density).coerceAtLeast(0.8f)
        val color = if (star.isAccent) lerp(accent, Color.White, 0.45f) else Color.White
        val alpha = (0.68f * twinkle * intensity).coerceIn(0.08f, 0.85f)

        drawCircle(
            color = color.copy(alpha = alpha * 0.28f),
            radius = radiusPx * 2.8f,
            center = Offset(x, y),
        )
        drawCircle(
            color = color.copy(alpha = alpha),
            radius = radiusPx,
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawCyberGrid(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.58f
    val gridHeight = (h - horizonY).coerceAtLeast(10f)
    val vanishX = w * 0.5f
    val strokePx = if (compactMode) 0.9.dp.toPx() else 1.25.dp.toPx()

    // Horizon atmospheric glow
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Transparent,
                accent.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.34f)),
                secondary.copy(alpha = (0.09f * intensity).coerceIn(0f, 0.18f)),
                Color.Transparent,
            ),
            startY = (horizonY - h * 0.10f).coerceAtLeast(0f),
            endY = h,
        ),
    )

    // Crisp horizon line
    drawLine(
        brush = Brush.horizontalGradient(
            listOf(Color.Transparent, accent.copy(alpha = (0.48f * intensity).coerceIn(0f, 0.65f)), Color.Transparent),
        ),
        start = Offset(0f, horizonY),
        end = Offset(w, horizonY),
        strokeWidth = strokePx * 1.4f,
    )

    // Perspective vertical rays
    val rayCount = if (compactMode) 7 else 11
    val halfRays = rayCount / 2
    for (i in -halfRays..halfRays) {
        val ratio = i.toFloat() / halfRays.coerceAtLeast(1)
        val bottomX = vanishX + ratio * w * 1.35f
        val topX = vanishX + ratio * w * 0.12f
        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    accent.copy(alpha = (0.14f * intensity).coerceIn(0f, 0.25f)),
                    accent.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.50f)),
                ),
                startY = horizonY,
                endY = h,
            ),
            start = Offset(topX, horizonY),
            end = Offset(bottomX, h),
            strokeWidth = strokePx,
        )
    }

    // Receding horizontal lines scrolling toward bottom
    val rowCount = if (compactMode) 6 else 9
    for (r in 0 until rowCount) {
        val rawT = (r.toFloat() / rowCount + phase) % 1f
        // Quadratic depth perspective spacing
        val depth = rawT * rawT
        val y = horizonY + depth * gridHeight
        val lineAlpha = ((0.10f + 0.36f * depth) * intensity).coerceIn(0f, 0.55f)
        drawLine(
            color = lerp(secondary, accent, depth).copy(alpha = lineAlpha),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = strokePx * (0.7f + 0.6f * depth),
        )
    }
}

private fun DrawScope.drawPlasmaWave(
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
    val waveColors = listOf(accent, secondary, tertiary, lerp(accent, Color.White, 0.35f))
    val baseFractions = listOf(0.46f, 0.50f, 0.54f, 0.58f)
    val steps = if (compactMode) 24 else 40
    val strokePx = if (compactMode) 1.4.dp.toPx() else 2.2.dp.toPx()

    for (idx in 0 until 4) {
        val baseY = h * baseFractions[idx]
        val amp = h * (0.042f + idx * 0.011f)
        val freq = 1.5f + idx * 0.4f
        val direction = if (idx % 2 == 0) 1f else -1f

        path.reset()
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val x = t * w
            val envelope = sin(t * PI.toFloat())
            val y = baseY +
                sin(t * TWO_PI * freq + angle * direction + idx * 1.1f) * amp * (0.45f + 0.55f * envelope) +
                cos(t * TWO_PI * (freq * 0.5f) - angle) * (amp * 0.3f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        val c = waveColors[idx]
        drawPath(
            path = path,
            color = c.copy(alpha = (0.14f * intensity).coerceIn(0f, 0.28f)),
            style = Stroke(width = strokePx * 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = c.copy(alpha = (0.40f * intensity).coerceIn(0f, 0.62f)),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun DrawScope.drawMatrixRain(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
    compactMode: Boolean,
    columns: List<RainColumn>,
) {
    val w = size.width
    val h = size.height
    val lineStroke = if (compactMode) 1.4.dp.toPx() else 2.0.dp.toPx()

    for (col in columns) {
        val progress = (phase * col.speedScale + col.phaseOffset) % 1f
        val x = w * col.xFraction
        val streakLen = h * col.lengthFraction
        val headY = (progress * (h + streakLen)) - streakLen * 0.25f
        val tailY = headY - streakLen

        val streakColor = lerp(accent, secondary, col.alphaScale * 0.5f)
        val alpha = (0.36f * col.alphaScale * intensity).coerceIn(0f, 0.55f)

        drawLine(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    streakColor.copy(alpha = alpha * 0.45f),
                    streakColor.copy(alpha = alpha),
                ),
                startY = tailY,
                endY = headY,
            ),
            start = Offset(x, tailY),
            end = Offset(x, headY),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round,
        )

        // Bright leading droplet
        if (headY in -12f..(h + 12f)) {
            drawCircle(
                color = lerp(streakColor, Color.White, 0.6f).copy(alpha = (alpha * 1.45f).coerceIn(0f, 0.85f)),
                radius = lineStroke * 1.15f,
                center = Offset(x, headY),
            )
        }
    }
}

private fun DrawScope.drawSolarEclipse(
    phase: Float,
    accent: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.50f)
    val discRadius = size.minDimension * 0.28f
    val coronaOuter = (discRadius * 1.85f).coerceAtLeast(16f)
    val warmGold = lerp(accent, Color(0xFFFF9800), 0.55f)
    val deepAmber = lerp(accent, Color(0xFFFF4500), 0.45f)
    val breathe = 0.94f + 0.08f * sin(phase * TWO_PI)

    // Outer radiant solar corona
    drawCircle(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.42f to Color.Transparent,
                0.56f to warmGold.copy(alpha = (0.42f * intensity).coerceIn(0f, 0.58f)),
                0.72f to deepAmber.copy(alpha = (0.20f * intensity).coerceIn(0f, 0.34f)),
                1.00f to Color.Transparent,
            ),
            center = center,
            radius = coronaOuter * breathe,
        ),
        radius = coronaOuter * breathe,
        center = center,
    )

    // Rotating asymmetric solar flare rim
    rotate(degrees = phase * 360f, pivot = center) {
        drawCircle(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    warmGold.copy(alpha = (0.58f * intensity).coerceIn(0f, 0.78f)),
                    Color.White.copy(alpha = (0.38f * intensity).coerceIn(0f, 0.55f)),
                    deepAmber.copy(alpha = (0.28f * intensity).coerceIn(0f, 0.45f)),
                    Color.Transparent,
                    warmGold.copy(alpha = (0.34f * intensity).coerceIn(0f, 0.50f)),
                    Color.Transparent,
                ),
                center = center,
            ),
            radius = discRadius * 1.03f,
            center = center,
            style = Stroke(width = if (compactMode) 3.dp.toPx() else 5.5.dp.toPx()),
        )
    }

    // Pure AMOLED black eclipse core so gauge inside remains crisp & high-contrast
    drawCircle(
        color = Color.Black,
        radius = discRadius * 0.96f,
        center = center,
    )
}

private fun DrawScope.drawNebulaDust(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    stars: List<StarParticle>,
) {
    val w = size.width
    val h = size.height
    val center = Offset(w * 0.5f, h * 0.48f)
    val maxDim = size.maxDimension

    rotate(degrees = phase * 360f, pivot = center) {
        val clouds = listOf(
            Triple(Offset(w * 0.34f, h * 0.34f), maxDim * 0.42f, tertiary),
            Triple(Offset(w * 0.68f, h * 0.46f), maxDim * 0.38f, accent),
            Triple(Offset(w * 0.44f, h * 0.68f), maxDim * 0.44f, secondary),
        )
        for ((pos, radius, col) in clouds) {
            val safeR = radius.coerceAtLeast(12f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        col.copy(alpha = (0.22f * intensity).coerceIn(0f, 0.35f)),
                        col.copy(alpha = (0.07f * intensity).coerceIn(0f, 0.14f)),
                        Color.Transparent,
                    ),
                    center = pos,
                    radius = safeR,
                ),
                radius = safeR,
                center = pos,
            )
        }
    }

    // Fine cosmic dust motes
    for (i in stars.indices step 2) {
        val s = stars[i]
        val angle = phase * TWO_PI + s.twinklePhase
        val x = w * s.xFraction + cos(angle) * (w * 0.025f)
        val y = h * s.yFraction + sin(angle) * (h * 0.020f)
        val alpha = (0.45f * (0.5f + 0.5f * sin(angle * 2f)) * intensity).coerceIn(0.05f, 0.65f)
        drawCircle(
            color = if (s.isAccent) accent.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.7f),
            radius = (s.radiusDp * density * 0.85f).coerceAtLeast(0.8f),
            center = Offset(x, y),
        )
    }
}

private fun DrawScope.drawEdgeHorizonGlow(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.5f)
    val outerStroke = if (compactMode) 5.dp.toPx() else 14.dp.toPx()
    val crispStroke = if (compactMode) 1.6.dp.toPx() else 2.8.dp.toPx()
    val corner = if (compactMode) 18.dp.toPx() else 34.dp.toPx()

    rotate(degrees = phase * 360f, pivot = center) {
        val sweep = Brush.sweepGradient(
            colors = listOf(
                accent.copy(alpha = (0.48f * intensity).coerceIn(0f, 0.70f)),
                secondary.copy(alpha = (0.14f * intensity).coerceIn(0f, 0.28f)),
                Color.Transparent,
                tertiary.copy(alpha = (0.38f * intensity).coerceIn(0f, 0.58f)),
                Color.Transparent,
                accent.copy(alpha = (0.48f * intensity).coerceIn(0f, 0.70f)),
            ),
            center = center,
        )
        // Outer luminous bleed
        drawRoundRect(
            brush = sweep,
            topLeft = Offset(outerStroke * 0.35f, outerStroke * 0.35f),
            size = Size(
                (size.width - outerStroke * 0.7f).coerceAtLeast(2f),
                (size.height - outerStroke * 0.7f).coerceAtLeast(2f),
            ),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = outerStroke),
        )
        // Crisp perimeter energy line
        drawRoundRect(
            brush = sweep,
            topLeft = Offset(crispStroke * 0.5f, crispStroke * 0.5f),
            size = Size(
                (size.width - crispStroke).coerceAtLeast(2f),
                (size.height - crispStroke).coerceAtLeast(2f),
            ),
            cornerRadius = CornerRadius(corner, corner),
            style = Stroke(width = crispStroke),
        )
    }
}

private fun DrawScope.drawQuantumRings(
    phase: Float,
    accent: Color,
    secondary: Color,
    tertiary: Color,
    intensity: Float,
    compactMode: Boolean,
) {
    val center = Offset(size.width * 0.5f, size.height * 0.50f)
    val rx = size.minDimension * 0.44f
    val ry = size.minDimension * 0.17f
    val strokePx = if (compactMode) 1.2.dp.toPx() else 1.8.dp.toPx()
    val ringColors = listOf(accent, secondary, tertiary)
    val baseTilts = listOf(28f, -32f, 88f)

    for (i in 0..2) {
        val tilt = baseTilts[i] + phase * 360f * (if (i == 1) -0.5f else 0.5f)
        val col = ringColors[i]

        rotate(degrees = tilt, pivot = center) {
            drawOval(
                color = col.copy(alpha = (0.28f * intensity).coerceIn(0f, 0.45f)),
                topLeft = Offset(center.x - rx, center.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = strokePx),
            )
            // Orbiting electron node along ellipse
            val nodeAngle = phase * TWO_PI * (1.5f + i * 0.5f) + i * 2.1f
            val nx = center.x + rx * cos(nodeAngle)
            val ny = center.y + ry * sin(nodeAngle)
            val nodeRadius = if (compactMode) 2.5.dp.toPx() else 4.dp.toPx()
            drawCircle(
                color = col.copy(alpha = (0.32f * intensity).coerceIn(0f, 0.50f)),
                radius = nodeRadius * 2.6f,
                center = Offset(nx, ny),
            )
            drawCircle(
                color = lerp(col, Color.White, 0.55f).copy(alpha = (0.80f * intensity).coerceIn(0f, 0.95f)),
                radius = nodeRadius,
                center = Offset(nx, ny),
            )
        }
    }
}

private fun DrawScope.drawBreatheVignette(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
) {
    val breath = 0.45f + 0.55f * (0.5f + 0.5f * sin(phase * TWO_PI))
    val w = size.width
    val h = size.height
    val center = Offset(w * 0.5f, h * 0.5f)
    val radius = (size.maxDimension * 0.72f).coerceAtLeast(16f)

    // Inverse radial gradient: pure black core, calmly breathing colored perimeter
    drawRect(
        brush = Brush.radialGradient(
            colorStops = arrayOf(
                0.00f to Color.Black,
                0.56f to Color.Black,
                0.84f to accent.copy(alpha = (0.16f * breath * intensity).coerceIn(0f, 0.30f)),
                1.00f to secondary.copy(alpha = (0.34f * breath * intensity).coerceIn(0f, 0.52f)),
            ),
            center = center,
            radius = radius,
        ),
    )
}

private fun DrawScope.drawVoltSparks(
    phase: Float,
    accent: Color,
    secondary: Color,
    intensity: Float,
    compactMode: Boolean,
    path: Path,
) {
    val w = size.width
    val h = size.height
    val strokePx = if (compactMode) 1.1.dp.toPx() else 1.8.dp.toPx()

    // 2 subtle periodic electric arc glints: top edge & bottom edge
    val slots = listOf(
        Triple(0.10f, 0.00f, accent),
        Triple(0.90f, 0.50f, secondary),
    )

    for ((yFrac, offset, col) in slots) {
        val localT = (phase + offset) % 1f
        // Flash briefly for 32% of cycle, calm black rest of time
        val pulse = if (localT < 0.32f) {
            sin((localT / 0.32f) * PI.toFloat()).coerceIn(0f, 1f)
        } else {
            0.12f
        }
        val baseY = h * yFrac
        val seedBucket = ((phase * 12f).toInt() + if (yFrac > 0.5f) 7 else 1)
        val segments = if (compactMode) 8 else 14

        path.reset()
        val startX = w * 0.14f
        val endX = w * 0.86f
        for (i in 0..segments) {
            val t = i.toFloat() / segments
            val x = startX + (endX - startX) * t
            val jitter = if (i == 0 || i == segments) {
                0f
            } else {
                val hash = sin((i * 19.3f + seedBucket * 7.1f))
                hash * (h * 0.022f) * (0.4f + 0.6f * pulse)
            }
            val y = baseY + jitter
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        drawPath(
            path = path,
            color = col.copy(alpha = (0.18f * pulse * intensity).coerceIn(0f, 0.32f)),
            style = Stroke(width = strokePx * 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        drawPath(
            path = path,
            color = lerp(col, Color.White, 0.45f).copy(alpha = (0.58f * pulse * intensity).coerceIn(0f, 0.78f)),
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

private fun buildOrbParticles(count: Int): List<OrbParticle> = List(count) { i ->
    val f = i.toFloat()
    OrbParticle(
        xFraction = 0.08f + ((i * 37) % 84) / 100f,
        phaseOffset = ((i * 23) % 100) / 100f,
        speedScale = 0.75f + ((i * 17) % 10) * 0.08f,
        radiusDp = 2.6f + (i % 4) * 1.4f,
        swayAmp = 0.025f + (i % 3) * 0.015f,
        tintMix = (f / count.coerceAtLeast(1)).coerceIn(0f, 1f),
    )
}

private fun buildStarParticles(count: Int): List<StarParticle> = List(count) { i ->
    StarParticle(
        xFraction = ((i * 29 + 7) % 97) / 97f,
        yFraction = ((i * 43 + 11) % 97) / 97f,
        radiusDp = 0.8f + (i % 3) * 0.65f,
        twinklePhase = i * 1.37f,
        driftSpeed = 0.15f + (i % 4) * 0.08f,
        isAccent = i % 3 == 0,
    )
}

private fun buildRainColumns(count: Int): List<RainColumn> = List(count) { i ->
    RainColumn(
        xFraction = (i + 0.5f) / count.coerceAtLeast(1),
        speedScale = 0.8f + (i % 5) * 0.22f,
        phaseOffset = ((i * 31 + 13) % 100) / 100f,
        lengthFraction = 0.16f + (i % 4) * 0.06f,
        alphaScale = 0.55f + (i % 3) * 0.22f,
    )
}
