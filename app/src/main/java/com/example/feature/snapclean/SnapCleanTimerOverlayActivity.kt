package com.example.feature.snapclean

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.AppPreferences
import com.example.data.ThemePreferencesRepository
import com.example.ui.theme.AKitTheme
import kotlinx.coroutines.launch

/**
 * Zero-permission floating overlay activity launched from SnapClean notification's
 * "Custom Time" action. Renders only the Custom Auto-Delete Timer bottom sheet over
 * whatever app or home screen the user is currently viewing, without opening MainActivity
 * or requesting SYSTEM_ALERT_WINDOW.
 */
class SnapCleanTimerOverlayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        val screenshotId = intent.getStringExtra(SnapCleanNotifications.EXTRA_SCREENSHOT_ID).orEmpty()
        val screenshotName = intent.getStringExtra(SnapCleanNotifications.EXTRA_SCREENSHOT_NAME)
            ?: getString(R.string.snapclean_timer_captured_fallback)
        val notificationId = intent.getIntExtra(SnapCleanNotifications.EXTRA_NOTIFICATION_ID, -1)

        if (screenshotId.isBlank()) {
            finishWithoutFlash()
            return
        }

        val themeRepo = ThemePreferencesRepository(applicationContext)

        setContent {
            val appPrefs by themeRepo.preferencesFlow.collectAsStateWithLifecycle(
                initialValue = AppPreferences(),
            )
            AKitTheme(
                themeMode = appPrefs.themeMode,
                dynamicColor = appPrefs.dynamicColor,
                accentSwatch = appPrefs.accentSwatch,
                customAccentArgb = appPrefs.customAccentArgb,
            ) {
                CustomRetentionTimeSheet(
                    screenshotName = screenshotName,
                    onConfirmDurationMs = { durationMs, _ ->
                        lifecycleScope.launch {
                            runCatching {
                                val repo = SnapCleanCoordinator.repository(applicationContext)
                                repo.scheduleForDurationMs(screenshotId, durationMs)
                                SnapCleanSweepWorker.ensureScheduled(applicationContext)
                                SnapCleanSweepWorker.scheduleNextSweepFor(
                                    applicationContext,
                                    System.currentTimeMillis() + durationMs.coerceAtLeast(60_000L),
                                )
                            }
                            cancelNotification(notificationId)
                            finishWithoutFlash()
                        }
                    },
                    onKeepForever = {
                        lifecycleScope.launch {
                            runCatching {
                                SnapCleanCoordinator.repository(applicationContext)
                                    .markKeptForever(screenshotId)
                            }
                            cancelNotification(notificationId)
                            finishWithoutFlash()
                        }
                    },
                    onDismiss = { finishWithoutFlash() },
                )
            }
        }
    }

    override fun finish() {
        super.finish()
        suppressTransitionAnimation()
    }

    private fun finishWithoutFlash() {
        finish()
        suppressTransitionAnimation()
    }

    private fun suppressTransitionAnimation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    private fun cancelNotification(notificationId: Int) {
        if (notificationId > 0) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.cancel(notificationId)
        }
    }
}
