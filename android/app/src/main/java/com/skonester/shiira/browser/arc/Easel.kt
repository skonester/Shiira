package com.skonester.shiira.browser.arc

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import org.json.JSONArray
import org.json.JSONObject

/*
 * Easel: a canvas for drawings, text, sticky notes and pictures. The items and their file format
 * are the desktop's (workspace-model.js and easel-editor.js), whose canvas model is adapted from
 * Orbe (MIT). See THIRD_PARTY_NOTICES/orbe-MIT.txt.
 */

const val MAX_EASEL_ITEMS = 5_000
const val MAX_PEN_VALUES = 40_000
const val MIN_EASEL_ZOOM = 0.1f
const val MAX_EASEL_ZOOM = 8f
private const val MAX_EASEL_TEXT = 20_000
private const val FAR = 1_000_000f

enum class EaselType(val saved: String) {
    TEXT("text"), NOTE("note"), RECT("rect"), ELLIPSE("ellipse"), ARROW("arrow"), PEN("pen"), IMAGE("image");

    val hasText: Boolean get() = this == TEXT || this == NOTE
}

/** The desktop's colours, by the names saved in the file. */
val EASEL_COLORS: Map<String, Int> = linkedMapOf(
    "cyan" to 0xFF70E5F2.toInt(),
    "pink" to 0xFFF7A2D2.toInt(),
    "yellow" to 0xFFF4D47B.toInt(),
    "green" to 0xFF9BE0B1.toInt(),
    "white" to 0xFFEEF6FA.toInt(),
    "purple" to 0xFFB7A0F8.toInt()
)
const val EASEL_BACKGROUND = 0xFF071116.toInt()

data class EaselItem(
    val id: String,
    val type: EaselType,
    val x: Float,
    val y: Float,
    /** Negative for an arrow that points left or up. */
    val width: Float,
    val height: Float,
    val color: String = "cyan",
    val strokeWidth: Float = 2f,
    val textSize: Float = 18f,
    val text: String = "",
    val filled: Boolean = false,
    /** A pen stroke's x and y values in turn, from its top left corner. */
    val points: List<Float> = emptyList(),
    /** The size the stroke was drawn at, so that resizing scales it. */
    val penWidth: Float = 1f,
    val penHeight: Float = 1f,
    /** The picture's file name. */
    val image: String? = null,
    /** The page a picture was captured from. */
    val sourceUrl: String? = null,
    val sourceTitle: String? = null
) {
    val left: Float get() = min(x, x + width)
    val top: Float get() = min(y, y + height)
    val right: Float get() = max(x, x + width)
    val bottom: Float get() = max(y, y + height)
}

/** Where the canvas is scrolled to, in screen units, and its zoom. */
data class EaselView(val x: Float = 0f, val y: Float = 0f, val zoom: Float = 1f)

data class Easel(val items: List<EaselItem> = emptyList(), val view: EaselView = EaselView())

data class EaselBounds(val x: Float, val y: Float, val width: Float, val height: Float)

/** What is on the canvas, with a margin around it. */
fun easelBounds(items: List<EaselItem>): EaselBounds {
    if (items.isEmpty()) return EaselBounds(0f, 0f, 800f, 600f)
    val left = items.minOf { it.left } - 30f
    val top = items.minOf { it.top } - 30f
    return EaselBounds(left, top, items.maxOf { it.right } + 30f - left, items.maxOf { it.bottom } + 30f - top)
}

private fun distanceToSegment(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
    val dx = bx - ax
    val dy = by - ay
    val length = dx * dx + dy * dy
    val along = if (length == 0f) 0f else (((px - ax) * dx + (py - ay) * dy) / length).coerceIn(0f, 1f)
    val x = px - (ax + along * dx)
    val y = py - (ay + along * dy)
    return sqrt(x * x + y * y)
}

/** Whether a tap at a point on the canvas means this item. Lines are hit near the line itself. */
fun EaselItem.isHit(px: Float, py: Float, tolerance: Float): Boolean {
    if (px < left - tolerance || px > right + tolerance || py < top - tolerance || py > bottom + tolerance) return false
    val reach = tolerance + strokeWidth / 2f
    return when (type) {
        EaselType.ARROW -> distanceToSegment(px, py, x, y, x + width, y + height) <= reach
        EaselType.PEN -> {
            val sx = width / penWidth.coerceAtLeast(1f)
            val sy = height / penHeight.coerceAtLeast(1f)
            if (points.size < 4) return true
            (0 until points.size - 3 step 2).any { n ->
                distanceToSegment(
                    px, py,
                    x + points[n] * sx, y + points[n + 1] * sy,
                    x + points[n + 2] * sx, y + points[n + 3] * sy
                ) <= reach
            }
        }
        else -> true
    }
}

/** The topmost item at a point. */
fun hitEasel(items: List<EaselItem>, x: Float, y: Float, tolerance: Float): EaselItem? =
    items.lastOrNull { it.isHit(x, y, tolerance) }

/** Zooms by [factor] so that the point under the fingers stays there, and moves by [panX], [panY]. */
fun EaselView.transformed(focusX: Float, focusY: Float, panX: Float, panY: Float, factor: Float): EaselView {
    val next = (zoom * factor).coerceIn(MIN_EASEL_ZOOM, MAX_EASEL_ZOOM)
    return EaselView(
        x = focusX - (focusX - x) * next / zoom + panX,
        y = focusY - (focusY - y) * next / zoom + panY,
        zoom = next
    )
}

/** Shows everything on a screen of this size. */
fun fitEasel(items: List<EaselItem>, screenWidth: Float, screenHeight: Float): EaselView {
    val bounds = easelBounds(items)
    val zoom = min(2f, min(screenWidth / bounds.width, screenHeight / bounds.height)).coerceAtLeast(MIN_EASEL_ZOOM)
    return EaselView(
        x = (screenWidth - bounds.width * zoom) / 2f - bounds.x * zoom,
        y = (screenHeight - bounds.height * zoom) / 2f - bounds.y * zoom,
        zoom = zoom
    )
}

/** Turns a stroke's points, measured from where it began, into an item with its own corner. */
fun penItem(id: String, startX: Float, startY: Float, values: List<Float>, color: String, strokeWidth: Float): EaselItem {
    val kept = values.take(MAX_PEN_VALUES).let { if (it.size % 2 == 0) it else it.dropLast(1) }
    var minX = 0f
    var minY = 0f
    var maxX = 0f
    var maxY = 0f
    for (n in kept.indices step 2) {
        minX = min(minX, kept[n]); maxX = max(maxX, kept[n])
        minY = min(minY, kept[n + 1]); maxY = max(maxY, kept[n + 1])
    }
    val width = max(1f, maxX - minX)
    val height = max(1f, maxY - minY)
    return EaselItem(
        id = id, type = EaselType.PEN, x = startX + minX, y = startY + minY, width = width, height = height,
        color = color, strokeWidth = strokeWidth, penWidth = width, penHeight = height,
        points = kept.mapIndexed { index, value -> value - if (index % 2 == 0) minX else minY }
    )
}

/** A shape drawn from one corner to another. An arrow keeps its direction. */
fun shapeItem(id: String, type: EaselType, fromX: Float, fromY: Float, toX: Float, toY: Float, color: String, strokeWidth: Float): EaselItem =
    if (type == EaselType.ARROW) {
        EaselItem(id, type, fromX, fromY, toX - fromX, toY - fromY, color, strokeWidth)
    } else {
        EaselItem(id, type, min(fromX, toX), min(fromY, toY), max(1f, abs(toX - fromX)), max(1f, abs(toY - fromY)), color, strokeWidth)
    }

/** Moves an item's lower right corner. Pictures keep their shape. */
fun EaselItem.resizedTo(cornerX: Float, cornerY: Float): EaselItem {
    if (type == EaselType.ARROW) return copy(width = cornerX - x, height = cornerY - y)
    val newWidth = max(10f, cornerX - x)
    val newHeight = max(10f, cornerY - y)
    if (type != EaselType.IMAGE || width <= 0f || height <= 0f) return copy(width = newWidth, height = newHeight)
    val scale = max(newWidth / width, newHeight / height)
    return copy(width = width * scale, height = height * scale)
}

/** Steps back and forth through what was on the canvas. */
data class EaselHistory(val undo: List<List<EaselItem>> = emptyList(), val redo: List<List<EaselItem>> = emptyList()) {
    // Items never change, so the steps share them and only hold what differs.
    fun remember(items: List<EaselItem>) = EaselHistory((undo + listOf(items)).takeLast(50))
}

/** How much to shrink a picture of the whole easel to keep it within what a phone can handle. */
fun easelExportScale(bounds: EaselBounds): Float = minOf(
    2f,
    8_192f / bounds.width,
    8_192f / bounds.height,
    sqrt(16_000_000f / (bounds.width * bounds.height))
)

internal object EaselJson {
    fun write(easel: Easel, into: JSONObject) {
        into.put("items", JSONArray().also { array -> easel.items.forEach { array.put(item(it)) } })
        into.put("view", JSONObject().put("x", number(easel.view.x)).put("y", number(easel.view.y)).put("z", number(easel.view.zoom)))
    }

    /** Two decimals are finer than any screen, and keep long strokes small. */
    private fun number(value: Float): Double = Math.round((if (value.isFinite()) value else 0f) * 100.0) / 100.0

    private fun item(item: EaselItem) = JSONObject().apply {
        put("id", item.id)
        put("type", item.type.saved)
        put("x", number(item.x))
        put("y", number(item.y))
        put("w", number(item.width))
        put("h", number(item.height))
        put("color", item.color)
        put("sw", number(item.strokeWidth))
        if (item.type.hasText) {
            put("size", number(item.textSize))
            put("text", item.text)
        }
        if (item.filled) put("fill", true)
        if (item.type == EaselType.PEN) {
            put("pts", JSONArray().also { array -> item.points.forEach { array.put(number(it)) } })
            put("pw", number(item.penWidth))
            put("ph", number(item.penHeight))
        }
        item.image?.let { put("img", it) }
        item.sourceUrl?.let {
            put("sourceUrl", it)
            put("sourceTitle", item.sourceTitle.orEmpty())
        }
    }

    fun read(root: JSONObject): Easel {
        val array = root.optJSONArray("items") ?: JSONArray()
        val seen = HashSet<String>()
        val items = (0 until min(array.length(), MAX_EASEL_ITEMS)).mapNotNull { index ->
            array.optJSONObject(index)?.let { readItem(it) }?.takeIf { seen.add(it.id) }
        }
        val view = root.optJSONObject("view")
        return Easel(
            items,
            EaselView(
                view.float("x", 0f), view.float("y", 0f),
                view.float("z", 1f).coerceIn(MIN_EASEL_ZOOM, MAX_EASEL_ZOOM)
            )
        )
    }

    private fun JSONObject?.float(key: String, otherwise: Float): Float =
        this?.optDouble(key)?.takeIf { it.isFinite() }?.toFloat()?.coerceIn(-FAR, FAR) ?: otherwise

    private fun readItem(json: JSONObject): EaselItem? {
        val type = EaselType.entries.firstOrNull { it.saved == json.optString("type") } ?: return null
        val id = json.optString("id").takeIf { it.isNotEmpty() && it.length <= 80 } ?: return null
        val points = if (type != EaselType.PEN) emptyList() else {
            val values = json.optJSONArray("pts") ?: return null
            (0 until min(values.length(), MAX_PEN_VALUES) / 2 * 2).map { index ->
                values.optDouble(index).takeIf { it.isFinite() }?.toFloat()?.coerceIn(-FAR, FAR) ?: return null
            }
        }
        val image = json.optString("img").takeIf { NOTE_IMAGE_NAME.matches(it) }
        if (type == EaselType.IMAGE && image == null) return null
        val source = json.optString("sourceUrl").takeIf { type == EaselType.IMAGE && isWebUrl(it) }
        return EaselItem(
            id = id,
            type = type,
            x = json.float("x", 0f),
            y = json.float("y", 0f),
            width = json.float("w", 1f).let { if (type == EaselType.ARROW) it else max(1f, it) },
            height = json.float("h", 1f).let { if (type == EaselType.ARROW) it else max(1f, it) },
            color = json.optString("color").takeIf { it in EASEL_COLORS } ?: "cyan",
            strokeWidth = json.float("sw", 2f).coerceIn(0.5f, 60f),
            textSize = json.float("size", 18f).coerceIn(6f, 200f),
            text = json.optString("text").take(MAX_EASEL_TEXT),
            filled = json.optBoolean("fill"),
            points = points,
            penWidth = json.float("pw", 1f).coerceAtLeast(1f),
            penHeight = json.float("ph", 1f).coerceAtLeast(1f),
            image = image,
            sourceUrl = source,
            sourceTitle = source?.let { json.optString("sourceTitle").take(300) }
        )
    }
}
