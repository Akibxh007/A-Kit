package com.example.feature.power

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles the prominent "Stop Alarm" action button and swipe-dismiss intent on
 * Smart Battery Protection alarm notifications.
 */
class BatteryAlarmStopReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        val ctx = context?.applicationContext ?: return
        if (intent?.action != ACTION_STOP_ALARM) return

        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        BatteryAlarmEngine.stopAlarm(ctx, cancelNotification = true)
        if (notificationId > 0) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(notificationId) }
        }
        PowerTelemetryEngine.setActiveAlert(null)
    }

    companion object {
        const val ACTION_STOP_ALARM = "com.example.feature.power.ACTION_STOP_ALARM"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
