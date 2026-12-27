package com.skonester.shiira.browser.arc.ui

import android.content.Context
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocalLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.ui.graphics.vector.ImageVector
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcCommand
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.ArcState
import com.skonester.shiira.browser.arc.ArchivedTab
import com.skonester.shiira.browser.arc.CommandIcon
import com.skonester.shiira.browser.arc.NoteKind
import com.skonester.shiira.browser.arc.PinSection
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.browser.gecko.GeckoPageHelper
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.devices.DevicesActionActivity
import com.skonester.shiira.browser.viewmodel.*

/** What the address bar can offer besides pages: commands, other Spaces and the archive. */
data class CommandBarContent(
    val commands: List<ArcCommand> = emptyList(),
    val spaces: List<ArcSpace> = emptyList(),
    val archive: List<ArchivedTab> = emptyList(),
    val onFocusSpace: (String) -> Unit = {},
    val onRestoreArchived: (String) -> Unit = {}
)

internal fun CommandIcon.vector(): ImageVector = when (this) {
    CommandIcon.SIDEBAR -> Icons.Outlined.ViewSidebar
    CommandIcon.SPACE -> Icons.Outlined.AutoAwesomeMosaic
    CommandIcon.PIN -> Icons.Outlined.PushPin
    CommandIcon.STAR -> Icons.Outlined.StarBorder
    CommandIcon.LINK -> Icons.Outlined.Link
    CommandIcon.PAGE -> Icons.Outlined.Description
    CommandIcon.FOLDER -> Icons.Outlined.CreateNewFolder
    CommandIcon.ARCHIVE -> Icons.Outlined.Inventory2
    CommandIcon.UNDO -> Icons.AutoMirrored.Outlined.Undo
    CommandIcon.PRIVATE -> Icons.Outlined.VisibilityOff
    CommandIcon.LIBRARY -> Icons.Outlined.LocalLibrary
    CommandIcon.TABS -> Icons.Outlined.Tab
    CommandIcon.DEVICE -> Icons.Outlined.Devices
    CommandIcon.SETTINGS -> Icons.Outlined.Settings
    CommandIcon.NOTE -> Icons.Outlined.EditNote
    CommandIcon.BOOST -> Icons.Outlined.Bolt
    CommandIcon.CAPTURE -> Icons.Outlined.Crop
    CommandIcon.SPLIT -> Icons.Outlined.Splitscreen
}

/** The commands that make sense for the tab on screen, in the desktop command bar's order. */
internal fun arcCommands(
    context: Context,
    viewModel: BrowserViewModel,
    state: ArcState,
    tab: BrowserTab
): List<ArcCommand> = buildList {
    fun text(id: Int, vararg args: Any) = context.getString(id, *args)
    fun add(id: String, label: String, keywords: String, icon: CommandIcon, run: () -> Unit) =
        add(ArcCommand(id, label, keywords, icon, run))
    fun open(overlay: BrowserOverlay) = viewModel.openOverlay(overlay)
    fun settings(screen: SettingsSubScreen) = open(BrowserOverlay.Settings(screen, closeOnBack = true))
    fun showMenu(menu: SidebarMenu) {
        viewModel.closeOverlay()
        viewModel.showArcMenu(menu)
    }

    val space = state.activeSpace
    val onPage = !tab.isNewTab
    val canPin = onPage && !tab.isIncognito && isWebUrl(tab.url)
    val pin = state.pinForTab(tab.id)

    add("sidebar", text(R.string.arc_open_sidebar), "spaces tabs pinned favorites", CommandIcon.SIDEBAR) { open(BrowserOverlay.Sidebar) }
    add("archive", text(R.string.arc_cmd_archived), "archive old closed", CommandIcon.ARCHIVE) { open(BrowserOverlay.Archive) }
    add("new_space", text(R.string.arc_new_space) + "…", "create add", CommandIcon.SPACE) { showMenu(SidebarMenu.NewSpace) }
    add("new_note", text(R.string.arc_new_note), "write checklist todo", CommandIcon.NOTE) { viewModel.newNote(NoteKind.NOTE) }
    add("new_easel", text(R.string.arc_new_easel), "draw canvas sketch whiteboard", CommandIcon.NOTE) { viewModel.newNote(NoteKind.EASEL) }
    add("notes", text(R.string.arc_notes_title), "library notes easel", CommandIcon.NOTE) { viewModel.openNotes() }
    add("clear_today", text(R.string.arc_cmd_clear_today), "close archive", CommandIcon.ARCHIVE) {
        viewModel.closeOverlay()
        viewModel.clearTodayTabs()
    }
    add("edit_space", text(R.string.arc_cmd_edit_space_fmt, space.title), "rename colour color icon emoji theme", CommandIcon.SPACE) {
        showMenu(SidebarMenu.EditSpace(space.id))
    }
    add("little", text(R.string.arc_little), "quick window peek", CommandIcon.PAGE) { viewModel.openLittle() }
    if (onPage) {
        add("split", text(R.string.arc_split), "side by side two pages stacked", CommandIcon.SPLIT) { viewModel.showSplitMenu() }
    }
    if (canPin && pin?.section != PinSection.FAVORITE) {
        add("pin", text(if (pin == null) R.string.arc_pin_tab else R.string.arc_unpin_tab), "keep", CommandIcon.PIN) {
            viewModel.closeOverlay()
            viewModel.togglePin(tab.id)
        }
        add("favorite", text(R.string.arc_add_favorite), "favourite star", CommandIcon.STAR) {
            viewModel.closeOverlay()
            viewModel.addTabToFavorites(tab.id)
        }
    }
    if (onPage && isWebUrl(tab.url)) {
        add("copy_link", text(R.string.copy_link), "url address clean", CommandIcon.LINK) {
            viewModel.closeOverlay()
            viewModel.copyTabLink(tab.id)
        }
        add("copy_markdown", text(R.string.arc_copy_markdown), "url clean", CommandIcon.LINK) {
            viewModel.closeOverlay()
            viewModel.copyTabLink(tab.id, markdown = true)
        }
        if (!tab.isIncognito) {
            add("boost", text(R.string.arc_boost_site), "css style theme look", CommandIcon.BOOST) {
                viewModel.closeOverlay()
                viewModel.openBoostEditor()
            }
            add("capture", text(R.string.arc_capture_page), "screenshot picture image area crop easel", CommandIcon.CAPTURE) { viewModel.capturePage() }
            add("zap", text(R.string.arc_boost_zap), "zap remove element block", CommandIcon.BOOST) { viewModel.startZap() }
            add("send", text(R.string.devices_send_to_device), "share phone computer desktop", CommandIcon.DEVICE) {
                viewModel.closeOverlay()
                context.startActivity(
                    Intent(context, DevicesActionActivity::class.java)
                        .setAction(Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, tab.url)
                        .putExtra(Intent.EXTRA_SUBJECT, tab.title)
                )
            }
        }
        add("find", text(R.string.find_in_page), "search text", CommandIcon.PAGE) {
            viewModel.closeOverlay()
            viewModel.setFindInPageActive(true)
        }
        add("print", text(R.string.menu_print), "paper pdf", CommandIcon.PAGE) {
            viewModel.closeOverlay()
            GeckoPageHelper.printPage(context, tab) { viewModel.showSnackbar(it) }
        }
        add("save_page", text(R.string.arc_cmd_save_page), "offline download", CommandIcon.PAGE) {
            viewModel.closeOverlay()
            viewModel.saveOfflinePageForActiveTab()
        }
        add("desktop_site", text(R.string.desktop_site), "toggle mobile", CommandIcon.PAGE) {
            viewModel.closeOverlay()
            GeckoSessionRegistry.setDesktopSite(tab.id, viewModel.toggleDesktopSiteForActiveTab())
        }
    }
    add("new_folder", text(R.string.arc_new_folder) + "…", "group pinned", CommandIcon.FOLDER) { showMenu(SidebarMenu.NewFolder()) }
    add("export_space", text(R.string.arc_export_space), "share html", CommandIcon.SPACE) { showMenu(SidebarMenu.ExportSpace(space.id)) }
    add("brightness", text(R.string.arc_brightness) + "…", "dim darker night light screen", CommandIcon.SETTINGS) {
        showMenu(SidebarMenu.Brightness)
    }
    add("import_bookmarks", text(R.string.arc_import_title) + "…", "html chrome firefox edge arc space file bring", CommandIcon.LIBRARY) {
        showMenu(SidebarMenu.PickBookmarks)
    }
    if (viewModel.recentlyClosedTabs.value.isNotEmpty()) {
        add("reopen", text(R.string.arc_cmd_reopen), "undo", CommandIcon.UNDO) { viewModel.reopenLastClosedTab() }
    }
    add("private_tab", text(R.string.new_incognito_tab), "private", CommandIcon.PRIVATE) { viewModel.createNewTab(isIncognito = true) }
    add("all_tabs", text(R.string.arc_cmd_all_tabs), "expose overview grid switcher groups", CommandIcon.TABS) {
        open(BrowserOverlay.TabSwitcher(showIncognito = tab.isIncognito))
    }
    add("history", text(R.string.history), "visited", CommandIcon.LIBRARY) { open(BrowserOverlay.History) }
    add("downloads", text(R.string.downloads), "files saved", CommandIcon.LIBRARY) { open(BrowserOverlay.Downloads) }
    add("bookmarks", text(R.string.bookmarks), "saved", CommandIcon.LIBRARY) { open(BrowserOverlay.Bookmarks) }
    add("reading_list", text(R.string.reading_list_title), "saved articles", CommandIcon.LIBRARY) { open(BrowserOverlay.ReadingList) }
    add("devices", text(R.string.arc_cmd_devices), "phone pair send computer", CommandIcon.DEVICE) { settings(SettingsSubScreen.SHIIRA_ACCOUNT) }
    add("passwords", text(R.string.arc_cmd_passwords), "logins autofill", CommandIcon.SETTINGS) { settings(SettingsSubScreen.AUTOFILL) }
    add("extensions", text(R.string.arc_cmd_extensions), "add-ons addons", CommandIcon.SETTINGS) { settings(SettingsSubScreen.EXTENSIONS) }
    add("link_routing", text(R.string.arc_route_title), "air traffic control external links rules", CommandIcon.LINK) {
        settings(SettingsSubScreen.LINK_ROUTING)
    }
    add("boosts", text(R.string.arc_boosts_title), "css style sites", CommandIcon.BOOST) { settings(SettingsSubScreen.BOOSTS) }
    add("themes", text(R.string.arc_cmd_themes), "colour color look appearance dark light", CommandIcon.SETTINGS) { settings(SettingsSubScreen.THEME) }
    if (hasHardwareKeyboard(context)) {
        add("shortcuts", text(R.string.arc_keys_title), "hotkeys keys help", CommandIcon.SETTINGS) {
            viewModel.closeOverlay()
            showKeyboardShortcuts(context)
        }
    }
    add("settings", text(R.string.settings), "preferences options", CommandIcon.SETTINGS) { settings(SettingsSubScreen.MAIN) }
}

internal fun commandBarContent(context: Context, viewModel: BrowserViewModel, state: ArcState, tab: BrowserTab) =
    CommandBarContent(
        commands = arcCommands(context, viewModel, state, tab),
        spaces = state.orderedSpaces.filterNot { it.id == state.activeSpaceId },
        archive = state.archive,
        onFocusSpace = {
            viewModel.closeOverlay()
            viewModel.focusSpace(it)
        },
        onRestoreArchived = { viewModel.restoreArchivedTab(it) }
    )
