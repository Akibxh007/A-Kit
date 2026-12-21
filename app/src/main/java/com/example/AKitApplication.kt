package com.example

import android.app.Application
import android.util.Log
import com.example.core.AKitCoroutineGuards
import com.example.core.CrashLoopBreaker
import com.example.core.SafePrefs
import com.example.core.ServiceWatchdogWorker
import com.example.feature.snapclean.SnapCleanSweepWorker
import com.example.feature.update.UpdateCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Custom Application entry point with zero-stall main-thread startup, synchronous
 * `startup_attempt_count` crash-loop auto-recovery, and off-main-thread migration/worker init.
 */
class AKitApplication : Application() {

    private val appInitScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, TAG)

    override fun onCreate() {
        super.onCreate()

        // 0. Install uncaught crash logger (filesDir/last_crash.txt) only.
        //    Do NOT increment startup_attempt_count here — headless background wakeups (widgets,
        //    receivers, workers) never launch MainActivity and caused false-positive Auto-Recovery wipes.
        runCatching {
            CrashLoopBreaker.install(this)
        }.onFailure { err ->
            Log.w(TAG, "CrashLoopBreaker init warning: ${err.message}")
        }

        // 1. Move ALL bulk SharedPreferences migration, >150 KB file hygiene, and WorkManager
        //    SQLite scheduling completely off the UI thread.
        val appCtx = applicationContext
        appInitScope.launch {
            runCatching {
                CrashLoopBreaker.purgeOversizedHistoryFilesIfNeeded(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "History hygiene warning: ${err.message}")
            }

            runCatching {
                SafePrefs.runSchemaMigrationIfNeeded(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "Schema migration guard warning: ${err.message}")
            }

            runCatching {
                SnapCleanSweepWorker.ensureScheduled(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "SnapCleanSweepWorker init skipped: ${err.message}")
            }

            runCatching {
                ServiceWatchdogWorker.ensureScheduled(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "ServiceWatchdogWorker init skipped: ${err.message}")
            }

            runCatching {
                UpdateCheckWorker.ensureScheduled(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "UpdateCheckWorker init skipped: ${err.message}")
            }
        }
    }

    companion object {
        private const val TAG = "AKitApplication"
    }
}
