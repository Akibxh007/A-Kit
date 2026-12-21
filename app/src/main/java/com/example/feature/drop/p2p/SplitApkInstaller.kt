package com.example.feature.drop.p2p

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Native FOSS Split APK (`.apks` / `.xapk` ZIP bundle) installer backed by Android's
 * official [PackageInstaller.Session] API. Zero third-party apps or Play Services required.
 */
object SplitApkInstaller {

    private const val STREAM_BUFFER_BYTES = 512 * 1024
    private const val ACTION_INSTALL_RESULT = "com.example.feature.drop.p2p.INSTALL_RESULT"

    suspend fun installSplitApks(
        context: Context,
        uriString: String?,
        localPath: String?,
        fileName: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !app.packageManager.canRequestPackageInstalls()) {
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    "Allow A-Kit to install unknown apps, then tap INSTALL again.",
                    Toast.LENGTH_LONG,
                ).show()
                runCatching {
                    app.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${app.packageName}"),
                        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) },
                    )
                }
            }
            return@withContext Result.failure(SecurityException("Install unknown apps permission required"))
        }

        val inputStream = openArchiveStream(app, uriString, localPath)
            ?: return@withContext Result.failure(IllegalStateException("Bundle file unavailable"))

        val packageInstaller = app.packageManager.packageInstaller
        var session: PackageInstaller.Session? = null
        var sessionId = -1

        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            sessionId = packageInstaller.createSession(params)
            session = packageInstaller.openSession(sessionId)

            var apkEntryCount = 0
            val buffer = ByteArray(STREAM_BUFFER_BYTES)

            ZipInputStream(BufferedInputStream(inputStream, STREAM_BUFFER_BYTES)).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val rawName = entry.name.orEmpty()
                    val isApkEntry = !entry.isDirectory && rawName.lowercase(Locale.US).endsWith(".apk")
                    if (isApkEntry) {
                        val safeEntryName = rawName
                            .substringAfterLast('/')
                            .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
                            .ifBlank { "split_$apkEntryCount.apk" }
                        session.openWrite(safeEntryName, 0, -1).use { out ->
                            while (true) {
                                val read = zis.read(buffer)
                                if (read <= 0) break
                                out.write(buffer, 0, read)
                            }
                            session.fsync(out)
                        }
                        apkEntryCount++
                    }
                    zis.closeEntry()
                }
            }

            if (apkEntryCount == 0) {
                runCatching { session.abandon() }
                withContext(Dispatchers.Main) {
                    Toast.makeText(app, "No APK files found inside $fileName", Toast.LENGTH_LONG).show()
                }
                return@withContext Result.failure(IllegalStateException("Archive contains no APK entries"))
            }

            val callbackIntent = Intent(app, InstallResultReceiver::class.java).apply {
                action = ACTION_INSTALL_RESULT
                putExtra(InstallResultReceiver.EXTRA_FILE_NAME, fileName)
            }
            val pendingFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                app,
                sessionId,
                callbackIntent,
                pendingFlags,
            )

            session.commit(pendingIntent.intentSender)
            session.close()
            session = null
            Result.success(Unit)
        } catch (t: Throwable) {
            runCatching { session?.abandon() }
            runCatching { session?.close() }
            if (sessionId >= 0) {
                runCatching { packageInstaller.abandonSession(sessionId) }
            }
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    app,
                    "Split APK install failed: ${t.message ?: "invalid bundle"}",
                    Toast.LENGTH_LONG,
                ).show()
            }
            Result.failure(t)
        }
    }

    private fun openArchiveStream(context: Context, uriString: String?, localPath: String?): InputStream? {
        if (!uriString.isNullOrBlank()) {
            val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            if (uri != null) {
                runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()?.let { return it }
            }
        }
        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists() && file.canRead()) {
                return runCatching { FileInputStream(file) }.getOrNull()
            }
        }
        return null
    }
}

/**
 * Receives [PackageInstaller] session commit callbacks and launches the official system
 * Package Installer prompt when `STATUS_PENDING_USER_ACTION` is returned.
 */
class InstallResultReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val fileName = intent.getStringExtra(EXTRA_FILE_NAME) ?: "App"

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }.onFailure {
                        Toast.makeText(context, "Unable to open system installer.", Toast.LENGTH_LONG).show()
                    }
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, "$fileName installed successfully!", Toast.LENGTH_SHORT).show()
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> Unit

            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                Toast.makeText(
                    context,
                    "Install failed${if (!message.isNullOrBlank()) ": $message" else ""}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }

    companion object {
        const val EXTRA_FILE_NAME = "extra_file_name"
    }
}
