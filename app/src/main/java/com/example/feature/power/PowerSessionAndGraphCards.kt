package com.example.feature.power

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.safeFinite
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.theme.LocalAKitDesign
import com.example.ui.theme.MonoLabelStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

/**
 * Compact Last Charging Session card shown inside the Power tab.
 * Displays start -> end %, net % gained, duration, average & peak wattage, and peak temperature,
 * along with a 1-tap toggle for the optional post-unplug summary notification.
 */
@Composable
fun LastChargingSessionCard(
    record: ChargingSessionRecord?,
    tempUnit: TempUnit,
    summaryNotificationEnabled: Boolean,
    onToggleSummaryNotification: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val use24HourTime = LocalAKitDesign.current.use24HourTime
    val accent = MaterialTheme.colorScheme.secondary

    LiquidGlassCard(
        shape = RoundedCornerShape(24.dp),
        accentColor = accent,
        modifier = modifier
            .fillMaxWidth()
            .testTag("power_last_session_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Box(
                            modifier = Modifier.size(38.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryChargingFull,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.power_last_session_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val subtitle = if (record != null) {
                            val pattern = if (use24HourTime) "MMM d, HH:mm" else "MMM d, h:mm a"
                            SimpleDateFormat(pattern, Locale.getDefault()).format(Date(record.endedAtMs))
                        } else {
                            stringResource(R.string.power_last_session_empty_sub)
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                IconButton(
                    onClick = { onToggleSummaryNotification(!summaryNotificationEnabled) },
                    modifier = Modifier.testTag("last_session_notif_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (summaryNotificationEnabled) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsOff
                        },
                        contentDescription = stringResource(R.string.power_session_notif_toggle_title),
                        tint = if (summaryNotificationEnabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }

            if (record != null) {
                val gainedPct = (record.endPercent - record.startPercent).coerceAtLeast(0)
                val durationMinutes = ((record.endedAtMs - record.startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()
                val durationStr = formatSessionDuration(durationMinutes)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "${record.startPercent}% → ${record.endPercent}%",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        ) {
                            Text(
                                text = "+$gainedPct%",
                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    Text(
                        text = durationStr,
                        style = MonoLabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SessionMetricTile(
                        label = stringResource(R.string.power_session_avg_power),
                        value = String.format(Locale.US, "%.1f W", record.avgWatts.safeFinite(0f)),
                        modifier = Modifier.weight(1f),
                    )
                    SessionMetricTile(
                        label = stringResource(R.string.power_session_peak_power),
                        value = String.format(Locale.US, "%.1f W", record.peakWatts.safeFinite(0f)),
                        modifier = Modifier.weight(1f),
                    )
                    SessionMetricTile(
                        label = stringResource(R.string.power_session_peak_temp),
                        value = tempUnit.format(record.maxTempCelsius.safeFinite(25f)),
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold, fontSize = 12.5.sp),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private enum class LiveGraphMetric {
    POWER,
    TEMPERATURE,
}

/**
 * Lightweight zero-dependency Jetpack Compose Canvas Live Telemetry Graph card.
 * Displays smooth cubic-bezier curve with vertical gradient fill, dashed gridlines,
 * Min / Peak / Current readouts, and Power (W) / Temp (°C/°F) pill toggle.
 */
@Composable
fun LiveTelemetryGraphCard(
    samples: List<TelemetrySample>,
    currentWatts: Float,
    currentTempC: Float,
    tempUnit: TempUnit,
    modifier: Modifier = Modifier,
) {
    var selectedMetric by rememberSaveable { mutableStateOf(LiveGraphMetric.POWER) }
    val primaryColor = if (selectedMetric == LiveGraphMetric.POWER) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.tertiary
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)

    val cleaned = remember(samples) {
        sanitizeTelemetrySamples(samples, maxSamples = 180)
    }
    val seriesValues = remember(cleaned, selectedMetric, tempUnit) {
        val raw = if (selectedMetric == LiveGraphMetric.POWER) {
            cleaned.map { it.watts.safeFinite(0f) }
        } else {
            cleaned.map { tempUnit.convertValue(it.tempCelsius.safeFinite(25f)) }
        }
        emaSmoothAndCap(raw, maxPoints = 48, alpha = 0.30f)
    }

    val currentVal = if (selectedMetric == LiveGraphMetric.POWER) {
        currentWatts.safeFinite(0f)
    } else {
        tempUnit.convertValue(currentTempC.safeFinite(25f))
    }
    val minVal = (seriesValues.minOrNull() ?: currentVal).safeFinite(currentVal)
    val peakVal = (seriesValues.maxOrNull() ?: currentVal).safeFinite(currentVal)
    val unitSuffix = if (selectedMetric == LiveGraphMetric.POWER) "W" else tempUnit.symbol

    LiquidGlassCard(
        shape = RoundedCornerShape(24.dp),
        accentColor = primaryColor,
        modifier = modifier
            .fillMaxWidth()
            .testTag("power_live_telemetry_graph_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ShowChart,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.power_live_graph_title),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LiquidGlassPill(
                        selected = selectedMetric == LiveGraphMetric.POWER,
                        accentColor = MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        onClick = { selectedMetric = LiveGraphMetric.POWER },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("live_graph_toggle_power"),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = if (selectedMetric == LiveGraphMetric.POWER) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.power_live_graph_power_tab),
                                style = MonoLabelStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selectedMetric == LiveGraphMetric.POWER) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selectedMetric == LiveGraphMetric.POWER) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    LiquidGlassPill(
                        selected = selectedMetric == LiveGraphMetric.TEMPERATURE,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        shape = CircleShape,
                        onClick = { selectedMetric = LiveGraphMetric.TEMPERATURE },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("live_graph_toggle_temp"),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .height(48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Thermostat,
                                contentDescription = null,
                                tint = if (selectedMetric == LiveGraphMetric.TEMPERATURE) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = stringResource(R.string.power_live_graph_temp_tab, tempUnit.symbol),
                                style = MonoLabelStyle.copy(
                                    fontSize = 11.sp,
                                    fontWeight = if (selectedMetric == LiveGraphMetric.TEMPERATURE) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (selectedMetric == LiveGraphMetric.TEMPERATURE) {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }

            // Min / Peak / Current live readout strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SessionMetricTile(
                    label = stringResource(R.string.power_live_graph_min),
                    value = String.format(Locale.US, "%.1f %s", minVal, unitSuffix),
                    modifier = Modifier.weight(1f),
                )
                SessionMetricTile(
                    label = stringResource(R.string.power_live_graph_peak),
                    value = String.format(Locale.US, "%.1f %s", peakVal, unitSuffix),
                    modifier = Modifier.weight(1f),
                )
                SessionMetricTile(
                    label = stringResource(R.string.power_live_graph_current),
                    value = String.format(Locale.US, "%.1f %s", currentVal, unitSuffix),
                    modifier = Modifier.weight(1f),
                )
            }

            // Smooth cubic-bezier live telemetry Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            ) {
                if (seriesValues.size < 2) {
                    Text(
                        text = stringResource(R.string.power_live_graph_collecting),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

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

                        val rawMin = seriesValues.minOrNull() ?: 0f
                        val rawMax = seriesValues.maxOrNull() ?: 1f
                        val minPad = if (selectedMetric == LiveGraphMetric.POWER) 1.5f else 1.2f
                        val yMin = if (selectedMetric == LiveGraphMetric.POWER) {
                            (rawMin - 0.5f).coerceAtLeast(0f)
                        } else {
                            rawMin - minPad
                        }
                        val yMax = max(yMin + minPad * 2f, rawMax + minPad)
                        val span = (yMax - yMin).coerceAtLeast(0.001f)
                        val padY = (h * 0.08f)
                        val usableH = (h - padY * 2f).coerceAtLeast(1f)
                        val stepX = w / (seriesValues.size - 1).coerceAtLeast(1)

                        val pts = seriesValues.mapIndexed { idx, value ->
                            val norm = ((value - yMin) / span).safeFinite(0f).coerceIn(0f, 1f)
                            Offset(
                                x = (idx * stepX).coerceIn(0f, w),
                                y = ((h - padY) - norm * usableH).coerceIn(0f, h),
                            )
                        }

                        val linePath = buildSmoothBezierPath(pts)
                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(pts.last().x, h)
                            lineTo(pts.first().x, h)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                                startY = 0f,
                                endY = h,
                            ),
                        )
                        drawPath(
                            path = linePath,
                            color = primaryColor,
                            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round),
                        )

                        val last = pts.last()
                        drawCircle(
                            color = primaryColor.copy(alpha = 0.28f),
                            radius = 7.dp.toPx(),
                            center = last,
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 3.dp.toPx(),
                            center = last,
                        )
                    }
                }
            }
        }
    }
}

private fun emaSmoothAndCap(raw: List<Float>, maxPoints: Int, alpha: Float): List<Float> {
    val clean = raw.filter { it.isFinite() }
    if (clean.size <= 1) return clean
    val ema = ArrayList<Float>(clean.size)
    var current = clean.first()
    ema.add(current)
    for (i in 1 until clean.size) {
        current = (alpha * clean[i] + (1f - alpha) * current).let { if (it.isFinite()) it else current }
        ema.add(current)
    }
    if (ema.size <= maxPoints) return ema
    val bucketSize = ema.size.toFloat() / maxPoints
    return List(maxPoints) { idx ->
        val start = (idx * bucketSize).toInt().coerceIn(0, ema.lastIndex)
        val end = (((idx + 1) * bucketSize).toInt()).coerceIn(start + 1, ema.size)
        var sum = 0f
        for (j in start until end) sum += ema[j]
        (sum / (end - start).coerceAtLeast(1)).safeFinite(0f)
    }
}

private fun buildSmoothBezierPath(points: List<Offset>): Path {
    val path = Path()
    if (points.size < 2) return path
    path.moveTo(points.first().x, points.first().y)
    for (i in 1 until points.size) {
        val prev = points[i - 1]
        val curr = points[i]
        val midX = (prev.x + curr.x) / 2f
        path.cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
    }
    return path
}
