package com.example.feature.drop.p2p

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File

data class P2pPermissionStatus(
    val wifiGranted: Boolean,
    val cameraGranted: Boolean,
    val mediaGranted: Boolean,
    val notificationsGranted: Boolean,
) {
    val allCoreGranted: Boolean
        get() = wifiGranted && cameraGranted && mediaGranted && notificationsGranted
}

/**
 * Runtime permission helpers and safe `FileProvider` OPEN / INSTALL launchers for Fast P2P.
 */
object FastP2pPermissions {

    fun hasWifiDiscoveryPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun wifiPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    } else {
        arrayOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
    }

    fun hasCameraPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED

    fun mediaPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        arrayOf(
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
        )
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun hasMediaPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_IMAGES) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_MEDIA_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun checkStatus(context: Context): P2pPermissionStatus = P2pPermissionStatus(
        wifiGranted = hasWifiDiscoveryPermission(context),
        cameraGranted = hasCameraPermission(context),
        mediaGranted = hasMediaPermission(context),
        notificationsGranted = hasNotificationPermission(context),
    )

    fun openFile(context: Context, uriString: String?, localPath: String?, fileName: String, mimeType: String) {
        val uri = resolveShareableUri(context, uriString, localPath)
        if (uri == null) {
            Toast.makeText(context, "File is no longer available", Toast.LENGTH_SHORT).show()
            return
        }
        val effectiveMime = P2pMediaRepository.guessMimeType(fileName).takeIf {
            mimeType.isBlank() || mimeType == "application/octet-stream"
        } ?: mimeType
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, effectiveMime)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Open $fileName"))
        }.onFailure {
            Toast.makeText(context, "No app available to open $fileName", Toast.LENGTH_SHORT).show()
        }
    }

    fun installApk(context: Context, uriString: String?, localPath: String?, fileName: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(
                context,
                "Allow A-Kit to install unknown apps, then tap Install again.",
                Toast.LENGTH_LONG,
            ).show()
            runCatching {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}"),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                context.startActivity(settingsIntent)
            }
            return
        }
        val uri = resolveShareableUri(context, uriString, localPath)
        if (uri == null) {
            Toast.makeText(context, "APK file not found", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            val chooser = Intent.createChooser(intent, "Install $fileName").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            runCatching { context.startActivity(intent) }.onFailure {
                Toast.makeText(context, "Could not launch installer for $fileName", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openWithChooser(context: Context, uriString: String?, localPath: String?, fileName: String, mimeType: String) {
        val uri = resolveShareableUri(context, uriString, localPath)
        if (uri == null) {
            Toast.makeText(context, "File is no longer available", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, if (fileName.endsWith(".apks", true)) "*/*" else mimeType)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(
                Intent.createChooser(intent, "Open $fileName with…").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
        }.onFailure {
            Toast.makeText(context, "No compatible app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun resolveShareableUri(context: Context, uriString: String?, localPath: String?): Uri? {
        if (!uriString.isNullOrBlank()) {
            val parsed = runCatching { Uri.parse(uriString) }.getOrNull()
            if (parsed != null && parsed.scheme == "content") return parsed
        }
        if (!localPath.isNullOrBlank()) {
            val file = File(localPath)
            if (file.exists()) {
                return runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrNull()
            }
        }
        return null
    }
}
