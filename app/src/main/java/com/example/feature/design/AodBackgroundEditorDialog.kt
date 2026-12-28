package com.example.feature.design

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.AppPreferences
import com.example.feature.aod.AodBatteryDetailsRow
import com.example.feature.aod.AodClockDisplay
import com.example.feature.aod.AodSpeedometerGauge
import com.example.feature.aod.ResolvedAodMetric
import com.example.feature.power.PowerTelemetryState
import com.example.ui.theme.MonoLabelStyle
import kotlin.math.roundToInt

private const val DEFAULT_DIM_VALUE = 0.45f
private const val DEFAULT_BLUR_VALUE = 0.20f

/**
 * Full-screen live modal editor for Custom Charging AOD background photos.
 *
 * Keeps a true-to-life Charging AOD preview pinned in the top section and the Dim, Soft Blur,
 * Reset, and Apply controls pinned directly below so users never have to scroll to inspect edits.
 */
@Composable
fun AodBackgroundEditorDialog(
    bitmap: Bitmap,
    preferences: AppPreferences,
    powerState: PowerTelemetryState,
    accentColor: Color,
    timeText: String,
    dateText: String,
    metrics: List<ResolvedAodMetric>,
    onApply: (dim: Float, blur: Float) -> Unit,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    var draftDim by remember(preferences.aodCustomBgDim, preferences.aodCustomBgVersion) {
        mutableFloatStateOf(preferences.aodCustomBgDim.coerceIn(0f, 0.90f))
    }
    var draftBlur by remember(preferences.aodCustomBgBlur, preferences.aodCustomBgVersion) {
        mutableFloatStateOf(preferences.aodCustomBgBlur.coerceIn(0f, 1f))
    }
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val darkTextOnAccent = accentColor.luminance() > 0.42f

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF05070B))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("aod_bg_editor_dialog"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // Header bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.design_bg_editor_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.design_bg_editor_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("aod_bg_editor_close_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.cd_dismiss),
                            tint = Color.White.copy(alpha = 0.85f),
                        )
                    }
                }

                // Fixed live Charging AOD preview (fills all remaining vertical space cleanly)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.Black)
                        .border(
                            width = 1.5.dp,
                            color = accentColor.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(28.dp),
                        )
                        .testTag("aod_bg_editor_live_preview"),
                    contentAlignment = Alignment.Center,
                ) {
                    val blurModifier = if (blurSupported && draftBlur > 0.01f) {
                        Modifier.blur((draftBlur * 28f).dp)
                    } else {
                        Modifier
                    }

                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.design_custom_bg_title),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(blurModifier),
                    )

                    // Dim scrim controlled instantaneously by the slider
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = draftDim.coerceIn(0f, 0.90f))),
                    )

                    // Subtle vignette for crisp clock & telemetry readability
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.35f),
                                    ),
                                ),
                            ),
                    )

                    // True-to-life live AOD overlay
                    val previewPercent = if (powerState.hasLiveReading) powerState.exactLevelPercent else 74.2f
                    val previewWatts = if (powerState.hasLiveReading) powerState.wattage else 33.4f
                    val previewMa = if (powerState.hasLiveReading) powerState.currentNowMa else 4250
                    val previewCharging = if (powerState.hasLiveReading) powerState.isCharging else true

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 20.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AodClockDisplay(
                            clockStyle = preferences.clockNumberStyle,
                            timeText = timeText,
                            dateText = dateText,
                            accent = accentColor,
                            scaleFactor = 0.85f,
                        )

                        AodSpeedometerGauge(
                            levelPercent = previewPercent,
                            wattage = previewWatts,
                            currentNowMa = previewMa,
                            isCharging = previewCharging,
                            gaugeStyle = preferences.gaugeStyle,
                            clockNumberStyle = preferences.clockNumberStyle,
                            accentColor = accentColor,
                            gaugeSize = 188.dp,
                            amoledMode = true,
                            showWattsInsteadOfMa = preferences.showWattsInsteadOfMa,
                        )

                        AodBatteryDetailsRow(
                            style = preferences.batteryDetailsStyle,
                            metrics = metrics.take(3),
                            accent = accentColor,
                            scaleFactor = 0.92f,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                // Bottom live controls sheet (fixed, non-scrolling)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF101621).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Dim / Opacity slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.design_custom_bg_dim),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                                Text(
                                    text = "${(draftDim * 100f).roundToInt()}%",
                                    style = MonoLabelStyle.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    ),
                                    color = accentColor,
                                )
                            }
                            Slider(
                                value = draftDim,
                                onValueChange = { draftDim = it.coerceIn(0f, 0.90f) },
                                valueRange = 0f..0.90f,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                                ),
                                modifier = Modifier.testTag("aod_bg_editor_dim_slider"),
                            )
                        }

                        // Soft Blur slider
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.design_custom_bg_blur),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White,
                                )
                                Text(
                                    text = if (blurSupported) {
                                        "${(draftBlur * 100f).roundToInt()}%"
                                    } else {
                                        stringResource(R.string.design_bg_editor_blur_na)
                                    },
                                    style = MonoLabelStyle.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                    ),
                                    color = if (blurSupported) accentColor else Color.White.copy(alpha = 0.5f),
                                )
                            }
                            Slider(
                                value = draftBlur,
                                onValueChange = { draftBlur = it.coerceIn(0f, 1f) },
                                valueRange = 0f..1f,
                                enabled = blurSupported,
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.16f),
                                ),
                                modifier = Modifier.testTag("aod_bg_editor_blur_slider"),
                            )
                            if (!blurSupported) {
                                Text(
                                    text = stringResource(R.string.design_custom_bg_blur_fallback),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.55f),
                                )
                            }
                        }

                        // Action row: Reset + Apply
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    draftDim = DEFAULT_DIM_VALUE
                                    draftBlur = DEFAULT_BLUR_VALUE
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("aod_bg_editor_reset_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.design_bg_editor_reset),
                                    color = Color.White,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            Button(
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onApply(draftDim, draftBlur)
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = if (darkTextOnAccent) Color(0xFF070C10) else Color.White,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("aod_bg_editor_apply_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.design_bg_editor_apply),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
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
}
