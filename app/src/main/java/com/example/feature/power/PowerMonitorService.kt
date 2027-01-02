package com.example.feature.power

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.ForegroundServiceStartNotAllowedException
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.AKitCoroutineGuards
import com.example.core.CrashLoopBreaker
import com.example.data.AccentSwatch
import com.example.data.FloatingPillStyle
import com.example.data.ThemePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.roundToInt

class PowerMonitorService : Service() {

    private val serviceScope = AKitCoroutineGuards.safeScope(Dispatchers.Main.immediate, "PowerMonitorService")

    private var windowManager: WindowManager? = null
    private var hudContainer: LinearLayout? = null
    private var hudMetricsText: TextView? = null
    private var hudSubMetricsText: TextView? = null
    private var hudCloseText: TextView? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var hudBackgroundDrawable: GradientDrawable? = null
    private var lastHudStyleKey: String? = null
    private var lastOngoingNotificationKey: String? = null

    private var highAlarmLatched = false
    private var lowAlarmLatched = false
    private var overheatAlarmLatched = false

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var shouldStayPersistent = true

    @Volatile
    private var autoLaunchAodEnabled = false

    @Volatile
    private var hasThemePrefsHydrated = false

    @Volatile
    private var isServiceInitialized = false

    @Volatile
    private var isScreenInteractive = true

    private var screenOffRetriggerJob: Job? = null

    /**
     * Zero-delay dynamic BroadcastReceiver for charger plug-in, unplug, screen-on, and screen-off
     * events. Runs continuously inside this persistent foreground service even when A-Kit is
     * closed or swiped from Recent Apps and the device screen is locked.
     */
    private val powerConnectionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    screenOffRetriggerJob?.cancel()
                    if (autoLaunchAodEnabled || PowerTelemetryEngine.isAutoLaunchAodEnabled) {
                        launchChargingAodImmediately(applicationContext)
                    }
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    screenOffRetriggerJob?.cancel()
                    dismissChargingAodImmediately(applicationContext)
                    BatteryAlarmEngine.onPowerDisconnected(applicationContext)
                }
                Intent.ACTION_SCREEN_ON -> {
                    screenOffRetriggerJob?.cancel()
                    isScreenInteractive = true
                    PowerTelemetryEngine.setScreenInteractive(true)
                }
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    PowerTelemetryEngine.setScreenInteractive(false)
                    // AmpereFlow-style re-trigger: whenever the user locks/turns off the screen
                    // while still plugged in, automatically re-launch Charging AOD.
                    if (!autoLaunchAodEnabled && !PowerTelemetryEngine.isAutoLaunchAodEnabled) return
                    if (!isDeviceCurrentlyPluggedIn(applicationContext)) return
                    if (PowerTelemetryEngine.isAodCurrentlyVisible) return

                    screenOffRetriggerJob?.cancel()
                    screenOffRetriggerJob = serviceScope.launch {
                        // Brief pause so the OS completes its screen-off transition cleanly
                        delay(380L)
                        if (!autoLaunchAodEnabled && !PowerTelemetryEngine.isAutoLaunchAodEnabled) return@launch
                        if (!isDeviceCurrentlyPluggedIn(applicationContext)) return@launch
                        if (PowerTelemetryEngine.isAodCurrentlyVisible) return@launch
                        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                        if (pm?.isInteractive == true) return@launch
                        launchChargingAodImmediately(applicationContext)
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        // Always create notification channels and promote immediately on the very first lines
        // before any preference read, receiver registration, or WindowManager access.
        createNotificationChannels()
        if (!startForegroundSafely(PowerTelemetryEngine.state.value, action = "onCreate")) {
            postStopForegroundAndSelf()
            return
        }
        ensureServiceInitialized()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val actionName = intent?.action ?: "NULL_INTENT"
        // Always satisfy startForegroundService() contract unconditionally at the very top of
        // onStartCommand() before any early return, action check, or stopSelf() call.
        createNotificationChannels()
        val promoted = startForegroundSafely(PowerTelemetryEngine.state.value, action = actionName)

        when (intent?.action) {
            ACTION_STOP -> {
                PowerTelemetryEngine.updateSettings {
                    it.copy(
                        hudEnabled = false,
                        highChargeAlarmEnabled = false,
                        lowBatteryAlarmEnabled = false,
                        overheatAlarmEnabled = false,
                    )
                }
                // Post stop AFTER foreground promotion completes so startForegroundService()
                // contract is always fulfilled before teardown.
                postStopForegroundAndSelf()
                return START_NOT_STICKY
            }
            ACTION_DISMISS_HUD -> {
                PowerTelemetryEngine.updateSettings { it.copy(hudEnabled = false) }
            }
            null -> {
                // Defensive guard: never keep running on a null-intent restart.
                postStopForegroundAndSelf()
                return START_NOT_STICKY
            }
        }

        if (!promoted) {
            postStopForegroundAndSelf()
            return START_NOT_STICKY
        }

        ensureServiceInitialized()
        // Always return START_NOT_STICKY so Android never silently restarts this service in the
        // background with a null intent minutes later.
        return START_NOT_STICKY
    }

    private fun ensureServiceInitialized() {
        if (isServiceInitialized) return
        isServiceInitialized = true

        isScreenInteractive = (getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isInteractive ?: true
        PowerTelemetryEngine.setScreenInteractive(isScreenInteractive)
        PowerTelemetryEngine.setServiceRunning(true)
        PowerTelemetryEngine.ensureInitialized(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager

        // Dynamically register zero-delay charger connection / disconnection + screen state listener
        val powerFilter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                powerConnectionReceiver,
                powerFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }

        // Hydrate Design Studio & Auto-Launch AOD preferences directly from DataStore so
        // cold starts never stop early on uninitialized default values.
        val themePrefsRepo = ThemePreferencesRepository(applicationContext)
        serviceScope.launch {
            themePrefsRepo.preferencesFlow.collect { prefs ->
                hasThemePrefsHydrated = true
                autoLaunchAodEnabled = prefs.autoLaunchAodOnPlugIn
                PowerTelemetryEngine.updateDesignPreferences(prefs)
                if (PowerTelemetryEngine.isAutoLaunchAodEnabled != prefs.autoLaunchAodOnPlugIn) {
                    PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(
                        enabled = prefs.autoLaunchAodOnPlugIn,
                        syncService = false,
                    )
                }
            }
        }

        serviceScope.launch {
            combine(
                PowerTelemetryEngine.state,
                PowerTelemetryEngine.designConfig,
                PowerTelemetryEngine.autoLaunchAodEnabledFlow,
                PowerTelemetryEngine.settingsHydrated,
            ) { state, design, autoAod, powerHydrated ->
                Quad(state, design, autoAod, powerHydrated)
            }.collect { (state, design, autoAod, powerHydrated) ->
                autoLaunchAodEnabled = autoAod
                val keepAlive = state.settings.requiresBackgroundService || autoAod
                shouldStayPersistent = keepAlive
                PowerTelemetryEngine.setActiveMonitoringNeeded(state.settings.requiresBackgroundService)

                syncHudOverlay(state, design)
                evaluateProtectionAlarms(state)
                updateForegroundNotification(state, autoAod)

                // Wait until BOTH DataStore streams have hydrated before auto-stopping,
                // preventing premature stopForeground/stopSelf during service startup.
                if (powerHydrated && hasThemePrefsHydrated && !keepAlive) {
                    postStopForegroundAndSelf()
                }
            }
        }
    }

    private data class Quad<A, B, C, D>(
        val first: A,
        val second: B,
        val third: C,
        val fourth: D,
    )

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Do NOT schedule headless background AlarmManager restarts; Android 14/15/16
        // blocks background FGS starts and triggers ForegroundServiceDidNotStartInTimeException.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        runCatching { unregisterReceiver(powerConnectionReceiver) }
        removeHudOverlay()
        lastOngoingNotificationKey = null
        PowerTelemetryEngine.setActiveMonitoringNeeded(false)
        PowerTelemetryEngine.setServiceRunning(false)
        markServiceStopped()
        isServiceInitialized = false
        hasThemePrefsHydrated = false
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely(state: PowerTelemetryState, action: String): Boolean {
        lastOngoingNotificationKey = null
        val notification = buildSafeOngoingNotification(state, autoLaunchAodEnabled)
        return try {
            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(
                this,
                ONGOING_NOTIFICATION_ID,
                notification,
                fgsType,
            )
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "PowerMonitorService startForeground denied (SecurityException)", e)
            CrashLoopBreaker.appendDiagnosticError(applicationContext, "PowerMonitorService.startForeground", action, e)
            false
        } catch (e: IllegalStateException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                Log.w(TAG, "PowerMonitorService startForeground not allowed", e)
            } else {
                Log.w(TAG, "PowerMonitorService startForeground failed (IllegalStateException)", e)
            }
            CrashLoopBreaker.appendDiagnosticError(applicationContext, "PowerMonitorService.startForeground", action, e)
            false
        } catch (e: Throwable) {
            Log.w(TAG, "PowerMonitorService startForeground failed unexpectedly", e)
            CrashLoopBreaker.appendDiagnosticError(applicationContext, "PowerMonitorService.startForeground", action, e)
            false
        }
    }

    private fun postStopForegroundAndSelf() {
        shouldStayPersistent = false
        mainHandler.post {
            PowerTelemetryEngine.setServiceRunning(false)
            markServiceStopped()
            runCatching {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            }
            runCatching { stopSelf() }
        }
    }

    private fun buildSafeOngoingNotification(state: PowerTelemetryState, autoAod: Boolean): Notification {
        return runCatching {
            buildOngoingNotification(state, autoAod)
        }.getOrElse {
            NotificationCompat.Builder(this, CHANNEL_MONITOR_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle("A-Kit Power")
                .setContentText("Power telemetry active")
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        }
    }

    private fun updateForegroundNotification(state: PowerTelemetryState, autoAod: Boolean) {
        val activeKey = if (isScreenInteractive) {
            val wattsKey = String.format(Locale.US, "%.1f", state.wattage)
            val tempKey = state.settings.tempUnit.format(state.temperatureCelsius)
            "${state.levelPercent}|$wattsKey|${abs(state.currentNowMa)}|$tempKey|${state.settings.hudEnabled}|${state.settings.activeAlarmCount}|$autoAod"
        } else {
            "OFF|${state.levelPercent}|${state.isCharging}|${state.settings.activeAlarmCount}|$autoAod"
        }
        if (activeKey == lastOngoingNotificationKey) return
        lastOngoingNotificationKey = activeKey
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        runCatching {
            nm.notify(ONGOING_NOTIFICATION_ID, buildOngoingNotification(state, autoAod))
        }
    }

    private fun buildOngoingNotification(state: PowerTelemetryState, autoAod: Boolean): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, PowerMonitorService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val tempFormatted = state.settings.tempUnit.format(state.temperatureCelsius)
        val wattsFormatted = String.format(Locale.US, "%.1fW", state.wattage)
        val guardsLabel = buildList {
            if (state.settings.hudEnabled) add("HUD")
            if (state.settings.activeAlarmCount > 0) add("${state.settings.activeAlarmCount} Guards")
            if (autoAod) add("AOD Trigger")
        }.joinToString(" • ").ifEmpty { "Power Telemetry" }

        return NotificationCompat.Builder(this, CHANNEL_MONITOR_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
            .setContentTitle("A-Kit Power • ${state.levelPercent}% ($wattsFormatted)")
            .setContentText("$tempFormatted • ${abs(state.currentNowMa)}mA • $guardsLabel")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop Guard", stopIntent)
            .build()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun syncHudOverlay(state: PowerTelemetryState, design: DesignConfigSnapshot) {
        val canDraw = Settings.canDrawOverlays(this)
        if (!state.settings.hudEnabled || !canDraw) {
            removeHudOverlay()
            return
        }

        if (hudContainer == null) {
            createHudView(state)
        }
        updateHudAppearanceAndText(state, design)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun createHudView(state: PowerTelemetryState) {
        val wm = windowManager ?: return
        val density = resources.displayMetrics.density
        val padH = (12 * density).roundToInt()
        val padV = (7 * density).roundToInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            elevation = 8 * density
        }

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.START
        }

        val metricsTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            setSingleLine(true)
        }

        val subMetricsTv = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            typeface = Typeface.MONOSPACE
            setSingleLine(true)
            visibility = View.GONE
        }

        textColumn.addView(metricsTv)
        textColumn.addView(subMetricsTv)

        val closeTv = TextView(this).apply {
            text = "  ×"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.argb(190, 220, 230, 220))
            setOnClickListener {
                PowerTelemetryEngine.updateSettings { it.copy(hudEnabled = false) }
            }
        }

        container.addView(textColumn)
        container.addView(closeTv)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (24 * density).roundToInt()
            y = (110 * density).roundToInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        container.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = initialX + (event.rawX - initialTouchX).roundToInt()
                    params.y = initialY + (event.rawY - initialTouchY).roundToInt()
                    runCatching { wm.updateViewLayout(container, params) }
                    true
                }
                else -> false
            }
        }

        runCatching {
            wm.addView(container, params)
            hudContainer = container
            hudMetricsText = metricsTv
            hudSubMetricsText = subMetricsTv
            hudCloseText = closeTv
            hudParams = params
        }
    }

    private fun updateHudAppearanceAndText(state: PowerTelemetryState, design: DesignConfigSnapshot) {
        val container = hudContainer ?: return
        val metricsTv = hudMetricsText ?: return
        val subMetricsTv = hudSubMetricsText ?: return

        val accentArgb = AccentSwatch.resolveArgb(
            swatch = design.accentSwatch,
            customArgb = design.preferences.customAccentArgb,
            isCharging = state.isCharging,
        )
        val alphaByte = (state.settings.hudOpacity.coerceIn(0.4f, 1.0f) * 255).roundToInt()
        val density = resources.displayMetrics.density

        val boltPrefix = if (state.isCharging) "⚡" else "•"
        val wattsStr = String.format(Locale.US, "%.1fW", state.wattage)
        val maStr = "${if (state.currentNowMa >= 0) "+" else ""}${state.currentNowMa}mA"
        val tempStr = state.settings.tempUnit.format(state.temperatureCelsius)
        val voltStr = String.format(Locale.US, "%.2fV", state.rawVoltageMv / 1000f)

        val topGlass: Int
        val bottomGlass: Int
        val strokeColor: Int
        val cornerRadiusPx: Float
        val strokeWidthPx: Int

        when (design.floatingPillStyle) {
            FloatingPillStyle.COMPACT_SINGLE_LINE -> {
                topGlass = Color.argb((alphaByte * 0.78f).roundToInt().coerceIn(135, 225), 28, 36, 44)
                bottomGlass = Color.argb((alphaByte * 0.72f).roundToInt().coerceIn(125, 215), 16, 21, 28)
                strokeColor = Color.argb(
                    (alphaByte * 0.75f).roundToInt().coerceIn(100, 240),
                    ((Color.red(accentArgb) + 255) / 2).coerceIn(0, 255),
                    ((Color.green(accentArgb) + 255) / 2).coerceIn(0, 255),
                    ((Color.blue(accentArgb) + 255) / 2).coerceIn(0, 255),
                )
                cornerRadiusPx = 999f * density
                strokeWidthPx = (1.35f * density).roundToInt().coerceAtLeast(1)
                metricsTv.text = "$boltPrefix $wattsStr  $maStr  $tempStr"
                metricsTv.setTextColor(accentArgb)
                subMetricsTv.visibility = View.GONE
            }

            FloatingPillStyle.TWO_ROW_BOXED -> {
                topGlass = Color.argb((alphaByte * 0.84f).roundToInt().coerceIn(155, 232), 26, 33, 41)
                bottomGlass = Color.argb((alphaByte * 0.78f).roundToInt().coerceIn(145, 224), 16, 21, 28)
                strokeColor = Color.argb(
                    (alphaByte * 0.74f).roundToInt().coerceIn(95, 235),
                    Color.red(accentArgb),
                    Color.green(accentArgb),
                    Color.blue(accentArgb),
                )
                cornerRadiusPx = 15f * density
                strokeWidthPx = (1.4f * density).roundToInt().coerceAtLeast(1)
                metricsTv.text = "$boltPrefix $wattsStr  •  ${state.levelPercent}%"
                metricsTv.setTextColor(accentArgb)
                subMetricsTv.visibility = View.VISIBLE
                subMetricsTv.text = "$maStr  •  $tempStr  •  $voltStr"
                subMetricsTv.setTextColor(Color.argb(230, 224, 236, 246))
            }

            FloatingPillStyle.GLASS_PILL -> {
                val glassTopAlpha = (alphaByte * 0.72f).roundToInt().coerceIn(120, 205)
                val glassBotAlpha = (alphaByte * 0.64f).roundToInt().coerceIn(105, 190)
                topGlass = Color.argb(
                    glassTopAlpha,
                    (Color.red(accentArgb) * 0.14f + 26).roundToInt().coerceIn(0, 255),
                    (Color.green(accentArgb) * 0.18f + 32).roundToInt().coerceIn(0, 255),
                    (Color.blue(accentArgb) * 0.22f + 40).roundToInt().coerceIn(0, 255),
                )
                bottomGlass = Color.argb(
                    glassBotAlpha,
                    (Color.red(accentArgb) * 0.10f + 16).roundToInt().coerceIn(0, 255),
                    (Color.green(accentArgb) * 0.14f + 20).roundToInt().coerceIn(0, 255),
                    (Color.blue(accentArgb) * 0.18f + 28).roundToInt().coerceIn(0, 255),
                )
                strokeColor = Color.argb(
                    220,
                    ((Color.red(accentArgb) + 180) / 2).coerceIn(0, 255),
                    ((Color.green(accentArgb) + 235) / 2).coerceIn(0, 255),
                    ((Color.blue(accentArgb) + 255) / 2).coerceIn(0, 255),
                )
                cornerRadiusPx = 999f * density
                strokeWidthPx = (1.65f * density).roundToInt().coerceAtLeast(2)
                metricsTv.text = "$boltPrefix $wattsStr • $tempStr • ${state.levelPercent}%"
                metricsTv.setTextColor(Color.WHITE)
                subMetricsTv.visibility = View.GONE
            }
        }

        val styleKey = "${design.floatingPillStyle.name}|$accentArgb|$alphaByte|${(density * 100).roundToInt()}"
        if (hudBackgroundDrawable == null || lastHudStyleKey != styleKey) {
            lastHudStyleKey = styleKey
            val drawable = hudBackgroundDrawable ?: GradientDrawable().also {
                it.shape = GradientDrawable.RECTANGLE
                it.orientation = GradientDrawable.Orientation.TOP_BOTTOM
                hudBackgroundDrawable = it
            }
            drawable.colors = intArrayOf(topGlass, bottomGlass)
            drawable.cornerRadius = cornerRadiusPx
            drawable.setStroke(strokeWidthPx, strokeColor)
            if (container.background !== drawable) {
                container.background = drawable
            }
        }
    }

    private fun removeHudOverlay() {
        val container = hudContainer ?: return
        runCatching { windowManager?.removeView(container) }
        hudContainer = null
        hudMetricsText = null
        hudSubMetricsText = null
        hudCloseText = null
        hudParams = null
        hudBackgroundDrawable = null
        lastHudStyleKey = null
    }

    private fun evaluateProtectionAlarms(state: PowerTelemetryState) {
        if (!state.hasLiveReading) return
        val settings = state.settings

        // 1. High Charge Limit Alarm
        if (settings.highChargeAlarmEnabled) {
            if (state.isCharging && state.levelPercent >= settings.highChargeThreshold) {
                if (!highAlarmLatched) {
                    highAlarmLatched = true
                    fireProtectionAlert(
                        notificationId = ALERT_HIGH_ID,
                        title = getString(R.string.power_alarm_high_title, state.levelPercent),
                        message = getString(R.string.power_alarm_high_message, settings.highChargeThreshold),
                        playSound = settings.alarmSoundEnabled,
                        stopOnUnplug = true,
                    )
                }
            } else if (state.levelPercent <= settings.highChargeThreshold - 2 || !state.isCharging) {
                highAlarmLatched = false
            }
        } else {
            highAlarmLatched = false
        }

        // 2. Low Battery Alert
        if (settings.lowBatteryAlarmEnabled) {
            if (!state.isCharging && state.levelPercent <= settings.lowBatteryThreshold) {
                if (!lowAlarmLatched) {
                    lowAlarmLatched = true
                    fireProtectionAlert(
                        notificationId = ALERT_LOW_ID,
                        title = getString(R.string.power_alarm_low_title, state.levelPercent),
                        message = getString(R.string.power_alarm_low_message, settings.lowBatteryThreshold),
                        playSound = settings.alarmSoundEnabled,
                        stopOnUnplug = false,
                    )
                }
            } else if (state.levelPercent >= settings.lowBatteryThreshold + 3 || state.isCharging) {
                lowAlarmLatched = false
            }
        } else {
            lowAlarmLatched = false
        }

        // 3. Overheat Thermal Alert
        if (settings.overheatAlarmEnabled) {
            if (state.temperatureCelsius >= settings.overheatThresholdC) {
                if (!overheatAlarmLatched) {
                    overheatAlarmLatched = true
                    val tempStr = settings.tempUnit.format(state.temperatureCelsius)
                    val limitStr = settings.tempUnit.format(settings.overheatThresholdC.toFloat())
                    fireProtectionAlert(
                        notificationId = ALERT_OVERHEAT_ID,
                        title = getString(R.string.power_alarm_overheat_title, tempStr),
                        message = getString(R.string.power_alarm_overheat_message, limitStr),
                        playSound = settings.alarmSoundEnabled,
                        stopOnUnplug = false,
                    )
                }
            } else if (state.temperatureCelsius <= settings.overheatThresholdC - 2f) {
                overheatAlarmLatched = false
            }
        } else {
            overheatAlarmLatched = false
        }
    }

    private fun fireProtectionAlert(
        notificationId: Int,
        title: String,
        message: String,
        playSound: Boolean,
        stopOnUnplug: Boolean,
    ) {
        PowerTelemetryEngine.setActiveAlert("$title — $message")
        BatteryAlarmEngine.startAlarm(
            context = applicationContext,
            playSound = playSound,
            notificationId = notificationId,
            autoStopOnUnplug = stopOnUnplug,
        )

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val openIntent = PendingIntent.getActivity(
            this,
            notificationId,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getBroadcast(
            this,
            notificationId + 50,
            Intent(this, BatteryAlarmStopReceiver::class.java).apply {
                action = BatteryAlarmStopReceiver.ACTION_STOP_ALARM
                putExtra(BatteryAlarmStopReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ALARM_RING_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(openIntent)
            .setDeleteIntent(stopIntent)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.power_alarm_stop_action),
                stopIntent,
            )
            .build()
        runCatching { nm.notify(notificationId, notification) }
    }

    private fun createNotificationChannels() {
        ensureChannelsStatic(this)
    }

    companion object {
        private const val TAG = "PowerMonitorService"
        private const val CHANNEL_MONITOR_ID = "akit_power_monitor_channel"
        private const val CHANNEL_ALERTS_ID = "akit_power_alerts_channel"
        private const val CHANNEL_ALARM_RING_ID = "akit_power_alarm_ring_v2_channel"
        private const val CHANNEL_SESSION_SUMMARY_ID = "akit_charging_summary_channel"
        private const val CHANNEL_AOD_LAUNCH_ID = "akit_aod_lockscreen_launch_channel"
        private const val ONGOING_NOTIFICATION_ID = 4101
        private const val ALERT_HIGH_ID = 4102
        private const val ALERT_LOW_ID = 4103
        private const val ALERT_OVERHEAT_ID = 4104
        private const val SESSION_SUMMARY_NOTIFICATION_ID = 4108
        const val AOD_LAUNCH_NOTIFICATION_ID = 4109
        private const val RESTART_REQUEST_CODE = 4190

        const val ACTION_SYNC = "com.example.feature.power.ACTION_SYNC"
        const val ACTION_STOP = "com.example.feature.power.ACTION_STOP"
        const val ACTION_DISMISS_HUD = "com.example.feature.power.ACTION_DISMISS_HUD"

        internal fun ensureChannelsStatic(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR_ID,
                "Power Telemetry & HUD",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps live wattage HUD, lockscreen Charging AOD trigger, and battery guards active."
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
            }

            val alarmSoundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val alertChannel = NotificationChannel(
                CHANNEL_ALERTS_ID,
                "Battery Protection Alarms",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Alerts for charge limit, low battery, and overheat thermal thresholds."
                enableVibration(true)
                setSound(
                    alarmSoundUri,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }

            // Dedicated v2 high-importance alarm channel (DND bypass + lockscreen visibility).
            // Audio/vibration is driven directly by BatteryAlarmEngine on USAGE_ALARM so it rings
            // even on Silent/Vibrate without double-playing a notification ping.
            val alarmRingChannel = NotificationChannel(
                CHANNEL_ALARM_RING_ID,
                context.getString(R.string.power_alarm_channel_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.power_alarm_channel_desc)
                enableVibration(true)
                setBypassDnd(true)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            val sessionSummaryChannel = NotificationChannel(
                CHANNEL_SESSION_SUMMARY_ID,
                context.getString(R.string.power_session_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.power_session_channel_desc)
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }

            val aodLaunchChannel = NotificationChannel(
                CHANNEL_AOD_LAUNCH_ID,
                "Charging AOD Lockscreen Trigger",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Wakes and displays the AMOLED Charging AOD screen over the lockscreen on plug-in."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }

            runCatching { nm.createNotificationChannel(monitorChannel) }
            runCatching { nm.createNotificationChannel(alertChannel) }
            runCatching { nm.createNotificationChannel(alarmRingChannel) }
            runCatching { nm.createNotificationChannel(sessionSummaryChannel) }
            runCatching { nm.createNotificationChannel(aodLaunchChannel) }
        }

        fun postChargingSessionSummaryNotification(
            context: Context,
            record: ChargingSessionRecord,
            tempUnit: TempUnit,
        ) {
            val app = context.applicationContext
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    app,
                    android.Manifest.permission.POST_NOTIFICATIONS,
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                if (!granted) return
            }
            ensureChannelsStatic(app)
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val gained = (record.endPercent - record.startPercent).coerceAtLeast(0)
            val durationMin = ((record.endedAtMs - record.startedAtMs).coerceAtLeast(0L) / 60_000L).toInt()
            val durationText = formatSessionDuration(durationMin)
            val title = app.getString(R.string.power_session_notif_title, gained, durationText)
            val body = app.getString(
                R.string.power_session_notif_body,
                record.startPercent,
                record.endPercent,
                String.format(Locale.US, "%.1f W", record.avgWatts),
                String.format(Locale.US, "%.1f W", record.peakWatts),
                tempUnit.format(record.maxTempCelsius),
            )
            val openIntent = PendingIntent.getActivity(
                app,
                SESSION_SUMMARY_NOTIFICATION_ID,
                Intent(app, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_SESSION_SUMMARY_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
            runCatching { nm.notify(SESSION_SUMMARY_NOTIFICATION_ID, notification) }
        }

        /**
         * Launches [ChargingAodActivity] with zero delay on charger plug-in—compatible with
         * HyperOS / MIUI and Android 14+ background activity launch restrictions:
         * 1. Acquires a short [PowerManager.SCREEN_BRIGHT_WAKE_LOCK] + [PowerManager.ACQUIRE_CAUSES_WAKEUP]
         *    to wake the screen immediately when power connects while the display is off.
         * 2. Posts a high-priority `FullScreenIntent` notification (using `USE_FULL_SCREEN_INTENT`)
         *    so the OS reliably brings [ChargingAodActivity] directly above the lockscreen.
         * 3. Also fires direct `startActivity()` when overlay or background pop-up permission is granted.
         */
        fun isDeviceCurrentlyPluggedIn(context: Context): Boolean {
            val sticky = runCatching {
                context.applicationContext.registerReceiver(
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                )
            }.getOrNull()
            if (sticky != null) {
                val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                return plugged != 0 ||
                    status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
            return PowerTelemetryEngine.state.value.isCharging
        }

        fun isWithinHideSchedule(
            enabled: Boolean,
            fromMinutes: Int,
            untilMinutes: Int,
        ): Boolean {
            if (!enabled || fromMinutes == untilMinutes) return false
            val cal = java.util.Calendar.getInstance()
            val nowMinutes = cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
            return if (fromMinutes < untilMinutes) {
                nowMinutes in fromMinutes until untilMinutes
            } else {
                // Overnight window (e.g. 22:00 -> 06:00)
                nowMinutes >= fromMinutes || nowMinutes < untilMinutes
            }
        }

        private const val AOD_LAUNCH_COOLDOWN_MS = 2_500L
        private val lastAodLaunchElapsedMs = AtomicLong(0L)
        private val aodLaunchInFlight = AtomicBoolean(false)

        @SuppressLint("WakelockTimeout")
        fun launchChargingAodImmediately(
            context: Context,
            isManualPreview: Boolean = false,
        ) {
            if (!aodLaunchInFlight.compareAndSet(false, true)) return
            try {
                if (!isManualPreview) {
                    if (PowerTelemetryEngine.isAodCurrentlyVisible) return
                    val nowElapsed = SystemClock.elapsedRealtime()
                    val prevElapsed = lastAodLaunchElapsedMs.get()
                    if (prevElapsed > 0L && nowElapsed - prevElapsed < AOD_LAUNCH_COOLDOWN_MS) return
                    if (!lastAodLaunchElapsedMs.compareAndSet(prevElapsed, nowElapsed)) return
                }

                val app = context.applicationContext
                val prefs = PowerTelemetryEngine.designConfig.value.preferences
                if (!isManualPreview && isWithinHideSchedule(
                        enabled = prefs.hideOnScheduleEnabled,
                        fromMinutes = prefs.hideScheduleFromMinutes,
                        untilMinutes = prefs.hideScheduleUntilMinutes,
                    )
                ) {
                    return
                }

                ensureChannelsStatic(app)
                PowerTelemetryEngine.pollFreshHardwareSample(recordSample = true)

                val aodIntent = Intent(app, ChargingAodActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION,
                    )
                    putExtra(ChargingAodActivity.EXTRA_LAUNCHED_FROM_PLUGIN, !isManualPreview)
                    putExtra(ChargingAodActivity.EXTRA_IS_MANUAL_PREVIEW, isManualPreview)
                }

                // 1. Always wake the display immediately when power connects while locked or screen is off
                runCatching {
                    val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm != null) {
                        @Suppress("DEPRECATION")
                        val wl = pm.newWakeLock(
                            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                            "AKit:ChargingAodWake",
                        )
                        wl.setReferenceCounted(false)
                        wl.acquire(4_500L)
                    }
                }

                // 2. Always fire high-priority FullScreenIntent notification (Android 10–15 & HyperOS lockscreen wake)
                val fullScreenPi = PendingIntent.getActivity(
                    app,
                    AOD_LAUNCH_NOTIFICATION_ID,
                    aodIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                val notification = NotificationCompat.Builder(app, CHANNEL_AOD_LAUNCH_ID)
                    .setSmallIcon(android.R.drawable.ic_lock_idle_charging)
                    .setContentTitle("Charging AOD Active")
                    .setContentText("Tap to open live AMOLED charging screen")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_ALARM)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setTimeoutAfter(6_000L)
                    .setContentIntent(fullScreenPi)
                    .setFullScreenIntent(fullScreenPi, true)
                    .build()
                val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                runCatching { nm?.notify(AOD_LAUNCH_NOTIFICATION_ID, notification) }

                // 3. Direct zero-delay launch (succeeds immediately when overlay / HyperOS pop-up permission is granted)
                runCatching { app.startActivity(aodIntent) }
            } finally {
                aodLaunchInFlight.set(false)
            }
        }

        fun dismissChargingAodImmediately(context: Context) {
            lastAodLaunchElapsedMs.set(0L)
            val app = context.applicationContext
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(AOD_LAUNCH_NOTIFICATION_ID) }
            val dismissIntent = Intent(ChargingAodActivity.ACTION_DISMISS_AOD).apply {
                setPackage(app.packageName)
            }
            runCatching { app.sendBroadcast(dismissIntent) }
        }

        private const val MIN_STOP_AFTER_START_MS = 3_000L
        private val syncLock = Any()
        private val companionMainHandler = Handler(Looper.getMainLooper())

        @Volatile
        private var isActivityResumed = false

        @Volatile
        private var lastRequestedShouldRun: Boolean? = null

        @Volatile
        private var lastStartRequestedElapsedMs: Long = 0L

        private var pendingDelayedStop: Runnable? = null

        fun setAppForeground(resumed: Boolean) {
            isActivityResumed = resumed
        }

        private fun markServiceStopped() {
            synchronized(syncLock) {
                lastRequestedShouldRun = false
            }
        }

        fun isAppInForegroundState(context: Context): Boolean {
            if (isActivityResumed) return true
            val app = context.applicationContext
            val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val myPid = android.os.Process.myPid()
            return runCatching {
                am?.runningAppProcesses?.any { proc ->
                    proc.pid == myPid &&
                        proc.importance <= android.app.ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                } == true
            }.getOrDefault(false)
        }

        fun isBackgroundStartAllowed(context: Context): Boolean {
            return isAppInForegroundState(context)
        }

        fun syncServiceState(
            context: Context,
            settings: PowerSettings,
            autoLaunchAodOnPlugIn: Boolean = PowerTelemetryEngine.isAutoLaunchAodEnabled,
        ) {
            val app = context.applicationContext
            val shouldRun = settings.requiresBackgroundService || autoLaunchAodOnPlugIn
            val intent = Intent(app, PowerMonitorService::class.java).apply {
                action = if (shouldRun) ACTION_SYNC else ACTION_STOP
            }

            synchronized(syncLock) {
                if (!shouldRun) {
                    val elapsedSinceStart = SystemClock.elapsedRealtime() - lastStartRequestedElapsedMs
                    if (lastRequestedShouldRun == false && !PowerTelemetryEngine.isServiceCurrentlyRunning) {
                        return
                    }
                    // Never fire stopService() within the first few seconds after startForegroundService()
                    // so the service always finishes startForeground() cleanly first.
                    if (lastStartRequestedElapsedMs > 0L && elapsedSinceStart < MIN_STOP_AFTER_START_MS) {
                        val remainingMs = (MIN_STOP_AFTER_START_MS - elapsedSinceStart).coerceAtLeast(250L)
                        pendingDelayedStop?.let { companionMainHandler.removeCallbacks(it) }
                        val stopTask = Runnable {
                            synchronized(syncLock) {
                                pendingDelayedStop = null
                                if (lastRequestedShouldRun == true) return@Runnable
                                lastRequestedShouldRun = false
                            }
                            runCatching { app.stopService(intent) }
                        }
                        lastRequestedShouldRun = false
                        pendingDelayedStop = stopTask
                        companionMainHandler.postDelayed(stopTask, remainingMs)
                        return
                    }
                    pendingDelayedStop?.let { companionMainHandler.removeCallbacks(it) }
                    pendingDelayedStop = null
                    lastRequestedShouldRun = false
                    runCatching { app.stopService(intent) }
                    return
                }

                // Cancel any queued delayed stop if monitoring was re-enabled.
                pendingDelayedStop?.let {
                    companionMainHandler.removeCallbacks(it)
                    pendingDelayedStop = null
                }

                // Deduplicate start requests: never re-invoke startForegroundService() if already
                // running or already requested.
                if (PowerTelemetryEngine.isServiceCurrentlyRunning || lastRequestedShouldRun == true) {
                    return
                }

                // Only invoke ContextCompat.startForegroundService() when explicitly enabled AND
                // the app is currently in a valid foreground state (never from headless background).
                if (!isAppInForegroundState(app)) {
                    return
                }

                lastRequestedShouldRun = true
                lastStartRequestedElapsedMs = SystemClock.elapsedRealtime()
            }

            ensureChannelsStatic(app)
            try {
                ContextCompat.startForegroundService(app, intent)
            } catch (e: SecurityException) {
                Log.w(TAG, "Blocked starting PowerMonitorService (SecurityException)", e)
                CrashLoopBreaker.appendDiagnosticError(app, "PowerMonitorService.startForegroundService", intent.action, e)
                markServiceStopped()
                PowerTelemetryEngine.setServiceRunning(false)
            } catch (e: IllegalStateException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is ForegroundServiceStartNotAllowedException
                ) {
                    Log.w(TAG, "Blocked starting PowerMonitorService (ForegroundServiceStartNotAllowedException)", e)
                } else {
                    Log.w(TAG, "Blocked starting PowerMonitorService (IllegalStateException)", e)
                }
                CrashLoopBreaker.appendDiagnosticError(app, "PowerMonitorService.startForegroundService", intent.action, e)
                markServiceStopped()
                PowerTelemetryEngine.setServiceRunning(false)
            } catch (e: Throwable) {
                Log.w(TAG, "Unexpected failure starting PowerMonitorService", e)
                CrashLoopBreaker.appendDiagnosticError(app, "PowerMonitorService.startForegroundService", intent.action, e)
                markServiceStopped()
                PowerTelemetryEngine.setServiceRunning(false)
            }
        }

        fun scheduleImmediateRestart(context: Context) {
            // Intentionally disabled: headless AlarmManager restarts trigger
            // ForegroundServiceDidNotStartInTimeException on Android 14/15/16.
        }

        fun triggerAlarmSoundAndVibration(context: Context) {
            BatteryAlarmEngine.startTestAlert(
                context = context,
                playSound = PowerTelemetryEngine.state.value.settings.alarmSoundEnabled,
                durationMs = BatteryAlarmEngine.DEFAULT_TEST_DURATION_MS,
            )
        }
    }
}

fun formatSessionDuration(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h > 0 && m > 0 -> "${h}h ${m}m"
        h > 0 -> "${h}h"
        else -> "${m}m"
    }
}
