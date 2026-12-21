package com.skonester.shiira.browser.devices

import android.graphics.Bitmap
import boofcv.alg.fiducial.qrcode.QrCode
import boofcv.alg.fiducial.qrcode.QrCodeEncoder
import boofcv.alg.fiducial.qrcode.QrCodeGeneratorImage
import boofcv.factory.fiducial.FactoryFiducial
import boofcv.struct.image.GrayU8
import java.nio.ByteBuffer

/**
 * Pairing QR codes, read and drawn with BoofCV (Apache-2.0). BoofCV is pure Java, so the
 * scanner works on every CPU the app ships for (arm64-v8a, armeabi-v7a, x86_64) with no
 * native libraries. Its QR detector is built for perspective, blur and glare, which is what
 * a code on a monitor looks like through a phone camera.
 */
class PairingQrReader {
    private val detector = FactoryFiducial.qrcode(null, GrayU8::class.java)
    private val gray = GrayU8(1, 1)

    /**
     * Decodes every QR code in a camera frame's luminance (Y) plane.
     * [rowStride] is the plane's bytes per row, which can be wider than [width].
     */
    fun read(luminance: ByteBuffer, width: Int, height: Int, rowStride: Int): List<String> {
        gray.reshape(width, height)
        for (y in 0 until height) {
            luminance.position(y * rowStride)
            luminance.get(gray.data, y * width, width)
        }
        detector.process(gray)
        return detector.detections.mapNotNull { it.message?.takeIf { text -> text.isNotEmpty() } }
    }
}

/** Draws [text] as a black-on-white QR code about [size] pixels square, with a quiet zone. */
fun pairingQrBitmap(text: String, size: Int): Bitmap {
    val qr = QrCodeEncoder().setError(QrCode.ErrorLevel.M).addAutomatic(text).fixate()
    val modules = QrCode.totalModules(qr.version) + 2 * QUIET_ZONE_MODULES
    val scale = (size / modules).coerceAtLeast(1)
    val generator = QrCodeGeneratorImage(scale)
    generator.borderModule = QUIET_ZONE_MODULES
    generator.render(qr)
    val image = generator.gray
    val pixels = IntArray(image.width * image.height) { i ->
        if (image.data[i].toInt() and 0xFF < 128) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    return Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
}

private const val QUIET_ZONE_MODULES = 2
