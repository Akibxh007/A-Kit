package com.example.feature.drop

import android.graphics.Bitmap
import android.graphics.Color

/**
 * Kotlin facade delegating ISO/IEC 18004 QR Code bitmap generation to [DropQrMatrixGenerator].
 */
object DropQrGenerator {

    fun generateQrBitmap(
        content: String,
        pixelSize: Int = 512,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE,
    ): Bitmap = DropQrMatrixGenerator.generateQrBitmap(content, pixelSize, darkColor, lightColor)
}
