package com.example.feature.drop;

import android.graphics.Bitmap;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/**
 * Pure Java ISO/IEC 18004 QR code bitmap renderer backed by ZXing {@link QRCodeWriter}.
 * Uses integer nearest-neighbor scaling so QR modules remain razor-sharp on high-DPI displays.
 */
public final class DropQrMatrixGenerator {

    private DropQrMatrixGenerator() {
    }

    public static Bitmap generateQrBitmap(
            String content,
            int pixelSize,
            int darkColor,
            int lightColor
    ) {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 2);

        BitMatrix bitMatrix;
        try {
            bitMatrix = new QRCodeWriter().encode(
                    content != null ? content : "",
                    BarcodeFormat.QR_CODE,
                    0,
                    0,
                    hints
            );
        } catch (WriterException ex) {
            throw new IllegalStateException("Failed to encode QR payload", ex);
        }

        int matrixWidth = bitMatrix.getWidth();
        int matrixHeight = bitMatrix.getHeight();
        int maxDim = Math.max(1, Math.max(matrixWidth, matrixHeight));
        int scale = Math.max(4, pixelSize / maxDim);
        int outWidth = matrixWidth * scale;
        int outHeight = matrixHeight * scale;
        int[] pixels = new int[outWidth * outHeight];

        if (lightColor != 0) {
            java.util.Arrays.fill(pixels, lightColor);
        }

        for (int y = 0; y < matrixHeight; y++) {
            int startY = y * scale;
            for (int x = 0; x < matrixWidth; x++) {
                if (bitMatrix.get(x, y)) {
                    int startX = x * scale;
                    for (int dy = 0; dy < scale; dy++) {
                        int rowOffset = (startY + dy) * outWidth + startX;
                        for (int dx = 0; dx < scale; dx++) {
                            pixels[rowOffset + dx] = darkColor;
                        }
                    }
                }
            }
        }

        Bitmap bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, outWidth, 0, 0, outWidth, outHeight);
        return bitmap;
    }
}
