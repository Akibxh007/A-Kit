package com.example.feature.drop.room

import android.app.Application
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class GroupRoomRole {
    IDLE,
    HOST,
    PEER,
}

data class GroupRoomMemberUi(
    val id: String,
    val name: String,
    val isBrowser: Boolean,
)

data class GroupRoomFileUi(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val sizeLabel: String,
    val senderLabel: String,
    val isImage: Boolean,
    val downloads: Int,
)

data class GroupRoomSnippetUi(
    val id: String,
    val text: String,
    val sender: String,
    val time: String,
)

data class GroupRoomTransferUi(
    val transferId: String,
    val fileName: String,
    val targetLabel: String,
    val progressFraction: Float,
    val speedLabel: String,
    val completed: Boolean,
    val failed: Boolean,
)

data class GroupRoomUiState(
    val role: GroupRoomRole = GroupRoomRole.IDLE,
    val roomCode: String = "",
    val roomName: String = "",
    val hostName: String = "",
    val hostUrl: String? = null,
    val allowMembersToSend: Boolean = true,
    val deviceCount: Int = 0,
    val members: List<GroupRoomMemberUi> = emptyList(),
    val files: List<GroupRoomFileUi> = emptyList(),
    val snippets: List<GroupRoomSnippetUi> = emptyList(),
    val activeTransfers: List<GroupRoomTransferUi> = emptyList(),
    val downloadingFileId: String? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
) {
    val qrPayload: String?
        get() {
            val url = hostUrl ?: return null
            return if (roomCode.isNotBlank()) {
                "akit://room?url=${Uri.encode(url)}&code=${Uri.encode(roomCode)}"
            } else {
                url
            }
        }
}

class GroupRoomViewModel(application: Application) : AndroidViewModel(application) {

    private val sessionManager = RoomSessionManager()
    private val roomServer = GroupRoomServer(application, sessionManager)
    private val peerId = "akit_${UUID.randomUUID().toString().replace("-", "").take(8)}"
    private val deviceDisplayName = resolveDeviceName()

    private var peerPollingJob: Job? = null
    private val _uiState = MutableStateFlow(GroupRoomUiState(hostName = deviceDisplayName))
    val uiState: StateFlow<GroupRoomUiState> = _uiState.asStateFlow()

    private val sessionListener = RoomSessionManager.SessionListener { snap ->
        if (_uiState.value.role != GroupRoomRole.HOST) return@SessionListener
        val url = NetworkUtils.buildBaseUrl(
            roomServer.hostIp ?: NetworkUtils.detectLocalHostIpv4(),
            roomServer.boundPort,
        )
        val members = snap.members.map {
            GroupRoomMemberUi(id = it.id, name = it.name, isBrowser = it.isBrowser)
        }
        val files = snap.files.map {
            GroupRoomFileUi(
                id = it.id,
                fileName = it.fileName,
                mimeType = it.mimeType,
                sizeBytes = it.sizeBytes,
                sizeLabel = NetworkUtils.formatBytes(it.sizeBytes),
                senderLabel = it.senderName,
                isImage = it.isImage(),
                downloads = it.downloadCount,
            )
        }
        val fmt = java.text.SimpleDateFormat("HH:mm", Locale.US)
        val snippets = snap.snippets.map {
            GroupRoomSnippetUi(
                id = it.id,
                text = it.text,
                sender = it.sender,
                time = fmt.format(java.util.Date(it.timestampMs)),
            )
        }
        val transfers = snap.transfers
            .filter { !it.completed || it.failed }
            .take(6)
            .map {
                GroupRoomTransferUi(
                    transferId = it.transferId,
                    fileName = it.fileName,
                    targetLabel = it.targetLabel,
                    progressFraction = it.progressFraction(),
                    speedLabel = NetworkUtils.formatSpeed(it.speedBytesPerSec),
                    completed = it.completed,
                    failed = it.failed,
                )
            }
        _uiState.update {
            it.copy(
                roomCode = snap.roomCode,
                roomName = snap.roomName,
                hostName = snap.hostName,
                hostUrl = url,
                allowMembersToSend = snap.allowMembersToSend,
                deviceCount = snap.totalDeviceCount(),
                members = members,
                files = files,
                snippets = snippets,
                activeTransfers = transfers,
            )
        }
    }

    init {
        sessionManager.addListener(sessionListener)
    }

    fun clearStatus() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun createRoom() {
        if (roomServer.isRunning) return
        disconnectPeerInternal()
        _uiState.update { it.copy(isBusy = true, statusMessage = null) }
        viewModelScope.launch(Dispatchers.IO) {
            roomServer.start(
                deviceDisplayName,
                "$deviceDisplayName Room",
                object : GroupRoomServer.Callback {
                    override fun onServerStarted(port: Int, roomCode: String, hostIp: String?) {
                        val url = NetworkUtils.buildBaseUrl(hostIp, port)
                        _uiState.update {
                            it.copy(
                                role = GroupRoomRole.HOST,
                                roomCode = roomCode,
                                roomName = "$deviceDisplayName Room",
                                hostName = deviceDisplayName,
                                hostUrl = url,
                                allowMembersToSend = true,
                                deviceCount = 1,
                                isBusy = false,
                                statusMessage = if (url != null) {
                                    "Room $roomCode live at $url"
                                } else {
                                    "Room $roomCode ready — connect to Wi-Fi or Hotspot"
                                },
                            )
                        }
                    }

                    override fun onServerStopped() {
                        _uiState.update {
                            GroupRoomUiState(hostName = deviceDisplayName, statusMessage = "Room closed & wiped")
                        }
                    }

                    override fun onServerError(message: String) {
                        _uiState.update {
                            it.copy(isBusy = false, statusMessage = message)
                        }
                    }
                },
            )
        }
    }

    fun refreshHostNetwork() {
        if (_uiState.value.role != GroupRoomRole.HOST) return
        viewModelScope.launch(Dispatchers.IO) {
            val ip = NetworkUtils.detectLocalHostIpv4()
            val url = NetworkUtils.buildBaseUrl(ip, roomServer.boundPort)
            _uiState.update { it.copy(hostUrl = url) }
        }
    }

    fun setAllowMembersToSend(allowed: Boolean) {
        if (_uiState.value.role == GroupRoomRole.HOST) {
            sessionManager.setAllowMembersToSend(allowed)
        }
    }

    fun closeRoom() {
        peerPollingJob?.cancel()
        peerPollingJob = null
        viewModelScope.launch(Dispatchers.IO) {
            roomServer.stop()
            sessionManager.closeAndWipe()
            _uiState.update {
                GroupRoomUiState(hostName = deviceDisplayName, statusMessage = "Room closed — temporary session cleared.")
            }
        }
    }

    fun sendFilesToAll(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val currentRole = _uiState.value.role
        if (currentRole == GroupRoomRole.HOST) {
            viewModelScope.launch(Dispatchers.IO) {
                var added = 0
                val resolver = getApplication<Application>().contentResolver
                for (uri in uris) {
                    runCatching {
                        var displayName = "Room_${System.currentTimeMillis()}"
                        var sizeBytes = 0L
                        resolver.query(uri, null, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0) {
                                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                                }
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    sizeBytes = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                        if (sizeBytes <= 0L) {
                            sizeBytes = runCatching {
                                resolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
                            }.getOrDefault(0L).coerceAtLeast(0L)
                        }
                        val mime = NetworkUtils.guessMimeType(displayName, resolver.getType(uri))
                        val offer = sessionManager.addFileOffer(
                            displayName, mime, sizeBytes, deviceDisplayName, "host", uri.toString(), false,
                        )
                        if (offer != null) added++
                    }
                }
                if (added > 0) {
                    _uiState.update {
                        it.copy(statusMessage = "Shared $added file(s) with everyone in the room.")
                    }
                }
            }
        } else if (currentRole == GroupRoomRole.PEER) {
            val targetUrl = _uiState.value.hostUrl ?: return
            viewModelScope.launch(Dispatchers.IO) {
                val resolver = getApplication<Application>().contentResolver
                var uploaded = 0
                for (uri in uris) {
                    runCatching {
                        var displayName = "Room_${System.currentTimeMillis()}"
                        var sizeBytes = -1L
                        resolver.query(uri, null, null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                                if (nameIdx >= 0) {
                                    cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let { displayName = it }
                                }
                                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                                    sizeBytes = cursor.getLong(sizeIdx)
                                }
                            }
                        }
                        val mime = NetworkUtils.guessMimeType(displayName, resolver.getType(uri))
                        resolver.openInputStream(uri)?.use { stream ->
                            val ok = GroupRoomClient.uploadFileStream(
                                targetUrl,
                                displayName,
                                mime,
                                sizeBytes,
                                peerId,
                                deviceDisplayName,
                                stream,
                            ) { bytes, total, speed ->
                                val frac = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                _uiState.update { s ->
                                    s.copy(
                                        activeTransfers = listOf(
                                            GroupRoomTransferUi(
                                                transferId = "peer_up",
                                                fileName = displayName,
                                                targetLabel = "Room",
                                                progressFraction = frac,
                                                speedLabel = NetworkUtils.formatSpeed(speed),
                                                completed = false,
                                                failed = false,
                                            ),
                                        ),
                                    )
                                }
                            }
                            if (ok) uploaded++
                        }
                    }
                }
                _uiState.update {
                    it.copy(
                        activeTransfers = emptyList(),
                        statusMessage = if (uploaded > 0) "Uploaded $uploaded file(s) to room." else "Upload blocked or failed.",
                    )
                }
            }
        }
    }

    fun sendSnippet(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        when (_uiState.value.role) {
            GroupRoomRole.HOST -> {
                sessionManager.addSnippet(text, deviceDisplayName)
            }
            GroupRoomRole.PEER -> {
                val url = _uiState.value.hostUrl ?: return
                viewModelScope.launch(Dispatchers.IO) {
                    val ok = runCatching { GroupRoomClient.sendSnippet(url, text, deviceDisplayName) }.getOrDefault(false)
                    if (!ok) {
                        _uiState.update { it.copy(statusMessage = "Could not send note to room.") }
                    }
                }
            }
            GroupRoomRole.IDLE -> Unit
        }
    }

    fun joinRoom(rawAddressOrQr: String, manualCode: String = "") {
        val normalizedUrl = NetworkUtils.normalizeRoomTargetUrl(rawAddressOrQr, GroupRoomServer.DEFAULT_PORT)
        if (normalizedUrl == null) {
            _uiState.update { it.copy(statusMessage = "Enter a valid host IP (e.g. 192.168.1.5:8088) or scan QR.") }
            return
        }
        val extractedCode = if (manualCode.isNotBlank()) {
            manualCode.trim().uppercase(Locale.US)
        } else {
            runCatching { Uri.parse(rawAddressOrQr.trim()).getQueryParameter("code").orEmpty() }.getOrDefault("")
        }
        if (roomServer.isRunning) roomServer.stop()
        _uiState.update { it.copy(isBusy = true, statusMessage = "Joining room at $normalizedUrl…") }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                GroupRoomClient.joinRoom(normalizedUrl, extractedCode, peerId, deviceDisplayName)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        role = GroupRoomRole.PEER,
                        hostUrl = normalizedUrl,
                        roomCode = extractedCode,
                        isBusy = false,
                        statusMessage = "Joined room at $normalizedUrl",
                    )
                }
                startPeerPolling(normalizedUrl)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        statusMessage = err.message ?: "Could not connect to room.",
                    )
                }
            }
        }
    }

    fun downloadRoomFile(file: GroupRoomFileUi) {
        val url = _uiState.value.hostUrl ?: return
        if (_uiState.value.downloadingFileId == file.id) return
        _uiState.update { it.copy(downloadingFileId = file.id) }
        viewModelScope.launch(Dispatchers.IO) {
            val saved = runCatching {
                val app = getApplication<Application>()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, file.fileName)
                        put(MediaStore.Downloads.MIME_TYPE, file.mimeType)
                        put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/A-Kit/Room")
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val uri = app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                        ?: return@runCatching false
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        GroupRoomClient.downloadFileStream(url, file.id, out) { bytes, total, speed ->
                            val frac = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                            _uiState.update { s ->
                                s.copy(
                                    activeTransfers = listOf(
                                        GroupRoomTransferUi(
                                            transferId = "peer_dl",
                                            fileName = file.fileName,
                                            targetLabel = "Downloads/A-Kit/Room",
                                            progressFraction = frac,
                                            speedLabel = NetworkUtils.formatSpeed(speed),
                                            completed = false,
                                            failed = false,
                                        ),
                                    ),
                                )
                            }
                        }
                    } ?: return@runCatching false
                    val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
                    app.contentResolver.update(uri, done, null, null)
                    true
                } else {
                    val dir = File(app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "A-Kit/Room")
                    dir.mkdirs()
                    val dest = File(dir, NetworkUtils.sanitizeFileName(file.fileName))
                    BufferedOutputStream(FileOutputStream(dest), ParallelStreamDispatcher.STREAM_BUFFER_BYTES).use { out ->
                        GroupRoomClient.downloadFileStream(url, file.id, out, null)
                    }
                    true
                }
            }.getOrDefault(false)

            _uiState.update {
                it.copy(
                    downloadingFileId = null,
                    activeTransfers = emptyList(),
                    statusMessage = if (saved) {
                        "Saved \"${file.fileName}\" to Downloads/A-Kit/Room."
                    } else {
                        "Failed to download \"${file.fileName}\"."
                    },
                )
            }
        }
    }

    private fun startPeerPolling(url: String) {
        peerPollingJob?.cancel()
        peerPollingJob = viewModelScope.launch(Dispatchers.IO) {
            var failures = 0
            while (isActive && _uiState.value.role == GroupRoomRole.PEER) {
                runCatching {
                    val raw = GroupRoomClient.fetchRoomInfo(url, peerId, deviceDisplayName)
                    val obj = JSONObject(raw)
                    val membersArr = obj.optJSONArray("members")
                    val members = buildList {
                        if (membersArr != null) {
                            for (i in 0 until membersArr.length()) {
                                val m = membersArr.optJSONObject(i) ?: continue
                                add(
                                    GroupRoomMemberUi(
                                        id = m.optString("id"),
                                        name = m.optString("name"),
                                        isBrowser = m.optBoolean("browser", false),
                                    ),
                                )
                            }
                        }
                    }
                    val filesArr = obj.optJSONArray("files")
                    val files = buildList {
                        if (filesArr != null) {
                            for (i in 0 until filesArr.length()) {
                                val f = filesArr.optJSONObject(i) ?: continue
                                add(
                                    GroupRoomFileUi(
                                        id = f.optString("id"),
                                        fileName = f.optString("fileName"),
                                        mimeType = f.optString("mimeType"),
                                        sizeBytes = f.optLong("sizeBytes"),
                                        sizeLabel = f.optString("sizeLabel"),
                                        senderLabel = f.optString("sourceLabel"),
                                        isImage = f.optBoolean("isImage", false),
                                        downloads = f.optInt("downloads", 0),
                                    ),
                                )
                            }
                        }
                    }
                    val snipsArr = obj.optJSONArray("snippets")
                    val snippets = buildList {
                        if (snipsArr != null) {
                            for (i in 0 until snipsArr.length()) {
                                val s = snipsArr.optJSONObject(i) ?: continue
                                add(
                                    GroupRoomSnippetUi(
                                        id = s.optString("id"),
                                        text = s.optString("text"),
                                        sender = s.optString("sender"),
                                        time = s.optString("time"),
                                    ),
                                )
                            }
                        }
                    }
                    failures = 0
                    _uiState.update {
                        it.copy(
                            roomCode = obj.optString("roomCode", it.roomCode),
                            roomName = obj.optString("roomName", "Group Room"),
                            hostName = obj.optString("hostName", "Host"),
                            allowMembersToSend = obj.optBoolean("allowMembersToSend", true),
                            deviceCount = obj.optInt("deviceCount", 1),
                            members = members,
                            files = files,
                            snippets = snippets,
                        )
                    }
                }.onFailure {
                    failures++
                    if (failures >= 4) {
                        _uiState.update {
                            GroupRoomUiState(
                                hostName = deviceDisplayName,
                                statusMessage = "Host closed the room or left the Wi-Fi network.",
                            )
                        }
                        return@launch
                    }
                }
                delay(2_000L)
            }
        }
    }

    private fun disconnectPeerInternal() {
        peerPollingJob?.cancel()
        peerPollingJob = null
    }

    private fun resolveDeviceName(): String {
        val mfr = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(mfr, ignoreCase = true)) model else "$mfr $model".trim()
            .ifBlank { "Android Device" }
    }

    override fun onCleared() {
        sessionManager.removeListener(sessionListener)
        peerPollingJob?.cancel()
        roomServer.stop()
        super.onCleared()
    }
}
