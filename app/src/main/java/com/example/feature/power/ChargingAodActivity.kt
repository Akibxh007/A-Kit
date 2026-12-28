package com.example.feature.power

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.data.AccentSwatch
import com.example.data.AodMediaVisibilityMode
import com.example.data.ThemeMode
import com.example.feature.aod.AodBatteryDetailsRow
import com.example.feature.aod.AodClockDisplay
import com.example.feature.aod.AodMediaControlsBar
import com.example.feature.aod.AodNotificationBridgeService
import com.example.feature.aod.AodNotificationIconsRow
import com.example.feature.aod.AodSpeedometerGauge
import com.example.feature.aod.formatAodDate
import com.example.feature.aod.formatClockTime
import com.example.feature.aod.resolveAodMetrics
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.example.feature.aod.AodBackgroundImageStore
import com.example.feature.aod.shouldDisplayOnAod
import com.example.ui.theme.AKitTheme
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.MontserratAlternatesFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class ChargingAodActivity : ComponentActivity() {

    private var torchEnabled = false
    private var isManualPreview = false

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            if (action == ACTION_DISMISS_AOD) {
                finish()
            } else if (action == Intent.ACTION_POWER_DISCONNECTED && !isManualPreview) {
                finish()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        PowerTelemetryEngine.ensureInitialized(applicationContext)
        isManualPreview = intent?.getBooleanExtra(EXTRA_IS_MANUAL_PREVIEW, false) == true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
        window.decorView.setBackgroundColor(android.graphics.Color.BLACK)

        enableEdgeToEdge()
        hideSystemBars()

        val filter = IntentFilter().apply {
            addAction(ACTION_DISMISS_AOD)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                this,
                dismissReceiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        setContent {
            val designConfig by PowerTelemetryEngine.designConfig.collectAsStateWithLifecycle()
            val prefs = designConfig.preferences
            AKitTheme(
                themeMode = ThemeMode.AMOLED,
                dynamicColor = false,
                uiStyle = prefs.uiStyle,
                appFontFamily = prefs.appFontFamily,
                aodBackgroundTheme = prefs.aodBackgroundTheme,
                chargingSpeedMeterStyle = prefs.chargingSpeedMeterStyle,
                gaugeStyle = prefs.gaugeStyle,
                floatingPillStyle = prefs.floatingPillStyle,
                clockNumberStyle = prefs.clockNumberStyle,
                accentSwatch = prefs.accentSwatch,
                customAccentArgb = prefs.customAccentArgb,
                use24HourTime = prefs.use24HourTime,
            ) {
                ChargingAodScreen(
                    isManualPreview = isManualPreview,
                    onExit = { finish() },
                    onOpenFullDashboard = { openMainDashboard() },
                    onToggleFlashlight = { desired -> toggleTorchSafely(desired) },
                    onLaunchCamera = { launchCameraShortcut() },
                    onApplyWindowDim = { dimActive -> applyWindowBrightness(dimActive) },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        isManualPreview = intent.getBooleanExtra(EXTRA_IS_MANUAL_PREVIEW, false)
    }

    override fun onStart() {
        super.onStart()
        PowerTelemetryEngine.setAodVisible(true)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        runCatching { nm?.cancel(PowerMonitorService.AOD_LAUNCH_NOTIFICATION_ID) }
    }

    override fun onStop() {
        PowerTelemetryEngine.setAodVisible(false)
        if (torchEnabled) {
            toggleTorchSafely(false)
        }
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(dismissReceiver) }
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun applyWindowBrightness(dimActive: Boolean) {
        runCatching {
            val attrs = window.attributes
            attrs.screenBrightness = if (dimActive) 0.04f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = attrs
        }
    }

    private fun openMainDashboard() {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MainActivity.EXTRA_OPEN_POWER_TAB, true)
        }
        runCatching { startActivity(intent) }
        finish()
    }

    private fun toggleTorchSafely(enable: Boolean): Boolean {
        return runCatching {
            val cm = getSystemService(Context.CAMERA_SERVICE) as? CameraManager ?: return false
            val backCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return false
            cm.setTorchMode(backCameraId, enable)
            torchEnabled = enable
            enable
        }.getOrDefault(false)
    }

    private fun launchCameraShortcut() {
        val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { startActivity(intent) }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    companion object {
        const val ACTION_DISMISS_AOD = "com.example.feature.power.ACTION_DISMISS_AOD"
        const val EXTRA_LAUNCHED_FROM_PLUGIN = "extra_launched_from_plugin"
        const val EXTRA_IS_MANUAL_PREVIEW = "extra_is_manual_preview"
    }
}

@Composable
private fun ChargingAodScreen(
    isManualPreview: Boolean,
    onExit: () -> Unit,
    onOpenFullDashboard: () -> Unit,
    onToggleFlashlight: (Boolean) -> Boolean,
    onLaunchCamera: () -> Unit,
    onApplyWindowDim: (Boolean) -> Unit,
) {
    val state by PowerTelemetryEngine.state.collectAsStateWithLifecycle()
    val designConfig by PowerTelemetryEngine.designConfig.collectAsStateWithLifecycle()
    val mediaSnapshot by AodNotificationBridgeService.mediaSnapshot.collectAsStateWithLifecycle()
    val activeNotifications by AodNotificationBridgeService.notifications.collectAsStateWithLifecycle()

    val prefs = designConfig.preferences
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current

    // Resolve crisp AMOLED accent honoring Design Studio 10-swatch + Custom palette
    val accent = remember(prefs.accentSwatch, prefs.customAccentArgb, state.isCharging) {
        Color(AccentSwatch.resolveArgb(prefs.accentSwatch, prefs.customAccentArgb, state.isCharging))
    }

    var flashlightOn by remember { mutableStateOf(false) }
    var showTapHud by remember { mutableStateOf(isManualPreview) }
    var lastInteractionMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isDimmed by remember { mutableStateOf(false) }
    var isPowerSavingIdle by remember { mutableStateOf(false) }

    var currentWallMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var currentTimeText by remember(prefs.use24HourTime) {
        mutableStateOf(formatClockTime(prefs.use24HourTime))
    }
    var currentDateText by remember(prefs.dateFormatOption) {
        mutableStateOf(formatAodDate(prefs.dateFormatOption))
    }

    LaunchedEffect(
        prefs.use24HourTime,
        prefs.dateFormatOption,
        prefs.powerSavingMode,
        prefs.dimScreenAfter,
        prefs.hideScreenAfter,
    ) {
        while (true) {
            val nowDate = Date()
            val nowMs = nowDate.time
            currentWallMs = nowMs
            currentTimeText = formatClockTime(prefs.use24HourTime, nowDate)
            currentDateText = formatAodDate(prefs.dateFormatOption, nowDate)

            val idleMs = (nowMs - lastInteractionMs).coerceAtLeast(0L)
            isPowerSavingIdle = prefs.powerSavingMode && idleMs >= 30_000L

            val dimDelay = prefs.dimScreenAfter.delayMs
            val shouldDim = dimDelay != null && idleMs >= dimDelay
            if (shouldDim != isDimmed) {
                isDimmed = shouldDim
                onApplyWindowDim(shouldDim)
            }

            val hideDelay = prefs.hideScreenAfter.delayMs
            if (hideDelay != null && idleMs >= hideDelay) {
                onExit()
                break
            }

            withContext(Dispatchers.Default) {
                PowerTelemetryEngine.pollFreshHardwareSample(recordSample = true)
            }
            delay(1_000L)
        }
    }

    LaunchedEffect(showTapHud) {
        if (showTapHud) {
            delay(4_500L)
            showTapHud = false
        }
    }

    // OLED burn-in protection: subtle 2dp–4dp pixel shift every 60s when enabled
    var microDriftStep by remember { mutableIntStateOf(0) }
    LaunchedEffect(prefs.oledBurnInProtection) {
        if (!prefs.oledBurnInProtection) {
            microDriftStep = 0
            return@LaunchedEffect
        }
        while (true) {
            delay(60_000L)
            microDriftStep = (microDriftStep + 1) % 8
        }
    }

    val driftOffsetsDp = remember {
        listOf(
            0f to 0f,
            3f to -2.5f,
            3.5f to 1.5f,
            2f to 3.5f,
            -2.5f to 3f,
            -3.5f to -1f,
            -2f to -3.5f,
            1.5f to -2f,
        )
    }
    val (targetDx, targetDy) = if (prefs.oledBurnInProtection) driftOffsetsDp[microDriftStep] else (0f to 0f)
    val smoothDriftX by animateFloatAsState(
        targetValue = targetDx,
        animationSpec = tween(durationMillis = 2_200, easing = LinearEasing),
        label = "oled_drift_x",
    )
    val smoothDriftY by animateFloatAsState(
        targetValue = targetDy,
        animationSpec = tween(durationMillis = 2_200, easing = LinearEasing),
        label = "oled_drift_y",
    )

    val screenDimAlpha by animateFloatAsState(
        targetValue = if (isDimmed) 0.36f else 1.0f,
        animationSpec = tween(durationMillis = 650),
        label = "aod_dim_alpha",
    )

    val resolvedMetrics = remember(prefs.aodSelectedMetrics, state) {
        resolveAodMetrics(prefs.aodSelectedMetrics, state)
    }

    val livePowerText = remember(state.isCharging, state.wattage, state.currentNowMa, prefs.showWattsInsteadOfMa) {
        if (prefs.showWattsInsteadOfMa) {
            val formatted = String.format(Locale.US, "%.2f W", abs(state.wattage))
            if (state.isCharging) formatted else "-$formatted"
        } else {
            val sign = if (state.currentNowMa >= 0) "+" else ""
            "$sign${state.currentNowMa} mA"
        }
    }

    fun registerUserTouch() {
        lastInteractionMs = System.currentTimeMillis()
        if (isDimmed) {
            isDimmed = false
            onApplyWindowDim(false)
        }
        isPowerSavingIdle = false
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(prefs.doubleTapToExit) {
                detectTapGestures(
                    onDoubleTap = {
                        registerUserTouch()
                        if (prefs.doubleTapToExit) {
                            onExit()
                        } else {
                            showTapHud = true
                        }
                    },
                    onTap = {
                        registerUserTouch()
                        showTapHud = !showTapHud
                    },
                )
            }
            .testTag("charging_aod_root"),
    ) {
        var customBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(prefs.aodCustomBgEnabled, prefs.aodCustomBgVersion) {
            customBgBitmap = if (prefs.aodCustomBgEnabled) {
                AodBackgroundImageStore.loadBitmap(context, maxSidePx = 1440)
            } else {
                null
            }
        }
        val activeCustomBg = customBgBitmap
        if (prefs.aodCustomBgEnabled && activeCustomBg != null) {
            val blurDp = (prefs.aodCustomBgBlur * 26f).dp
            Image(
                bitmap = activeCustomBg.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = screenDimAlpha }
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && prefs.aodCustomBgBlur > 0.01f) {
                            Modifier.blur(blurDp)
                        } else {
                            Modifier
                        },
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = prefs.aodCustomBgDim.coerceIn(0f, 0.90f))),
            )
        } else {
            com.example.feature.aod.AodAnimatedBackground(
                theme = prefs.aodBackgroundTheme,
                accentColor = accent,
                batteryLevelPercent = if (state.hasLiveReading) state.exactLevelPercent else 72.4f,
                wattage = if (state.hasLiveReading) state.wattage else 18.5f,
                isCharging = if (state.hasLiveReading) state.isCharging else true,
                chargingSpeedMultiplier = (0.85f + (abs(state.wattage) / 22f)).coerceIn(0.75f, 2.3f),
                compactMode = false,
                powerSavingSlowAnim = isPowerSavingIdle || prefs.powerSavingMode,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = screenDimAlpha },
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = smoothDriftX.dp.toPx()
                    translationY = smoothDriftY.dp.toPx()
                    alpha = screenDimAlpha
                }
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            val isLandscapeOrTablet = maxWidth >= 600.dp || maxWidth > maxHeight
            val availableHeight = maxHeight
            val landscapeScale = if (isLandscapeOrTablet) {
                when {
                    maxWidth >= 840.dp && maxHeight >= 560.dp ->
                        minOf(maxWidth.value / 780f, maxHeight.value / 500f).coerceIn(1.30f, 1.56f)
                    maxWidth >= 600.dp && maxHeight >= 460.dp ->
                        minOf(maxWidth.value / 760f, maxHeight.value / 480f).coerceIn(1.04f, 1.30f)
                    else -> 1.0f
                }
            } else {
                1.0f
            }
            val isLargeTabletLandscape = isLandscapeOrTablet && maxWidth >= 840.dp && maxHeight >= 560.dp
            val horizPadDp = if (isLandscapeOrTablet) (28f * landscapeScale.coerceAtMost(1.4f)) * 2f else 48f
            val colGapDp = if (isLandscapeOrTablet) 28f * landscapeScale else 0f
            val estLeftColDp = (maxWidth.value - horizPadDp - colGapDp) * 0.475f
            val maxSafeClockScale = (estLeftColDp / 215f).coerceIn(1.0f, 2.25f)
            val clockScale = when {
                isLargeTabletLandscape -> (landscapeScale * 1.45f).coerceIn(1.80f, 2.25f).coerceAtMost(maxSafeClockScale)
                isLandscapeOrTablet && maxWidth >= 600.dp -> (landscapeScale * 1.38f).coerceIn(1.45f, 1.92f).coerceAtMost(maxSafeClockScale)
                isLandscapeOrTablet -> 1.22f.coerceAtMost(maxSafeClockScale)
                else -> 1.0f
            }
            val wattScale = if (isLandscapeOrTablet && maxWidth >= 600.dp) {
                clockScale.coerceIn(1.45f, 1.95f)
            } else {
                landscapeScale
            }
            val effectiveIsCharging = if (state.hasLiveReading) state.isCharging else true
            val effectiveWatts = if (state.hasLiveReading) state.wattage else 18.5f
            val (aodSpeedBadgeText, _) = com.example.feature.aod.resolveChargingSpeedBadge(
                isCharging = effectiveIsCharging,
                watts = effectiveWatts,
            )
            val showMusicCard = mediaSnapshot.shouldDisplayOnAod(
                mode = prefs.aodMediaVisibilityMode,
                nowWallMs = currentWallMs,
            ) || (isManualPreview && prefs.aodMediaVisibilityMode == AodMediaVisibilityMode.ALWAYS_SHOW)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(
                        top = if (isLandscapeOrTablet) (18f * landscapeScale.coerceAtMost(1.35f)).dp else 64.dp,
                        bottom = if (isLandscapeOrTablet) (16f * landscapeScale.coerceAtMost(1.35f)).dp else 28.dp,
                        start = if (isLandscapeOrTablet) (28f * landscapeScale.coerceAtMost(1.4f)).dp else 24.dp,
                        end = if (isLandscapeOrTablet) (28f * landscapeScale.coerceAtMost(1.4f)).dp else 24.dp,
                    ),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (isLandscapeOrTablet) {
                    // LANDSCAPE / TABLET 2-COLUMN CHARGING AOD:
                    // LEFT: Large Clock + Date/Weekday + Notifications + Compact Media Controls
                    // RIGHT: Central Charging Gauge + Speed Meter + 3 Metric Pills + More Info
                    val landscapeGaugeSize = if (isLargeTabletLandscape) {
                        (availableHeight * 0.42f).coerceIn(240.dp, 340.dp)
                    } else {
                        (availableHeight - 190.dp).coerceIn(146.dp, 224.dp)
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .widthIn(max = if (isLargeTabletLandscape) 1360.dp else 1040.dp)
                            .fillMaxWidth()
                            .testTag("aod_landscape_two_column"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((28f * landscapeScale).dp),
                    ) {
                        // LEFT COLUMN: Clock & Date strictly anchored on the LEFT side
                        Column(
                            modifier = Modifier
                                .weight(0.95f)
                                .testTag("aod_landscape_clock_left"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((12f * landscapeScale).dp, Alignment.CenterVertically),
                        ) {
                            AodClockDisplay(
                                clockStyle = prefs.clockNumberStyle,
                                timeText = currentTimeText,
                                dateText = currentDateText,
                                accent = accent,
                                compactMode = false,
                                scaleFactor = clockScale,
                            )

                            if (prefs.showAodNotifications) {
                                AodNotificationIconsRow(
                                    notifications = activeNotifications,
                                    accent = accent,
                                    compactMode = false,
                                    showMockFallback = isManualPreview,
                                )
                            }

                            AnimatedVisibility(visible = showMusicCard) {
                                AodMediaControlsBar(
                                    media = mediaSnapshot,
                                    accent = accent,
                                    onPrevious = {
                                        registerUserTouch()
                                        AodNotificationBridgeService.skipPrevious(context)
                                    },
                                    onPlayPause = {
                                        registerUserTouch()
                                        AodNotificationBridgeService.togglePlayPause(context)
                                    },
                                    onNext = {
                                        registerUserTouch()
                                        AodNotificationBridgeService.skipNext(context)
                                    },
                                    onSeekTo = { targetMs ->
                                        registerUserTouch()
                                        AodNotificationBridgeService.seekTo(targetMs)
                                    },
                                    compactMode = !isLargeTabletLandscape,
                                    showMockFallback = isManualPreview &&
                                        prefs.aodMediaVisibilityMode == com.example.data.AodMediaVisibilityMode.ALWAYS_SHOW,
                                )
                            }
                        }

                        // RIGHT COLUMN: Charging Gauge + Speed Meter + 3 Metric Pills
                        Column(
                            modifier = Modifier
                                .weight(1.05f)
                                .testTag("aod_landscape_gauge_right"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((10f * landscapeScale).dp, Alignment.CenterVertically),
                        ) {
                            AodSpeedometerGauge(
                                levelPercent = if (state.hasLiveReading) state.exactLevelPercent else 72.4f,
                                wattage = effectiveWatts,
                                currentNowMa = if (state.hasLiveReading) state.currentNowMa else 3820,
                                isCharging = effectiveIsCharging,
                                gaugeStyle = prefs.gaugeStyle,
                                clockNumberStyle = prefs.clockNumberStyle,
                                accentColor = accent,
                                gaugeSize = landscapeGaugeSize,
                                compactMode = landscapeGaugeSize < 175.dp,
                                amoledMode = true,
                                brightnessAlpha = prefs.speedometerBrightness,
                                percentagePrimaryDisplay = prefs.percentagePrimaryDisplay,
                                showWattsInsteadOfMa = prefs.showWattsInsteadOfMa,
                                powerSavingSlowAnim = isPowerSavingIdle,
                                statusBadgeText = aodSpeedBadgeText,
                                scaleFactor = landscapeScale,
                            )

                            com.example.feature.aod.ChargingSpeedMeter(
                                style = prefs.chargingSpeedMeterStyle,
                                liveWatts = effectiveWatts,
                                peakWatts = if (state.hasLiveReading) state.peakSessionWatts else 33.0f,
                                isCharging = effectiveIsCharging,
                                accentColor = accent,
                                compactMode = !isLargeTabletLandscape,
                                onDarkSurface = true,
                                scaleFactor = if (isLargeTabletLandscape) landscapeScale.coerceAtMost(1.32f) else 1f,
                                modifier = Modifier
                                    .widthIn(max = (360f * landscapeScale).dp)
                                    .fillMaxWidth()
                                    .padding(horizontal = (8f * landscapeScale).dp),
                            )

                            AodBatteryDetailsRow(
                                style = prefs.batteryDetailsStyle,
                                metrics = resolvedMetrics,
                                accent = accent,
                                compactMode = !isLargeTabletLandscape,
                                scaleFactor = if (isLargeTabletLandscape) landscapeScale.coerceAtMost(1.32f) else 1f,
                                modifier = Modifier.widthIn(max = (460f * landscapeScale).dp),
                            )

                            if (prefs.showMoreInfoButton) {
                                Surface(
                                    onClick = {
                                        registerUserTouch()
                                        onOpenFullDashboard()
                                    },
                                    shape = CircleShape,
                                    color = Color.Transparent,
                                    modifier = Modifier.testTag("aod_more_info_link"),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            horizontal = (14f * landscapeScale).dp,
                                            vertical = (6f * landscapeScale).dp,
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy((5f * landscapeScale).dp),
                                    ) {
                                        Text(
                                            text = "More Info",
                                            style = MonoLabelStyle.copy(
                                                fontSize = (12f * landscapeScale).sp,
                                                fontWeight = FontWeight.SemiBold,
                                                letterSpacing = 0.7.sp,
                                            ),
                                            color = Color(0xFF93A5B8),
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.CallMade,
                                            contentDescription = "Open detailed battery health and telemetry",
                                            tint = accent.copy(alpha = 0.90f),
                                            modifier = Modifier.size((14f * landscapeScale).dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // PORTRAIT VERTICAL 3-ANCHOR CHARGING AOD
                    // 1. TOP ANCHOR: Clock + Date Format + Optional Notification Icons
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AodClockDisplay(
                            clockStyle = prefs.clockNumberStyle,
                            timeText = currentTimeText,
                            dateText = currentDateText,
                            accent = accent,
                            compactMode = false,
                        )

                        if (prefs.showAodNotifications) {
                            AodNotificationIconsRow(
                                notifications = activeNotifications,
                                accent = accent,
                                compactMode = false,
                                showMockFallback = isManualPreview,
                            )
                        }
                    }

                    // 2. CENTER HERO: 12-Style Speedometer Gauge + 4-Style Battery Details Row + Media + More Info
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier
                            .widthIn(max = 400.dp)
                            .fillMaxWidth(),
                    ) {
                        AodSpeedometerGauge(
                            levelPercent = if (state.hasLiveReading) state.exactLevelPercent else 72.4f,
                            wattage = effectiveWatts,
                            currentNowMa = if (state.hasLiveReading) state.currentNowMa else 3820,
                            isCharging = effectiveIsCharging,
                            gaugeStyle = prefs.gaugeStyle,
                            clockNumberStyle = prefs.clockNumberStyle,
                            accentColor = accent,
                            gaugeSize = 232.dp,
                            compactMode = false,
                            amoledMode = true,
                            brightnessAlpha = prefs.speedometerBrightness,
                            percentagePrimaryDisplay = prefs.percentagePrimaryDisplay,
                            showWattsInsteadOfMa = prefs.showWattsInsteadOfMa,
                            powerSavingSlowAnim = isPowerSavingIdle,
                            statusBadgeText = aodSpeedBadgeText,
                        )

                        com.example.feature.aod.ChargingSpeedMeter(
                            style = prefs.chargingSpeedMeterStyle,
                            liveWatts = effectiveWatts,
                            peakWatts = if (state.hasLiveReading) state.peakSessionWatts else 33.0f,
                            isCharging = effectiveIsCharging,
                            accentColor = accent,
                            compactMode = true,
                            onDarkSurface = true,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )

                        AodBatteryDetailsRow(
                            style = prefs.batteryDetailsStyle,
                            metrics = resolvedMetrics,
                            accent = accent,
                            compactMode = false,
                        )

                        AnimatedVisibility(visible = showMusicCard) {
                            AodMediaControlsBar(
                                media = mediaSnapshot,
                                accent = accent,
                                onPrevious = {
                                    registerUserTouch()
                                    AodNotificationBridgeService.skipPrevious(context)
                                },
                                onPlayPause = {
                                    registerUserTouch()
                                    AodNotificationBridgeService.togglePlayPause(context)
                                },
                                onNext = {
                                    registerUserTouch()
                                    AodNotificationBridgeService.skipNext(context)
                                },
                                onSeekTo = { targetMs ->
                                    registerUserTouch()
                                    AodNotificationBridgeService.seekTo(targetMs)
                                },
                                compactMode = false,
                                showMockFallback = isManualPreview &&
                                    prefs.aodMediaVisibilityMode == com.example.data.AodMediaVisibilityMode.ALWAYS_SHOW,
                            )
                        }

                        if (prefs.showMoreInfoButton) {
                            Surface(
                                onClick = {
                                    registerUserTouch()
                                    onOpenFullDashboard()
                                },
                                shape = CircleShape,
                                color = Color.Transparent,
                                modifier = Modifier.testTag("aod_more_info_link"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = "More Info",
                                        style = MonoLabelStyle.copy(
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            letterSpacing = 0.7.sp,
                                        ),
                                        color = Color(0xFF93A5B8),
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.CallMade,
                                        contentDescription = "Open detailed battery health and telemetry",
                                        tint = accent.copy(alpha = 0.90f),
                                        modifier = Modifier.size(15.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. BOTTOM ANCHOR: Optional Exit Pill + Hold-to-Trigger Torch | Live Power | Camera
                Column(
                    modifier = Modifier
                        .widthIn(max = if (isLargeTabletLandscape) 1280.dp else if (isLandscapeOrTablet) 980.dp else 420.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((8f * landscapeScale).dp),
                ) {
                AnimatedVisibility(
                    visible = showTapHud || !prefs.doubleTapToExit,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(300)),
                ) {
                    Surface(
                        onClick = onExit,
                        shape = CircleShape,
                        color = Color(0xFF10151C),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
                        modifier = Modifier.testTag("aod_exit_chip"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Exit AOD",
                                tint = accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (isManualPreview) "EXIT PREVIEW" else "EXIT AOD",
                                style = MonoLabelStyle.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold),
                                color = Color(0xFFDDE7F2),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (prefs.showTorchButton) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (flashlightOn) accent.copy(alpha = 0.24f) else Color.Black,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (flashlightOn) accent else Color(0xFF222B36),
                                ),
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(flashlightOn) {
                                        detectTapGestures(
                                            onLongPress = {
                                                registerUserTouch()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                flashlightOn = onToggleFlashlight(!flashlightOn)
                                            },
                                            onDoubleTap = {
                                                registerUserTouch()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                flashlightOn = onToggleFlashlight(!flashlightOn)
                                            },
                                        )
                                    }
                                    .testTag("aod_flashlight_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                                        contentDescription = "Hold to toggle flashlight",
                                        tint = if (flashlightOn) accent else Color(0xFF9AA8B8),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "HOLD",
                                style = MonoLabelStyle.copy(fontSize = 8.5.sp),
                                color = Color(0xFF515E6E),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }

                    // Centered Live Wattage / mA readout
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy((5f * wattScale).dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size((18f * wattScale).dp),
                            )
                            Text(
                                text = livePowerText,
                                style = TextStyle(
                                    fontFamily = MontserratAlternatesFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (22f * wattScale).sp,
                                    letterSpacing = (-0.5).sp,
                                ),
                                color = accent,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("aod_bottom_wattage_text"),
                            )
                        }
                        Text(
                            text = if (prefs.doubleTapToExit) "DOUBLE-TAP TO EXIT" else "TAP FOR EXIT CONTROL",
                            style = MonoLabelStyle.copy(
                                fontSize = (9.5f * landscapeScale.coerceAtMost(1.38f)).sp,
                                letterSpacing = 0.9.sp,
                            ),
                            color = Color(0xFF566373),
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    if (prefs.showCameraButton) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black,
                                border = BorderStroke(1.dp, Color(0xFF222B36)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onLongPress = {
                                                registerUserTouch()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onLaunchCamera()
                                            },
                                            onDoubleTap = {
                                                registerUserTouch()
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                onLaunchCamera()
                                            },
                                        )
                                    }
                                    .testTag("aod_camera_button"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = "Hold to open camera",
                                        tint = Color(0xFF9AA8B8),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            Text(
                                text = "HOLD",
                                style = MonoLabelStyle.copy(fontSize = 8.5.sp),
                                color = Color(0xFF515E6E),
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.size(48.dp))
                    }
                }
            }
        }
        }
    }
}
