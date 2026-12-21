package com.example.core

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.ThemePreferencesRepository
import com.example.feature.power.PowerMonitorService
import com.example.feature.power.PowerPreferencesStore
import com.example.feature.power.PowerTelemetryEngine
import com.example.feature.snapclean.SnapCleanCoordinator
import com.example.feature.snapclean.SnapCleanSweepWorker
import com.example.feature.snapclean.SnapCleanWatcherService
import com.example.feature.update.UpdateCheckWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restores A-Kit's persistent offline foreground monitoring services and periodic WorkManager
 * jobs immediately upon device boot or app update without requiring the user to open the app.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in SUPPORTED_ACTIONS) return

        val pendingResult = goAsync()
        AKitCoroutineGuards.safeScope(Dispatchers.IO, "BootReceiver").launch {
            try {
                restoreBackgroundAutomation(context.applicationContext)
            } catch (_: Throwable) {
                // Swallow errors during early boot (e.g., locked credential-encrypted storage)
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    companion object {
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )

        suspend fun restoreBackgroundAutomation(appContext: Context) {
            // 1. Always keep periodic background WorkManager tasks registered
            SnapCleanSweepWorker.ensureScheduled(appContext)
            ServiceWatchdogWorker.ensureScheduled(appContext)
            UpdateCheckWorker.ensureScheduled(appContext)

            // 2. Restore PowerMonitorService if HUD, Protection Guards, or Auto-Launch Charging AOD are enabled
            val powerSettings = runCatching {
                PowerPreferencesStore(appContext).settingsFlow.first()
            }.getOrNull()
            val appPrefs = runCatching {
                ThemePreferencesRepository(appContext).preferencesFlow.first()
            }.getOrNull()

            if (appPrefs != null) {
                PowerTelemetryEngine.updateDesignPreferences(appPrefs)
                PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(
                    enabled = appPrefs.autoLaunchAodOnPlugIn,
                    syncService = false,
                )
            }

            if (powerSettings != null && (powerSettings.requiresBackgroundService || appPrefs?.autoLaunchAodOnPlugIn == true)) {
                runCatching {
                    PowerMonitorService.syncServiceState(
                        context = appContext,
                        settings = powerSettings,
                        autoLaunchAodOnPlugIn = appPrefs?.autoLaunchAodOnPlugIn == true,
                    )
                }
            }

            // 3. Restore SnapCleanWatcherService if Auto-Watch is enabled and media permission is granted
            val snapSettings = runCatching {
                SnapCleanCoordinator.repository(appContext).getSettingsOnce()
            }.getOrNull()
            if (snapSettings?.autoWatchEnabled == true && hasMediaPermission(appContext)) {
                SnapCleanWatcherService.start(appContext)
            }
        }

        fun hasMediaPermission(context: Context): Boolean {
            val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_IMAGES
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }
            return ContextCompat.checkSelfPermission(
                context,
                permission,
            ) == PackageManager.PERMISSION_GRANTED
        }
    }
}
