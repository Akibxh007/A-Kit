package com.example.feature.snapclean

import android.content.ContentUris
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import java.io.File
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.AtomicFileStore
import com.example.core.safeGet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.snapCleanDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akit_snapclean_local_store",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SnapCleanRepository(private val context: Context) {

    private object Keys {
        val AUTO_WATCH_ENABLED = booleanPreferencesKey("auto_watch_enabled")
        val DEFAULT_RETENTION_HOURS = intPreferencesKey("default_retention_hours")
        val TOTAL_DELETED_COUNT = intPreferencesKey("total_deleted_count")
        val TOTAL_RECLAIMED_BYTES = longPreferencesKey("total_reclaimed_bytes")
        val LAST_SWEEP_AT_MS = longPreferencesKey("last_sweep_at_ms")
        val LAST_SCAN_AT_MS = longPreferencesKey("last_scan_at_ms")
        val TRACKED_ITEMS_RAW = stringPreferencesKey("tracked_items_raw")
    }

    val settingsFlow: Flow<SnapCleanSettings> = context.snapCleanDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p ->
            runCatching {
                SnapCleanSettings(
                    autoWatchEnabled = p.safeGet(Keys.AUTO_WATCH_ENABLED, false),
                    defaultRetentionHours = p.safeGet(
                        Keys.DEFAULT_RETENTION_HOURS,
                        RetentionPolicyOption.THREE_DAYS.hours,
                    ).coerceAtLeast(1),
                    totalDeletedCount = p.safeGet(Keys.TOTAL_DELETED_COUNT, 0).coerceAtLeast(0),
                    totalReclaimedBytes = p.safeGet(Keys.TOTAL_RECLAIMED_BYTES, 0L).coerceAtLeast(0L),
                    lastSweepAtMs = p.safeGet(Keys.LAST_SWEEP_AT_MS, 0L).coerceAtLeast(0L),
                )
            }.getOrDefault(SnapCleanSettings())
        }
        .catch { emit(SnapCleanSettings()) }
        .flowOn(Dispatchers.IO)

    val trackedScreenshotsFlow: Flow<List<TrackedScreenshot>> = context.snapCleanDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> runCatching { decodeItems(p.safeGet(Keys.TRACKED_ITEMS_RAW, "")) }.getOrDefault(emptyList()) }
        .catch { emit(emptyList()) }
        .flowOn(Dispatchers.IO)

    suspend fun getSettingsOnce(): SnapCleanSettings =
        runCatching { settingsFlow.first() }.getOrDefault(SnapCleanSettings())

    suspend fun getTrackedScreenshotsOnce(): List<TrackedScreenshot> =
        runCatching { trackedScreenshotsFlow.first() }.getOrDefault(emptyList())

    suspend fun setAutoWatchEnabled(enabled: Boolean) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                p[Keys.AUTO_WATCH_ENABLED] = enabled
            }
        }
    }

    suspend fun setDefaultRetentionHours(hours: Int) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                p[Keys.DEFAULT_RETENTION_HOURS] = hours.coerceAtLeast(1)
            }
        }
    }

    suspend fun registerScreenshotIfNew(item: TrackedScreenshot): Boolean {
        var added = false
        runCatching {
            context.snapCleanDataStore.edit { p ->
                val current = decodeItems(p.safeGet(Keys.TRACKED_ITEMS_RAW, ""))
                val exists = current.any { it.id == item.id || it.uriString == item.uriString }
                if (!exists) {
                    added = true
                    val updated = enforceItemLimit(listOf(item) + current)
                    p[Keys.TRACKED_ITEMS_RAW] = encodeItems(updated)
                }
            }
        }
        return added
    }

    suspend fun upsertScreenshot(item: TrackedScreenshot) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                val current = decodeItems(p.safeGet(Keys.TRACKED_ITEMS_RAW, ""))
                val filtered = current.filterNot { it.id == item.id || it.uriString == item.uriString }
                val updated = enforceItemLimit(listOf(item) + filtered)
                p[Keys.TRACKED_ITEMS_RAW] = encodeItems(updated)
            }
        }
    }

    suspend fun scheduleForDurationMs(id: String, durationMs: Long) {
        val now = System.currentTimeMillis()
        val expiresAt = now + durationMs.coerceAtLeast(60_000L)
        updateItem(id) { existing ->
            existing.copy(
                status = ScreenshotStatus.PENDING_DELETE,
                expiresAtMs = expiresAt,
            )
        }
    }

    suspend fun scheduleForMinutes(id: String, minutesFromNow: Int) {
        scheduleForDurationMs(id, minutesFromNow.coerceAtLeast(1) * 60_000L)
    }

    suspend fun scheduleForDuration(id: String, hoursFromNow: Int) {
        scheduleForDurationMs(id, hoursFromNow.coerceAtLeast(1) * 3_600_000L)
    }

    suspend fun markKeptForever(id: String) {
        updateItem(id) { existing ->
            existing.copy(
                status = ScreenshotStatus.KEPT_FOREVER,
                expiresAtMs = 0L,
            )
        }
    }

    suspend fun unpinToDefaultQueue(id: String) {
        val retentionHours = getSettingsOnce().defaultRetentionHours
        scheduleForDuration(id, retentionHours)
    }

    suspend fun markNeedsUserConfirmation(id: String) {
        updateItem(id) { existing ->
            existing.copy(status = ScreenshotStatus.NEEDS_USER_CONFIRMATION)
        }
    }

    suspend fun removeItemsAfterDelete(ids: Collection<String>, reclaimedBytes: Long) {
        if (ids.isEmpty()) return
        val idSet = ids.toSet()
        runCatching {
            context.snapCleanDataStore.edit { p ->
                val current = decodeItems(p.safeGet(Keys.TRACKED_ITEMS_RAW, ""))
                val remaining = current.filterNot { it.id in idSet }
                p[Keys.TRACKED_ITEMS_RAW] = encodeItems(remaining)
                p[Keys.TOTAL_DELETED_COUNT] = p.safeGet(Keys.TOTAL_DELETED_COUNT, 0) + idSet.size
                p[Keys.TOTAL_RECLAIMED_BYTES] = p.safeGet(Keys.TOTAL_RECLAIMED_BYTES, 0L) + reclaimedBytes.coerceAtLeast(0L)
            }
        }
    }

    suspend fun recordSweepTimestamp(nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                p[Keys.LAST_SWEEP_AT_MS] = nowMs
            }
        }
    }

    suspend fun getLastScanAtMs(): Long = runCatching {
        context.snapCleanDataStore.data.first().safeGet(Keys.LAST_SCAN_AT_MS, 0L)
    }.getOrDefault(0L)

    suspend fun recordScanTimestamp(nowMs: Long = System.currentTimeMillis()) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                p[Keys.LAST_SCAN_AT_MS] = nowMs
            }
        }
    }

    suspend fun findById(id: String): TrackedScreenshot? =
        getTrackedScreenshotsOnce().firstOrNull { it.id == id }

    private suspend fun updateItem(
        id: String,
        transform: (TrackedScreenshot) -> TrackedScreenshot,
    ) {
        runCatching {
            context.snapCleanDataStore.edit { p ->
                val current = decodeItems(p.safeGet(Keys.TRACKED_ITEMS_RAW, ""))
                val updated = current.map { item -> if (item.id == id) transform(item) else item }
                p[Keys.TRACKED_ITEMS_RAW] = encodeItems(updated)
            }
        }
    }

    private fun enforceItemLimit(items: List<TrackedScreenshot>): List<TrackedScreenshot> {
        if (items.size <= MAX_TRACKED_ITEMS) return items
        val pinnedCount = items.count { it.status == ScreenshotStatus.KEPT_FOREVER }
        var remainingPinned = MAX_TRACKED_ITEMS
        var remainingNonPinned = (MAX_TRACKED_ITEMS - pinnedCount).coerceAtLeast(0)
        return items.filter { item ->
            if (item.status == ScreenshotStatus.KEPT_FOREVER) {
                if (remainingPinned > 0) {
                    remainingPinned--
                    true
                } else {
                    false
                }
            } else if (remainingNonPinned > 0) {
                remainingNonPinned--
                true
            } else {
                false
            }
        }
    }

    private fun encodeSingleItem(item: TrackedScreenshot): String =
        listOf(
            b64(item.id),
            b64(item.uriString),
            b64(item.displayName),
            b64(item.relativePath),
            item.sizeBytes.coerceAtLeast(0L).toString(),
            item.capturedAtMs.coerceAtLeast(0L).toString(),
            item.expiresAtMs.coerceAtLeast(0L).toString(),
            item.status.key,
            item.isTestEntry.toString(),
            b64(item.filePath),
        ).joinToString("|")

    private fun encodeItems(items: List<TrackedScreenshot>): String {
        val capped = enforceItemLimit(items).toMutableList()
        var encoded = capped.joinToString("\n", transform = ::encodeSingleItem)
        // If encoded payload ever exceeds our generous safety ceiling, evict only the oldest
        // non-pinned entries first so KEPT_FOREVER items are preserved.
        while (encoded.length > MAX_ENCODED_RAW_LENGTH && capped.isNotEmpty()) {
            val oldestNonPinnedIdx = capped.indexOfLast { it.status != ScreenshotStatus.KEPT_FOREVER }
            if (oldestNonPinnedIdx >= 0) {
                capped.removeAt(oldestNonPinnedIdx)
            } else {
                capped.removeAt(capped.lastIndex)
            }
            encoded = capped.joinToString("\n", transform = ::encodeSingleItem)
        }
        return encoded
    }

    private fun decodeItems(raw: String): List<TrackedScreenshot> {
        if (raw.isBlank()) return emptyList()
        val parsed = ArrayList<TrackedScreenshot>(MAX_TRACKED_ITEMS.coerceAtMost(64))
        var scannedChars = 0
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            // Soft safety ceiling against runaway corrupted blobs without ever wiping valid rows.
            if (scannedChars > MAX_ENCODED_RAW_LENGTH && parsed.size >= MAX_TRACKED_ITEMS) break
            scannedChars += line.length + 1
            val parts = line.split("|")
            if (parts.size < 9) continue
            val item = runCatching {
                TrackedScreenshot(
                    id = unb64(parts[0]),
                    uriString = unb64(parts[1]),
                    displayName = unb64(parts[2]),
                    relativePath = unb64(parts[3]),
                    sizeBytes = parts[4].toLong().coerceAtLeast(0L),
                    capturedAtMs = parts[5].toLong().coerceAtLeast(0L),
                    expiresAtMs = parts[6].toLong().coerceAtLeast(0L),
                    status = ScreenshotStatus.fromKey(parts[7]),
                    isTestEntry = parts[8].toBoolean(),
                    filePath = parts.getOrNull(9)?.let(::unb64).orEmpty(),
                )
            }.getOrNull() ?: continue
            parsed.add(item)
        }
        return enforceItemLimit(parsed)
    }

    private fun b64(value: String): String =
        Base64.encodeToString(value.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)

    private fun unb64(encoded: String): String =
        String(Base64.decode(encoded, Base64.NO_WRAP), Charsets.UTF_8)

    companion object {
        private const val MAX_TRACKED_ITEMS = 200
        private const val MAX_ENCODED_RAW_LENGTH = 512_000
    }
}

/**
 * Shared coordinator bridging SnapCleanWatcherService, SnapCleanActionReceiver,
 * SnapCleanCustomTimeActivity, SnapCleanSweepWorker, and SnapCleanViewModel.
 */
object SnapCleanCoordinator {

    private val _isWatcherRunning = MutableStateFlow(false)
    val isWatcherRunning: StateFlow<Boolean> = _isWatcherRunning.asStateFlow()

    @Volatile
    private var repoInstance: SnapCleanRepository? = null

    fun repository(context: Context): SnapCleanRepository {
        return repoInstance ?: synchronized(this) {
            repoInstance ?: SnapCleanRepository(context.applicationContext).also { repoInstance = it }
        }
    }

    private const val MAX_NOTIFIED_IDS = 500
    private const val NOTIFIED_IDS_FILE = "snapclean_notified_ids.txt"
    private val notifiedIdsLock = Any()
    private var notifiedIdsCache: LinkedHashSet<String>? = null

    private fun loadNotifiedIdsLocked(context: Context): LinkedHashSet<String> {
        notifiedIdsCache?.let { return it }
        val file = File(context.applicationContext.filesDir, NOTIFIED_IDS_FILE)
        val raw = AtomicFileStore.readTextSafely(file, maxBytes = 64L * 1024L, deleteIfCorrupt = true)
        val set = LinkedHashSet<String>()
        raw?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.forEach { set.add(it) }
        while (set.size > MAX_NOTIFIED_IDS) {
            val it = set.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
        notifiedIdsCache = set
        return set
    }

    fun hasAlreadyNotified(context: Context, mediaId: String): Boolean {
        if (mediaId.isBlank()) return false
        synchronized(notifiedIdsLock) {
            return loadNotifiedIdsLocked(context).contains(mediaId)
        }
    }

    fun markNotified(context: Context, mediaId: String): Boolean {
        if (mediaId.isBlank()) return false
        val snapshot: String
        val newlyMarked: Boolean
        synchronized(notifiedIdsLock) {
            val set = loadNotifiedIdsLocked(context)
            newlyMarked = set.add(mediaId)
            if (!newlyMarked) return false
            while (set.size > MAX_NOTIFIED_IDS) {
                val it = set.iterator()
                if (it.hasNext()) {
                    it.next()
                    it.remove()
                }
            }
            snapshot = set.joinToString("\n")
        }
        val file = File(context.applicationContext.filesDir, NOTIFIED_IDS_FILE)
        AtomicFileStore.writeTextAtomically(file, snapshot)
        return true
    }

    /**
     * Unified detection pipeline called by live ContentObserver, WorkManager ContentUriTrigger,
     * and periodic fallback SweepWorker. Uses atomic 500-ID persistence so zero duplicates fire.
     */
    suspend fun processNewlyDetectedScreenshots(
        context: Context,
        settings: SnapCleanSettings? = null,
        lookbackOverrideSec: Long = 0L,
    ): Int {
        val app = context.applicationContext
        val repo = repository(app)
        val effectiveSettings = settings ?: repo.getSettingsOnce()
        if (!effectiveSettings.autoWatchEnabled) return 0

        val nowMs = System.currentTimeMillis()
        val lastScanMs = repo.getLastScanAtMs()
        // On very first run after enabling Auto-Watch, only notify captures from the last 2 minutes
        // so we never spam notifications for hundreds of old screenshots.
        val effectiveMinSec = when {
            lookbackOverrideSec > 0L -> lookbackOverrideSec
            lastScanMs > 0L -> ((lastScanMs / 1000L) - 30L).coerceAtLeast(0L)
            else -> ((nowMs / 1000L) - 120L).coerceAtLeast(0L)
        }

        val candidates = queryRecentDeviceScreenshots(
            context = app,
            limit = 16,
            minDateAddedSec = effectiveMinSec,
        )

        var notifiedCount = 0
        for (candidate in candidates) {
            if (hasAlreadyNotified(app, candidate.mediaId)) continue

            val tracked = TrackedScreenshot(
                id = candidate.mediaId,
                uriString = candidate.uri.toString(),
                displayName = candidate.displayName,
                relativePath = candidate.relativePath,
                sizeBytes = candidate.sizeBytes,
                capturedAtMs = candidate.capturedAtMs,
                expiresAtMs = nowMs + effectiveSettings.defaultRetentionHours.coerceAtLeast(1) * 3_600_000L,
                status = ScreenshotStatus.PENDING_DELETE,
                isTestEntry = false,
                filePath = candidate.filePath,
            )

            val inserted = repo.registerScreenshotIfNew(tracked)
            if (inserted && markNotified(app, candidate.mediaId)) {
                SnapCleanNotifications.showScreenshotCapturedNotification(
                    context = app,
                    screenshot = tracked,
                    defaultRetentionHours = effectiveSettings.defaultRetentionHours,
                )
                SnapCleanSweepWorker.scheduleNextSweepFor(app, tracked.expiresAtMs)
                notifiedCount++
            } else {
                // Ensure already-tracked items are remembered in the notified cache
                markNotified(app, candidate.mediaId)
            }
        }

        repo.recordScanTimestamp(nowMs)
        return notifiedCount
    }

    /**
     * Checks whether any recent screenshot MediaStore row is still flagged `IS_PENDING = 1`
     * so callers know to re-poll briefly once the tablet/OEM finishes flushing the file.
     */
    fun hasPendingScreenshotCandidate(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.IS_PENDING,
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.DATA,
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        val cutoffSec = (System.currentTimeMillis() / 1000L) - 30L
        return runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
                val relCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val pendingCol = cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                var inspected = 0
                while (cursor.moveToNext() && inspected < 40) {
                    inspected++
                    if (dateCol >= 0 && cursor.getLong(dateCol) < cutoffSec) break
                    if (pendingCol < 0 || cursor.getInt(pendingCol) != 1) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else ""
                    val rel = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                    val abs = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                    if (isScreenshotCandidate(name, rel, abs, bucket)) {
                        return@use true
                    }
                }
                false
            } ?: false
        }.getOrDefault(false)
    }

    private fun isScreenshotCandidate(
        displayName: String,
        relativePath: String,
        absDataPath: String,
        bucketName: String,
    ): Boolean {
        val lowerName = displayName.lowercase(Locale.US)
        val lowerRel = relativePath.lowercase(Locale.US)
        val lowerAbs = absDataPath.lowercase(Locale.US)
        val lowerBucket = bucketName.lowercase(Locale.US)

        val hasScreenshotName = lowerName.startsWith("screenshot") ||
            lowerName.startsWith("screen_") ||
            lowerName.startsWith("scr_")
        val isScreenshotPath = lowerRel.contains("screenshots") ||
            lowerAbs.contains("screenshots") ||
            lowerRel.contains("pictures/screenshots") ||
            lowerRel.contains("dcim/screenshots") ||
            lowerAbs.contains("pictures/screenshots") ||
            lowerAbs.contains("dcim/screenshots") ||
            lowerBucket.contains("screenshots")
        val isNormalCameraPhoto = (
            lowerRel.contains("dcim/camera") ||
                lowerAbs.contains("dcim/camera") ||
                lowerBucket == "camera"
            ) && !hasScreenshotName

        return !isNormalCameraPhoto && (isScreenshotPath || hasScreenshotName)
    }

    fun setWatcherRunning(running: Boolean) {
        _isWatcherRunning.value = running
    }

    fun hasAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.R || Environment.isExternalStorageManager()

    /**
     * Zero-confirmation silent auto-delete when All Files Access (`MANAGE_EXTERNAL_STORAGE`) is granted:
     * - Directly removes the screenshot via `java.io.File(path).delete()`, silently deletes its MediaStore
     *   entry, and triggers `MediaScannerConnection.scanFile` so Gallery updates immediately without any prompt.
     * - Falls back gracefully to `ContentResolver.delete(uri)` and `MediaStore.createDeleteRequest`
     *   when All Files Access has not been granted.
     */
    suspend fun attemptDeleteScreenshot(
        context: Context,
        item: TrackedScreenshot,
    ): DeleteOutcome {
        val repo = repository(context)
        if (item.isTestEntry) {
            repo.removeItemsAfterDelete(listOf(item.id), item.sizeBytes)
            SnapCleanNotifications.cancelScreenshotNotification(context, item.id)
            return DeleteOutcome.Deleted
        }

        val uri = runCatching { Uri.parse(item.uriString) }.getOrNull()
        val resolvedFile = resolveScreenshotFile(context, item, uri)

        // Direct silent File.delete() pipeline when MANAGE_EXTERNAL_STORAGE is active (or Android <= 10)
        if (hasAllFilesAccess()) {
            val filePath = resolvedFile?.absolutePath
            val fileDeletedOrMissing = if (resolvedFile != null) {
                if (resolvedFile.exists()) {
                    runCatching { resolvedFile.delete() }.getOrDefault(false) || !resolvedFile.exists()
                } else {
                    true
                }
            } else {
                false
            }

            if (uri != null) {
                runCatching { context.contentResolver.delete(uri, null, null) }
            }

            if (!filePath.isNullOrBlank()) {
                runCatching {
                    MediaScannerConnection.scanFile(
                        context.applicationContext,
                        arrayOf(filePath),
                        null,
                        null,
                    )
                }
            }

            if (fileDeletedOrMissing || uri == null || !mediaUriExists(context, uri)) {
                repo.removeItemsAfterDelete(listOf(item.id), item.sizeBytes)
                SnapCleanNotifications.cancelScreenshotNotification(context, item.id)
                return DeleteOutcome.Deleted
            }
        }

        if (uri == null) {
            repo.removeItemsAfterDelete(listOf(item.id), 0L)
            return DeleteOutcome.Deleted
        }

        return try {
            val deletedRows = context.contentResolver.delete(uri, null, null)
            if (deletedRows > 0) {
                resolvedFile?.absolutePath?.let { path ->
                    MediaScannerConnection.scanFile(context.applicationContext, arrayOf(path), null, null)
                }
                repo.removeItemsAfterDelete(listOf(item.id), item.sizeBytes)
                SnapCleanNotifications.cancelScreenshotNotification(context, item.id)
                DeleteOutcome.Deleted
            } else {
                if (!mediaUriExists(context, uri)) {
                    repo.removeItemsAfterDelete(listOf(item.id), item.sizeBytes)
                    SnapCleanNotifications.cancelScreenshotNotification(context, item.id)
                    DeleteOutcome.Deleted
                } else {
                    repo.markNeedsUserConfirmation(item.id)
                    DeleteOutcome.RequiresUserConsent(uri, item.id)
                }
            }
        } catch (_: SecurityException) {
            repo.markNeedsUserConfirmation(item.id)
            DeleteOutcome.RequiresUserConsent(uri, item.id)
        } catch (t: Throwable) {
            DeleteOutcome.Failed(t.message ?: "Unable to delete file")
        }
    }

    private fun resolveScreenshotFile(
        context: Context,
        item: TrackedScreenshot,
        uri: Uri?,
    ): File? {
        // Priority 1: Stored absolute path
        if (item.filePath.isNotBlank()) {
            val direct = File(item.filePath)
            if (direct.exists()) return direct
        }

        // Priority 2: Query MediaStore DATA column for exact path on device storage
        if (uri != null) {
            val queriedPath = queryDataPathFromUri(context, uri)
            if (!queriedPath.isNullOrBlank()) {
                val fromMediaStore = File(queriedPath)
                if (fromMediaStore.exists()) return fromMediaStore
            }
        }

        // Priority 3: Reconstruct path from relativePath + displayName under primary external storage
        val extRoot = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
        if (extRoot != null && item.displayName.isNotBlank()) {
            val relClean = item.relativePath.trim().trimStart('/').trimEnd('/')
            if (relClean.isNotBlank()) {
                val candidate = File(File(extRoot, relClean), item.displayName)
                if (candidate.exists()) return candidate
            }
            val picsCandidate = File(File(extRoot, "Pictures/Screenshots"), item.displayName)
            if (picsCandidate.exists()) return picsCandidate
            val dcimCandidate = File(File(extRoot, "DCIM/Screenshots"), item.displayName)
            if (dcimCandidate.exists()) return dcimCandidate
        }

        // Return stored file reference even if already removed so caller sees !exists() cleanly
        return item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
    }

    @Suppress("DEPRECATION")
    private fun queryDataPathFromUri(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media.DATA),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                    if (col >= 0) cursor.getString(col) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    /**
     * Creates a realistic test screenshot entry and triggers the real 3-button interactive
     * notification so the full SnapClean flow can be verified immediately inside the emulator.
     */
    suspend fun triggerTestDetection(context: Context): TrackedScreenshot {
        val repo = repository(context)
        val settings = repo.getSettingsOnce()
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        val id = "test_$now"
        val item = TrackedScreenshot(
            id = id,
            uriString = "akit://test-screenshot/$id",
            displayName = "Screenshot_${stamp}_A-Kit.png",
            relativePath = "Pictures/Screenshots/",
            sizeBytes = 640L * 1024L,
            capturedAtMs = now,
            expiresAtMs = now + settings.defaultRetentionHours * 3_600_000L,
            status = ScreenshotStatus.PENDING_DELETE,
            isTestEntry = true,
        )
        repo.upsertScreenshot(item)
        SnapCleanNotifications.showScreenshotCapturedNotification(
            context = context,
            screenshot = item,
            defaultRetentionHours = settings.defaultRetentionHours,
        )
        SnapCleanSweepWorker.ensureScheduled(context)
        return item
    }

    /**
     * Queries MediaStore strictly for recent images inside a path containing "Screenshots"
     * so regular camera photos are never touched.
     */
    fun queryRecentDeviceScreenshots(
        context: Context,
        limit: Int = 8,
        minDateAddedSec: Long = 0L,
    ): List<MediaScreenshotCandidate> {
        val results = mutableListOf<MediaScreenshotCandidate>()
        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.DATE_MODIFIED)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            @Suppress("DEPRECATION")
            add(MediaStore.Images.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
                add(MediaStore.Images.Media.IS_PENDING)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val modifiedCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Images.Media.IS_PENDING)
                } else {
                    -1
                }
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)

                var inspected = 0
                while (cursor.moveToNext() && results.size < limit && inspected < 200) {
                    inspected++
                    // Skip rows still being flushed; caller debounces/retries once IS_PENDING flips 1 -> 0
                    if (pendingCol >= 0 && cursor.getInt(pendingCol) == 1) continue

                    val dateAddedSec = cursor.getLong(dateCol)
                    val dateModifiedSec = if (modifiedCol >= 0) cursor.getLong(modifiedCol) else 0L
                    val effectiveSec = maxOf(dateAddedSec, dateModifiedSec)
                    if (minDateAddedSec > 0L) {
                        if (effectiveSec < minDateAddedSec) {
                            // Keep a short safety margin before breaking in case DATE_MODIFIED updated after IS_PENDING
                            if (dateAddedSec < minDateAddedSec - 600L) break
                            continue
                        }
                    }

                    val name = cursor.getString(nameCol).orEmpty()
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                    val absDataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""

                    if (!isScreenshotCandidate(name, relPath, absDataPath, bucket)) continue

                    val mediaId = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    )
                    val safeName = name.ifBlank { "Screenshot_$mediaId.png" }
                    val safeRelPath = relPath.ifBlank {
                        val lowerAbs = absDataPath.lowercase(Locale.US)
                        if (lowerAbs.contains("dcim/screenshots")) "DCIM/Screenshots/" else "Pictures/Screenshots/"
                    }
                    val finalFilePath = absDataPath.ifBlank {
                        val root = runCatching { Environment.getExternalStorageDirectory() }.getOrNull()
                        if (root != null) {
                            File(File(root, safeRelPath.trimStart('/').trimEnd('/')), safeName).absolutePath
                        } else {
                            ""
                        }
                    }

                    results.add(
                        MediaScreenshotCandidate(
                            mediaId = "ms_$mediaId",
                            uri = uri,
                            displayName = safeName,
                            relativePath = safeRelPath,
                            sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L),
                            capturedAtMs = if (effectiveSec > 0L) effectiveSec * 1000L else System.currentTimeMillis(),
                            filePath = finalFilePath,
                        ),
                    )
                }
            }
        }
        return results
    }

    private fun mediaUriExists(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Images.Media._ID),
                null,
                null,
                null,
            )?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
    }
}

data class MediaScreenshotCandidate(
    val mediaId: String,
    val uri: Uri,
    val displayName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val capturedAtMs: Long,
    val filePath: String = "",
)
