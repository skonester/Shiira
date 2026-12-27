package com.skonester.shiira.browser.arc

import java.util.UUID

/*
 * Data for the Arc-style features shared with the desktop app: Spaces, pinned tabs, folders,
 * favorites and the archive.
 *
 * The data model follows Solamar (https://github.com/Bambeek/solamar, GPL-3.0-or-later), through
 * the desktop app's src/renderer/modules/spaces-model.js. See THIRD_PARTY_NOTICES.
 *
 * On Android a pinned tab or favorite is an entry of its own that links to an open tab. Closing
 * the tab, or Android discarding it, only breaks the link, and the entry stays in the sidebar.
 */

const val DEFAULT_SPACE_ID = "space-personal"
const val MAX_ARCHIVED_TABS = 500
const val MIN_PAGE_BRIGHTNESS = 20

val SPACE_COLORS: List<Long> = listOf(
    0xFF7C6CF2, 0xFF3B82F6, 0xFF10B981, 0xFFF59E0B,
    0xFFEF4444, 0xFFEC4899, 0xFF28D7EF, 0xFF64748B
)

val SPACE_ICONS: List<String> = listOf(
    "🏠", "💼", "🎮", "📚", "🎵", "✈️", "🛒", "🧪",
    "💡", "🌙", "⭐", "🔥", "🎨", "📰", "💬", "🌿"
)

/** How long an unopened Today tab waits before it is archived. 0 means never. */
val ARCHIVE_HOUR_CHOICES: List<Int> = listOf(0, 6, 12, 24, 168)

data class ArcSpace(
    val id: String,
    val title: String,
    val icon: String,
    val color: Long,
    val position: Int
)

/** A folder in a Space's pinned section. Folders can be nested. */
data class ArcFolder(
    val id: String,
    val spaceId: String,
    val parentId: String? = null,
    val title: String,
    val collapsed: Boolean = false,
    val position: Int = 0
)

enum class PinSection { FAVORITE, PINNED }

/** A favorite (shared by every Space) or a pinned tab (belongs to one Space). */
data class ArcPin(
    val id: String,
    val section: PinSection,
    val spaceId: String? = null,
    val parentId: String? = null,
    val position: Int = 0,
    val title: String = "",
    val customTitle: String = "",
    val url: String,
    /** The open tab showing this pin, if there is one. */
    val tabId: String? = null
) {
    val label: String
        get() = customTitle.ifBlank { title }.ifBlank { hostOf(url) }.ifBlank { url }
}

data class ArchivedTab(
    val id: String,
    val url: String,
    val title: String,
    val spaceId: String?,
    val archivedAt: Long
)

/** The user's choices in Settings > Spaces and sidebar. */
data class ArcOptions(
    /** Hours before an unopened Today tab is archived. Off until the user turns it on. */
    val archiveHours: Int = 0,
    /** Shows the sidebar button beside the address bar, not only on the home page. */
    val sidebarButtonOnPages: Boolean = true,
    /** Links on a pinned tab that lead to another site open in Peek, so the tab keeps its page. */
    val peekLinks: Boolean = true,
    /** How bright pages are drawn, in percent. */
    val pageBrightness: Int = 100
)

data class ArcState(
    val spaces: List<ArcSpace> = listOf(defaultSpace()),
    val activeSpaceId: String = DEFAULT_SPACE_ID,
    val folders: List<ArcFolder> = emptyList(),
    val pins: List<ArcPin> = emptyList(),
    /** Which Space each open Today tab belongs to. */
    val tabSpaces: Map<String, String> = emptyMap(),
    /** The tab last used in each Space, reopened when the Space is chosen again. */
    val lastTabBySpace: Map<String, String> = emptyMap(),
    val archive: List<ArchivedTab> = emptyList(),
    val options: ArcOptions = ArcOptions()
) {
    val orderedSpaces: List<ArcSpace> get() = spaces.sortedBy { it.position }

    val activeSpace: ArcSpace
        get() = spaces.firstOrNull { it.id == activeSpaceId } ?: orderedSpaces.first()

    val favorites: List<ArcPin>
        get() = pins.filter { it.section == PinSection.FAVORITE }.sortedBy { it.position }

    fun pinForTab(tabId: String): ArcPin? = pins.firstOrNull { it.tabId == tabId }

    /** The Space an open tab belongs to, or null for a favorite, which belongs to all of them. */
    fun spaceOfTab(tabId: String): String? {
        val pin = pinForTab(tabId)
        if (pin != null) return pin.spaceId
        return tabSpaces[tabId] ?: activeSpaceId
    }
}

/** What the Arc rules need to know about an open, non-private tab. */
data class OpenTab(
    val id: String,
    val url: String,
    val title: String,
    val openerTabId: String? = null,
    val isNewTab: Boolean = false,
    val lastAccessedAt: Long = 0L
)

fun defaultSpace(): ArcSpace = ArcSpace(
    id = DEFAULT_SPACE_ID,
    title = "Personal",
    icon = SPACE_ICONS[0],
    color = SPACE_COLORS[0],
    position = 0
)

internal fun newArcId(prefix: String): String =
    prefix + UUID.randomUUID().toString().replace("-", "").take(16)

fun hostOf(url: String): String {
    val afterScheme = url.substringAfter("://", missingDelimiterValue = "")
    if (afterScheme.isEmpty()) return ""
    val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' && it != '\\' }
    return authority.substringAfterLast('@').substringBefore(':').lowercase().removePrefix("www.")
}

/** Only ordinary web pages can be pinned, archived or routed. */
fun isWebUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)
