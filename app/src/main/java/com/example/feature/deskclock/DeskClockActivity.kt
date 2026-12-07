package com.example.feature.deskclock

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import com.example.data.AppPreferences
import com.example.data.ThemePreferencesRepository
import com.example.feature.power.PowerTelemetryEngine
import com.example.ui.theme.AKitTheme
import com.example.ui.theme.MonoLabelStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Fullscreen edge-to-edge Desk Clock Standby Activity.
 * Keeps the screen awake, supports both portrait & landscape seamlessly, includes OLED burn-in
 * pixel shift, Sleep Timer auto-dim/exit, and a tap-to-reveal bottom control dock that auto-hides
 * after 4 seconds of inactivity.
 */
class DeskClockActivity : ComponentActivity() {

    private lateinit var deskClockRepository: DeskClockRepository
    private lateinit var themeRepository: ThemePreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
                    onExit = { finish() },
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
    var dockInteractionNonce by remember { mutableIntStateOf(0) }
    var showThemesSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showWidgetsSheet by remember { mutableStateOf(false) }
    var showCityPicker by remember { mutableStateOf(false) }
    val anySheetOpen = showThemesSheet || showSettingsSheet || showWidgetsSheet || showCityPicker

    // Auto-hide bottom dock after 4 seconds of inactivity (paused while a modal sheet is open)
    LaunchedEffect(dockVisible, dockInteractionNonce, anySheetOpen) {
        if (dockVisible && !anySheetOpen) {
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
            ) {
                dockVisible = !dockVisible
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

        // Sleep Timer badge (visible with dock)
        AnimatedVisibility(
            visible = dockVisible && prefs.sleepTimer != DeskClockSleepTimer.OFF && sleepRemainingSec > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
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
                border = BorderStroke(1.dp, palette.cardBorder.copy(alpha = 0.65f)),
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
                        modifier = Modifier.size(15.dp),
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
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        DeskClockPrimaryDisplay(
                            now = now,
                            prefs = prefs,
                            palette = palette,
                            compactPreview = false,
                            playSound = true,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Box(modifier = Modifier.padding(top = 18.dp)) {
                            DeskClockMetadataBar(
                                now = now,
                                prefs = prefs,
                                palette = palette,
                                powerState = powerState,
                                compact = false,
                            )
                        }
                    }
                }

                DeskClockMode.WORLD_CLOCK -> {
                    WorldClockPane(
                        now = now,
                        prefs = prefs,
                        palette = palette,
                        onAddCityClick = {
                            dockInteractionNonce += 1
                            showCityPicker = true
                        },
                        onRemoveCity = onRemoveWorldCity,
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .navigationBarsPadding(),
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

        // Translucent Auto-Hiding Floating Control Dock
        AnimatedVisibility(
            visible = dockVisible,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = palette.dockBackground,
                border = BorderStroke(1.dp, palette.cardBorder.copy(alpha = 0.72f)),
                shadowElevation = 12.dp,
                modifier = Modifier.testTag("desk_clock_floating_dock"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DockIconButton(
                        icon = Icons.Rounded.Schedule,
                        label = "Clock",
                        selected = activeMode == DeskClockMode.CLOCK,
                        palette = palette,
                        onClick = {
                            activeMode = DeskClockMode.CLOCK
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Public,
                        label = "World",
                        selected = activeMode == DeskClockMode.WORLD_CLOCK,
                        palette = palette,
                        onClick = {
                            activeMode = DeskClockMode.WORLD_CLOCK
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.HourglassTop,
                        label = "Timer",
                        selected = activeMode == DeskClockMode.FOCUS_TIMER,
                        palette = palette,
                        onClick = {
                            activeMode = DeskClockMode.FOCUS_TIMER
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Timer,
                        label = "Watch",
                        selected = activeMode == DeskClockMode.STOPWATCH,
                        palette = palette,
                        onClick = {
                            activeMode = DeskClockMode.STOPWATCH
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Palette,
                        label = "Themes",
                        selected = showThemesSheet,
                        palette = palette,
                        onClick = {
                            showThemesSheet = true
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Tune,
                        label = "Settings",
                        selected = showSettingsSheet,
                        palette = palette,
                        onClick = {
                            showSettingsSheet = true
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Widgets,
                        label = "Widgets",
                        selected = showWidgetsSheet,
                        palette = palette,
                        onClick = {
                            showWidgetsSheet = true
                            dockInteractionNonce += 1
                        },
                    )
                    DockIconButton(
                        icon = Icons.Rounded.Close,
                        label = "Exit",
                        selected = false,
                        palette = palette,
                        onClick = onExit,
                    )
                }
            }
        }
    }

    if (showThemesSheet) {
        DeskClockThemesSheet(
            selectedTheme = prefs.theme,
            appAccentColor = appAccent,
            onSelectTheme = { theme -> onUpdatePrefs { it.copy(theme = theme) } },
            onDismiss = { showThemesSheet = false },
        )
    }
    if (showSettingsSheet) {
        DeskClockSettingsSheet(
            prefs = prefs,
            onUpdate = onUpdatePrefs,
            onDismiss = { showSettingsSheet = false },
        )
    }
    if (showWidgetsSheet) {
        DeskClockWidgetsSheet(
            prefs = prefs,
            onUpdateWidgetDarkStyle = { dark -> onUpdatePrefs { it.copy(widgetDarkStyle = dark) } },
            onDismiss = { showWidgetsSheet = false },
        )
    }
    if (showCityPicker) {
        WorldCityPickerSheet(
            selectedZoneIds = prefs.worldCityZoneIds,
            use24Hour = prefs.use24HourFormat,
            onToggleCity = onToggleWorldCity,
            onDismiss = { showCityPicker = false },
        )
    }
}

@Composable
private fun DockIconButton(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    palette: DeskClockPalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) palette.accentColor.copy(alpha = 0.20f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) palette.accentColor else palette.digitColor.copy(alpha = 0.85f),
            modifier = Modifier.size(19.dp),
        )
        Text(
            text = label,
            fontSize = 9.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) palette.accentColor else palette.secondaryTextColor,
            maxLines = 1,
        )
    }
}
