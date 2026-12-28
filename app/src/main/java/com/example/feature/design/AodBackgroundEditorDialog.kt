package com.example.feature.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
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
 * Full-screen responsive `Scaffold`-based modal editor for Custom Charging AOD background photos.
 *
 * - Uses `contentWindowInsets = WindowInsets(0)` and applies insets explicitly per bar/container
 *   to avoid double padding or clipping on phones, tablets, cutouts, and 3-button navigation bars.
 * - Top bar stays pinned with Close (`X`), title/subtitle, and a quick compact Apply pill button.
 * - Portrait mode pins Reset and Apply in `Scaffold.bottomBar` above the system navigation bar and
 *   sizes the preview via an outer `BoxWithConstraints` wrapping a vertically scrollable column.
 * - Landscape mode leaves `bottomBar` empty so the preview uses full height on the left while
 *   sliders scroll independently above pinned Reset/Apply controls on the right.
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
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var draftDim by remember(preferences.aodCustomBgDim, preferences.aodCustomBgVersion) {
        mutableFloatStateOf(preferences.aodCustomBgDim.coerceIn(0f, 0.90f))
    }
    var draftBlur by remember(preferences.aodCustomBgBlur, preferences.aodCustomBgVersion) {
        mutableFloatStateOf(preferences.aodCustomBgBlur.coerceIn(0f, 1f))
    }
    val blurSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val darkTextOnAccent = accentColor.luminance() > 0.42f

    val onClose = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onDismiss()
    }
    val onReset = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        draftDim = DEFAULT_DIM_VALUE
        draftBlur = DEFAULT_BLUR_VALUE
    }
    val onConfirmApply = {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onApply(draftDim, draftBlur)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        SideEffect {
            runCatching {
                val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                WindowCompat.setDecorFitsSystemWindows(window, false)
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("aod_bg_editor_dialog"),
            containerColor = Color(0xFF05070B),
            contentColor = Color.White,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AodEditorTopBar(
                    accentColor = accentColor,
                    darkTextOnAccent = darkTextOnAccent,
                    onDismiss = onClose,
                    onApply = onConfirmApply,
                )
            },
            bottomBar = {
                if (!isLandscape) {
                    Surface(
                        color = Color(0xFF0A0F18),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = Color.White.copy(alpha = 0.08f),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                AodEditorActionBar(
                                    accentColor = accentColor,
                                    darkTextOnAccent = darkTextOnAccent,
                                    onReset = onReset,
                                    onApply = onConfirmApply,
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .navigationBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AodLivePreviewCard(
                        bitmap = bitmap,
                        preferences = preferences,
                        powerState = powerState,
                        accentColor = accentColor,
                        timeText = timeText,
                        dateText = dateText,
                        metrics = metrics,
                        draftDim = draftDim,
                        draftBlur = draftBlur,
                        blurSupported = blurSupported,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AodEditorSlidersCard(
                                draftDim = draftDim,
                                draftBlur = draftBlur,
                                blurSupported = blurSupported,
                                accentColor = accentColor,
                                onDimChange = { draftDim = it.coerceIn(0f, 0.90f) },
                                onBlurChange = { draftBlur = it.coerceIn(0f, 1f) },
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp),
                        ) {
                            AodEditorActionBar(
                                accentColor = accentColor,
                                darkTextOnAccent = darkTextOnAccent,
                                onReset = onReset,
                                onApply = onConfirmApply,
                            )
                        }
                    }
                }
            } else {
                // BoxWithConstraints stays OUTSIDE verticalScroll so maxHeight is always finite.
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                        ),
                ) {
                    val previewHeight = (maxHeight * 0.56f).coerceIn(220.dp, 540.dp)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AodLivePreviewCard(
                            bitmap = bitmap,
                            preferences = preferences,
                            powerState = powerState,
                            accentColor = accentColor,
                            timeText = timeText,
                            dateText = dateText,
                            metrics = metrics,
                            draftDim = draftDim,
                            draftBlur = draftBlur,
                            blurSupported = blurSupported,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(previewHeight),
                        )

                        AodEditorSlidersCard(
                            draftDim = draftDim,
                            draftBlur = draftBlur,
                            blurSupported = blurSupported,
                            accentColor = accentColor,
                            onDimChange = { draftDim = it.coerceIn(0f, 0.90f) },
                            onBlurChange = { draftBlur = it.coerceIn(0f, 1f) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AodEditorTopBar(
    accentColor: Color,
    darkTextOnAccent: Boolean,
    onDismiss: () -> Unit,
    onApply: () -> Unit,
) {
    Surface(
        color = Color(0xFF0A0F18),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
                    )
                    .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("aod_bg_editor_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_dismiss),
                        tint = Color.White.copy(alpha = 0.88f),
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 4.dp),
                ) {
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

                Button(
                    onClick = onApply,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = if (darkTextOnAccent) Color(0xFF070C10) else Color.White,
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .heightIn(min = 36.dp)
                        .testTag("aod_bg_editor_top_apply_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.design_bg_editor_apply),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(
                thickness = 1.dp,
                color = Color.White.copy(alpha = 0.08f),
            )
        }
    }
}

@Composable
private fun AodLivePreviewCard(
    bitmap: Bitmap,
    preferences: AppPreferences,
    powerState: PowerTelemetryState,
    accentColor: Color,
    timeText: String,
    dateText: String,
    metrics: List<ResolvedAodMetric>,
    draftDim: Float,
    draftBlur: Float,
    blurSupported: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(Color.Black)
            .border(
                width = 1.5.dp,
                color = accentColor.copy(alpha = 0.35f),
                shape = RoundedCornerShape(26.dp),
            )
            .testTag("aod_bg_editor_live_preview"),
        contentAlignment = Alignment.Center,
    ) {
        val innerPadVertical = (maxHeight * 0.05f).coerceIn(10.dp, 22.dp)
        val innerPadHorizontal = (maxWidth * 0.05f).coerceIn(12.dp, 20.dp)
        val verticalBudget = (maxHeight - innerPadVertical * 2).coerceAtLeast(140.dp)
        val clockScale = (verticalBudget / 500.dp).coerceIn(0.45f, 0.88f)
        val detailsScale = (verticalBudget / 470.dp).coerceIn(0.55f, 0.94f)
        val maxGaugeByHeight = verticalBudget * 0.44f
        val maxGaugeByWidth = (maxWidth - innerPadHorizontal * 2).coerceAtLeast(100.dp) * 0.68f
        val gaugeSize = min(maxGaugeByHeight, maxGaugeByWidth).coerceIn(88.dp, 208.dp)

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

        // True-to-life live AOD overlay scaled responsively to the preview container
        val previewPercent = if (powerState.hasLiveReading) powerState.exactLevelPercent else 74.2f
        val previewWatts = if (powerState.hasLiveReading) powerState.wattage else 33.4f
        val previewMa = if (powerState.hasLiveReading) powerState.currentNowMa else 4250
        val previewCharging = if (powerState.hasLiveReading) powerState.isCharging else true

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = innerPadHorizontal, vertical = innerPadVertical),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            AodClockDisplay(
                clockStyle = preferences.clockNumberStyle,
                timeText = timeText,
                dateText = dateText,
                accent = accentColor,
                scaleFactor = clockScale,
            )

            AodSpeedometerGauge(
                levelPercent = previewPercent,
                wattage = previewWatts,
                currentNowMa = previewMa,
                isCharging = previewCharging,
                gaugeStyle = preferences.gaugeStyle,
                clockNumberStyle = preferences.clockNumberStyle,
                accentColor = accentColor,
                gaugeSize = gaugeSize,
                amoledMode = true,
                showWattsInsteadOfMa = preferences.showWattsInsteadOfMa,
            )

            AodBatteryDetailsRow(
                style = preferences.batteryDetailsStyle,
                metrics = metrics.take(3),
                accent = accentColor,
                scaleFactor = detailsScale,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun AodEditorSlidersCard(
    draftDim: Float,
    draftBlur: Float,
    blurSupported: Boolean,
    accentColor: Color,
    onDimChange: (Float) -> Unit,
    onBlurChange: (Float) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF101621).copy(alpha = 0.94f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Dim / Opacity slider
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.design_custom_bg_dim),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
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
                    onValueChange = onDimChange,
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
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.design_custom_bg_blur),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp),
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
                    onValueChange = onBlurChange,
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
        }
    }
}

@Composable
private fun AodEditorActionBar(
    accentColor: Color,
    darkTextOnAccent: Boolean,
    onReset: () -> Unit,
    onApply: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(
            onClick = onReset,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            modifier = Modifier
                .heightIn(min = 48.dp)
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
                overflow = TextOverflow.Ellipsis,
            )
        }

        Button(
            onClick = onApply,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = if (darkTextOnAccent) Color(0xFF070C10) else Color.White,
            ),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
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
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
