package com.example.feature.aod

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.safeFinite
import com.example.core.safeUnitProgress
import com.example.data.ChargingSpeedMeterStyle
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Live Charging Speed Meter rendered in any of the 3 user-selected [ChargingSpeedMeterStyle]s:
 * 1. [ChargingSpeedMeterStyle.TACHOMETER_ARC] — Automotive curved speedometer arc with glowing needle
 * 2. [ChargingSpeedMeterStyle.CYBER_SEGMENTED_BAR] — Glowing LED segmented power bar with peak cell
 * 3. [ChargingSpeedMeterStyle.LINEAR_BOOST_GAUGE] — Sleek liquid-fill horizontal bar with live & peak W markers
 *
 * Used across both the Power Dashboard hero card and Charging AOD / Design Studio Live Preview.
 */
@Composable
fun ChargingSpeedMeter(
    style: ChargingSpeedMeterStyle,
    liveWatts: Float,
    peakWatts: Float,
    isCharging: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    onDarkSurface: Boolean = false,
    scaleFactor: Float = 1f,
) {
    val s = scaleFactor.coerceIn(0.85f, 1.75f)
    val absWatts = abs(liveWatts.safeFinite(0f)).coerceIn(0f, 150f)
    val safePeak = max(abs(peakWatts.safeFinite(0f)), absWatts).coerceIn(0f, 150f)
    // Auto-ranging wattage ceiling (30W / 45W / 65W / 90W / 120W) so low & ultra-fast chargers look expressive
    val scaleMaxWatts = when {
        safePeak <= 28f -> 30f
        safePeak <= 43f -> 45f
        safePeak <= 63f -> 65f
        safePeak <= 88f -> 90f
        else -> 120f
    }

    val targetFraction = (absWatts / scaleMaxWatts).safeUnitProgress(0f)
    val peakFraction = (safePeak / scaleMaxWatts).safeUnitProgress(0f)

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "speed_meter_fraction",
    )

    val labelColor = if (onDarkSurface) Color(0xFF9EB0C4) else MaterialTheme.colorScheme.onSurfaceVariant
    val primaryTextColor = if (onDarkSurface) Color(0xFFF3F7FC) else MaterialTheme.colorScheme.onSurface
    val trackColor = if (onDarkSurface) Color(0xFF1A232E) else MaterialTheme.colorScheme.surfaceContainerHighest
    val boostEndColor = lerp(accentColor, Color(0xFF00E5FF), 0.35f)
    val liveFormatted = String.format(Locale.US, "%s%.1f W", if (isCharging || absWatts < 0.05f) "" else "-", absWatts)
    val peakFormatted = String.format(Locale.US, "PEAK %.1fW", safePeak)

    when (style) {
        ChargingSpeedMeterStyle.TACHOMETER_ARC -> {
            val canvasHeight = ((if (compactMode) 48f else 82f) * s).dp
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_tachometer"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 2f else 4f) * s).dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(canvasHeight),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        if (w <= 4f || h <= 4f) return@Canvas

                        val strokePx = if (compactMode) 4.5.dp.toPx() else 7.dp.toPx()
                        val radius = minOf(w * 0.42f, h - strokePx * 1.4f).coerceAtLeast(10f)
                        val center = Offset(w * 0.5f, h - strokePx * 0.8f)
                        val topLeft = Offset(center.x - radius, center.y - radius)
                        val arcSize = Size(radius * 2f, radius * 2f)

                        val startAngle = 188f
                        val totalSweep = 164f

                        // Background track arc
                        drawArc(
                            color = trackColor,
                            startAngle = startAngle,
                            sweepAngle = totalSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )

                        // Precision tachometer ticks along outer arc
                        val tickCount = if (compactMode) 11 else 17
                        for (i in 0 until tickCount) {
                            val t = i.toFloat() / (tickCount - 1)
                            val deg = startAngle + totalSweep * t
                            val rad = (deg * PI / 180.0).toFloat()
                            val isMajor = i % 4 == 0
                            val innerR = radius - strokePx * (if (isMajor) 1.25f else 0.9f)
                            val outerR = radius - strokePx * 0.55f
                            val lit = t <= animatedFraction + 0.01f
                            drawLine(
                                color = if (lit) {
                                    lerp(accentColor, Color.White, 0.35f).copy(alpha = 0.85f)
                                } else {
                                    labelColor.copy(alpha = 0.28f)
                                },
                                start = Offset(center.x + innerR * cos(rad), center.y + innerR * sin(rad)),
                                end = Offset(center.x + outerR * cos(rad), center.y + outerR * sin(rad)),
                                strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Glowing active wattage sweep
                        val activeSweep = (totalSweep * animatedFraction).coerceIn(0f, totalSweep)
                        if (activeSweep > 0.5f) {
                            drawArc(
                                color = accentColor.copy(alpha = 0.24f),
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx * 2.1f, cap = StrokeCap.Round),
                            )
                            drawArc(
                                brush = Brush.horizontalGradient(
                                    colors = listOf(accentColor, boostEndColor, lerp(accentColor, Color.White, 0.35f)),
                                    startX = topLeft.x,
                                    endX = topLeft.x + arcSize.width,
                                ),
                                startAngle = startAngle,
                                sweepAngle = activeSweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round),
                            )
                        }

                        // Peak wattage tick marker
                        if (peakFraction > 0.04f) {
                            val peakRad = ((startAngle + totalSweep * peakFraction) * PI / 180.0).toFloat()
                            val px1 = center.x + (radius - strokePx * 0.85f) * cos(peakRad)
                            val py1 = center.y + (radius - strokePx * 0.85f) * sin(peakRad)
                            val px2 = center.x + (radius + strokePx * 0.65f) * cos(peakRad)
                            val py2 = center.y + (radius + strokePx * 0.65f) * sin(peakRad)
                            drawLine(
                                color = Color(0xFFFFCA28),
                                start = Offset(px1, py1),
                                end = Offset(px2, py2),
                                strokeWidth = if (compactMode) 1.6.dp.toPx() else 2.2.dp.toPx(),
                                cap = StrokeCap.Round,
                            )
                        }

                        // Glowing automotive needle pointer
                        val needleRad = ((startAngle + totalSweep * animatedFraction) * PI / 180.0).toFloat()
                        val needleLen = radius - strokePx * 0.5f
                        val tip = Offset(center.x + needleLen * cos(needleRad), center.y + needleLen * sin(needleRad))
                        drawLine(
                            color = accentColor.copy(alpha = 0.36f),
                            start = center,
                            end = tip,
                            strokeWidth = if (compactMode) 3.dp.toPx() else 5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawLine(
                            color = Color.White,
                            start = center,
                            end = tip,
                            strokeWidth = if (compactMode) 1.4.dp.toPx() else 2.1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        drawCircle(
                            color = accentColor,
                            radius = if (compactMode) 3.dp.toPx() else 4.8.dp.toPx(),
                            center = center,
                        )
                    }

                    // Digital readout tucked cleanly above needle hub
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(bottom = if (compactMode) 5.dp else 10.dp),
                    ) {
                        Text(
                            text = liveFormatted,
                            style = MonoLabelStyle.copy(
                                fontSize = ((if (compactMode) 9.5f else 13.5f) * s).sp,
                                fontWeight = FontWeight.ExtraBold,
                            ),
                            color = primaryTextColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (!compactMode) {
                            Text(
                                text = "$peakFormatted • MAX ${scaleMaxWatts.toInt()}W",
                                style = MonoLabelStyle.copy(fontSize = (9.5f * s).sp),
                                color = labelColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.CYBER_SEGMENTED_BAR -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_cyber_bar"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 6f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (compactMode) liveFormatted else "POWER SPEED • $liveFormatted",
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8.5f else 11f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 8f else 10f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 11f else 18f) * s).dp),
                ) {
                    val segCount = if (compactMode) 14 else 18
                    val gap = if (compactMode) 2.2.dp.toPx() else 3.2.dp.toPx()
                    val segWidth = ((size.width - gap * (segCount - 1)) / segCount).coerceAtLeast(2f)
                    val corner = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx())
                    val litSegments = (animatedFraction * segCount).toInt().coerceIn(0, segCount)
                    val peakSegment = ((peakFraction * segCount).toInt() - 1).coerceIn(0, segCount - 1)

                    for (i in 0 until segCount) {
                        val left = i * (segWidth + gap)
                        val ratio = i.toFloat() / (segCount - 1).coerceAtLeast(1)
                        val segColor = when {
                            ratio > 0.80f -> lerp(accentColor, Color(0xFFFF9800), 0.55f)
                            ratio > 0.50f -> boostEndColor
                            else -> accentColor
                        }
                        val isLit = i < litSegments
                        val isPeakCell = peakFraction > 0.04f && i == peakSegment && !isLit

                        if (isLit) {
                            // Subtle LED bloom halo
                            drawRoundRect(
                                color = segColor.copy(alpha = 0.28f),
                                topLeft = Offset(left - 1.dp.toPx(), -1.dp.toPx()),
                                size = Size(segWidth + 2.dp.toPx(), size.height + 2.dp.toPx()),
                                cornerRadius = corner,
                            )
                            drawRoundRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(lerp(segColor, Color.White, 0.35f), segColor),
                                ),
                                topLeft = Offset(left, 0f),
                                size = Size(segWidth, size.height),
                                cornerRadius = corner,
                            )
                        } else if (isPeakCell) {
                            drawRoundRect(
                                color = Color(0xFFFFCA28).copy(alpha = 0.85f),
                                topLeft = Offset(left, 0f),
                                size = Size(segWidth, size.height),
                                cornerRadius = corner,
                            )
                        } else {
                            drawRoundRect(
                                color = trackColor,
                                topLeft = Offset(left, 0f),
                                size = Size(segWidth, size.height),
                                cornerRadius = corner,
                            )
                        }
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.LINEAR_BOOST_GAUGE -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_linear_boost"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 6f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (compactMode) liveFormatted else "BOOST OUTPUT  $liveFormatted",
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8.5f else 11f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "$peakFormatted / ${scaleMaxWatts.toInt()}W",
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 10f) * s).sp),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 12f else 18f) * s).dp),
                ) {
                    val barHeight = size.height * 0.68f
                    val topY = (size.height - barHeight) * 0.5f
                    val corner = CornerRadius(barHeight, barHeight)

                    // Sleek capsule track
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, topY),
                        size = Size(size.width, barHeight),
                        cornerRadius = corner,
                    )

                    // Liquid-fill boost gradient bar
                    val fillW = (size.width * animatedFraction).coerceIn(0f, size.width)
                    if (fillW > 2f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = 0.82f),
                                    boostEndColor,
                                    lerp(boostEndColor, Color.White, 0.40f),
                                ),
                                startX = 0f,
                                endX = fillW.coerceAtLeast(4f),
                            ),
                            topLeft = Offset(0f, topY),
                            size = Size(fillW, barHeight),
                            cornerRadius = corner,
                        )
                        // Specular liquid top sheen
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(barHeight * 0.25f, topY + 1.dp.toPx()),
                            size = Size((fillW - barHeight * 0.5f).coerceAtLeast(0f), barHeight * 0.30f),
                            cornerRadius = corner,
                        )
                    }

                    // Peak W pin marker
                    if (peakFraction > 0.04f) {
                        val peakX = (size.width * peakFraction).coerceIn(2.dp.toPx(), size.width - 2.dp.toPx())
                        drawLine(
                            color = Color(0xFFFFCA28),
                            start = Offset(peakX, 0f),
                            end = Offset(peakX, size.height),
                            strokeWidth = if (compactMode) 1.6.dp.toPx() else 2.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        else -> {
            ExtraChargingSpeedMeter(
                style = style,
                animatedFraction = animatedFraction,
                peakFraction = peakFraction,
                scaleMaxWatts = scaleMaxWatts,
                liveFormatted = liveFormatted,
                peakFormatted = peakFormatted,
                accentColor = accentColor,
                boostEndColor = boostEndColor,
                primaryTextColor = primaryTextColor,
                labelColor = labelColor,
                trackColor = trackColor,
                compactMode = compactMode,
                s = s,
                modifier = modifier,
            )
        }
    }
}

/**
 * Miniature preview thumbnail for Design Studio's 12-style Charging Speed Meter selector.
 */
@Composable
fun MiniSpeedMeterThumbnail(
    style: ChargingSpeedMeterStyle,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        ChargingSpeedMeter(
            style = style,
            liveWatts = 24.5f,
            peakWatts = 33.0f,
            isCharging = true,
            accentColor = accentColor,
            compactMode = true,
            onDarkSurface = true,
        )
    }
}
