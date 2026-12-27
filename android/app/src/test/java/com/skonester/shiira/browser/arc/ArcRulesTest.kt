package com.skonester.shiira.browser.arc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcRulesTest {
    private val hour = 60L * 60L * 1000L

    private fun tab(
        id: String,
        url: String = "https://$id.example/",
        opener: String? = null,
        isNewTab: Boolean = false,
        at: Long = 1_000L
    ) = OpenTab(id, if (isNewTab) "shiira://newtab" else url, id, opener, isNewTab, at)

    private fun twoSpaces() = ArcState().addSpace("Work", "💼", SPACE_COLORS[1], "work")

    private fun ArcState.rowIds(spaceId: String = activeSpaceId) =
        pinnedRows(spaceId).map { "${it.depth}:${it.entry.id}" }

    // ---------- reconcile ----------

    @Test
    fun newTabsJoinTheSpaceOnScreen() {
        val state = twoSpaces().copy(activeSpaceId = "work").reconcile(listOf(tab("a")), "a")
        assertEquals("work", state.tabSpaces["a"])
    }

    @Test
    fun aTabOpenedFromAnotherJoinsItsOpenersSpace() {
        val start = twoSpaces().copy(tabSpaces = mapOf("a" to "work"))
        val state = start.reconcile(listOf(tab("a"), tab("b", opener = "a"), tab("c", opener = "b")), "c")
        assertEquals("work", state.tabSpaces["b"])
        assertEquals("work", state.tabSpaces["c"])
        assertEquals("work", state.activeSpaceId)
    }

    @Test
    fun aTabOpenedFromAPinJoinsThePinsSpace() {
        val pinned = twoSpaces().copy(tabSpaces = mapOf("a" to "work")).pinTab(tab("a"), id = "p")
        val state = pinned.reconcile(listOf(tab("a"), tab("b", opener = "a")), "a")
        assertEquals("work", state.tabSpaces["b"])
    }

    @Test
    fun closingATabKeepsItsPinAndForgetsItsTodayEntry() {
        val open = listOf(tab("a"), tab("b"))
        val state = ArcState().reconcile(open, "a").pinTab(open[0], id = "p").reconcile(emptyList(), null)
        assertNull(state.pins.single().tabId)
        assertEquals("https://a.example/", state.pins.single().url)
        assertTrue(state.tabSpaces.isEmpty())
    }

    @Test
    fun aFavoriteOnScreenDoesNotChangeTheSpace() {
        val state = twoSpaces().favoriteTab(tab("a"), "f").copy(activeSpaceId = "work")
            .reconcile(listOf(tab("a")), "a")
        assertEquals("work", state.activeSpaceId)
    }

    @Test
    fun reconcilingUnchangedTabsReturnsTheSameObject() {
        val open = listOf(tab("a"), tab("b"))
        val state = ArcState().reconcile(open, "a")
        assertSame(state, state.reconcile(open, "a"))
    }

    @Test
    fun aPrivateTabOnScreenLeavesEverythingAsItIs() {
        val state = twoSpaces().reconcile(listOf(tab("a")), "a")
        assertSame(state, state.reconcile(listOf(tab("a")), "private-tab-id"))
    }

    // ---------- Spaces ----------

    @Test
    fun theLastSpaceCannotBeRemoved() {
        assertSame(DEFAULT_SPACE_ID, ArcState().removeSpace(DEFAULT_SPACE_ID).spaces.single().id)
    }

    @Test
    fun removingASpaceTakesItsPinsAndFoldersButKeepsFavoritesAndTheArchive() {
        val state = twoSpaces()
            .copy(tabSpaces = mapOf("a" to "work", "b" to "work"))
            .archiveTabs(listOf(tab("b")), 5L)
            .pinTab(tab("a"), id = "p")
            .favoriteTab(tab("c"), "f")
            .addFolder("Folder", "work", id = "x")
            .copy(activeSpaceId = "work")
            .removeSpace("work")
        assertEquals(DEFAULT_SPACE_ID, state.activeSpaceId)
        assertEquals(listOf("f"), state.pins.map { it.id })
        assertTrue(state.folders.isEmpty())
        assertTrue(state.tabSpaces.isEmpty())
        assertNull(state.archive.single().spaceId)
    }

    @Test
    fun spacesCanBeReordered() {
        val state = twoSpaces().addSpace("Play", "🎮", SPACE_COLORS[2], "play")
        assertEquals(listOf("work", DEFAULT_SPACE_ID, "play"), state.moveSpace("work", -1).orderedSpaces.map { it.id })
        assertSame(state, state.moveSpace("play", 1))
    }

    @Test
    fun aSpaceReopensTheTabLastUsedInIt() {
        val open = listOf(tab("a", at = 10), tab("b", at = 99), tab("c", at = 50))
        val state = twoSpaces().copy(
            tabSpaces = mapOf("a" to "work", "b" to "work", "c" to DEFAULT_SPACE_ID),
            lastTabBySpace = mapOf("work" to "a")
        )
        assertEquals("a", state.tabToShow(open, "work"))
        assertEquals("b", state.copy(lastTabBySpace = emptyMap()).tabToShow(open, "work"))
        assertNull(state.addSpace("Empty", "🌙", 1L, "empty").tabToShow(open, "empty"))
    }

    @Test
    fun aTabCanMoveBetweenSpacesInEverySection() {
        val open = listOf(tab("a"), tab("b"), tab("c"))
        val state = twoSpaces().reconcile(open, "a").pinTab(open[1], id = "p").favoriteTab(open[2], "f")
            .moveTabToSpace("a", "work").moveTabToSpace("b", "work").moveTabToSpace("c", "work")
        assertEquals("work", state.tabSpaces["a"])
        assertEquals("work", state.pins.single().spaceId)
        assertEquals(PinSection.PINNED, state.pins.single().section)
        assertEquals("work", state.tabSpaces["c"])
    }

    // ---------- pins ----------

    @Test
    fun onlyWebPagesCanBePinned() {
        val state = ArcState()
        assertSame(state, state.pinTab(tab("a", isNewTab = true)))
        assertSame(state, state.favoriteTab(tab("a", url = "file:///sdcard/x.html")))
    }

    @Test
    fun aPinnedTabLeavesTodayAndComesBackWhenUnpinned() {
        val open = listOf(tab("a"), tab("b"))
        val pinned = ArcState().reconcile(open, "a").pinTab(open[0], id = "p")
        assertEquals(listOf("b"), pinned.todayTabs(open, DEFAULT_SPACE_ID).map { it.id })
        assertEquals(listOf("a", "b"), pinned.unpin("p").todayTabs(open, DEFAULT_SPACE_ID).map { it.id })
    }

    @Test
    fun aFavoriteCanBecomeAPinAndBack() {
        val open = tab("a")
        val favorite = ArcState().favoriteTab(open, "f")
        val pinned = favorite.pinTab(open)
        assertEquals(PinSection.PINNED, pinned.pins.single().section)
        assertEquals(DEFAULT_SPACE_ID, pinned.pins.single().spaceId)
        val again = pinned.favoriteTab(open)
        assertEquals("f", again.favorites.single().id)
        assertNull(again.favorites.single().spaceId)
    }

    @Test
    fun aTabCanOnlyBelongToOnePin() {
        val state = ArcState().pinTab(tab("a"), id = "p").pinTab(tab("b"), id = "q").linkPin("q", "a")
        assertEquals(mapOf("p" to null, "q" to "a"), state.pins.associate { it.id to it.tabId })
    }

    @Test
    fun namesFallBackFromCustomToPageToHost() {
        val pin = ArcPin("p", PinSection.FAVORITE, url = "https://www.example.com/a", title = "Page", customTitle = "Mine")
        assertEquals("Mine", pin.label)
        assertEquals("Page", pin.copy(customTitle = "").label)
        assertEquals("example.com", pin.copy(customTitle = "", title = "").label)
    }

    // ---------- folders ----------

    @Test
    fun foldersNestAndHideTheirContentsWhenClosed() {
        val state = ArcState().addFolder("Outer", id = "o").addFolder("Inner", parentId = "o", id = "i")
            .pinTab(tab("a"), parentId = "i", id = "p").pinTab(tab("b"), id = "q")
        assertEquals(listOf("0:o", "1:i", "2:p", "0:q"), state.rowIds())
        assertEquals(listOf("0:o", "0:q"), state.toggleFolder("o").rowIds())
        assertEquals(4, state.toggleFolder("o").pinnedRows(DEFAULT_SPACE_ID, includeCollapsed = true).size)
    }

    @Test
    fun aFolderCannotBeMovedIntoItself() {
        val state = ArcState().addFolder("Outer", id = "o").addFolder("Inner", parentId = "o", id = "i")
        assertSame(state, state.placeFolder("o", "i"))
        assertSame(state, state.placeFolder("o", "o"))
        assertEquals(listOf("0:o", "0:i"), state.placeFolder("i", null).rowIds())
    }

    @Test
    fun removingAFolderLeavesItsContentsInItsPlace() {
        val state = ArcState().pinTab(tab("a"), id = "first").addFolder("Folder", id = "o")
            .pinTab(tab("b"), parentId = "o", id = "in1").pinTab(tab("c"), parentId = "o", id = "in2")
            .pinTab(tab("d"), id = "last").removeFolder("o")
        assertEquals(listOf("0:first", "0:in1", "0:in2", "0:last"), state.rowIds())
    }

    @Test
    fun pinsMoveUpAndDownAmongTheirNeighbours() {
        val state = ArcState().pinTab(tab("a"), id = "a").pinTab(tab("b"), id = "b").addFolder("F", id = "f")
        assertEquals(listOf("0:b", "0:a", "0:f"), state.nudgePin("a", 1).rowIds())
        assertEquals(listOf("0:a", "0:f", "0:b"), state.nudgePin("b", 1).rowIds())
        assertSame(state, state.nudgePin("a", -1))
    }

    // ---------- archive ----------

    @Test
    fun archivingTheSamePageAgainMovesItToTheTop() {
        val state = ArcState().archiveTabs(listOf(tab("a")), 1L).archiveTabs(listOf(tab("b")), 2L)
            .archiveTabs(listOf(tab("a")), 3L)
        assertEquals(listOf("https://a.example/", "https://b.example/"), state.archive.map { it.url })
        assertEquals(3L, state.archive.first().archivedAt)
    }

    @Test
    fun homePagesAreNotArchived() {
        val state = ArcState()
        assertSame(state, state.archiveTabs(listOf(tab("a", isNewTab = true)), 1L))
    }

    @Test
    fun clearingTheArchiveCanBeLimitedToATimeRange() {
        val state = ArcState().archiveTabs(listOf(tab("a")), 100L).archiveTabs(listOf(tab("b")), 200L)
        assertEquals(listOf("https://a.example/"), state.clearArchive(since = 150L).archive.map { it.url })
        assertTrue(state.clearArchive().archive.isEmpty())
    }

    @Test
    fun automaticArchivingIsOffUntilChosen() {
        val open = listOf(tab("a", at = 1L))
        assertTrue(ArcState().tabsToArchive(open, null, 1_000 * hour).isEmpty())
    }

    @Test
    fun automaticArchivingSkipsTabsThatAreInUse() {
        val open = listOf(
            tab("old", at = hour), tab("active", at = hour), tab("playing", at = hour),
            tab("pinned", at = hour), tab("home", isNewTab = true, at = hour), tab("fresh", at = 12 * hour)
        )
        val state = ArcState(options = ArcOptions(archiveHours = 12)).reconcile(open, "active")
            .pinTab(open[3], id = "p")
        assertEquals(listOf("old"), state.tabsToArchive(open, "active", 13 * hour, setOf("playing")).map { it.id })
    }

    // ---------- normalized and hostOf ----------

    @Test
    fun aDamagedStateIsRepaired() {
        val state = ArcState(
            spaces = emptyList(),
            activeSpaceId = "gone",
            folders = listOf(
                ArcFolder("a", DEFAULT_SPACE_ID, parentId = "b", title = "A"),
                ArcFolder("b", DEFAULT_SPACE_ID, parentId = "a", title = "B"),
                ArcFolder("c", "gone", title = "C")
            ),
            pins = listOf(
                ArcPin("p", PinSection.PINNED, DEFAULT_SPACE_ID, parentId = "missing", url = "https://a.example", tabId = "t"),
                ArcPin("q", PinSection.PINNED, "gone", url = "https://b.example"),
                ArcPin("f", PinSection.FAVORITE, url = "https://c.example", tabId = "t")
            ),
            tabSpaces = mapOf("t" to DEFAULT_SPACE_ID, "u" to "gone")
        ).normalized()
        assertEquals(DEFAULT_SPACE_ID, state.activeSpaceId)
        assertEquals(setOf("a", "b"), state.pinnedRows(DEFAULT_SPACE_ID).map { it.entry.id }.toSet() - "p")
        assertEquals(listOf("p", "f"), state.pins.map { it.id })
        assertNull(state.pins.first().parentId)
        assertEquals(listOf("t", null), state.pins.map { it.tabId })
        assertTrue(state.tabSpaces.isEmpty())
    }

    @Test
    fun hostsAreReadWithoutBeingFooledByUserInfo() {
        assertEquals("example.com", hostOf("https://www.Example.com:8443/path?q=1"))
        assertEquals("evil.example", hostOf("https://bank.com@evil.example/"))
        assertEquals("evil.example", hostOf("https://evil.example?x=@bank.com"))
        assertEquals("", hostOf("about:blank"))
        assertFalse(isWebUrl("javascript:alert(1)"))
    }

    @Test
    fun brightnessNeverGoesTooLowToSeeThePage() {
        fun after(percent: Int) = ArcState(options = ArcOptions(pageBrightness = percent)).normalized().options.pageBrightness
        assertEquals(listOf(20, 20, 70, 100), listOf(-5, 0, 70, 400).map(::after))
    }
}
