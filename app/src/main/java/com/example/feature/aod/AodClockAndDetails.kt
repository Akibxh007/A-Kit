package com.example.feature.aod

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AodDateFormatOption
import com.example.data.AodMetricSlot
import com.example.data.BatteryDetailsCardStyle
import com.example.data.ClockNumberStyle
import com.example.feature.power.PowerTelemetryState
import com.example.ui.theme.AbrilFatfaceFontFamily
import com.example.ui.theme.BodoniModaFontFamily
import com.example.ui.theme.CleanDateSansFontFamily
import com.example.ui.theme.FredokaFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.JostFontFamily
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MontserratAlternatesFontFamily
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.RobotoCondensedFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StardosStencilFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class ResolvedAodMetric(
    val slot: AodMetricSlot,
    val label: String,
    val value: String,
    val icon: ImageVector,
)

fun formatClockTime(use24Hour: Boolean, date: Date = Date()): String {
    val pattern = if (use24Hour) "HH:mm" else "h:mm"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(date)
}

fun formatScheduleMinutes(minutesFromMidnight: Int, use24Hour: Boolean): String {
    val clamped = minutesFromMidnight.coerceIn(0, 1439)
    val hour24 = clamped / 60
    val minute = clamped % 60
    return if (use24Hour) {
        String.format(Locale.US, "%02d:%02d", hour24, minute)
    } else {
        val amPm = if (hour24 < 12) "AM" else "PM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        String.format(Locale.US, "%d:%02d %s", hour12, minute, amPm)
    }
}

fun clockFontFamilyFor(style: ClockNumberStyle): FontFamily = when (style) {
    ClockNumberStyle.MINIMAL_DIGITAL -> InterFontFamily
    ClockNumberStyle.BOLD_STACKED -> OutfitFontFamily
    ClockNumberStyle.RETRO_FLIP -> RobotoCondensedFontFamily
    ClockNumberStyle.ANALOG_HYBRID -> SpaceGroteskFontFamily
    ClockNumberStyle.OFF -> MontserratAlternatesFontFamily
    ClockNumberStyle.EDITORIAL_SERIF -> BodoniModaFontFamily
    ClockNumberStyle.MONTSERRAT_BOLD -> MontserratAlternatesFontFamily
    ClockNumberStyle.SLIM_LIGHT_MODERN -> JostFontFamily
    ClockNumberStyle.RETRO_STENCIL -> StardosStencilFontFamily
    ClockNumberStyle.OUTLINE_DIGITAL -> MontserratAlternatesFontFamily
    ClockNumberStyle.EDITORIAL_DECORATIVE_SERIF -> AbrilFatfaceFontFamily
    ClockNumberStyle.BOLD_ROUNDED_SANS -> FredokaFontFamily
    ClockNumberStyle.GEOMETRIC_TECH_BLOCK -> OrbitronFontFamily
}

@Composable
fun buildClockTextStyle(
    style: ClockNumberStyle,
    fontSize: TextUnit,
    strokeWidthDp: Dp = 2.dp,
): TextStyle {
    val density = LocalDensity.current
    val strokePx = with(density) { strokeWidthDp.toPx() }
    return when (style) {
        ClockNumberStyle.MINIMAL_DIGITAL -> TextStyle(
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Light,
            fontSize = fontSize,
            letterSpacing = (-1.0).sp,
        )
        ClockNumberStyle.BOLD_STACKED -> TextStyle(
            fontFamily = OutfitFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = (-1.5).sp,
        )
        ClockNumberStyle.RETRO_FLIP -> TextStyle(
            fontFamily = RobotoCondensedFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = 0.5.sp,
        )
        ClockNumberStyle.ANALOG_HYBRID -> TextStyle(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = 0.8.sp,
        )
        ClockNumberStyle.OFF -> TextStyle(
            fontFamily = MontserratAlternatesFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
        )
        ClockNumberStyle.EDITORIAL_SERIF -> TextStyle(
            fontFamily = BodoniModaFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = (-1.2).sp,
        )
        ClockNumberStyle.MONTSERRAT_BOLD -> TextStyle(
            fontFamily = MontserratAlternatesFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = (-1.5).sp,
        )
        ClockNumberStyle.SLIM_LIGHT_MODERN -> TextStyle(
            fontFamily = JostFontFamily,
            fontWeight = FontWeight.ExtraLight,
            fontSize = fontSize,
            letterSpacing = 2.sp,
        )
        ClockNumberStyle.RETRO_STENCIL -> TextStyle(
            fontFamily = StardosStencilFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = 0.8.sp,
        )
        ClockNumberStyle.OUTLINE_DIGITAL -> TextStyle(
            fontFamily = MontserratAlternatesFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = 1.6.sp,
            drawStyle = Stroke(width = strokePx, join = StrokeJoin.Round),
        )
        ClockNumberStyle.EDITORIAL_DECORATIVE_SERIF -> TextStyle(
            fontFamily = AbrilFatfaceFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = fontSize,
            letterSpacing = (-2.0).sp,
        )
        ClockNumberStyle.BOLD_ROUNDED_SANS -> TextStyle(
            fontFamily = FredokaFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = (-0.6).sp,
        )
        ClockNumberStyle.GEOMETRIC_TECH_BLOCK -> TextStyle(
            fontFamily = OrbitronFontFamily,
            fontWeight = FontWeight.ExtraBold,
            fontSize = fontSize,
            letterSpacing = 1.6.sp,
        )
    }
}

private fun splitHourMinute(timeText: String): Pair<String, String> {
    val parts = timeText.trim().split(":")
    val hour = parts.getOrNull(0)?.padStart(2, '0') ?: "12"
    val minute = parts.getOrNull(1)?.take(2)?.padStart(2, '0') ?: "00"
    return hour to minute
}

/**
 * Shared digit renderer supporting all 13 [ClockNumberStyle]s including Minimal Digital,
 * Bold Stacked, Retro Flip, Analog Hybrid, ornate vintage display serif, and hollow outlines.
 */
@Composable
fun StyledClockDigitsText(
    clockStyle: ClockNumberStyle,
    timeText: String,
    fontSize: TextUnit,
    strokeWidthDp: Dp,
    primaryColor: Color,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val compact = fontSize.value <= 42f
    val (hourStr, minStr) = splitHourMinute(timeText)
    val baseStyle = buildClockTextStyle(
        style = clockStyle,
        fontSize = fontSize,
        strokeWidthDp = strokeWidthDp,
    )

    when (clockStyle) {
        ClockNumberStyle.MINIMAL_DIGITAL -> {
            val annotated = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = primaryColor)) {
                    append(timeText.substringBefore(":"))
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Light, color = accent)) {
                    append(":")
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Light, color = primaryColor.copy(alpha = 0.88f))) {
                    append(timeText.substringAfter(":", "00"))
                }
            }
            Text(
                text = annotated,
                style = baseStyle,
                maxLines = 1,
                softWrap = false,
                modifier = modifier,
            )
        }

        ClockNumberStyle.BOLD_STACKED -> {
            val lineSize = (fontSize.value * (if (compact) 0.72f else 0.78f)).sp
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compact) (-6).dp else (-12).dp),
            ) {
                Text(
                    text = hourStr,
                    style = baseStyle.copy(
                        fontSize = lineSize,
                        lineHeight = lineSize,
                        fontWeight = FontWeight.ExtraBold,
                    ),
                    color = primaryColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = minStr,
                    style = baseStyle.copy(
                        fontSize = lineSize,
                        lineHeight = lineSize,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = accent,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        ClockNumberStyle.RETRO_FLIP -> {
            val fs = fontSize.value
            val tileSize = (fs * 0.84f).sp
            val tileW = (fs * 1.24f).dp
            val tileH = (fs * 1.18f).dp
            val corner = (fs * 0.22f).dp
            val gap = (fs * 0.14f).dp

            Row(
                modifier = modifier,
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RetroFlipCardTile(
                    digits = hourStr,
                    textSize = tileSize,
                    tileWidth = tileW,
                    tileHeight = tileH,
                    cornerRadius = corner,
                    primaryColor = primaryColor,
                    accent = accent,
                )
                Text(
                    text = ":",
                    style = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = (fs * 0.56f).sp,
                    ),
                    color = accent.copy(alpha = 0.85f),
                )
                RetroFlipCardTile(
                    digits = minStr,
                    textSize = tileSize,
                    tileWidth = tileW,
                    tileHeight = tileH,
                    cornerRadius = corner,
                    primaryColor = primaryColor,
                    accent = accent,
                )
            }
        }

        ClockNumberStyle.ANALOG_HYBRID -> {
            val fs = fontSize.value
            val dialSize = (fs * 1.60f).dp
            val hourVal = hourStr.toIntOrNull()?.coerceIn(0, 23) ?: 12
            val minVal = minStr.toIntOrNull()?.coerceIn(0, 59) ?: 0
            Column(
                modifier = modifier,
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((fs * 0.12f).dp),
            ) {
                Canvas(modifier = Modifier.size(dialSize)) {
                    val r = size.minDimension * 0.46f
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)

                    // Subtle glowing outer dial ring
                    drawCircle(
                        color = accent.copy(alpha = 0.14f),
                        radius = r,
                        center = c,
                        style = Stroke(width = if (compact) 2.5.dp.toPx() else 4.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.24f),
                        radius = r,
                        center = c,
                        style = Stroke(width = if (compact) 1.dp.toPx() else 1.5.dp.toPx()),
                    )

                    // 12 precision hour ticks
                    for (i in 0 until 12) {
                        val rad = ((i * 30f - 90f) * PI / 180.0).toFloat()
                        val cardinal = i % 3 == 0
                        val inner = r * (if (cardinal) 0.76f else 0.85f)
                        val outer = r * 0.94f
                        drawLine(
                            color = if (cardinal) accent else Color.White.copy(alpha = 0.42f),
                            start = Offset(c.x + inner * cos(rad), c.y + inner * sin(rad)),
                            end = Offset(c.x + outer * cos(rad), c.y + outer * sin(rad)),
                            strokeWidth = if (cardinal) (if (compact) 1.6.dp.toPx() else 2.6.dp.toPx()) else 1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    // Hour hand
                    val hourDeg = ((hourVal % 12) + minVal / 60f) * 30f - 90f
                    val hourRad = (hourDeg * PI / 180.0).toFloat()
                    drawLine(
                        color = primaryColor,
                        start = c,
                        end = Offset(c.x + r * 0.50f * cos(hourRad), c.y + r * 0.50f * sin(hourRad)),
                        strokeWidth = if (compact) 2.dp.toPx() else 3.6.dp.toPx(),
                        cap = StrokeCap.Round,
                    )

                    // Minute hand
                    val minDeg = minVal * 6f - 90f
                    val minRad = (minDeg * PI / 180.0).toFloat()
                    drawLine(
                        color = accent,
                        start = c,
                        end = Offset(c.x + r * 0.72f * cos(minRad), c.y + r * 0.72f * sin(minRad)),
                        strokeWidth = if (compact) 1.4.dp.toPx() else 2.4.dp.toPx(),
                        cap = StrokeCap.Round,
                    )

                    // Center jewel hub
                    drawCircle(color = accent, radius = if (compact) 2.2.dp.toPx() else 4.dp.toPx(), center = c)
                    drawCircle(color = Color.White, radius = if (compact) 1.dp.toPx() else 1.8.dp.toPx(), center = c)
                }

                Text(
                    text = timeText,
                    style = baseStyle.copy(
                        fontSize = (fontSize.value * 0.34f).sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    color = primaryColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        ClockNumberStyle.EDITORIAL_DECORATIVE_SERIF -> {
            val density = LocalDensity.current
            val inlineStrokePx = with(density) { (strokeWidthDp * 0.42f).toPx() }
            val outerHaloPx = with(density) { (strokeWidthDp * 0.85f).toPx() }
            Box(
                modifier = modifier,
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = timeText,
                    style = baseStyle.copy(
                        drawStyle = Stroke(width = outerHaloPx, join = StrokeJoin.Round),
                    ),
                    color = accent.copy(alpha = 0.16f),
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = timeText,
                    style = baseStyle,
                    color = primaryColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = timeText,
                    style = baseStyle.copy(
                        drawStyle = Stroke(width = inlineStrokePx, join = StrokeJoin.Miter),
                    ),
                    color = Color(0xFF060C0F).copy(alpha = 0.48f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        else -> {
            Text(
                text = timeText,
                style = baseStyle,
                color = if (clockStyle == ClockNumberStyle.OUTLINE_DIGITAL) accent else primaryColor,
                maxLines = 1,
                softWrap = false,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun RetroFlipCardTile(
    digits: String,
    textSize: TextUnit,
    tileWidth: Dp,
    tileHeight: Dp,
    cornerRadius: Dp,
    primaryColor: Color,
    accent: Color,
) {
    Box(
        modifier = Modifier
            .width(tileWidth)
            .height(tileHeight)
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1B232D), Color(0xFF10151C)),
                ),
            )
            .border(
                width = 1.dp,
                color = accent.copy(alpha = 0.34f),
                shape = RoundedCornerShape(cornerRadius),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = digits,
            style = TextStyle(
                fontFamily = RobotoCondensedFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = textSize,
                letterSpacing = 0.5.sp,
            ),
            color = primaryColor,
            maxLines = 1,
            softWrap = false,
        )
        // Center mechanical split-flap hinge line
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height((tileHeight * 0.020f).coerceAtLeast(1.4.dp))
                .background(Color.Black.copy(alpha = 0.78f))
                .align(Alignment.Center),
        )
    }
}

/**
 * Renders the AOD Clock & Date header in any of the 13 [ClockNumberStyle]s for both
 * Full-Screen AOD and the Live Phone Mockup.
 */
@Composable
fun AodClockDisplay(
    clockStyle: ClockNumberStyle,
    timeText: String,
    dateText: String,
    accent: Color,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    scaleFactor: Float = 1f,
) {
    if (clockStyle == ClockNumberStyle.OFF) {
        return
    }
    val s = scaleFactor.coerceIn(0.85f, 2.4f)
    val baseClockSize = when (clockStyle) {
        ClockNumberStyle.GEOMETRIC_TECH_BLOCK -> if (compactMode) 30f else 66f
        ClockNumberStyle.EDITORIAL_DECORATIVE_SERIF -> if (compactMode) 39f else 88f
        ClockNumberStyle.BOLD_STACKED -> if (compactMode) 34f else 74f
        ClockNumberStyle.RETRO_FLIP -> if (compactMode) 30f else 64f
        ClockNumberStyle.ANALOG_HYBRID -> if (compactMode) 30f else 64f
        else -> if (compactMode) 36f else 78f
    }
    val clockSize = (baseClockSize * s).sp
    val strokeDp = ((if (compactMode) 1.2f else 2.2f) * s).dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(((if (compactMode) 2f else 6f) * s).dp),
    ) {
        StyledClockDigitsText(
            clockStyle = clockStyle,
            timeText = timeText,
            fontSize = clockSize,
            strokeWidthDp = strokeDp,
            primaryColor = Color(0xFFF6F9FD),
            accent = accent,
            modifier = Modifier.testTag("aod_clock_text"),
        )
        Text(
            text = dateText,
            style = TextStyle(
                fontFamily = CleanDateSansFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = ((if (compactMode) 9.5f else 16f) * s).sp,
                letterSpacing = ((if (compactMode) 0.3f else 0.4f) * s).sp,
            ),
            color = Color(0xFF8C9BAC),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.testTag("aod_date_text"),
        )
    }
}

fun resolveAodMetrics(
    slots: List<AodMetricSlot>,
    state: PowerTelemetryState,
): List<ResolvedAodMetric> {
    val activeSlots = if (slots.size == 3) slots else AodMetricSlot.DEFAULT_THREE
    return activeSlots.map { slot ->
        when (slot) {
            AodMetricSlot.TEMP -> ResolvedAodMetric(
                slot = slot,
                label = "TEMP",
                value = if (state.hasLiveReading) state.settings.tempUnit.format(state.temperatureCelsius) else "36.8°C",
                icon = Icons.Rounded.Thermostat,
            )
            AodMetricSlot.VOLTAGE -> ResolvedAodMetric(
                slot = slot,
                label = "VOLTAGE",
                value = if (state.hasLiveReading) {
                    String.format(Locale.US, "%.3f V", state.rawVoltageMv / 1000f)
                } else {
                    "3.702 V"
                },
                icon = Icons.Rounded.ElectricBolt,
            )
            AodMetricSlot.ESTIMATE -> ResolvedAodMetric(
                slot = slot,
                label = "ESTIMATE",
                value = if (state.hasLiveReading) state.estimatedTimeShort else "24 min",
                icon = Icons.Rounded.Schedule,
            )
            AodMetricSlot.CURRENT -> ResolvedAodMetric(
                slot = slot,
                label = "CURRENT",
                value = if (state.hasLiveReading) {
                    val sign = if (state.currentNowMa >= 0) "+" else ""
                    "$sign${state.currentNowMa} mA"
                } else {
                    "+3820 mA"
                },
                icon = Icons.Rounded.Speed,
            )
            AodMetricSlot.WATTAGE -> ResolvedAodMetric(
                slot = slot,
                label = "WATTAGE",
                value = if (state.hasLiveReading) {
                    String.format(Locale.US, "%.1f W", state.wattage)
                } else {
                    "18.5 W"
                },
                icon = Icons.Rounded.Bolt,
            )
            AodMetricSlot.HEALTH -> ResolvedAodMetric(
                slot = slot,
                label = "HEALTH",
                value = if (state.hasLiveReading) {
                    "${state.healthEstimatePercent}%"
                } else {
                    "98%"
                },
                icon = Icons.Rounded.FavoriteBorder,
            )
        }
    }
}

/**
 * Renders the 3 chosen Battery Details metrics in all 4 AmpereFlow card layouts:
 * 1. [BatteryDetailsCardStyle.OUTLINED_CARDS]
 * 2. [BatteryDetailsCardStyle.MINIMAL_BORDERLESS]
 * 3. [BatteryDetailsCardStyle.FILLED_DARK_PILLS]
 * 4. [BatteryDetailsCardStyle.COMPACT_SINGLE_BAR]
 */
@Composable
fun AodBatteryDetailsRow(
    style: BatteryDetailsCardStyle,
    metrics: List<ResolvedAodMetric>,
    accent: Color,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    scaleFactor: Float = 1f,
) {
    val safeMetrics = metrics.take(3)
    if (safeMetrics.isEmpty()) return

    val s = scaleFactor.coerceIn(0.85f, 1.75f)
    val iconSize = ((if (compactMode) 11f else 17f) * s).dp
    val valueSize = ((if (compactMode) 9.5f else 14.5f) * s).sp
    val labelSize = ((if (compactMode) 7f else 10f) * s).sp

    when (style) {
        BatteryDetailsCardStyle.OUTLINED_CARDS -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(((if (compactMode) 5f else 10f) * s).dp),
            ) {
                safeMetrics.forEach { metric ->
                    Surface(
                        shape = RoundedCornerShape(((if (compactMode) 10f else 16f) * s).dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, Color(0xFF1F2730)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = ((if (compactMode) 4f else 8f) * s).dp,
                                    vertical = ((if (compactMode) 6f else 12f) * s).dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(((if (compactMode) 2f else 5f) * s).dp),
                        ) {
                            Icon(
                                imageVector = metric.icon,
                                contentDescription = metric.label,
                                tint = accent,
                                modifier = Modifier.size(iconSize),
                            )
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = valueSize,
                                ),
                                color = Color(0xFFF3F6FA),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.label,
                                style = MonoLabelStyle.copy(
                                    fontSize = labelSize,
                                    letterSpacing = if (compactMode) 0.4.sp else 0.8.sp,
                                ),
                                color = Color(0xFF7B8A9B),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        BatteryDetailsCardStyle.MINIMAL_BORDERLESS -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(vertical = if (compactMode) 4.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                safeMetrics.forEachIndexed { idx, metric ->
                    if (idx > 0) {
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(if (compactMode) 24.dp else 38.dp)
                                .background(Color(0xFF202933)),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = if (compactMode) 3.dp else 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(if (compactMode) 1.5.dp else 4.dp),
                    ) {
                        Icon(
                            imageVector = metric.icon,
                            contentDescription = metric.label,
                            tint = accent.copy(alpha = 0.85f),
                            modifier = Modifier.size(iconSize),
                        )
                        Text(
                            text = metric.value,
                            style = TextStyle(
                                fontFamily = MontserratAlternatesFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = valueSize,
                            ),
                            color = Color(0xFFF3F6FA),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = metric.label,
                            style = MonoLabelStyle.copy(fontSize = labelSize),
                            color = Color(0xFF7B8A9B),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }

        BatteryDetailsCardStyle.FILLED_DARK_PILLS -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 9.dp),
            ) {
                safeMetrics.forEach { metric ->
                    Surface(
                        shape = RoundedCornerShape(if (compactMode) 12.dp else 20.dp),
                        color = Color(0xFF141714),
                        border = BorderStroke(0.8.dp, accent.copy(alpha = 0.22f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (compactMode) 4.dp else 8.dp,
                                    vertical = if (compactMode) 6.dp else 11.dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (compactMode) 2.dp else 5.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.16f),
                                modifier = Modifier.size(if (compactMode) 16.dp else 26.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = metric.icon,
                                        contentDescription = metric.label,
                                        tint = accent,
                                        modifier = Modifier.size(if (compactMode) 9.5.dp else 14.dp),
                                    )
                                }
                            }
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = valueSize,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.label,
                                style = MonoLabelStyle.copy(fontSize = labelSize),
                                color = Color(0xFF8A99AA),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        BatteryDetailsCardStyle.COMPACT_SINGLE_BAR -> {
            Surface(
                shape = CircleShape,
                color = Color(0xFF101417),
                border = BorderStroke(1.dp, Color(0xFF1F2730)),
                modifier = modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            horizontal = if (compactMode) 8.dp else 14.dp,
                            vertical = if (compactMode) 6.dp else 10.dp,
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    safeMetrics.forEachIndexed { idx, metric ->
                        if (idx > 0) {
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(if (compactMode) 12.dp else 16.dp)
                                    .background(Color(0xFF25303C)),
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (compactMode) 3.dp else 5.dp),
                        ) {
                            Icon(
                                imageVector = metric.icon,
                                contentDescription = metric.label,
                                tint = accent,
                                modifier = Modifier.size(if (compactMode) 10.dp else 14.dp),
                            )
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compactMode) 8.5.sp else 13.sp,
                                ),
                                color = Color(0xFFF3F6FA),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        BatteryDetailsCardStyle.ICON_TOP_OUTLINED -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 10.dp),
            ) {
                safeMetrics.forEach { metric ->
                    Surface(
                        shape = RoundedCornerShape(if (compactMode) 10.dp else 16.dp),
                        color = Color(0xFF04090B),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.36f)),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = if (compactMode) 4.dp else 8.dp,
                                    vertical = if (compactMode) 6.dp else 12.dp,
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (compactMode) 2.5.dp else 6.dp),
                        ) {
                            Icon(
                                imageVector = metric.icon,
                                contentDescription = metric.slot.label,
                                tint = accent,
                                modifier = Modifier.size(if (compactMode) 12.dp else 19.dp),
                            )
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = valueSize,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.slot.label,
                                style = TextStyle(
                                    fontFamily = RobotoCondensedFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = if (compactMode) 7.5.sp else 11.sp,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = Color(0xFF7D94A1),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        BatteryDetailsCardStyle.MINIMAL_CIRCULAR_BADGES -> {
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = if (compactMode) {
                    Arrangement.SpaceEvenly
                } else {
                    Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                safeMetrics.forEach { metric ->
                    val circleModifier = if (compactMode) {
                        Modifier.size(56.dp)
                    } else {
                        Modifier
                            .weight(1f)
                            .widthIn(max = 104.dp)
                            .aspectRatio(1f)
                    }
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF04080A),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
                        modifier = circleModifier,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = if (compactMode) 3.dp else 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(
                                space = if (compactMode) 1.5.dp else 4.dp,
                                alignment = Alignment.CenterVertically,
                            ),
                        ) {
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = if (compactMode) 9.sp else 14.5.sp,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.slot.label,
                                style = TextStyle(
                                    fontFamily = RobotoCondensedFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = if (compactMode) 7.sp else 10.5.sp,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = Color(0xFF7D94A1),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        BatteryDetailsCardStyle.TOP_GLOW_GRADIENT -> {
            val cardShape = RoundedCornerShape(if (compactMode) 10.dp else 16.dp)
            Row(
                modifier = modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 10.dp),
            ) {
                safeMetrics.forEach { metric ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(cardShape)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.18f),
                                        Color(0xFF070B0D),
                                    ),
                                ),
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        accent.copy(alpha = 0.46f),
                                        accent.copy(alpha = 0.14f),
                                    ),
                                ),
                                shape = cardShape,
                            )
                            .padding(
                                horizontal = if (compactMode) 4.dp else 8.dp,
                                vertical = if (compactMode) 6.dp else 12.dp,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(if (compactMode) 2.5.dp else 6.dp),
                        ) {
                            Icon(
                                imageVector = metric.icon,
                                contentDescription = metric.slot.label,
                                tint = accent,
                                modifier = Modifier.size(if (compactMode) 12.dp else 19.dp),
                            )
                            Text(
                                text = metric.value,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = valueSize,
                                ),
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = metric.slot.label,
                                style = TextStyle(
                                    fontFamily = RobotoCondensedFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = if (compactMode) 7.5.sp else 11.sp,
                                    letterSpacing = 0.4.sp,
                                ),
                                color = Color(0xFF839AA7),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AodNotificationIconsRow(
    notifications: List<AodNotificationBadge>,
    accent: Color,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    showMockFallback: Boolean = false,
) {
    val badges = if (notifications.isNotEmpty()) {
        notifications
    } else if (showMockFallback) {
        listOf(
            AodNotificationBadge("m1", "mail", "Messages", "M", "New Message"),
            AodNotificationBadge("m2", "cal", "Calendar", "C", "Reminder"),
            AodNotificationBadge("m3", "chat", "Chat", "W", "Unread"),
        )
    } else {
        emptyList()
    }
    if (badges.isEmpty()) return

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(if (compactMode) 5.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Notifications,
            contentDescription = "Active notifications",
            tint = accent.copy(alpha = 0.72f),
            modifier = Modifier.size(if (compactMode) 10.dp else 14.dp),
        )
        badges.take(5).forEach { badge ->
            Surface(
                shape = CircleShape,
                color = Color(0xFF121820),
                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.42f)),
                modifier = Modifier.size(if (compactMode) 16.dp else 24.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = badge.initial,
                        style = MonoLabelStyle.copy(
                            fontSize = if (compactMode) 8.sp else 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        color = Color(0xFFE6EEF8),
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

@Composable
fun AodMediaControlsBar(
    media: AodMediaSnapshot?,
    accent: Color,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    compactMode: Boolean = false,
    showMockFallback: Boolean = false,
) {
    AodExpressiveMediaPlayerCard(
        media = media,
        accent = accent,
        onPrevious = onPrevious,
        onPlayPause = onPlayPause,
        onNext = onNext,
        onSeekTo = onSeekTo,
        modifier = modifier,
        compactMode = compactMode,
        showMockFallback = showMockFallback,
    )
}

fun formatAodDate(option: AodDateFormatOption, date: Date = Date()): String =
    option.formatDate(date)
