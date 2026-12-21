package com.example.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.ThemePreferencesRepository
import com.example.feature.power.PowerMonitorService
import com.example.feature.power.PowerPreferencesStore
import com.example.feature.power.PowerTelemetryEngine
import com.example.feature.snapclean.SnapCleanCoordinator
import com.example.feature.snapclean.SnapCleanWatcherService
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Periodic offline watchdog worker that verifies A-Kit's enabled foreground monitoring services
 * (PowerMonitorService & SnapCleanWatcherService) are still alive and restarts them if an
 * aggressive OEM task killer (e.g., Xiaomi HyperOS / MIUI) terminated them overnight.
 */
class ServiceWatchdogWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        runCatching {
            val powerSettings = PowerPreferencesStore(app).settingsFlow.first()
            val appPrefs = ThemePreferencesRepository(app).preferencesFlow.first()
            val needsPowerService = powerSettings.requiresBackgroundService || appPrefs.autoLaunchAodOnPlugIn

            if (needsPowerService &&
                !PowerTelemetryEngine.isServiceCurrentlyRunning &&
                PowerMonitorService.isBackgroundStartAllowed(app)
            ) {
                PowerTelemetryEngine.updateDesignPreferences(appPrefs)
                PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(
                    enabled = appPrefs.autoLaunchAodOnPlugIn,
                    syncService = false,
                )
                PowerMonitorService.syncServiceState(
                    context = app,
                    settings = powerSettings,
                    autoLaunchAodOnPlugIn = appPrefs.autoLaunchAodOnPlugIn,
                )
            }
        }

        runCatching {
            val snapSettings = SnapCleanCoordinator.repository(app).getSettingsOnce()
            if (snapSettings.autoWatchEnabled &&
                !SnapCleanCoordinator.isWatcherRunning.value &&
                BootReceiver.hasMediaPermission(app)
            ) {
                SnapCleanWatcherService.start(app)
            }
        }

        return Result.success()
    }

    companion object {
        private const val WATCHDOG_WORK_NAME = "akit_service_watchdog_periodic"

        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<ServiceWatchdogWorker>(
                repeatInterval = 3,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            ).build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WATCHDOG_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
