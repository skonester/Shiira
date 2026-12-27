package com.skonester.shiira.browser.arc

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EaselTest {
    private val stroke = penItem("pen", 100f, 100f, listOf(0f, 0f, 50f, -20f, 100f, 0f), "pink", 6f)
    private val arrow = shapeItem("arrow", EaselType.ARROW, 200f, 200f, 100f, 100f, "cyan", 3f)
    private val rect = shapeItem("rect", EaselType.RECT, 300f, 300f, 200f, 250f, "green", 3f)
    private val note = EaselItem("note", EaselType.NOTE, 0f, 0f, 180f, 140f, "yellow", text = "Milk\n\"eggs\"")
    private val image = EaselItem(
        "image", EaselType.IMAGE, 10f, 20f, 300f, 200f, image = "p12.webp",
        sourceUrl = "https://a.example/page", sourceTitle = "A page"
    )

    private fun roundTrip(easel: Easel) = EaselJson.read(JSONObject(JSONObject().also { EaselJson.write(easel, it) }.toString()))

    @Test
    fun aStrokeIsMeasuredFromItsOwnCorner() {
        assertEquals(100f, stroke.x)
        assertEquals(80f, stroke.y)
        assertEquals(100f, stroke.width)
        assertEquals(20f, stroke.height)
        assertEquals(listOf(0f, 20f, 50f, 0f, 100f, 20f), stroke.points)
    }

    @Test
    fun aDotAndAnOddNumberOfValuesAreStillStrokes() {
        val dot = penItem("dot", 5f, 5f, listOf(0f, 0f), "cyan", 3f)
        assertEquals(1f, dot.width)
        assertTrue(dot.isHit(5f, 5f, 4f))
        assertEquals(2, penItem("odd", 0f, 0f, listOf(0f, 0f, 9f), "cyan", 3f).points.size)
    }

    @Test
    fun shapesMayBeDrawnFromAnyCorner() {
        assertEquals(200f, rect.x)
        assertEquals(250f, rect.y)
        assertEquals(100f, rect.width)
        assertEquals(50f, rect.height)
        // An arrow keeps pointing where it was drawn.
        assertEquals(-100f, arrow.width)
        assertEquals(100f, arrow.left)
        assertEquals(200f, arrow.right)
    }

    @Test
    fun linesAreHitNearTheLineAndShapesAnywhereInside() {
        assertTrue(arrow.isHit(150f, 152f, 5f))
        assertFalse(arrow.isHit(110f, 190f, 5f))
        assertTrue(stroke.isHit(125f, 92f, 5f))
        assertFalse(stroke.isHit(150f, 98f, 5f))
        assertTrue(rect.isHit(250f, 275f, 5f))
        assertFalse(rect.isHit(250f, 320f, 5f))
    }

    @Test
    fun aStretchedStrokeIsHitWhereItIsDrawn() {
        val wide = stroke.resizedTo(300f, 100f)
        assertEquals(200f, wide.width)
        assertTrue(wide.isHit(200f, 80f, 5f))
        assertFalse(wide.isHit(150f, 80f, 5f))
    }

    @Test
    fun theTopmostItemIsHit() {
        val below = rect.copy(id = "below")
        assertEquals("rect", hitEasel(listOf(below, rect), 250f, 275f, 5f)?.id)
        assertNull(hitEasel(listOf(below, rect), 900f, 900f, 5f))
    }

    @Test
    fun resizingAPictureKeepsItsShapeAndNothingDisappears() {
        val larger = image.resizedTo(610f, 100f)
        assertEquals(600f, larger.width)
        assertEquals(400f, larger.height)
        assertEquals(10f, rect.resizedTo(-500f, -500f).width)
        assertEquals(-300f, arrow.resizedTo(-100f, 50f).width)
    }

    @Test
    fun zoomingKeepsThePointUnderTheFingers() {
        val view = EaselView(40f, -20f, 1.5f)
        val pointX = (200f - view.x) / view.zoom
        val pointY = (300f - view.y) / view.zoom
        val next = view.transformed(200f, 300f, 0f, 0f, 2f)
        assertEquals(3f, next.zoom)
        assertEquals(200f, pointX * next.zoom + next.x, 0.01f)
        assertEquals(300f, pointY * next.zoom + next.y, 0.01f)
        assertEquals(MAX_EASEL_ZOOM, view.transformed(0f, 0f, 0f, 0f, 100f).zoom)
        assertEquals(MIN_EASEL_ZOOM, view.transformed(0f, 0f, 0f, 0f, 0.0001f).zoom)
    }

    @Test
    fun showEverythingFitsTheScreen() {
        val items = listOf(stroke, arrow, rect, note)
        val view = fitEasel(items, 400f, 700f)
        val bounds = easelBounds(items)
        assertTrue(bounds.x * view.zoom + view.x >= -0.1f)
        assertTrue((bounds.x + bounds.width) * view.zoom + view.x <= 400.1f)
        assertTrue((bounds.y + bounds.height) * view.zoom + view.y <= 700.1f)
        assertTrue(fitEasel(emptyList(), 400f, 700f).zoom > 0f)
    }

    @Test
    fun everythingSurvivesSavingAndLoading() {
        val easel = Easel(listOf(stroke, arrow, rect.copy(filled = true), note, image), EaselView(12.5f, -7.25f, 1.5f))
        assertEquals(easel, roundTrip(easel))
    }

    @Test
    fun aBadItemDoesNotLoseTheRest() {
        val root = JSONObject().also { EaselJson.write(Easel(listOf(rect, note)), it) }
        val items = root.getJSONArray("items")
        items.put(JSONObject().put("id", "x").put("type", "hologram"))
        items.put(JSONObject().put("id", "y").put("type", "image").put("img", "../../secret.png"))
        items.put(JSONObject().put("id", "z").put("type", "pen").put("pts", JSONArray(listOf("a", "b"))))
        items.put(JSONObject().put("id", "rect").put("type", "rect"))
        items.put("nonsense")
        assertEquals(listOf("rect", "note"), EaselJson.read(root).items.map { it.id })
        assertEquals(Easel(), EaselJson.read(JSONObject()))
    }

    @Test
    fun aPictureOnlyLinksToWebPages() {
        val root = JSONObject().also { EaselJson.write(Easel(listOf(image)), it) }
        root.getJSONArray("items").getJSONObject(0).put("sourceUrl", "javascript:alert(1)")
        assertNull(EaselJson.read(root).items.single().sourceUrl)
    }

    @Test
    fun aFileFromTheDesktopCanBeRead() {
        val desktop = """{"items":[{"id":"e-1","type":"note","x":4,"y":5,"w":180,"h":140,"color":"yellow","text":"Hi","size":18},
            {"id":"e-2","type":"pen","x":0,"y":0,"w":20,"h":10,"color":"cyan","sw":2,"pts":[0,0,10,5,20,10],"pw":20,"ph":10}],
            "view":{"x":1,"y":2,"z":0.5}}"""
        val easel = EaselJson.read(JSONObject(desktop))
        assertEquals(listOf(EaselType.NOTE, EaselType.PEN), easel.items.map { it.type })
        assertEquals("Hi", easel.items[0].text)
        assertEquals(EaselView(1f, 2f, 0.5f), easel.view)
    }

    @Test
    fun picturesOfHugeEaselsStayWithinLimits() {
        for (size in listOf(100f, 5_000f, 500_000f)) {
            val scale = easelExportScale(EaselBounds(0f, 0f, size, size / 3f))
            assertTrue(size * scale <= 8_193f)
            assertTrue(size * scale * (size / 3f) * scale <= 16_100_000f)
        }
    }

    @Test
    fun undoRemembersFiftySteps() {
        var history = EaselHistory()
        repeat(80) { history = history.remember(listOf(rect.copy(x = it.toFloat()))) }
        assertEquals(50, history.undo.size)
        assertEquals(79f, history.undo.last().single().x)
        assertNotNull(EASEL_COLORS["cyan"])
    }
}
