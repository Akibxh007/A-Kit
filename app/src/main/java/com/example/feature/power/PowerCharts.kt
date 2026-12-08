package com.example.feature.power

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.remember
import com.example.core.safeFinite
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.MonoLabelStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

@Composable
fun ChargingPowerByLevelCard(
    brackets: List<LevelBracketStat>,
    currentLevelPercent: Int,
    currentWatts: Float,
    modifier: Modifier = Modifier,
) {
    val cleanBrackets = remember(brackets) { sanitizeLevelBrackets(brackets) }
    val safeCurrentWatts = currentWatts.safeFinite(0f).coerceIn(0f, 300f)
    val maxBracketWatt = cleanBrackets.maxOfOrNull {
        max(it.avgWatts.safeFinite(0f), it.peakWatts.safeFinite(0f))
    } ?: 0f
    val maxWattScale = max(
        10f,
        max(maxBracketWatt, safeCurrentWatts) * 1.18f,
    ).safeFinite(10f).coerceAtLeast(0.001f)

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("power_level_bar_chart_card"),
        shape = RoundedCornerShape(24.dp),
        accentColor = primaryColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    Text(
                        text = "Charging Power by Level",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Average & peak wattage across SOC brackets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                ) {
                    Text(
                        text = String.format(Locale.US, "MAX %.0fW", maxWattScale),
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            // Animated bar fractions
            val animatedFractions = cleanBrackets.map { b ->
                val rawDisplay = if (b.sampleCount > 0) {
                    b.avgWatts
                } else if (currentLevelPercent in b.minPercent..b.maxPercent) {
                    safeCurrentWatts
                } else {
                    0f
                }
                val displayWatts = rawDisplay.safeFinite(0f).coerceIn(0f, 300f)
                val targetFrac = (displayWatts / maxWattScale.coerceAtLeast(0.001f)).safeFinite(0f).coerceIn(0f, 1f)
                animateFloatAsState(
                    targetValue = targetFrac,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessLow,
                    ),
                    label = "bracket_bar_${b.id}",
                ).value
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (size.width <= 0f || size.height <= 0f || cleanBrackets.isEmpty()) return@Canvas

                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    val gridSteps = 3
                    for (i in 0..gridSteps) {
                        val y = (size.height * (i.toFloat() / gridSteps)).safeFinite(0f).coerceIn(0f, size.height)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = if (i < gridSteps) dashEffect else null,
                        )
                    }

                    val count = cleanBrackets.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.44f).coerceIn(1f, 44.dp.toPx())
                    val topPad = 6.dp.toPx().coerceAtMost(size.height * 0.25f)
                    val usableHeight = (size.height - topPad).coerceAtLeast(1f)
                    val cornerPx = 12.dp.toPx().coerceAtMost(barWidth / 2f)
                    val corner = CornerRadius(cornerPx, cornerPx)

                    cleanBrackets.forEachIndexed { index, bracket ->
                        val centerX = slotWidth * index + slotWidth / 2f
                        val left = (centerX - barWidth / 2f).safeFinite(0f)
                        val isActiveBracket = currentLevelPercent in bracket.minPercent..bracket.maxPercent

                        // Background capsule track
                        drawRoundRect(
                            color = trackColor.copy(alpha = 0.7f),
                            topLeft = Offset(left, topPad),
                            size = Size(barWidth, usableHeight),
                            cornerRadius = corner,
                        )

                        val barFraction = animatedFractions.getOrElse(index) { 0f }.safeFinite(0f).coerceIn(0f, 1f)
                        if (barFraction > 0.01f) {
                            val minBarPx = 10.dp.toPx().coerceAtMost(usableHeight)
                            val barHeight = (usableHeight * barFraction).coerceIn(minBarPx, usableHeight)
                            val topY = (size.height - barHeight).coerceIn(0f, size.height - 1f)
                            if (topY.isFinite() && barHeight.isFinite() && topY < size.height) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = if (isActiveBracket) {
                                            listOf(primaryColor, secondaryColor)
                                        } else {
                                            listOf(
                                                primaryColor.copy(alpha = 0.65f),
                                                primaryColor.copy(alpha = 0.30f),
                                            )
                                        },
                                        startY = topY,
                                        endY = size.height,
                                    ),
                                    topLeft = Offset(left, topY),
                                    size = Size(barWidth, barHeight),
                                    cornerRadius = corner,
                                )
                            }
                        }
                    }
                }
            }

            // Bracket labels & live measured wattages
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                cleanBrackets.forEach { bracket ->
                    val isActive = currentLevelPercent in bracket.minPercent..bracket.maxPercent
                    val displayWatts = if (bracket.sampleCount > 0) {
                        bracket.avgWatts.safeFinite(0f)
                    } else if (isActive) {
                        safeCurrentWatts
                    } else {
                        0f
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = if (displayWatts > 0.05f) {
                                String.format(Locale.US, "%.1fW", displayWatts)
                            } else {
                                "—"
                            },
                            style = MonoLabelStyle.copy(
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            ),
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = bracket.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveThermalSpeedChartCard(
    samples: List<TelemetrySample>,
    tempUnit: TempUnit,
    peakWatts: Float,
    sessionHistory: List<ChargingSessionRecord>,
    onSaveSnapshot: () -> Unit,
    onClearHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var historyExpanded by rememberSaveable { mutableStateOf(false) }
    val use24HourTime = com.example.ui.theme.LocalAKitDesign.current.use24HourTime

    val wattsColor = MaterialTheme.colorScheme.primary
    val tempColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val cleanedSamples = remember(samples) {
        sanitizeTelemetrySamples(samples, maxSamples = 250)
    }
    val safePeakWatts = peakWatts.safeFinite(0f).coerceIn(0f, 300f)

    val latestSample = cleanedSamples.lastOrNull()
    val maxTempC = cleanedSamples.maxOfOrNull { it.tempCelsius }?.safeFinite(0f) ?: 0f

    // Exponential Moving Average (EMA) smoothing + clean downsampled rolling window (max 48 pts)
    val smoothedWatts = remember(cleanedSamples) {
        smoothAndWindowSeries(
            raw = cleanedSamples.map { it.watts },
            maxPoints = 48,
            emaAlpha = 0.28f,
        )
    }
    val smoothedTempsC = remember(cleanedSamples) {
        smoothAndWindowSeries(
            raw = cleanedSamples.map { it.tempCelsius },
            maxPoints = 48,
            emaAlpha = 0.24f,
        )
    }

    val maxWattsInWindow = (smoothedWatts.maxOrNull() ?: (latestSample?.watts ?: 0f)).safeFinite(0f)
    val minWattsInWindow = (smoothedWatts.minOrNull() ?: (latestSample?.watts ?: 0f)).safeFinite(0f)
    val maxTempInWindow = (smoothedTempsC.maxOrNull() ?: (latestSample?.tempCelsius ?: 0f)).safeFinite(0f)
    val minTempInWindow = (smoothedTempsC.minOrNull() ?: (latestSample?.tempCelsius ?: 0f)).safeFinite(0f)

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("power_thermal_speed_line_chart_card"),
        shape = RoundedCornerShape(24.dp),
        accentColor = wattsColor,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 12.dp),
                ) {
                    Text(
                        text = "Live Thermal & Speed Profile",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "EMA-smoothed wattage (W) & cell temperature (${tempUnit.symbol})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                IconButton(
                    onClick = onSaveSnapshot,
                    modifier = Modifier.testTag("save_session_snapshot_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BookmarkAdd,
                        contentDescription = "Save session snapshot",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Legend Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ChartLegendChip(
                    color = wattsColor,
                    label = String.format(
                        Locale.US,
                        "Power: %.1fW (Peak %.1fW)",
                        (latestSample?.watts ?: 0f).safeFinite(0f),
                        safePeakWatts,
                    ),
                )
                ChartLegendChip(
                    color = tempColor,
                    label = "Temp: ${tempUnit.format((latestSample?.tempCelsius ?: 0f).safeFinite(0f))}",
                )
            }

            // Clean Fluid Dual-Curve Bezier Canvas with MAX / MIN corner bounds
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 18.dp, bottom = 18.dp),
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f || !w.isFinite() || !h.isFinite()) return@Canvas

                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                    listOf(0f, h * 0.5f, h).forEach { y ->
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash,
                        )
                    }

                    // Only draw chart curves when >= 2 sanitized samples exist
                    val seriesCount = minOf(smoothedWatts.size, smoothedTempsC.size)
                    if (cleanedSamples.size < 2 || seriesCount < 2) return@Canvas

                    val padY = (h * 0.10f).coerceAtMost(h * 0.25f)
                    val usableH = (h - padY * 2f).coerceAtLeast(1f)

                    val wattsSlice = smoothedWatts.takeLast(seriesCount)
                    val tempsSlice = smoothedTempsC.takeLast(seriesCount)

                    val wMin = (wattsSlice.minOrNull() ?: 0f).safeFinite(0f).coerceAtLeast(0f)
                    val wMax = max(wMin + 2.5f, (wattsSlice.maxOrNull() ?: 5f).safeFinite(5f) * 1.15f)
                    val wSpan = (wMax - wMin).safeFinite(0f).coerceAtLeast(0.001f)

                    val tMin = (tempsSlice.minOrNull() ?: 25f).safeFinite(25f) - 2.5f
                    val tMax = max(tMin + 6f, (tempsSlice.maxOrNull() ?: 35f).safeFinite(35f) + 2.5f)
                    val tSpan = (tMax - tMin).safeFinite(0f).coerceAtLeast(0.001f)

                    val stepX = w / (seriesCount - 1).coerceAtLeast(1)

                    val wattPoints = wattsSlice.mapIndexedNotNull { idx, value ->
                        if (!value.isFinite()) return@mapIndexedNotNull null
                        val normY = ((value - wMin) / wSpan).safeFinite(0f).coerceIn(0f, 1f)
                        val px = (idx * stepX).safeFinite(0f).coerceIn(0f, w)
                        val py = ((h - padY) - (normY * usableH)).safeFinite(h * 0.5f).coerceIn(0f, h)
                        Offset(px, py)
                    }

                    val tempPoints = tempsSlice.mapIndexedNotNull { idx, tempVal ->
                        if (!tempVal.isFinite()) return@mapIndexedNotNull null
                        val normY = ((tempVal - tMin) / tSpan).safeFinite(0f).coerceIn(0f, 1f)
                        val px = (idx * stepX).safeFinite(0f).coerceIn(0f, w)
                        val py = ((h - padY) - (normY * usableH)).safeFinite(h * 0.5f).coerceIn(0f, h)
                        Offset(px, py)
                    }

                    if (wattPoints.size < 2 || tempPoints.size < 2) return@Canvas

                    val wattLinePath = buildSmoothPath(wattPoints)
                    val wattAreaPath = Path().apply {
                        addPath(wattLinePath)
                        lineTo(wattPoints.last().x, h)
                        lineTo(wattPoints.first().x, h)
                        close()
                    }

                    // Subtle vertical gradient fill (0.18 -> 0.0) under primary Power curve
                    drawPath(
                        path = wattAreaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(wattsColor.copy(alpha = 0.18f), Color.Transparent),
                            startY = 0f,
                            endY = h,
                        ),
                    )

                    // Fluid 2.dp cubic Bezier curve for Cell Temperature (°C)
                    val tempPath = buildSmoothPath(tempPoints)
                    drawPath(
                        path = tempPath,
                        color = tempColor.copy(alpha = 0.85f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // Fluid 2.dp cubic Bezier curve for Power (W)
                    drawPath(
                        path = wattLinePath,
                        color = wattsColor,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
                    )

                    // Secondary live temperature endpoint dot
                    val lastTempPt = tempPoints.last()
                    drawCircle(
                        color = tempColor.copy(alpha = 0.25f),
                        radius = 5.5.dp.toPx(),
                        center = lastTempPt,
                    )
                    drawCircle(
                        color = tempColor,
                        radius = 2.8.dp.toPx(),
                        center = lastTempPt,
                    )

                    // Primary live glowing tip indicator at latest Power point
                    val lastWattPt = wattPoints.last()
                    drawCircle(
                        color = wattsColor.copy(alpha = 0.28f),
                        radius = 7.5.dp.toPx(),
                        center = lastWattPt,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.2.dp.toPx(),
                        center = lastWattPt,
                    )
                }

                // Subtle MAX & MIN corner bounds matching Power Source Trend polish
                Text(
                    text = String.format(
                        Locale.US,
                        "MAX %.1fW • %s",
                        maxWattsInWindow,
                        tempUnit.format(maxTempInWindow),
                    ),
                    style = MonoLabelStyle.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.TopEnd),
                )

                Text(
                    text = String.format(
                        Locale.US,
                        "MIN %.1fW • %s",
                        minWattsInWindow,
                        tempUnit.format(minTempInWindow),
                    ),
                    style = MonoLabelStyle.copy(fontSize = androidx.compose.ui.unit.TextUnit(10f, androidx.compose.ui.unit.TextUnitType.Sp)),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
            }

            // Local Session History Toggle Row
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Surface(
                onClick = { historyExpanded = !historyExpanded },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle_session_history_button"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Local Session History (${sessionHistory.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "MAX ${tempUnit.format(maxTempC)}",
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = if (historyExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle session history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            AnimatedVisibility(visible = historyExpanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (sessionHistory.isEmpty()) {
                        Text(
                            text = "No saved sessions yet. Sessions auto-save when unplugging a charger, or tap the bookmark icon above to log a snapshot now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    } else {
                        sessionHistory.take(5).forEach { record ->
                            SessionHistoryRow(
                                record = record,
                                tempUnit = tempUnit,
                                use24HourTime = use24HourTime,
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            Surface(
                                onClick = onClearHistory,
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                                modifier = Modifier.testTag("clear_session_history_button"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = "Clear history",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "Reset Analytics",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(
    record: ChargingSessionRecord,
    tempUnit: TempUnit,
    use24HourTime: Boolean,
) {
    val pattern = if (use24HourTime) "MMM d, HH:mm" else "MMM d, h:mm a"
    val timeLabel = SimpleDateFormat(pattern, Locale.getDefault()).format(Date(record.endedAtMs))
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = "${record.startPercent}% → ${record.endPercent}%${if (record.isDualCell) " (2S)" else ""}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = timeLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = String.format(Locale.US, "Peak %.1fW • Avg %.1fW", record.peakWatts, record.avgWatts),
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "Max ${tempUnit.format(record.maxTempCelsius)}",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
        }
    }
}

@Composable
private fun ChartLegendChip(
    color: Color,
    label: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MonoLabelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Applies an Exponential Moving Average (EMA) low-pass filter and bucket-averages into a
 * clean rolling window of at most [maxPoints] samples so raw 1-second hardware micro-spikes
 * render as fluid, jitter-free cubic Bezier curves.
 */
private fun smoothAndWindowSeries(
    raw: List<Float>,
    maxPoints: Int,
    emaAlpha: Float,
): List<Float> {
    val clean = raw.filter { it.isFinite() }
    if (clean.isEmpty()) return emptyList()
    if (clean.size == 1) return clean

    // 1. Exponential Moving Average pass
    val ema = ArrayList<Float>(clean.size)
    var current = clean.first()
    ema.add(current)
    for (i in 1 until clean.size) {
        current = (emaAlpha * clean[i] + (1f - emaAlpha) * current).let { if (it.isFinite()) it else current }
        ema.add(current)
    }

    // 2. Bucket-average downsampling if exceeding rolling window cap
    val safeMaxPoints = maxPoints.coerceAtLeast(2)
    if (ema.size <= safeMaxPoints) return ema

    val bucketSize = ema.size.toFloat() / safeMaxPoints
    return List(safeMaxPoints) { idx ->
        val start = (idx * bucketSize).toInt().coerceIn(0, ema.lastIndex)
        val end = (((idx + 1) * bucketSize).toInt()).coerceIn(start + 1, ema.size)
        var sum = 0f
        for (j in start until end) {
            sum += ema[j]
        }
        val denom = (end - start).coerceAtLeast(1)
        (sum / denom).let { if (it.isFinite()) it else 0f }
    }
}

private fun buildSmoothPath(points: List<Offset>): Path {
    val path = Path()
    val safePoints = points.filter { it.x.isFinite() && it.y.isFinite() }
    if (safePoints.size < 2) return path
    path.moveTo(safePoints.first().x, safePoints.first().y)
    for (i in 1 until safePoints.size) {
        val prev = safePoints[i - 1]
        val curr = safePoints[i]
        val midX = ((prev.x + curr.x) / 2f).safeFinite(curr.x)
        path.cubicTo(
            midX,
            prev.y,
            midX,
            curr.y,
            curr.x,
            curr.y,
        )
    }
    return path
}
