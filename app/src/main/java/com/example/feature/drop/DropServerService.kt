package com.example.feature.drop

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
import com.example.core.AKitCoroutineGuards
import com.example.feature.drop.http.DropHttpServerCore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.ServerSocket

/**
 * Lightweight Android ForegroundService hosting the embedded Java HTTP/1.1 engine
 * ([DropHttpServerCore]) for Universal Drop offline file & snippet sharing.
 */
class DropServerService : Service() {

    private val serviceScope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "DropServerService")
    private var serverSocket: ServerSocket? = null
    private var boundPort: Int = DEFAULT_PORT

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        startForegroundSafely(buildNotification(null, DEFAULT_PORT, 0))
        startEmbeddedHttpServer()

        serviceScope.launch {
            DropHubCoordinator.activePeerCount.collect { peers ->
                if (DropHubCoordinator.isServerRunning.value) {
                    val ip = LocalNetworkUtils.detectLocalIpv4Address(
                        preferHotspotInterface = DropOfflineWifiManager.isHotspotActive,
                    )
                    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.notify(NOTIFICATION_ID, buildNotification(ip, boundPort, peers))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        DropHubCoordinator.setServerStatus(running = false, port = DEFAULT_PORT)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            runCatching { stopSelf() }
        }
    }

    private fun startEmbeddedHttpServer() {
        serviceScope.launch {
            val socket = DropHttpServerCore.bindAvailablePort(DEFAULT_PORT, 10) ?: run {
                DropHubCoordinator.setServerStatus(running = false)
                stopSelf()
                return@launch
            }
            serverSocket = socket
            boundPort = socket.localPort
            DropHubCoordinator.setServerStatus(running = true, port = boundPort)

            val ip = LocalNetworkUtils.detectLocalIpv4Address(
                preferHotspotInterface = DropOfflineWifiManager.isHotspotActive,
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIFICATION_ID, buildNotification(ip, boundPort, 0))

            // 15-minute idle auto-shutdown watchdog to protect battery life
            serviceScope.launch {
                while (isActive && !socket.isClosed) {
                    delay(IDLE_CHECK_INTERVAL_MS)
                    val idleElapsed = System.currentTimeMillis() - DropHubCoordinator.lastActivityMs
                    if (idleElapsed >= IDLE_TIMEOUT_MS) {
                        DropHubCoordinator.notifyIdleShutdown(
                            getString(com.example.R.string.drop_server_auto_stopped),
                        )
                        runCatching { socket.close() }
                        stopSelf()
                        break
                    }
                }
            }

            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                serviceScope.launch {
                    DropHttpServerCore.handleClient(applicationContext, client)
                }
            }
        }
    }

    private fun ensureChannel() {
        ensureChannel(this)
    }

    private fun buildNotification(ip: String?, port: Int, peers: Int): Notification {
        val openPending = PendingIntent.getActivity(
            this,
            700,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPending = PendingIntent.getService(
            this,
            701,
            Intent(this, DropServerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val urlText = if (ip != null) "http://$ip:$port" else "Waiting for local Wi-Fi / Hotspot"
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(getString(com.example.R.string.drop_server_online_title))
            .setContentText("$urlText • $peers active peer(s)")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(0, "Stop Server", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "akit_drop_server_channel"
        private const val NOTIFICATION_ID = 6301
        private const val DEFAULT_PORT = DropHttpServerCore.DEFAULT_PORT
        private const val IDLE_TIMEOUT_MS = 15L * 60_000L
        private const val IDLE_CHECK_INTERVAL_MS = 30_000L

        private const val ACTION_START = "com.example.feature.drop.START_SERVER"
        private const val ACTION_STOP = "com.example.feature.drop.STOP_SERVER"

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Drop Local Wi-Fi Server",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the local offline HTTP Drop server active over Wi-Fi or Hotspot."
                setShowBadge(false)
            }
            runCatching { nm.createNotificationChannel(channel) }
        }

        fun start(context: Context) {
            val app = context.applicationContext
            val intent = Intent(app, DropServerService::class.java).apply { action = ACTION_START }
            runCatching { app.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            runCatching { app.stopService(Intent(app, DropServerService::class.java)) }
        }
    }
}
