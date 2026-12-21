package com.example.feature.drop.p2p

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.MonoLabelStyle
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import java.util.EnumMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Embedded live CameraX + ZXing QR Scanner for the Sender Connect Screen.
 * Supports torch toggle, tap-to-focus, multi-pass binarization, and zero GMS/ML Kit.
 */
@Composable
fun FastP2pQrScannerView(
    hasCameraPermission: Boolean,
    onRequestCameraPermission: () -> Unit,
    onQrScanned: (P2pQrPayload) -> Unit,
    modifier: Modifier = Modifier,
    resetKey: Int = 0,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnQrScanned by rememberUpdatedState(onQrScanned)

    var torchEnabled by remember { mutableStateOf(false) }
    var invalidHint by remember { mutableStateOf(false) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val scanAccepted = remember(resetKey) { AtomicBoolean(false) }

    val qrReader = remember {
        MultiFormatReader().apply {
            val hints = EnumMap<DecodeHintType, Any>(DecodeHintType::class.java).apply {
                put(DecodeHintType.POSSIBLE_FORMATS, listOf(BarcodeFormat.QR_CODE))
                put(DecodeHintType.TRY_HARDER, true)
                put(DecodeHintType.CHARACTER_SET, "UTF-8")
            }
            setHints(hints)
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF070A0F),
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .testTag("p2p_qr_scanner_view"),
    ) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0E14))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.CameraAlt,
                    contentDescription = "Camera permission required",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(34.dp),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Camera needed to scan receiver QR",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FilledTonalButton(
                    onClick = onRequestCameraPermission,
                    modifier = Modifier.testTag("p2p_grant_camera_button"),
                ) {
                    Text("Allow Camera")
                }
            }
            return@Surface
        }

        val previewView = remember {
            PreviewView(context).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            }
        }

        LaunchedEffect(torchEnabled, boundCamera) {
            runCatching {
                val cam = boundCamera
                if (cam != null && cam.cameraInfo.hasFlashUnit()) {
                    cam.cameraControl.enableTorch(torchEnabled)
                }
            }
        }

        DisposableEffect(lifecycleOwner) {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            val mainExecutor = ContextCompat.getMainExecutor(context)

            val listener = Runnable {
                runCatching {
                    val provider = providerFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val selector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            ),
                        )
                        .build()
                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(selector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
                        .build()
                        .also { ia ->
                            ia.setAnalyzer(analyzerExecutor) { proxy ->
                                try {
                                    if (!scanAccepted.get()) {
                                        val text = decodeQrFromProxy(proxy, qrReader)
                                        if (!text.isNullOrBlank()) {
                                            val parsed = P2pQrPayload.decode(text)
                                            if (parsed != null) {
                                                // Atomic lock right on the analyzer thread so requestNetwork() fires strictly once
                                                if (scanAccepted.compareAndSet(false, true)) {
                                                    mainExecutor.execute {
                                                        pulseVibration(context)
                                                        runCatching { provider.unbindAll() }
                                                        latestOnQrScanned(parsed)
                                                    }
                                                }
                                            } else {
                                                mainExecutor.execute {
                                                    invalidHint = true
                                                }
                                            }
                                        }
                                    }
                                } finally {
                                    proxy.close()
                                }
                            }
                        }
                    provider.unbindAll()
                    boundCamera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        analysis,
                    )
                }
            }
            providerFuture.addListener(listener, mainExecutor)

            onDispose {
                runCatching {
                    if (providerFuture.isDone) providerFuture.get().unbindAll()
                }
                boundCamera = null
                analyzerExecutor.shutdown()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(boundCamera) {
                    detectTapGestures { offset ->
                        val cam = boundCamera ?: return@detectTapGestures
                        runCatching {
                            val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            cam.cameraControl.startFocusAndMetering(action)
                        }
                    }
                },
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize(),
            )

            // Precision corner brackets overlay
            val accent = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val boxSize = size.minDimension * 0.62f
                val left = (size.width - boxSize) / 2f
                val top = (size.height - boxSize) / 2f
                val right = left + boxSize
                val bottom = top + boxSize
                val corner = 24.dp.toPx()
                val stroke = 3.5.dp.toPx()
                drawLine(accent, Offset(left, top + corner), Offset(left, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, top), Offset(left + corner, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right - corner, top), Offset(right, top), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right, top), Offset(right, top + corner), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, bottom - corner), Offset(left, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(left, bottom), Offset(left + corner, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right - corner, bottom), Offset(right, bottom), stroke, StrokeCap.Round)
                drawLine(accent, Offset(right, bottom), Offset(right, bottom - corner), stroke, StrokeCap.Round)
            }

            // Torch toggle (48dp touch target)
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.56f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                IconButton(
                    onClick = { torchEnabled = !torchEnabled },
                    modifier = Modifier.testTag("p2p_qr_torch_button"),
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = if (torchEnabled) "Disable torch" else "Enable torch",
                        tint = if (torchEnabled) MaterialTheme.colorScheme.primary else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 10.dp),
            ) {
                Text(
                    text = if (invalidHint) "SCAN A-KIT FAST P2P QR" else "ALIGN RECEIVER QR • TAP TO FOCUS",
                    style = MonoLabelStyle,
                    color = if (invalidHint) MaterialTheme.colorScheme.error else Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

private fun decodeQrFromProxy(proxy: ImageProxy, reader: MultiFormatReader): String? {
    val w = proxy.width
    val h = proxy.height
    if (w <= 0 || h <= 0) return null
    val y = copyYCompact(proxy, w, h) ?: return null
    val src = PlanarYUVLuminanceSource(y, w, h, 0, 0, w, h, false)
    decodeSafe(reader, BinaryBitmap(HybridBinarizer(src)))?.let { return it }
    decodeSafe(reader, BinaryBitmap(GlobalHistogramBinarizer(src)))?.let { return it }
    decodeSafe(reader, BinaryBitmap(HybridBinarizer(src.invert())))?.let { return it }
    return null
}

private fun decodeSafe(reader: MultiFormatReader, bitmap: BinaryBitmap): String? {
    return try {
        reader.decodeWithState(bitmap).text
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }
}

private fun copyYCompact(proxy: ImageProxy, width: Int, height: Int): ByteArray? {
    val plane = proxy.planes.firstOrNull() ?: return null
    val buf = plane.buffer.duplicate().apply { rewind() }
    val rowStride = plane.rowStride
    val pixelStride = plane.pixelStride
    val out = ByteArray(width * height)
    if (pixelStride == 1 && rowStride == width) {
        buf.get(out, 0, minOf(out.size, buf.remaining()))
        return out
    }
    val row = ByteArray(rowStride)
    val limit = buf.limit()
    for (r in 0 until height) {
        val start = r * rowStride
        if (start >= limit) break
        val avail = minOf(rowStride, limit - start)
        buf.position(start)
        buf.get(row, 0, avail)
        val dst = r * width
        if (pixelStride == 1) {
            System.arraycopy(row, 0, out, dst, minOf(width, avail))
        } else {
            for (c in 0 until width) {
                val idx = c * pixelStride
                if (idx >= avail) break
                out[dst + c] = row[idx]
            }
        }
    }
    return out
}

private fun pulseVibration(context: Context) {
    runCatching {
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vib?.hasVibrator() == true) {
            vib.vibrate(VibrationEffect.createOneShot(45L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
