package com.example.feature.drop.p2p

import android.content.Context
import android.net.Network
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ultra-fast bi-directional Raw TCP binary streaming engine (`AKIT_P2P_V1`).
 *
 * - Socket tuning: `tcpNoDelay = true`, 1 MB send/receive buffers, reusable 512 KB I/O buffer.
 * - Zero HTTP multipart overhead: exact-length raw byte stream right after `FILE_HEADER`.
 * - Persistent session: stays open after every batch so EITHER side can tap "Share more files"
 *   without re-scanning QR.
 * - Critical network binding: client sockets are ALWAYS created through `boundNetwork.socketFactory`
 *   when connecting to a `WifiNetworkSpecifier` hotspot so cellular data is never used.
 */
class P2pProtocolEngine(
    private val context: Context,
    private val scope: CoroutineScope,
    private val localDeviceName: String,
    private val listener: Listener,
) {
    interface Listener {
        fun onServerBound(port: Int)
        fun onConnected(peerName: String, isHost: Boolean)
        fun onBatchReceivedStarted(peerName: String, items: List<P2pTransferItemState>)
        fun onFileProgress(
            id: String,
            direction: P2pDirection,
            transferred: Long,
            total: Long,
            speedBps: Float,
            etaSec: Long,
            overallTransferred: Long,
            overallTotal: Long,
        )
        fun onFileCompleted(
            id: String,
            direction: P2pDirection,
            saved: SavedIncomingFile?,
            item: P2pTransferItemState,
        )
        fun onFileFailed(id: String, direction: P2pDirection, error: String)
        fun onBatchFinished(direction: P2pDirection)
        fun onTextSnippetReceived(id: String, text: String, peerName: String, timestampMs: Long)
        fun onDisconnected(reason: String)
    }

    private var serverSocket: ServerSocket? = null
    private var activeSocket: Socket? = null
    private var dataIn: DataInputStream? = null
    private var dataOut: DataOutputStream? = null
    private val writeMutex = Mutex()
    private val isClosing = AtomicBoolean(false)
    private val cancelledIds = ConcurrentHashMap.newKeySet<String>()
    private var readerJob: Job? = null
    private var heartbeatJob: Job? = null
    private var acceptJob: Job? = null
    private var activePeerName: String = "A-Kit Device"
    @Volatile
    private var peerSupportsFramedData: Boolean = false
    private var activeIncoming: ActiveIncomingFile? = null
    private var currentRecvBatchItems = LinkedHashMap<String, P2pTransferItemState>()
    private var currentRecvBatchTotal = 0L
    private var currentRecvBatchDoneBefore = 0L

    private class ActiveIncomingFile(
        val id: String,
        val name: String,
        val mime: String,
        val category: P2pCategory,
        val expectedSize: Long,
        val dest: IncomingDestinationHandle?,
        var received: Long = 0L,
        var writeOk: Boolean = dest != null,
        var lastEmit: Long = 0L,
        var lastEmitPct: Int = -2,
        var cancelled: Boolean = false,
    )

    val isConnected: Boolean
        get() = activeSocket?.isConnected == true && activeSocket?.isClosed == false && !isClosing.get()

    fun startServer(preferredPort: Int = P2pQrPayload.DEFAULT_P2P_PORT): Int? {
        stopAll(notify = false)
        isClosing.set(false)
        val socket = bindAvailablePort(preferredPort) ?: return null
        serverSocket = socket
        val port = socket.localPort
        listener.onServerBound(port)

        acceptJob = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                if (activeSocket != null && !activeSocket!!.isClosed) {
                    runCatching { client.close() }
                    continue
                }
                attachSession(client, isHost = true)
            }
        }
        return port
    }

    suspend fun connectClient(
        host: String,
        port: Int,
        boundNetwork: Network?,
        connectTimeoutMs: Int = 8_000,
    ): Result<String> {
        stopAll(notify = false)
        isClosing.set(false)
        return runCatching {
            val socket = if (boundNetwork != null) {
                boundNetwork.socketFactory.createSocket()
            } else {
                Socket()
            }
            tuneSocket(socket)
            socket.soTimeout = HANDSHAKE_TIMEOUT_MS
            socket.connect(InetSocketAddress(host, port), connectTimeoutMs)
            val peerName = attachSession(socket, isHost = false)
            peerName
        }
    }

    private suspend fun attachSession(socket: Socket, isHost: Boolean): String {
        tuneSocket(socket)
        socket.soTimeout = HANDSHAKE_TIMEOUT_MS
        activeSocket = socket
        val input = DataInputStream(BufferedInputStream(socket.getInputStream(), IO_CHUNK_BYTES))
        val output = DataOutputStream(BufferedOutputStream(socket.getOutputStream(), IO_CHUNK_BYTES))
        dataIn = input
        dataOut = output

        // Exchange AKIT_P2P_V1 handshake packets
        val hello = JSONObject().apply {
            put("magic", PROTOCOL_MAGIC)
            put("v", 1)
            put("device", localDeviceName)
            put("framedData", true)
        }.toString()
        sendPacket(PKT_HANDSHAKE, hello.toByteArray(Charsets.UTF_8))

        val replyType = input.readByte().toInt()
        val replyLen = input.readInt().coerceIn(0, MAX_CONTROL_PACKET_BYTES)
        val replyBytes = ByteArray(replyLen)
        input.readFully(replyBytes)
        if (replyType != PKT_HANDSHAKE) {
            throw IllegalStateException("Unexpected handshake packet ($replyType)")
        }
        val replyJson = JSONObject(String(replyBytes, Charsets.UTF_8))
        val peerName = replyJson.optString("device", "A-Kit Device").ifBlank { "A-Kit Device" }
        activePeerName = peerName
        peerSupportsFramedData = replyJson.optBoolean("framedData", false)

        // Switch to infinite timeout for multi-GB streaming; heartbeat keeps connection alive
        socket.soTimeout = 0
        listener.onConnected(peerName, isHost)
        startHeartbeatLoop()
        startReaderLoop(input)
        return peerName
    }

    suspend fun sendBatch(items: List<P2pSelectableItem>) {
        if (!isConnected || items.isEmpty()) return
        cancelledIds.clear()

        // Pre-package sizes accurately (Split APKs become uncompressed .apks files)
        val preparedMeta = items.map { item ->
            val fileName = item.transferFileName
            val mime = if (item.isSplitApk) "application/octet-stream" else item.mimeType
            Triple(item, fileName, mime)
        }

        val overallTotal = preparedMeta.sumOf { it.first.sizeBytes }.coerceAtLeast(1L)
        val manifestArray = JSONArray()
        preparedMeta.forEach { (item, fileName, mime) ->
            manifestArray.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("name", fileName)
                    put("mime", mime)
                    put("size", item.sizeBytes)
                    put("category", item.category.name)
                },
            )
        }

        sendPacket(PKT_BATCH_MANIFEST, manifestArray.toString().toByteArray(Charsets.UTF_8))

        val ioBuffer = ByteArray(IO_CHUNK_BYTES)
        var overallSent = 0L
        val batchStartMs = SystemClock.elapsedRealtime()

        for ((item, fileName, mime) in preparedMeta) {
            if (!isConnected || isClosing.get()) break
            if (cancelledIds.contains(item.id)) {
                listener.onFileFailed(item.id, P2pDirection.SENT, "Cancelled")
                continue
            }

            val prepared = P2pMediaRepository.prepareOutgoingFile(context, item)
            if (prepared == null) {
                listener.onFileFailed(item.id, P2pDirection.SENT, "File unavailable")
                continue
            }

            val exactSize = if (prepared.exactSizeBytes > 0L) prepared.exactSizeBytes else item.sizeBytes
            val headerJson = JSONObject().apply {
                put("id", item.id)
                put("name", fileName)
                put("mime", mime)
                put("size", exactSize)
                put("category", item.category.name)
            }.toString().toByteArray(Charsets.UTF_8)

            var fileSent = 0L
            var lastEmit = 0L
            var lastEmitPct = -2
            var failedError: String? = null
            var abortSocketForLegacyDesync = false

            try {
                if (peerSupportsFramedData) {
                    // Framed mode: lock writeMutex strictly per frame so cancelFile() / heartbeats
                    // never deadlock and individual files can abort cleanly without closing the socket.
                    sendPacket(PKT_FILE_HEADER, headerJson)
                    prepared.stream.use { input ->
                        while (fileSent < exactSize && !isClosing.get()) {
                            if (cancelledIds.contains(item.id)) {
                                failedError = "Cancelled"
                                break
                            }
                            val toRead = minOf(ioBuffer.size.toLong(), exactSize - fileSent).toInt()
                            val read = input.read(ioBuffer, 0, toRead)
                            if (read <= 0) {
                                failedError = "Source file ended prematurely"
                                break
                            }
                            if (cancelledIds.contains(item.id)) {
                                failedError = "Cancelled"
                                break
                            }
                            sendRawFrame(PKT_FILE_CHUNK, ioBuffer, read)
                            fileSent += read.toLong()
                            overallSent += read.toLong()

                            val now = SystemClock.elapsedRealtime()
                            val pct = if (overallTotal > 0L) ((overallSent * 100L) / overallTotal).toInt() else 0
                            if (now - lastEmit >= PROGRESS_INTERVAL_MS || pct - lastEmitPct >= PROGRESS_DELTA_PERCENT || fileSent == exactSize) {
                                lastEmit = now
                                lastEmitPct = pct
                                val elapsedSec = ((now - batchStartMs).coerceAtLeast(1L)) / 1000f
                                val speed = overallSent / elapsedSec
                                val remaining = (overallTotal - overallSent).coerceAtLeast(0L)
                                val eta = if (speed > 1f) (remaining / speed).toLong() else -1L
                                listener.onFileProgress(
                                    id = item.id,
                                    direction = P2pDirection.SENT,
                                    transferred = fileSent,
                                    total = exactSize,
                                    speedBps = speed,
                                    etaSec = eta,
                                    overallTransferred = overallSent,
                                    overallTotal = overallTotal,
                                )
                            }
                        }
                    }

                    if (failedError == null && fileSent < exactSize) {
                        failedError = if (isClosing.get()) "Disconnected" else "Source file ended prematurely"
                    }

                    if (failedError != null) {
                        if (isConnected && !isClosing.get()) {
                            sendCancelPacket(item.id, failedError)
                        }
                    } else {
                        val endPayload = JSONObject().apply {
                            put("id", item.id)
                            put("bytesSent", fileSent)
                        }.toString().toByteArray(Charsets.UTF_8)
                        sendPacket(PKT_FILE_END, endPayload)
                    }
                } else {
                    // Legacy unframed peer fallback: never zero-pad on EOF or cancel.
                    writeMutex.withLock {
                        val out = dataOut ?: throw IllegalStateException("Disconnected")
                        out.writeByte(PKT_FILE_HEADER)
                        out.writeInt(headerJson.size)
                        out.write(headerJson)

                        prepared.stream.use { input ->
                            while (fileSent < exactSize && !isClosing.get()) {
                                if (cancelledIds.contains(item.id)) {
                                    failedError = "Cancelled"
                                    abortSocketForLegacyDesync = true
                                    break
                                }
                                val toRead = minOf(ioBuffer.size.toLong(), exactSize - fileSent).toInt()
                                val read = input.read(ioBuffer, 0, toRead)
                                if (read <= 0) {
                                    failedError = "Source file ended prematurely"
                                    abortSocketForLegacyDesync = true
                                    break
                                }
                                out.write(ioBuffer, 0, read)
                                fileSent += read.toLong()
                                overallSent += read.toLong()

                                val now = SystemClock.elapsedRealtime()
                                val pct = if (overallTotal > 0L) ((overallSent * 100L) / overallTotal).toInt() else 0
                                if (now - lastEmit >= PROGRESS_INTERVAL_MS || pct - lastEmitPct >= PROGRESS_DELTA_PERCENT || fileSent == exactSize) {
                                    lastEmit = now
                                    lastEmitPct = pct
                                    val elapsedSec = ((now - batchStartMs).coerceAtLeast(1L)) / 1000f
                                    val speed = overallSent / elapsedSec
                                    val remaining = (overallTotal - overallSent).coerceAtLeast(0L)
                                    val eta = if (speed > 1f) (remaining / speed).toLong() else -1L
                                    listener.onFileProgress(
                                        id = item.id,
                                        direction = P2pDirection.SENT,
                                        transferred = fileSent,
                                        total = exactSize,
                                        speedBps = speed,
                                        etaSec = eta,
                                        overallTransferred = overallSent,
                                        overallTotal = overallTotal,
                                    )
                                }
                            }
                        }
                        if (!abortSocketForLegacyDesync) {
                            out.flush()
                        }
                    }
                    if (abortSocketForLegacyDesync) {
                        listener.onFileFailed(item.id, P2pDirection.SENT, failedError ?: "Transfer aborted")
                        stopAll(notify = true, reason = failedError ?: "Transfer cancelled")
                        return
                    }
                }
            } catch (_: CancellationException) {
                failedError = "Cancelled"
                if (peerSupportsFramedData && isConnected && !isClosing.get()) {
                    runCatching { sendCancelPacket(item.id, failedError) }
                } else {
                    listener.onFileFailed(item.id, P2pDirection.SENT, failedError)
                    stopAll(notify = true, reason = "Transfer cancelled")
                    return
                }
            } catch (t: Throwable) {
                failedError = t.message ?: "Write failed"
            } finally {
                prepared.tempFileToDelete?.let { runCatching { it.delete() } }
            }

            if (failedError != null) {
                listener.onFileFailed(item.id, P2pDirection.SENT, failedError)
            } else {
                listener.onFileCompleted(
                    id = item.id,
                    direction = P2pDirection.SENT,
                    saved = null,
                    item = P2pTransferItemState(
                        id = item.id,
                        name = fileName,
                        mimeType = mime,
                        category = item.category,
                        totalBytes = exactSize,
                        transferredBytes = exactSize,
                        status = P2pItemStatus.COMPLETED,
                        direction = P2pDirection.SENT,
                        savedUriString = item.uriString,
                        savedPath = item.filePath,
                    ),
                )
            }
        }
        listener.onBatchFinished(P2pDirection.SENT)
    }

    suspend fun sendTextSnippet(id: String, text: String, timestampMs: Long): Boolean {
        if (!isConnected || text.isEmpty()) return false
        return runCatching {
            val payload = JSONObject().apply {
                put("id", id)
                put("text", text)
                put("ts", timestampMs)
            }.toString().toByteArray(Charsets.UTF_8)
            sendPacket(PKT_TEXT_SNIPPET, payload)
        }.isSuccess
    }

    fun cancelFile(id: String) {
        cancelledIds.add(id)
        scope.launch(Dispatchers.IO) {
            runCatching {
                sendCancelPacket(id, "Cancelled")
            }
        }
    }

    fun stopAll(notify: Boolean = true, reason: String = "Disconnected") {
        val wasConnected = activeSocket != null
        isClosing.set(true)
        peerSupportsFramedData = false
        activeIncoming?.let { incoming ->
            incoming.dest?.abort()
            activeIncoming = null
        }
        heartbeatJob?.cancel()
        heartbeatJob = null
        readerJob?.cancel()
        readerJob = null
        acceptJob?.cancel()
        acceptJob = null
        runCatching { activeSocket?.close() }
        activeSocket = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        dataIn = null
        dataOut = null
        if (notify && wasConnected) {
            listener.onDisconnected(reason)
        }
    }

    private fun startHeartbeatLoop() {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive && isConnected) {
                delay(HEARTBEAT_INTERVAL_MS)
                val ok = runCatching {
                    sendPacket(PKT_HEARTBEAT, ByteArray(0))
                }.isSuccess
                if (!ok && !isClosing.get()) {
                    stopAll(notify = true, reason = "Connection lost")
                    break
                }
            }
        }
    }

    private fun startReaderLoop(input: DataInputStream) {
        readerJob?.cancel()
        readerJob = scope.launch(Dispatchers.IO) {
            val ioBuffer = ByteArray(IO_CHUNK_BYTES)
            var batchStartMs = SystemClock.elapsedRealtime()
            var batchReceivedCount = 0
            try {
                while (isActive && !isClosing.get()) {
                    val type = input.readByte().toInt()
                    val len = input.readInt()
                    if (len < 0 || len > MAX_CONTROL_PACKET_BYTES) {
                        throw IllegalStateException("Invalid packet length: $len")
                    }

                    // Stream framed file data directly into the reusable ioBuffer (zero per-chunk allocation)
                    if (type == PKT_FILE_CHUNK) {
                        val incoming = activeIncoming
                        var remaining = len
                        while (remaining > 0) {
                            val toRead = minOf(ioBuffer.size, remaining)
                            input.readFully(ioBuffer, 0, toRead)
                            remaining -= toRead
                            if (incoming != null && incoming.writeOk && !incoming.cancelled && !cancelledIds.contains(incoming.id)) {
                                val d = incoming.dest
                                if (d != null) {
                                    runCatching { d.outputStream.write(ioBuffer, 0, toRead) }
                                        .onFailure { incoming.writeOk = false }
                                } else {
                                    incoming.writeOk = false
                                }
                            }
                            if (incoming != null) {
                                incoming.received += toRead.toLong()
                            }
                        }
                        if (incoming != null && !incoming.cancelled) {
                            val now = SystemClock.elapsedRealtime()
                            val overall = currentRecvBatchDoneBefore + incoming.received
                            val pct = if (currentRecvBatchTotal > 0L) ((overall * 100L) / currentRecvBatchTotal).toInt() else 0
                            if (now - incoming.lastEmit >= PROGRESS_INTERVAL_MS ||
                                pct - incoming.lastEmitPct >= PROGRESS_DELTA_PERCENT ||
                                incoming.received >= incoming.expectedSize
                            ) {
                                incoming.lastEmit = now
                                incoming.lastEmitPct = pct
                                val elapsedSec = ((now - batchStartMs).coerceAtLeast(1L)) / 1000f
                                val speed = overall / elapsedSec
                                val rem = (currentRecvBatchTotal - overall).coerceAtLeast(0L)
                                val eta = if (speed > 1f) (rem / speed).toLong() else -1L
                                listener.onFileProgress(
                                    id = incoming.id,
                                    direction = P2pDirection.RECEIVED,
                                    transferred = incoming.received,
                                    total = incoming.expectedSize,
                                    speedBps = speed,
                                    etaSec = eta,
                                    overallTransferred = overall,
                                    overallTotal = currentRecvBatchTotal,
                                )
                            }
                        }
                        continue
                    }

                    val payload = if (len > 0) {
                        ByteArray(len).also { input.readFully(it) }
                    } else {
                        ByteArray(0)
                    }

                    when (type) {
                        PKT_HEARTBEAT -> Unit

                        PKT_SESSION_CLOSE -> {
                            stopAll(notify = true, reason = "$activePeerName closed the session")
                            break
                        }

                        PKT_CANCEL_FILE -> {
                            val obj = runCatching { JSONObject(String(payload, Charsets.UTF_8)) }.getOrNull()
                            val id = obj?.optString("id", "").orEmpty()
                            val reason = obj?.optString("reason", "Cancelled").orEmpty().ifBlank { "Cancelled" }
                            if (id.isNotBlank()) {
                                cancelledIds.add(id)
                                val incoming = activeIncoming
                                if (incoming != null && incoming.id == id) {
                                    incoming.cancelled = true
                                    incoming.dest?.abort()
                                    activeIncoming = null
                                    currentRecvBatchDoneBefore += incoming.expectedSize
                                    batchReceivedCount++
                                    listener.onFileFailed(id, P2pDirection.RECEIVED, reason)
                                    if (batchReceivedCount >= currentRecvBatchItems.size && currentRecvBatchItems.isNotEmpty()) {
                                        listener.onBatchFinished(P2pDirection.RECEIVED)
                                    }
                                }
                            }
                        }

                        PKT_BATCH_MANIFEST -> {
                            val arr = JSONArray(String(payload, Charsets.UTF_8))
                            currentRecvBatchItems.clear()
                            var total = 0L
                            for (i in 0 until arr.length()) {
                                val obj = arr.optJSONObject(i) ?: continue
                                val id = obj.getString("id")
                                val name = obj.getString("name")
                                val mime = obj.optString("mime", "application/octet-stream")
                                val size = obj.optLong("size", 0L).coerceAtLeast(0L)
                                val cat = runCatching {
                                    P2pCategory.valueOf(obj.optString("category", P2pCategory.FILES.name))
                                }.getOrDefault(P2pCategory.FILES)
                                total += size
                                currentRecvBatchItems[id] = P2pTransferItemState(
                                    id = id,
                                    name = name,
                                    mimeType = mime,
                                    category = cat,
                                    totalBytes = size,
                                    status = P2pItemStatus.QUEUED,
                                    direction = P2pDirection.RECEIVED,
                                )
                            }
                            currentRecvBatchTotal = total.coerceAtLeast(1L)
                            currentRecvBatchDoneBefore = 0L
                            batchReceivedCount = 0
                            batchStartMs = SystemClock.elapsedRealtime()
                            listener.onBatchReceivedStarted(
                                activePeerName,
                                currentRecvBatchItems.values.toList(),
                            )
                        }

                        PKT_FILE_HEADER -> {
                            val obj = JSONObject(String(payload, Charsets.UTF_8))
                            val id = obj.getString("id")
                            val name = obj.getString("name")
                            val mime = obj.optString("mime", "application/octet-stream")
                            val size = obj.optLong("size", 0L).coerceAtLeast(0L)
                            val cat = runCatching {
                                P2pCategory.valueOf(obj.optString("category", P2pCategory.FILES.name))
                            }.getOrDefault(P2pCategory.FILES)

                            val dest = P2pMediaRepository.createIncomingDestination(
                                context = context,
                                rawFileName = name,
                                mimeType = mime,
                            )

                            if (peerSupportsFramedData) {
                                activeIncoming?.dest?.abort()
                                activeIncoming = ActiveIncomingFile(
                                    id = id,
                                    name = name,
                                    mime = mime,
                                    category = cat,
                                    expectedSize = size,
                                    dest = dest,
                                    cancelled = cancelledIds.contains(id),
                                )
                                continue
                            }

                            // Legacy unframed peer fallback
                            var received = 0L
                            var lastEmit = 0L
                            var lastEmitPct = -2
                            var writeOk = dest != null
                            try {
                                while (received < size) {
                                    val toRead = minOf(ioBuffer.size.toLong(), size - received).toInt()
                                    val read = input.read(ioBuffer, 0, toRead)
                                    if (read <= 0) throw EOFException("Unexpected stream EOF")
                                    if (writeOk && dest != null) {
                                        runCatching { dest.outputStream.write(ioBuffer, 0, read) }
                                            .onFailure { writeOk = false }
                                    }
                                    received += read.toLong()
                                    val now = SystemClock.elapsedRealtime()
                                    val overall = currentRecvBatchDoneBefore + received
                                    val pct = if (currentRecvBatchTotal > 0L) ((overall * 100L) / currentRecvBatchTotal).toInt() else 0
                                    if (now - lastEmit >= PROGRESS_INTERVAL_MS || pct - lastEmitPct >= PROGRESS_DELTA_PERCENT || received == size) {
                                        lastEmit = now
                                        lastEmitPct = pct
                                        val elapsedSec = ((now - batchStartMs).coerceAtLeast(1L)) / 1000f
                                        val speed = overall / elapsedSec
                                        val rem = (currentRecvBatchTotal - overall).coerceAtLeast(0L)
                                        val eta = if (speed > 1f) (rem / speed).toLong() else -1L
                                        listener.onFileProgress(
                                            id = id,
                                            direction = P2pDirection.RECEIVED,
                                            transferred = received,
                                            total = size,
                                            speedBps = speed,
                                            etaSec = eta,
                                            overallTransferred = overall,
                                            overallTotal = currentRecvBatchTotal,
                                        )
                                    }
                                }
                            } catch (t: Throwable) {
                                dest?.abort()
                                listener.onFileFailed(id, P2pDirection.RECEIVED, t.message ?: "Receive failed")
                                throw t
                            }

                            currentRecvBatchDoneBefore += size
                            batchReceivedCount++
                            if (writeOk && dest != null && received == size && !cancelledIds.contains(id)) {
                                val saved = dest.commit()
                                listener.onFileCompleted(
                                    id = id,
                                    direction = P2pDirection.RECEIVED,
                                    saved = saved,
                                    item = P2pTransferItemState(
                                        id = id,
                                        name = saved.displayName,
                                        mimeType = mime,
                                        category = cat,
                                        totalBytes = size,
                                        transferredBytes = size,
                                        status = P2pItemStatus.COMPLETED,
                                        direction = P2pDirection.RECEIVED,
                                        savedUriString = saved.uri.toString(),
                                        savedPath = saved.localPath,
                                    ),
                                )
                                sendAck(id, ok = true, bytes = received)
                            } else {
                                dest?.abort()
                                val err = if (cancelledIds.contains(id)) "Cancelled" else "Storage write failed"
                                listener.onFileFailed(id, P2pDirection.RECEIVED, err)
                                sendAck(id, ok = false, bytes = received)
                            }

                            if (batchReceivedCount >= currentRecvBatchItems.size && currentRecvBatchItems.isNotEmpty()) {
                                listener.onBatchFinished(P2pDirection.RECEIVED)
                            }
                        }

                        PKT_FILE_END -> {
                            val incoming = activeIncoming ?: continue
                            activeIncoming = null
                            currentRecvBatchDoneBefore += incoming.expectedSize
                            batchReceivedCount++
                            val dest = incoming.dest
                            val isCancelled = incoming.cancelled || cancelledIds.contains(incoming.id)
                            if (!isCancelled && incoming.writeOk && dest != null && incoming.received == incoming.expectedSize) {
                                val saved = dest.commit()
                                listener.onFileCompleted(
                                    id = incoming.id,
                                    direction = P2pDirection.RECEIVED,
                                    saved = saved,
                                    item = P2pTransferItemState(
                                        id = incoming.id,
                                        name = saved.displayName,
                                        mimeType = incoming.mime,
                                        category = incoming.category,
                                        totalBytes = incoming.expectedSize,
                                        transferredBytes = incoming.received,
                                        status = P2pItemStatus.COMPLETED,
                                        direction = P2pDirection.RECEIVED,
                                        savedUriString = saved.uri.toString(),
                                        savedPath = saved.localPath,
                                    ),
                                )
                                sendAck(incoming.id, ok = true, bytes = incoming.received)
                            } else {
                                dest?.abort()
                                val error = when {
                                    isCancelled -> "Cancelled"
                                    incoming.received != incoming.expectedSize -> "Incomplete file received"
                                    else -> "Storage write failed"
                                }
                                listener.onFileFailed(incoming.id, P2pDirection.RECEIVED, error)
                                sendAck(incoming.id, ok = false, bytes = incoming.received)
                            }
                            if (batchReceivedCount >= currentRecvBatchItems.size && currentRecvBatchItems.isNotEmpty()) {
                                listener.onBatchFinished(P2pDirection.RECEIVED)
                            }
                        }

                        PKT_FILE_ACK -> Unit

                        PKT_TEXT_SNIPPET -> {
                            runCatching {
                                val obj = JSONObject(String(payload, Charsets.UTF_8))
                                val id = obj.optString("id", "txt_${System.currentTimeMillis()}")
                                val text = obj.optString("text", "")
                                val ts = obj.optLong("ts", System.currentTimeMillis())
                                if (text.isNotEmpty()) {
                                    listener.onTextSnippetReceived(id, text, activePeerName, ts)
                                }
                            }
                        }
                    }
                }
            } catch (_: EOFException) {
                activeIncoming?.let { incoming ->
                    incoming.dest?.abort()
                    activeIncoming = null
                    listener.onFileFailed(incoming.id, P2pDirection.RECEIVED, "Sender disconnected")
                }
                if (!isClosing.get()) {
                    stopAll(notify = true, reason = "$activePeerName disconnected")
                }
            } catch (t: Throwable) {
                activeIncoming?.let { incoming ->
                    incoming.dest?.abort()
                    activeIncoming = null
                    listener.onFileFailed(incoming.id, P2pDirection.RECEIVED, t.message ?: "Receive failed")
                }
                if (!isClosing.get()) {
                    stopAll(notify = true, reason = t.message ?: "Transfer connection lost")
                }
            }
        }
    }

    private suspend fun sendCancelPacket(id: String, reason: String) {
        val payload = JSONObject().apply {
            put("id", id)
            put("reason", reason)
        }.toString().toByteArray(Charsets.UTF_8)
        sendPacket(PKT_CANCEL_FILE, payload)
    }

    private suspend fun sendAck(id: String, ok: Boolean, bytes: Long) {
        runCatching {
            val payload = JSONObject().apply {
                put("id", id)
                put("ok", ok)
                put("bytesReceived", bytes)
            }.toString().toByteArray(Charsets.UTF_8)
            sendPacket(PKT_FILE_ACK, payload)
        }
    }

    private suspend fun sendPacket(type: Int, payload: ByteArray) {
        writeMutex.withLock {
            val out = dataOut ?: throw IllegalStateException("Socket disconnected")
            out.writeByte(type)
            out.writeInt(payload.size)
            if (payload.isNotEmpty()) {
                out.write(payload)
            }
            out.flush()
        }
    }

    private suspend fun sendRawFrame(type: Int, buffer: ByteArray, length: Int) {
        writeMutex.withLock {
            val out = dataOut ?: throw IllegalStateException("Socket disconnected")
            out.writeByte(type)
            out.writeInt(length)
            if (length > 0) {
                out.write(buffer, 0, length)
            }
            out.flush()
        }
    }

    private fun tuneSocket(socket: Socket) {
        runCatching { socket.tcpNoDelay = true }
        runCatching { socket.keepAlive = true }
        runCatching { socket.sendBufferSize = SOCKET_BUFFER_BYTES }
        runCatching { socket.receiveBufferSize = SOCKET_BUFFER_BYTES }
    }

    private fun bindAvailablePort(preferredPort: Int): ServerSocket? {
        val anyAddr = InetAddress.getByName("0.0.0.0")
        for (port in preferredPort..(preferredPort + 16)) {
            val sock = runCatching {
                ServerSocket().apply {
                    reuseAddress = true
                    receiveBufferSize = SOCKET_BUFFER_BYTES
                    bind(InetSocketAddress(anyAddr, port), 8)
                }
            }.getOrNull()
            if (sock != null) return sock
        }
        return runCatching {
            ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(anyAddr, 0), 8)
            }
        }.getOrNull()
    }

    companion object {
        const val PROTOCOL_MAGIC = "AKIT_P2P_V1"
        const val SOCKET_BUFFER_BYTES = 1024 * 1024 // 1 MB TCP kernel socket buffers
        const val IO_CHUNK_BYTES = 512 * 1024 // 512 KB reusable disk/socket streaming buffer
        private const val HANDSHAKE_TIMEOUT_MS = 15_000
        private const val HEARTBEAT_INTERVAL_MS = 4_000L
        private const val PROGRESS_INTERVAL_MS = 140L
        private const val PROGRESS_DELTA_PERCENT = 2
        private const val MAX_CONTROL_PACKET_BYTES = 8 * 1024 * 1024

        private const val PKT_HANDSHAKE = 0x01
        private const val PKT_BATCH_MANIFEST = 0x02
        private const val PKT_FILE_HEADER = 0x03
        private const val PKT_FILE_CHUNK = 0x04
        private const val PKT_FILE_ACK = 0x05
        private const val PKT_CANCEL_FILE = 0x06
        private const val PKT_HEARTBEAT = 0x07
        private const val PKT_SESSION_CLOSE = 0x08
        private const val PKT_TEXT_SNIPPET = 0x09
        private const val PKT_FILE_END = 0x0A
    }
}
