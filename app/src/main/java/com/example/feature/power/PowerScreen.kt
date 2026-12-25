package com.example.feature.power

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ElectricBolt
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Power
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.feature.aod.ChargingSpeedMeter
import com.example.feature.aod.resolveChargingSpeedBadge
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.SectionHeader
import com.example.ui.components.mouseDragToScroll
import com.example.ui.theme.LocalAKitDesign
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale
import kotlin.math.abs

private enum class PowerActiveSheet {
    NONE,
    DIAGNOSTICS,
    FLOATING_HUD,
    CHARGING_AOD,
    PROTECTION_ALARMS,
}

@Composable
fun PowerScreen(
    viewModel: PowerViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    entranceVisible: Boolean = true,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isAlarmPlaying by viewModel.isAlarmPlaying.collectAsStateWithLifecycle()
    val settings = state.settings
    val design = LocalAKitDesign.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeSheet by rememberSaveable { mutableStateOf(PowerActiveSheet.NONE) }
    var selectedDetailMetric by rememberSaveable { mutableStateOf<PowerMetricType?>(null) }

    // Lifecycle-aware polling (1500ms ONLY while PowerScreen is visible) & permission refresh
    DisposableEffect(lifecycleOwner) {
        viewModel.setPowerScreenVisible(true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.setPowerScreenVisible(true)
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.setPowerScreenVisible(true)
                    viewModel.refreshPermissions()
                }
                Lifecycle.Event.ON_STOP -> viewModel.setPowerScreenVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setPowerScreenVisible(false)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        viewModel.refreshPermissions()
    }

    // Dynamic accent: Emerald / Selected Accent when charging, Soft Coral/Peach when discharging
    val heroAccent = if (state.isCharging) design.chargingAccent else design.dischargingAccent

    // Live sparkline series derived from sessionSamples
    val voltageSeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { it.voltageMv.toFloat() }
    }
    val currentSeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { abs(it.currentMa).toFloat() }
    }
    val wattageSeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { it.watts }
    }
    val tempSeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { it.tempCelsius }
    }
    val healthSeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { it.healthPercent.toFloat() }
    }
    val capacitySeries = remember(state.sessionSamples) {
        buildSparklineList(state.sessionSamples) { it.estimatedCapacityMah.toFloat() }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp
        val contentMaxWidth = if (isWideLayout) 1120.dp else 640.dp

        val heroCardContent: @Composable (Modifier) -> Unit = { cardModifier ->
            LiquidGlassCard(
                shape = RoundedCornerShape(28.dp),
                accentColor = heroAccent,
                elevation = 10.dp,
                modifier = cardModifier
                    .fillMaxWidth()
                    .testTag("power_hero_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = heroAccent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = when {
                                    settings.dualCellMode -> stringResource(R.string.power_badge_dual_cell)
                                    state.isAutoDualCellDetected -> stringResource(R.string.power_badge_auto_dual)
                                    else -> stringResource(R.string.power_badge_single_cell)
                                },
                                style = MonoLabelStyle,
                                color = heroAccent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }

                        Text(
                            text = "${state.pluggedLabel.uppercase(Locale.US)} • PEAK ${String.format(Locale.US, "%.1fW", state.peakSessionWatts)}",
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    val (heroSpeedBadge, _) = resolveChargingSpeedBadge(
                        isCharging = state.isCharging,
                        watts = state.wattage,
                    )
                    PowerHeroArcGauge(
                        levelPercent = state.exactLevelPercent,
                        isCharging = state.isCharging,
                        statusText = heroSpeedBadge,
                        powerBadgeText = formatDynamicPowerBadge(state.isCharging, state.wattage),
                        estimateText = state.estimatedTimeShort,
                        accentColor = heroAccent,
                        gaugeStyle = design.gaugeStyle,
                        clockNumberStyle = design.clockNumberStyle,
                        wattage = state.wattage,
                        currentNowMa = state.currentNowMa,
                        gaugeSize = 232.dp,
                        animateFromZeroOnLaunch = true,
                        sweepReady = entranceVisible,
                    )

                    ChargingSpeedMeter(
                        style = design.chargingSpeedMeterStyle,
                        liveWatts = state.wattage,
                        peakWatts = state.peakSessionWatts,
                        isCharging = state.isCharging,
                        accentColor = heroAccent,
                        compactMode = false,
                        onDarkSurface = false,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        QuickToggleChip(
                            label = if (state.effectiveDualCellActive) "2S MODE: ON" else "2S MODE: OFF",
                            selected = state.effectiveDualCellActive,
                            onClick = { viewModel.setDualCellMode(!settings.dualCellMode) },
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("power_dual_cell_toggle"),
                        )
                        QuickToggleChip(
                            label = "UNIT: ${settings.tempUnit.symbol}",
                            selected = settings.tempUnit == TempUnit.FAHRENHEIT,
                            onClick = viewModel::toggleTempUnit,
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("power_temp_unit_toggle"),
                        )
                        LiquidGlassPill(
                            onClick = { activeSheet = PowerActiveSheet.DIAGNOSTICS },
                            shape = CircleShape,
                            accentColor = heroAccent,
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("power_calibration_button"),
                        ) {
                            Box(
                                modifier = Modifier
                                    .height(38.dp)
                                    .padding(horizontal = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Battery calibration",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        val aodLaunchCardContent: @Composable (Modifier) -> Unit = { cardModifier ->
            LiquidGlassCard(
                modifier = cardModifier
                    .fillMaxWidth()
                    .testTag("power_aod_card"),
                shape = RoundedCornerShape(24.dp),
                accentColor = MaterialTheme.colorScheme.primary,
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
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Bedtime,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.power_aod_card_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${settings.aodStyle.title} • ${design.clockNumberStyle.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        IconButton(
                            onClick = { activeSheet = PowerActiveSheet.CHARGING_AOD },
                            modifier = Modifier.testTag("power_aod_customize_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Customize Charging AOD",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }

                    Button(
                        onClick = { context.startActivity(viewModel.buildChargingAodIntent()) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("launch_charging_aod_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.power_launch_aod),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }

        val bentoMetricsGridContent: @Composable (Modifier) -> Unit = { gridModifier ->
            val voltageText = if (state.rawVoltageMv > 0) "${state.rawVoltageMv} mV" else "-- mV"
            val voltageSub = if (state.rawVoltageMv > 0) {
                String.format(Locale.US, "%.2f V single-cell", state.rawVoltageMv / 1000f)
            } else {
                "Single-cell"
            }
            val currentText = "${if (state.currentNowMa > 0) "+" else ""}${state.currentNowMa} mA"
            val wattageText = String.format(Locale.US, "%.1f W", state.wattage)
            val tempText = if (state.hasLiveReading) {
                settings.tempUnit.format(state.temperatureCelsius)
            } else {
                "--"
            }
            val healthText = "${state.healthEstimatePercent}%"
            val healthSubtext = if (state.isActivelyCalibratingHealth) {
                "${state.healthLabel} • Calibrating (+${state.activeCalibrationDeltaPct}%)"
            } else {
                "${state.healthLabel} • ${state.healthSource.shortLabel}"
            }
            val maxCapValue = "${state.estimatedCapacityMah} mAh"
            val maxCapSubtext = if (state.healthSource == BatteryHealthSource.BASELINE_PENDING_CALIBRATION) {
                "Design ${settings.designCapacityMah} mAh • Calibrating on next charge"
            } else {
                "Design ${settings.designCapacityMah} mAh • ${state.healthSource.shortLabel}"
            }

            Column(
                modifier = gridModifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                StaggeredEntranceItem(index = 2, visible = entranceVisible) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_voltage),
                            value = voltageText,
                            subtext = voltageSub,
                            icon = Icons.Rounded.ElectricBolt,
                            accentColor = design.chargingAccent,
                            sparklineValues = voltageSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.VOLTAGE },
                            testTagName = "bento_metric_voltage",
                            modifier = Modifier.weight(1f),
                        )
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_current),
                            value = currentText,
                            subtext = if (state.isCharging) stringResource(R.string.power_sub_inflow) else stringResource(R.string.power_sub_draw),
                            icon = Icons.Rounded.Bolt,
                            accentColor = heroAccent,
                            sparklineValues = currentSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.CURRENT },
                            testTagName = "bento_metric_current",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StaggeredEntranceItem(index = 3, visible = entranceVisible) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_wattage),
                            value = wattageText,
                            subtext = String.format(Locale.US, "Peak %.1f W", state.peakSessionWatts),
                            icon = Icons.Rounded.Speed,
                            accentColor = MaterialTheme.colorScheme.primary,
                            sparklineValues = wattageSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.WATTAGE },
                            testTagName = "bento_metric_wattage",
                            modifier = Modifier.weight(1f),
                        )
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_temperature),
                            value = tempText,
                            subtext = if (state.temperatureCelsius >= settings.overheatThresholdC) {
                                stringResource(R.string.power_sub_above_limit)
                            } else {
                                stringResource(R.string.power_sub_nominal)
                            },
                            icon = Icons.Rounded.Thermostat,
                            accentColor = design.dischargingAccent,
                            sparklineValues = tempSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.TEMPERATURE },
                            testTagName = "bento_metric_temp",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StaggeredEntranceItem(index = 4, visible = entranceVisible) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_health),
                            value = healthText,
                            subtext = healthSubtext,
                            icon = Icons.Rounded.HealthAndSafety,
                            accentColor = design.chargingAccent,
                            sparklineValues = healthSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.HEALTH },
                            testTagName = "power_health_card",
                            modifier = Modifier.weight(1f),
                        )
                        BentoMetricCard(
                            label = stringResource(R.string.power_label_plugged),
                            value = state.pluggedLabel,
                            subtext = state.statusLabel,
                            icon = Icons.Rounded.Power,
                            accentColor = heroAccent,
                            sparklineValues = wattageSeries,
                            onClick = { selectedDetailMetric = PowerMetricType.PLUGGED },
                            testTagName = "bento_metric_plugged",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                StaggeredEntranceItem(index = 5, visible = entranceVisible) {
                    BentoMetricCard(
                        label = stringResource(R.string.power_label_max_capacity),
                        value = maxCapValue,
                        subtext = maxCapSubtext,
                        icon = Icons.Rounded.BatteryStd,
                        accentColor = MaterialTheme.colorScheme.primary,
                        sparklineValues = capacitySeries,
                        onClick = { selectedDetailMetric = PowerMetricType.MAX_CAPACITY },
                        testTagName = "bento_metric_capacity",
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        val powerListState = rememberLazyListState()
        LazyColumn(
            state = powerListState,
            modifier = Modifier
                .fillMaxSize()
                .mouseDragToScroll(powerListState)
                .testTag("power_screen_list"),
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        // Optional Active Alarm Alert Banner
        if (state.activeAlertMessage != null) {
            item(key = "power_active_alert") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .testTag("power_alert_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = state.activeAlertMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        IconButton(onClick = viewModel::dismissActiveAlert) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss alert",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    }
                }
            }
        }

        if (isWideLayout) {
            // TABLET & LANDSCAPE 2-COLUMN DASHBOARD:
            // Left: Battery Gauge, Speed Meter & Quick Toggles
            // Right: AMOLED Charging AOD Card + 2-Column Live Hardware Metrics Grid
            item(key = "power_wide_dashboard") {
                Row(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("power_wide_two_column_dashboard"),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    StaggeredEntranceItem(
                        index = 0,
                        visible = entranceVisible,
                        modifier = Modifier.weight(0.92f),
                    ) {
                        heroCardContent(Modifier)
                    }

                    Column(
                        modifier = Modifier.weight(1.08f),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        StaggeredEntranceItem(index = 1, visible = entranceVisible) {
                            aodLaunchCardContent(Modifier)
                        }
                        StaggeredEntranceItem(index = 2, visible = entranceVisible) {
                            SectionHeader(
                                title = stringResource(R.string.power_section_live),
                                badgeText = state.technology.uppercase(Locale.US),
                            )
                        }
                        bentoMetricsGridContent(Modifier)
                    }
                }
            }
        } else {
            // 1. Minimal, Dynamic Power Hero Section (270-Degree Arc Gauge + Power Pill)
            item(key = "power_hero_gauge") {
                StaggeredEntranceItem(index = 0, visible = entranceVisible) {
                    heroCardContent(Modifier.widthIn(max = 640.dp))
                }
            }

            // 2. AMOLED Charging AOD Quick-Launch Card directly below Hero Gauge
            item(key = "power_aod_card") {
                StaggeredEntranceItem(index = 1, visible = entranceVisible) {
                    aodLaunchCardContent(Modifier.widthIn(max = 640.dp))
                }
            }

            // 3. 2-Column Live Telemetry Bento Grid (with animated sparkline backgrounds)
            item(key = "power_bento_header") {
                StaggeredEntranceItem(index = 2, visible = entranceVisible) {
                    SectionHeader(
                        title = stringResource(R.string.power_section_live),
                        badgeText = state.technology.uppercase(Locale.US),
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }

            item(key = "power_bento_grid") {
                bentoMetricsGridContent(Modifier.widthIn(max = 640.dp))
            }
        }

        // 4. Charging AOD & Protection Guards Section
        item(key = "power_tools_header") {
            Spacer(modifier = Modifier.height(2.dp))
            StaggeredEntranceItem(index = 5, visible = entranceVisible) {
                SectionHeader(
                    title = stringResource(R.string.power_section_guards),
                    badgeText = stringResource(R.string.power_badge_all_unlocked),
                    modifier = Modifier.widthIn(max = contentMaxWidth),
                )
            }
        }

        item(key = "power_status_banner") {
            val hudActive = settings.hudEnabled && state.overlayPermissionGranted
            StaggeredEntranceItem(index = 6, visible = entranceVisible) {
                LiquidGlassCard(
                    onClick = { activeSheet = PowerActiveSheet.FLOATING_HUD },
                    shape = RoundedCornerShape(24.dp),
                    selected = hudActive,
                    accentColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("power_hud_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Box(
                                    modifier = Modifier.size(40.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Layers,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = if (hudActive) "Floating Pill Active" else "Floating Overlay Pill",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = when {
                                        !state.overlayPermissionGranted -> "Tap to grant overlay access & style"
                                        hudActive -> "${design.floatingPillStyle.label} • Live HUD monitoring"
                                        else -> "Draggable live W / mA / temp pill"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Switch(
                            checked = hudActive,
                            onCheckedChange = { enable ->
                                if (enable && !state.overlayPermissionGranted) {
                                    activeSheet = PowerActiveSheet.FLOATING_HUD
                                } else {
                                    viewModel.setHudEnabled(enable)
                                }
                            },
                            modifier = Modifier.testTag("power_hud_quick_switch"),
                        )
                    }
                }
            }
        }

        item(key = "power_alarms_card_item") {
            StaggeredEntranceItem(index = 7, visible = entranceVisible) {
                LiquidGlassCard(
                    onClick = { activeSheet = PowerActiveSheet.PROTECTION_ALARMS },
                    shape = RoundedCornerShape(24.dp),
                    selected = settings.activeAlarmCount > 0,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("power_alarms_card"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                        ) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                            ) {
                                Box(
                                    modifier = Modifier.size(42.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Security,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = "Smart Protection Alarms",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "High ${settings.highChargeThreshold}% • Low ${settings.lowBatteryThreshold}% • Thermal ${settings.tempUnit.format(settings.overheatThresholdC.toFloat())}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = if (settings.activeAlarmCount > 0) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = if (settings.activeAlarmCount > 0) {
                                    "${settings.activeAlarmCount} ACTIVE"
                                } else {
                                    "CONFIGURE"
                                },
                                style = MonoLabelStyle,
                                color = if (settings.activeAlarmCount > 0) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }

        // 4b. Last Charging Session Summary & Live Telemetry Graph (W / °C)
        if (isWideLayout) {
            item(key = "power_wide_session_and_live_graph") {
                StaggeredEntranceItem(index = 7, visible = entranceVisible) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = contentMaxWidth)
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        LastChargingSessionCard(
                            record = state.sessionHistory.firstOrNull(),
                            tempUnit = settings.tempUnit,
                            summaryNotificationEnabled = settings.chargingSummaryNotificationEnabled,
                            onToggleSummaryNotification = viewModel::setChargingSummaryNotificationEnabled,
                            modifier = Modifier.weight(0.92f),
                        )
                        LiveTelemetryGraphCard(
                            samples = state.sessionSamples,
                            currentWatts = state.wattage,
                            currentTempC = state.temperatureCelsius,
                            tempUnit = settings.tempUnit,
                            modifier = Modifier.weight(1.08f),
                        )
                    }
                }
            }
        } else {
            item(key = "power_last_charging_session") {
                StaggeredEntranceItem(index = 7, visible = entranceVisible) {
                    LastChargingSessionCard(
                        record = state.sessionHistory.firstOrNull(),
                        tempUnit = settings.tempUnit,
                        summaryNotificationEnabled = settings.chargingSummaryNotificationEnabled,
                        onToggleSummaryNotification = viewModel::setChargingSummaryNotificationEnabled,
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }

            item(key = "power_live_telemetry_graph") {
                StaggeredEntranceItem(index = 8, visible = entranceVisible) {
                    LiveTelemetryGraphCard(
                        samples = state.sessionSamples,
                        currentWatts = state.wattage,
                        currentTempC = state.temperatureCelsius,
                        tempUnit = settings.tempUnit,
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }
        }

        // 5. Unlocked Pro Charts Section
        item(key = "power_charts_header") {
            Spacer(modifier = Modifier.height(2.dp))
            StaggeredEntranceItem(index = 7, visible = entranceVisible) {
                SectionHeader(
                    title = "Live Analytics Charts",
                    badgeText = "CANVAS LIVE",
                    modifier = Modifier.widthIn(max = contentMaxWidth),
                )
            }
        }

        if (isWideLayout) {
            item(key = "power_wide_charts_row") {
                Row(
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    ChargingPowerByLevelCard(
                        brackets = state.bracketStats,
                        currentLevelPercent = state.levelPercent,
                        currentWatts = state.wattage,
                        modifier = Modifier.weight(1f),
                    )
                    LiveThermalSpeedChartCard(
                        samples = state.sessionSamples,
                        tempUnit = settings.tempUnit,
                        peakWatts = state.peakSessionWatts,
                        sessionHistory = state.sessionHistory,
                        onSaveSnapshot = viewModel::saveSessionSnapshot,
                        onClearHistory = viewModel::clearLocalAnalytics,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            item(key = "power_level_bar_chart") {
                StaggeredEntranceItem(index = 8, visible = entranceVisible) {
                    ChargingPowerByLevelCard(
                        brackets = state.bracketStats,
                        currentLevelPercent = state.levelPercent,
                        currentWatts = state.wattage,
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }

            item(key = "power_thermal_speed_chart") {
                StaggeredEntranceItem(index = 9, visible = entranceVisible) {
                    LiveThermalSpeedChartCard(
                        samples = state.sessionSamples,
                        tempUnit = settings.tempUnit,
                        peakWatts = state.peakSessionWatts,
                        sessionHistory = state.sessionHistory,
                        onSaveSnapshot = viewModel::saveSessionSnapshot,
                        onClearHistory = viewModel::clearLocalAnalytics,
                        modifier = Modifier.widthIn(max = 640.dp),
                    )
                }
            }
        }
        }
    }

    // Active Bottom Sheet Router
    when (activeSheet) {
        PowerActiveSheet.DIAGNOSTICS -> {
            PowerDiagnosticsSheet(
                state = state,
                onToggleDualCell = viewModel::setDualCellMode,
                onSelectTempUnit = viewModel::setTempUnit,
                onSelectDesignCapacity = viewModel::setDesignCapacityMah,
                onResetAutoCapacity = viewModel::resetAutoDesignCapacity,
                onDismiss = { activeSheet = PowerActiveSheet.NONE },
            )
        }

        PowerActiveSheet.FLOATING_HUD -> {
            FloatingHudConfigSheet(
                state = state,
                onToggleHud = viewModel::setHudEnabled,
                onRequestOverlayPermission = {
                    runCatching { context.startActivity(viewModel.buildOverlayPermissionIntent()) }
                },
                onChangeOpacity = viewModel::setHudOpacity,
                onSelectAccent = viewModel::setHudAccent,
                onDismiss = { activeSheet = PowerActiveSheet.NONE },
            )
        }

        PowerActiveSheet.CHARGING_AOD -> {
            ChargingAodConfigSheet(
                settings = settings,
                onSelectStyle = viewModel::setAodStyle,
                onSelectAccent = viewModel::setAodAccent,
                onLaunchAod = { context.startActivity(viewModel.buildChargingAodIntent()) },
                onDismiss = { activeSheet = PowerActiveSheet.NONE },
            )
        }

        PowerActiveSheet.PROTECTION_ALARMS -> {
            ProtectionAlarmsSheet(
                state = state,
                onRequestNotificationPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                onToggleHighCharge = viewModel::setHighChargeAlarm,
                onChangeHighThreshold = viewModel::setHighChargeThreshold,
                onToggleLowBattery = viewModel::setLowBatteryAlarm,
                onChangeLowThreshold = viewModel::setLowBatteryThreshold,
                onToggleOverheat = viewModel::setOverheatAlarm,
                onChangeOverheatThreshold = viewModel::setOverheatThreshold,
                onToggleAlarmSound = viewModel::setAlarmSoundEnabled,
                onToggleSummaryNotification = viewModel::setChargingSummaryNotificationEnabled,
                isAlarmPlaying = isAlarmPlaying,
                onTestAlert = viewModel::testAlarmSoundAndVibration,
                onDismiss = { activeSheet = PowerActiveSheet.NONE },
            )
        }

        PowerActiveSheet.NONE -> Unit
    }

    selectedDetailMetric?.let { metric ->
        PowerMetricDetailSheet(
            metricType = metric,
            state = state,
            onToggleTempUnit = viewModel::toggleTempUnit,
            onSelectDesignCapacity = viewModel::setDesignCapacityMah,
            onResetAutoCapacity = viewModel::resetAutoDesignCapacity,
            onDismiss = { selectedDetailMetric = null },
        )
    }
}

@Composable
private fun StaggeredEntranceItem(
    index: Int,
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val staggerDelayMs = (index.coerceAtLeast(0) * 50).coerceAtMost(450)
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(
            animationSpec = tween(
                durationMillis = 340,
                delayMillis = staggerDelayMs,
                easing = FastOutSlowInEasing,
            ),
        ) + slideInVertically(
            animationSpec = tween(
                durationMillis = 380,
                delayMillis = staggerDelayMs,
                easing = FastOutSlowInEasing,
            ),
            initialOffsetY = { 28 },
        ),
    ) {
        content()
    }
}

@Composable
private fun QuickToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassPill(
        onClick = onClick,
        selected = selected,
        shape = CircleShape,
        accentColor = MaterialTheme.colorScheme.primary,
        modifier = modifier.height(38.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MonoLabelStyle.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
