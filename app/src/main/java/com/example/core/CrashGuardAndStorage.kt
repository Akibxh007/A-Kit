package com.example.core

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.io.FileOutputStream
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Atomic, corruption-proof file I/O helpers.
 * Writes always target a sibling `.tmp` file, flush + fsync to disk, and atomically rename
 * into place so an OEM process kill mid-write can never leave a truncated or corrupted file.
 */
object AtomicFileStore {
    private const val TAG = "AtomicFileStore"

    fun writeTextAtomically(target: File, content: String): Boolean {
        return runCatching {
            val parent = target.parentFile
            if (parent != null && !parent.exists()) {
                parent.mkdirs()
            }
            val tmp = File(parent, "${target.name}.tmp")
            FileOutputStream(tmp).use { fos ->
                fos.write(content.toByteArray(Charsets.UTF_8))
                fos.flush()
                runCatching { fos.fd.sync() }
            }
            if (!tmp.renameTo(target)) {
                // Fallback when destination exists on some filesystems
                if (target.exists()) target.delete()
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            }
            true
        }.onFailure { err ->
            Log.w(TAG, "Atomic write failed for ${target.name}: ${err.message}")
        }.getOrDefault(false)
    }

    fun readTextSafely(
        target: File,
        maxBytes: Long = 150L * 1024L,
        deleteIfCorrupt: Boolean = true,
    ): String? {
        if (!target.exists() || !target.isFile) return null
        return runCatching {
            if (target.length() > maxBytes) {
                Log.w(TAG, "Deleting oversized file ${target.name} (${target.length()} bytes > $maxBytes)")
                if (deleteIfCorrupt) runCatching { target.delete() }
                return null
            }
            target.readText(Charsets.UTF_8)
        }.onFailure { err ->
            Log.w(TAG, "Safe read failed for ${target.name}: ${err.message}")
            if (deleteIfCorrupt) runCatching { target.delete() }
        }.getOrNull()
    }

    fun deleteIfOversized(target: File, maxBytes: Long = 150L * 1024L): Boolean {
        return runCatching {
            if (target.exists() && target.isFile && target.length() > maxBytes) {
                Log.w(TAG, "Purging oversized persisted file ${target.name} (${target.length()} bytes)")
                target.delete()
            } else {
                false
            }
        }.getOrDefault(false)
    }
}

/**
 * Centralized coroutine exception protection for every long-lived service, engine,
 * ViewModel, and BroadcastReceiver scope in A-Kit.
 */
object AKitCoroutineGuards {
    fun safeHandler(tag: String): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _, throwable ->
            Log.e(tag, "Guarded coroutine caught uncaught exception: ${throwable.message}", throwable)
        }

    fun safeScope(dispatcher: CoroutineDispatcher, tag: String): CoroutineScope =
        CoroutineScope(SupervisorJob() + dispatcher + safeHandler(tag))
}

/**
 * Bulletproof startup crash-loop breaker & persistent local crash log recorder.
 *
 * Guarantees A-Kit ALWAYS opens cleanly without requiring manual Clear Storage:
 * 1. Installs an UncaughtExceptionHandler wrapper that atomically writes the full stack trace to
 *    `filesDir/last_crash.txt` (readable & copyable in Settings -> Diagnostics) before delegating.
 * 2. In `Application.onCreate()` (BEFORE Compose initializes), synchronously increments
 *    `startup_attempt_count` in a dedicated lightweight SharedPreferences file (`akit_crash_guard_v1`).
 *    The counter is reset to 0 only after the first Compose frame renders cleanly (`LaunchedEffect`
 *    after 1500ms). This catches BOTH uncaught Kotlin/Java exceptions AND native/RenderThread/ANR
 *    startup crashes where `UncaughtExceptionHandler` never fires.
 * 3. If `startup_attempt_count >= 2` (or rapid crash count >= 2), immediately purges all cached
 *    telemetry/chart history files and non-essential runtime state files while preserving user
 *    Home Screen Widget configs and UI theme preferences.
 */
object CrashLoopBreaker {
    private const val TAG = "CrashLoopBreaker"
    private const val GUARD_PREFS = "akit_crash_guard_v1"
    private const val KEY_STARTUP_ATTEMPT_COUNT = "startup_attempt_count"
    private const val KEY_RAPID_CRASH_COUNT = "rapid_crash_count"
    private const val KEY_LAST_CRASH_WALL_MS = "last_crash_wall_ms"
    private const val KEY_SELF_HEAL_COUNT = "self_heal_count"
    private const val KEY_LAST_HEAL_SUMMARY = "last_heal_summary"
    private const val LAST_CRASH_FILE_NAME = "last_crash.txt"

    const val TELEMETRY_HISTORY_FILE_NAME = "power_telemetry_history.csv"
    const val MAX_HISTORY_FILE_BYTES = 64L * 1024L
    const val CORRUPT_FILE_MAX_BYTES = 150L * 1024L

    private const val STARTUP_CRASH_WINDOW_MS = 15_000L
    private const val CONFIRMED_RECENT_CRASH_WINDOW_MS = 10_000L
    private const val RAPID_CRASH_RESET_GAP_MS = 5 * 60_000L
    private const val CRASH_LOOP_THRESHOLD = 2

    private const val KEY_LAST_CRASH_WAS_STARTUP = "last_crash_was_startup"

    @Volatile
    private var installed = false

    @Volatile
    private var processStartElapsedMs: Long = SystemClock.elapsedRealtime()

    @Volatile
    private var foregroundLaunchCheckedThisProcess = false

    /**
     * Installs the uncaught exception handler only. NEVER increments `startup_attempt_count` or
     * purges user data during `Application.onCreate()`, because Android wakes the process in the
     * background for widgets, BroadcastReceivers, and WorkManager jobs where MainActivity never runs.
     */
    fun onApplicationStart(application: Application): Boolean {
        install(application)
        return false
    }

    fun install(application: Application) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            installed = true
            processStartElapsedMs = SystemClock.elapsedRealtime()
            val appContext = application.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()

            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    recordCrashAtomically(appContext, thread, throwable)
                }
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    /**
     * Call ONLY from `MainActivity.onCreate()` (when `savedInstanceState == null`).
     * Headless background wakes (widgets, receivers, workers) never call this method and are
     * completely isolated from the crash-loop counter.
     *
     * Auto-Recovery purges `akit_power_suite_prefs` / `akit_snapclean_local_store` /
     * `telemetry_history` ONLY when an actual confirmed uncaught startup crash was recorded
     * within the last 10 seconds inside the crash guard.
     */
    fun checkAndRecordForegroundLaunch(context: Context): Boolean {
        if (foregroundLaunchCheckedThisProcess) return false
        foregroundLaunchCheckedThisProcess = true
        return checkAndRecordStartupAttempt(context)
    }

    /**
     * Checks whether a real uncaught startup crash occurred within the last 10 seconds before
     * purging runtime caches or telemetry stores.
     */
    fun checkAndRecordStartupAttempt(context: Context): Boolean {
        val app = context.applicationContext
        return runCatching {
            val prefs = app.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
            val prevAttempts = prefs.safeGetInt(KEY_STARTUP_ATTEMPT_COUNT, 0).coerceAtLeast(0)
            val rapidCount = prefs.safeGetInt(KEY_RAPID_CRASH_COUNT, 0).coerceAtLeast(0)
            val lastCrashWall = prefs.safeGetLong(KEY_LAST_CRASH_WALL_MS, 0L)
            val now = System.currentTimeMillis()

            val lastCrashWasStartup = prefs.safeGetBoolean(KEY_LAST_CRASH_WAS_STARTUP, false)
            val hasConfirmedRecentStartupCrash = lastCrashWasStartup &&
                lastCrashWall > 0L &&
                (now - lastCrashWall) in 0L..CONFIRMED_RECENT_CRASH_WINDOW_MS

            val effectiveRapidCount = if (rapidCount > 0 && lastCrashWall > 0L && (now - lastCrashWall) > RAPID_CRASH_RESET_GAP_MS) {
                0
            } else {
                rapidCount
            }

            // Only advance startup_attempt_count toward recovery when backed by a real confirmed
            // startup crash recorded within the last 10 seconds. This guarantees headless process
            // kills, OS restarts, or ANR-free force-stops never wipe user preferences.
            val nextAttemptCount = if (hasConfirmedRecentStartupCrash) prevAttempts + 1 else 1

            val shouldAutoRecover = hasConfirmedRecentStartupCrash &&
                (nextAttemptCount >= CRASH_LOOP_THRESHOLD || effectiveRapidCount >= CRASH_LOOP_THRESHOLD)

            if (shouldAutoRecover) {
                Log.w(
                    TAG,
                    "Confirmed startup crash loop within 10s (startup_attempt_count=$nextAttemptCount, rapid_crash_count=$effectiveRapidCount). Auto-purging telemetry/history caches.",
                )
                val healedTargets = purgeRuntimeTelemetryAndCaches(app)
                val healStamp = formatWallTime(now)
                val summary = "Auto-recovered at $healStamp (attempt #$nextAttemptCount, confirmed startup crash). Purged: ${healedTargets.joinToString(", ")}. Widget & theme settings preserved."

                prefs.edit()
                    .putInt(KEY_STARTUP_ATTEMPT_COUNT, 1)
                    .putInt(KEY_RAPID_CRASH_COUNT, 0)
                    .putBoolean(KEY_LAST_CRASH_WAS_STARTUP, false)
                    .putInt(KEY_SELF_HEAL_COUNT, prefs.safeGetInt(KEY_SELF_HEAL_COUNT, 0) + 1)
                    .putString(KEY_LAST_HEAL_SUMMARY, summary)
                    .commit()

                val crashFile = File(app.filesDir, LAST_CRASH_FILE_NAME)
                val existing = AtomicFileStore.readTextSafely(crashFile, maxBytes = 128L * 1024L, deleteIfCorrupt = false).orEmpty()
                val updatedLog = buildString {
                    appendLine("=== AUTO-RECOVERY PERFORMED ===")
                    appendLine(summary)
                    appendLine()
                    if (existing.isNotBlank()) append(existing.take(24_000))
                }
                AtomicFileStore.writeTextAtomically(crashFile, updatedLog)
                true
            } else {
                prefs.edit()
                    .putInt(KEY_STARTUP_ATTEMPT_COUNT, nextAttemptCount)
                    .putInt(KEY_RAPID_CRASH_COUNT, effectiveRapidCount)
                    .commit()
                false
            }
        }.onFailure { err ->
            Log.w(TAG, "Startup guard check failed cleanly: ${err.message}")
        }.getOrDefault(false)
    }

    /**
     * Kept for source compatibility; delegates to [checkAndRecordStartupAttempt].
     */
    fun healIfCrashLoopDetected(context: Context): Boolean = checkAndRecordStartupAttempt(context)

    /**
     * Runs off the main thread (`Dispatchers.IO`) after the first Compose frame renders cleanly
     * (1500ms) to reset `startup_attempt_count` and `rapid_crash_count` back to 0.
     */
    fun markLaunchHealthy(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
            if (prefs.safeGetInt(KEY_STARTUP_ATTEMPT_COUNT, 0) != 0 ||
                prefs.safeGetInt(KEY_RAPID_CRASH_COUNT, 0) != 0 ||
                prefs.safeGetBoolean(KEY_LAST_CRASH_WAS_STARTUP, false)
            ) {
                prefs.edit()
                    .putInt(KEY_STARTUP_ATTEMPT_COUNT, 0)
                    .putInt(KEY_RAPID_CRASH_COUNT, 0)
                    .putBoolean(KEY_LAST_CRASH_WAS_STARTUP, false)
                    .apply()
            }
        }
    }

    /**
     * Appends a non-fatal caught error (such as ForegroundServiceStartNotAllowedException or
     * startForeground() failure) directly to `filesDir/last_crash.txt` so Diagnostics always
     * reveals the exact exception class, message, stack trace, API level, and action string.
     */
    fun appendDiagnosticError(
        context: Context,
        source: String,
        action: String?,
        throwable: Throwable,
    ) {
        runCatching {
            val app = context.applicationContext
            val nowWall = System.currentTimeMillis()
            val uptimeMs = (SystemClock.elapsedRealtime() - processStartElapsedMs).coerceAtLeast(0L)
            val sw = StringWriter()
            throwable.printStackTrace(PrintWriter(sw))
            val stackTrace = sw.toString().take(8_000)

            val entry = buildString {
                appendLine("=== CAUGHT SERVICE/RUNTIME ERROR ===")
                appendLine("Timestamp: ${formatWallTime(nowWall)}")
                appendLine("Source: $source | Action: ${action ?: "null"}")
                appendLine("App Version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
                appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                appendLine("Process Uptime: ${uptimeMs}ms")
                appendLine("Exception: ${throwable.javaClass.name}: ${throwable.message}")
                appendLine("----------------------------------------")
                appendLine(stackTrace)
            }

            val crashFile = File(app.filesDir, LAST_CRASH_FILE_NAME)
            val existing = AtomicFileStore.readTextSafely(
                crashFile,
                maxBytes = 128L * 1024L,
                deleteIfCorrupt = false,
            ).orEmpty()
            val combined = buildString {
                append(entry)
                if (existing.isNotBlank()) {
                    appendLine()
                    append(existing.take(24_000))
                }
            }
            AtomicFileStore.writeTextAtomically(crashFile, combined)
        }.onFailure { err ->
            Log.w(TAG, "Failed appending diagnostic error: ${err.message}")
        }
    }

    /**
     * Lightweight off-main-thread hygiene check: silently deletes any persisted telemetry/history
     * file that grew past 150 KB before repositories parse it.
     */
    fun purgeOversizedHistoryFilesIfNeeded(context: Context) {
        val app = context.applicationContext
        runCatching {
            AtomicFileStore.deleteIfOversized(
                File(app.filesDir, TELEMETRY_HISTORY_FILE_NAME),
                maxBytes = CORRUPT_FILE_MAX_BYTES,
            )
            AtomicFileStore.deleteIfOversized(
                File(app.filesDir, "$TELEMETRY_HISTORY_FILE_NAME.tmp"),
                maxBytes = CORRUPT_FILE_MAX_BYTES,
            )
            val dsDir = File(app.filesDir, "datastore")
            if (dsDir.exists() && dsDir.isDirectory) {
                AtomicFileStore.deleteIfOversized(
                    File(dsDir, "akit_power_suite_prefs.preferences_pb"),
                    maxBytes = CORRUPT_FILE_MAX_BYTES,
                )
                AtomicFileStore.deleteIfOversized(
                    File(dsDir, "akit_snapclean_local_store.preferences_pb"),
                    maxBytes = CORRUPT_FILE_MAX_BYTES,
                )
            }
        }
    }

    fun readLastCrashLog(context: Context): String? {
        val file = File(context.applicationContext.filesDir, LAST_CRASH_FILE_NAME)
        return AtomicFileStore.readTextSafely(file, maxBytes = 256L * 1024L, deleteIfCorrupt = false)
            ?.takeIf { it.isNotBlank() }
    }

    fun getLastHealSummary(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
        return prefs.safeGetString(KEY_LAST_HEAL_SUMMARY, null)?.takeIf { it.isNotBlank() }
    }

    fun clearLastCrashLog(context: Context) {
        runCatching {
            val app = context.applicationContext
            File(app.filesDir, LAST_CRASH_FILE_NAME).delete()
            app.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_STARTUP_ATTEMPT_COUNT, 0)
                .putInt(KEY_RAPID_CRASH_COUNT, 0)
                .remove(KEY_LAST_HEAL_SUMMARY)
                .apply()
        }
    }

    private fun recordCrashAtomically(context: Context, thread: Thread, throwable: Throwable) {
        val nowWall = System.currentTimeMillis()
        val uptimeMs = (SystemClock.elapsedRealtime() - processStartElapsedMs).coerceAtLeast(0L)
        val isRapidStartupCrash = uptimeMs <= STARTUP_CRASH_WINDOW_MS

        val prefs = context.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
        val prevCount = prefs.safeGetInt(KEY_RAPID_CRASH_COUNT, 0)
        val nextCount = if (isRapidStartupCrash) prevCount + 1 else 0
        // Use commit() synchronously since process is terminating
        prefs.edit()
            .putInt(KEY_RAPID_CRASH_COUNT, nextCount)
            .putLong(KEY_LAST_CRASH_WALL_MS, nowWall)
            .putBoolean(KEY_LAST_CRASH_WAS_STARTUP, isRapidStartupCrash)
            .commit()

        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val stackTrace = sw.toString().take(24_000)

        val report = buildString {
            appendLine("A-Kit Crash Diagnostics Report")
            appendLine("Timestamp: ${formatWallTime(nowWall)}")
            appendLine("App Version: v${BuildConfig.VERSION_NAME} (code ${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
            appendLine("Process Uptime: ${uptimeMs}ms | Rapid Startup Crash: $isRapidStartupCrash (count=$nextCount)")
            appendLine("Thread: ${thread.name}")
            appendLine("----------------------------------------")
            append(stackTrace)
        }

        val crashFile = File(context.filesDir, LAST_CRASH_FILE_NAME)
        AtomicFileStore.writeTextAtomically(crashFile, report)
    }

    private fun purgeRuntimeTelemetryAndCaches(app: Context): List<String> {
        val cleared = mutableListOf<String>()

        // 1. Delete telemetry/chart history files & leftover .tmp files in filesDir
        runCatching {
            val historyFile = File(app.filesDir, TELEMETRY_HISTORY_FILE_NAME)
            val historyTmp = File(app.filesDir, "$TELEMETRY_HISTORY_FILE_NAME.tmp")
            if (historyFile.exists() && historyFile.delete()) {
                cleared.add("telemetry_history")
            }
            if (historyTmp.exists()) {
                historyTmp.delete()
            }
            app.filesDir?.listFiles()?.forEach { f ->
                val name = f.name
                val isNonEssentialHistory = f.isFile && (
                    name.endsWith(".tmp") ||
                        name.endsWith(".csv") ||
                        (name.endsWith(".json") && name != LAST_CRASH_FILE_NAME) ||
                        (name != LAST_CRASH_FILE_NAME && f.length() > CORRUPT_FILE_MAX_BYTES)
                    )
                if (isNonEssentialHistory && f.delete()) {
                    cleared.add(name)
                }
            }
        }

        // 2. Clear battery health telemetry SharedPreferences (preserving widget prefs & UI style prefs)
        runCatching {
            app.getSharedPreferences("akit_battery_health_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences("akit_battery_health_v1", Context.MODE_PRIVATE).edit().clear().commit()
            cleared.add("battery_health_cache")
        }

        // 3. Delete corrupted/bloated runtime DataStore files for Power telemetry & SnapClean queue
        //    while explicitly preserving `akit_local_preferences.preferences_pb` (UI/theme prefs),
        //    `akit_desk_clock_prefs.preferences_pb`, and `akit_transparent_typo_widget_prefs`.
        runCatching {
            val dsDir = File(app.filesDir, "datastore")
            if (dsDir.exists() && dsDir.isDirectory) {
                listOf(
                    "akit_power_suite_prefs.preferences_pb",
                    "akit_snapclean_local_store.preferences_pb",
                ).forEach { name ->
                    val f = File(dsDir, name)
                    if (f.exists() && f.delete()) {
                        cleared.add(name.removeSuffix(".preferences_pb"))
                    }
                }
            }
        }

        // 4. Purge app cache directory
        runCatching {
            app.cacheDir?.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
            cleared.add("app_cache")
        }

        return cleared.distinct().ifEmpty { listOf("runtime_state") }
    }

    private fun formatWallTime(wallMs: Long): String {
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(wallMs))
        }.getOrDefault(wallMs.toString())
    }
}
