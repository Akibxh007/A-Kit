package com.example.feature.deskclock

import android.app.ActivityOptions
import android.app.Application
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.feature.power.PowerTelemetryEngine
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private enum class HubOverlay {
    NONE,
    THEME_FONT,
    SETTINGS,
    WIDGETS,
}

class DeskClockViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DeskClockRepository(application.applicationContext)

    val preferences: StateFlow<DeskClockPreferences> = repository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = DeskClockPreferences(),
        )

    fun updatePreferences(transform: (DeskClockPreferences) -> DeskClockPreferences) {
        viewModelScope.launch {
            repository.update(transform)
        }
    }

    fun toggleWorldCity(zoneId: String) {
        viewModelScope.launch {
            repository.update { current ->
                val list = current.worldCityZoneIds.toMutableList()
                if (zoneId in list) {
                    if (list.size > 1) list.remove(zoneId)
                } else {
                    list.add(zoneId)
                }
                current.copy(worldCityZoneIds = list.take(18))
            }
        }
    }

    fun removeWorldCity(zoneId: String) {
        viewModelScope.launch {
            repository.update { current ->
                if (current.worldCityZoneIds.size <= 1) current
                else current.copy(worldCityZoneIds = current.worldCityZoneIds.filterNot { it == zoneId })
            }
        }
    }
}

@Composable
fun DeskClockScreen(
    viewModel: DeskClockViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val powerState by PowerTelemetryEngine.state.collectAsStateWithLifecycle()
    val appAccent = MaterialTheme.colorScheme.primary
    val palette = remember(prefs.theme, appAccent) { resolveDeskClockPalette(prefs.theme, appAccent) }
    val clockFont = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            val millisIntoSecond = System.currentTimeMillis() % 1_000L
            delay((1_000L - millisIntoSecond).coerceIn(100L, 1_000L))
        }
    }

    var activeMode by rememberSaveable { mutableStateOf(DeskClockMode.CLOCK) }
    var activeOverlay by remember { mutableStateOf(HubOverlay.NONE) }
    var showCityPicker by remember { mutableStateOf(false) }

    fun launchFullscreen(startMode: DeskClockMode = activeMode) {
        runCatching {
            val intent = Intent(context, DeskClockActivity::class.java).apply {
                putExtra(DeskClockActivity.EXTRA_INITIAL_MODE, startMode.key)
            }
            val opts = runCatching {
                ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
            }.getOrNull()
            if (opts != null) {
                context.startActivity(intent, opts)
            } else {
                context.startActivity(intent)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            val isWideLayout = maxWidth >= 600.dp
            val contentMaxWidth = if (isWideLayout) 1080.dp else 640.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = if (isWideLayout) 24.dp else 16.dp)
                    .padding(top = 8.dp, bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = contentMaxWidth),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Desk Clock Studio",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "Split-Flap Standby • World Clock • Focus Timer • 100% Free & Offline",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = "OFFLINE",
                                style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }

                    // Mode Switcher Bar
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        items(DeskClockMode.entries, key = { it.key }) { mode ->
                            val selected = activeMode == mode
                            val icon = when (mode) {
                                DeskClockMode.CLOCK -> Icons.Rounded.Schedule
                                DeskClockMode.WORLD_CLOCK -> Icons.Rounded.Public
                                DeskClockMode.FOCUS_TIMER -> Icons.Rounded.HourglassTop
                                DeskClockMode.STOPWATCH -> Icons.Rounded.Timer
                            }
                            Surface(
                                onClick = { activeMode = mode },
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier.testTag("desk_clock_mode_${mode.key}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }

                    // Responsive 2-column hero on tablets/landscape, vertical stack on phones
                    if (isWideLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            DeskClockLiveStageCard(
                                now = now,
                                prefs = prefs,
                                palette = palette,
                                powerState = powerState,
                                activeMode = activeMode,
                                onLaunchFullscreen = { launchFullscreen(activeMode) },
                                onAddCityClick = { showCityPicker = true },
                                onRemoveCity = viewModel::removeWorldCity,
                                modifier = Modifier.weight(1.25f),
                            )

                            Column(
                                modifier = Modifier.weight(0.75f),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LaunchStandbyActionCard(
                                    themeLabel = prefs.theme.label,
                                    styleLabel = prefs.clockStyle.label,
                                    onLaunchClick = { launchFullscreen(activeMode) },
                                )
                                QuickToolsColumn(
                                    prefs = prefs,
                                    onThemesClick = { activeOverlay = HubOverlay.THEME_FONT },
                                    onSettingsClick = { activeOverlay = HubOverlay.SETTINGS },
                                    onWidgetsClick = { activeOverlay = HubOverlay.WIDGETS },
                                )
                            }
                        }
                    } else {
                        DeskClockLiveStageCard(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            powerState = powerState,
                            activeMode = activeMode,
                            onLaunchFullscreen = { launchFullscreen(activeMode) },
                            onAddCityClick = { showCityPicker = true },
                            onRemoveCity = viewModel::removeWorldCity,
                            modifier = Modifier.fillMaxWidth(),
                        )

                        LaunchStandbyActionCard(
                            themeLabel = prefs.theme.label,
                            styleLabel = prefs.clockStyle.label,
                            onLaunchClick = { launchFullscreen(activeMode) },
                        )

                        QuickToolsRow(
                            prefs = prefs,
                            onThemesClick = { activeOverlay = HubOverlay.THEME_FONT },
                            onSettingsClick = { activeOverlay = HubOverlay.SETTINGS },
                            onWidgetsClick = { activeOverlay = HubOverlay.WIDGETS },
                        )
                    }

                    // Horizontal Theme Quick-Strip right inside the hub
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(
                                        text = "13 Free Offline Themes",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "Tap any atmospheric theme or open the full Theme & Font gallery",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    onClick = { activeOverlay = HubOverlay.THEME_FONT },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                ) {
                                    Text(
                                        text = "View All",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                items(DeskClockTheme.entries, key = { it.key }) { theme ->
                                    DeskClockThemeThumbnail(
                                        theme = theme,
                                        selected = prefs.theme == theme,
                                        appAccentColor = appAccent,
                                        fontFamily = clockFont,
                                        largeGridCard = false,
                                        onClick = { viewModel.updatePreferences { it.copy(theme = theme) } },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Full-Screen In-Screen Overlays (identical crisp experience to Fullscreen Standby)
        AnimatedVisibility(
            visible = activeOverlay == HubOverlay.THEME_FONT,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockThemeFontOverlay(
                selectedTheme = prefs.theme,
                selectedFont = prefs.clockFont,
                appAccentColor = appAccent,
                onSelectTheme = { theme -> viewModel.updatePreferences { it.copy(theme = theme) } },
                onSelectFont = { font -> viewModel.updatePreferences { it.copy(clockFont = font) } },
                onDismiss = { activeOverlay = HubOverlay.NONE },
            )
        }

        AnimatedVisibility(
            visible = activeOverlay == HubOverlay.SETTINGS,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockSettingsOverlay(
                prefs = prefs,
                appAccentColor = appAccent,
                onUpdate = viewModel::updatePreferences,
                onDismiss = { activeOverlay = HubOverlay.NONE },
            )
        }

        AnimatedVisibility(
            visible = activeOverlay == HubOverlay.WIDGETS,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockWidgetsOverlay(
                prefs = prefs,
                appAccentColor = appAccent,
                onUpdateWidgetDarkStyle = { dark -> viewModel.updatePreferences { it.copy(widgetDarkStyle = dark) } },
                onDismiss = { activeOverlay = HubOverlay.NONE },
            )
        }

        if (showCityPicker) {
            WorldCityPickerSheet(
                selectedZoneIds = prefs.worldCityZoneIds,
                use24Hour = prefs.use24HourFormat,
                onToggleCity = viewModel::toggleWorldCity,
                onDismiss = { showCityPicker = false },
            )
        }
    }
}

@Composable
private fun DeskClockLiveStageCard(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    powerState: com.example.feature.power.PowerTelemetryState,
    activeMode: DeskClockMode,
    onLaunchFullscreen: () -> Unit,
    onAddCityClick: () -> Unit,
    onRemoveCity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val stageHeight = when (activeMode) {
        DeskClockMode.CLOCK -> 300.dp
        DeskClockMode.WORLD_CLOCK -> 380.dp
        DeskClockMode.FOCUS_TIMER -> 360.dp
        DeskClockMode.STOPWATCH -> 350.dp
    }

    Box(
        modifier = modifier
            .height(stageHeight)
            .clip(RoundedCornerShape(28.dp))
            .let { base ->
                if (activeMode == DeskClockMode.CLOCK) {
                    base.clickable(onClick = onLaunchFullscreen)
                } else {
                    base
                }
            }
            .testTag("desk_clock_preview_stage"),
    ) {
        DeskClockBackgroundCanvas(
            theme = prefs.theme,
            appAccentColor = MaterialTheme.colorScheme.primary,
            animate = true,
            modifier = Modifier.fillMaxSize(),
        )

        when (activeMode) {
            DeskClockMode.CLOCK -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DeskClockHeaderDateBar(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            compact = true,
                        )
                        Surface(
                            onClick = onLaunchFullscreen,
                            shape = CircleShape,
                            color = palette.dockBackground,
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Fullscreen,
                                    contentDescription = "Fullscreen Standby",
                                    tint = palette.accentColor,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "FULLSCREEN",
                                    style = MonoLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                    color = palette.accentColor,
                                )
                            }
                        }
                    }

                    DeskClockPrimaryDisplay(
                        now = now,
                        prefs = prefs,
                        palette = palette,
                        compactPreview = true,
                        playSound = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )

                    DeskClockFooterBar(
                        now = now,
                        prefs = prefs,
                        palette = palette,
                        powerState = powerState,
                        compact = true,
                    )
                }
            }

            DeskClockMode.WORLD_CLOCK -> {
                WorldClockPane(
                    now = now,
                    prefs = prefs,
                    palette = palette,
                    onAddCityClick = onAddCityClick,
                    onRemoveCity = onRemoveCity,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            DeskClockMode.FOCUS_TIMER -> {
                FocusTimerPane(
                    prefs = prefs,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            DeskClockMode.STOPWATCH -> {
                StopwatchPane(
                    prefs = prefs,
                    palette = palette,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun LaunchStandbyActionCard(
    themeLabel: String,
    styleLabel: String,
    onLaunchClick: () -> Unit,
) {
    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Fullscreen Standby Mode",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Massive edge-to-edge standby clock ($styleLabel • $themeLabel) with true 3D split-flap animation, OLED pixel shift & 5-icon auto-hide dock.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onLaunchClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("launch_fullscreen_desk_clock_button"),
            ) {
                Icon(Icons.Rounded.Fullscreen, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Launch Fullscreen Desk Clock", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun QuickToolsRow(
    prefs: DeskClockPreferences,
    onThemesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onWidgetsClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DeskQuickActionTile(
            icon = Icons.Rounded.Palette,
            title = "Themes",
            subtitle = "13 Free",
            onClick = onThemesClick,
            testTag = "desk_clock_open_themes",
            modifier = Modifier.weight(1f),
        )
        DeskQuickActionTile(
            icon = Icons.Rounded.Tune,
            title = "Settings",
            subtitle = prefs.clockFont.label,
            onClick = onSettingsClick,
            testTag = "desk_clock_open_settings",
            modifier = Modifier.weight(1f),
        )
        DeskQuickActionTile(
            icon = Icons.Rounded.Widgets,
            title = "Widgets",
            subtitle = "3 Styles",
            onClick = onWidgetsClick,
            testTag = "desk_clock_open_widgets",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun QuickToolsColumn(
    prefs: DeskClockPreferences,
    onThemesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onWidgetsClick: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DeskQuickActionTile(
            icon = Icons.Rounded.Palette,
            title = "Themes & Fonts",
            subtitle = "${prefs.theme.label} • 13 Free",
            onClick = onThemesClick,
            testTag = "desk_clock_open_themes",
            modifier = Modifier.fillMaxWidth(),
        )
        DeskQuickActionTile(
            icon = Icons.Rounded.Tune,
            title = "Clock Settings",
            subtitle = "${prefs.clockStyle.label} • ${prefs.clockFont.label}",
            onClick = onSettingsClick,
            testTag = "desk_clock_open_settings",
            modifier = Modifier.fillMaxWidth(),
        )
        DeskQuickActionTile(
            icon = Icons.Rounded.Widgets,
            title = "Home Widgets",
            subtitle = "Flip, Minimal & World Clock",
            onClick = onWidgetsClick,
            testTag = "desk_clock_open_widgets",
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun DeskQuickActionTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        modifier = modifier.testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
