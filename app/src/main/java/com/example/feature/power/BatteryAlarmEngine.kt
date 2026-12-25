package com.example.feature.power

import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.core.AKitCoroutineGuards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * Dedicated battery protection alarm audio & vibration engine.
 *
 * Uses [MediaPlayer] explicitly configured with [AudioAttributes.USAGE_ALARM] and
 * [AudioAttributes.CONTENT_TYPE_SONIFICATION] so alerts ring reliably even when the phone is in
 * Silent or Vibrate mode (respecting the system Alarm volume stream). Pairs looping audio with
 * a strong [VibrationEffect] waveform and a safely bounded [PowerManager.PARTIAL_WAKE_LOCK]
 * (max 60s timeout) for background / screen-off reliability on Android 14–16+ & HyperOS.
 */
object BatteryAlarmEngine {

    private const val TAG = "BatteryAlarmEngine"
    private const val WAKE_LOCK_TIMEOUT_MS = 60_000L
    const val DEFAULT_TEST_DURATION_MS = 7_000L

    private val scope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "BatteryAlarmEngine")
    private val sessionToken = AtomicLong(0L)
    private val stateLock = Any()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isTestMode = MutableStateFlow(false)
    val isTestMode: StateFlow<Boolean> = _isTestMode.asStateFlow()

    @Volatile
    private var activeNotificationId: Int? = null

    @Volatile
    private var stopOnUnplugFlag: Boolean = false

    private var mediaPlayer: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var activeVibrator: Vibrator? = null
    private var autoStopJob: Job? = null

    fun startTestAlert(
        context: Context,
        playSound: Boolean = true,
        durationMs: Long = DEFAULT_TEST_DURATION_MS,
    ) {
        startAlarm(
            context = context,
            playSound = playSound,
            notificationId = null,
            autoStopOnUnplug = false,
            isTest = true,
            autoStopAfterMs = durationMs.coerceIn(2_000L, 15_000L),
        )
    }

    @SuppressLint("WakelockTimeout")
    fun startAlarm(
        context: Context,
        playSound: Boolean = true,
        notificationId: Int? = null,
        autoStopOnUnplug: Boolean = false,
        isTest: Boolean = false,
        autoStopAfterMs: Long = 0L,
    ) {
        val app = context.applicationContext
        stopAlarm(app, cancelNotification = false)

        val token = sessionToken.incrementAndGet()
        synchronized(stateLock) {
            activeNotificationId = notificationId
            stopOnUnplugFlag = autoStopOnUnplug
            _isTestMode.value = isTest
            _isPlaying.value = true

            // Acquire bounded partial wake lock so screen-off / Doze playback completes cleanly
            runCatching {
                val pm = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
                val wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AKit:BatteryAlarmWake")
                if (wl != null) {
                    wl.setReferenceCounted(false)
                    wl.acquire(WAKE_LOCK_TIMEOUT_MS)
                    wakeLock = wl
                }
            }
        }

        // Start strong looping vibration immediately on USAGE_ALARM
        startVibration(app)

        // Prepare and start looping MediaPlayer asynchronously on IO to avoid blocking UI thread
        if (playSound) {
            scope.launch {
                val player = createAndStartAlarmPlayer(app, token)
                synchronized(stateLock) {
                    if (sessionToken.get() != token) {
                        runCatching {
                            player?.stop()
                            player?.release()
                        }
                    } else {
                        mediaPlayer = player
                    }
                }
            }
        }

        // Schedule auto-stop timer when requested (used by Test Alert)
        if (autoStopAfterMs > 0L) {
            autoStopJob = scope.launch {
                delay(autoStopAfterMs)
                if (sessionToken.get() == token) {
                    stopAlarm(app, cancelNotification = false)
                }
            }
        }
    }

    fun onPowerDisconnected(context: Context) {
        val shouldStop = synchronized(stateLock) {
            _isPlaying.value && stopOnUnplugFlag
        }
        if (shouldStop) {
            stopAlarm(context.applicationContext, cancelNotification = true)
            PowerTelemetryEngine.setActiveAlert(null)
        }
    }

    fun stopAlarm(context: Context? = null, cancelNotification: Boolean = true) {
        val notifToCancel: Int?
        val playerToRelease: MediaPlayer?
        val vibratorToCancel: Vibrator?
        val wlToRelease: PowerManager.WakeLock?

        sessionToken.incrementAndGet()
        synchronized(stateLock) {
            autoStopJob?.cancel()
            autoStopJob = null

            playerToRelease = mediaPlayer
            mediaPlayer = null

            vibratorToCancel = activeVibrator
            activeVibrator = null

            wlToRelease = wakeLock
            wakeLock = null

            notifToCancel = activeNotificationId
            activeNotificationId = null
            stopOnUnplugFlag = false

            _isPlaying.value = false
            _isTestMode.value = false
        }

        runCatching {
            playerToRelease?.let { mp ->
                if (runCatching { mp.isPlaying }.getOrDefault(false)) {
                    runCatching { mp.stop() }
                }
                runCatching { mp.reset() }
                runCatching { mp.release() }
            }
        }

        runCatching { vibratorToCancel?.cancel() }

        runCatching {
            if (wlToRelease?.isHeld == true) {
                wlToRelease.release()
            }
        }

        if (cancelNotification && context != null && notifToCancel != null) {
            val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(notifToCancel) }
        }
    }

    private fun createAndStartAlarmPlayer(app: Context, token: Long): MediaPlayer? {
        val candidateUris = buildList<Uri> {
            runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) }
                .getOrNull()?.let(::add)
            runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE) }
                .getOrNull()?.let(::add)
            runCatching { RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION) }
                .getOrNull()?.let(::add)
            runCatching { RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_ALARM) }
                .getOrNull()?.let(::add)
            runCatching { RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_RINGTONE) }
                .getOrNull()?.let(::add)
            runCatching { RingtoneManager.getActualDefaultRingtoneUri(app, RingtoneManager.TYPE_NOTIFICATION) }
                .getOrNull()?.let(::add)
        }.distinct()

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        for (uri in candidateUris) {
            if (sessionToken.get() != token) return null
            var player: MediaPlayer? = null
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(audioAttributes)
                    setDataSource(app, uri)
                    isLooping = true
                    setVolume(1.0f, 1.0f)
                    setOnErrorListener { mp, what, extra ->
                        Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                        runCatching { mp.release() }
                        true
                    }
                    prepare()
                    if (sessionToken.get() != token) {
                        release()
                        return null
                    }
                    start()
                }
                return player
            } catch (e: Throwable) {
                Log.w(TAG, "Failed to play alarm URI $uri, trying fallback", e)
                runCatching { player?.release() }
            }
        }
        return null
    }

    private fun startVibration(app: Context) {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = app.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return@runCatching

            if (!vibrator.hasVibrator()) return@runCatching

            val timings = longArrayOf(0L, 550L, 280L, 550L, 420L)
            val amplitudes = intArrayOf(0, 255, 0, 255, 0)
            val effect = if (vibrator.hasAmplitudeControl()) {
                VibrationEffect.createWaveform(timings, amplitudes, 0)
            } else {
                VibrationEffect.createWaveform(timings, 0)
            }

            synchronized(stateLock) {
                activeVibrator = vibrator
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_ALARM)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, audioAttrs)
            }
        }
    }
}
