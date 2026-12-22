package com.example.feature.drop.p2p

import android.content.Context
import android.os.Build
import com.example.core.AKitCoroutineGuards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * App-scoped Fast P2P Session Coordinator so active TCP transfers survive screen lock,
 * tab switches, and configuration changes while keeping zero background footprint when idle.
 */
object P2pSessionManager {

    private val scope = AKitCoroutineGuards.safeScope(Dispatchers.IO, "P2pSessionManager")

    private val _sessionState = MutableStateFlow(
        P2pSessionSnapshot(deviceName = resolveDeviceName()),
    )
    val sessionState: StateFlow<P2pSessionSnapshot> = _sessionState.asStateFlow()

    private val _history = MutableStateFlow<List<P2pHistoryRecord>>(emptyList())
    val history: StateFlow<List<P2pHistoryRecord>> = _history.asStateFlow()

    private var engine: P2pProtocolEngine? = null
    private var appContext: Context? = null
    private var ipPollJob: Job? = null
    private var connectJob: Job? = null
    private var pendingItemsToSend: List<P2pSelectableItem> = emptyList()
    private var pendingTextToSend: String? = null
    private var lastTargetPayload: P2pQrPayload? = null
    private var historyLoaded = false
    private var batchCounter = 0L

    private fun nextBatchId(prefix: String): String {
        batchCounter += 1
        return "${prefix}_${System.currentTimeMillis()}_$batchCounter"
    }

    fun ensureHistoryLoaded(context: Context) {
        if (historyLoaded) return
        historyLoaded = true
        val app = context.applicationContext
        appContext = app
        scope.launch {
            _history.value = P2pHistoryStore.load(app)
        }
    }

    private fun ensureEngine(context: Context): P2pProtocolEngine {
        val app = context.applicationContext
        appContext = app
        engine?.let { return it }
        val localName = resolveDeviceName()
        return P2pProtocolEngine(
            context = app,
            scope = scope,
            localDeviceName = localName,
            listener = object : P2pProtocolEngine.Listener {
                override fun onServerBound(port: Int) {
                    _sessionState.update { it.copy(serverPort = port) }
                }

                override fun onConnected(peerName: String, isHost: Boolean) {
                    P2pNetworkManager.stopDiscovery()
                    _sessionState.update {
                        it.copy(
                            isActive = true,
                            isHost = isHost,
                            isConnecting = false,
                            isConnected = true,
                            peerName = peerName,
                            showWifiFallback = false,
                            errorBanner = null,
                            statusText = "Connected to $peerName",
                        )
                    }
                    P2pTransferService.updateProgress(
                        app,
                        "Connected to $peerName",
                        "High-speed direct link ready",
                        -1,
                    )
                    // If sender queued items or text before connecting, immediately stream them!
                    val queuedText = pendingTextToSend
                    if (!queuedText.isNullOrBlank()) {
                        pendingTextToSend = null
                        sendTextSnippet(app, queuedText)
                    }
                    if (pendingItemsToSend.isNotEmpty()) {
                        val batch = pendingItemsToSend
                        pendingItemsToSend = emptyList()
                        sendBatch(app, batch)
                    }
                }

                override fun onBatchReceivedStarted(peerName: String, items: List<P2pTransferItemState>) {
                    val batchId = nextBatchId("recv")
                    val taggedItems = items.map { item ->
                        item.copy(
                            batchId = batchId,
                            sessionItemId = "${batchId}_${item.id}",
                            timestampMs = System.currentTimeMillis(),
                        )
                    }
                    val total = taggedItems.sumOf { it.totalBytes }
                    _sessionState.update { snap ->
                        snap.copy(
                            isTransferInProgress = true,
                            hasCompletedBatch = false,
                            activeBatchId = batchId,
                            activeBatchDirection = P2pDirection.RECEIVED,
                            peerName = peerName,
                            transferItems = taggedItems + snap.transferItems,
                            prependNonce = snap.prependNonce + 1,
                            overallTransferredBytes = 0L,
                            overallTotalBytes = total,
                            speedBytesPerSec = 0f,
                            etaSeconds = -1L,
                            statusText = "Receiving ${taggedItems.size} item(s) from $peerName…",
                        )
                    }
                }

                override fun onFileProgress(
                    id: String,
                    direction: P2pDirection,
                    transferred: Long,
                    total: Long,
                    speedBps: Float,
                    etaSec: Long,
                    overallTransferred: Long,
                    overallTotal: Long,
                ) {
                    _sessionState.update { snap ->
                        val targetBatch = snap.activeBatchId
                        val updatedItems = snap.transferItems.map { item ->
                            val matchesBatch = targetBatch.isEmpty() || item.batchId == targetBatch
                            if (item.id == id && item.direction == direction && matchesBatch) {
                                item.copy(
                                    transferredBytes = transferred,
                                    totalBytes = if (total > 0L) total else item.totalBytes,
                                    status = P2pItemStatus.TRANSFERRING,
                                )
                            } else {
                                item
                            }
                        }
                        snap.copy(
                            transferItems = updatedItems,
                            overallTransferredBytes = overallTransferred,
                            overallTotalBytes = overallTotal,
                            speedBytesPerSec = speedBps,
                            etaSeconds = etaSec,
                            isTransferInProgress = true,
                        )
                    }
                    val pct = if (overallTotal > 0L) ((overallTransferred * 100L) / overallTotal).toInt().coerceIn(0, 100) else 0
                    val verb = if (direction == P2pDirection.SENT) "Sending" else "Receiving"
                    P2pTransferService.updateProgress(
                        app,
                        "$verb • $pct%",
                        "${formatP2pSpeed(speedBps)} • ${formatP2pEta(etaSec)}",
                        pct,
                    )
                }

                override fun onFileCompleted(
                    id: String,
                    direction: P2pDirection,
                    saved: SavedIncomingFile?,
                    item: P2pTransferItemState,
                ) {
                    val peer = _sessionState.value.peerName
                    _sessionState.update { snap ->
                        val targetBatch = snap.activeBatchId
                        val updated = snap.transferItems.map { existing ->
                            val matchesBatch = targetBatch.isEmpty() || existing.batchId == targetBatch
                            if (existing.id == id && existing.direction == direction && matchesBatch) {
                                item.copy(
                                    batchId = existing.batchId,
                                    sessionItemId = existing.sessionItemId,
                                    timestampMs = existing.timestampMs,
                                )
                            } else {
                                existing
                            }
                        }
                        snap.copy(transferItems = updated)
                    }
                    scope.launch {
                        val rec = P2pHistoryRecord(
                            id = "${System.currentTimeMillis()}_${item.id}",
                            name = item.name,
                            sizeBytes = item.totalBytes,
                            mimeType = item.mimeType,
                            category = item.category,
                            direction = direction,
                            peerName = peer,
                            timestampMs = System.currentTimeMillis(),
                            uriString = saved?.uri?.toString() ?: item.savedUriString,
                            localPath = saved?.localPath ?: item.savedPath,
                        )
                        _history.value = P2pHistoryStore.append(app, listOf(rec))
                    }
                }

                override fun onFileFailed(id: String, direction: P2pDirection, error: String) {
                    _sessionState.update { snap ->
                        val targetBatch = snap.activeBatchId
                        val updated = snap.transferItems.map { item ->
                            val matchesBatch = targetBatch.isEmpty() || item.batchId == targetBatch
                            if (item.id == id && item.direction == direction && matchesBatch) {
                                item.copy(
                                    status = if (error.contains("Cancel", true)) P2pItemStatus.CANCELLED else P2pItemStatus.FAILED,
                                    error = error,
                                )
                            } else {
                                item
                            }
                        }
                        snap.copy(transferItems = updated)
                    }
                }

                override fun onBatchFinished(direction: P2pDirection) {
                    val statusMsg = if (direction == P2pDirection.SENT) {
                        "Sent complete! All files delivered."
                    } else {
                        "Received complete! Saved to Download/A-Kit."
                    }
                    _sessionState.update { snap ->
                        snap.copy(
                            isTransferInProgress = false,
                            hasCompletedBatch = true,
                            overallTransferredBytes = snap.overallTotalBytes,
                            etaSeconds = 0L,
                            statusText = statusMsg,
                        )
                    }
                    P2pTransferService.updateProgress(
                        app,
                        "Fast P2P Transfer Complete",
                        statusMsg,
                        100,
                    )
                }

                override fun onTextSnippetReceived(id: String, text: String, peerName: String, timestampMs: Long) {
                    val batchId = nextBatchId("txtr")
                    val bytes = text.toByteArray(Charsets.UTF_8).size.toLong()
                    val snippetTitle = text.lineSequence().firstOrNull()?.trim()?.take(48).orEmpty().ifBlank { "Shared text" }
                    val item = P2pTransferItemState(
                        id = id,
                        name = snippetTitle,
                        mimeType = "text/plain",
                        category = P2pCategory.FILES,
                        totalBytes = bytes,
                        transferredBytes = bytes,
                        status = P2pItemStatus.COMPLETED,
                        direction = P2pDirection.RECEIVED,
                        batchId = batchId,
                        sessionItemId = "${batchId}_${id}",
                        isTextSnippet = true,
                        textContent = text,
                        timestampMs = timestampMs,
                    )
                    _sessionState.update { snap ->
                        snap.copy(
                            transferItems = listOf(item) + snap.transferItems,
                            prependNonce = snap.prependNonce + 1,
                            statusText = "Received text from $peerName",
                        )
                    }
                    scope.launch {
                        val rec = P2pHistoryRecord(
                            id = "txt_${timestampMs}_${id}",
                            name = snippetTitle,
                            sizeBytes = bytes,
                            mimeType = "text/plain",
                            category = P2pCategory.FILES,
                            direction = P2pDirection.RECEIVED,
                            peerName = peerName,
                            timestampMs = timestampMs,
                            isTextSnippet = true,
                            textContent = text,
                        )
                        _history.value = P2pHistoryStore.append(app, listOf(rec))
                    }
                }

                override fun onDisconnected(reason: String) {
                    cleanupHardware(app, stopService = true)
                    _sessionState.update {
                        P2pSessionSnapshot(
                            deviceName = it.deviceName,
                            statusText = reason,
                            errorBanner = if (reason.contains("error", true) || reason.contains("lost", true)) reason else null,
                            transferItems = it.transferItems,
                            hasCompletedBatch = it.hasCompletedBatch,
                            activeBatchId = it.activeBatchId,
                            activeBatchDirection = it.activeBatchDirection,
                            overallTransferredBytes = it.overallTransferredBytes,
                            overallTotalBytes = it.overallTotalBytes,
                        )
                    }
                }
            },
        ).also { engine = it }
    }

    fun startReceiverMode(context: Context) {
        val app = context.applicationContext
        appContext = app
        pendingItemsToSend = emptyList()
        disconnect(app, stopService = false)

        val localName = resolveDeviceName()
        P2pTransferService.start(app, "Fast P2P Receiving", "Starting direct Wi-Fi server…")
        val eng = ensureEngine(app)
        val port = eng.startServer(P2pQrPayload.DEFAULT_P2P_PORT) ?: P2pQrPayload.DEFAULT_P2P_PORT

        val lanIp = P2pNetworkManager.detectBestLocalIp(preferHotspot = false)
        _sessionState.value = P2pSessionSnapshot(
            isActive = true,
            isHost = true,
            isHotspotStarting = true,
            deviceName = localName,
            serverPort = port,
            localIp = lanIp,
            connectionModeLabel = "Starting private hotspot…",
            statusText = "Preparing QR code & local receiver…",
        )

        P2pNetworkManager.registerNsdBeacon(app, localName, port)

        // Launch Local-Only Hotspot (automatically prefers 5 GHz on supported hardware)
        P2pNetworkManager.startLocalOnlyHotspot(
            context = app,
            onStarted = { result ->
                _sessionState.update {
                    it.copy(
                        isHotspotStarting = false,
                        isHotspotActive = true,
                        isHotspot5Ghz = result.is5Ghz,
                        hotspotSsid = result.ssid,
                        hotspotPassword = result.password,
                        connectionModeLabel = if (result.is5Ghz) "5 GHz Private Hotspot" else "2.4 GHz Private Hotspot",
                        statusText = "Waiting for sender to scan QR…",
                    )
                }
                pollHotspotIp(port)
            },
            onStopped = {
                _sessionState.update {
                    it.copy(
                        isHotspotActive = false,
                        hotspotSsid = null,
                        hotspotPassword = null,
                    )
                }
            },
            onError = { fallbackReason ->
                val fallbackIp = P2pNetworkManager.detectBestLocalIp(preferHotspot = true)
                _sessionState.update {
                    it.copy(
                        isHotspotStarting = false,
                        isHotspotActive = false,
                        localIp = fallbackIp,
                        connectionModeLabel = if (fallbackIp != null) "Same Wi-Fi / Active Hotspot" else "Enable Wi-Fi or Hotspot",
                        statusText = fallbackReason,
                    )
                }
            },
        )
    }

    private fun pollHotspotIp(port: Int) {
        ipPollJob?.cancel()
        ipPollJob = scope.launch {
            var resolved: String? = null
            repeat(24) {
                if (!isActive) return@launch
                resolved = P2pNetworkManager.detectBestLocalIp(preferHotspot = true)
                if (resolved != null) return@repeat
                delay(280L)
            }
            val finalIp = resolved ?: "192.168.43.1"
            _sessionState.update {
                it.copy(
                    localIp = finalIp,
                    serverPort = port,
                    statusText = "Scan QR with sender's A-Kit Fast P2P",
                )
            }
        }
    }

    fun startSenderRadar(
        context: Context,
        itemsToSend: List<P2pSelectableItem>,
        pendingText: String? = null,
    ) {
        val app = context.applicationContext
        appContext = app
        pendingItemsToSend = itemsToSend
        pendingTextToSend = pendingText?.takeIf { it.isNotBlank() }
        val statusSummary = when {
            itemsToSend.isNotEmpty() && !pendingTextToSend.isNullOrBlank() ->
                "Scan receiver QR to send ${itemsToSend.size} item(s) + text"
            itemsToSend.isNotEmpty() ->
                "Scan receiver QR or tap a nearby device (${itemsToSend.size} selected)"
            !pendingTextToSend.isNullOrBlank() ->
                "Scan receiver QR to send shared text"
            else -> "Scan receiver QR or tap a nearby device"
        }
        _sessionState.update {
            it.copy(
                isActive = true,
                isHost = false,
                errorBanner = null,
                showWifiFallback = false,
                statusText = statusSummary,
            )
        }
        P2pNetworkManager.startDiscovery(app) { peers ->
            _sessionState.update { it.copy(discoveredPeers = peers) }
        }
    }

    fun connectFromQr(context: Context, payload: P2pQrPayload) {
        val app = context.applicationContext
        appContext = app
        lastTargetPayload = payload
        connectJob?.cancel()
        P2pTransferService.start(app, "Fast P2P Connecting", "Joining ${payload.deviceName}…")

        _sessionState.update {
            it.copy(
                isActive = true,
                isHost = false,
                isConnecting = true,
                peerName = payload.deviceName,
                errorBanner = null,
                showWifiFallback = false,
                fallbackWifiSsid = payload.ssid,
                fallbackWifiPassword = payload.password,
                statusText = if (payload.hasWifiCredentials) {
                    "Joining \"${payload.ssid}\"…"
                } else {
                    "Connecting directly to ${payload.ip}:${payload.port}…"
                },
            )
        }

        connectJob = scope.launch {
            if (payload.hasWifiCredentials) {
                val ssid = payload.ssid.orEmpty()
                val bindResult = P2pNetworkManager.awaitHotspotConnection(
                    context = app,
                    ssid = ssid,
                    password = payload.password,
                )
                if (bindResult.isFailure) {
                    _sessionState.update {
                        it.copy(
                            isConnecting = false,
                            showWifiFallback = true,
                            fallbackWifiSsid = ssid,
                            fallbackWifiPassword = payload.password,
                            errorBanner = bindResult.exceptionOrNull()?.message
                                ?: "Auto-join dismissed. Connect to \"$ssid\" in Wi-Fi Settings and retry.",
                        )
                    }
                    return@launch
                }
                val bound = bindResult.getOrThrow()
                val targetHost = bound.gatewayIp ?: payload.ip
                connectTcpWithRetries(app, targetHost, payload.ip, payload.port, bound.network)
            } else {
                val wifiNet = P2pNetworkManager.findActiveWifiNetwork(app)
                connectTcpWithRetries(app, payload.ip, payload.ip, payload.port, wifiNet)
            }
        }
    }

    fun retryAutoConnect(context: Context) {
        val saved = lastTargetPayload ?: return
        connectFromQr(context, saved)
    }

    fun retryManualWifiConnection(context: Context) {
        val saved = lastTargetPayload
        val snap = _sessionState.value
        val wifiNet = P2pNetworkManager.findActiveWifiNetwork(context) ?: return
        val gwIp = com.example.feature.drop.DropOfflineWifiManager.resolveGatewayIpv4(context, wifiNet)
        val primaryIp = gwIp ?: saved?.ip ?: snap.localIp ?: "192.168.43.1"
        val fallbackIp = saved?.ip ?: snap.localIp ?: "192.168.43.1"
        val port = saved?.port ?: snap.serverPort
        connectJob?.cancel()
        connectJob = scope.launch {
            _sessionState.update {
                it.copy(isConnecting = true, errorBanner = null, statusText = "Wi-Fi active — connecting to peer…")
            }
            connectTcpWithRetries(context.applicationContext, primaryIp, fallbackIp, port, wifiNet)
        }
    }

    fun connectToDiscoveredPeer(context: Context, peer: P2pDiscoveredPeer) {
        if (peer.source == P2pDiscoverySource.NSD) {
            connectFromQr(
                context,
                P2pQrPayload(
                    ip = peer.host,
                    port = peer.port,
                    deviceName = peer.name,
                ),
            )
        } else {
            _sessionState.update {
                it.copy(
                    errorBanner = "Scan ${peer.name}'s QR code above for instant high-speed pairing.",
                )
            }
        }
    }

    private suspend fun connectTcpWithRetries(
        app: Context,
        primaryHost: String,
        fallbackHost: String,
        port: Int,
        boundNetwork: android.net.Network?,
    ) {
        val eng = ensureEngine(app)
        val hosts = listOf(primaryHost, fallbackHost, "192.168.43.1", "192.168.49.1").distinct()
        var lastError: String? = null
        for (attempt in 0 until 4) {
            for (host in hosts) {
                val res = eng.connectClient(host, port, boundNetwork, connectTimeoutMs = 4_500)
                if (res.isSuccess) return
                lastError = res.exceptionOrNull()?.message
            }
            delay(650L)
        }
        _sessionState.update {
            it.copy(
                isConnecting = false,
                errorBanner = "Could not reach peer (${lastError ?: "timeout"}). Ensure both devices are on the same hotspot/Wi-Fi.",
                showWifiFallback = !it.fallbackWifiSsid.isNullOrBlank(),
            )
        }
    }

    fun sendBatch(context: Context, items: List<P2pSelectableItem>) {
        if (items.isEmpty()) return
        val app = context.applicationContext
        val eng = ensureEngine(app)
        if (!eng.isConnected) {
            pendingItemsToSend = items
            return
        }
        val batchId = nextBatchId("send")
        val nowMs = System.currentTimeMillis()
        val stateItems = items.map {
            P2pTransferItemState(
                id = it.id,
                name = it.transferFileName,
                mimeType = if (it.isSplitApk) "application/octet-stream" else it.mimeType,
                category = it.category,
                totalBytes = it.sizeBytes,
                status = P2pItemStatus.QUEUED,
                direction = P2pDirection.SENT,
                batchId = batchId,
                sessionItemId = "${batchId}_${it.id}",
                timestampMs = nowMs,
            )
        }
        val totalBytes = items.sumOf { it.sizeBytes }
        _sessionState.update { snap ->
            snap.copy(
                isTransferInProgress = true,
                hasCompletedBatch = false,
                activeBatchId = batchId,
                activeBatchDirection = P2pDirection.SENT,
                transferItems = stateItems + snap.transferItems,
                prependNonce = snap.prependNonce + 1,
                overallTransferredBytes = 0L,
                overallTotalBytes = totalBytes,
                speedBytesPerSec = 0f,
                etaSeconds = -1L,
                statusText = "Sending ${items.size} item(s) to ${snap.peerName}…",
            )
        }
        scope.launch {
            eng.sendBatch(items)
        }
    }

    fun sendTextSnippet(context: Context, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val app = context.applicationContext
        val eng = ensureEngine(app)
        if (!eng.isConnected) {
            pendingTextToSend = text
            return
        }
        val nowMs = System.currentTimeMillis()
        val batchId = nextBatchId("txts")
        val id = "txt_${nowMs}"
        val bytes = text.toByteArray(Charsets.UTF_8).size.toLong()
        val snippetTitle = text.lineSequence().firstOrNull()?.trim()?.take(48).orEmpty().ifBlank { "Shared text" }
        val peerName = _sessionState.value.peerName

        val item = P2pTransferItemState(
            id = id,
            name = snippetTitle,
            mimeType = "text/plain",
            category = P2pCategory.FILES,
            totalBytes = bytes,
            transferredBytes = 0L,
            status = P2pItemStatus.TRANSFERRING,
            direction = P2pDirection.SENT,
            batchId = batchId,
            sessionItemId = "${batchId}_${id}",
            isTextSnippet = true,
            textContent = text,
            timestampMs = nowMs,
        )
        _sessionState.update { snap ->
            snap.copy(
                transferItems = listOf(item) + snap.transferItems,
                prependNonce = snap.prependNonce + 1,
                statusText = "Sending text snippet to ${snap.peerName}…",
            )
        }
        scope.launch {
            val ok = eng.sendTextSnippet(id, text, nowMs)
            _sessionState.update { snap ->
                snap.copy(
                    transferItems = snap.transferItems.map { existing ->
                        if (existing.sessionItemId == item.sessionItemId) {
                            existing.copy(
                                status = if (ok) P2pItemStatus.COMPLETED else P2pItemStatus.FAILED,
                                transferredBytes = if (ok) bytes else 0L,
                                error = if (ok) null else "Send failed",
                            )
                        } else {
                            existing
                        }
                    },
                    statusText = if (ok) "Text snippet sent to $peerName" else "Failed to send text snippet",
                )
            }
            if (ok) {
                val rec = P2pHistoryRecord(
                    id = "txt_${nowMs}_${id}",
                    name = snippetTitle,
                    sizeBytes = bytes,
                    mimeType = "text/plain",
                    category = P2pCategory.FILES,
                    direction = P2pDirection.SENT,
                    peerName = peerName,
                    timestampMs = nowMs,
                    isTextSnippet = true,
                    textContent = text,
                )
                _history.value = P2pHistoryStore.append(app, listOf(rec))
            }
        }
    }

    fun cancelFile(id: String) {
        engine?.cancelFile(id)
    }

    fun disconnect(context: Context, stopService: Boolean = true) {
        val app = context.applicationContext
        connectJob?.cancel()
        connectJob = null
        ipPollJob?.cancel()
        ipPollJob = null
        pendingItemsToSend = emptyList()
        pendingTextToSend = null
        engine?.stopAll(notify = false)
        cleanupHardware(app, stopService)
        _sessionState.update {
            P2pSessionSnapshot(deviceName = it.deviceName)
        }
    }

    private fun cleanupHardware(app: Context, stopService: Boolean) {
        P2pNetworkManager.stopDiscovery()
        P2pNetworkManager.unregisterNsdBeacon()
        P2pNetworkManager.stopLocalOnlyHotspot()
        P2pNetworkManager.disconnectBoundNetwork(app)
        P2pNetworkManager.releaseWifiLock()
        if (stopService) {
            P2pTransferService.stop(app)
        }
    }

    fun deleteHistoryItem(context: Context, id: String) {
        val app = context.applicationContext
        scope.launch {
            _history.value = P2pHistoryStore.deleteById(app, id)
        }
    }

    fun clearHistory(context: Context) {
        val app = context.applicationContext
        scope.launch {
            _history.value = P2pHistoryStore.clearAll(app)
        }
    }

    fun clearErrorBanner() {
        _sessionState.update { it.copy(errorBanner = null) }
    }

    private fun resolveDeviceName(): String {
        val mfg = Build.MANUFACTURER.orEmpty()
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
        val model = Build.MODEL.orEmpty()
        return if (model.startsWith(mfg, ignoreCase = true)) model else "$mfg $model".trim()
            .ifBlank { "A-Kit Device" }
    }
}
