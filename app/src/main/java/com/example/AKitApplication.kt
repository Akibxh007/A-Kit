package com.example

import android.app.Application
import android.util.Log
import com.example.core.CrashLoopBreaker
import com.example.core.SafePrefs
import com.example.core.ServiceWatchdogWorker
import com.example.feature.snapclean.SnapCleanSweepWorker
import com.example.feature.update.UpdateCheckWorker

/**
 * Custom Application entry point with hardened startup initialization, crash-loop self-healing,
 * and update-migration guards. Ensures cold-start execution, long background runtimes, and
 * version upgrades never crash on corrupted runtime logs or schema changes across Android 10–15+.
 */
class AKitApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 0. Install atomic uncaught crash recorder and self-heal repeated startup crashes
        runCatching {
            CrashLoopBreaker.install(this)
            CrashLoopBreaker.healIfCrashLoopDetected(applicationContext)
        }.onFailure { err ->
            Log.w(TAG, "CrashLoopBreaker init warning: ${err.message}")
        }

        // 1. Run crash-proof preference schema migration before any repository or UI reads prefs
        runCatching {
            SafePrefs.runSchemaMigrationIfNeeded(applicationContext)
        }.onFailure { err ->
            Log.w(TAG, "Schema migration guard warning: ${err.message}")
        }

        // 2. All non-critical startup work is defensively guarded so cold start can never fail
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
