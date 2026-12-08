package com.example.feature.deskclock

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemePreferencesRepository
import com.example.feature.power.PowerTelemetryEngine
import com.example.ui.theme.AKitTheme
import com.example.ui.theme.MonoLabelStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

private enum class FullscreenOverlay {
    NONE,
    THEME_FONT,
    SETTINGS,
    WIDGETS,
    CITY_PICKER,
}

/**
 * Fullscreen edge-to-edge Desk Clock Standby Activity.
 * - Solid opaque root backdrop + zero-ghosting activity transitions.
 * - All pickers/sheets render as in-screen Compose overlays inside the root Box so Android's
 *   status bar and navigation bar stay strictly hidden (`BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`).
 * - Sleek 5-icon floating translucent bottom dock (no tiny text labels) that fades on tap
 *   and auto-hides after 4 seconds of inactivity.
 */
class DeskClockActivity : ComponentActivity() {

    private lateinit var deskClockRepository: DeskClockRepository
    private lateinit var themeRepository: ThemePreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        disableTransitionGhosting()
        hideSystemBars()

        deskClockRepository = DeskClockRepository(applicationContext)
        themeRepository = ThemePreferencesRepository(applicationContext)
        val initialAppPrefs = themeRepository.readCachedInitialPreferences()
        val initialModeKey = intent?.getStringExtra(EXTRA_INITIAL_MODE)
        val initialMode = DeskClockMode.entries.firstOrNull { it.key == initialModeKey } ?: DeskClockMode.CLOCK

        setContent {
            val appPrefs by themeRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = initialAppPrefs)
            val deskPrefs by deskClockRepository.preferencesFlow.collectAsStateWithLifecycle(initialValue = DeskClockPreferences())
            val powerState by PowerTelemetryEngine.state.collectAsStateWithLifecycle()
            val scope = rememberCoroutineScope()

            AKitTheme(
                themeMode = appPrefs.themeMode,
                dynamicColor = appPrefs.dynamicColor,
                uiStyle = appPrefs.uiStyle,
                appFontFamily = appPrefs.appFontFamily,
                aodBackgroundTheme = appPrefs.aodBackgroundTheme,
                chargingSpeedMeterStyle = appPrefs.chargingSpeedMeterStyle,
                gaugeStyle = appPrefs.gaugeStyle,
                floatingPillStyle = appPrefs.floatingPillStyle,
                clockNumberStyle = appPrefs.clockNumberStyle,
                accentSwatch = appPrefs.accentSwatch,
                use24HourTime = appPrefs.use24HourTime,
            ) {
                DeskClockFullscreenContent(
                    prefs = deskPrefs,
                    powerState = powerState,
                    initialMode = initialMode,
                    onUpdatePrefs = { transform ->
                        scope.launch { deskClockRepository.update(transform) }
                    },
                    onToggleWorldCity = { zoneId ->
                        scope.launch {
                            deskClockRepository.update { current ->
                                val list = current.worldCityZoneIds.toMutableList()
                                if (zoneId in list) {
                                    if (list.size > 1) list.remove(zoneId)
                                } else {
                                    list.add(zoneId)
                                }
                                current.copy(worldCityZoneIds = list.take(18))
                            }
                        }
                    },
                    onRemoveWorldCity = { zoneId ->
                        scope.launch {
                            deskClockRepository.update { current ->
                                if (current.worldCityZoneIds.size <= 1) current
                                else current.copy(worldCityZoneIds = current.worldCityZoneIds.filterNot { it == zoneId })
                            }
                        }
                    },
                    onApplyDimAlpha = { alpha ->
                        runCatching {
                            val lp = window.attributes
                            lp.screenBrightness = alpha
                            window.attributes = lp
                        }
                    },
                    onExit = {
                        finish()
                        disableCloseGhosting()
                    },
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() {
        runCatching {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
    }

    @Suppress("DEPRECATION")
    private fun disableTransitionGhosting() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            } else {
                overridePendingTransition(0, 0)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun disableCloseGhosting() {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
            } else {
                overridePendingTransition(0, 0)
            }
        }
    }

    companion object {
        const val EXTRA_INITIAL_MODE = "extra_initial_mode"
    }
}

@Composable
private fun DeskClockFullscreenContent(
    prefs: DeskClockPreferences,
    powerState: com.example.feature.power.PowerTelemetryState,
    initialMode: DeskClockMode,
    onUpdatePrefs: ((DeskClockPreferences) -> DeskClockPreferences) -> Unit,
    onToggleWorldCity: (String) -> Unit,
    onRemoveWorldCity: (String) -> Unit,
    onApplyDimAlpha: (Float) -> Unit,
    onExit: () -> Unit,
) {
    val appAccent = MaterialTheme.colorScheme.primary
    val palette = remember(prefs.theme, appAccent) { resolveDeskClockPalette(prefs.theme, appAccent) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            val ms = System.currentTimeMillis() % 1_000L
            delay((1_000L - ms).coerceIn(100L, 1_000L))
        }
    }

    var activeMode by rememberSaveable { mutableStateOf(initialMode) }
    var dockVisible by remember { mutableStateOf(true) }
    var showModePopover by remember { mutableStateOf(false) }
    var dockInteractionNonce by remember { mutableIntStateOf(0) }
    var activeOverlay by remember { mutableStateOf(FullscreenOverlay.NONE) }
    val overlayOpen = activeOverlay != FullscreenOverlay.NONE

    // Auto-hide bottom dock after 4 seconds of inactivity (paused while an overlay or mode popover is open)
    LaunchedEffect(dockVisible, dockInteractionNonce, overlayOpen, showModePopover) {
        if (dockVisible && !overlayOpen && !showModePopover) {
            delay(4_000L)
            dockVisible = false
        }
    }

    // AMOLED burn-in protection pixel shift (±6dp gentle orbit every 45 seconds)
    var burnInStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(prefs.amoledBurnInShift) {
        if (!prefs.amoledBurnInShift) {
            burnInStep = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(45_000L)
            burnInStep = (burnInStep + 1) % 8
        }
    }
    val shiftDp = remember(burnInStep, prefs.amoledBurnInShift) {
        if (!prefs.amoledBurnInShift) 0f to 0f
        else when (burnInStep) {
            0 -> 0f to 0f
            1 -> 5f to 3f
            2 -> 6f to -3f
            3 -> 2f to -6f
            4 -> -4f to -4f
            5 -> -6f to 2f
            6 -> -3f to 5f
            else -> 3f to 4f
        }
    }

    // Sleep Timer countdown (dims softly in final 2 minutes, then exits standby cleanly)
    var sleepRemainingSec by remember(prefs.sleepTimer) {
        mutableLongStateOf(prefs.sleepTimer.durationMinutes * 60L)
    }
    LaunchedEffect(prefs.sleepTimer) {
        if (prefs.sleepTimer == DeskClockSleepTimer.OFF) {
            onApplyDimAlpha(WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE)
            return@LaunchedEffect
        }
        sleepRemainingSec = prefs.sleepTimer.durationMinutes * 60L
        while (sleepRemainingSec > 0L) {
            delay(1_000L)
            sleepRemainingSec -= 1L
            if (sleepRemainingSec <= 120L) {
                onApplyDimAlpha(0.12f)
            }
        }
        onExit()
    }

    val interactionSource = remember { MutableInteractionSource() }

    // Solid opaque root container guarantees zero ghosting of the Hub preview behind fullscreen standby
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bgBottom)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                if (showModePopover) {
                    showModePopover = false
                } else {
                    dockVisible = !dockVisible
                }
                dockInteractionNonce += 1
            }
            .testTag("desk_clock_fullscreen_root"),
    ) {
        // Offline Canvas Theme Backdrop
        DeskClockBackgroundCanvas(
            theme = prefs.theme,
            appAccentColor = appAccent,
            animate = true,
            modifier = Modifier.fillMaxSize(),
        )

        // Optional Sleep Timer badge (only shown when dock is visible)
        AnimatedVisibility(
            visible = dockVisible && !overlayOpen && prefs.sleepTimer != DeskClockSleepTimer.OFF && sleepRemainingSec > 0L,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(16.dp),
        ) {
            val minsLeft = (sleepRemainingSec / 60L).coerceAtLeast(0L)
            val secsLeft = (sleepRemainingSec % 60L).coerceAtLeast(0L)
            Surface(
                shape = CircleShape,
                color = palette.dockBackground,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = palette.accentColor,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = String.format(Locale.US, "SLEEP %02d:%02d", minsLeft, secsLeft),
                        style = MonoLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                        color = palette.digitColor,
                    )
                }
            }
        }

        // Main Mode Content with gentle OLED burn-in shift
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset {
                    IntOffset(
                        x = shiftDp.first.dp.toPx().roundToInt(),
                        y = shiftDp.second.dp.toPx().roundToInt(),
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when (activeMode) {
                DeskClockMode.CLOCK -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        // Date & Weekday cleanly ABOVE the flip cards
                        DeskClockHeaderDateBar(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            compact = false,
                            modifier = Modifier.padding(bottom = 18.dp, start = 20.dp, end = 20.dp),
                        )

                        // Massive center-sliced cards dominating the screen
                        DeskClockPrimaryDisplay(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            compactPreview = false,
                            playSound = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f, fill = false),
                        )

                        // Single airy minimal footer BELOW the cards
                        DeskClockFooterBar(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            powerState = powerState,
                            compact = false,
                            modifier = Modifier.padding(top = 18.dp, start = 24.dp, end = 24.dp),
                        )
                    }
                }

                DeskClockMode.WORLD_CLOCK -> {
                    WorldClockPane(
                        now = now,
                        prefs = prefs,
                        palette = palette,
                        onAddCityClick = {
                            dockInteractionNonce += 1
                            activeOverlay = FullscreenOverlay.CITY_PICKER
                        },
                        onRemoveCity = onRemoveWorldCity,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(top = 16.dp, bottom = 76.dp),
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

        // Sleek 5-icon translucent bottom dock + compact Mode Switcher popover
        AnimatedVisibility(
            visible = dockVisible && !overlayOpen,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Compact Mode Switcher Popover (Flip Clock / World Clock / Focus Timer / Stopwatch)
                AnimatedVisibility(
                    visible = showModePopover,
                    enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
                    exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { it / 3 },
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = palette.dockBackground,
                        border = BorderStroke(1.dp, palette.cardBorder.copy(alpha = 0.45f)),
                        shadowElevation = 14.dp,
                        modifier = Modifier.testTag("desk_clock_mode_popover"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            DeskClockMode.entries.forEach { mode ->
                                val selected = activeMode == mode
                                val icon = when (mode) {
                                    DeskClockMode.CLOCK -> Icons.Rounded.Schedule
                                    DeskClockMode.WORLD_CLOCK -> Icons.Rounded.Public
                                    DeskClockMode.FOCUS_TIMER -> Icons.Rounded.HourglassTop
                                    DeskClockMode.STOPWATCH -> Icons.Rounded.Timer
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (selected) palette.accentColor.copy(alpha = 0.22f) else Color.Transparent)
                                        .clickable {
                                            activeMode = mode
                                            showModePopover = false
                                            dockInteractionNonce += 1
                                        }
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                        .testTag("desk_clock_popover_${mode.key}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = mode.label,
                                        tint = if (selected) palette.accentColor else palette.digitColor.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = mode.label,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) palette.accentColor else palette.digitColor.copy(alpha = 0.9f),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // 5-Icon Translucent Floating Pill (Zero tiny unreadable labels)
                Surface(
                    shape = CircleShape,
                    color = palette.dockBackground,
                    border = BorderStroke(1.dp, palette.cardBorder.copy(alpha = 0.45f)),
                    shadowElevation = 14.dp,
                    modifier = Modifier.testTag("desk_clock_floating_dock"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val modeIcon = when (activeMode) {
                            DeskClockMode.CLOCK -> Icons.Rounded.Apps
                            DeskClockMode.WORLD_CLOCK -> Icons.Rounded.Public
                            DeskClockMode.FOCUS_TIMER -> Icons.Rounded.HourglassTop
                            DeskClockMode.STOPWATCH -> Icons.Rounded.Timer
                        }
                        CleanDockIconButton(
                            icon = modeIcon,
                            contentDescription = "Switch clock mode",
                            selected = showModePopover || activeMode != DeskClockMode.CLOCK,
                            palette = palette,
                            testTag = "dock_btn_mode",
                            onClick = {
                                showModePopover = !showModePopover
                                dockInteractionNonce += 1
                            },
                        )
                        CleanDockIconButton(
                            icon = Icons.Rounded.Palette,
                            contentDescription = "Themes and Fonts",
                            selected = activeOverlay == FullscreenOverlay.THEME_FONT,
                            palette = palette,
                            testTag = "dock_btn_themes",
                            onClick = {
                                showModePopover = false
                                activeOverlay = FullscreenOverlay.THEME_FONT
                                dockInteractionNonce += 1
                            },
                        )
                        CleanDockIconButton(
                            icon = Icons.Rounded.Tune,
                            contentDescription = "Clock Settings",
                            selected = activeOverlay == FullscreenOverlay.SETTINGS,
                            palette = palette,
                            testTag = "dock_btn_settings",
                            onClick = {
                                showModePopover = false
                                activeOverlay = FullscreenOverlay.SETTINGS
                                dockInteractionNonce += 1
                            },
                        )
                        CleanDockIconButton(
                            icon = Icons.Rounded.Widgets,
                            contentDescription = "Home Screen Widgets",
                            selected = activeOverlay == FullscreenOverlay.WIDGETS,
                            palette = palette,
                            testTag = "dock_btn_widgets",
                            onClick = {
                                showModePopover = false
                                activeOverlay = FullscreenOverlay.WIDGETS
                                dockInteractionNonce += 1
                            },
                        )
                        CleanDockIconButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = "Exit Fullscreen",
                            selected = false,
                            palette = palette,
                            testTag = "dock_btn_exit",
                            onClick = onExit,
                        )
                    }
                }
            }
        }

        // In-Screen Fullscreen Overlays (zero Android system bar flash!)
        AnimatedVisibility(
            visible = activeOverlay == FullscreenOverlay.THEME_FONT,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockThemeFontOverlay(
                selectedTheme = prefs.theme,
                selectedFont = prefs.clockFont,
                appAccentColor = appAccent,
                use24HourFormat = prefs.use24HourFormat,
                showLeadingZero = prefs.showLeadingZero,
                onSelectTheme = { theme -> onUpdatePrefs { it.copy(theme = theme) } },
                onSelectFont = { font -> onUpdatePrefs { it.copy(clockFont = font) } },
                onDismiss = {
                    activeOverlay = FullscreenOverlay.NONE
                    dockInteractionNonce += 1
                },
            )
        }

        AnimatedVisibility(
            visible = activeOverlay == FullscreenOverlay.SETTINGS,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockSettingsOverlay(
                prefs = prefs,
                appAccentColor = appAccent,
                onUpdate = onUpdatePrefs,
                onDismiss = {
                    activeOverlay = FullscreenOverlay.NONE
                    dockInteractionNonce += 1
                },
            )
        }

        AnimatedVisibility(
            visible = activeOverlay == FullscreenOverlay.WIDGETS,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            DeskClockWidgetsOverlay(
                prefs = prefs,
                appAccentColor = appAccent,
                onUpdateWidgetDarkStyle = { dark -> onUpdatePrefs { it.copy(widgetDarkStyle = dark) } },
                onDismiss = {
                    activeOverlay = FullscreenOverlay.NONE
                    dockInteractionNonce += 1
                },
            )
        }

        AnimatedVisibility(
            visible = activeOverlay == FullscreenOverlay.CITY_PICKER,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
        ) {
            WorldCityPickerOverlay(
                selectedZoneIds = prefs.worldCityZoneIds,
                use24Hour = prefs.use24HourFormat,
                appAccentColor = appAccent,
                onToggleCity = onToggleWorldCity,
                onDismiss = {
                    activeOverlay = FullscreenOverlay.NONE
                    dockInteractionNonce += 1
                },
            )
        }
    }
}

@Composable
private fun CleanDockIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    palette: DeskClockPalette,
    testTag: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(if (selected) palette.accentColor.copy(alpha = 0.22f) else Color.Transparent)
            .clickable(onClick = onClick)
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (selected) palette.accentColor else palette.digitColor.copy(alpha = 0.88f),
            modifier = Modifier.size(22.dp),
        )
    }
}
