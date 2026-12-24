package com.example.feature.snapclean

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.core.BootReceiver
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/**
 * WorkManager ContentUriTrigger worker providing resilient offline screenshot detection even
 * when Android / HyperOS terminates A-Kit's process. Uses zero foreground services and re-arms
 * itself cleanly whenever Auto-Watch remains enabled.
 */
class SnapCleanContentUriWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext
        val repo = SnapCleanCoordinator.repository(app)
        val settings = repo.getSettingsOnce()

        if (!settings.autoWatchEnabled) {
            return Result.success()
        }

        try {
            if (BootReceiver.hasMediaPermission(app)) {
                // Short settle wait so Android SystemUI transitions IS_PENDING 1 -> 0 before scan
                delay(800L)
                var found = SnapCleanCoordinator.processNewlyDetectedScreenshots(
                    context = app,
                    settings = settings,
                )
                // Retry once for slower tablet / OEM MediaStore flushes
                if (found == 0) {
                    delay(1_000L)
                    found = SnapCleanCoordinator.processNewlyDetectedScreenshots(
                        context = app,
                        settings = settings,
                    )
                }
                if (found == 0 && SnapCleanCoordinator.hasPendingScreenshotCandidate(app)) {
                    delay(1_800L)
                    SnapCleanCoordinator.processNewlyDetectedScreenshots(
                        context = app,
                        settings = settings,
                    )
                }
            }
        } catch (_: Throwable) {
            // Never crash background worker on OEM MediaStore quirks
        } finally {
            // Always re-arm ContentUri trigger so the next screenshot wakes us up reliably
            val latest = runCatching { repo.getSettingsOnce() }.getOrNull()
            if (latest?.autoWatchEnabled == true && BootReceiver.hasMediaPermission(app)) {
                ensureScheduled(app)
            }
        }

        return Result.success()
    }

    companion object {
        private const val TRIGGER_WORK_NAME = "akit_snapclean_content_uri_trigger"

        fun ensureScheduled(context: Context) {
            val app = context.applicationContext
            if (!BootReceiver.hasMediaPermission(app)) return

            val constraints = Constraints.Builder()
                .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(1_200L, TimeUnit.MILLISECONDS)
                .setTriggerContentMaxDelay(10_000L, TimeUnit.MILLISECONDS)
                .build()

            val request = OneTimeWorkRequestBuilder<SnapCleanContentUriWorker>()
                .setConstraints(constraints)
                .build()

            runCatching {
                WorkManager.getInstance(app).enqueueUniqueWork(
                    TRIGGER_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context.applicationContext).cancelUniqueWork(TRIGGER_WORK_NAME)
            }
        }
    }
}
