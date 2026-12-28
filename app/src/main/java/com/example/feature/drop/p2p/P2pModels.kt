package com.example.feature.drop.p2p

import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.util.Locale

enum class DropTabMode {
    FAST_P2P,
    WEB_PC_DROP,
    GROUP_ROOM,
}

enum class P2pScreenRoute {
    HOME,
    PICKER,
    CONNECT_RECEIVER,
    CONNECT_SENDER,
    TRANSFER,
}

enum class P2pHomeTab {
    SHARE,
    HISTORY,
}

enum class P2pCategory(val label: String) {
    APPS("Apps"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    AUDIO("Audio"),
    FILES("Files"),
}

enum class P2pAppsSubTab(val label: String) {
    INSTALLED("Installed"),
    APK_FILES("APK Packages"),
}

enum class P2pPhotosSubTab(val label: String) {
    PHOTOS("Photos"),
    ALBUMS("Albums"),
}

enum class P2pFilesSubFilter(val label: String) {
    ALL("All"),
    DOWNLOADS("Downloads"),
    DOCUMENTS("Documents"),
    ARCHIVES("Archives"),
}

enum class P2pDirection {
    SENT,
    RECEIVED,
}

enum class P2pItemStatus {
    QUEUED,
    TRANSFERRING,
    COMPLETED,
    FAILED,
    CANCELLED,
}

enum class P2pDiscoverySource {
    NSD,
    WIFI_DIRECT,
}

@Immutable
data class P2pSelectableItem(
    val id: String,
    val name: String,
    val category: P2pCategory,
    val sizeBytes: Long,
    val mimeType: String,
    val uriString: String? = null,
    val filePath: String? = null,
    val packageName: String? = null,
    val versionName: String? = null,
    val isSplitApk: Boolean = false,
    val splitSourceDirs: List<String> = emptyList(),
    val durationMs: Long = 0L,
    val subtitle: String? = null,
    val bucketName: String? = null,
    val dateModifiedSec: Long = 0L,
    val isApkPackage: Boolean = false,
) {
    val displaySize: String
        get() = formatP2pBytes(sizeBytes)

    val transferFileName: String
        get() {
            if (isSplitApk && !packageName.isNullOrBlank()) {
                val safeName = sanitizeFileName(name)
                val safeVer = sanitizeFileName(versionName.orEmpty().ifBlank { "1.0" })
                return "${safeName}_v${safeVer}.apks"
            }
            if (!packageName.isNullOrBlank() && !name.endsWith(".apk", ignoreCase = true)) {
                val safeName = sanitizeFileName(name)
                val safeVer = sanitizeFileName(versionName.orEmpty().ifBlank { "1.0" })
                return "${safeName}_v${safeVer}.apk"
            }
            return name
        }
}

@Immutable
data class P2pQrPayload(
    val version: Int = 1,
    val ssid: String? = null,
    val password: String? = null,
    val ip: String,
    val port: Int,
    val deviceName: String,
) {
    val hasWifiCredentials: Boolean
        get() = !ssid.isNullOrBlank()

    fun encodeCompactJson(): String {
        return JSONObject().apply {
            put("v", version)
            if (!ssid.isNullOrBlank()) put("s", ssid)
            if (!password.isNullOrEmpty()) put("p", password)
            put("ip", ip)
            put("pt", port)
            put("n", deviceName)
        }.toString()
    }

    companion object {
        fun decode(raw: String): P2pQrPayload? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            // Primary Fast P2P compact JSON format
            if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
                return runCatching {
                    val obj = JSONObject(trimmed)
                    val ip = obj.optString("ip", "").trim()
                    val port = obj.optInt("pt", DEFAULT_P2P_PORT)
                    if (ip.isBlank() || port !in 1..65535) return null
                    P2pQrPayload(
                        version = obj.optInt("v", 1),
                        ssid = obj.optString("s", "").takeIf { it.isNotBlank() },
                        password = obj.optString("p", "").takeIf { it.isNotEmpty() },
                        ip = ip,
                        port = port,
                        deviceName = obj.optString("n", "A-Kit Device").ifBlank { "A-Kit Device" },
                    )
                }.getOrNull()
            }

            // Fallback: bare IPv4:port manual input
            val cleaned = trimmed.removePrefix("tcp://").removePrefix("http://").removePrefix("https://")
            val host = cleaned.substringBefore(':').trim()
            val portStr = cleaned.substringAfter(':', "").trim()
            if (host.matches(Regex("""\d{1,3}(\.\d{1,3}){3}"""))) {
                val port = portStr.toIntOrNull()?.takeIf { it in 1..65535 } ?: DEFAULT_P2P_PORT
                return P2pQrPayload(
                    version = 1,
                    ip = host,
                    port = port,
                    deviceName = host,
                )
            }
            return null
        }

        const val DEFAULT_P2P_PORT = 48321
    }
}

@Immutable
data class P2pDiscoveredPeer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val source: P2pDiscoverySource,
)

@Immutable
data class P2pTransferItemState(
    val id: String,
    val name: String,
    val mimeType: String,
    val category: P2pCategory,
    val totalBytes: Long,
    val transferredBytes: Long = 0L,
    val status: P2pItemStatus = P2pItemStatus.QUEUED,
    val direction: P2pDirection = P2pDirection.SENT,
    val savedUriString: String? = null,
    val savedPath: String? = null,
    val error: String? = null,
    val batchId: String = "",
    val sessionItemId: String = if (batchId.isNotEmpty()) "${batchId}_${id}" else id,
    val isTextSnippet: Boolean = false,
    val textContent: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
) {
    val progress: Float
        get() = if (totalBytes > 0L) {
            (transferredBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else if (status == P2pItemStatus.COMPLETED) {
            1f
        } else {
            0f
        }

    val isSplitApks: Boolean
        get() = !isTextSnippet && (name.endsWith(".apks", ignoreCase = true) || name.endsWith(".xapk", ignoreCase = true))

    val isApk: Boolean
        get() = !isTextSnippet && (
            name.endsWith(".apk", ignoreCase = true) ||
                isSplitApks ||
                mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)
            )
}

@Immutable
data class P2pHistoryRecord(
    val id: String,
    val name: String,
    val sizeBytes: Long,
    val mimeType: String,
    val category: P2pCategory,
    val direction: P2pDirection,
    val peerName: String,
    val timestampMs: Long,
    val uriString: String? = null,
    val localPath: String? = null,
    val isTextSnippet: Boolean = false,
    val textContent: String? = null,
) {
    val isSplitApks: Boolean
        get() = !isTextSnippet && (name.endsWith(".apks", ignoreCase = true) || name.endsWith(".xapk", ignoreCase = true))

    val isApk: Boolean
        get() = !isTextSnippet && (
            name.endsWith(".apk", ignoreCase = true) ||
                isSplitApks ||
                mimeType.equals("application/vnd.android.package-archive", ignoreCase = true)
            )
}

@Immutable
data class P2pSessionSnapshot(
    val isActive: Boolean = false,
    val isHost: Boolean = false,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val isHotspotStarting: Boolean = false,
    val isHotspotActive: Boolean = false,
    val isHotspot5Ghz: Boolean = false,
    val hotspotSsid: String? = null,
    val hotspotPassword: String? = null,
    val localIp: String? = null,
    val serverPort: Int = P2pQrPayload.DEFAULT_P2P_PORT,
    val peerName: String = "A-Kit Device",
    val deviceName: String = "Android Device",
    val connectionModeLabel: String = "Offline Direct Wi-Fi",
    val statusText: String = "Ready for high-speed offline transfer",
    val errorBanner: String? = null,
    val showWifiFallback: Boolean = false,
    val fallbackWifiSsid: String? = null,
    val fallbackWifiPassword: String? = null,
    val discoveredPeers: List<P2pDiscoveredPeer> = emptyList(),
    val transferItems: List<P2pTransferItemState> = emptyList(),
    val activeBatchId: String = "",
    val activeBatchDirection: P2pDirection = P2pDirection.SENT,
    val prependNonce: Int = 0,
    val overallTransferredBytes: Long = 0L,
    val overallTotalBytes: Long = 0L,
    val speedBytesPerSec: Float = 0f,
    val etaSeconds: Long = -1L,
    val isTransferInProgress: Boolean = false,
    val hasCompletedBatch: Boolean = false,
) {
    val qrPayload: P2pQrPayload?
        get() {
            val ip = localIp?.takeIf { it.isNotBlank() } ?: return null
            return P2pQrPayload(
                version = 1,
                ssid = hotspotSsid,
                password = hotspotPassword,
                ip = ip,
                port = serverPort,
                deviceName = deviceName,
            )
        }

    val overallProgress: Float
        get() = if (overallTotalBytes > 0L) {
            (overallTransferredBytes.toFloat() / overallTotalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

fun formatP2pBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        bytes < 1024L -> "$bytes B"
        kb < 1024.0 -> String.format(Locale.US, "%.1f KB", kb)
        mb < 1024.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.2f GB", gb)
    }
}

fun formatP2pSpeed(bytesPerSec: Float): String {
    if (bytesPerSec <= 0f) return "0.0 MB/s"
    val mb = bytesPerSec / (1024f * 1024f)
    val kb = bytesPerSec / 1024f
    return if (mb >= 1f) {
        String.format(Locale.US, "%.1f MB/s", mb)
    } else {
        String.format(Locale.US, "%.0f KB/s", kb)
    }
}

fun formatP2pEta(seconds: Long): String {
    if (seconds < 0L) return "—"
    if (seconds < 60L) return "${seconds}s left"
    val m = seconds / 60L
    val s = seconds % 60L
    return "${m}m ${s}s left"
}

fun formatP2pDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}

fun sanitizeFileName(raw: String): String {
    val cleaned = raw
        .replace(Regex("""[\\/:*?"<>|]"""), "_")
        .replace(Regex("""\s+"""), "_")
        .trim('_', '.', ' ')
    return cleaned.ifBlank { "item_${System.currentTimeMillis()}" }.take(120)
}
