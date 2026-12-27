package com.skonester.shiira.browser.arc

import android.graphics.Bitmap
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A picture of the page on screen, open for choosing a part of it and what to do with it. */
@Stable
class PageCapture(val image: Bitmap, val title: String, val url: String) {
    var frame by mutableStateOf(CropFrame())

    fun cropped(): Bitmap {
        val (x, y, width, height) = frame.pixels(image.width, image.height)
        return Bitmap.createBitmap(image, x, y, width, height)
    }
}

/** The sides of a crop frame a finger has hold of. All four together move it. */
data class CropGrip(val left: Boolean = false, val top: Boolean = false, val right: Boolean = false, val bottom: Boolean = false) {
    companion object {
        val MOVE = CropGrip(left = true, top = true, right = true, bottom = true)
    }
}

data class CropPixels(val x: Int, val y: Int, val width: Int, val height: Int)

/** The part of a picture to keep, as fractions of its width and height. */
data class CropFrame(val left: Float = 0f, val top: Float = 0f, val right: Float = 1f, val bottom: Float = 1f) {
    val isWhole: Boolean get() = this == CropFrame()

    /**
     * What a finger at a place takes hold of, or null to start a new frame there. [reachX] and
     * [reachY] say how close to a side counts as on it.
     */
    fun gripAt(x: Float, y: Float, reachX: Float, reachY: Float): CropGrip? {
        val isBeside = x in left - reachX..right + reachX && y in top - reachY..bottom + reachY
        if (!isBeside) return null
        val toLeft = abs(x - left)
        val toRight = abs(x - right)
        val toTop = abs(y - top)
        val toBottom = abs(y - bottom)
        val grip = CropGrip(
            left = toLeft <= reachX && toLeft <= toRight,
            top = toTop <= reachY && toTop <= toBottom,
            right = toRight <= reachX && toRight < toLeft,
            bottom = toBottom <= reachY && toBottom < toTop
        )
        // Moving the whole picture would do nothing, so inside it a drag marks out an area.
        return if (grip != CropGrip()) grip else CropGrip.MOVE.takeUnless { isWhole }
    }

    /** This frame after the finger has moved, kept inside the picture and no smaller than a fingertip. */
    fun dragged(grip: CropGrip, x: Float, y: Float, minWidth: Float, minHeight: Float): CropFrame {
        if (grip == CropGrip.MOVE) {
            val moveX = x.coerceIn(-left, 1f - right)
            val moveY = y.coerceIn(-top, 1f - bottom)
            return CropFrame(left + moveX, top + moveY, right + moveX, bottom + moveY)
        }
        return CropFrame(
            left = if (grip.left) (left + x).coerceIn(0f, max(0f, right - minWidth)) else left,
            top = if (grip.top) (top + y).coerceIn(0f, max(0f, bottom - minHeight)) else top,
            right = if (grip.right) (right + x).coerceIn(min(1f, left + minWidth), 1f) else right,
            bottom = if (grip.bottom) (bottom + y).coerceIn(min(1f, top + minHeight), 1f) else bottom
        )
    }

    fun pixels(width: Int, height: Int): CropPixels {
        val x = (left * width).roundToInt().coerceIn(0, width - 1)
        val y = (top * height).roundToInt().coerceIn(0, height - 1)
        return CropPixels(
            x, y,
            ((right * width).roundToInt() - x).coerceIn(1, width - x),
            ((bottom * height).roundToInt() - y).coerceIn(1, height - y)
        )
    }

    companion object {
        /** A frame between two opposite corners. Null while it is still too small to be meant. */
        fun between(x1: Float, y1: Float, x2: Float, y2: Float, minWidth: Float, minHeight: Float): CropFrame? {
            val frame = CropFrame(
                min(x1, x2).coerceIn(0f, 1f), min(y1, y2).coerceIn(0f, 1f), max(x1, x2).coerceIn(0f, 1f), max(y1, y2).coerceIn(0f, 1f)
            )
            return frame.takeIf { it.right - it.left >= minWidth && it.bottom - it.top >= minHeight }
        }
    }
}
