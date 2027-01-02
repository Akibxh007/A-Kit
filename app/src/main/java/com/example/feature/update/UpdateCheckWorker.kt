package com.example.feature.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.MainActivity
import com.example.core.safeGetString
import java.util.concurrent.TimeUnit

/**
 * Lightweight periodic background WorkManager task that checks GitHub Releases every 12 hours
 * when online and posts a clean, minimal system notification once per newly released tag.
 */
class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val result = runCatching {
            AppUpdateManager.checkLatestRelease(BuildConfig.VERSION_NAME)
        }.getOrNull() ?: return Result.success()

        if (result is AppUpdateManager.CheckResult.UpdateAvailable) {
            val release = result.release
            val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val lastNotifiedTag = prefs.safeGetString(KEY_LAST_NOTIFIED_TAG, null)

            if (release.tagName != lastNotifiedTag) {
                val posted = postMinimalUpdateNotification(applicationContext, release.tagName)
                if (posted) {
                    prefs.edit().putString(KEY_LAST_NOTIFIED_TAG, release.tagName).apply()
                }
            }
        }

        return Result.success()
    }

    companion object {
        private const val UPDATE_CHECK_WORK_NAME = "akit_github_update_check"
        private const val CHANNEL_UPDATE_ID = "akit_update_available_channel"
        private const val UPDATE_NOTIFICATION_ID = 4901
        internal const val PREFS_NAME = "akit_update_prefs"
        internal const val KEY_LAST_NOTIFIED_TAG = "last_notified_update_tag"

        fun ensureScheduled(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(
                repeatInterval = 12,
                repeatIntervalTimeUnit = TimeUnit.HOURS,
            )
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                UPDATE_CHECK_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_UPDATE_ID,
                "App Updates",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Notifies once when a new A-Kit GitHub release is available."
                setShowBadge(true)
            }
            runCatching { nm.createNotificationChannel(channel) }
        }

        private fun postMinimalUpdateNotification(context: Context, versionTag: String): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return false

            ensureChannel(context)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(MainActivity.EXTRA_OPEN_UPDATE_DIALOG, true)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                UPDATE_NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_UPDATE_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Update available")
                .setContentText(versionTag)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            return runCatching {
                nm.notify(UPDATE_NOTIFICATION_ID, notification)
                true
            }.getOrDefault(false)
        }
    }
}
