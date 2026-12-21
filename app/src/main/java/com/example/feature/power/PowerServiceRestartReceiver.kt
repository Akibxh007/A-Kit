package com.example.feature.power

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.core.AKitCoroutineGuards
import com.example.data.ThemePreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Revives [PowerMonitorService] if the OS removes the app task from Recents while
 * Floating HUD, Battery Protection Guards, or Auto-Launch Charging AOD are enabled.
 */
class PowerServiceRestartReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RESTART_POWER_SERVICE) return
        val pendingResult = goAsync()
        AKitCoroutineGuards.safeScope(Dispatchers.IO, "PowerRestartReceiver").launch {
            try {
                val app = context.applicationContext
                val powerSettings = PowerPreferencesStore(app).settingsFlow.first()
                val appPrefs = ThemePreferencesRepository(app).preferencesFlow.first()
                if ((powerSettings.requiresBackgroundService || appPrefs.autoLaunchAodOnPlugIn) &&
                    PowerMonitorService.isBackgroundStartAllowed(app)
                ) {
                    PowerMonitorService.syncServiceState(
                        context = app,
                        settings = powerSettings,
                        autoLaunchAodOnPlugIn = appPrefs.autoLaunchAodOnPlugIn,
                    )
                }
            } catch (_: Throwable) {
                // Swallow OEM / Android 12+ background FGS restart restrictions cleanly
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        const val ACTION_RESTART_POWER_SERVICE = "com.example.feature.power.ACTION_RESTART_SERVICE"
    }
}
