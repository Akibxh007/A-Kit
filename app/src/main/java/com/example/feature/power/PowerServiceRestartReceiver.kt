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
        // Intentionally no-op: headless AlarmManager restarts trigger
        // ForegroundServiceDidNotStartInTimeException on Android 14/15/16.
        // Keeping the receiver registered ensures any pending pre-v1.8.6 alarm exits cleanly.
    }

    companion object {
        const val ACTION_RESTART_POWER_SERVICE = "com.example.feature.power.ACTION_RESTART_SERVICE"
    }
}
