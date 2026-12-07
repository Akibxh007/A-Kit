package com.example.feature.deskclock

import android.app.AlarmManager
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feature.power.PowerTelemetryState
import com.example.ui.theme.MonoLabelStyle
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
 * Mechanical 3D split-flap card with top/bottom hinged halves, specular rim, optional center axis
 * hinge line, and smooth 3D `rotationX` flip animation whenever [value] changes.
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
    badgeTopStart: String? = null,
    badgeBottomEnd: String? = null,
    playSoundOnFlip: Boolean = false,
    modifier: Modifier = Modifier,
) {
    var displayedPrev by remember { mutableStateOf(value) }
    var displayedNext by remember { mutableStateOf(value) }
    val flipProgress = remember { Animatable(1f) }
    val density = LocalDensity.current.density

    LaunchedEffect(value) {
        if (value == displayedNext) return@LaunchedEffect
        displayedPrev = displayedNext
        displayedNext = value
        if (playSoundOnFlip) {
            DeskClockSoundEngine.playMechanicalFlipClick()
        }
        if (flipAnimationEnabled) {
            flipProgress.snapTo(0f)
            flipProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 390, easing = FastOutSlowInEasing),
            )
            displayedPrev = value
        } else {
            flipProgress.snapTo(1f)
            displayedPrev = value
        }
    }

    val p = flipProgress.value.coerceIn(0f, 1f)
    val cardShape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier
            .shadow(
                elevation = if (palette.isLight) 6.dp else 14.dp,
                shape = cardShape,
                ambientColor = Color.Black.copy(alpha = if (palette.isLight) 0.14f else 0.55f),
                spotColor = Color.Black.copy(alpha = if (palette.isLight) 0.18f else 0.65f),
            )
            .clip(cardShape)
            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
            .border(1.dp, palette.cardBorder, cardShape),
    ) {
        // Static Top Half (reveals new digit beneath top falling flap)
        SplitFlapHalf(
            text = displayedNext,
            isTopHalf = true,
            palette = palette,
            fontFamily = fontFamily,
            digitFontSize = digitFontSize,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.TopCenter),
        )

        // Static Bottom Half (shows previous digit until bottom flap settles)
        SplitFlapHalf(
            text = if (p < 0.5f) displayedPrev else displayedNext,
            isTopHalf = false,
            palette = palette,
            fontFamily = fontFamily,
            digitFontSize = digitFontSize,
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.5f)
                .align(Alignment.BottomCenter),
        )

        // Animated Top Falling Flap (0f -> 0.5f: rotates 0deg -> -90deg around bottom edge)
        if (p < 0.5f) {
            val angle = -(p / 0.5f) * 90f
            SplitFlapHalf(
                text = displayedPrev,
                isTopHalf = true,
                palette = palette,
                fontFamily = fontFamily,
                digitFontSize = digitFontSize,
                shadeAlpha = (p / 0.5f) * 0.28f,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f)
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    },
            )
        }

        // Animated Bottom Unfolding Flap (0.5f -> 1f: rotates +90deg -> 0deg around top edge)
        if (p in 0.5f..0.999f) {
            val local = (p - 0.5f) / 0.5f
            val angle = (1f - local) * 90f
            SplitFlapHalf(
                text = displayedNext,
                isTopHalf = false,
                palette = palette,
                fontFamily = fontFamily,
                digitFontSize = digitFontSize,
                shadeAlpha = (1f - local) * 0.25f,
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.5f)
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        rotationX = angle
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(0.5f, 0f)
                    },
            )
        }

        // Mechanical horizontal hinge / axis line
        if (showAxisLine) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.4.dp)
                    .align(Alignment.Center)
                    .background(palette.hingeColor.copy(alpha = if (palette.isLight) 0.72f else 0.92f)),
            )
            // Side hinge notches
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(width = 4.dp, height = 10.dp)
                    .clip(RoundedCornerShape(topEnd = 3.dp, bottomEnd = 3.dp))
                    .background(palette.hingeColor),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(width = 4.dp, height = 10.dp)
                    .clip(RoundedCornerShape(topStart = 3.dp, bottomStart = 3.dp))
                    .background(palette.hingeColor),
            )
        }

        // Optional AM / PM badge in top-left corner of hour card
        if (!badgeTopStart.isNullOrBlank()) {
            Text(
                text = badgeTopStart,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (digitFontSize.value * 0.16f).coerceIn(10f, 18f).sp,
                letterSpacing = 0.8.sp,
                color = palette.secondaryTextColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }

        if (!badgeBottomEnd.isNullOrBlank()) {
            Text(
                text = badgeBottomEnd,
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = (digitFontSize.value * 0.14f).coerceIn(9f, 15f).sp,
                letterSpacing = 0.6.sp,
                color = palette.secondaryTextColor.copy(alpha = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun SplitFlapHalf(
    text: String,
    isTopHalf: Boolean,
    palette: DeskClockPalette,
    fontFamily: FontFamily,
    digitFontSize: TextUnit,
    shadeAlpha: Float = 0f,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clipToBounds()
            .background(
                if (isTopHalf) {
                    Brush.verticalGradient(listOf(palette.cardTop, palette.cardTop.copy(alpha = 0.96f)))
                } else {
                    Brush.verticalGradient(listOf(palette.cardBottom.copy(alpha = 0.96f), palette.cardBottom))
                },
            ),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val fullHeight = maxHeight * 2f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(fullHeight)
                    .align(if (isTopHalf) Alignment.TopCenter else Alignment.BottomCenter),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    fontFamily = fontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = digitFontSize,
                    lineHeight = digitFontSize,
                    letterSpacing = (-2).sp,
                    color = palette.digitColor,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
        }
        if (shadeAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = shadeAlpha.coerceIn(0f, 0.45f))),
            )
        }
    }
}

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
                    val spacing = if (compactPreview) 8.dp else if (showSec) 14.dp else 18.dp
                    val availW = (maxWidth - spacing * (cardCount - 1) - 12.dp).coerceAtLeast(120.dp)
                    val maxCardH = if (compactPreview) 132.dp else (maxHeight * 0.72f).coerceIn(148.dp, 310.dp)
                    val cardW = min(availW.value / cardCount, maxCardH.value * 0.96f).dp
                    val cardH = min(cardW.value * 1.08f, maxCardH.value).dp
                    val digitSp = (min(cardW.value, cardH.value) * (if (showSec) 0.56f else 0.62f))
                        .coerceIn(if (compactPreview) 36f else 54f, 168f).sp
                    val radius = (cardW.value * 0.13f).coerceIn(12f, 28f).dp

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.testTag("desk_clock_flip_row"),
                    ) {
                        FlipDigitCard(
                            value = hourStr,
                            palette = palette,
                            fontFamily = clockFontFamily,
                            digitFontSize = digitSp,
                            cornerRadius = radius,
                            flipAnimationEnabled = prefs.flipAnimationEnabled,
                            showAxisLine = prefs.showFlipAxisLine,
                            badgeTopStart = amPm,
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
                    // Portrait fullscreen: bold vertical stack (HH over MM, with optional SS card below)
                    val maxCardSide = min(maxWidth.value * 0.68f, if (showSec) maxHeight.value * 0.25f else maxHeight.value * 0.34f)
                        .coerceIn(112f, 240f).dp
                    val cardW = (maxCardSide.value * 1.15f).coerceAtMost(maxWidth.value - 24f).dp
                    val digitSp = (maxCardSide.value * 0.60f).coerceIn(58f, 134f).sp
                    val radius = (maxCardSide.value * 0.14f).coerceIn(16f, 28.dp.value).dp

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                            badgeTopStart = amPm,
                            playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                            modifier = Modifier.size(width = cardW, height = maxCardSide),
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
                            modifier = Modifier.size(width = cardW, height = maxCardSide),
                        )
                        if (showSec) {
                            val secH = (maxCardSide.value * 0.56f).dp
                            val secW = (cardW.value * 0.58f).dp
                            FlipDigitCard(
                                value = secondStr,
                                palette = palette,
                                fontFamily = clockFontFamily,
                                digitFontSize = (digitSp.value * 0.58f).sp,
                                cornerRadius = (radius.value * 0.78f).dp,
                                flipAnimationEnabled = prefs.flipAnimationEnabled,
                                showAxisLine = prefs.showFlipAxisLine,
                                playSoundOnFlip = playSound && prefs.mechanicalFlipSound,
                                modifier = Modifier.size(width = secW, height = secH),
                            )
                        }
                    }
                }
            }

            DeskClockStyle.MINIMAL_DIGITAL -> {
                val baseSp = if (compactPreview) {
                    54.sp
                } else if (isWide) {
                    (min(maxWidth.value * 0.18f, maxHeight.value * 0.42f)).coerceIn(72f, 168f).sp
                } else {
                    (maxWidth.value * 0.24f).coerceIn(66f, 128f).sp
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
                    )
                    if (prefs.showSeconds) {
                        Text(
                            text = ":$secondStr",
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = (baseSp.value * 0.44f).sp,
                            color = palette.accentColor,
                            modifier = Modifier.padding(bottom = (baseSp.value * 0.12f).dp, start = 4.dp),
                            maxLines = 1,
                        )
                    }
                    if (!amPm.isNullOrBlank()) {
                        Text(
                            text = amPm,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = (baseSp.value * 0.20f).coerceIn(13f, 26f).sp,
                            color = palette.secondaryTextColor,
                            modifier = Modifier.padding(bottom = (baseSp.value * 0.16f).dp, start = 8.dp),
                            maxLines = 1,
                        )
                    }
                }
            }

            DeskClockStyle.BOLD_STACKED -> {
                val digitSp = if (compactPreview) {
                    52.sp
                } else if (isWide) {
                    (min(maxWidth.value * 0.22f, maxHeight.value * 0.46f)).coerceIn(76f, 174f).sp
                } else {
                    (maxWidth.value * 0.34f).coerceIn(88f, 156f).sp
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
                        )
                        if (prefs.showSeconds || !amPm.isNullOrBlank()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (!amPm.isNullOrBlank()) {
                                    Text(
                                        text = amPm,
                                        fontFamily = clockFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 20.sp,
                                        color = palette.secondaryTextColor,
                                    )
                                }
                                if (prefs.showSeconds) {
                                    Text(
                                        text = secondStr,
                                        fontFamily = clockFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 28.sp,
                                        color = palette.digitColor.copy(alpha = 0.8f),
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
                            lineHeight = (digitSp.value * 0.92f).sp,
                            letterSpacing = (-4).sp,
                            color = palette.digitColor,
                        )
                        Text(
                            text = minuteStr,
                            fontFamily = clockFontFamily,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            lineHeight = (digitSp.value * 0.92f).sp,
                            letterSpacing = (-4).sp,
                            color = palette.accentColor,
                        )
                        if (prefs.showSeconds || !amPm.isNullOrBlank()) {
                            Text(
                                text = listOfNotNull(
                                    if (prefs.showSeconds) "${secondStr}s" else null,
                                    amPm,
                                ).joinToString(" • "),
                                fontFamily = clockFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = if (compactPreview) 13.sp else 18.sp,
                                letterSpacing = 1.5.sp,
                                color = palette.secondaryTextColor,
                            )
                        }
                    }
                }
            }

            DeskClockStyle.ANALOG_CLASSIC -> {
                val dialSize = if (compactPreview) {
                    138.dp
                } else {
                    min(maxWidth.value * 0.72f, maxHeight.value * 0.68f).coerceIn(180f, 340f).dp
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

        // Dial plate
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
            color = palette.cardBorder,
            radius = radius,
            center = center,
            style = Stroke(width = 3.5f),
        )

        // 60 minute ticks + 12 major hour markers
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

        // Hour hand
        drawLine(
            color = palette.digitColor,
            start = center,
            end = Offset(center.x + cos(hrAngle).toFloat() * radius * 0.50f, center.y + sin(hrAngle).toFloat() * radius * 0.50f),
            strokeWidth = 7.5f,
            cap = StrokeCap.Round,
        )

        // Minute hand
        drawLine(
            color = palette.digitColor.copy(alpha = 0.92f),
            start = center,
            end = Offset(center.x + cos(minAngle).toFloat() * radius * 0.72f, center.y + sin(minAngle).toFloat() * radius * 0.72f),
            strokeWidth = 5f,
            cap = StrokeCap.Round,
        )

        // Second hand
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

        // Center jewel
        drawCircle(color = palette.accentColor, radius = 6.5f, center = center)
        drawCircle(color = palette.cardBottom, radius = 2.6f, center = center)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeskClockMetadataBar(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    powerState: PowerTelemetryState,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val nextAlarmLabel = remember(now.minute, prefs.showUpcomingAlarm) {
        if (prefs.showUpcomingAlarm) readNextSystemAlarmLabel(context, prefs.use24HourFormat) else null
    }
    val weekdayText = remember(now.dayOfWeek) {
        now.format(DateTimeFormatter.ofPattern("EEEE", Locale.US)).uppercase(Locale.US)
    }
    val dateText = remember(now.toLocalDate(), prefs.dateFormat) {
        prefs.dateFormat.format(now)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp),
    ) {
        if (prefs.showWeekday || prefs.showDate) {
            val dateLine = buildList {
                if (prefs.showWeekday) add(weekdayText)
                if (prefs.showDate) add(dateText)
            }.joinToString("  •  ")
            Text(
                text = dateLine,
                style = MonoLabelStyle.copy(
                    fontSize = if (compact) 11.sp else 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.4.sp,
                ),
                color = palette.secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (prefs.showBatteryAndPower) {
                val batteryPct = if (powerState.hasLiveReading) powerState.levelPercent else 84
                val isCharging = powerState.hasLiveReading && powerState.isCharging
                DeskMetaChip(
                    icon = if (isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                    text = "$batteryPct%",
                    accent = if (isCharging) palette.accentColor else palette.secondaryTextColor,
                    palette = palette,
                )
                if (powerState.hasLiveReading && (powerState.isCharging || powerState.wattage >= 0.4f)) {
                    DeskMetaChip(
                        icon = Icons.Rounded.Bolt,
                        text = String.format(Locale.US, "%.1fW", powerState.wattage),
                        accent = palette.accentColor,
                        palette = palette,
                    )
                }
                if (powerState.hasLiveReading) {
                    DeskMetaChip(
                        icon = Icons.Rounded.Thermostat,
                        text = powerState.settings.tempUnit.format(powerState.temperatureCelsius),
                        accent = palette.secondaryTextColor,
                        palette = palette,
                    )
                }
            }

            if (prefs.showUpcomingAlarm && !nextAlarmLabel.isNullOrBlank()) {
                DeskMetaChip(
                    icon = Icons.Rounded.Alarm,
                    text = nextAlarmLabel,
                    accent = palette.accentColor,
                    palette = palette,
                )
            }
        }

        if (prefs.showCustomTag && prefs.customTagText.isNotBlank()) {
            Text(
                text = prefs.customTagText,
                fontSize = if (compact) 12.sp else 14.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.6.sp,
                color = palette.secondaryTextColor.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DeskMetaChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    accent: Color,
    palette: DeskClockPalette,
) {
    Surface(
        shape = CircleShape,
        color = palette.cardTop.copy(alpha = if (palette.isLight) 0.78f else 0.72f),
        border = BorderStroke(0.85.dp, palette.cardBorder.copy(alpha = 0.7f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = text,
                style = MonoLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                color = palette.digitColor.copy(alpha = 0.92f),
                maxLines = 1,
                softWrap = false,
            )
        }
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
