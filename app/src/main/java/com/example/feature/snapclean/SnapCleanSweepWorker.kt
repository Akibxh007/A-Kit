package com.example.feature.snapclean

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Reliable offline background WorkManager worker that silently deletes expired screenshots
 * via File.delete() + MediaScannerConnection when All Files Access is granted, handles
 * already-deleted files gracefully without crashing, and schedules the next exact sweep.
 */
class SnapCleanSweepWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = SnapCleanCoordinator.repository(applicationContext)
        val settings = repo.getSettingsOnce()
        val items = repo.getTrackedScreenshotsOnce()
        val now = System.currentTimeMillis()
        val retentionMs = settings.defaultRetentionHours.coerceAtLeast(1) * 3_600_000L

        val hasAllFilesAccess = SnapCleanCoordinator.hasAllFilesAccess()
        val expired = items.filter { item ->
            if (item.status == ScreenshotStatus.NEEDS_USER_CONFIRMATION && hasAllFilesAccess) {
                return@filter true
            }
            if (item.status != ScreenshotStatus.PENDING_DELETE) return@filter false
            val effectiveExpiry = if (item.expiresAtMs > 0L) {
                item.expiresAtMs
            } else if (item.capturedAtMs > 0L) {
                item.capturedAtMs + retentionMs
            } else {
                0L
            }
            effectiveExpiry in 1L..now
        }

        var consentNeededCount = 0
        expired.forEach { item ->
            val outcome = runCatching {
                SnapCleanCoordinator.attemptDeleteScreenshot(applicationContext, item)
            }.getOrElse { DeleteOutcome.Failed(it.message ?: "Sweep error") }

            if (outcome is DeleteOutcome.RequiresUserConsent) {
                consentNeededCount += 1
            }
        }

        repo.recordSweepTimestamp(now)

        if (!hasAllFilesAccess && consentNeededCount > 0) {
            SnapCleanNotifications.showConsentNeededNotification(applicationContext, consentNeededCount)
        }

        // Keep background Auto-Watch resilient without any foreground service:
        // 1. Scan for any unreviewed screenshots captured since last check
        // 2. Re-arm WorkManager ContentUriTrigger + in-process ContentObserver
        if (settings.autoWatchEnabled && com.example.core.BootReceiver.hasMediaPermission(applicationContext)) {
            runCatching {
                SnapCleanCoordinator.processNewlyDetectedScreenshots(
                    context = applicationContext,
                    settings = settings,
                )
            }
            SnapCleanContentUriWorker.ensureScheduled(applicationContext)
            if (!SnapCleanCoordinator.isWatcherRunning.value) {
                SnapCleanWatcherService.start(applicationContext)
            }
        }

        // Schedule next exact expiration sweep if there are upcoming pending screenshots
        val nextExpiryMs = repo.getTrackedScreenshotsOnce()
            .filter { it.status == ScreenshotStatus.PENDING_DELETE && it.expiresAtMs > now }
            .minOfOrNull { it.expiresAtMs }
        if (nextExpiryMs != null) {
            scheduleNextSweepFor(applicationContext, nextExpiryMs)
        }

        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "akit_snapclean_periodic_sweep"
        private const val IMMEDIATE_WORK_NAME = "akit_snapclean_immediate_sweep"
        private const val NEXT_EXPIRY_WORK_NAME = "akit_snapclean_next_expiry_sweep"

        fun ensureScheduled(context: Context) {
            val request = PeriodicWorkRequestBuilder<SnapCleanSweepWorker>(
                repeatInterval = 15,
                repeatIntervalTimeUnit = TimeUnit.MINUTES,
            ).build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun scheduleNextSweepFor(context: Context, expiresAtMs: Long) {
            val delayMs = (expiresAtMs - System.currentTimeMillis()).coerceAtLeast(15_000L)
            val request = OneTimeWorkRequestBuilder<SnapCleanSweepWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                NEXT_EXPIRY_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun runImmediateSweep(context: Context) {
            val request = OneTimeWorkRequestBuilder<SnapCleanSweepWorker>().build()
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                IMMEDIATE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        suspend fun reschedulePendingSweeps(context: Context) {
            val app = context.applicationContext
            ensureScheduled(app)
            val now = System.currentTimeMillis()
            val nextExpiryMs = runCatching {
                SnapCleanCoordinator.repository(app).getTrackedScreenshotsOnce()
                    .filter { it.status == ScreenshotStatus.PENDING_DELETE && it.expiresAtMs > 0L }
                    .minOfOrNull { it.expiresAtMs }
            }.getOrNull()
            if (nextExpiryMs != null) {
                scheduleNextSweepFor(app, maxOf(nextExpiryMs, now + 15_000L))
            }
        }
    }
}
