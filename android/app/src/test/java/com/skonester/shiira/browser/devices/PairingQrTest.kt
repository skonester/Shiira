package com.skonester.shiira.browser.devices

import boofcv.alg.fiducial.qrcode.QrCode
import boofcv.alg.fiducial.qrcode.QrCodeEncoder
import boofcv.alg.fiducial.qrcode.QrCodeGeneratorImage
import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** BoofCV reads pairing codes the way the camera hands them over: a Y plane with row padding. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PairingQrTest {
    // Same shape and length as a real invite link.
    private val link = "peerpayload://pair#" + "A".repeat(40) + "-" + "b9".repeat(120)

    private class Frame(val buffer: ByteBuffer, val width: Int, val height: Int, val rowStride: Int)

    /** A grey camera-sized frame with the code in it; [padding] extra bytes end each row. */
    private fun frame(padding: Int): Frame {
        val qr = QrCodeEncoder().setError(QrCode.ErrorLevel.M).addAutomatic(link).fixate()
        val generator = QrCodeGeneratorImage(6)
        generator.borderModule = 4
        generator.render(qr)
        val gray = generator.gray
        val width = gray.width + 200
        val height = gray.height + 160
        val rowStride = width + padding
        val bytes = ByteArray(rowStride * height) { 0x70 }
        for (y in 0 until gray.height) for (x in 0 until gray.width) {
            bytes[(y + 80) * rowStride + x + 100] = gray.data[gray.startIndex + y * gray.stride + x]
        }
        return Frame(ByteBuffer.wrap(bytes), width, height, rowStride)
    }

    private fun read(f: Frame) = PairingQrReader().read(f.buffer, f.width, f.height, f.rowStride)

    @Test
    fun readsAPairingLinkFromATightFrame() {
        assertEquals(listOf(link), read(frame(padding = 0)))
    }

    @Test
    fun readsAPairingLinkWhenCameraRowsArePadded() {
        assertEquals(listOf(link), read(frame(padding = 64)))
    }

    @Test
    fun theCodeShownOnThePhoneReadsBack() {
        val bitmap = pairingQrBitmap(link, 640)
        assertEquals(bitmap.width, bitmap.height)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val luminance = ByteArray(pixels.size) { (pixels[it] and 0xFF).toByte() }
        assertEquals(
            listOf(link),
            PairingQrReader().read(ByteBuffer.wrap(luminance), bitmap.width, bitmap.height, bitmap.width),
        )
    }
}
