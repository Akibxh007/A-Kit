package com.example.feature.snapclean

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.AppPreferences
import com.example.data.ThemePreferencesRepository
import com.example.ui.components.mouseDragToScroll
import com.example.ui.theme.AKitTheme
import com.example.ui.theme.MonoLabelStyle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class TimerUnit {
    MINUTES,
    HOURS,
    DAYS,
}

private data class QuickTimerPreset(
    val tagKey: String,
    val labelRes: Int,
    val durationMs: Long,
)

class SnapCleanCustomTimeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val screenshotId = intent.getStringExtra(SnapCleanNotifications.EXTRA_SCREENSHOT_ID).orEmpty()
        val screenshotName = intent.getStringExtra(SnapCleanNotifications.EXTRA_SCREENSHOT_NAME)
            ?: getString(R.string.snapclean_timer_captured_fallback)
        val notificationId = intent.getIntExtra(SnapCleanNotifications.EXTRA_NOTIFICATION_ID, -1)

        if (screenshotId.isBlank()) {
            finishWithoutFlash()
            return
        }

        val themeRepo = ThemePreferencesRepository(applicationContext)

        setContent {
            val appPrefs by themeRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = AppPreferences(),
            )
            AKitTheme(
                themeMode = appPrefs.themeMode,
                dynamicColor = appPrefs.dynamicColor,
                accentSwatch = appPrefs.accentSwatch,
                customAccentArgb = appPrefs.customAccentArgb,
            ) {
                CustomRetentionTimeSheet(
                    screenshotName = screenshotName,
                    onConfirmDurationMs = { durationMs, _ ->
                        lifecycleScope.launch {
                            runCatching {
                                SnapCleanCoordinator.repository(applicationContext)
                                    .scheduleForDurationMs(screenshotId, durationMs)
                                SnapCleanSweepWorker.ensureScheduled(applicationContext)
                                SnapCleanSweepWorker.scheduleNextSweepFor(
                                    applicationContext,
                                    System.currentTimeMillis() + durationMs.coerceAtLeast(60_000L),
                                )
                            }
                            cancelNotification(notificationId)
                            finishWithoutFlash()
                        }
                    },
                    onKeepForever = {
                        lifecycleScope.launch {
                            runCatching {
                                SnapCleanCoordinator.repository(applicationContext)
                                    .markKeptForever(screenshotId)
                            }
                            cancelNotification(notificationId)
                            finishWithoutFlash()
                        }
                    },
                    onDismiss = { finishWithoutFlash() },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        suppressCloseAnimation()
    }

    private fun finishWithoutFlash() {
        finish()
        suppressCloseAnimation()
    }

    private fun suppressCloseAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun cancelNotification(notificationId: Int) {
        if (notificationId > 0) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notificationId)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomRetentionTimeSheet(
    screenshotName: String,
    onConfirmDurationMs: (durationMs: Long, displayLabel: String) -> Unit,
    onKeepForever: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedUnit by remember { mutableStateOf(TimerUnit.HOURS) }
    var sliderValue by remember { mutableFloatStateOf(12f) }
    val presetsListState = rememberLazyListState()

    val quickPresets = remember {
        listOf(
            QuickTimerPreset("5m", R.string.snapclean_timer_preset_5m, 5 * 60_000L),
            QuickTimerPreset("15m", R.string.snapclean_timer_preset_15m, 15 * 60_000L),
            QuickTimerPreset("30m", R.string.snapclean_timer_preset_30m, 30 * 60_000L),
            QuickTimerPreset("1h", R.string.snapclean_timer_preset_1h, 1 * 3_600_000L),
            QuickTimerPreset("6h", R.string.snapclean_timer_preset_6h, 6 * 3_600_000L),
            QuickTimerPreset("12h", R.string.snapclean_timer_preset_12h, 12 * 3_600_000L),
            QuickTimerPreset("24h", R.string.snapclean_timer_preset_24h, 24 * 3_600_000L),
            QuickTimerPreset("3d", R.string.snapclean_timer_preset_3d, 72 * 3_600_000L),
            QuickTimerPreset("7d", R.string.snapclean_timer_preset_7d, 168 * 3_600_000L),
        )
    }

    val roundedValue = when (selectedUnit) {
        TimerUnit.MINUTES -> sliderValue.roundToInt().coerceIn(1, 59)
        TimerUnit.HOURS -> sliderValue.roundToInt().coerceIn(1, 72)
        TimerUnit.DAYS -> sliderValue.roundToInt().coerceIn(1, 30)
    }

    val computedDurationMs = when (selectedUnit) {
        TimerUnit.MINUTES -> roundedValue * 60_000L
        TimerUnit.HOURS -> roundedValue * 3_600_000L
        TimerUnit.DAYS -> roundedValue * 86_400_000L
    }

    val formattedSelection = when (selectedUnit) {
        TimerUnit.MINUTES -> if (roundedValue == 1) {
            stringResource(R.string.snapclean_timer_unit_min_singular, roundedValue)
        } else {
            stringResource(R.string.snapclean_timer_unit_min_plural, roundedValue)
        }
        TimerUnit.HOURS -> if (roundedValue == 1) {
            stringResource(R.string.snapclean_timer_unit_hour_singular, roundedValue)
        } else {
            stringResource(R.string.snapclean_timer_unit_hour_plural, roundedValue)
        }
        TimerUnit.DAYS -> if (roundedValue == 1) {
            stringResource(R.string.snapclean_timer_unit_day_singular, roundedValue)
        } else {
            stringResource(R.string.snapclean_timer_unit_day_plural, roundedValue)
        }
    }

    val compactLabel = when (selectedUnit) {
        TimerUnit.MINUTES -> "${roundedValue}m"
        TimerUnit.HOURS -> "${roundedValue}h"
        TimerUnit.DAYS -> "${roundedValue}d"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("snapclean_custom_time_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.snapclean_timer_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = screenshotName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.snapclean_timer_close),
                    )
                }
            }

            // Quick Presets Row (includes 5m, 15m, 30m, 1h, 6h, 12h, 24h, 3d, 7d)
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = stringResource(R.string.snapclean_timer_quick_presets),
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp),
                    )
                    LazyRow(
                        state = presetsListState,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .mouseDragToScroll(presetsListState, Orientation.Horizontal),
                    ) {
                        items(items = quickPresets, key = { it.tagKey }) { preset ->
                            val presetText = stringResource(preset.labelRes)
                            Surface(
                                onClick = { onConfirmDurationMs(preset.durationMs, presetText) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f),
                                border = BorderStroke(
                                    1.dp,
                                    MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("custom_time_preset_${preset.tagKey}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Text(
                                        text = presetText,
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Fine-Grained Minutes / Hours / Days Picker
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.snapclean_timer_delete_in, formattedSelection),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.secondary,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        UnitModePill(
                            label = stringResource(R.string.snapclean_timer_unit_minutes),
                            selected = selectedUnit == TimerUnit.MINUTES,
                            onClick = {
                                selectedUnit = TimerUnit.MINUTES
                                sliderValue = sliderValue.coerceIn(1f, 59f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_time_unit_minutes"),
                        )
                        UnitModePill(
                            label = stringResource(R.string.snapclean_timer_unit_hours),
                            selected = selectedUnit == TimerUnit.HOURS,
                            onClick = {
                                selectedUnit = TimerUnit.HOURS
                                sliderValue = sliderValue.coerceIn(1f, 72f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_time_unit_hours"),
                        )
                        UnitModePill(
                            label = stringResource(R.string.snapclean_timer_unit_days),
                            selected = selectedUnit == TimerUnit.DAYS,
                            onClick = {
                                selectedUnit = TimerUnit.DAYS
                                sliderValue = sliderValue.coerceIn(1f, 30f)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_time_unit_days"),
                        )
                    }

                    Slider(
                        value = sliderValue,
                        onValueChange = { sliderValue = it },
                        valueRange = when (selectedUnit) {
                            TimerUnit.MINUTES -> 1f..59f
                            TimerUnit.HOURS -> 1f..72f
                            TimerUnit.DAYS -> 1f..30f
                        },
                        modifier = Modifier.testTag("custom_time_slider"),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onKeepForever,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("custom_time_keep_forever_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.snapclean_timer_keep_forever),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Button(
                    onClick = { onConfirmDurationMs(computedDurationMs, compactLabel) },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(50.dp)
                        .testTag("custom_time_apply_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoDelete,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.snapclean_timer_schedule, formattedSelection),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitModePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = modifier.minimumInteractiveComponentSize(),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
