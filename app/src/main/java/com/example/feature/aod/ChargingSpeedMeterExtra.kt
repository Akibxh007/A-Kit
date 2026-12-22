package com.example.feature.aod

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.ChargingSpeedMeterStyle
import com.example.ui.theme.MonoLabelStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders the 9 additional Charging Speed Meter styles (4–12), keeping [ChargingSpeedMeter.kt]
 * crisp, modular, and optimized for minimal recomposition during 1-second telemetry ticks.
 */
@Composable
internal fun ExtraChargingSpeedMeter(
    style: ChargingSpeedMeterStyle,
    animatedFraction: Float,
    peakFraction: Float,
    scaleMaxWatts: Float,
    liveFormatted: String,
    peakFormatted: String,
    accentColor: Color,
    boostEndColor: Color,
    primaryTextColor: Color,
    labelColor: Color,
    trackColor: Color,
    compactMode: Boolean,
    s: Float,
    modifier: Modifier = Modifier,
) {
    val peakGold = Color(0xFFFFCA28)

    when (style) {
        ChargingSpeedMeterStyle.LIQUID_CAPSULE_PILL -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_liquid_capsule"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 6f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 9f else 12f) * s).sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 16f else 26f) * s).dp),
                ) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = trackColor, size = size, cornerRadius = corner)
                    drawRoundRect(
                        color = accentColor.copy(alpha = 0.25f),
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    val inset = 2.dp.toPx()
                    val innerW = (size.width - inset * 2f).coerceAtLeast(1f)
                    val innerH = (size.height - inset * 2f).coerceAtLeast(1f)
                    val fillW = (innerW * animatedFraction).coerceIn(0f, innerW)
                    if (fillW > 2f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accentColor, boostEndColor, lerp(accentColor, Color.White, 0.35f)),
                                startX = inset,
                                endX = inset + fillW,
                            ),
                            topLeft = Offset(inset, inset),
                            size = Size(fillW, innerH),
                            cornerRadius = CornerRadius(innerH / 2f, innerH / 2f),
                        )
                        // Liquid meniscus gloss reflection
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.32f),
                            topLeft = Offset(inset + innerH * 0.2f, inset + 1.5.dp.toPx()),
                            size = Size((fillW - innerH * 0.4f).coerceAtLeast(0f), innerH * 0.28f),
                            cornerRadius = CornerRadius(innerH, innerH),
                        )
                    }
                    if (peakFraction > 0.05f) {
                        val px = inset + innerW * peakFraction
                        drawCircle(
                            color = peakGold,
                            radius = if (compactMode) 2.2.dp.toPx() else 3.2.dp.toPx(),
                            center = Offset(px.coerceIn(inset + 3f, size.width - inset - 3f), size.height / 2f),
                        )
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.SEGMENTED_LED_MATRIX -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_led_matrix"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 5f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = if (compactMode) liveFormatted else "LED MATRIX • $liveFormatted",
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8.5f else 10.5f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 15f else 24f) * s).dp),
                ) {
                    val cols = if (compactMode) 16 else 22
                    val rows = 3
                    val gap = if (compactMode) 2.dp.toPx() else 2.8.dp.toPx()
                    val cellW = ((size.width - gap * (cols - 1)) / cols).coerceAtLeast(2f)
                    val cellH = ((size.height - gap * (rows - 1)) / rows).coerceAtLeast(2f)
                    val litCols = (animatedFraction * cols).toInt().coerceIn(0, cols)
                    val peakCol = ((peakFraction * cols).toInt() - 1).coerceIn(0, cols - 1)
                    val radius = minOf(cellW, cellH) * 0.45f

                    for (c in 0 until cols) {
                        val t = c.toFloat() / (cols - 1).coerceAtLeast(1)
                        val colColor = when {
                            t > 0.8f -> lerp(accentColor, Color(0xFFFF7043), 0.6f)
                            t > 0.5f -> boostEndColor
                            else -> accentColor
                        }
                        for (r in 0 until rows) {
                            val left = c * (cellW + gap)
                            val top = r * (cellH + gap)
                            val color = when {
                                c < litCols -> if (r == 0) lerp(colColor, Color.White, 0.25f) else colColor
                                peakFraction > 0.05f && c == peakCol -> peakGold.copy(alpha = 0.78f)
                                else -> trackColor
                            }
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(left, top),
                                size = Size(cellW, cellH),
                                cornerRadius = CornerRadius(radius, radius),
                            )
                        }
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.DUAL_PEAK_LIVE_TRACK -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_dual_track"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 6f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "LIVE $liveFormatted",
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8f else 10.5f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8f else 10.5f) * s).sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        color = peakGold,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 14f else 22f) * s).dp),
                ) {
                    val trackH = (size.height * 0.36f).coerceAtLeast(3f)
                    val corner = CornerRadius(trackH, trackH)
                    // Top Live Track
                    drawRoundRect(color = trackColor, size = Size(size.width, trackH), cornerRadius = corner)
                    val liveW = (size.width * animatedFraction).coerceIn(0f, size.width)
                    if (liveW > 1f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(accentColor, boostEndColor)),
                            size = Size(liveW, trackH),
                            cornerRadius = corner,
                        )
                    }
                    // Bottom Peak Track
                    val y2 = size.height - trackH
                    drawRoundRect(
                        color = trackColor,
                        topLeft = Offset(0f, y2),
                        size = Size(size.width, trackH),
                        cornerRadius = corner,
                    )
                    val peakW = (size.width * peakFraction).coerceIn(0f, size.width)
                    if (peakW > 1f) {
                        drawRoundRect(
                            color = peakGold.copy(alpha = 0.85f),
                            topLeft = Offset(0f, y2),
                            size = Size(peakW, trackH),
                            cornerRadius = corner,
                        )
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.MINIMALIST_TYPO_READOUT -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_minimal_typo"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 2f else 5f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 14f else 24f) * s).sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.5).sp,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "$peakFormatted • ${scaleMaxWatts.toInt()}W",
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 3f else 4f) * s).dp),
                ) {
                    drawLine(
                        color = trackColor,
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round,
                    )
                    val endX = (size.width * animatedFraction).coerceIn(0f, size.width)
                    if (endX > 1f) {
                        drawLine(
                            color = accentColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(endX, size.height / 2f),
                            strokeWidth = size.height,
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.ARC_SPEEDOMETER_PRO -> {
            val canvasHeight = ((if (compactMode) 48f else 84f) * s).dp
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .height(canvasHeight)
                    .testTag("charging_speed_meter_arc_pro"),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 4f || h <= 4f) return@Canvas
                    val strokePx = if (compactMode) 5.dp.toPx() else 8.dp.toPx()
                    val rOuter = minOf(w * 0.42f, h - strokePx * 1.1f).coerceAtLeast(10f)
                    val rInner = (rOuter - strokePx * 1.55f).coerceAtLeast(6f)
                    val center = Offset(w * 0.5f, h - strokePx * 0.6f)
                    val startAngle = 180f
                    val sweep = 180f

                    // Outer track + sweep
                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - rOuter, center.y - rOuter),
                        size = Size(rOuter * 2f, rOuter * 2f),
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    val activeSweep = sweep * animatedFraction
                    if (activeSweep > 0.5f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(accentColor, boostEndColor, lerp(accentColor, Color.White, 0.45f), accentColor),
                                center = center,
                            ),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = Offset(center.x - rOuter, center.y - rOuter),
                            size = Size(rOuter * 2f, rOuter * 2f),
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                        // Glowing leading orb
                        val tipRad = ((startAngle + activeSweep) * PI / 180.0).toFloat()
                        val tipCenter = Offset(center.x + rOuter * cos(tipRad), center.y + rOuter * sin(tipRad))
                        drawCircle(color = accentColor.copy(alpha = 0.4f), radius = strokePx * 1.1f, center = tipCenter)
                        drawCircle(color = Color.White, radius = strokePx * 0.4f, center = tipCenter)
                    }
                    // Inner peak reference arc
                    drawArc(
                        color = peakGold.copy(alpha = 0.25f),
                        startAngle = startAngle,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(center.x - rInner, center.y - rInner),
                        size = Size(rInner * 2f, rInner * 2f),
                        style = Stroke(width = strokePx * 0.35f, cap = StrokeCap.Round),
                    )
                    if (peakFraction > 0.04f) {
                        drawArc(
                            color = peakGold,
                            startAngle = startAngle,
                            sweepAngle = sweep * peakFraction,
                            useCenter = false,
                            topLeft = Offset(center.x - rInner, center.y - rInner),
                            size = Size(rInner * 2f, rInner * 2f),
                            style = Stroke(width = strokePx * 0.42f, cap = StrokeCap.Round),
                        )
                    }
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(bottom = if (compactMode) 4.dp else 10.dp),
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 9.5f else 14f) * s).sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (!compactMode) {
                        Text(
                            text = peakFormatted,
                            style = MonoLabelStyle.copy(fontSize = (9f * s).sp),
                            color = peakGold,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.STEPPED_BLOCK_METER -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_stepped_block"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 5f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 9f else 11.5f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = accentColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 18f else 28f) * s).dp),
                ) {
                    val bars = if (compactMode) 10 else 14
                    val gap = if (compactMode) 3.dp.toPx() else 4.dp.toPx()
                    val bw = ((size.width - gap * (bars - 1)) / bars).coerceAtLeast(3f)
                    val litBars = (animatedFraction * bars).toInt().coerceIn(0, bars)
                    val peakBar = ((peakFraction * bars).toInt() - 1).coerceIn(0, bars - 1)
                    for (i in 0 until bars) {
                        val frac = (i + 1).toFloat() / bars
                        val bh = size.height * (0.28f + 0.72f * frac)
                        val left = i * (bw + gap)
                        val top = size.height - bh
                        val color = when {
                            i < litBars -> lerp(accentColor, boostEndColor, frac)
                            peakFraction > 0.05f && i == peakBar -> peakGold
                            else -> trackColor
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left, top),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                        )
                    }
                }
            }
        }

        ChargingSpeedMeterStyle.HORIZON_GLOW_BAR -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_horizon_glow"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 3f else 6f) * s).dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8.5f else 11.5f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = peakFormatted,
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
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
                    val midX = size.width / 2f
                    val midY = size.height / 2f
                    val lineH = if (compactMode) 3.dp.toPx() else 4.5.dp.toPx()
                    drawLine(
                        color = trackColor,
                        start = Offset(0f, midY),
                        end = Offset(size.width, midY),
                        strokeWidth = lineH,
                        cap = StrokeCap.Round,
                    )
                    val halfSpan = midX * animatedFraction
                    if (halfSpan > 1f) {
                        // Outer soft glow beam
                        drawLine(
                            color = accentColor.copy(alpha = 0.30f),
                            start = Offset(midX - halfSpan, midY),
                            end = Offset(midX + halfSpan, midY),
                            strokeWidth = lineH * 3.0f,
                            cap = StrokeCap.Round,
                        )
                        // Sharp bright core
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(accentColor, Color.White, boostEndColor, Color.White, accentColor),
                                startX = midX - halfSpan,
                                endX = midX + halfSpan,
                            ),
                            start = Offset(midX - halfSpan, midY),
                            end = Offset(midX + halfSpan, midY),
                            strokeWidth = lineH,
                            cap = StrokeCap.Round,
                        )
                    }
                    drawCircle(color = Color.White, radius = lineH * 0.65f, center = Offset(midX, midY))
                }
            }
        }

        ChargingSpeedMeterStyle.COMPACT_PILL_METER -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(trackColor.copy(alpha = 0.72f))
                    .border(1.dp, accentColor.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = if (compactMode) 8.dp else 12.dp, vertical = if (compactMode) 5.dp else 8.dp)
                    .testTag("charging_speed_meter_compact_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = liveFormatted,
                    style = MonoLabelStyle.copy(
                        fontSize = ((if (compactMode) 8.5f else 11.5f) * s).sp,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = accentColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(((if (compactMode) 6f else 8f) * s).dp),
                ) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = Color.Black.copy(alpha = 0.35f), size = size, cornerRadius = corner)
                    val fw = (size.width * animatedFraction).coerceIn(0f, size.width)
                    if (fw > 1f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(listOf(accentColor, boostEndColor)),
                            size = Size(fw, size.height),
                            cornerRadius = corner,
                        )
                    }
                }
                Text(
                    text = "${(animatedFraction * 100).toInt()}%",
                    style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                    color = primaryTextColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        ChargingSpeedMeterStyle.PRECISION_SCALE_GAUGE -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .testTag("charging_speed_meter_precision_scale"),
                verticalArrangement = Arrangement.spacedBy(((if (compactMode) 2f else 5f) * s).dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = liveFormatted,
                        style = MonoLabelStyle.copy(
                            fontSize = ((if (compactMode) 8.5f else 11.5f) * s).sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = primaryTextColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                    Text(
                        text = "0 — ${scaleMaxWatts.toInt()}W",
                        style = MonoLabelStyle.copy(fontSize = ((if (compactMode) 7.5f else 9.5f) * s).sp),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(((if (compactMode) 18f else 26f) * s).dp),
                ) {
                    val ticks = if (compactMode) 16 else 25
                    val baseY = size.height * 0.72f
                    drawLine(
                        color = trackColor,
                        start = Offset(0f, baseY),
                        end = Offset(size.width, baseY),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                    for (i in 0 until ticks) {
                        val t = i.toFloat() / (ticks - 1)
                        val x = size.width * t
                        val isMajor = i % 4 == 0
                        val tickH = if (isMajor) size.height * 0.45f else size.height * 0.24f
                        val lit = t <= animatedFraction + 0.01f
                        drawLine(
                            color = if (lit) accentColor else labelColor.copy(alpha = 0.35f),
                            start = Offset(x, baseY - tickH),
                            end = Offset(x, baseY),
                            strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                    // Peak diamond/tick
                    if (peakFraction > 0.04f) {
                        val px = (size.width * peakFraction).coerceIn(2f, size.width - 2f)
                        drawLine(
                            color = peakGold,
                            start = Offset(px, 0f),
                            end = Offset(px, size.height),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                    // Sliding cursor marker
                    val cx = (size.width * animatedFraction).coerceIn(3.dp.toPx(), size.width - 3.dp.toPx())
                    drawLine(
                        color = Color.White,
                        start = Offset(cx, size.height * 0.06f),
                        end = Offset(cx, size.height * 0.94f),
                        strokeWidth = 2.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = accentColor,
                        radius = if (compactMode) 3.dp.toPx() else 4.dp.toPx(),
                        center = Offset(cx, baseY),
                    )
                }
            }
        }

        else -> Unit
    }
}
