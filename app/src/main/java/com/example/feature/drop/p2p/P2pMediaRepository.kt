package com.example.feature.drop.p2p

import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.LruCache
import android.util.Size
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PreparedOutgoingFile(
    val stream: InputStream,
    val exactSizeBytes: Long,
    val tempFileToDelete: File? = null,
)

data class SavedIncomingFile(
    val uri: Uri,
    val localPath: String?,
    val displayName: String,
)

/**
 * Offline MediaStore & PackageManager repository for Fast P2P.
 * - Zero cloud/Play Services deps.
 * - LRU bitmap caching for app icons & media thumbnails.
 * - Handles Split APK bundling into `.apks` (STORE method for instant packaging & exact length).
 * - Saves incoming files straight to public `Download/A-Kit/` via `MediaStore.Downloads` (API 29+).
 */
object P2pMediaRepository {

    private const val THUMB_CACHE_MAX_BYTES = 18 * 1024 * 1024 // 18 MB LRU cache
    private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "apks", "xapk", "iso")
    private val DOC_EXTS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml", "epub")
    private val APK_EXTS = setOf("apk", "apks", "xapk")

    private val bitmapCache = object : LruCache<String, Bitmap>(THUMB_CACHE_MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    suspend fun loadInstalledApps(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val apps = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getInstalledApplications(0)
            }
        }.getOrDefault(emptyList())

        apps.asSequence()
            .filter { info ->
                val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                val isUpdatedSystem = (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
                !isSystem || isUpdatedSystem
            }
            .mapNotNull { info ->
                val sourceDir = info.sourceDir ?: return@mapNotNull null
                val baseFile = File(sourceDir)
                if (!baseFile.exists()) return@mapNotNull null
                val splitDirs = info.splitSourceDirs?.filter { File(it).exists() }.orEmpty()
                val totalBytes = baseFile.length() + splitDirs.sumOf { File(it).length() }
                val label = runCatching { pm.getApplicationLabel(info).toString() }
                    .getOrDefault(info.packageName)
                val pkgInfo = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(0L))
                    } else {
                        @Suppress("DEPRECATION")
                        pm.getPackageInfo(info.packageName, 0)
                    }
                }.getOrNull()
                val version = pkgInfo?.versionName ?: "1.0"
                val lastUpdate = pkgInfo?.lastUpdateTime?.div(1000L) ?: (baseFile.lastModified() / 1000L)
                P2pSelectableItem(
                    id = "app:${info.packageName}",
                    name = label,
                    category = P2pCategory.APPS,
                    sizeBytes = totalBytes,
                    mimeType = if (splitDirs.isNotEmpty()) {
                        "application/octet-stream"
                    } else {
                        "application/vnd.android.package-archive"
                    },
                    filePath = sourceDir,
                    packageName = info.packageName,
                    versionName = version,
                    isSplitApk = splitDirs.isNotEmpty(),
                    splitSourceDirs = splitDirs,
                    subtitle = "v$version • ${if (splitDirs.isNotEmpty()) "Split APK (${splitDirs.size + 1})" else "Single APK"}",
                    dateModifiedSec = lastUpdate,
                )
            }
            .sortedBy { it.name.lowercase(Locale.US) }
            .toList()
    }

    suspend fun loadApkFiles(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        queryFilesInternal(context, onlyApks = true)
    }

    suspend fun loadPhotos(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATE_MODIFIED,
        )
        val result = ArrayList<P2pSelectableItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                while (cursor.moveToNext() && result.size < 2500) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val name = cursor.getString(nameCol) ?: "Photo_$id.jpg"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    val mime = cursor.getString(mimeCol) ?: "image/jpeg"
                    val bucket = cursor.getString(bucketCol) ?: "Gallery"
                    val dateSec = cursor.getLong(dateCol)
                    result.add(
                        P2pSelectableItem(
                            id = "photo:$id",
                            name = name,
                            category = P2pCategory.PHOTOS,
                            sizeBytes = size,
                            mimeType = mime,
                            uriString = uri.toString(),
                            bucketName = bucket,
                            dateModifiedSec = dateSec,
                        ),
                    )
                }
            }
        }
        result
    }

    suspend fun loadVideos(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.DATE_MODIFIED,
        )
        val result = ArrayList<P2pSelectableItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val bucketCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                while (cursor.moveToNext() && result.size < 1200) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val name = cursor.getString(nameCol) ?: "Video_$id.mp4"
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    val mime = cursor.getString(mimeCol) ?: "video/mp4"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val bucket = cursor.getString(bucketCol) ?: "Videos"
                    val dateSec = cursor.getLong(dateCol)
                    result.add(
                        P2pSelectableItem(
                            id = "video:$id",
                            name = name,
                            category = P2pCategory.VIDEOS,
                            sizeBytes = size,
                            mimeType = mime,
                            uriString = uri.toString(),
                            durationMs = duration,
                            bucketName = bucket,
                            dateModifiedSec = dateSec,
                        ),
                    )
                }
            }
        }
        result
    }

    suspend fun loadAudio(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_MODIFIED,
        )
        val result = ArrayList<P2pSelectableItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                while (cursor.moveToNext() && result.size < 1500) {
                    val id = cursor.getLong(idCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val displayName = cursor.getString(nameCol) ?: "Audio_$id.mp3"
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: displayName
                    val artist = cursor.getString(artistCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    val album = cursor.getString(albumCol)?.takeIf { it.isNotBlank() && it != "<unknown>" }
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    val mime = cursor.getString(mimeCol) ?: "audio/mpeg"
                    val duration = cursor.getLong(durCol).coerceAtLeast(0L)
                    val dateSec = cursor.getLong(dateCol)
                    val sub = listOfNotNull(artist, album).joinToString(" • ").ifBlank { "Audio track" }
                    result.add(
                        P2pSelectableItem(
                            id = "audio:$id",
                            name = displayName,
                            category = P2pCategory.AUDIO,
                            sizeBytes = size,
                            mimeType = mime,
                            uriString = uri.toString(),
                            durationMs = duration,
                            subtitle = "$title • $sub",
                            dateModifiedSec = dateSec,
                        ),
                    )
                }
            }
        }
        result
    }

    suspend fun loadFiles(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        queryFilesInternal(context, onlyApks = false)
    }

    private fun queryFilesInternal(context: Context, onlyApks: Boolean): List<P2pSelectableItem> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Files.getContentUri("external")
        }
        val projection = buildList {
            add(MediaStore.Files.FileColumns._ID)
            add(MediaStore.Files.FileColumns.DISPLAY_NAME)
            add(MediaStore.Files.FileColumns.SIZE)
            add(MediaStore.Files.FileColumns.MIME_TYPE)
            add(MediaStore.Files.FileColumns.DATE_MODIFIED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Files.FileColumns.RELATIVE_PATH)
            }
        }.toTypedArray()

        val result = ArrayList<P2pSelectableItem>()
        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                "${MediaStore.Files.FileColumns.SIZE} > 0",
                null,
                "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC",
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
                val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
                } else {
                    -1
                }
                while (cursor.moveToNext() && result.size < 1200) {
                    val name = cursor.getString(nameCol) ?: continue
                    val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                    val isApk = ext in APK_EXTS
                    if (onlyApks && !isApk) continue
                    if (!onlyApks) {
                        val isRelevant = ext in DOC_EXTS || ext in ARCHIVE_EXTS || isApk
                        val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty() else ""
                        val inDownloads = relPath.contains("Download", ignoreCase = true) ||
                            relPath.contains("Document", ignoreCase = true)
                        if (!isRelevant && !inDownloads) continue
                    }
                    val id = cursor.getLong(idCol)
                    val size = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    if (size <= 0L) continue
                    val mime = cursor.getString(mimeCol)
                        ?: guessMimeType(name)
                    val dateSec = cursor.getLong(dateCol)
                    val relPath = if (relCol >= 0) cursor.getString(relCol).orEmpty().trimEnd('/') else "Storage"
                    val uri = ContentUris.withAppendedId(collection, id)
                    val bucket = when {
                        isApk -> "APK"
                        ext in ARCHIVE_EXTS -> "Archives"
                        relPath.contains("Download", ignoreCase = true) -> "Downloads"
                        ext in DOC_EXTS || relPath.contains("Document", ignoreCase = true) -> "Documents"
                        else -> relPath.substringAfterLast('/').ifBlank { "Files" }
                    }
                    result.add(
                        P2pSelectableItem(
                            id = "file:$id",
                            name = name,
                            category = if (onlyApks) P2pCategory.APPS else P2pCategory.FILES,
                            sizeBytes = size,
                            mimeType = if (ext == "apk") "application/vnd.android.package-archive" else mime,
                            uriString = uri.toString(),
                            bucketName = bucket,
                            subtitle = relPath.ifBlank { bucket },
                            dateModifiedSec = dateSec,
                            isApkPackage = isApk,
                        ),
                    )
                }
            }
        }
        return result
    }

    suspend fun loadRecentItems(context: Context): List<P2pSelectableItem> = withContext(Dispatchers.IO) {
        val photos = loadPhotos(context).take(8)
        val videos = loadVideos(context).take(6)
        val files = loadFiles(context).take(6)
        (photos + videos + files)
            .sortedByDescending { it.dateModifiedSec }
            .take(16)
    }

    fun itemFromSafUri(context: Context, uri: Uri): P2pSelectableItem? {
        return runCatching {
            val resolver = context.contentResolver
            var name = "SharedFile_${System.currentTimeMillis()}"
            var size = 0L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nIdx >= 0) cursor.getString(nIdx)?.takeIf { it.isNotBlank() }?.let { name = it }
                        if (sIdx >= 0 && !cursor.isNull(sIdx)) size = cursor.getLong(sIdx).coerceAtLeast(0L)
                    }
                }
            val mime = resolver.getType(uri) ?: guessMimeType(name)
            val category = when {
                mime.startsWith("image/") -> P2pCategory.PHOTOS
                mime.startsWith("video/") -> P2pCategory.VIDEOS
                mime.startsWith("audio/") -> P2pCategory.AUDIO
                name.endsWith(".apk", true) -> P2pCategory.APPS
                else -> P2pCategory.FILES
            }
            P2pSelectableItem(
                id = "saf:$uri",
                name = name,
                category = category,
                sizeBytes = size,
                mimeType = mime,
                uriString = uri.toString(),
                subtitle = "Picked via Storage",
                dateModifiedSec = System.currentTimeMillis() / 1000L,
                isApkPackage = name.endsWith(".apk", true),
            )
        }.getOrNull()
    }

    suspend fun loadThumbnail(context: Context, item: P2pSelectableItem): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = item.id
        bitmapCache.get(cacheKey)?.let { return@withContext it }

        val bitmap = when {
            !item.packageName.isNullOrBlank() -> {
                runCatching {
                    val drawable = context.packageManager.getApplicationIcon(item.packageName)
                    drawableToBitmap(drawable, 128)
                }.getOrNull()
            }
            !item.uriString.isNullOrBlank() && (item.category == P2pCategory.PHOTOS || item.category == P2pCategory.VIDEOS) -> {
                val uri = Uri.parse(item.uriString)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        context.contentResolver.loadThumbnail(uri, Size(240, 240), null)
                    } else {
                        val id = ContentUris.parseId(uri)
                        if (item.category == P2pCategory.PHOTOS) {
                            @Suppress("DEPRECATION")
                            MediaStore.Images.Thumbnails.getThumbnail(
                                context.contentResolver,
                                id,
                                MediaStore.Images.Thumbnails.MINI_KIND,
                                null,
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            MediaStore.Video.Thumbnails.getThumbnail(
                                context.contentResolver,
                                id,
                                MediaStore.Video.Thumbnails.MINI_KIND,
                                null,
                            )
                        }
                    }
                }.getOrNull()
            }
            else -> null
        }

        if (bitmap != null) {
            bitmapCache.put(cacheKey, bitmap)
        }
        bitmap
    }

    /**
     * Opens a stream with exact byte length for the Raw TCP streaming engine.
     * Split APKs are automatically bundled into a temporary uncompressed `.apks` ZIP
     * (`Deflater.NO_COMPRESSION` / `STORED`) in `cacheDir/p2p_temp` so exact length is known
     * and cleaned up immediately after transfer.
     */
    fun prepareOutgoingFile(context: Context, item: P2pSelectableItem): PreparedOutgoingFile? {
        // 1. Split APK -> bundle base.apk + all split*.apk into .apks
        if (item.isSplitApk && !item.filePath.isNullOrBlank() && item.splitSourceDirs.isNotEmpty()) {
            val baseFile = File(item.filePath)
            val allFiles = buildList {
                if (baseFile.exists()) add(baseFile)
                item.splitSourceDirs.map { File(it) }.filter { it.exists() }.forEach { add(it) }
            }
            if (allFiles.isEmpty()) return null
            val tempDir = File(context.cacheDir, "p2p_temp").apply { mkdirs() }
            val tempZip = File(tempDir, "split_${System.currentTimeMillis()}_${sanitizeFileName(item.transferFileName)}")
            return runCatching {
                ZipOutputStream(BufferedOutputStream(FileOutputStream(tempZip), 256 * 1024)).use { zos ->
                    zos.setLevel(Deflater.NO_COMPRESSION)
                    val buf = ByteArray(256 * 1024)
                    allFiles.forEachIndexed { idx, srcFile ->
                        val entryName = if (idx == 0) "base.apk" else srcFile.name
                        val crc = CRC32()
                        BufferedInputStream(FileInputStream(srcFile), 256 * 1024).use { fin ->
                            while (true) {
                                val r = fin.read(buf)
                                if (r <= 0) break
                                crc.update(buf, 0, r)
                            }
                        }
                        val entry = ZipEntry(entryName).apply {
                            method = ZipEntry.STORED
                            size = srcFile.length()
                            compressedSize = srcFile.length()
                            this.crc = crc.value
                        }
                        zos.putNextEntry(entry)
                        BufferedInputStream(FileInputStream(srcFile), 256 * 1024).use { fin ->
                            while (true) {
                                val r = fin.read(buf)
                                if (r <= 0) break
                                zos.write(buf, 0, r)
                            }
                        }
                        zos.closeEntry()
                    }
                }
                PreparedOutgoingFile(
                    stream = BufferedInputStream(FileInputStream(tempZip), 256 * 1024),
                    exactSizeBytes = tempZip.length(),
                    tempFileToDelete = tempZip,
                )
            }.onFailure {
                runCatching { tempZip.delete() }
            }.getOrNull()
        }

        // 2. Direct file path (single installed APK)
        if (!item.filePath.isNullOrBlank()) {
            val file = File(item.filePath)
            if (file.exists() && file.canRead()) {
                return runCatching {
                    PreparedOutgoingFile(
                        stream = BufferedInputStream(FileInputStream(file), 256 * 1024),
                        exactSizeBytes = file.length(),
                    )
                }.getOrNull()
            }
        }

        // 3. Content URI (MediaStore / SAF)
        val uriStr = item.uriString ?: return null
        val uri = Uri.parse(uriStr)
        val resolver = context.contentResolver
        val exactSize = if (item.sizeBytes > 0L) {
            item.sizeBytes
        } else {
            runCatching {
                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            }.getOrNull()?.takeIf { it > 0L } ?: 0L
        }
        val stream = runCatching { resolver.openInputStream(uri) }.getOrNull() ?: return null
        return PreparedOutgoingFile(
            stream = BufferedInputStream(stream, 256 * 1024),
            exactSizeBytes = exactSize,
        )
    }

    /**
     * Reserves a writable destination directly inside public `Download/A-Kit/` using
     * `MediaStore.Downloads` with `IS_PENDING = 1` on API 29+ (so files stay invisible while
     * streaming and pop immediately into Gallery/Files upon completion).
     */
    fun createIncomingDestination(
        context: Context,
        rawFileName: String,
        mimeType: String,
    ): IncomingDestinationHandle? {
        val safeName = sanitizeFileName(rawFileName).let { name ->
            if (!name.contains('.') && rawFileName.contains('.')) {
                val ext = rawFileName.substringAfterLast('.', "").take(8)
                "$name.$ext"
            } else {
                rawFileName.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { name }
            }
        }
        val effectiveMime = guessMimeType(safeName).takeIf { mimeType.isBlank() || mimeType == "application/octet-stream" }
            ?: mimeType

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, effectiveMime)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/A-Kit")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = runCatching {
                resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            }.getOrNull() ?: return null
            val out = runCatching { resolver.openOutputStream(uri, "w") }.getOrNull()
            if (out == null) {
                runCatching { resolver.delete(uri, null, null) }
                return null
            }
            return IncomingDestinationHandle(
                resolver = resolver,
                mediaStoreUri = uri,
                legacyFile = null,
                outputStream = BufferedOutputStream(out, 256 * 1024),
                displayName = safeName,
                context = context.applicationContext,
            )
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "A-Kit")
            if (!dir.exists()) dir.mkdirs()
            val target = uniqueFile(dir, safeName)
            val out = runCatching { FileOutputStream(target) }.getOrNull() ?: return null
            return IncomingDestinationHandle(
                resolver = context.contentResolver,
                mediaStoreUri = null,
                legacyFile = target,
                outputStream = BufferedOutputStream(out, 256 * 1024),
                displayName = target.name,
                context = context.applicationContext,
            )
        }
    }

    private fun uniqueFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val base = fileName.substringBeforeLast('.')
        val ext = fileName.substringAfterLast('.', "")
        var i = 1
        while (candidate.exists() && i < 1000) {
            candidate = File(dir, if (ext.isNotEmpty()) "${base}_$i.$ext" else "${base}_$i")
            i++
        }
        return candidate
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext == "apk") return "application/vnd.android.package-archive"
        if (ext == "apks" || ext == "xapk") return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}

class IncomingDestinationHandle(
    private val resolver: ContentResolver,
    private val mediaStoreUri: Uri?,
    private val legacyFile: File?,
    val outputStream: OutputStream,
    val displayName: String,
    private val context: Context,
) {
    fun commit(): SavedIncomingFile {
        runCatching { outputStream.flush() }
        runCatching { outputStream.close() }
        val msUri = mediaStoreUri
        if (msUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            runCatching { resolver.update(msUri, done, null, null) }
            return SavedIncomingFile(
                uri = msUri,
                localPath = "${Environment.DIRECTORY_DOWNLOADS}/A-Kit/$displayName",
                displayName = displayName,
            )
        }
        val file = requireNotNull(legacyFile) { "Legacy file missing" }
        val fpUri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }.getOrElse { Uri.fromFile(file) }
        return SavedIncomingFile(
            uri = fpUri,
            localPath = file.absolutePath,
            displayName = displayName,
        )
    }

    fun abort() {
        runCatching { outputStream.close() }
        val msUri = mediaStoreUri
        if (msUri != null) {
            runCatching { resolver.delete(msUri, null, null) }
        }
        val file = legacyFile
        if (file != null) {
            runCatching { file.delete() }
        }
    }
}
