package com.example.feature.aod

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max

/**
 * Safely downsamples, stores, loads, and removes the user's optional custom Charging AOD
 * background image inside `filesDir/aod_bg.jpg` with minimal RAM usage and zero storage permissions.
 */
object AodBackgroundImageStore {

    private const val FILE_NAME = "aod_bg.jpg"
    private const val MAX_DIMENSION_PX = 1440
    private const val JPEG_QUALITY = 86

    fun backgroundFile(context: Context): File = File(context.applicationContext.filesDir, FILE_NAME)

    fun exists(context: Context): Boolean = backgroundFile(context).let { it.exists() && it.length() > 0L }

    suspend fun saveFromUri(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val app = context.applicationContext
            val resolver = app.contentResolver

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return@runCatching false
            }

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while ((longest / sampleSize) > MAX_DIMENSION_PX * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching false

            val scaled = if (max(decoded.width, decoded.height) > MAX_DIMENSION_PX) {
                val ratio = MAX_DIMENSION_PX.toFloat() / max(decoded.width, decoded.height).toFloat()
                val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
                val out = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (out != decoded) decoded.recycle()
                out
            } else {
                decoded
            }

            val temp = File(app.filesDir, "$FILE_NAME.tmp")
            FileOutputStream(temp).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.flush()
            }
            scaled.recycle()

            val target = backgroundFile(app)
            if (target.exists()) target.delete()
            temp.renameTo(target)
        }.getOrDefault(false)
    }

    suspend fun loadBitmap(context: Context, maxSidePx: Int = 1080): Bitmap? = withContext(Dispatchers.IO) {
        val file = backgroundFile(context)
        if (!file.exists() || file.length() <= 0L) return@withContext null
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while ((longest / sample) > maxSidePx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    suspend fun clear(context: Context): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val file = backgroundFile(context)
            !file.exists() || file.delete()
        }.getOrDefault(false)
    }
}
