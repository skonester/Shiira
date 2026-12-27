package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.arc.ui.lastGrapheme
import com.skonester.shiira.browser.arc.ui.matches
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules behind the command bar, site search, clean links and exports. Cases follow the desktop's tests. */
class CommandBarModelTest {
    private fun command(id: String, label: String, keywords: String = "") =
        ArcCommand(id, label, keywords, CommandIcon.SIDEBAR) {}

    // ---------- search engines ----------

    @Test
    fun onlyBraveDuckDuckGoAndSciraAreOffered() {
        assertEquals(listOf(SearchEngine.BRAVE, SearchEngine.DUCKDUCKGO, SearchEngine.SCIRA), SearchEngine.OFFERED)
    }

    @Test
    fun aSavedEngineThatIsNoLongerOfferedBecomesBrave() {
        for (name in listOf("GOOGLE", "BING", "YAHOO", "ECOSIA", "unknown", "", null)) {
            assertEquals(name.toString(), SearchEngine.BRAVE, SearchEngine.fromSaved(name))
        }
        assertEquals(SearchEngine.DUCKDUCKGO, SearchEngine.fromSaved("DUCKDUCKGO"))
        assertEquals(SearchEngine.SCIRA, SearchEngine.fromSaved("SCIRA"))
        assertEquals(SearchEngine.CUSTOM, SearchEngine.fromSaved("CUSTOM"))
    }

    @Test
    fun eachOfferedEngineSearchesItsOwnSite() {
        val hosts = SearchEngine.OFFERED.map { hostOf(BrowserSettings(searchEngine = it).effectiveSearchTemplate) }
        assertEquals(listOf("search.brave.com", "duckduckgo.com", "scira.ai"), hosts)
    }

    // ---------- site search ----------

    @Test
    fun siteSearchMatchesNamesKeywordsAndAddresses() {
        for (typed in listOf("you", "YouTube", "https://www.youtube.com/")) {
            assertEquals(typed, "YouTube", matchSiteSearch(typed)?.name)
        }
        assertEquals("Google Maps", matchSiteSearch("google m")?.name)
        assertEquals("x.com", hostOf(matchSiteSearch("x")!!.template))
        for (typed in listOf("", "y", "youtube cats", "youtube.com/results")) assertNull(typed, matchSiteSearch(typed))
    }

    @Test
    fun siteSearchEncodesTheWholeQuery() {
        assertEquals(
            "https://github.com/search?q=foo%20%26%20bar%2F%E6%97%A5%E6%9C%AC",
            siteSearchUrl(matchSiteSearch("github")!!, " foo & bar/日本 ")
        )
    }

    @Test
    fun everySiteSearchMakesAWebAddress() {
        for (site in SITE_SEARCHES) {
            val url = siteSearchUrl(site, "a b")
            assertTrue("${site.name}: $url", isWebUrl(url) && "a%20b" in url && '{' !in url && ' ' !in url)
        }
    }

    // ---------- commands ----------

    @Test
    fun commandsMatchFromTheStartOfAWord() {
        val commands = listOf(
            command("archive", "Archived tabs", "history closed"),
            command("space", "New Space…", "create workspace"),
            command("clear", "Clear Today tabs", "archive tidy")
        )
        assertEquals(listOf("space"), matchCommands(commands, "new sp", 4).map { it.id })
        // Its name matches, so it comes before the one that only has the word as a keyword.
        assertEquals(listOf("archive", "clear"), matchCommands(commands, "arch", 4).map { it.id })
        assertEquals(1, matchCommands(commands, "arch", 1).size)
        assertTrue(matchCommands(commands, "pace", 4).isEmpty())
        assertTrue(matchCommands(commands, "n", 4).isEmpty())
        assertTrue(matchCommands(commands, "  ", 4).isEmpty())
    }

    @Test
    fun archivedTabsAreFoundByTitleOrAddress() {
        val entry = ArchivedTab("a1", "https://en.wikipedia.org/wiki/Lincoln", "Lincoln, Nebraska", "personal", 1L)
        assertTrue(entry.matches("nebraska"))
        assertTrue(entry.matches("WIKIPEDIA"))
        assertTrue(entry.matches(""))
        assertFalse(entry.matches("omaha"))
    }

    // ---------- links ----------

    @Test
    fun cleanLinksLoseOnlyTrackingParameters() {
        assertEquals(
            "https://example.com/?q=a&si=keep#part",
            cleanUrl("https://example.com/?q=a&utm_source=test&fbclid=1&si=keep#part")
        )
        assertEquals("https://youtu.be/abc?t=30", cleanUrl("https://youtu.be/abc?si=tracking&t=30"))
        assertEquals("https://example.com/#part", cleanUrl("https://example.com/?gclid=1#part"))
        assertEquals("https://www.amazon.com/dp/B012345678", cleanUrl("https://www.amazon.com/A-Thing/dp/B012345678/ref=sr_1?tag=x"))
        for (same in listOf("https://example.com/?signature=a%20b", "file:///C:/test", "about:blank", "")) {
            assertEquals(same, cleanUrl(same))
        }
    }

    @Test
    fun markdownLinksEscapeWhatWouldBreakThem() {
        assertEquals("[A \\[b\\] c](https://e.com/a%28b%29)", markdownLink("A [b]\nc", "https://e.com/a(b)"))
        assertEquals("[https://e.com/](https://e.com/)", markdownLink(" ", "https://e.com/"))
    }

    @Test
    fun aSpaceExportsItsPinsAndFoldersAsBookmarks() {
        val space = ArcState().activeSpaceId
        fun tab(id: String, url: String, title: String) = OpenTab(id, url, title, null, false, 1L)
        val state = ArcState()
            .reconcile(listOf(tab("a", "https://a.example/?x=1&y=2", "A & <B>"), tab("b", "https://b.example/", "B")), "a")
            .addFolder("Reading \"list\"", id = "f")
            .pinTab(tab("a", "https://a.example/?x=1&y=2", "A & <B>"), parentId = "f", id = "pa")
            .pinTab(tab("b", "https://b.example/", "B"), id = "pb")
        val html = state.bookmarksHtml(space)
        assertTrue(html.startsWith("<!DOCTYPE NETSCAPE-Bookmark-file-1>"))
        assertTrue(html, "<A HREF=\"https://a.example/?x=1&amp;y=2\">A &amp; &lt;B&gt;</A>" in html)
        assertTrue(html, "<H3>Reading &quot;list&quot;</H3>" in html)
        assertEquals(html.split("<DL><p>").size, html.split("</DL><p>").size)
        assertEquals("", state.bookmarksHtml("missing"))
    }

    // ---------- the Space icon field ----------

    @Test
    fun theIconFieldKeepsTheLastWholeEmoji() {
        assertEquals("💼", lastGrapheme("🏠💼"))
        assertEquals("👩‍💻", lastGrapheme("a👩‍💻"))
        assertEquals("🇯🇵", lastGrapheme("🇯🇵"))
        assertNull(lastGrapheme("  "))
    }
}
