package com.example.feature.power

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ThemePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class PowerViewModel(application: Application) : AndroidViewModel(application) {

    val uiState: StateFlow<PowerTelemetryState> = PowerTelemetryEngine.state
    val isAlarmPlaying: StateFlow<Boolean> = BatteryAlarmEngine.isPlaying
    val isAlarmTestMode: StateFlow<Boolean> = BatteryAlarmEngine.isTestMode

    init {
        // Defer BatteryManager IPC, DataStore reads, and Foreground Service sync off the main thread
        // so the very first Compose frame renders instantaneously with zero cold-start stall.
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { PowerTelemetryEngine.ensureInitialized(getApplication()) }
            runCatching {
                val persistedPrefs = ThemePreferencesRepository(getApplication()).preferencesFlow.first()
                PowerTelemetryEngine.updateDesignPreferences(persistedPrefs)
                PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(
                    enabled = persistedPrefs.autoLaunchAodOnPlugIn,
                    syncService = false,
                )
            }

            runCatching {
                kotlinx.coroutines.flow.combine(
                    PowerTelemetryEngine.state.map { it.settings }.distinctUntilChanged(),
                    PowerTelemetryEngine.autoLaunchAodEnabledFlow,
                    PowerTelemetryEngine.settingsHydrated,
                ) { settings, autoAod, hydrated -> Triple(settings, autoAod, hydrated) }
                    .distinctUntilChanged { old, new ->
                        old.third == new.third &&
                            (old.first.requiresBackgroundService || old.second) ==
                            (new.first.requiresBackgroundService || new.second)
                    }
                    .collect { (settings, autoAod, hydrated) ->
                        if (!hydrated) return@collect
                        runCatching {
                            PowerMonitorService.syncServiceState(
                                context = getApplication(),
                                settings = settings,
                                autoLaunchAodOnPlugIn = autoAod,
                            )
                        }
                    }
            }
        }
    }

    fun refreshPermissions() {
        PowerTelemetryEngine.refreshPermissions()
        if (PowerTelemetryEngine.settingsHydrated.value) {
            val settings = PowerTelemetryEngine.state.value.settings
            val autoAod = PowerTelemetryEngine.isAutoLaunchAodEnabled
            if (settings.requiresBackgroundService || autoAod) {
                PowerMonitorService.syncServiceState(
                    context = getApplication(),
                    settings = settings,
                    autoLaunchAodOnPlugIn = autoAod,
                )
            }
        }
    }

    fun setPowerScreenVisible(visible: Boolean) {
        PowerTelemetryEngine.setPowerScreenVisible(visible)
    }

    fun toggleTempUnit() {
        PowerTelemetryEngine.updateSettings {
            val next = if (it.tempUnit == TempUnit.CELSIUS) TempUnit.FAHRENHEIT else TempUnit.CELSIUS
            it.copy(tempUnit = next)
        }
    }

    fun setTempUnit(unit: TempUnit) {
        PowerTelemetryEngine.updateSettings { it.copy(tempUnit = unit) }
    }

    fun setDualCellMode(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings {
            it.copy(dualCellMode = enabled, dualCellUserOverridden = true)
        }
    }

    fun setDesignCapacityMah(capacityMah: Int) {
        PowerTelemetryEngine.updateSettings {
            it.copy(designCapacityMah = capacityMah.coerceIn(1500, 15000))
        }
    }

    fun resetAutoDesignCapacity() {
        val detected = PowerPreferencesStore.detectHardwareDesignCapacity(getApplication())
        setDesignCapacityMah(detected)
    }

    fun setHudEnabled(enabled: Boolean) {
        val app = getApplication<Application>()
        if (enabled && !Settings.canDrawOverlays(app)) {
            PowerTelemetryEngine.refreshPermissions()
            return
        }
        PowerTelemetryEngine.updateSettings { it.copy(hudEnabled = enabled) }
    }

    fun setHudOpacity(opacity: Float) {
        PowerTelemetryEngine.updateSettings { it.copy(hudOpacity = opacity.coerceIn(0.4f, 1.0f)) }
    }

    fun setHudAccent(accent: PowerAccentPreset) {
        PowerTelemetryEngine.updateSettings { it.copy(hudAccent = accent) }
    }

    fun setAodStyle(style: AodVisualStyle) {
        PowerTelemetryEngine.updateSettings { it.copy(aodStyle = style) }
    }

    fun setAodAccent(accent: PowerAccentPreset) {
        PowerTelemetryEngine.updateSettings { it.copy(aodAccent = accent) }
    }

    fun setHighChargeAlarm(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings { it.copy(highChargeAlarmEnabled = enabled) }
    }

    fun setHighChargeThreshold(percent: Int) {
        PowerTelemetryEngine.updateSettings { it.copy(highChargeThreshold = percent.coerceIn(60, 100)) }
    }

    fun setLowBatteryAlarm(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings { it.copy(lowBatteryAlarmEnabled = enabled) }
    }

    fun setLowBatteryThreshold(percent: Int) {
        PowerTelemetryEngine.updateSettings { it.copy(lowBatteryThreshold = percent.coerceIn(5, 45)) }
    }

    fun setOverheatAlarm(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings { it.copy(overheatAlarmEnabled = enabled) }
    }

    fun setOverheatThreshold(celsius: Int) {
        PowerTelemetryEngine.updateSettings { it.copy(overheatThresholdC = celsius.coerceIn(35, 52)) }
    }

    fun setAlarmSoundEnabled(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings { it.copy(alarmSoundEnabled = enabled) }
    }

    fun setChargingSummaryNotificationEnabled(enabled: Boolean) {
        PowerTelemetryEngine.updateSettings { it.copy(chargingSummaryNotificationEnabled = enabled) }
    }

    fun saveSessionSnapshot() {
        PowerTelemetryEngine.saveCurrentSessionSnapshot()
    }

    fun clearLocalAnalytics() {
        PowerTelemetryEngine.clearLocalAnalytics()
    }

    fun dismissActiveAlert() {
        BatteryAlarmEngine.stopAlarm(getApplication(), cancelNotification = true)
        PowerTelemetryEngine.setActiveAlert(null)
    }

    fun testAlarmSoundAndVibration() {
        val app = getApplication<Application>()
        if (BatteryAlarmEngine.isPlaying.value) {
            BatteryAlarmEngine.stopAlarm(app, cancelNotification = true)
        } else {
            val playSound = PowerTelemetryEngine.state.value.settings.alarmSoundEnabled
            BatteryAlarmEngine.startTestAlert(
                context = app,
                playSound = playSound,
                durationMs = BatteryAlarmEngine.DEFAULT_TEST_DURATION_MS,
            )
        }
    }

    fun buildOverlayPermissionIntent(): Intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${getApplication<Application>().packageName}"),
    )

    fun buildChargingAodIntent(): Intent = Intent(
        getApplication(),
        ChargingAodActivity::class.java,
    )
}
