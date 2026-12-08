package com.example.feature.deskclock

import android.app.AlarmManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feature.power.PowerTelemetryState
import com.example.ui.theme.resolveAppFontFamily
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Full-height single-digit card face centered mathematically in the full card bounds.
 * Sliced cleanly at `size.height / 2f` by [FlipDigitCard] so a single giant number is split across
 * its exact horizontal center with zero duplication and zero vertical clipping.
 */
@Composable
private fun FullCardDigitFace(
    text: String,
    palette: DeskClockPalette,
    fontFamily: FontFamily,
    digitFontSize: TextUnit,
    cornerRadius: Dp,
    badgeBottomStart: String? = null,
    badgeBottomEnd: String? = null,
    shadeAlpha: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = fontFamily,
            fontWeight = FontWeight.Black,
            fontSize = digitFontSize,
            lineHeight = digitFontSize,
            letterSpacing = 1.5.sp,
            color = palette.digitColor,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            style = TextStyle(
                fontFeatureSettings = "tnum",
                platformStyle = PlatformTextStyle(includeFontPadding = false),
            ),
            modifier = Modifier.graphicsLayer {
                scaleX = 0.84f
                scaleY = 1.06f
            },
        )

        if (!badgeBottomStart.isNullOrBlank()) {
            Text(
                text = badgeBottomStart,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (digitFontSize.value * 0.145f).coerceIn(11f, 22f).sp,
                letterSpacing = 1.sp,
                color = palette.secondaryTextColor.copy(alpha = 0.88f),
                maxLines = 1,
                softWrap = false,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = (cornerRadius.value * 0.72f).coerceIn(10f, 22f).dp, bottom = (cornerRadius.value * 0.62f).coerceIn(8f, 18f).dp),
            )
        }

        if (!badgeBottomEnd.isNullOrBlank()) {
            Text(
                text = badgeBottomEnd,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (digitFontSize.value * 0.145f).coerceIn(11f, 22f).sp,
                letterSpacing = 0.8.sp,
                color = palette.secondaryTextColor.copy(alpha = 0.88f),
                maxLines = 1,
                softWrap = false,
                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = (cornerRadius.value * 0.72f).coerceIn(10f, 22f).dp, bottom = (cornerRadius.value * 0.62f).coerceIn(8f, 18f).dp),
            )
        }

        if (shadeAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = shadeAlpha.coerceIn(0f, 0.55f))),
            )
        }
    }
}

private fun Modifier.clipTopHalf(): Modifier = drawWithContent {
    clipRect(left = 0f, top = 0f, right = size.width, bottom = size.height / 2f) {
        this@drawWithContent.drawContent()
    }
}

private fun Modifier.clipBottomHalf(): Modifier = drawWithContent {
    clipRect(left = 0f, top = size.height / 2f, right = size.width, bottom = size.height) {
        this@drawWithContent.drawContent()
    }
}

/**
 * True single-digit center-sliced 3D mechanical split-flap card.
 *
 * Uses a 4-layer aligned stack sharing `TransformOrigin(0.5f, 0.5f)` (exact vertical center hinge):
 * 1. Static Upper Back (`currentValue` top-half)
 * 2. Static Lower Back (`previousValue` bottom-half while flipping, `currentValue` at rest)
 * 3. Animated Upper Flap (`flipProgress <= 0.5f`, `previousValue` top-half rotating `0° -> -90°`)
 * 4. Animated Lower Flap (`flipProgress > 0.5f`, `currentValue` bottom-half rotating `+90° -> 0°`)
 *
 * Matte borderless rounded tile with soft drop shadow and optional 2.5.dp center hinge split gap.
 */
@Composable
fun FlipDigitCard(
    value: String,
    palette: DeskClockPalette,
    fontFamily: FontFamily,
    digitFontSize: TextUnit,
    cornerRadius: Dp,
    flipAnimationEnabled: Boolean,
    showAxisLine: Boolean,
    badgeBottomStart: String? = null,
    badgeBottomEnd: String? = null,
    playSoundOnFlip: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var previousValue by remember { mutableStateOf(value) }
    var currentValue by remember { mutableStateOf(value) }
    val flipProgress = remember { Animatable(1f) }
    val density = LocalDensity.current.density

    LaunchedEffect(value) {
        if (value == currentValue) return@LaunchedEffect
        previousValue = currentValue
        currentValue = value
        if (playSoundOnFlip) {
            DeskClockSoundEngine.playMechanicalFlipClick()
        }
        if (flipAnimationEnabled) {
            flipProgress.snapTo(0f)
            flipProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
            )
            previousValue = value
        } else {
            flipProgress.snapTo(1f)
            previousValue = value
        }
    }

    val p = flipProgress.value.coerceIn(0f, 1f)
    val isAnimating = p < 0.999f && previousValue != currentValue
    val cardShape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (palette.isLight) 10.dp else 18.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = if (palette.isLight) 0.14f else 0.52f),
                spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.18f else 0.64f),
            )
            .clip(cardShape),
    ) {
        // 1. Static Upper Back — Top half of `currentValue`
        FullCardDigitFace(
            text = currentValue,
            palette = palette,
            fontFamily = fontFamily,
            digitFontSize = digitFontSize,
            cornerRadius = cornerRadius,
            badgeBottomStart = badgeBottomStart,
            badgeBottomEnd = badgeBottomEnd,
            modifier = Modifier.clipTopHalf(),
        )

        // 2. Static Lower Back — Bottom half of `previousValue` during flip, `currentValue` at rest
        FullCardDigitFace(
            text = if (isAnimating) previousValue else currentValue,
            palette = palette,
            fontFamily = fontFamily,
            digitFontSize = digitFontSize,
            cornerRadius = cornerRadius,
            badgeBottomStart = badgeBottomStart,
            badgeBottomEnd = badgeBottomEnd,
            modifier = Modifier.clipBottomHalf(),
        )

        // 3. Animated Upper Flap (0f..0.5f): top half of `previousValue` folds down 0° -> -90°
        if (isAnimating && p <= 0.5f) {
            val local = (p * 2f).coerceIn(0f, 1f)
            FullCardDigitFace(
                text = previousValue,
                palette = palette,
                fontFamily = fontFamily,
                digitFontSize = digitFontSize,
                cornerRadius = cornerRadius,
                badgeBottomStart = badgeBottomStart,
                badgeBottomEnd = badgeBottomEnd,
                shadeAlpha = local * 0.45f,
                modifier = Modifier
                    .graphicsLayer {
                        rotationX = -local * 90f
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .clipTopHalf(),
            )
        }

        // 4. Animated Lower Flap (0.5f..1f): bottom half of `currentValue` unfolds +90° -> 0°
        if (isAnimating && p > 0.5f) {
            val local = ((p - 0.5f) * 2f).coerceIn(0f, 1f)
            FullCardDigitFace(
                text = currentValue,
                palette = palette,
                fontFamily = fontFamily,
                digitFontSize = digitFontSize,
                cornerRadius = cornerRadius,
                badgeBottomStart = badgeBottomStart,
                badgeBottomEnd = badgeBottomEnd,
                shadeAlpha = (1f - local) * 0.45f,
                modifier = Modifier
                    .graphicsLayer {
                        rotationX = (1f - local) * 90f
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.5f, 0.5f)
                    }
                    .clipBottomHalf(),
            )
        }

        // Crisp visible 3.dp center mechanical split line contrasting cleanly against the card
        if (showAxisLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .align(Alignment.Center)
                    .background(palette.hingeColor),
            )
            // Left & right inner mechanical hinge ticks
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 2.dp)
                    .size(width = 4.5.dp, height = 16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.hingeTickColor.copy(alpha = 0.90f)),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp)
                    .size(width = 4.5.dp, height = 16.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.hingeTickColor.copy(alpha = 0.90f)),
            )
        }
    }
}

/**
 * Formats Date & Weekday cleanly with ZERO duplicate weekday tokens
 * (e.g., `2026/12/07   Monday` or `Dec 7, 2026  ·  Monday`).
 */
fun formatDeskClockHeaderDate(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
): String? {
    if (!prefs.showDate && !prefs.showWeekday) return null
    val datePart = if (prefs.showDate) prefs.dateFormat.format(now) else null
    val weekdayPart = if (prefs.showWeekday) {
        now.format(DateTimeFormatter.ofPattern("EEEE", Locale.US))
    } else {
        null
    }
    return when {
        datePart != null && weekdayPart != null -> {
            if (prefs.dateFormat == DeskClockDateFormat.ISO_SLASH) {
                "$datePart   $weekdayPart"
            } else {
                "$datePart  ·  $weekdayPart"
            }
        }
        datePart != null -> datePart
        else -> weekdayPart
    }
}

/**
 * Clean centered Date & Weekday header positioned ABOVE the Desk Clock cards.
 */
@Composable
fun DeskClockHeaderDateBar(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val headerText = remember(now.toLocalDate(), prefs.dateFormat, prefs.showDate, prefs.showWeekday) {
        formatDeskClockHeaderDate(now, prefs)
    } ?: return

    Text(
        text = headerText,
        fontFamily = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) },
        fontWeight = FontWeight.Medium,
        fontSize = if (compact) 12.sp else 16.sp,
        letterSpacing = if (compact) 0.6.sp else 1.2.sp,
        color = palette.secondaryTextColor.copy(alpha = 0.86f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier.testTag("desk_clock_header_date"),
    )
}

/**
 * Main clock display scaled aggressively via [BoxWithConstraints] so cards dominate the viewport:
 * - Landscape / Tablet: spans ~90% of screen width (`padding(horizontal = 24.dp)`) with tight 16–20.dp gaps.
 * - Portrait: stacks `HH` and `MM` vertically filling ~78% of screen height (seconds shown in bottom-right corner of `MM`).
 */
@Composable
fun DeskClockPrimaryDisplay(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    compactPreview: Boolean = false,
    playSound: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val clockFontFamily = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) }

    val rawHour = if (prefs.use24HourFormat) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val hourStr = if (prefs.showLeadingZero) {
        String.format(Locale.US, "%02d", rawHour)
    } else {
        rawHour.toString()
    }
    val minuteStr = String.format(Locale.US, "%02d", now.minute)
    val secondStr = String.format(Locale.US, "%02d", now.second)
    val amPm = if (prefs.use24HourFormat) null else {
        if (now.hour < 12) "AM" else "PM"
    }

    BoxWithConstraints(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val isWide = maxWidth >= 520.dp || maxWidth > maxHeight
        when (prefs.clockStyle) {
            DeskClockStyle.FLIP_CLOCK -> {
                val showSec = prefs.showSeconds
                if (isWide || compactPreview) {
                    val cardCount = if (showSec) 3 else 2
                    val hPad = if (compactPreview) 4.dp else 18.dp
                    val spacing = if (compactPreview) 8.dp else if (showSec) 12.dp else 16.dp
                    val targetRowW = ((maxWidth - hPad * 2) * if (compactPreview) 0.97f else 0.96f)
                        .coerceAtLeast(140.dp)
                    val slotW = ((targetRowW - spacing * (cardCount - 1)) / cardCount).coerceAtLeast(64.dp)
                    val maxAllowedH = if (compactPreview) {
                        min(maxHeight.value * 0.94f, 168f).dp
                    } else {
                        (maxHeight * 0.94f).coerceIn(168.dp, 460.dp)
                    }

                    // Commanding tall-condensed flip card proportions dominating landscape viewports
                    val idealH = (slotW.value * if (showSec) 1.14f else 0.96f).dp
                    val cardH = min(idealH.value, maxAllowedH.value).dp
                    val cardW = min(slotW.value, cardH.value * if (showSec) 1.04f else 1.22f).dp
                    val digitSp = min(cardH.value * 0.82f, cardW.value * 0.84f)
                        .coerceIn(if (compactPreview) 44f else 74f, 290f).sp
                    val radius = (min(cardW.value, cardH.value) * 0.13f)
                        .coerceIn(if (compactPreview) 14f else 22f, 28f).dp

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .padding(horizontal = hPad)
                            .testTag("desk_clock_flip_row"),
                    ) {
                        FlipDigitCard(
                            value = hourStr,
                            palette = palette,
                            fontFamily = clockFontFamily,
                            digitFontSize = digitSp,
                            cornerRadius = radius,
                            flipAnimationEnabled = prefs.flipAnimationEnabled,
                            showAxisLine = prefs.showFlipAxisLine,
                            badgeBottomStart = amPm,
                            playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                            modifier = Modifier.size(width = cardW, height = cardH),
                        )
                        FlipDigitCard(
                            value = minuteStr,
                            palette = palette,
                            fontFamily = clockFontFamily,
                            digitFontSize = digitSp,
                            cornerRadius = radius,
                            flipAnimationEnabled = prefs.flipAnimationEnabled,
                            showAxisLine = prefs.showFlipAxisLine,
                            playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                            modifier = Modifier.size(width = cardW, height = cardH),
                        )
                        if (showSec) {
                            FlipDigitCard(
                                value = secondStr,
                                palette = palette,
                                fontFamily = clockFontFamily,
                                digitFontSize = digitSp,
                                cornerRadius = radius,
                                flipAnimationEnabled = prefs.flipAnimationEnabled,
                                showAxisLine = prefs.showFlipAxisLine,
                                playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                                modifier = Modifier.size(width = cardW, height = cardH),
                            )
                        }
                    }
                } else {
                    // Portrait fullscreen: 2 colossal stacked cards (HH over MM) filling ~82% of screen height
                    val spacing = 14.dp
                    val totalCardsH = (maxHeight * 0.90f).coerceAtLeast(250.dp)
                    val cardH = ((totalCardsH - spacing) / 2f).coerceIn(146.dp, 360.dp)
                    val cardW = min((maxWidth - 28.dp).value, cardH.value * 1.12f).dp
                    val digitSp = min(cardH.value * 0.82f, cardW.value * 0.84f).coerceIn(82f, 270f).sp
                    val radius = (min(cardW.value, cardH.value) * 0.13f).coerceIn(22f, 28f).dp

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        modifier = Modifier.testTag("desk_clock_flip_portrait_column"),
                    ) {
                        FlipDigitCard(
                            value = hourStr,
                            palette = palette,
                            fontFamily = clockFontFamily,
                            digitFontSize = digitSp,
                            cornerRadius = radius,
                            flipAnimationEnabled = prefs.flipAnimationEnabled,
                            showAxisLine = prefs.showFlipAxisLine,
                            badgeBottomStart = amPm,
                            playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                            modifier = Modifier.size(width = cardW, height = cardH),
                        )
                        FlipDigitCard(
                            value = minuteStr,
                            palette = palette,
                            fontFamily = clockFontFamily,
                            digitFontSize = digitSp,
                            cornerRadius = radius,
                            flipAnimationEnabled = prefs.flipAnimationEnabled,
                            showAxisLine = prefs.showFlipAxisLine,
                            badgeBottomEnd = if (showSec) secondStr else null,
                            playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                            modifier = Modifier.size(width = cardW, height = cardH),
                        )
                    }
                }
            }

            DeskClockStyle.MINIMAL_DIGITAL -> {
                val baseSp = if (compactPreview) {
                    60.sp
                } else if (isWide) {
                    min(maxWidth.value * 0.21f, maxHeight.value * 0.56f).coerceIn(84f, 210f).sp
                } else {
                    (maxWidth.value * 0.26f).coerceIn(72f, 148f).sp
                }
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "$hourStr:$minuteStr",
                        fontFamily = clockFontFamily,
                        fontWeight = FontWeight.Light,
                        fontSize = baseSp,
                        letterSpacing = (-2).sp,
                        color = palette.digitColor,
                        maxLines = 1,
                        softWrap = false,
                        style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                    )
                    if (prefs.showSeconds) {
                        Text(
                            text = ":$secondStr",
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = (baseSp.value * 0.42f).sp,
                            color = palette.accentColor,
                            modifier = Modifier.padding(bottom = (baseSp.value * 0.08f).dp, start = 4.dp),
                            maxLines = 1,
                        )
                    }
                    if (!amPm.isNullOrBlank()) {
                        Text(
                            text = amPm,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (baseSp.value * 0.18f).coerceIn(14f, 28f).sp,
                            color = palette.secondaryTextColor,
                            modifier = Modifier.padding(bottom = (baseSp.value * 0.12f).dp, start = 10.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            DeskClockStyle.BOLD_STACKED -> {
                val digitSp = if (compactPreview) {
                    58.sp
                } else if (isWide) {
                    min(maxWidth.value * 0.24f, maxHeight.value * 0.62f).coerceIn(88f, 214f).sp
                } else {
                    (maxWidth.value * 0.40f).coerceIn(96f, 184f).sp
                }
                if (isWide && !compactPreview) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = hourStr,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            letterSpacing = (-4).sp,
                            color = palette.digitColor,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Text(
                            text = ":",
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = (digitSp.value * 0.72f).sp,
                            color = palette.accentColor,
                        )
                        Text(
                            text = minuteStr,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            letterSpacing = (-4).sp,
                            color = palette.accentColor,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        if (prefs.showSeconds || !amPm.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!amPm.isNullOrBlank()) {
                                    Text(
                                        text = amPm,
                                        fontFamily = clockFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 22.sp,
                                        color = palette.secondaryTextColor,
                                    )
                                }
                                if (prefs.showSeconds) {
                                    Text(
                                        text = secondStr,
                                        fontFamily = clockFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 32.sp,
                                        color = palette.digitColor.copy(alpha = 0.82f),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = hourStr,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            lineHeight = (digitSp.value * 0.90f).sp,
                            letterSpacing = (-4).sp,
                            color = palette.digitColor,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        Text(
                            text = minuteStr,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            lineHeight = (digitSp.value * 0.90f).sp,
                            letterSpacing = (-4).sp,
                            color = palette.accentColor,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        if (prefs.showSeconds || !amPm.isNullOrBlank()) {
                            Text(
                                text = listOfNotNull(
                                    if (prefs.showSeconds) "${secondStr}s" else null,
                                    amPm,
                                ).joinToString("  ·  "),
                                fontFamily = clockFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compactPreview) 13.sp else 18.sp,
                                letterSpacing = 1.4.sp,
                                color = palette.secondaryTextColor,
                            )
                        }
                    }
                }
            }

            DeskClockStyle.ANALOG_CLASSIC -> {
                val dialSize = if (compactPreview) {
                    148.dp
                } else {
                    min(maxWidth.value * 0.78f, maxHeight.value * 0.80f).coerceIn(196f, 380f).dp
                }
                AnalogClassicClockDial(
                    now = now,
                    palette = palette,
                    showSeconds = prefs.showSeconds,
                    modifier = Modifier.size(dialSize),
                )
            }
        }
    }
}

@Composable
private fun AnalogClassicClockDial(
    now: ZonedDateTime,
    palette: DeskClockPalette,
    showSeconds: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.aspectRatio(1f)) {
        val radius = size.minDimension / 2f - 8f
        val center = Offset(size.width / 2f, size.height / 2f)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(palette.cardTop, palette.cardBottom),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
        drawCircle(
            color = palette.hingeTickColor.copy(alpha = 0.55f),
            radius = radius,
            center = center,
            style = Stroke(width = 2.5f),
        )

        for (i in 0 until 60) {
            val angleRad = (i * 6.0 - 90.0) * PI / 180.0
            val isMajor = i % 5 == 0
            val innerR = radius * (if (isMajor) 0.82f else 0.90f)
            val outerR = radius * 0.94f
            drawLine(
                color = if (isMajor) palette.digitColor else palette.secondaryTextColor.copy(alpha = 0.45f),
                start = Offset(center.x + cos(angleRad).toFloat() * innerR, center.y + sin(angleRad).toFloat() * innerR),
                end = Offset(center.x + cos(angleRad).toFloat() * outerR, center.y + sin(angleRad).toFloat() * outerR),
                strokeWidth = if (isMajor) 4.2f else 1.6f,
                cap = StrokeCap.Round,
            )
        }

        val sec = now.second.toDouble()
        val min = now.minute.toDouble() + sec / 60.0
        val hr = (now.hour % 12).toDouble() + min / 60.0

        val hrAngle = (hr * 30.0 - 90.0) * PI / 180.0
        val minAngle = (min * 6.0 - 90.0) * PI / 180.0
        val secAngle = (sec * 6.0 - 90.0) * PI / 180.0

        drawLine(
            color = palette.digitColor,
            start = center,
            end = Offset(center.x + cos(hrAngle).toFloat() * radius * 0.50f, center.y + sin(hrAngle).toFloat() * radius * 0.50f),
            strokeWidth = 7.5f,
            cap = StrokeCap.Round,
        )
        drawLine(
            color = palette.digitColor.copy(alpha = 0.92f),
            start = center,
            end = Offset(center.x + cos(minAngle).toFloat() * radius * 0.72f, center.y + sin(minAngle).toFloat() * radius * 0.72f),
            strokeWidth = 5f,
            cap = StrokeCap.Round,
        )
        if (showSeconds) {
            drawLine(
                color = palette.accentColor,
                start = Offset(
                    center.x - cos(secAngle).toFloat() * radius * 0.16f,
                    center.y - sin(secAngle).toFloat() * radius * 0.16f,
                ),
                end = Offset(
                    center.x + cos(secAngle).toFloat() * radius * 0.80f,
                    center.y + sin(secAngle).toFloat() * radius * 0.80f,
                ),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round,
            )
        }

        drawCircle(color = palette.accentColor, radius = 6.5f, center = center)
        drawCircle(color = palette.cardBottom, radius = 2.6f, center = center)
    }
}

/**
 * Single minimal, airy footer row BELOW the flip cards (no cramped pill boxes).
 * Shows optional Battery / Live Wattage / Temp, Next Alarm, and Custom Tag with clean separators.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeskClockFooterBar(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    powerState: PowerTelemetryState,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val nextAlarmLabel = remember(now.minute, prefs.showUpcomingAlarm, prefs.use24HourFormat) {
        if (prefs.showUpcomingAlarm) readNextSystemAlarmLabel(context, prefs.use24HourFormat) else null
    }

    val hasAnyBattery = prefs.showBatteryAndPower
    val hasAlarm = prefs.showUpcomingAlarm && !nextAlarmLabel.isNullOrBlank()
    val hasTag = prefs.showCustomTag && prefs.customTagText.isNotBlank()
    if (!hasAnyBattery && !hasAlarm && !hasTag) return

    val textSize = if (compact) 11.sp else 13.5.sp
    val iconSize = if (compact) 13.dp else 15.dp
    val textColor = palette.secondaryTextColor.copy(alpha = 0.86f)

    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .testTag("desk_clock_footer_bar"),
        horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
    ) {
        if (hasAnyBattery) {
            val batteryPct = if (powerState.hasLiveReading) powerState.levelPercent else 84
            val isCharging = powerState.hasLiveReading && powerState.isCharging
            FooterInlineMetric(
                icon = if (isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                text = "$batteryPct%",
                iconTint = if (isCharging) palette.accentColor else textColor,
                textColor = textColor,
                iconSize = iconSize,
                textSize = textSize,
            )
            if (powerState.hasLiveReading && (powerState.isCharging || powerState.wattage >= 0.4f)) {
                FooterInlineMetric(
                    icon = Icons.Rounded.Bolt,
                    text = String.format(Locale.US, "%.1fW", powerState.wattage),
                    iconTint = palette.accentColor,
                    textColor = textColor,
                    iconSize = iconSize,
                    textSize = textSize,
                )
            }
            if (powerState.hasLiveReading && !compact) {
                FooterInlineMetric(
                    icon = Icons.Rounded.Thermostat,
                    text = powerState.settings.tempUnit.format(powerState.temperatureCelsius),
                    iconTint = textColor,
                    textColor = textColor,
                    iconSize = iconSize,
                    textSize = textSize,
                )
            }
        }

        if (hasAlarm) {
            FooterInlineMetric(
                icon = Icons.Rounded.Alarm,
                text = nextAlarmLabel.orEmpty(),
                iconTint = palette.accentColor,
                textColor = textColor,
                iconSize = iconSize,
                textSize = textSize,
            )
        }

        if (hasTag) {
            Text(
                text = prefs.customTagText,
                fontSize = textSize,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FooterInlineMetric(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    iconTint: Color,
    textColor: Color,
    iconSize: Dp,
    textSize: TextUnit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(iconSize),
        )
        Text(
            text = text,
            fontSize = textSize,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.4.sp,
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

fun readNextSystemAlarmLabel(context: Context, use24Hour: Boolean): String? {
    return runCatching {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        val triggerMs = am.nextAlarmClock?.triggerTime ?: return null
        if (triggerMs <= 0L) return null
        val dt = Instant.ofEpochMilli(triggerMs).atZone(ZoneId.systemDefault())
        val pattern = if (use24Hour) "EEE HH:mm" else "EEE h:mm a"
        dt.format(DateTimeFormatter.ofPattern(pattern, Locale.US))
    }.getOrNull()
}
