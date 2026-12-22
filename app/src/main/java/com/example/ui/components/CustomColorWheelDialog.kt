package com.example.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure offline Compose Canvas Pro HSV Color Wheel Picker:
 * - Outer Hue Ring (0°–360°)
 * - Inner Saturation/Value (SV) Square dynamically tinted by active Hue
 * - Old vs New live preview bar
 * - Numeric H / S / V readout & editable `#RRGGBB` HEX input
 */
@Composable
fun CustomColorWheelDialog(
    initialArgb: Int,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val initialHsv = remember(initialArgb) {
        FloatArray(3).also { AndroidColor.colorToHSV(initialArgb, it) }
    }
    var hue by remember { mutableFloatStateOf(initialHsv[0].coerceIn(0f, 360f)) }
    var sat by remember { mutableFloatStateOf(initialHsv[1].coerceIn(0f, 1f)) }
    var value by remember { mutableFloatStateOf(initialHsv[2].coerceIn(0f, 1f)) }

    val currentArgb = remember(hue, sat, value) {
        AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, sat, value))
    }
    var hexInput by remember { mutableStateOf(formatHexRgb(initialArgb)) }
    var hexError by remember { mutableStateOf(false) }

    val syncHexFromHsv: () -> Unit = {
        val next = AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, sat, value))
        hexInput = formatHexRgb(next)
        hexError = false
    }

    val currentColor = Color(currentArgb)
    val initialColor = Color(initialArgb)
    val applyTextColor = if (currentColor.luminance() > 0.45f) Color(0xFF0A1016) else Color.White

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0C1117),
            border = BorderStroke(1.dp, Color(0xFF23303E)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .testTag("custom_color_wheel_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Custom Accent Color",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = Color(0xFFF3F7FC),
                    )
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF19222C),
                    ) {
                        Text(
                            text = "HSV WHEEL",
                            style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = currentColor,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }

                // Pure Compose Canvas Hue Ring + Inner SV Square
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.84f)
                        .aspectRatio(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    var activeDragTarget by remember { mutableStateOf(0) } // 1 = ring, 2 = sv

                    val updateFromPoint: (Offset, Size, Int) -> Unit = { pos, canvasSize, mode ->
                        val cx = canvasSize.width / 2f
                        val cy = canvasSize.height / 2f
                        val outerR = minOf(cx, cy) * 0.96f
                        val ringWidth = outerR * 0.16f
                        val innerR = outerR - ringWidth
                        val svHalf = (innerR - 14f) / sqrt(2f)

                        if (mode == 1) {
                            val angleRad = atan2(pos.y - cy, pos.x - cx)
                            var deg = (angleRad * 180.0 / PI).toFloat()
                            if (deg < 0f) deg += 360f
                            hue = deg.coerceIn(0f, 360f)
                            syncHexFromHsv()
                        } else if (mode == 2) {
                            val left = cx - svHalf
                            val top = cy - svHalf
                            val side = (svHalf * 2f).coerceAtLeast(1f)
                            sat = ((pos.x - left) / side).coerceIn(0f, 1f)
                            value = (1f - (pos.y - top) / side).coerceIn(0f, 1f)
                            syncHexFromHsv()
                        }
                    }

                    val pickMode: (Offset, Size) -> Int = { pos, canvasSize ->
                        val cx = canvasSize.width / 2f
                        val cy = canvasSize.height / 2f
                        val outerR = minOf(cx, cy) * 0.96f
                        val ringWidth = outerR * 0.16f
                        val innerR = outerR - ringWidth
                        val dist = hypot(pos.x - cx, pos.y - cy)
                        if (dist >= innerR - 10f && dist <= outerR + 12f) 1 else 2
                    }

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val sz = Size(size.width.toFloat(), size.height.toFloat())
                                    val m = pickMode(offset, sz)
                                    updateFromPoint(offset, sz, m)
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val sz = Size(size.width.toFloat(), size.height.toFloat())
                                        activeDragTarget = pickMode(offset, sz)
                                        updateFromPoint(offset, sz, activeDragTarget)
                                    },
                                    onDragEnd = { activeDragTarget = 0 },
                                    onDragCancel = { activeDragTarget = 0 },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val sz = Size(size.width.toFloat(), size.height.toFloat())
                                        if (activeDragTarget != 0) {
                                            updateFromPoint(change.position, sz, activeDragTarget)
                                        }
                                    },
                                )
                            }
                            .testTag("hsv_color_wheel_canvas"),
                    ) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = minOf(cx, cy) * 0.96f
                        val ringWidth = outerR * 0.16f
                        val midR = outerR - ringWidth / 2f
                        val innerR = outerR - ringWidth

                        // Outer Hue Sweep Ring
                        val hueStops = listOf(
                            Color(0xFFFF0000),
                            Color(0xFFFFFF00),
                            Color(0xFF00FF00),
                            Color(0xFF00FFFF),
                            Color(0xFF0000FF),
                            Color(0xFFFF00FF),
                            Color(0xFFFF0000),
                        )
                        drawCircle(
                            brush = Brush.sweepGradient(colors = hueStops, center = Offset(cx, cy)),
                            radius = midR,
                            center = Offset(cx, cy),
                            style = Stroke(width = ringWidth),
                        )

                        // Hue Ring indicator knob
                        val hRad = (hue * PI / 180.0).toFloat()
                        val hKnob = Offset(cx + midR * cos(hRad), cy + midR * sin(hRad))
                        drawCircle(color = Color.Black.copy(alpha = 0.55f), radius = ringWidth * 0.56f, center = hKnob)
                        drawCircle(color = Color.White, radius = ringWidth * 0.44f, center = hKnob)
                        drawCircle(
                            color = Color(AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, 1f, 1f))),
                            radius = ringWidth * 0.30f,
                            center = hKnob,
                        )

                        // Inner SV Square dynamically tinted by active Hue
                        val svHalf = (innerR - 14f) / sqrt(2f)
                        val svTopLeft = Offset(cx - svHalf, cy - svHalf)
                        val svSide = svHalf * 2f
                        val svSize = Size(svSide, svSide)
                        val pureHueColor = Color(AndroidColor.HSVToColor(0xFF, floatArrayOf(hue, 1f, 1f)))

                        // Horizontal White -> Pure Hue saturation gradient
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(Color.White, pureHueColor),
                                startX = svTopLeft.x,
                                endX = svTopLeft.x + svSide,
                            ),
                            topLeft = svTopLeft,
                            size = svSize,
                        )
                        // Vertical Transparent -> Black value gradient
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color.Black),
                                startY = svTopLeft.y,
                                endY = svTopLeft.y + svSide,
                            ),
                            topLeft = svTopLeft,
                            size = svSize,
                        )
                        drawRect(
                            color = Color.White.copy(alpha = 0.25f),
                            topLeft = svTopLeft,
                            size = svSize,
                            style = Stroke(width = 1.dp.toPx()),
                        )

                        // SV thumb selector
                        val sx = svTopLeft.x + svSide * sat
                        val sy = svTopLeft.y + svSide * (1f - value)
                        drawCircle(color = Color.Black.copy(alpha = 0.6f), radius = 10.dp.toPx(), center = Offset(sx, sy), style = Stroke(width = 3.dp.toPx()))
                        drawCircle(color = Color.White, radius = 8.5.dp.toPx(), center = Offset(sx, sy), style = Stroke(width = 2.dp.toPx()))
                        drawCircle(color = currentColor, radius = 6.5.dp.toPx(), center = Offset(sx, sy))
                    }
                }

                // Old vs New Live Preview Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, Color(0xFF283747), RoundedCornerShape(14.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(initialColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "OLD",
                            style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = if (initialColor.luminance() > 0.45f) Color(0xFF0A1016) else Color.White,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .background(currentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "NEW",
                            style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = applyTextColor,
                        )
                    }
                }

                // Numeric H / S / V readout pills
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HsvBadge("H", "${hue.roundToInt()}°", Modifier.weight(1f))
                    HsvBadge("S", "${(sat * 100f).roundToInt()}%", Modifier.weight(1f))
                    HsvBadge("V", "${(value * 100f).roundToInt()}%", Modifier.weight(1f))
                }

                // Editable #RRGGBB HEX input
                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { raw ->
                        val cleaned = raw.uppercase(Locale.US).filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }.take(7)
                        hexInput = cleaned
                        val normalized = if (cleaned.startsWith("#")) cleaned else "#$cleaned"
                        if (normalized.length == 7) {
                            runCatching {
                                val parsed = AndroidColor.parseColor(normalized)
                                val outHsv = FloatArray(3)
                                AndroidColor.colorToHSV(parsed, outHsv)
                                hue = outHsv[0]
                                sat = outHsv[1]
                                value = outHsv[2]
                                hexError = false
                            }.onFailure { hexError = true }
                        } else {
                            hexError = normalized.length > 1
                        }
                    },
                    label = { Text("HEX Color") },
                    placeholder = { Text("#38BDF8") },
                    isError = hexError,
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_color_hex_input"),
                )

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = Color(0xFFAAB8C8))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onApply(currentArgb) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = currentColor,
                            contentColor = applyTextColor,
                        ),
                        modifier = Modifier.testTag("custom_color_apply_button"),
                    ) {
                        Text("Apply", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun HsvBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF151C24),
        border = BorderStroke(1.dp, Color(0xFF23303E)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(text = label, style = MonoLabelStyle, color = Color(0xFF7D90A4))
            Text(
                text = value,
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = Color(0xFFF3F7FC),
            )
        }
    }
}

private fun formatHexRgb(argb: Int): String =
    String.format(Locale.US, "#%06X", argb and 0x00FFFFFF)
