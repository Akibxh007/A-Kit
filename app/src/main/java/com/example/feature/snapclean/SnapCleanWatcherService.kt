package com.example.feature.snapclean

import android.app.Service
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import com.example.core.AKitCoroutineGuards
import com.example.core.BootReceiver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * FGS-free, crash-proof screenshot watcher coordinator.
 *
 * Replaces the legacy `startForegroundService()` watcher with a resilient two-layer architecture:
 * 1. Live in-process `ContentObserver` (`notifyForDescendants = true`, ~1.2s debounce + `IS_PENDING = 0` re-query)
 *    for instant capture alerts whenever A-Kit's process is alive.
 * 2. Background `WorkManager` `ContentUriTrigger` ([SnapCleanContentUriWorker]) + 15-minute periodic fallback
 *    sweep ([SnapCleanSweepWorker]) so screenshots are still caught after HyperOS / Android kills the process.
 *
 * The legacy [SnapCleanWatcherService] class is retained only as a harmless non-FGS stub in case any
 * external launcher/OEM shortcut holds a reference to its component name.
 */
class SnapCleanWatcherService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Never call startForeground() here — immediately register FGS-free observer + WorkManager and stop.
        val app = applicationContext
        if (intent?.action == ACTION_STOP) {
            stop(app)
        } else {
            start(app)
        }
        stopSelf(startId)
        return START_NOT_STICKY
    }

    companion object {
        private const val ACTION_STOP = "com.example.feature.snapclean.WATCHER_STOP"

        private val observerScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "SnapCleanObserver")
        private val observerLock = Any()

        @Volatile
        private var registeredObserver: ContentObserver? = null

        @Volatile
        private var registeredAppContext: Context? = null

        @Volatile
        private var debounceJob: Job? = null

        fun start(context: Context) {
            val app = context.applicationContext
            if (!BootReceiver.hasMediaPermission(app)) {
                SnapCleanCoordinator.setWatcherRunning(false)
                return
            }

            // Ensure SnapClean notification channels exist before any capture fires
            SnapCleanNotifications.ensureChannels(app)

            // 1. Always arm resilient background WorkManager ContentUriTrigger + 15-min periodic sweep
            SnapCleanContentUriWorker.ensureScheduled(app)
            SnapCleanSweepWorker.ensureScheduled(app)

            // 2. Register live in-process ContentObserver for instant detection while process is alive
            val observerActive = synchronized(observerLock) {
                if (registeredObserver != null) {
                    true
                } else {
                    val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean, uri: Uri?) {
                            super.onChange(selfChange, uri)
                            scheduleDebouncedCheck(app)
                        }
                    }
                    val ok = runCatching {
                        app.contentResolver.registerContentObserver(
                            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            true,
                            observer,
                        )
                        true
                    }.getOrDefault(false)

                    if (ok) {
                        registeredObserver = observer
                        registeredAppContext = app
                    }
                    ok
                }
            }

            SnapCleanCoordinator.setWatcherRunning(observerActive)
        }

        /**
         * Forces a clean unregister + re-register cycle (used after JSON backup restore or manual restart).
         */
        fun restart(context: Context) {
            val app = context.applicationContext
            synchronized(observerLock) {
                val obs = registeredObserver
                val ctx = registeredAppContext ?: app
                if (obs != null) {
                    runCatching { ctx.contentResolver.unregisterContentObserver(obs) }
                }
                registeredObserver = null
                registeredAppContext = null
            }
            start(app)
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            debounceJob?.cancel()
            debounceJob = null

            synchronized(observerLock) {
                val obs = registeredObserver
                val ctx = registeredAppContext ?: app
                if (obs != null) {
                    runCatching { ctx.contentResolver.unregisterContentObserver(obs) }
                }
                registeredObserver = null
                registeredAppContext = null
            }

            SnapCleanContentUriWorker.cancel(app)
            SnapCleanCoordinator.setWatcherRunning(false)
        }

        private fun scheduleDebouncedCheck(app: Context) {
            debounceJob?.cancel()
            debounceJob = observerScope.launch {
                // 750ms debounce catches rapid captures and lets SystemUI transition IS_PENDING 1 -> 0
                delay(750L)
                var found = runCatching {
                    SnapCleanCoordinator.processNewlyDetectedScreenshots(context = app)
                }.getOrDefault(0)

                // Retry once at +1s if nothing finalized yet (common on tablets / HyperOS / OneUI)
                if (found == 0) {
                    delay(1_000L)
                    found = runCatching {
                        SnapCleanCoordinator.processNewlyDetectedScreenshots(context = app)
                    }.getOrDefault(0)
                }

                // Final pass if a recent screenshot row is still flagged IS_PENDING = 1
                if (found == 0 && runCatching { SnapCleanCoordinator.hasPendingScreenshotCandidate(app) }.getOrDefault(false)) {
                    delay(1_800L)
                    runCatching {
                        SnapCleanCoordinator.processNewlyDetectedScreenshots(context = app)
                    }
                }
            }
        }
    }
}
