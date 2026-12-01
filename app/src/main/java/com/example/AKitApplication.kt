package com.example

import android.app.Application
import android.util.Log
import com.example.core.ServiceWatchdogWorker
import com.example.feature.snapclean.SnapCleanSweepWorker
import com.example.feature.update.UpdateCheckWorker

/**
 * Custom Application entry point with hardened startup initialization guards.
 * Ensures cold-start execution never crashes on OEM restrictions, storage errors,
 * or background WorkManager scheduling edge cases across Android 10–15+.
 */
class AKitApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        // All non-critical startup work is defensively guarded so cold start can never fail
        runCatching {
            SnapCleanSweepWorker.ensureScheduled(applicationContext)
        }.onFailure { err ->
            Log.w(TAG, "SnapCleanSweepWorker init skipped: ${err.message}")
        }

        runCatching {
            ServiceWatchdogWorker.ensureScheduled(applicationContext)
        }.onFailure { err ->
            Log.w(TAG, "ServiceWatchdogWorker init skipped: ${err.message}")
        }

        runCatching {
            UpdateCheckWorker.ensureScheduled(applicationContext)
        }.onFailure { err ->
            Log.w(TAG, "UpdateCheckWorker init skipped: ${err.message}")
        }
    }

    companion object {
        private const val TAG = "AKitApplication"
    }
}
