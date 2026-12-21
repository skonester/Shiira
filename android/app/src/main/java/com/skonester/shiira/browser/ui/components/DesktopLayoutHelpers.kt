package com.skonester.shiira.browser.ui.components

/**
 * Pure Kotlin desktop-mode layout & ordering helpers.
 *
 * Intentionally free of Android/Compose imports so JVM unit tests execute cleanly
 * without Robolectric or `Handler(Looper.getMainLooper())`.
 */
enum class DesktopAddressBarAction {
    BOOKMARK,
    READER_MODE,
    SHARE,
    DESKTOP_SITE,
    SITE_INFO
}

data class DesktopToolbarPlan(
    val visibleActions: List<DesktopAddressBarAction>,
    val overflowActions: List<DesktopAddressBarAction>,
    val maxInlineExtensions: Int,
    val showLeftNavControls: Boolean,
    val compactNavButtons: Boolean
)

/**
 * Computes which desktop-only address-bar actions and inline extension actions fit comfortably
 * alongside `Home -> Back -> Reload/Stop -> Forward -> [URL pill] -> ... -> Extensions -> 3-dot`
 * without overflowing or clipping the URL pill at 600dp–1200dp+.
 *
 * Actions that don't fit inline remain accessible inside the existing 3-dot overflow menu
 * (or the security lock chip inside the pill for [DesktopAddressBarAction.SITE_INFO]).
 */
fun resolveDesktopToolbarPlan(
    widthDp: Int,
    isWebPage: Boolean,
    isIncognito: Boolean,
    inlineExtensionCount: Int
): DesktopToolbarPlan {
    if (!isWebPage) {
        return DesktopToolbarPlan(
            visibleActions = emptyList(),
            overflowActions = emptyList(),
            maxInlineExtensions = when {
                widthDp >= 1100 -> 6
                widthDp >= 840 -> 4
                else -> 2
            },
            showLeftNavControls = false,
            compactNavButtons = widthDp < 720
        )
    }

    val allOrdered = buildList {
        add(DesktopAddressBarAction.BOOKMARK)
        add(DesktopAddressBarAction.READER_MODE)
        if (!isIncognito) {
            add(DesktopAddressBarAction.SHARE)
        }
        add(DesktopAddressBarAction.DESKTOP_SITE)
        add(DesktopAddressBarAction.SITE_INFO)
    }

    val actionLimit = when {
        widthDp >= 1040 -> allOrdered.size
        widthDp >= 880 -> 4
        widthDp >= 740 -> 3
        widthDp >= 640 -> 2
        else -> 1
    }
    val visible = allOrdered.take(actionLimit)
    val overflow = allOrdered.drop(actionLimit)

    val extBudget = when {
        widthDp >= 1200 -> 6
        widthDp >= 1040 -> 4
        widthDp >= 840 -> 3
        widthDp >= 680 -> 2
        else -> 1
    }.coerceAtMost(inlineExtensionCount.coerceAtLeast(0))

    return DesktopToolbarPlan(
        visibleActions = visible,
        overflowActions = overflow,
        maxInlineExtensions = extBudget,
        showLeftNavControls = true,
        compactNavButtons = widthDp < 760
    )
}

/**
 * Lightweight, Android-free projection of a tab for building the Chrome-style tab-strip dropdown.
 */
data class TabStripDropdownItem(
    val id: String,
    val title: String,
    val url: String,
    val groupName: String?,
    val groupColor: Long?,
    val isActive: Boolean,
    val isIncognito: Boolean,
    val isNewTab: Boolean,
    val originalIndex: Int
)

sealed interface TabStripDropdownEntry {
    data class GroupHeader(
        val groupName: String,
        val groupColor: Long?,
        val count: Int
    ) : TabStripDropdownEntry

    data class TabRow(
        val item: TabStripDropdownItem
    ) : TabStripDropdownEntry
}

/**
 * Orders and groups open tabs for the far-right desktop tab-strip dropdown while preserving
 * the user's relative tab order within each group and in the ungrouped section.
 */
fun buildTabStripDropdownEntries(
    tabs: List<TabStripDropdownItem>,
    isIncognitoMode: Boolean
): List<TabStripDropdownEntry> {
    val scoped = tabs.filter { it.isIncognito == isIncognitoMode }
    if (scoped.isEmpty()) return emptyList()

    val grouped = LinkedHashMap<String, MutableList<TabStripDropdownItem>>()
    val ungrouped = mutableListOf<TabStripDropdownItem>()

    scoped.forEach { tab ->
        val g = tab.groupName?.trim().orEmpty()
        if (g.isNotEmpty()) {
            grouped.getOrPut(g) { mutableListOf() }.add(tab)
        } else {
            ungrouped.add(tab)
        }
    }

    val result = mutableListOf<TabStripDropdownEntry>()
    grouped.forEach { (groupName, groupTabs) ->
        result.add(
            TabStripDropdownEntry.GroupHeader(
                groupName = groupName,
                groupColor = groupTabs.firstOrNull { it.groupColor != null }?.groupColor,
                count = groupTabs.size
            )
        )
        groupTabs.forEach { result.add(TabStripDropdownEntry.TabRow(it)) }
    }

    if (ungrouped.isNotEmpty()) {
        if (grouped.isNotEmpty()) {
            result.add(
                TabStripDropdownEntry.GroupHeader(
                    groupName = "Ungrouped",
                    groupColor = null,
                    count = ungrouped.size
                )
            )
        }
        ungrouped.forEach { result.add(TabStripDropdownEntry.TabRow(it)) }
    }

    return result
}

/**
 * Returns a new list with the element at [fromIndex] moved to [toIndex].
 * Returns [items] unchanged if indices are out of bounds or identical.
 */
fun <T> reorderListItems(items: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in items.indices || toIndex !in items.indices) {
        return items
    }
    val mutable = items.toMutableList()
    val moved = mutable.removeAt(fromIndex)
    mutable.add(toIndex, moved)
    return mutable
}

/**
 * Computes the destination slot when dragging a shortcut horizontally by [dragOffsetPx].
 * Uses a 55% slot hysteresis so sibling icons swap smoothly without jittering back and forth.
 */
fun computeShortcutSwapTarget(
    currentIndex: Int,
    dragOffsetPx: Float,
    slotWidthPx: Float,
    itemCount: Int
): Int {
    if (itemCount <= 1 || slotWidthPx <= 0f || currentIndex !in 0 until itemCount) {
        return currentIndex
    }
    val threshold = slotWidthPx * 0.55f
    return when {
        dragOffsetPx > threshold && currentIndex < itemCount - 1 -> currentIndex + 1
        dragOffsetPx < -threshold && currentIndex > 0 -> currentIndex - 1
        else -> currentIndex
    }
}

/**
 * Deduplicates extension action entries by [extensionId], preserving installation order.
 */
fun <T> deduplicateByExtensionId(
    items: List<T>,
    idSelector: (T) -> String
): List<T> {
    val seen = HashSet<String>(items.size)
    val out = ArrayList<T>(items.size)
    for (item in items) {
        val id = idSelector(item)
        if (seen.add(id)) {
            out.add(item)
        }
    }
    return out
}
