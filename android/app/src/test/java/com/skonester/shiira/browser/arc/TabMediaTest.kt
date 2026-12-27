package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.data.BrowserTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabMediaTest {
    private fun playing(id: String = "a", position: Long = 0L, reportedAt: Long = 1L) =
        TabMedia(id, isPlaying = true, durationMs = 60_000L, positionMs = position, reportedAt = reportedAt)

    private fun tab(id: String, isPrivate: Boolean = false) =
        BrowserTab(id = id, title = id, url = "https://$id.example/", isIncognito = isPrivate)

    @Test
    fun thePositionMovesOnlyWhilePlaying() {
        val media = playing(position = 5_000L).after(null, now = 100L)
        assertEquals(5_000L, media.positionNow(100L))
        assertEquals(8_000L, media.positionNow(3_100L))
        assertEquals(11_000L, media.copy(rate = 2f).positionNow(3_100L))
        assertEquals(60_000L, media.positionNow(1_000_000L))
        assertEquals(5_000L, media.copy(isPlaying = false).positionNow(3_100L))
    }

    @Test
    fun pausingKeepsThePlaceEvenWithoutANewReport() {
        val start = playing().after(null, now = 1_000L)
        val paused = playing().copy(isPlaying = false).after(start, now = 11_000L)
        assertEquals(10_000L, paused.positionNow(50_000L))
        val again = playing().after(paused, now = 50_000L)
        assertEquals(12_000L, again.positionNow(52_000L))
    }

    @Test
    fun aNewReportReplacesTheGuess() {
        val start = playing().after(null, now = 1_000L)
        assertEquals(30_000L, playing(position = 30_000L, reportedAt = 2L).after(start, now = 5_000L).positionNow(5_000L))
        // A video that starts over reports the same number again.
        assertEquals(0L, playing(position = 0L, reportedAt = 3L).after(start, now = 61_000L).positionNow(61_000L))
    }

    @Test
    fun otherChangesDoNotMoveThePosition() {
        val start = playing().after(null, now = 1_000L)
        val renamed = playing().copy(title = "Song").after(start, now = 9_000L)
        assertEquals(8_000L, renamed.positionNow(9_000L))
        assertEquals(start.startedAt, renamed.startedAt)
    }

    @Test
    fun aDismissedPlayerReturnsWhenItPlaysAgain() {
        val tabs = listOf(tab("a"), tab("b"))
        val first = playing().after(null, now = 1_000L)
        val dismissed = mapOf("a" to first.startedAt)
        assertEquals(emptyList<TabMedia>(), miniPlayers(listOf(first), tabs, setOf("b"), dismissed))
        val paused = first.copy(isPlaying = false).after(first, now = 2_000L)
        assertEquals(emptyList<TabMedia>(), miniPlayers(listOf(paused), tabs, setOf("b"), dismissed))
        val again = playing().after(paused, now = 3_000L)
        assertEquals(listOf(again), miniPlayers(listOf(again), tabs, setOf("b"), dismissed))
    }

    @Test
    fun onlyOrdinaryTabsInTheBackgroundGetAPlayer() {
        val tabs = listOf(tab("a"), tab("b"), tab("c"), tab("p", isPrivate = true))
        val media = listOf("a", "b", "c", "p", "gone").mapIndexed { i, id -> playing(id).after(null, now = 1_000L + i) }
        assertEquals(listOf("c", "b"), miniPlayers(media, tabs, setOf("a"), emptyMap()).map { it.tabId })
        // What plays comes before what is paused.
        val paused = media.map { if (it.tabId == "c") it.copy(isPlaying = false) else it }
        assertEquals(listOf("b", "c"), miniPlayers(paused, tabs, setOf("a"), emptyMap()).map { it.tabId })
        assertEquals(1, miniPlayers(media, tabs, setOf("a"), emptyMap(), limit = 1).size)
        // A page that only got ready to play has nothing to control yet.
        assertTrue(miniPlayers(listOf(TabMedia("b")), tabs, setOf("a"), emptyMap()).isEmpty())
    }

    @Test
    fun timesReadLikeAClock() {
        assertEquals("0:00", mediaTime(-5L))
        assertEquals("1:05", mediaTime(65_900L))
        assertEquals("1:02:09", mediaTime(3_729_000L))
    }
}
