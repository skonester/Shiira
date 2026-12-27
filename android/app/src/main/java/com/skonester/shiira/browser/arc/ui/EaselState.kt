package com.skonester.shiira.browser.arc.ui

import android.graphics.Path
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.skonester.shiira.browser.arc.EaselItem
import com.skonester.shiira.browser.arc.EaselType
import com.skonester.shiira.browser.arc.EaselView
import com.skonester.shiira.browser.arc.MAX_EASEL_ITEMS
import com.skonester.shiira.browser.arc.MAX_PEN_VALUES
import com.skonester.shiira.browser.arc.hitEasel
import com.skonester.shiira.browser.arc.isHit
import com.skonester.shiira.browser.arc.newArcId
import com.skonester.shiira.browser.arc.penItem
import com.skonester.shiira.browser.arc.resizedTo
import com.skonester.shiira.browser.arc.shapeItem
import com.skonester.shiira.browser.arc.transformed
import kotlin.math.hypot

internal enum class EaselTool(val shape: EaselType? = null) {
    SELECT, PEN, ERASER, TEXT(EaselType.TEXT), NOTE(EaselType.NOTE), RECT(EaselType.RECT), ELLIPSE(EaselType.ELLIPSE), ARROW(EaselType.ARROW)
}

/** Text being written: for a new item at a place, or for the item that has it. */
internal data class EaselTextEntry(val type: EaselType, val x: Float, val y: Float, val item: EaselItem? = null)

/**
 * What a finger is doing on the canvas. Positions come in screen units (dp). The easel itself only
 * changes when the finger lifts, so one stroke or move is one step to undo.
 */
@Stable
internal class EaselState(
    startView: EaselView,
    private val items: () -> List<EaselItem>,
    private val onItems: (List<EaselItem>) -> Unit,
    private val onView: (EaselView) -> Unit
) {
    var tool by mutableStateOf(EaselTool.SELECT)
    var color by mutableStateOf("cyan")
    var strokeWidth by mutableStateOf(3f)
    var selectedId by mutableStateOf<String?>(null)
    var view by mutableStateOf(startView)
    var textEntry by mutableStateOf<EaselTextEntry?>(null)

    /** The item being drawn, moved or resized, shown in place of the saved one. */
    var draft by mutableStateOf<EaselItem?>(null)
        private set

    /** What the eraser has touched so far. */
    var erased by mutableStateOf<Set<String>>(emptySet())
        private set

    val strokePath = Path()
    /** Counts the points drawn, so the canvas knows when to draw again. */
    var strokePoints by mutableIntStateOf(0)
        private set
    private val stroke = ArrayList<Float>()

    private enum class Action { NONE, PAN, MOVE, RESIZE, STROKE, ERASE, SHAPE, PLACE }

    private var action = Action.NONE
    private var start = Offset.Zero
    private var last = Offset.Zero
    private var hasMoved = false
    private var original: EaselItem? = null

    val selected: EaselItem? get() = selectedId?.let { id -> items().firstOrNull { it.id == id } }

    private fun Offset.onCanvas() = Offset((x - view.x) / view.zoom, (y - view.y) / view.zoom)

    fun begin(at: Offset) {
        start = at
        last = at
        hasMoved = false
        val point = at.onCanvas()
        when (tool) {
            EaselTool.SELECT -> {
                val current = selected
                val corner = current?.let { Offset((it.x + it.width) * view.zoom + view.x, (it.y + it.height) * view.zoom + view.y) }
                if (current != null && corner != null && hypot(at.x - corner.x, at.y - corner.y) < 24f) {
                    action = Action.RESIZE
                    original = current
                } else {
                    val hit = hitEasel(items(), point.x, point.y, 12f / view.zoom)
                    selectedId = hit?.id
                    original = hit
                    action = if (hit == null) Action.PAN else Action.MOVE
                }
            }
            EaselTool.PEN -> {
                action = Action.STROKE
                selectedId = null
                stroke.clear()
                strokePath.rewind()
                strokePath.moveTo(point.x, point.y)
                strokePath.lineTo(point.x + 0.1f, point.y)
                stroke += listOf(0f, 0f)
                strokePoints = 1
            }
            EaselTool.ERASER -> {
                action = Action.ERASE
                selectedId = null
            }
            EaselTool.TEXT, EaselTool.NOTE -> action = Action.PLACE
            else -> {
                action = Action.SHAPE
                selectedId = null
            }
        }
    }

    fun move(at: Offset) {
        val point = at.onCanvas()
        if (!hasMoved && hypot(at.x - start.x, at.y - start.y) > 6f) hasMoved = true
        when (action) {
            Action.PAN -> if (hasMoved) view = view.copy(x = view.x + at.x - last.x, y = view.y + at.y - last.y)
            Action.MOVE -> original?.let {
                if (hasMoved) draft = it.copy(x = it.x + (at.x - start.x) / view.zoom, y = it.y + (at.y - start.y) / view.zoom)
            }
            Action.RESIZE -> original?.let {
                // Measured from where the finger went down, so the corner does not jump to it.
                if (hasMoved) draft = it.resizedTo(it.x + it.width + (at.x - start.x) / view.zoom, it.y + it.height + (at.y - start.y) / view.zoom)
            }
            Action.STROKE -> {
                val from = start.onCanvas()
                if (stroke.size < MAX_PEN_VALUES && hypot(at.x - last.x, at.y - last.y) >= 0.75f) {
                    stroke += point.x - from.x
                    stroke += point.y - from.y
                    strokePath.lineTo(point.x, point.y)
                    strokePoints++
                } else {
                    return
                }
            }
            Action.ERASE -> if (hasMoved) {
                if (erased.isEmpty()) eraseLines(start.onCanvas())
                eraseLines(point)
            }
            Action.SHAPE -> if (hasMoved) {
                val from = start.onCanvas()
                tool.shape?.let { draft = shapeItem(draft?.id ?: newArcId("e"), it, from.x, from.y, point.x, point.y, color, strokeWidth) }
            }
            Action.PLACE, Action.NONE -> Unit
        }
        last = at
    }

    /** Rubbing takes away drawn lines, and leaves the notes and pictures under them. */
    private fun eraseLines(point: Offset) {
        val hit = items().filter {
            (it.type == EaselType.PEN || it.type == EaselType.ARROW) && it.id !in erased && it.isHit(point.x, point.y, 10f / view.zoom)
        }
        if (hit.isNotEmpty()) erased = erased + hit.map { it.id }
    }

    fun end() {
        val now = items()
        val changed = draft
        when (action) {
            Action.PAN -> onView(view)
            Action.MOVE, Action.RESIZE -> if (changed != null) onItems(now.map { if (it.id == changed.id) changed else it })
            Action.STROKE -> if (now.size < MAX_EASEL_ITEMS) {
                val from = start.onCanvas()
                onItems(now + penItem(newArcId("e"), from.x, from.y, stroke.toList(), color, strokeWidth))
            }
            Action.ERASE -> {
                // A tap takes away whatever is on top.
                val point = start.onCanvas()
                val gone = if (hasMoved) erased else setOfNotNull(hitEasel(now, point.x, point.y, 10f / view.zoom)?.id)
                if (gone.isNotEmpty()) onItems(now.filterNot { it.id in gone })
            }
            Action.SHAPE -> if (changed != null && now.size < MAX_EASEL_ITEMS) {
                onItems(now + changed)
                selectedId = changed.id
                tool = EaselTool.SELECT
            }
            Action.PLACE -> if (!hasMoved) {
                val point = start.onCanvas()
                tool.shape?.let { textEntry = EaselTextEntry(it, point.x, point.y) }
            }
            Action.NONE -> Unit
        }
        reset()
    }

    /** A second finger came down, so this was not meant as drawing. */
    fun cancel() {
        if (action == Action.PAN) onView(view)
        reset()
    }

    private fun reset() {
        action = Action.NONE
        draft = null
        erased = emptySet()
        original = null
        stroke.clear()
        strokePath.rewind()
        strokePoints = 0
    }

    fun transform(focus: Offset, pan: Offset, zoom: Float) {
        view = view.transformed(focus.x, focus.y, pan.x, pan.y, zoom)
    }

    fun endTransform() = onView(view)

    fun replaceSelected(change: (EaselItem) -> EaselItem) {
        val id = selectedId ?: return
        onItems(items().map { if (it.id == id) change(it) else it })
    }

    fun deleteSelected() {
        val id = selectedId ?: return
        selectedId = null
        onItems(items().filterNot { it.id == id })
    }

    fun bringToFront() {
        val item = selected ?: return
        onItems(items().filterNot { it.id == item.id } + item)
    }

    fun duplicateSelected() {
        val item = selected ?: return
        if (items().size < MAX_EASEL_ITEMS) add(item.copy(id = newArcId("e"), x = item.x + 20f, y = item.y + 20f))
    }

    /** Adds an item and selects it, ready to be moved. */
    fun add(item: EaselItem) {
        if (items().size >= MAX_EASEL_ITEMS) return
        onItems(items() + item)
        selectedId = item.id
        tool = EaselTool.SELECT
    }
}
