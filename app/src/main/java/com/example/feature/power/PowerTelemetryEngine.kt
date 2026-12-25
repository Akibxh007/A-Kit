package com.example.feature.power

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import com.example.core.AKitCoroutineGuards
import com.example.core.safeFinite
import com.example.data.AccentSwatch
import com.example.data.AppPreferences
import com.example.data.ClockNumberStyle
import com.example.data.FloatingPillStyle
import com.example.data.GaugeStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

data class DesignConfigSnapshot(
    val preferences: AppPreferences = AppPreferences(),
) {
    val gaugeStyle: GaugeStyle get() = preferences.gaugeStyle
    val floatingPillStyle: FloatingPillStyle get() = preferences.floatingPillStyle
    val clockNumberStyle: ClockNumberStyle get() = preferences.clockNumberStyle
    val accentSwatch: AccentSwatch get() = preferences.accentSwatch
}

/**
 * Shared local hardware telemetry engine used by PowerViewModel, ChargingAodActivity,
 * and PowerMonitorService so every UI surface and overlay reads identical live data.
 *
 * Battery-optimized: hardware polling runs at 1500ms ONLY while the Power screen is visible,
 * Charging AOD is active, or the Floating HUD / Protection Guard service is running.
 */
object PowerTelemetryEngine {

    private const val POLLING_INTERVAL_MS = 1_500L
    private const val AOD_POLLING_INTERVAL_MS = 1_000L

    private val scope = AKitCoroutineGuards.safeScope(Dispatchers.Default, "PowerTelemetryEngine")
    private val ioScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "PowerTelemetryIO")

    private val _state = MutableStateFlow(PowerTelemetryState())
    val state: StateFlow<PowerTelemetryState> = _state.asStateFlow()

    private val _designConfig = MutableStateFlow(DesignConfigSnapshot())
    val designConfig: StateFlow<DesignConfigSnapshot> = _designConfig.asStateFlow()

    @Volatile
    private var initialized = false
    private var appContext: Context? = null
    private var preferencesStore: PowerPreferencesStore? = null
    private var batteryManager: BatteryManager? = null
    private var healthEstimator: BatteryHealthEstimator? = null

    @Volatile
    private var isPowerScreenVisible = false

    @Volatile
    private var isAodVisible = false

    @Volatile
    private var isServiceActive = false

    val isAodCurrentlyVisible: Boolean
        get() = isAodVisible

    val isServiceCurrentlyRunning: Boolean
        get() = isServiceActive

    private val _autoLaunchAodEnabled = MutableStateFlow(false)
    val autoLaunchAodEnabledFlow: StateFlow<Boolean> = _autoLaunchAodEnabled.asStateFlow()

    private val _settingsHydrated = MutableStateFlow(false)
    val settingsHydrated: StateFlow<Boolean> = _settingsHydrated.asStateFlow()

    val isAutoLaunchAodEnabled: Boolean
        get() = _autoLaunchAodEnabled.value

    private var pollingJob: Job? = null
    private var lastIntent: Intent? = null
    private var lastBroadcastWasCharging: Boolean? = null

    // Live decimal battery percentage coulomb-counter interpolation state
    private var lastOsLevelPercent: Int = -1
    private var smoothExactPercent: Float = 0f
    private var lastIntegrationMs: Long = 0L

    // Active charging session analytics
    private var activeSessionStartMs: Long = 0L
    private var activeSessionStartPercent: Int = 0
    private var activeSessionMaxTempC: Float = 0f
    private var activeSessionPeakWatts: Float = 0f
    private var activeSessionWattSum: Float = 0f
    private var activeSessionSampleCount: Int = 0
    private var wasChargingSession: Boolean = false
    private var samplesSincePersist: Int = 0

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_BATTERY_CHANGED) {
                val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                val nowCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ||
                    plugged != 0

                val prevCharging = lastBroadcastWasCharging
                lastBroadcastWasCharging = nowCharging
                lastIntent = intent
                processReading(intent, recordSample = true)

                // Auto-launch Charging AOD on fresh plug-in if enabled in Settings
                if (prevCharging == false && nowCharging && _autoLaunchAodEnabled.value && !isAodVisible) {
                    val ctx = appContext
                    if (ctx != null) {
                        PowerMonitorService.launchChargingAodImmediately(ctx)
                    }
                }
                if (prevCharging == true && !nowCharging) {
                    appContext?.let { BatteryAlarmEngine.onPowerDisconnected(it) }
                }
            }
        }
    }

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) {
            refreshPermissions()
            return
        }
        val app = context.applicationContext
        appContext = app
        val store = PowerPreferencesStore(app)
        preferencesStore = store
        batteryManager = app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        initialized = true

        // Perform ALL disk I/O (persisted telemetry ring buffer, SharedPreferences health cache,
        // DataStore collectors, and initial sticky battery reading) asynchronously off the UI thread.
        ioScope.launch {
            runCatching {
                com.example.core.CrashLoopBreaker.purgeOversizedHistoryFilesIfNeeded(app)
            }
            runCatching {
                healthEstimator = BatteryHealthEstimator(app)
            }

            // Hydrate persisted telemetry history ring buffer (<= 250 samples / <= 64 KB)
            runCatching {
                val restored = store.loadTelemetryHistorySafely()
                if (restored.isNotEmpty()) {
                    _state.update { prev ->
                        val merged = sanitizeTelemetrySamples(restored + prev.sessionSamples, MAX_RETAINED_SAMPLES)
                        val restoredPeak = merged.maxOfOrNull { it.watts }?.safeFinite(0f) ?: 0f
                        prev.copy(
                            sessionSamples = merged,
                            peakSessionWatts = max(prev.peakSessionWatts.safeFinite(0f), restoredPeak),
                        )
                    }
                }
            }

            // Collect persisted Power settings
            ioScope.launch {
                store.settingsFlow.collect { settings ->
                    healthEstimator?.syncDesignCapacity(settings.designCapacityMah)
                    _state.update { it.copy(settings = settings) }
                    _settingsHydrated.value = true
                    lastIntent?.let { processReading(it, recordSample = false) }
                }
            }

            // Collect persisted session history
            ioScope.launch {
                store.sessionHistoryFlow.collect { history ->
                    _state.update { it.copy(sessionHistory = history) }
                }
            }

            // Collect persisted bracket stats
            ioScope.launch {
                store.bracketStatsFlow.collect { savedBrackets ->
                    val cleanSaved = sanitizeLevelBrackets(savedBrackets)
                    _state.update { current ->
                        val merged = current.bracketStats.map { live ->
                            val persisted = cleanSaved.firstOrNull { it.id == live.id }
                            if (persisted != null && persisted.sampleCount > live.sampleCount) persisted else live
                        }
                        current.copy(bracketStats = sanitizeLevelBrackets(merged))
                    }
                }
            }

            val sticky = runCatching {
                ContextCompat.registerReceiver(
                    app,
                    batteryReceiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED,
                )
            }.getOrElse {
                runCatching { app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) }.getOrNull()
            }
            if (sticky != null) {
                lastIntent = sticky
                val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val status = sticky.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                lastBroadcastWasCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL ||
                    plugged != 0
                processReading(sticky, recordSample = true)
            }
            refreshPermissions()
            updatePollingState()
        }
    }

    fun setPowerScreenVisible(visible: Boolean) {
        isPowerScreenVisible = visible
        if (visible) {
            pollOnceImmediately()
        }
        updatePollingState()
    }

    fun setAodVisible(visible: Boolean) {
        isAodVisible = visible
        if (visible) {
            pollOnceImmediately()
        }
        updatePollingState()
    }

    fun setServiceRunning(running: Boolean) {
        isServiceActive = running
        _state.update { it.copy(isGuardServiceRunning = running) }
        updatePollingState()
    }

    fun setAutoLaunchAodOnPlugIn(enabled: Boolean, syncService: Boolean = true) {
        val changed = _autoLaunchAodEnabled.value != enabled
        _autoLaunchAodEnabled.value = enabled
        if (!syncService || !changed) return
        if (!_settingsHydrated.value) return
        val ctx = appContext ?: return
        PowerMonitorService.syncServiceState(
            context = ctx,
            settings = _state.value.settings,
            autoLaunchAodOnPlugIn = enabled,
        )
    }

    fun updateDesignPreferences(preferences: AppPreferences) {
        _designConfig.value = DesignConfigSnapshot(preferences = preferences)
    }

    fun updateDesignConfig(
        gaugeStyle: GaugeStyle,
        floatingPillStyle: FloatingPillStyle,
        clockNumberStyle: ClockNumberStyle,
        accentSwatch: AccentSwatch,
    ) {
        _designConfig.update { current ->
            current.copy(
                preferences = current.preferences.copy(
                    gaugeStyle = gaugeStyle,
                    floatingPillStyle = floatingPillStyle,
                    clockNumberStyle = clockNumberStyle,
                    accentSwatch = accentSwatch,
                ),
            )
        }
    }

    @Synchronized
    private fun updatePollingState() {
        val shouldPoll = initialized && (isPowerScreenVisible || isAodVisible || isServiceActive)
        if (shouldPoll) {
            if (pollingJob?.isActive == true) return
            pollingJob = scope.launch {
                while (isActive) {
                    val intervalMs = if (isAodVisible) AOD_POLLING_INTERVAL_MS else POLLING_INTERVAL_MS
                    delay(intervalMs)
                    pollFreshHardwareSample(recordSample = true)
                }
            }
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    /**
     * Immediately reads a fresh hardware battery sticky intent and live [BatteryManager]
     * properties (current, voltage, temperature, charge counter) so Charging AOD and Power
     * screens never display frozen or stale cached telemetry.
     */
    fun pollFreshHardwareSample(recordSample: Boolean = true) {
        val ctx = appContext ?: return
        val freshIntent = runCatching {
            ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: lastIntent ?: return
        lastIntent = freshIntent
        processReading(freshIntent, recordSample = recordSample)
    }

    private fun pollOnceImmediately() {
        scope.launch {
            pollFreshHardwareSample(recordSample = false)
        }
    }

    fun getStore(context: Context): PowerPreferencesStore {
        ensureInitialized(context)
        return preferencesStore ?: PowerPreferencesStore(context.applicationContext)
    }

    fun refreshPermissions() {
        val ctx = appContext ?: return
        val overlayGranted = Settings.canDrawOverlays(ctx)
        val notifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                ctx,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        _state.update {
            it.copy(
                overlayPermissionGranted = overlayGranted,
                notificationPermissionGranted = notifGranted,
            )
        }
    }

    fun setActiveAlert(message: String?) {
        _state.update { it.copy(activeAlertMessage = message) }
    }

    fun updateSettings(transform: (PowerSettings) -> PowerSettings) {
        val store = preferencesStore ?: return
        scope.launch {
            store.updateSettings(transform)
        }
    }

    fun saveCurrentSessionSnapshot(notifyIfEnabled: Boolean = false) {
        val snapshot = _state.value
        val store = preferencesStore ?: return
        if (!snapshot.hasLiveReading) return

        val now = System.currentTimeMillis()
        val samples = snapshot.sessionSamples
        val startMs = if (activeSessionStartMs > 0L) activeSessionStartMs else (samples.firstOrNull()?.timestampMs ?: now)
        val startPct = if (activeSessionStartMs > 0L) activeSessionStartPercent else (samples.firstOrNull()?.levelPercent ?: snapshot.levelPercent)
        val avgW = if (activeSessionSampleCount > 0) {
            activeSessionWattSum / activeSessionSampleCount
        } else {
            snapshot.wattage
        }
        val peakW = max(activeSessionPeakWatts, snapshot.wattage).safeFinite(0f)
        val maxTemp = max(activeSessionMaxTempC, snapshot.temperatureCelsius).safeFinite(25f)

        val record = ChargingSessionRecord(
            id = "sess_$now",
            startedAtMs = startMs,
            endedAtMs = now,
            startPercent = startPct,
            endPercent = snapshot.levelPercent,
            peakWatts = peakW,
            avgWatts = avgW.safeFinite(0f),
            maxTempCelsius = maxTemp,
            isDualCell = snapshot.effectiveDualCellActive,
        )
        scope.launch {
            store.saveSession(record)
        }
        if (notifyIfEnabled && snapshot.settings.chargingSummaryNotificationEnabled) {
            appContext?.let { ctx ->
                PowerMonitorService.postChargingSessionSummaryNotification(
                    context = ctx,
                    record = record,
                    tempUnit = snapshot.settings.tempUnit,
                )
            }
        }
    }

    fun clearLocalAnalytics() {
        val store = preferencesStore ?: return
        activeSessionStartMs = System.currentTimeMillis()
        activeSessionStartPercent = _state.value.levelPercent
        activeSessionMaxTempC = _state.value.temperatureCelsius
        activeSessionPeakWatts = _state.value.wattage
        activeSessionWattSum = 0f
        activeSessionSampleCount = 0
        _state.update {
            it.copy(
                peakSessionWatts = it.wattage,
                sessionSamples = it.sessionSamples.takeLast(1),
                bracketStats = defaultBracketStats(),
                sessionHistory = emptyList(),
            )
        }
        ioScope.launch {
            store.clearSessions()
            store.clearTelemetryHistory()
        }
    }

    private fun processReading(intent: Intent, recordSample: Boolean) {
        runCatching {
            processReadingInternal(intent, recordSample)
        }
    }

    private fun processReadingInternal(intent: Intent, recordSample: Boolean) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else 0

        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        val tempC = (tempTenths / 10f).safeFinite(25f).coerceIn(-40f, 120f)

        val rawVoltageExtra = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val normalizedVoltageMv = when {
            rawVoltageExtra in 1..20 -> rawVoltageExtra * 1000
            rawVoltageExtra > 100_000 -> rawVoltageExtra / 1000 // microvolts on rare kernels
            else -> rawVoltageExtra
        }

        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val health = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
        val tech = intent.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)
            ?.takeIf { it.isNotBlank() } ?: "Li-ion"

        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0

        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Idle"
            else -> "Standby"
        }

        val pluggedLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Fast"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }

        val healthLabel = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Volt"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        // Read hardware current with floating-point precision (normalize µA vs mA across OEMs)
        val bm = batteryManager
        val rawCurrentNow = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
        val rawCurrentAvg = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
        val rawCurrent = rawCurrentNow ?: rawCurrentAvg ?: 0

        val absMaFloat = when {
            abs(rawCurrent) >= 10_000 -> abs(rawCurrent) / 1000f
            else -> abs(rawCurrent).toFloat()
        }

        val currentSettings = _state.value.settings
        val designMah = currentSettings.designCapacityMah.coerceAtLeast(1000)

        // Read raw hardware Charge Counter (µAh) for 2S half-capacity hint & smooth decimal %
        val chargeCounterUah = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            ?.takeIf { it != Int.MIN_VALUE && it > 0 }

        val rawCounterFullHintMah = if (chargeCounterUah != null && percent >= 5) {
            val currentChargeMah = if (chargeCounterUah >= 50_000) {
                chargeCounterUah / 1000.0
            } else {
                chargeCounterUah.toDouble()
            }
            (currentChargeMah / (percent / 100.0)).roundToInt().takeIf { it in 800..16000 }
        } else {
            null
        }

        // 1S vs 2S Dual-Cell calibration:
        // Never auto-multiply wattage on standard 1S single-cell phones (e.g. 6W–18W chargers).
        // Apply the 2x charge-pump / dual-cell multiplier ONLY when the user explicitly turns ON Dual-Cell (2S) mode.
        val kernelReportsSingleCellVoltage = normalizedVoltageMv in 3000..5400
        val rawSingleCellWatts = (normalizedVoltageMv / 1000f) * (absMaFloat / 1000f)
        val halfCapacitySignature = rawCounterFullHintMah != null &&
            rawCounterFullHintMah < (designMah * 0.62f).roundToInt()
        val fastChargePumpSignature = isCharging &&
            plugged == BatteryManager.BATTERY_PLUGGED_AC &&
            rawSingleCellWatts > 22f

        val autoDualCellDetected = kernelReportsSingleCellVoltage &&
            (halfCapacitySignature || fastChargePumpSignature)

        val effectiveDualCell = currentSettings.dualCellMode && kernelReportsSingleCellVoltage

        // Keep displayed voltage strictly as actual single-cell battery voltage (e.g. 3.98 V).
        // Apply the 2x multiplier ONLY to charging current & wattage when Dual-Cell (2S) is enabled.
        val effectiveVoltageMv = normalizedVoltageMv.coerceIn(0, 20_000)
        val chargeCurrentMultiplier = if (effectiveDualCell && isCharging) 2f else 1f
        val calibratedAbsMaFloat = (absMaFloat * chargeCurrentMultiplier).safeFinite(0f).coerceIn(0f, 50_000f)
        val calibratedAbsMaInt = calibratedAbsMaFloat.roundToInt()
        val signedMa = if (isCharging) calibratedAbsMaInt else -calibratedAbsMaInt

        // Accurate real-time wattage: Single-Cell Voltage (V) * Calibrated Current (A)
        val watts = ((effectiveVoltageMv / 1000f) * (calibratedAbsMaFloat / 1000f))
            .safeFinite(0f)
            .coerceIn(0f, 300f)

        val now = System.currentTimeMillis()

        // True State of Health (SoH %) & Full Charge Capacity (mAh) pipeline:
        // Sysfs charge_full -> Normalized CHARGE_COUNTER -> Coulomb-integration calibration -> Baseline
        val healthSnapshot = healthEstimator?.evaluate(
            batteryManager = bm,
            osLevelPercent = percent,
            osHealthCode = health,
            isCharging = isCharging,
            calibratedAbsMaFloat = calibratedAbsMaFloat,
            effectiveDualCell = effectiveDualCell,
            designCapacityMah = designMah,
            nowWallMs = now,
        ) ?: BatteryHealthSnapshot(
            estimatedFullCapacityMah = designMah,
            designCapacityMah = designMah,
            healthPercent = 100,
            source = BatteryHealthSource.BASELINE_PENDING_CALIBRATION,
        )

        val estimatedMah = healthSnapshot.estimatedFullCapacityMah
        val effectiveFullMah = estimatedMah.toFloat().coerceAtLeast(1500f)
        val healthPct = healthSnapshot.healthPercent

        // Smooth live decimal battery percentage using calibrated net current (never double-counted)
        val exactPercent = computeSmoothDecimalPercent(
            osPercent = percent,
            isCharging = isCharging,
            calibratedAbsMaFloat = calibratedAbsMaFloat,
            chargeCounterUah = chargeCounterUah,
            effectiveFullMah = effectiveFullMah,
            effectiveDualCell = effectiveDualCell,
            nowMs = now,
        )

        // Accurate Watt-Hour Energy Time Estimate using actual net charging power/capacity
        val (estimateLong, estimateShort) = computeTimeEstimate(
            bm = bm,
            osPercent = percent,
            exactPercent = exactPercent,
            isCharging = isCharging,
            watts = watts,
            calibratedAbsMaFloat = calibratedAbsMaFloat,
            effectiveFullMah = effectiveFullMah,
        )

        // Track automatic session start/end transitions (valid if >= 1 min OR >= 1% gained)
        if (recordSample) {
            if (isCharging && !wasChargingSession) {
                activeSessionStartMs = now
                activeSessionStartPercent = percent
                activeSessionMaxTempC = tempC
                activeSessionPeakWatts = watts
                activeSessionWattSum = 0f
                activeSessionSampleCount = 0
                wasChargingSession = true
            } else if (!isCharging && wasChargingSession) {
                val durationMs = (now - activeSessionStartMs).coerceAtLeast(0L)
                val gainedPct = percent - activeSessionStartPercent
                val isValidSession = durationMs >= 60_000L || gainedPct >= 1
                if (isValidSession && activeSessionStartMs > 0L) {
                    saveCurrentSessionSnapshot(notifyIfEnabled = true)
                }
                wasChargingSession = false
                activeSessionStartMs = now
                activeSessionStartPercent = percent
                activeSessionMaxTempC = tempC
                activeSessionPeakWatts = 0f
                activeSessionWattSum = 0f
                activeSessionSampleCount = 0
            }

            if (activeSessionStartMs == 0L) {
                activeSessionStartMs = now
                activeSessionStartPercent = percent
                activeSessionPeakWatts = watts
            }
            activeSessionMaxTempC = max(activeSessionMaxTempC.safeFinite(tempC), tempC).safeFinite(25f)
            if (isCharging || watts > 0.1f) {
                activeSessionPeakWatts = max(activeSessionPeakWatts.safeFinite(0f), watts.safeFinite(0f)).safeFinite(0f)
            }
            activeSessionWattSum = (activeSessionWattSum.safeFinite(0f) + watts.safeFinite(0f)).safeFinite(0f)
            activeSessionSampleCount = (activeSessionSampleCount + 1).coerceAtLeast(1)
        }

        _state.update { prev ->
            val newSamples = if (recordSample) {
                val sample = TelemetrySample(
                    timestampMs = now,
                    watts = watts.safeFinite(0f),
                    tempCelsius = tempC.safeFinite(25f),
                    levelPercent = percent.coerceIn(0, 100),
                    currentMa = signedMa,
                    voltageMv = effectiveVoltageMv,
                    healthPercent = healthPct.coerceIn(0, 100),
                    estimatedCapacityMah = estimatedMah.coerceAtLeast(500),
                )
                val sixHourCutoff = now - SIX_HOURS_MS
                val combined = prev.sessionSamples + sample
                val withinWindow = if (combined.size > MAX_RETAINED_SAMPLES) {
                    combined.filter { it.timestampMs >= sixHourCutoff }.takeLast(MAX_RETAINED_SAMPLES)
                } else {
                    combined
                }
                withinWindow
            } else {
                prev.sessionSamples
            }

            val updatedBrackets = if (recordSample && (isCharging || watts > 0.1f)) {
                prev.bracketStats.map { bracket ->
                    if (percent in bracket.minPercent..bracket.maxPercent) {
                        val nextCount = (bracket.sampleCount + 1).coerceAtMost(1_000_000)
                        val safePrevAvg = bracket.avgWatts.safeFinite(0f)
                        val nextAvg = (((safePrevAvg * bracket.sampleCount) + watts.safeFinite(0f)) / nextCount)
                            .safeFinite(0f)
                            .coerceIn(0f, 300f)
                        bracket.copy(
                            avgWatts = nextAvg,
                            peakWatts = max(bracket.peakWatts.safeFinite(0f), watts.safeFinite(0f))
                                .safeFinite(0f)
                                .coerceIn(0f, 300f),
                            sampleCount = nextCount,
                        )
                    } else {
                        bracket
                    }
                }
            } else {
                prev.bracketStats
            }

            if (recordSample) {
                samplesSincePersist += 1
                if (samplesSincePersist >= 10) {
                    samplesSincePersist = 0
                    val samplesToPersist = newSamples
                    preferencesStore?.let { store ->
                        ioScope.launch {
                            store.saveBracketStats(updatedBrackets)
                            store.saveTelemetryHistoryAtomically(samplesToPersist)
                        }
                    }
                }
            }

            prev.copy(
                levelPercent = percent,
                exactLevelPercent = exactPercent,
                temperatureCelsius = tempC,
                rawVoltageMv = normalizedVoltageMv,
                effectiveVoltageMv = effectiveVoltageMv,
                currentNowMa = signedMa,
                wattage = watts,
                peakSessionWatts = max(prev.peakSessionWatts, watts),
                isCharging = isCharging,
                isAutoDualCellDetected = autoDualCellDetected,
                effectiveDualCellActive = effectiveDualCell,
                statusLabel = statusLabel,
                pluggedLabel = pluggedLabel,
                estimatedTimeLabel = estimateLong,
                estimatedTimeShort = estimateShort,
                healthLabel = healthLabel,
                technology = tech,
                estimatedCapacityMah = estimatedMah,
                healthEstimatePercent = healthPct,
                healthSource = healthSnapshot.source,
                healthCalibrationSessions = healthSnapshot.calibrationSessionCount,
                activeCalibrationDeltaPct = healthSnapshot.activeCalibrationDeltaPct,
                activeCalibrationDeltaMah = healthSnapshot.activeCalibrationDeltaMah,
                isActivelyCalibratingHealth = healthSnapshot.isActivelyCalibrating,
                hasLiveReading = true,
                sessionSamples = newSamples,
                bracketStats = updatedBrackets,
            )
        }
        appContext?.let { ctx ->
            ioScope.launch {
                com.example.feature.power.widgets.PowerWidgetUpdater.maybeUpdateWidgetsThrottled(ctx)
            }
        }
    }

    private fun computeSmoothDecimalPercent(
        osPercent: Int,
        isCharging: Boolean,
        calibratedAbsMaFloat: Float,
        chargeCounterUah: Int?,
        effectiveFullMah: Float,
        effectiveDualCell: Boolean,
        nowMs: Long,
    ): Float {
        val safeOsPercent = osPercent.coerceIn(0, 100)
        val safeFullMah = effectiveFullMah.safeFinite(5000f).coerceAtLeast(1000f)

        if (safeOsPercent >= 100) {
            lastOsLevelPercent = 100
            smoothExactPercent = if (isCharging) {
                100.00f
            } else {
                // At 100% unplugged, never create an inverted [100f, 99.99f] range
                val dtMs = if (lastIntegrationMs > 0L) (nowMs - lastIntegrationMs).coerceIn(0L, 15_000L) else 0L
                val dtHours = dtMs / 3_600_000f
                val netMa = if (calibratedAbsMaFloat >= 1f) calibratedAbsMaFloat else 0f
                val delta = ((netMa * dtHours / safeFullMah) * 100f).safeFinite(0f)
                val base = if (smoothExactPercent in 99.01f..100.00f) smoothExactPercent else 100.00f
                (base - delta).safeFinite(100f).coerceIn(99.01f, 100.00f)
            }
            lastIntegrationMs = nowMs
            return smoothExactPercent
        }
        if (safeOsPercent <= 0) {
            lastOsLevelPercent = 0
            smoothExactPercent = 0.00f
            lastIntegrationMs = nowMs
            return 0.00f
        }

        if (lastOsLevelPercent == -1 || lastIntegrationMs == 0L || !smoothExactPercent.isFinite()) {
            val initialFrac = estimateFractionalOffsetFromCoulomb(
                osPercent = safeOsPercent,
                chargeCounterUah = chargeCounterUah,
                effectiveFullMah = safeFullMah,
                effectiveDualCell = effectiveDualCell,
            ).safeFinite(0.35f).coerceIn(0f, 0.99f)
            lastOsLevelPercent = safeOsPercent
            smoothExactPercent = (safeOsPercent + initialFrac).coerceIn(0f, 99.99f)
            lastIntegrationMs = nowMs
            return smoothExactPercent
        }

        if (safeOsPercent != lastOsLevelPercent) {
            val steppedUp = safeOsPercent > lastOsLevelPercent
            lastOsLevelPercent = safeOsPercent
            smoothExactPercent = if (steppedUp) {
                (safeOsPercent.toFloat() + 0.01f).coerceAtMost(99.99f)
            } else {
                (safeOsPercent.toFloat() + 0.96f).coerceAtMost(99.99f)
            }
            lastIntegrationMs = nowMs
            return smoothExactPercent
        }

        val dtMs = (nowMs - lastIntegrationMs).coerceIn(0L, 15_000L)
        lastIntegrationMs = nowMs
        if (dtMs <= 0L) return smoothExactPercent.safeFinite(safeOsPercent.toFloat()).coerceIn(0f, 100f)

        val dtHours = dtMs / 3_600_000f
        val netCurrentMa = if (calibratedAbsMaFloat > 20f) calibratedAbsMaFloat else if (isCharging) 350f else 180f
        val deltaPct = ((netCurrentMa * dtHours / safeFullMah) * 100f).safeFinite(0f).coerceIn(0f, 1f)

        val lowerBound = safeOsPercent.toFloat().coerceIn(0f, 99.0f)
        val upperBound = (safeOsPercent + 0.99f).coerceIn(lowerBound, 99.99f)

        smoothExactPercent = if (isCharging) {
            (smoothExactPercent + deltaPct).safeFinite(lowerBound).coerceIn(lowerBound, upperBound)
        } else {
            (smoothExactPercent - deltaPct).safeFinite(lowerBound).coerceIn(lowerBound, upperBound)
        }
        return smoothExactPercent
    }

    private fun estimateFractionalOffsetFromCoulomb(
        osPercent: Int,
        chargeCounterUah: Int?,
        effectiveFullMah: Float,
        effectiveDualCell: Boolean,
    ): Float {
        val safeFull = effectiveFullMah.safeFinite(5000f)
        if (chargeCounterUah == null || safeFull <= 100f) return 0.42f
        val rawMah = chargeCounterUah / 1000f
        val adjustedMah = if (effectiveDualCell && rawMah < safeFull * 0.62f) rawMah * 2f else rawMah
        val rawPct = ((adjustedMah / safeFull) * 100f).safeFinite(osPercent.toFloat())
        val diff = rawPct - osPercent
        return if (diff.isFinite() && diff in 0.0f..0.99f) diff else 0.35f
    }

    /**
     * Computes remaining charge/discharge time using pack Watt-Hours (Wh = mAh/1000 * 3.85V)
     * divided by actual net charging wattage (W), safely guarded against 100% full, 0 mA, and NaN.
     */
    private fun computeTimeEstimate(
        bm: BatteryManager?,
        osPercent: Int,
        exactPercent: Float,
        isCharging: Boolean,
        watts: Float,
        calibratedAbsMaFloat: Float,
        effectiveFullMah: Float,
    ): Pair<String, String> {
        val safePercent = osPercent.coerceIn(0, 100)
        val safeExact = exactPercent.safeFinite(safePercent.toFloat()).coerceIn(0f, 100f)
        val safeWatts = watts.safeFinite(0f).coerceAtLeast(0f)
        val safeMa = calibratedAbsMaFloat.safeFinite(0f).coerceAtLeast(0f)
        val safeFullMah = effectiveFullMah.safeFinite(5000f).coerceAtLeast(1000f)
        val packEnergyWh = (safeFullMah / 1000f) * NOMINAL_CELL_VOLTAGE_V

        if (isCharging) {
            if (safePercent >= 100 || (100f - safeExact) <= 0.01f) {
                return "Fully Charged" to "Full"
            }

            if (safeMa < 1f && safeWatts < 0.05f) {
                val osMillis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { bm?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
                } else {
                    -1L
                }
                if (osMillis <= 60_000L) {
                    return "Trickle / Idle" to "--"
                }
            }

            val totalMinutes = if (safeWatts >= 1.2f) {
                val remainingFraction = ((100f - safeExact).coerceAtLeast(0.5f)) / 100f
                val remainingWh = packEnergyWh * remainingFraction
                val taperFactor = when {
                    safePercent >= 90 -> 1.22f
                    safePercent >= 80 -> 1.12f
                    else -> 1.03f
                }
                val rawMins = ((remainingWh / safeWatts) * 60f * taperFactor).safeFinite(60f)
                rawMins.roundToInt().coerceIn(1, 999)
            } else {
                val osMillis = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    runCatching { bm?.computeChargeTimeRemaining() ?: -1L }.getOrDefault(-1L)
                } else {
                    -1L
                }
                if (osMillis > 60_000L) {
                    (osMillis / 60_000L).toInt().coerceIn(1, 999)
                } else {
                    val netMa = safeMa.coerceAtLeast(200f)
                    val remainingMah = safeFullMah * ((100f - safeExact).coerceAtLeast(0.5f) / 100f)
                    val rawMins = ((remainingMah / netMa) * 60f * 1.05f).safeFinite(60f)
                    rawMins.roundToInt().coerceIn(1, 999)
                }
            }

            val hours = totalMinutes / 60
            val mins = totalMinutes % 60
            val shortStr = when {
                hours > 0 && mins > 0 -> "${hours}h ${mins}m"
                hours > 0 -> "${hours}h"
                else -> "$mins min"
            }
            return "$shortStr Estimate" to shortStr
        } else {
            if (safePercent <= 0) return "Battery Critical" to "--"
            if (safeMa < 1f && safeWatts < 0.05f) return "Standby Idle" to "--"

            val remainingFraction = (safeExact.coerceAtLeast(1f)) / 100f
            val totalMinutes = if (safeWatts >= 0.4f) {
                val remainingWh = packEnergyWh * remainingFraction
                ((remainingWh / safeWatts) * 60f).safeFinite(240f).roundToInt().coerceIn(5, 72 * 60)
            } else {
                val drawMa = safeMa.coerceAtLeast(160f)
                val remainingMah = safeFullMah * remainingFraction
                ((remainingMah / drawMa) * 60f).safeFinite(240f).roundToInt().coerceIn(5, 72 * 60)
            }
            val hours = totalMinutes / 60
            val mins = totalMinutes % 60
            val shortStr = when {
                hours >= 24 -> "${hours}h"
                hours > 0 && mins > 0 -> "${hours}h ${mins}m"
                hours > 0 -> "${hours}h"
                else -> "${mins}m"
            }
            return "$shortStr Remaining" to shortStr
        }
    }

    private const val NOMINAL_CELL_VOLTAGE_V = 3.85f
    private const val SIX_HOURS_MS = 6L * 3_600_000L
    private const val MAX_RETAINED_SAMPLES = 250
}
