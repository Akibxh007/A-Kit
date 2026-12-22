package com.example.feature.drop.p2p

import android.content.Context
import com.example.core.AtomicFileStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Lightweight, atomic JSON persistence for Fast P2P Sent & Received transfer history.
 * Uses [AtomicFileStore] to prevent corruption on unexpected process kills.
 */
object P2pHistoryStore {

    private const val FILE_NAME = "p2p_history_v1.json"
    private const val MAX_RECORDS = 200
    private const val MAX_FILE_BYTES = 256L * 1024L

    private val lock = Any()

    fun load(context: Context): List<P2pHistoryRecord> {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        val raw = synchronized(lock) {
            AtomicFileStore.readTextSafely(file, maxBytes = MAX_FILE_BYTES, deleteIfCorrupt = true)
        } ?: return emptyList()

        return runCatching {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name", "").takeIf { it.isNotBlank() } ?: continue
                    val cat = runCatching {
                        P2pCategory.valueOf(obj.optString("category", P2pCategory.FILES.name))
                    }.getOrDefault(P2pCategory.FILES)
                    val dir = runCatching {
                        P2pDirection.valueOf(obj.optString("direction", P2pDirection.RECEIVED.name))
                    }.getOrDefault(P2pDirection.RECEIVED)
                    add(
                        P2pHistoryRecord(
                            id = id,
                            name = name,
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            mimeType = obj.optString("mimeType", "application/octet-stream"),
                            category = cat,
                            direction = dir,
                            peerName = obj.optString("peerName", "A-Kit Device"),
                            timestampMs = obj.optLong("timestampMs", 0L),
                            uriString = obj.optString("uriString", "").takeIf { it.isNotBlank() },
                            localPath = obj.optString("localPath", "").takeIf { it.isNotBlank() },
                            isTextSnippet = obj.optBoolean("isTextSnippet", false),
                            textContent = obj.optString("textContent", "").takeIf { it.isNotEmpty() },
                        ),
                    )
                }
            }.sortedByDescending { it.timestampMs }
        }.getOrElse { emptyList() }
    }

    fun append(context: Context, records: List<P2pHistoryRecord>): List<P2pHistoryRecord> {
        if (records.isEmpty()) return load(context)
        val merged = (records + load(context))
            .distinctBy { it.id }
            .sortedByDescending { it.timestampMs }
            .take(MAX_RECORDS)
        saveInternal(context, merged)
        return merged
    }

    fun deleteById(context: Context, id: String): List<P2pHistoryRecord> {
        val updated = load(context).filterNot { it.id == id }
        saveInternal(context, updated)
        return updated
    }

    fun clearAll(context: Context): List<P2pHistoryRecord> {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            runCatching { if (file.exists()) file.delete() }
        }
        return emptyList()
    }

    private fun saveInternal(context: Context, records: List<P2pHistoryRecord>) {
        val arr = JSONArray()
        records.take(MAX_RECORDS).forEach { rec ->
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("name", rec.name)
                    put("sizeBytes", rec.sizeBytes)
                    put("mimeType", rec.mimeType)
                    put("category", rec.category.name)
                    put("direction", rec.direction.name)
                    put("peerName", rec.peerName)
                    put("timestampMs", rec.timestampMs)
                    if (!rec.uriString.isNullOrBlank()) put("uriString", rec.uriString)
                    if (!rec.localPath.isNullOrBlank()) put("localPath", rec.localPath)
                    if (rec.isTextSnippet) put("isTextSnippet", true)
                    if (!rec.textContent.isNullOrEmpty()) put("textContent", rec.textContent)
                },
            )
        }
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        synchronized(lock) {
            AtomicFileStore.writeTextAtomically(file, arr.toString())
        }
    }
}
