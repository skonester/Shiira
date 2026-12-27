package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.viewmodel.partnerIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitViewTest {
    private val split = SplitView("a", "b")

    private fun tab(id: String, url: String = "https://$id.example/") = BrowserTab(id = id, title = id, url = url)

    @Test
    fun eachTabKnowsItsPartner() {
        assertEquals("b", split.partnerOf("a"))
        assertEquals("a", split.partnerOf("b"))
        assertNull(split.partnerOf("c"))
        assertTrue("a" in split)
        assertFalse("c" in split)
    }

    @Test
    fun thePartnerIsShownOnlyWhileOneOfThePairIsActive() {
        val tabs = listOf(tab("a"), tab("b"), tab("c"))
        assertEquals("b", split.partnerIn(tabs, tabs[0])?.id)
        assertEquals("a", split.partnerIn(tabs, tabs[1])?.id)
        assertNull(split.partnerIn(tabs, tabs[2]))
        assertNull(split.partnerIn(tabs.take(1), tabs[0]))
    }

    @Test
    fun swappingKeepsEachPagesSize() {
        val swapped = split.resized(0.7f).swapped()
        assertEquals("b", swapped.firstId)
        assertEquals("a", swapped.secondId)
        assertEquals(0.3f, swapped.ratio, 0.001f)
    }

    @Test
    fun neitherPageCanBeDraggedAway() {
        assertEquals(MIN_SPLIT_RATIO, split.resized(-3f).ratio)
        assertEquals(MAX_SPLIT_RATIO, split.resized(3f).ratio)
    }

    @Test
    fun theLayoutFollowsTheScreenUntilOneIsChosen() {
        assertEquals(SplitLayout.ROWS, split.layoutFor(1080, 2000))
        assertEquals(SplitLayout.COLUMNS, split.layoutFor(2000, 1080))
        assertEquals(SplitLayout.COLUMNS, split.copy(layout = SplitLayout.COLUMNS).layoutFor(1080, 2000))
    }

    @Test
    fun thePageBeingTypedInGetsMoreRoom() {
        assertEquals(0.5f, split.shareNow("a", SplitLayout.ROWS, isTyping = false))
        assertEquals(0.72f, split.shareNow("a", SplitLayout.ROWS, isTyping = true), 0.001f)
        assertEquals(0.28f, split.shareNow("b", SplitLayout.ROWS, isTyping = true), 0.001f)
        assertEquals(0.8f, split.resized(0.8f).shareNow("a", SplitLayout.ROWS, isTyping = true), 0.001f)
        // Side by side, the keyboard takes the same height from both.
        assertEquals(0.5f, split.shareNow("a", SplitLayout.COLUMNS, isTyping = true))
    }

    @Test
    fun thePanesFillTheAreaExactly() {
        for (length in listOf(1, 2, 3, 41, 1079, 2000)) for (share in listOf(0f, 0.2f, 0.333f, 0.5f, 0.8f, 1f)) {
            val rows = splitRects(1080, length, 12, share, SplitLayout.ROWS)
            assertEquals(rows.first.height, rows.divider.y)
            assertEquals(rows.divider.y + 12, rows.second.y)
            assertTrue(rows.first.height >= 1 && rows.second.height >= 1)
            if (length > 14) assertEquals(length, rows.second.y + rows.second.height)

            val columns = splitRects(length, 1080, 12, share, SplitLayout.COLUMNS)
            assertEquals(columns.first.width, columns.divider.x)
            assertEquals(columns.divider.x + 12, columns.second.x)
            assertEquals(1080, columns.second.height)
            if (length > 14) assertEquals(length, columns.second.x + columns.second.width)
        }
    }
}
