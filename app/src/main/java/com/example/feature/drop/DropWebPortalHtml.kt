package com.example.feature.drop

import android.content.Context

/**
 * Loads and safely renders static Universal Drop web portal assets packaged under
 * `app/src/main/assets/web/`.
 */
object DropWebPortalHtml {

    private const val ASSET_DIR = "web"

    fun renderIndex(context: Context, deviceName: String): String {
        val safeName = escapeHtml(deviceName)
        val template = readAssetText(context, "index.html")
        return template.replace("{{DEVICE_NAME}}", safeName)
    }

    fun readAssetBytes(context: Context, assetFileName: String): ByteArray? {
        val allowed = when (assetFileName) {
            "index.html", "styles.css", "app.js" -> assetFileName
            else -> return null
        }
        return runCatching {
            context.assets.open("$ASSET_DIR/$allowed").use { it.readBytes() }
        }.getOrNull()
    }

    private fun readAssetText(context: Context, assetFileName: String): String {
        val bytes = readAssetBytes(context, assetFileName) ?: return fallbackHtml()
        return bytes.toString(Charsets.UTF_8)
    }

    private fun escapeHtml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun fallbackHtml(): String =
        "<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\"/>" +
            "<title>A-Kit Universal Drop</title></head>" +
            "<body><h1>A-Kit Universal Drop</h1><p>Offline portal assets unavailable.</p></body></html>"
}
