package com.skonester.shiira.browser.arc

/*
 * Reads the bookmarks file every browser can export, and turns it into pinned tabs. Ported from the
 * desktop's import-bookmarks.js and browser-import.js, whose parser is adapted from Orbe (MIT).
 * See THIRD_PARTY_NOTICES/orbe-MIT.txt.
 *
 * The file is only read as text, within the limits below. Nothing in it can run.
 */

const val MAX_IMPORT_BYTES = 8 * 1024 * 1024
private const val MAX_TAG = 512 * 1024
private const val MAX_BOOKMARKS = 3_000
private const val MAX_IMPORT_FOLDERS = 600
private const val MAX_DEPTH = 8
private const val MAX_ITEMS = 30_000
private const val MAX_TITLE = 200

/** What a profile's Spaces can hold, as on the desktop. */
private const val MAX_SPACES = 50
private const val MAX_FOLDERS = 1_000
private const val MAX_PINS = 3_000

sealed interface ImportNode {
    data class Folder(val name: String, val children: List<ImportNode>) : ImportNode
    data class Link(val url: String, val title: String) : ImportNode
}

data class BookmarkFile(
    val nodes: List<ImportNode> = emptyList(),
    val bookmarks: Int = 0,
    val folders: Int = 0,
    /** Links that are not web pages, such as bookmarklets. */
    val dropped: Int = 0,
    /** The file holds more than can be imported at once. */
    val truncated: Boolean = false,
    /** What the file calls itself. Empty when it only says "Bookmarks". */
    val title: String = "",
    val isBookmarkFile: Boolean = false
)

private val ENTITY = Regex("&(#[xX][0-9a-fA-F]{1,6}|#\\d{1,7}|[a-zA-Z]{2,6});")
private val ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ")

private fun decodeEntities(text: String): String {
    if ('&' !in text) return text
    return ENTITY.replace(text) { match ->
        val entity = match.groupValues[1]
        if (entity[0] != '#') return@replace ENTITIES[entity.lowercase()] ?: match.value
        val code = if (entity[1] == 'x' || entity[1] == 'X') entity.drop(2).toInt(16) else entity.drop(1).toInt()
        if (code in 1..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else ""
    }
}

private val TAGS = Regex("<[^>]*>")
private val INVISIBLE = Regex("[\\u200b-\\u200f\\u202a-\\u202e\\u2066-\\u2069\\ufeff]")
private val SPACES = Regex("[\\s\\u0000-\\u001f\\u007f]+")

private fun cleanTitle(text: String): String =
    decodeEntities(text.replace(TAGS, "")).replace(INVISIBLE, "").replace(SPACES, " ").trim().let {
        // Never cuts an emoji in half.
        if (it.length <= MAX_TITLE) it else it.take(if (it[MAX_TITLE - 1].isHighSurrogate()) MAX_TITLE - 1 else MAX_TITLE)
    }

private val HREF = Regex("\\shref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
private val TOOLBAR = Regex("\\spersonal_toolbar_folder\\s*=\\s*[\"']?true", RegexOption.IGNORE_CASE)
private val GENERIC_TITLE = Regex("^(bookmarks?|bookmarks menu|bookmarks bar|favorites|favourites)?$", RegexOption.IGNORE_CASE)

private fun webUrlIn(tag: String): String? {
    val groups = HREF.find(tag)?.groups ?: return null
    val url = decodeEntities((groups[1] ?: groups[2] ?: groups[3])?.value.orEmpty()).trim()
    return url.takeIf { parseWebAddress(it) != null }
}

private class OpenFolder(val name: String, val isToolbar: Boolean = false) {
    val children = ArrayList<Any>()
}

fun parseBookmarks(source: String): BookmarkFile {
    // Only ASCII letters change, so every position stays the same as in the source.
    val lower = String(CharArray(source.length) { i -> source[i].let { if (it in 'A'..'Z') it + 32 else it } })
    val root = OpenFolder("")
    val stack = arrayListOf(root)
    var rootOpened = false
    var pending: OpenFolder? = null
    /** How many folders deeper than [MAX_DEPTH] we are. What is in them goes into the last one kept. */
    var overflow = 0
    var bookmarks = 0
    var folders = 0
    var dropped = 0
    var items = 0
    var truncated = false

    fun isTag(at: Int, name: String): Boolean =
        lower.startsWith(name, at) && lower.getOrNull(at + name.length).let { it == null || (it !in 'a'..'z' && it !in '0'..'9') }

    fun textUntil(from: Int, closing: String): String {
        val near = lower.substring(from, minOf(lower.length, from + 4_000))
        val end = near.indexOf(closing).takeIf { it >= 0 } ?: near.indexOf('<').takeIf { it >= 0 } ?: near.length
        return cleanTitle(source.substring(from, from + end))
    }

    var at = 0
    var close = -1
    while (true) {
        at = source.indexOf('<', at)
        if (at < 0) break
        if (close < at) {
            close = source.indexOf('>', at)
            if (close < 0) break
        }
        if (close - at > MAX_TAG) {
            at++
            continue
        }
        val name = at + 1
        when {
            isTag(name, "/dl") -> {
                if (overflow > 0) overflow-- else if (stack.size > 1) stack.removeAt(stack.lastIndex)
                pending = null
            }
            isTag(name, "dl") -> {
                val folder = pending
                when {
                    folder != null && stack.size > MAX_DEPTH -> overflow++
                    folder != null -> {
                        stack.last().children += folder
                        stack += folder
                        folders++
                    }
                    stack.size > 1 || rootOpened -> overflow++
                    else -> rootOpened = true
                }
                pending = null
            }
            isTag(name, "h3") || isTag(name, "a") -> {
                if (++items > MAX_ITEMS) {
                    truncated = true
                    break
                }
                val tag = source.substring(at, close + 1)
                if (isTag(name, "h3")) {
                    if (folders >= MAX_IMPORT_FOLDERS) {
                        truncated = true
                        pending = null
                    } else {
                        pending = OpenFolder(textUntil(close + 1, "</h3").ifEmpty { "—" }, TOOLBAR.containsMatchIn(tag))
                    }
                } else {
                    val url = webUrlIn(tag)
                    if (url == null) {
                        dropped++
                    } else if (bookmarks >= MAX_BOOKMARKS) {
                        truncated = true
                        break
                    } else {
                        stack.last().children += ImportNode.Link(url, textUntil(close + 1, "</a").ifEmpty { url })
                        bookmarks++
                    }
                }
            }
        }
        at = close + 1
    }

    // Empty folders are left out.
    var kept = 0
    fun build(folder: OpenFolder): List<ImportNode> = folder.children.mapNotNull { child ->
        when (child) {
            is ImportNode.Link -> child
            is OpenFolder -> build(child).takeIf { it.isNotEmpty() }?.let {
                kept++
                ImportNode.Folder(child.name, it)
            }
            else -> null
        }
    }
    // What is on the bookmarks bar comes first, without a folder around it.
    val bar = root.children.firstOrNull { it is OpenFolder && it.isToolbar } as OpenFolder?
    val barNodes = if (bar == null) emptyList() else build(bar)
    if (bar != null) root.children.remove(bar)
    val nodes = barNodes + build(root)

    val head = lower.take(2_000)
    val titleAt = head.indexOf("<title>")
    val title = if (titleAt < 0) "" else textUntil(titleAt + 7, "</title")
    return BookmarkFile(
        nodes, bookmarks, kept, dropped, truncated,
        title = if (GENERIC_TITLE.matches(title)) "" else title.take(60),
        isBookmarkFile = "netscape-bookmark-file" in head
    )
}

/**
 * Adds the file's links as pinned tabs that are not open yet, in a new Space with the id
 * [newSpaceId], or in a folder of the Space on screen when that is null. Folders start closed.
 * Returns null when that would be more than the sidebar can hold.
 */
fun ArcState.importBookmarks(file: BookmarkFile, name: String, newSpaceId: String?): ArcState? {
    val title = name.trim().take(60).ifEmpty { "Imported Bookmarks" }
    val parentCount = if (newSpaceId == null) 1 else 0
    if (newSpaceId != null && spaces.size >= MAX_SPACES) return null
    if (folders.size + file.folders + parentCount > MAX_FOLDERS || pins.size + file.bookmarks > MAX_PINS) return null

    val spaceId = newSpaceId ?: activeSpaceId
    val parentId = if (newSpaceId == null) newArcId("f-") else null
    val prepared = if (newSpaceId != null) addSpace(title, "🔖", SPACE_COLORS[spaces.size % SPACE_COLORS.size], newSpaceId)
    else addFolder(title, spaceId, id = parentId!!)

    val newFolders = ArrayList<ArcFolder>()
    val newPins = ArrayList<ArcPin>()
    fun walk(nodes: List<ImportNode>, parent: String?) {
        nodes.forEachIndexed { position, node ->
            when (node) {
                is ImportNode.Folder -> {
                    val folder = ArcFolder(newArcId("f-"), spaceId, parent, node.name.take(120), collapsed = true, position = position)
                    newFolders += folder
                    walk(node.children, folder.id)
                }
                is ImportNode.Link -> newPins += ArcPin(
                    id = newArcId("p-"), section = PinSection.PINNED, spaceId = spaceId, parentId = parent,
                    position = position, title = node.title, url = node.url
                )
            }
        }
    }
    walk(file.nodes, parentId)
    return prepared.copy(folders = prepared.folders + newFolders, pins = prepared.pins + newPins)
}

/** A link with the name of the folder it goes in. Bookmarks have one level of folders. */
data class FlatBookmark(val title: String, val url: String, val folder: String)

fun BookmarkFile.flat(looseFolder: String): List<FlatBookmark> {
    val result = ArrayList<FlatBookmark>(bookmarks)
    fun walk(nodes: List<ImportNode>, path: String?) {
        for (node in nodes) {
            when (node) {
                is ImportNode.Link -> result += FlatBookmark(node.title, node.url, path ?: looseFolder)
                is ImportNode.Folder -> walk(node.children, if (path == null) node.name.take(120) else "$path / ${node.name}".take(120))
            }
        }
    }
    walk(nodes, null)
    return result
}
