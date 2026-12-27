package com.skonester.shiira.browser.arc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookmarkImportTest {
    private val head = "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n<TITLE>Bookmarks</TITLE>\n<H1>Bookmarks</H1>\n"

    private fun describe(nodes: List<ImportNode>): String = nodes.joinToString(" ") {
        when (it) {
            is ImportNode.Link -> it.title
            is ImportNode.Folder -> "${it.name}(${describe(it.children)})"
        }
    }

    @Test
    fun readsWhatChromeWrites() {
        val file = parseBookmarks(
            head + """
            <DL><p>
                <DT><H3 ADD_DATE="1" PERSONAL_TOOLBAR_FOLDER="true">Bookmarks bar</H3>
                <DL><p>
                    <DT><A HREF="https://a.example/?x=1&amp;y=2" ICON="data:image/png;base64,AAAA">A &amp; B</A>
                    <DT><H3>Work</H3>
                    <DL><p>
                        <DT><A HREF="https://b.example/">B</A>
                    </DL><p>
                </DL><p>
                <DT><A HREF="javascript:alert(1)">Bookmarklet</A>
                <DT><H3>Empty</H3>
                <DL><p>
                </DL><p>
                <DT><A HREF='http://c.example/'>C</A>
            </DL><p>
            """.trimIndent()
        )
        assertTrue(file.isBookmarkFile)
        // The bookmarks bar comes first, without a folder of its own.
        assertEquals("A & B Work(B) C", describe(file.nodes))
        assertEquals("https://a.example/?x=1&y=2", (file.nodes[0] as ImportNode.Link).url)
        assertEquals(3, file.bookmarks)
        assertEquals(1, file.folders)
        assertEquals(1, file.dropped)
        assertEquals("", file.title)
    }

    @Test
    fun titlesAreCleanedAndUnsafeAddressesLeftOut() {
        val file = parseBookmarks(
            head + "<DL><p>" +
                "<DT><A HREF=\"https://a.example/\">\u202eevil <b>bold</b>&#x1F600;&#0;&bogus;\n line</A>" +
                "<DT><A HREF=\"https://user:secret@b.example/\">Sign-in</A>" +
                "<DT><A HREF=\"file:///etc/passwd\">File</A>" +
                "<DT><A>Nothing</A>" +
                "<DT><A HREF=https://d.example/>  </A></DL>"
        )
        assertEquals(listOf("evil bold😀&bogus; line", "https://d.example/"), file.nodes.map { (it as ImportNode.Link).title })
        assertEquals(3, file.dropped)
    }

    @Test
    fun lettersThatGrowInLowerCaseDoNotShiftTheRest() {
        val file = parseBookmarks(head + "<DL><p><DT><H3>${"İ".repeat(50)}</H3><DL><p><DT><A HREF=\"https://a.example/\">First</A><DT><A HREF=\"https://b.example/\">Second</A></DL></DL>")
        assertEquals("${"İ".repeat(50)}(First Second)", describe(file.nodes))
    }

    @Test
    fun deepFoldersAreFoldedIntoTheLastOneKept() {
        val open = (1..12).joinToString("") { "<DT><H3>f$it</H3><DL><p>" }
        val file = parseBookmarks("$head<DL><p>$open<DT><A HREF=\"https://a.example/\">deep</A>${"</DL><p>".repeat(12)}<DT><A HREF=\"https://b.example/\">top</A></DL>")
        assertEquals("f1(f2(f3(f4(f5(f6(f7(f8(deep)))))))) top", describe(file.nodes))
    }

    @Test
    fun brokenAndHugeFilesEndWithoutTrouble() {
        assertFalse(parseBookmarks("").isBookmarkFile)
        assertFalse(parseBookmarks("<html><a href=\"https://a.example/\">page</a></html>").isBookmarkFile)
        assertEquals(0, parseBookmarks("$head<DL><DT><A HREF=\"https://a.example/").bookmarks)
        assertEquals(1, parseBookmarks("$head</DL></DL><DT><A HREF=\"https://a.example/\">x").bookmarks)
        parseBookmarks(head + "<".repeat(300_000))
        val many = parseBookmarks(head + "<DL><p>" + (1..3_500).joinToString("") { "<DT><A HREF=\"https://a.example/$it\">$it</A>" })
        assertEquals(3_000, many.bookmarks)
        assertTrue(many.truncated)
    }

    private val work = ArcState()
        .addFolder("Docs", id = "docs")
        .addFolder("Deeper", parentId = "docs", id = "deeper")
        .let { state ->
            state.copy(pins = listOf(
                ArcPin("1", PinSection.PINNED, DEFAULT_SPACE_ID, null, 1, title = "Loose <one>", url = "https://loose.example/?a=1&b=\"2\""),
                ArcPin("2", PinSection.PINNED, DEFAULT_SPACE_ID, "docs", 1, title = "Guide", customTitle = "My guide", url = "https://guide.example/"),
                ArcPin("3", PinSection.PINNED, DEFAULT_SPACE_ID, "deeper", 0, title = "Deep", url = "https://deep.example/")
            ))
        }

    @Test
    fun anExportedSpaceComesBackAsItWas() {
        val file = parseBookmarks(work.bookmarksHtml(DEFAULT_SPACE_ID))
        assertEquals("Personal", file.title)
        val state = requireNotNull(ArcState().importBookmarks(file, "Copy", "s-copy"))
        assertEquals(state, state.normalized())
        assertEquals("Copy", state.spaces.last().title)
        fun outline(of: ArcState, space: String) = of.pinnedRows(space, includeCollapsed = true).map { row ->
            val entry = row.entry
            row.depth to if (entry is PinnedEntry.Pin) "${entry.pin.label} ${entry.pin.url}" else (entry as PinnedEntry.Folder).folder.title
        }
        assertEquals(outline(work, DEFAULT_SPACE_ID), outline(state, "s-copy"))
        // The rest of the sidebar is as it was, and nothing is open yet.
        assertEquals(DEFAULT_SPACE_ID, state.activeSpaceId)
        assertTrue(state.pins.all { it.tabId == null })
        assertEquals(state.bookmarksHtml("s-copy").substringAfter("</H1>"), work.bookmarksHtml(DEFAULT_SPACE_ID).substringAfter("</H1>"))
    }

    @Test
    fun importingIntoThisSpaceUsesOneNewFolderAtTheEnd() {
        val file = parseBookmarks(work.bookmarksHtml(DEFAULT_SPACE_ID))
        val state = requireNotNull(work.importBookmarks(file, "  ", null))
        assertEquals(1, state.spaces.size)
        assertEquals(state, state.normalized())
        val top = state.siblings(DEFAULT_SPACE_ID, null)
        assertEquals("Imported Bookmarks", (top.last() as PinnedEntry.Folder).folder.title)
        assertEquals(3, top.size)
        assertEquals(work.pins, state.pins.take(3))
    }

    @Test
    fun anImportThatDoesNotFitChangesNothing() {
        val file = parseBookmarks(work.bookmarksHtml(DEFAULT_SPACE_ID))
        val full = ArcState(pins = (1..2_998).map { ArcPin("$it", PinSection.PINNED, DEFAULT_SPACE_ID, url = "https://a.example/$it") })
        assertNull(full.importBookmarks(file, "x", null))
        assertNotNull(full.copy(pins = full.pins.drop(1)).importBookmarks(file, "x", null))
        val spaces = ArcState(spaces = (0 until 50).map { ArcSpace("s$it", "s", "x", 0, it) }, activeSpaceId = "s0")
        assertNull(spaces.importBookmarks(file, "x", "new"))
        assertNotNull(spaces.importBookmarks(file, "x", null))
    }

    @Test
    fun bookmarksKeepOneLevelOfFolders() {
        val flat = parseBookmarks(work.bookmarksHtml(DEFAULT_SPACE_ID)).flat("Imported")
        assertEquals(
            listOf("Docs / Deeper" to "Deep", "Docs" to "My guide", "Imported" to "Loose <one>"),
            flat.map { it.folder to it.title }
        )
    }
}
