package com.skonester.shiira.browser.arc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCaptureTest {
    private val frame = CropFrame(0.25f, 0.25f, 0.75f, 0.75f)
    private val none = 0.05f

    @Test
    fun aFingerTakesHoldOfTheNearestSide() {
        assertEquals(CropGrip(left = true, top = true), frame.gripAt(0.26f, 0.24f, none, none))
        assertEquals(CropGrip(right = true), frame.gripAt(0.77f, 0.5f, none, none))
        assertEquals(CropGrip.MOVE, frame.gripAt(0.5f, 0.5f, none, none))
        assertNull(frame.gripAt(0.1f, 0.5f, none, none))
        // A narrow frame's sides are both in reach, and only one of them moves.
        val narrow = CropFrame(0.5f, 0.1f, 0.52f, 0.9f)
        assertEquals(CropGrip(right = true), narrow.gripAt(0.53f, 0.5f, none, none))
        assertEquals(CropGrip(left = true), narrow.gripAt(0.49f, 0.5f, none, none))
    }

    @Test
    fun insideTheWholePictureADragStartsANewFrame() {
        assertNull(CropFrame().gripAt(0.5f, 0.5f, none, none))
        assertEquals(CropGrip(left = true), CropFrame().gripAt(0.01f, 0.5f, none, none))
    }

    @Test
    fun theFrameStaysInThePicture() {
        assertEquals(CropFrame(0.5f, 0f, 1f, 0.5f), frame.dragged(CropGrip.MOVE, 0.9f, -0.9f, none, none))
        assertEquals(1f, frame.dragged(CropGrip(right = true), 2f, 0f, none, none).right)
        assertEquals(0.7f, frame.dragged(CropGrip(left = true), 2f, 0f, none, none).left, 0.001f)
        assertEquals(0.3f, frame.dragged(CropGrip(bottom = true), 0f, -2f, none, none).bottom, 0.001f)
    }

    @Test
    fun aNewFrameMayBeDrawnFromAnyCorner() {
        assertEquals(CropFrame(0.2f, 0.3f, 0.6f, 0.8f), CropFrame.between(0.6f, 0.8f, 0.2f, 0.3f, none, none))
        assertNull(CropFrame.between(0.5f, 0.5f, 0.51f, 0.9f, none, none))
        assertNotNull(CropFrame.between(-1f, -1f, 2f, 2f, none, none))
    }

    @Test
    fun pixelsAreAlwaysInsideThePicture() {
        assertEquals(CropPixels(0, 0, 1080, 2000), CropFrame().pixels(1080, 2000))
        assertEquals(CropPixels(270, 500, 540, 1000), frame.pixels(1080, 2000))
        val (x, y, width, height) = CropFrame(0.999f, 0.999f, 1f, 1f).pixels(3, 3)
        assertTrue(width >= 1 && height >= 1 && x + width <= 3 && y + height <= 3)
    }
}
