package com.example.feature.drop.p2p

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity

/**
 * Dedicated Android 14/15/16 compliant Foreground Service (`foregroundServiceType="dataSync"`)
 * that keeps high-speed Fast P2P transfers alive while the screen is locked or app is switched.
 *
 * Strictly:
 * - Started ONLY when the user explicitly initiates Send or Receive in the foreground.
 * - NEVER started from BootReceiver or background workers.
 * - Calls [ServiceCompat.startForeground] unconditionally at the very top of both [onCreate]
 *   and [onStartCommand] with `FOREGROUND_SERVICE_TYPE_DATA_SYNC`.
 * - Returns `START_NOT_STICKY` and releases `WifiLock` cleanly on stop/destroy.
 */
class P2pTransferService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        promoteToForeground(
            title = "A-Kit Fast P2P Ready",
            text = "High-speed offline transfer session active",
            progressPercent = -1,
        )
        P2pNetworkManager.acquireWifiLock(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannel()
        promoteToForeground(
            title = intent?.getStringExtra(EXTRA_TITLE) ?: "A-Kit Fast P2P Active",
            text = intent?.getStringExtra(EXTRA_TEXT) ?: "Transferring over local Wi-Fi…",
            progressPercent = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1,
        )
        when (intent?.action) {
            ACTION_STOP -> {
                P2pNetworkManager.releaseWifiLock()
                runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
            ACTION_CANCEL_SESSION -> {
                P2pSessionManager.disconnect(this, stopService = false)
                P2pNetworkManager.releaseWifiLock()
                runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
            ACTION_UPDATE -> Unit
            else -> Unit
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        P2pNetworkManager.releaseWifiLock()
        super.onDestroy()
    }

    private fun promoteToForeground(title: String, text: String, progressPercent: Int) {
        val notification = buildNotification(title, text, progressPercent)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    TRANSFER_NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(TRANSFER_NOTIF_ID, notification)
            }
        }.onFailure {
            runCatching { stopSelf() }
        }
    }

    private fun ensureChannel() {
        ensureChannel(this)
    }

    private fun buildNotification(title: String, text: String, progressPercent: Int): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            901,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelPending = PendingIntent.getService(
            this,
            902,
            Intent(this, P2pTransferService::class.java).apply { action = ACTION_CANCEL_SESSION },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Disconnect", cancelPending)

        if (progressPercent in 0..100) {
            builder.setProgress(100, progressPercent, false)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "akit_fast_p2p_channel"
        private const val TRANSFER_NOTIF_ID = 6401

        private const val ACTION_START = "com.example.feature.drop.p2p.START"
        private const val ACTION_UPDATE = "com.example.feature.drop.p2p.UPDATE"
        private const val ACTION_STOP = "com.example.feature.drop.p2p.STOP"
        private const val ACTION_CANCEL_SESSION = "com.example.feature.drop.p2p.CANCEL"

        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PROGRESS = "progress"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Fast P2P File Transfers",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps high-speed offline P2P transfers alive while the screen is off."
                setShowBadge(false)
            }
            runCatching { nm.createNotificationChannel(channel) }
        }

        fun start(context: Context, title: String = "A-Kit Fast P2P Active", text: String = "Preparing direct Wi-Fi session…") {
            val app = context.applicationContext
            val intent = Intent(app, P2pTransferService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_TEXT, text)
                putExtra(EXTRA_PROGRESS, -1)
            }
            runCatching { app.startForegroundService(intent) }
        }

        fun updateProgress(context: Context, title: String, text: String, progressPercent: Int) {
            val app = context.applicationContext
            val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openPending = PendingIntent.getActivity(
                app,
                901,
                Intent(app, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val cancelPending = PendingIntent.getService(
                app,
                902,
                Intent(app, P2pTransferService::class.java).apply { action = ACTION_CANCEL_SESSION },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val notification = NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(openPending)
                .addAction(0, "Disconnect", cancelPending)
                .apply {
                    if (progressPercent in 0..100) setProgress(100, progressPercent, false)
                }
                .build()
            runCatching { nm.notify(TRANSFER_NOTIF_ID, notification) }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, P2pTransferService::class.java)) }
        }
    }
}
