package com.example.feature.drop.p2p

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import com.example.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

/**
 * Holds items/text passed from Android's system Share Sheet (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
 * so `MainActivity` -> `DropScreen` -> `FastP2pScreen` can immediately pre-load and share them.
 */
data class P2pPendingSharePayload(
    val id: Long,
    val items: List<P2pSelectableItem> = emptyList(),
    val text: String? = null,
)

object P2pPendingShareStore {
    private val seq = AtomicLong(1L)
    private val _pending = MutableStateFlow<P2pPendingSharePayload?>(null)
    val pending: StateFlow<P2pPendingSharePayload?> = _pending.asStateFlow()

    fun publish(items: List<P2pSelectableItem>, text: String?) {
        val cleanText = text?.trim()?.takeIf { it.isNotEmpty() }
        if (items.isEmpty() && cleanText == null) return
        _pending.value = P2pPendingSharePayload(
            id = seq.getAndIncrement(),
            items = items,
            text = cleanText,
        )
    }

    fun consume(id: Long): P2pPendingSharePayload? {
        val current = _pending.value ?: return null
        if (current.id != id) return null
        _pending.value = null
        return current
    }
}

/**
 * Lightweight, exported receiver Activity for Android's Share Sheet (`ACTION_SEND` & `ACTION_SEND_MULTIPLE`).
 * Extracts content URIs / ClipData / shared text safely without requiring broad storage permissions,
 * preserves read URI grants, publishes to [P2pPendingShareStore], and routes straight into Fast P2P.
 */
class P2pShareIntentActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingShare(intent)
        finish()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShare(intent)
        finish()
    }

    private fun handleIncomingShare(incoming: Intent?) {
        if (incoming == null) return
        val action = incoming.action
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val uris = LinkedHashSet<Uri>()
        if (action == Intent.ACTION_SEND) {
            extractSingleStreamUri(incoming)?.let { uris.add(it) }
        } else {
            extractMultipleStreamUris(incoming).forEach { uris.add(it) }
        }
        incoming.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }

        val items = uris.mapNotNull { uri -> buildSelectableFromUri(uri, incoming.type) }
        val sharedText = incoming.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            ?.takeIf { it.isNotBlank() }

        if (items.isEmpty() && sharedText == null) return

        P2pPendingShareStore.publish(items = items, text = sharedText)

        val mainIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            putExtra(MainActivity.EXTRA_OPEN_FAST_P2P_SHARE, true)
            if (uris.isNotEmpty()) {
                val clip = android.content.ClipData.newRawUri("shared_p2p_items", uris.first())
                uris.drop(1).forEach { clip.addItem(android.content.ClipData.Item(it)) }
                clipData = clip
            }
        }
        runCatching { startActivity(mainIntent) }
    }

    @Suppress("DEPRECATION")
    private fun extractSingleStreamUri(intent: Intent): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }
    }

    @Suppress("DEPRECATION")
    private fun extractMultipleStreamUris(intent: Intent): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
        }
    }

    private fun buildSelectableFromUri(uri: Uri, fallbackMime: String?): P2pSelectableItem? {
        return runCatching {
            val resolver = contentResolver
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                runCatching {
                    resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "shared_file"
            var sizeBytes = 0L
            runCatching {
                resolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            val queried = cursor.getString(nameIdx)
                            if (!queried.isNullOrBlank()) displayName = queried
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            sizeBytes = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                        }
                    }
                }
            }
            if (sizeBytes <= 0L) {
                runCatching {
                    resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        if (afd.length > 0L) sizeBytes = afd.length
                    }
                }
            }
            val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: fallbackMime?.takeIf { it.isNotBlank() && !it.contains('*') }
                ?: "application/octet-stream"
            val category = when {
                displayName.endsWith(".apk", true) ||
                    displayName.endsWith(".apks", true) ||
                    displayName.endsWith(".xapk", true) ||
                    mime.equals("application/vnd.android.package-archive", true) -> P2pCategory.APPS
                mime.startsWith("image/") -> P2pCategory.PHOTOS
                mime.startsWith("video/") -> P2pCategory.VIDEOS
                mime.startsWith("audio/") -> P2pCategory.AUDIO
                else -> P2pCategory.FILES
            }
            P2pSelectableItem(
                id = "share_${uri.toString().hashCode()}_${displayName.hashCode()}",
                name = displayName,
                category = category,
                sizeBytes = sizeBytes,
                mimeType = mime,
                uriString = uri.toString(),
                isApkPackage = category == P2pCategory.APPS,
            )
        }.getOrNull()
    }
}
