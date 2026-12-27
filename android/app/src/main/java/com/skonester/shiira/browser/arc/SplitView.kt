package com.skonester.shiira.browser.arc

import kotlin.math.roundToInt

/*
 * Split View, after the desktop's split-peek.js and split-layout.js: two tabs share the page area
 * and the one touched last is the active tab. A phone has room for two pages, not four. Also in
 * Solamar (https://github.com/Bambeek/solamar, GPL-3.0-or-later).
 */

enum class SplitLayout { COLUMNS, ROWS }

const val MIN_SPLIT_RATIO = 0.2f
const val MAX_SPLIT_RATIO = 0.8f

/** While someone types, the pane they type in gets at least this much of a stacked split. */
private const val TYPING_SHARE = 0.72f

data class SplitView(
    /** The tab on the left or on top. */
    val firstId: String,
    val secondId: String,
    /** How much of the room the first tab gets. */
    val ratio: Float = 0.5f,
    /** Null follows the screen: side by side when it is wider than it is tall. */
    val layout: SplitLayout? = null
) {
    operator fun contains(tabId: String): Boolean = tabId == firstId || tabId == secondId

    fun partnerOf(tabId: String): String? = when (tabId) {
        firstId -> secondId
        secondId -> firstId
        else -> null
    }

    fun swapped() = copy(firstId = secondId, secondId = firstId, ratio = 1f - ratio)

    fun resized(to: Float) = copy(ratio = to.coerceIn(MIN_SPLIT_RATIO, MAX_SPLIT_RATIO))

    fun layoutFor(width: Int, height: Int): SplitLayout =
        layout ?: if (width > height) SplitLayout.COLUMNS else SplitLayout.ROWS

    /** The first pane's share now, with room made for typing in the active one. */
    fun shareNow(activeId: String, layout: SplitLayout, isTyping: Boolean): Float = when {
        !isTyping || layout == SplitLayout.COLUMNS -> ratio
        activeId == firstId -> maxOf(ratio, TYPING_SHARE)
        else -> minOf(ratio, 1f - TYPING_SHARE)
    }
}

data class PaneRect(val x: Int, val y: Int, val width: Int, val height: Int)

data class SplitRects(val first: PaneRect, val divider: PaneRect, val second: PaneRect)

/** Divides an area between two panes, with a bar of [gap] pixels between them. */
fun splitRects(width: Int, height: Int, gap: Int, share: Float, layout: SplitLayout): SplitRects {
    val length = if (layout == SplitLayout.COLUMNS) width else height
    val room = (length - gap).coerceAtLeast(2)
    val first = (room * share).roundToInt().coerceIn(1, room - 1)
    return if (layout == SplitLayout.COLUMNS) {
        SplitRects(PaneRect(0, 0, first, height), PaneRect(first, 0, gap, height), PaneRect(first + gap, 0, room - first, height))
    } else {
        SplitRects(PaneRect(0, 0, width, first), PaneRect(0, first, width, gap), PaneRect(0, first + gap, width, room - first))
    }
}
