package com.skonester.shiira.browser

import com.skonester.shiira.browser.ui.components.DesktopAddressBarAction
import com.skonester.shiira.browser.ui.components.TabStripDropdownEntry
import com.skonester.shiira.browser.ui.components.TabStripDropdownItem
import com.skonester.shiira.browser.ui.components.buildTabStripDropdownEntries
import com.skonester.shiira.browser.ui.components.computeShortcutSwapTarget
import com.skonester.shiira.browser.ui.components.deduplicateByExtensionId
import com.skonester.shiira.browser.ui.components.reorderListItems
import com.skonester.shiira.browser.ui.components.resolveDesktopToolbarPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests covering Desktop Mode pure helpers (R1–R4, R7).
 * Zero Android imports.
 */
class DesktopLayoutHelpersTest {

    @Test
    fun toolbarPlan_compactDesktop600dpPrioritizesCoreActionsAndExtensionBudget() {
        val plan = resolveDesktopToolbarPlan(
            widthDp = 600,
            isWebPage = true,
            isIncognito = false,
            inlineExtensionCount = 4
        )
        assertTrue(plan.showLeftNavControls)
        assertTrue(plan.compactNavButtons)
        assertEquals(listOf(DesktopAddressBarAction.BOOKMARK), plan.visibleActions)
        assertEquals(1, plan.maxInlineExtensions)
        assertEquals(
            listOf(
                DesktopAddressBarAction.READER_MODE,
                DesktopAddressBarAction.SHARE,
                DesktopAddressBarAction.DESKTOP_SITE,
                DesktopAddressBarAction.SITE_INFO
            ),
            plan.overflowActions
        )
    }

    @Test
    fun toolbarPlan_expandsActionsProgressivelyAcrossWidths() {
        val w640 = resolveDesktopToolbarPlan(640, isWebPage = true, isIncognito = false, inlineExtensionCount = 6)
        val w740 = resolveDesktopToolbarPlan(740, isWebPage = true, isIncognito = false, inlineExtensionCount = 6)
        val w880 = resolveDesktopToolbarPlan(880, isWebPage = true, isIncognito = false, inlineExtensionCount = 6)
        val w1040 = resolveDesktopToolbarPlan(1040, isWebPage = true, isIncognito = false, inlineExtensionCount = 6)
        val w1200 = resolveDesktopToolbarPlan(1200, isWebPage = true, isIncognito = false, inlineExtensionCount = 6)

        assertEquals(
            listOf(DesktopAddressBarAction.BOOKMARK, DesktopAddressBarAction.READER_MODE),
            w640.visibleActions
        )
        assertEquals(1, w640.maxInlineExtensions)

        assertEquals(
            listOf(
                DesktopAddressBarAction.BOOKMARK,
                DesktopAddressBarAction.READER_MODE,
                DesktopAddressBarAction.SHARE
            ),
            w740.visibleActions
        )
        assertEquals(2, w740.maxInlineExtensions)

        assertEquals(
            listOf(
                DesktopAddressBarAction.BOOKMARK,
                DesktopAddressBarAction.READER_MODE,
                DesktopAddressBarAction.SHARE,
                DesktopAddressBarAction.DESKTOP_SITE
            ),
            w880.visibleActions
        )
        assertEquals(3, w880.maxInlineExtensions)

        assertEquals(
            listOf(
                DesktopAddressBarAction.BOOKMARK,
                DesktopAddressBarAction.READER_MODE,
                DesktopAddressBarAction.SHARE,
                DesktopAddressBarAction.DESKTOP_SITE,
                DesktopAddressBarAction.SITE_INFO
            ),
            w1040.visibleActions
        )
        assertTrue(w1040.overflowActions.isEmpty())
        assertEquals(4, w1040.maxInlineExtensions)
        assertFalse(w1040.compactNavButtons)

        assertEquals(6, w1200.maxInlineExtensions)
    }

    @Test
    fun toolbarPlan_incognitoOmitsShareAction() {
        val plan = resolveDesktopToolbarPlan(
            widthDp = 1200,
            isWebPage = true,
            isIncognito = true,
            inlineExtensionCount = 2
        )
        assertFalse(plan.visibleActions.contains(DesktopAddressBarAction.SHARE))
        assertFalse(plan.overflowActions.contains(DesktopAddressBarAction.SHARE))
        assertEquals(2, plan.maxInlineExtensions)
    }

    @Test
    fun toolbarPlan_homeDesktopShowsExtensionsWithoutWebNavCluster() {
        val plan = resolveDesktopToolbarPlan(
            widthDp = 960,
            isWebPage = false,
            isIncognito = false,
            inlineExtensionCount = 2
        )
        assertFalse(plan.showLeftNavControls)
        assertTrue(plan.visibleActions.isEmpty())
        assertEquals(4, plan.maxInlineExtensions)
    }

    @Test
    fun tabDropdownEntries_groups12TabsAndFiltersByIncognito() {
        val tabs = (1..12).map { i ->
            TabStripDropdownItem(
                id = "tab_$i",
                title = "Tab $i",
                url = "https://example$i.com",
                groupName = when (i) {
                    2, 5 -> "Work"
                    3, 7, 9 -> "Reading"
                    else -> null
                },
                groupColor = if (i == 2) 0xFF3366FF else null,
                isActive = (i == 5),
                isIncognito = (i == 12),
                isNewTab = false,
                originalIndex = i - 1
            )
        }

        val normalEntries = buildTabStripDropdownEntries(tabs, isIncognitoMode = false)
        val headers = normalEntries.filterIsInstance<TabStripDropdownEntry.GroupHeader>()
        assertEquals(listOf("Work", "Reading", "Ungrouped"), headers.map { it.groupName })
        assertEquals(listOf(2, 3, 6), headers.map { it.count })
        assertEquals(0xFF3366FF, headers.first().groupColor)

        val workTabs = normalEntries
            .dropWhile { it !is TabStripDropdownEntry.GroupHeader || it.groupName != "Work" }
            .drop(1)
            .takeWhile { it is TabStripDropdownEntry.TabRow }
            .map { (it as TabStripDropdownEntry.TabRow).item.id }
        assertEquals(listOf("tab_2", "tab_5"), workTabs)

        val activeRows = normalEntries
            .filterIsInstance<TabStripDropdownEntry.TabRow>()
            .filter { it.item.isActive }
        assertEquals(listOf("tab_5"), activeRows.map { it.item.id })

        val incognitoEntries = buildTabStripDropdownEntries(tabs, isIncognitoMode = true)
        assertEquals(1, incognitoEntries.size)
        val onlyTab = (incognitoEntries.single() as TabStripDropdownEntry.TabRow).item
        assertEquals("tab_12", onlyTab.id)
    }

    @Test
    fun tabDropdownEntries_ungroupedOnlySkipsGroupHeaders() {
        val tabs = listOf(
            TabStripDropdownItem("a", "A", "https://a.com", null, null, isActive = true, isIncognito = false, isNewTab = false, originalIndex = 0),
            TabStripDropdownItem("b", "B", "https://b.com", null, null, isActive = false, isIncognito = false, isNewTab = false, originalIndex = 1)
        )
        val entries = buildTabStripDropdownEntries(tabs, isIncognitoMode = false)
        assertTrue(entries.none { it is TabStripDropdownEntry.GroupHeader })
        assertEquals(2, entries.size)
    }

    @Test
    fun shortcutReorder_movesItemsForwardAndBackwardSafely() {
        val items = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), reorderListItems(items, fromIndex = 0, toIndex = 2))
        assertEquals(listOf("A", "D", "B", "C"), reorderListItems(items, fromIndex = 3, toIndex = 1))
        assertEquals(items, reorderListItems(items, fromIndex = 1, toIndex = 1))
        assertEquals(items, reorderListItems(items, fromIndex = -1, toIndex = 2))
        assertEquals(items, reorderListItems(items, fromIndex = 0, toIndex = 10))
    }

    @Test
    fun computeShortcutSwapTarget_respectsHysteresisAndBounds() {
        assertEquals(1, computeShortcutSwapTarget(currentIndex = 1, dragOffsetPx = 50f, slotWidthPx = 100f, itemCount = 5))
        assertEquals(2, computeShortcutSwapTarget(currentIndex = 1, dragOffsetPx = 60f, slotWidthPx = 100f, itemCount = 5))
        assertEquals(0, computeShortcutSwapTarget(currentIndex = 1, dragOffsetPx = -60f, slotWidthPx = 100f, itemCount = 5))
        assertEquals(4, computeShortcutSwapTarget(currentIndex = 3, dragOffsetPx = 400f, slotWidthPx = 100f, itemCount = 5))
        assertEquals(0, computeShortcutSwapTarget(currentIndex = 0, dragOffsetPx = -400f, slotWidthPx = 100f, itemCount = 5))
        assertEquals(2, computeShortcutSwapTarget(currentIndex = 2, dragOffsetPx = 100f, slotWidthPx = 0f, itemCount = 5))
    }

    @Test
    fun deduplicateByExtensionId_preservesOrderAndDropsDuplicates() {
        data class FakeAction(val id: String, val badge: String)
        val raw = listOf(
            FakeAction("uBlock0@raymondhill.net", "12"),
            FakeAction("darkreader@example.org", "ON"),
            FakeAction("uBlock0@raymondhill.net", "15"),
            FakeAction("darkreader@example.org", "OFF")
        )
        val deduped = deduplicateByExtensionId(raw) { it.id }
        assertEquals(
            listOf(
                FakeAction("uBlock0@raymondhill.net", "12"),
                FakeAction("darkreader@example.org", "ON")
            ),
            deduped
        )
    }
}
