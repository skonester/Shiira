package com.skonester.shiira.browser.arc

/** Which menu or dialog of the sidebar is open. Commands can open one without the sidebar. */
sealed interface SidebarMenu {
    data class Tab(val tabId: String) : SidebarMenu
    data class Pin(val pinId: String) : SidebarMenu
    data class Folder(val folderId: String) : SidebarMenu
    data class Space(val spaceId: String) : SidebarMenu
    /** What the + button can make. */
    data object New : SidebarMenu
    data object NewSpace : SidebarMenu
    data class EditSpace(val spaceId: String) : SidebarMenu
    data class DeleteSpace(val spaceId: String) : SidebarMenu
    data class RenamePin(val pinId: String) : SidebarMenu
    data class RenameFolder(val folderId: String) : SidebarMenu

    /** A new folder, which can take a pin or an open tab with it. */
    data class NewFolder(val parentId: String? = null, val pinId: String? = null, val tabId: String? = null) : SidebarMenu
    data class PinToFolder(val pinId: String) : SidebarMenu
    data class FolderToFolder(val folderId: String) : SidebarMenu
    /** Which Space a tab or pin moves to, a link opens in, or a peeked page is kept in. */
    data class PickSpace(
        val tabId: String? = null,
        val pinId: String? = null,
        val link: String? = null,
        val peek: Boolean = false
    ) : SidebarMenu

    /** Which open tab goes next to the one on screen. */
    data object PickSplit : SidebarMenu
    /** What can be done with the two pages on screen. */
    data object Split : SidebarMenu

    /** Saves a Space's pinned tabs as a bookmarks file. */
    data class ExportSpace(val spaceId: String) : SidebarMenu
    /** How bright pages are drawn. */
    data object Brightness : SidebarMenu
    /** Asks for a bookmarks file. */
    data object PickBookmarks : SidebarMenu
    /** Where the bookmarks from that file go. */
    data object ImportBookmarks : SidebarMenu
}
