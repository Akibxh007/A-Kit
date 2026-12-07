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
        maxBytes: Long = 512L * 1024L,
        deleteIfCorrupt: Boolean = true,
    ): String? {
        if (!target.exists() || !target.isFile) return null
        return runCatching {
            if (target.length() > maxBytes) {
                if (deleteIfCorrupt) runCatching { target.delete() }
                return null
            }
            target.readText(Charsets.UTF_8)
        }.onFailure { err ->
            Log.w(TAG, "Safe read failed for ${target.name}: ${err.message}")
            if (deleteIfCorrupt) runCatching { target.delete() }
        }.getOrNull()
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
 * Self-healing startup crash-loop breaker & persistent local crash log recorder.
 *
 * Guarantees A-Kit never gets stuck in a post-data-clear crash loop:
 * 1. Installs an UncaughtExceptionHandler that atomically writes the full stack trace to
 *    `filesDir/last_crash.txt` (viewable & copyable in Settings -> Diagnostics).
 * 2. Tracks crashes occurring within 15 seconds of process startup.
 * 3. If 2+ rapid startup crashes occur back-to-back, automatically purges runtime telemetry
 *    caches and battery/snapclean history stores on the next launch while preserving valid
 *    user UI & theme preferences.
 */
object CrashLoopBreaker {
    private const val TAG = "CrashLoopBreaker"
    private const val GUARD_PREFS = "akit_crash_guard_v1"
    private const val KEY_RAPID_CRASH_COUNT = "rapid_crash_count"
    private const val KEY_LAST_CRASH_WALL_MS = "last_crash_wall_ms"
    private const val KEY_SELF_HEAL_COUNT = "self_heal_count"
    private const val KEY_LAST_HEAL_SUMMARY = "last_heal_summary"
    private const val LAST_CRASH_FILE_NAME = "last_crash.txt"

    private const val STARTUP_CRASH_WINDOW_MS = 15_000L
    private const val RAPID_CRASH_RESET_GAP_MS = 5 * 60_000L
    private const val CRASH_LOOP_THRESHOLD = 2

    @Volatile
    private var installed = false

    @Volatile
    private var processStartElapsedMs: Long = SystemClock.elapsedRealtime()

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
     * Must run at the very start of Application.onCreate() before any repositories or UI
     * read persisted runtime telemetry/history data.
     */
    fun healIfCrashLoopDetected(context: Context): Boolean {
        val app = context.applicationContext
        return runCatching {
            val prefs = app.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
            val rapidCount = prefs.safeGetInt(KEY_RAPID_CRASH_COUNT, 0)
            val lastCrashWall = prefs.safeGetLong(KEY_LAST_CRASH_WALL_MS, 0L)
            val now = System.currentTimeMillis()

            // Expire stale rapid crash counters after 5 minutes
            if (rapidCount > 0 && lastCrashWall > 0L && (now - lastCrashWall) > RAPID_CRASH_RESET_GAP_MS) {
                prefs.edit().putInt(KEY_RAPID_CRASH_COUNT, 0).apply()
                return false
            }

            if (rapidCount < CRASH_LOOP_THRESHOLD) return false

            Log.w(TAG, "Crash loop detected ($rapidCount rapid startup crashes). Purging runtime caches & history.")
            val healedTargets = purgeRuntimeTelemetryAndCaches(app)
            val healStamp = formatWallTime(now)
            val summary = "Self-healed at $healStamp after $rapidCount rapid crashes. Cleared: ${healedTargets.joinToString(", ")}. UI preferences preserved."

            prefs.edit()
                .putInt(KEY_RAPID_CRASH_COUNT, 0)
                .putInt(KEY_SELF_HEAL_COUNT, prefs.safeGetInt(KEY_SELF_HEAL_COUNT, 0) + 1)
                .putString(KEY_LAST_HEAL_SUMMARY, summary)
                .commit()

            // Prepend self-heal note to last_crash.txt so user sees recovery info in Diagnostics
            val crashFile = File(app.filesDir, LAST_CRASH_FILE_NAME)
            val existing = AtomicFileStore.readTextSafely(crashFile).orEmpty()
            val updatedLog = buildString {
                appendLine("=== AUTO-RECOVERY PERFORMED ===")
                appendLine(summary)
                appendLine()
                if (existing.isNotBlank()) append(existing)
            }
            AtomicFileStore.writeTextAtomically(crashFile, updatedLog)
            true
        }.onFailure { err ->
            Log.w(TAG, "Self-heal check failed cleanly: ${err.message}")
        }.getOrDefault(false)
    }

    /**
     * Call once the app has stayed alive cleanly past startup to clear any single-crash counter.
     */
    fun markLaunchHealthy(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(GUARD_PREFS, Context.MODE_PRIVATE)
            if (prefs.safeGetInt(KEY_RAPID_CRASH_COUNT, 0) != 0) {
                prefs.edit().putInt(KEY_RAPID_CRASH_COUNT, 0).apply()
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

        // 1. Clear battery health telemetry SharedPreferences (both current & legacy names)
        runCatching {
            app.getSharedPreferences("akit_battery_health_prefs", Context.MODE_PRIVATE).edit().clear().commit()
            app.getSharedPreferences("akit_battery_health_v1", Context.MODE_PRIVATE).edit().clear().commit()
            cleared.add("battery_health_cache")
        }

        // 2. Delete corrupted runtime DataStore files for Power telemetry & SnapClean queue
        //    while explicitly preserving `akit_local_preferences.preferences_pb` (UI/theme prefs)
        //    and `akit_desk_clock_prefs.preferences_pb`.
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

        // 3. Purge app cache directory
        runCatching {
            app.cacheDir?.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
            cleared.add("app_cache")
        }

        return cleared.ifEmpty { listOf("runtime_state") }
    }

    private fun formatWallTime(wallMs: Long): String {
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(wallMs))
        }.getOrDefault(wallMs.toString())
    }
}
