package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.HorizontalSplit
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.VerticalSplit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcPin
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.ArcState
import com.skonester.shiira.browser.arc.NoteKind
import com.skonester.shiira.browser.arc.PinSection
import com.skonester.shiira.browser.arc.PinnedEntry
import com.skonester.shiira.browser.arc.SPACE_COLORS
import com.skonester.shiira.browser.arc.SPACE_ICONS
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.SplitLayout
import com.skonester.shiira.browser.arc.addFolder
import com.skonester.shiira.browser.arc.isInsideFolder
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.arc.nudgePin
import com.skonester.shiira.browser.arc.openTabIdsInSpace
import com.skonester.shiira.browser.arc.pinnedRows
import com.skonester.shiira.browser.arc.placeFolder
import com.skonester.shiira.browser.arc.placePin
import com.skonester.shiira.browser.arc.removeFolder
import com.skonester.shiira.browser.arc.renameFolder
import com.skonester.shiira.browser.arc.renamePin
import com.skonester.shiira.browser.arc.toggleFolder
import com.skonester.shiira.browser.arc.unpin
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun ArcMenuHost(
    menu: SidebarMenu?,
    state: ArcState,
    tabs: List<BrowserTab>,
    viewModel: BrowserViewModel,
    onMenuChange: (SidebarMenu?) -> Unit
) {
    val close = { onMenuChange(null) }
    var exporting by rememberSaveable { mutableStateOf<String?>(null) }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/html")) { target ->
        val spaceId = exporting
        exporting = null
        if (target != null && spaceId != null) viewModel.exportSpace(spaceId, target)
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { source ->
        if (source != null) viewModel.readBookmarksFile(source)
    }
    when (menu) {
        null -> Unit

        SidebarMenu.PickBookmarks -> {
            val noPicker = stringResource(R.string.arc_import_unreadable)
            LaunchedEffect(menu) {
                close()
                // Some file apps do not know what an .html file is.
                runCatching { importPicker.launch(arrayOf("text/html", "text/plain", "application/xhtml+xml", "application/octet-stream")) }
                    .onFailure { viewModel.showSnackbar(noPicker) }
            }
        }

        SidebarMenu.Brightness -> BrightnessSheet(
            brightness = state.options.pageBrightness,
            onChange = { viewModel.setPageBrightness(it) },
            onDismiss = close
        )

        SidebarMenu.ImportBookmarks -> {
            val file by viewModel.bookmarkFile.collectAsStateWithLifecycle()
            val current = file
            if (current == null) LaunchedEffect(menu) { close() }
            else ImportSheet(
                file = current,
                space = state.activeSpace,
                onDismiss = { close(); viewModel.dropBookmarksFile() }
            ) { target, name -> close(); viewModel.importBookmarks(target, name) }
        }

        is SidebarMenu.ExportSpace -> {
            val nothingToExport = stringResource(R.string.arc_export_empty)
            LaunchedEffect(menu) {
                close()
                val space = state.spaces.firstOrNull { it.id == menu.spaceId } ?: return@LaunchedEffect
                if (state.pins.none { it.spaceId == space.id }) {
                    viewModel.showSnackbar(nothingToExport)
                } else {
                    exporting = space.id
                    val fileName = space.title.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().ifBlank { "Space" }
                    runCatching { exportPicker.launch("$fileName.html") }.onFailure { exporting = null }
                }
            }
        }

        is SidebarMenu.Tab -> {
            val tab = tabs.firstOrNull { it.id == menu.tabId && !it.isIncognito }
            if (tab == null) LaunchedEffect(menu) { close() }
            else TabMenu(tab, state, viewModel, onMenuChange)
        }

        is SidebarMenu.Pin -> {
            val pin = state.pins.firstOrNull { it.id == menu.pinId }
            if (pin == null) LaunchedEffect(menu) { close() }
            else PinMenu(pin, tabs.firstOrNull { it.id == pin.tabId }, state, viewModel, onMenuChange)
        }

        is SidebarMenu.Folder -> {
            val folder = state.folders.firstOrNull { it.id == menu.folderId }
            if (folder == null) {
                LaunchedEffect(menu) { close() }
            } else {
                MenuSheet(title = folder.title, onDismiss = close) {
                    MenuRow(
                        if (folder.collapsed) Icons.Outlined.FolderOpen else Icons.Outlined.Folder,
                        stringResource(if (folder.collapsed) R.string.arc_expand else R.string.arc_collapse)
                    ) { close(); viewModel.updateArc { it.toggleFolder(folder.id) } }
                    MenuRow(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.arc_rename), "arc_menu_rename_folder") {
                        onMenuChange(SidebarMenu.RenameFolder(folder.id))
                    }
                    MenuRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.arc_new_folder_inside)) {
                        onMenuChange(SidebarMenu.NewFolder(parentId = folder.id))
                    }
                    if (state.folders.count { it.spaceId == folder.spaceId } > 1) {
                        MenuRow(Icons.AutoMirrored.Outlined.DriveFileMove, stringResource(R.string.arc_move_to_folder)) {
                            onMenuChange(SidebarMenu.FolderToFolder(folder.id))
                        }
                    }
                    MenuRow(
                        Icons.Outlined.DeleteOutline, stringResource(R.string.arc_delete_folder), "arc_menu_delete_folder",
                        isDestructive = true
                    ) { close(); viewModel.updateArc { it.removeFolder(folder.id) } }
                }
            }
        }

        is SidebarMenu.Space -> {
            val space = state.spaces.firstOrNull { it.id == menu.spaceId }
            if (space == null) LaunchedEffect(menu) { close() }
            else SpaceMenu(space, state, viewModel, onMenuChange)
        }

        SidebarMenu.New -> MenuSheet(title = stringResource(R.string.arc_new), onDismiss = close) {
            MenuRow(Icons.Outlined.AutoAwesomeMosaic, stringResource(R.string.arc_new_space), "arc_menu_new_space") {
                onMenuChange(SidebarMenu.NewSpace)
            }
            MenuRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.arc_new_folder), "arc_menu_new_folder") {
                onMenuChange(SidebarMenu.NewFolder())
            }
            MenuRow(Icons.Outlined.EditNote, stringResource(R.string.arc_new_note), "arc_menu_new_note") {
                close(); viewModel.newNote(NoteKind.NOTE)
            }
            MenuRow(Icons.Outlined.Brush, stringResource(R.string.arc_new_easel), "arc_menu_new_easel") {
                close(); viewModel.newNote(NoteKind.EASEL)
            }
            MenuRow(Icons.Outlined.PictureInPicture, stringResource(R.string.arc_little), "arc_menu_little") {
                close(); viewModel.openLittle()
            }
        }

        SidebarMenu.NewSpace -> SpaceEditor(space = null, spaceCount = state.spaces.size, onDismiss = close) { title, icon, color ->
            close()
            viewModel.createSpace(title, icon, color)
        }

        is SidebarMenu.EditSpace -> {
            val space = state.spaces.firstOrNull { it.id == menu.spaceId }
            if (space == null) LaunchedEffect(menu) { close() }
            else SpaceEditor(space = space, spaceCount = state.spaces.size, onDismiss = close) { title, icon, color ->
                close()
                viewModel.editSpace(space.id, title, icon, color)
            }
        }

        is SidebarMenu.DeleteSpace -> {
            val space = state.spaces.firstOrNull { it.id == menu.spaceId }
            if (space == null) {
                LaunchedEffect(menu) { close() }
            } else {
                val count = state.openTabIdsInSpace(space.id).size
                ConfirmDialog(
                    title = stringResource(R.string.arc_delete_space_title, "${space.icon} ${space.title}"),
                    body = if (count == 0) stringResource(R.string.arc_delete_space_body_empty)
                    else pluralStringResource(R.plurals.arc_delete_space_body, count, count),
                    confirm = stringResource(R.string.delete),
                    onDismiss = close
                ) { close(); viewModel.deleteSpace(space.id) }
            }
        }

        is SidebarMenu.RenamePin -> {
            val pin = state.pins.firstOrNull { it.id == menu.pinId }
            if (pin == null) LaunchedEffect(menu) { close() }
            else NameDialog(
                title = stringResource(R.string.arc_rename),
                label = stringResource(R.string.arc_tab_name),
                initial = pin.label,
                onDismiss = close
            ) { name -> close(); viewModel.updateArc { it.renamePin(pin.id, name) } }
        }

        is SidebarMenu.RenameFolder -> {
            val folder = state.folders.firstOrNull { it.id == menu.folderId }
            if (folder == null) LaunchedEffect(menu) { close() }
            else NameDialog(
                title = stringResource(R.string.arc_rename),
                label = stringResource(R.string.arc_folder_name),
                initial = folder.title,
                onDismiss = close
            ) { name -> close(); viewModel.updateArc { it.renameFolder(folder.id, name) } }
        }

        is SidebarMenu.NewFolder -> NameDialog(
            title = stringResource(R.string.arc_new_folder),
            label = stringResource(R.string.arc_folder_name),
            initial = "",
            onDismiss = close
        ) { name ->
            close()
            viewModel.createFolder(name, parentId = menu.parentId, pinId = menu.pinId, tabId = menu.tabId)
        }

        is SidebarMenu.PinToFolder -> {
            val pin = state.pins.firstOrNull { it.id == menu.pinId }
            val spaceId = pin?.spaceId ?: state.activeSpaceId
            if (pin == null) LaunchedEffect(menu) { close() }
            else FolderPicker(
                state = state, spaceId = spaceId, currentParent = pin.parentId, movingFolderId = null, onDismiss = close,
                onNewFolder = { onMenuChange(SidebarMenu.NewFolder(pinId = pin.id)) }
            ) { parent -> close(); viewModel.updateArc { it.placePin(pin.id, PinSection.PINNED, spaceId, parent) } }
        }

        is SidebarMenu.FolderToFolder -> {
            val folder = state.folders.firstOrNull { it.id == menu.folderId }
            if (folder == null) LaunchedEffect(menu) { close() }
            else FolderPicker(
                state = state, spaceId = folder.spaceId, currentParent = folder.parentId, movingFolderId = folder.id,
                onDismiss = close, onNewFolder = null
            ) { parent -> close(); viewModel.updateArc { it.placeFolder(folder.id, parent) } }
        }

        SidebarMenu.PickSplit -> {
            val candidates = remember(tabs) { viewModel.splitCandidates() }
            if (candidates.isEmpty()) LaunchedEffect(menu) { close() }
            else MenuSheet(title = stringResource(R.string.arc_split_pick), onDismiss = close) {
                candidates.take(60).forEach { tab ->
                    TabChoiceRow(tab) { close(); viewModel.openSplit(tab.id) }
                }
            }
        }

        SidebarMenu.Split -> {
            val split by viewModel.split.collectAsStateWithLifecycle()
            val area = LocalWindowInfo.current.containerSize
            val current = split
            if (current == null) {
                LaunchedEffect(menu) { close() }
            } else {
                val isColumns = current.layoutFor(area.width, area.height) == SplitLayout.COLUMNS
                MenuSheet(title = stringResource(R.string.arc_split), onDismiss = close) {
                    MenuRow(
                        if (isColumns) Icons.Outlined.SwapHoriz else Icons.Outlined.SwapVert, stringResource(R.string.arc_split_swap), "arc_split_swap"
                    ) { close(); viewModel.swapSplit() }
                    MenuRow(
                        if (isColumns) Icons.Outlined.HorizontalSplit else Icons.Outlined.VerticalSplit,
                        stringResource(if (isColumns) R.string.arc_split_rows else R.string.arc_split_columns), "arc_split_layout"
                    ) { close(); viewModel.arrangeSplit(if (isColumns) SplitLayout.ROWS else SplitLayout.COLUMNS) }
                    if (current.ratio != 0.5f) {
                        MenuRow(Icons.Outlined.Splitscreen, stringResource(R.string.arc_split_even), "arc_split_even") {
                            close(); viewModel.resizeSplit(0.5f)
                        }
                    }
                    if (viewModel.splitCandidates().size > 1) {
                        MenuRow(Icons.Outlined.Tab, stringResource(R.string.arc_split_other_tab), "arc_split_other_tab") {
                            onMenuChange(SidebarMenu.PickSplit)
                        }
                    }
                    MenuRow(Icons.Default.Close, stringResource(R.string.arc_split_close), "arc_split_close") { close(); viewModel.closeSplit() }
                }
            }
        }

        is SidebarMenu.PickSpace -> {
            val current = menu.tabId?.let { state.spaceOfTab(it) }
                ?: state.pins.firstOrNull { it.id == menu.pinId }?.spaceId
            val opensPage = menu.link != null || menu.peek
            MenuSheet(
                title = stringResource(if (opensPage) R.string.arc_open_in_space else R.string.arc_move_to_space),
                onDismiss = close
            ) {
                state.orderedSpaces.filterNot { it.id == current }.forEach { space ->
                    SpaceRow(space) {
                        close()
                        menu.tabId?.let { viewModel.moveTabToSpace(it, space.id) }
                        menu.pinId?.let { viewModel.movePinToSpace(it, space.id) }
                        menu.link?.let { viewModel.openLinkInSpace(it, space.id) }
                        if (menu.peek) viewModel.keepPeek(space.id)
                    }
                }
            }
        }
    }
}

@Composable
private fun TabMenu(tab: BrowserTab, state: ArcState, viewModel: BrowserViewModel, onMenuChange: (SidebarMenu?) -> Unit) {
    val close = { onMenuChange(null) }
    val canPin = isWebUrl(tab.url)
    MenuSheet(title = tab.title.ifBlank { tab.url }, subtitle = tab.url.takeIf { canPin }, onDismiss = close) {
        if (canPin) {
            MenuRow(Icons.Default.PushPin, stringResource(R.string.arc_pin_tab), "arc_menu_pin") {
                close(); viewModel.togglePin(tab.id)
            }
            MenuRow(Icons.Outlined.StarBorder, stringResource(R.string.arc_add_favorite), "arc_menu_favorite") {
                close(); viewModel.addTabToFavorites(tab.id)
            }
            MenuRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.arc_new_folder)) {
                onMenuChange(SidebarMenu.NewFolder(tabId = tab.id))
            }
        }
        SplitRow(tab.id, viewModel, close)
        MuteRow(tab.id, viewModel, close)
        if (state.spaces.size > 1) {
            MenuRow(Icons.AutoMirrored.Outlined.DriveFileMove, stringResource(R.string.arc_move_to_space), "arc_menu_move_space") {
                onMenuChange(SidebarMenu.PickSpace(tabId = tab.id))
            }
        }
        if (canPin) {
            MenuRow(Icons.Outlined.Link, stringResource(R.string.copy_link)) {
                close(); viewModel.copyLink(tab.title, tab.url)
            }
            MenuRow(Icons.Outlined.Code, stringResource(R.string.arc_copy_markdown)) {
                close(); viewModel.copyLink(tab.title, tab.url, markdown = true)
            }
            MenuRow(Icons.Outlined.ContentCopy, stringResource(R.string.arc_duplicate)) {
                close(); viewModel.createNewTab(url = tab.url, initialTitle = tab.title, openerTabId = tab.id)
            }
            MenuRow(Icons.Outlined.Inventory2, stringResource(R.string.arc_archive_tab), "arc_menu_archive") {
                close(); viewModel.archiveTab(tab.id)
            }
        }
        if (viewModel.otherTodayTabs(tab.id).isNotEmpty()) {
            MenuRow(Icons.Outlined.ClearAll, stringResource(R.string.arc_close_others)) {
                close(); viewModel.closeOtherTodayTabs(tab.id)
            }
        }
        MenuRow(Icons.Default.Close, stringResource(R.string.arc_close_tab), "arc_menu_close") {
            close(); viewModel.closeTabFromSidebar(tab.id)
        }
    }
}

/** Puts a tab next to the page on screen, or takes the split apart if it is there already. */
@Composable
private fun SplitRow(tabId: String, viewModel: BrowserViewModel, close: () -> Unit) {
    val activeId by viewModel.activeTabId.collectAsStateWithLifecycle()
    val split by viewModel.split.collectAsStateWithLifecycle()
    if (split?.contains(tabId) == true) {
        MenuRow(Icons.Outlined.Splitscreen, stringResource(R.string.arc_split_close), "arc_menu_split_close") { close(); viewModel.closeSplit() }
    } else if (tabId != activeId && !viewModel.activeTab.value.isNewTab && viewModel.splitCandidates().any { it.id == tabId }) {
        MenuRow(Icons.Outlined.Splitscreen, stringResource(R.string.arc_split_open), "arc_menu_split") { close(); viewModel.openSplit(tabId) }
    }
}

/** Mutes a tab that plays something, or unmutes one that is muted. */
@Composable
private fun MuteRow(tabId: String, viewModel: BrowserViewModel, close: () -> Unit) {
    val muted by GeckoMediaSessionController.mutedTabs.collectAsStateWithLifecycle()
    val media by GeckoMediaSessionController.tabMedia.collectAsStateWithLifecycle()
    val isMuted = tabId in muted
    if (!isMuted && media.none { it.tabId == tabId }) return
    MenuRow(
        if (isMuted) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff,
        stringResource(if (isMuted) R.string.arc_media_unmute_tab else R.string.arc_media_mute_tab),
        "arc_menu_mute"
    ) { close(); viewModel.setTabMuted(tabId, !isMuted) }
}

@Composable
private fun PinMenu(
    pin: ArcPin,
    tab: BrowserTab?,
    state: ArcState,
    viewModel: BrowserViewModel,
    onMenuChange: (SidebarMenu?) -> Unit
) {
    val close = { onMenuChange(null) }
    val isFavorite = pin.section == PinSection.FAVORITE
    val wandered = tab != null && tab.url != pin.url && isWebUrl(tab.url)
    MenuSheet(title = pin.label, subtitle = pin.url, onDismiss = close) {
        if (wandered) {
            MenuRow(Icons.AutoMirrored.Outlined.Undo, stringResource(R.string.arc_go_to_pinned_page), "arc_menu_return") {
                close(); viewModel.returnToPinnedPage(pin.id)
            }
            MenuRow(Icons.Default.Check, stringResource(R.string.arc_use_this_page), "arc_menu_repoint") {
                close(); viewModel.useCurrentPageForPin(pin.id)
            }
        }
        MenuRow(Icons.Outlined.DriveFileRenameOutline, stringResource(R.string.arc_rename), "arc_menu_rename") {
            onMenuChange(SidebarMenu.RenamePin(pin.id))
        }
        if (pin.customTitle.isNotBlank()) {
            MenuRow(Icons.Outlined.RestartAlt, stringResource(R.string.arc_reset_name)) {
                close(); viewModel.updateArc { it.renamePin(pin.id, "") }
            }
        }
        MenuRow(Icons.Outlined.Link, stringResource(R.string.copy_link)) {
            close(); viewModel.copyLink(pin.label, pin.url)
        }
        if (tab != null) MuteRow(tab.id, viewModel, close)
        if (isFavorite) {
            MenuRow(Icons.Default.PushPin, stringResource(R.string.arc_move_to_pinned), "arc_menu_to_pinned") {
                close(); viewModel.updateArc { it.placePin(pin.id, PinSection.PINNED, it.activeSpaceId, null) }
            }
        } else {
            MenuRow(Icons.Outlined.StarBorder, stringResource(R.string.arc_add_favorite), "arc_menu_favorite") {
                close(); viewModel.updateArc { it.placePin(pin.id, PinSection.FAVORITE, null, null) }
            }
            MenuRow(Icons.AutoMirrored.Outlined.DriveFileMove, stringResource(R.string.arc_move_to_folder), "arc_menu_to_folder") {
                onMenuChange(
                    if (state.folders.any { it.spaceId == pin.spaceId }) SidebarMenu.PinToFolder(pin.id)
                    else SidebarMenu.NewFolder(pinId = pin.id)
                )
            }
            if (state.spaces.size > 1) {
                MenuRow(Icons.AutoMirrored.Outlined.DriveFileMove, stringResource(R.string.arc_move_to_space)) {
                    onMenuChange(SidebarMenu.PickSpace(pinId = pin.id))
                }
            }
        }
        if (tab != null) SplitRow(tab.id, viewModel, close)
        val earlier = state.nudgePin(pin.id, -1)
        val later = state.nudgePin(pin.id, 1)
        if (earlier !== state) {
            MenuRow(
                if (isFavorite) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.ArrowUpward,
                stringResource(if (isFavorite) R.string.arc_move_left else R.string.arc_move_up), "arc_menu_earlier"
            ) { close(); viewModel.updateArc { it.nudgePin(pin.id, -1) } }
        }
        if (later !== state) {
            MenuRow(
                if (isFavorite) Icons.AutoMirrored.Filled.ArrowForward else Icons.Default.ArrowDownward,
                stringResource(if (isFavorite) R.string.arc_move_right else R.string.arc_move_down), "arc_menu_later"
            ) { close(); viewModel.updateArc { it.nudgePin(pin.id, 1) } }
        }
        if (tab != null) {
            MenuRow(
                Icons.Outlined.PushPin,
                stringResource(if (isFavorite) R.string.arc_remove_favorite else R.string.arc_unpin_tab), "arc_menu_unpin"
            ) { close(); viewModel.updateArc { it.unpin(pin.id) } }
            MenuRow(Icons.Default.Close, stringResource(R.string.arc_close_tab)) {
                close(); viewModel.closePinTab(pin.id)
            }
        }
        MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_delete_pin), "arc_menu_delete_pin", isDestructive = true) {
            close(); viewModel.deletePin(pin.id)
        }
    }
}

@Composable
private fun SpaceMenu(space: ArcSpace, state: ArcState, viewModel: BrowserViewModel, onMenuChange: (SidebarMenu?) -> Unit) {
    val close = { onMenuChange(null) }
    val index = state.orderedSpaces.indexOfFirst { it.id == space.id }
    MenuSheet(title = "${space.icon} ${space.title}", onDismiss = close) {
        if (space.id != state.activeSpaceId) {
            MenuRow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.arc_go_to_space)) {
                close(); viewModel.focusSpace(space.id)
            }
        }
        MenuRow(Icons.Outlined.Edit, stringResource(R.string.arc_edit_space), "arc_menu_edit_space") {
            onMenuChange(SidebarMenu.EditSpace(space.id))
        }
        MenuRow(Icons.Default.Add, stringResource(R.string.arc_new_space), "arc_menu_new_space") {
            onMenuChange(SidebarMenu.NewSpace)
        }
        if (space.id == state.activeSpaceId) {
            MenuRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.arc_new_folder), "arc_menu_new_folder") {
                onMenuChange(SidebarMenu.NewFolder())
            }
        }
        MenuRow(Icons.Outlined.FileDownload, stringResource(R.string.arc_export_space), "arc_menu_export_space") {
            onMenuChange(SidebarMenu.ExportSpace(space.id))
        }
        if (index > 0) {
            MenuRow(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.arc_move_left)) {
                close(); viewModel.moveSpace(space.id, -1)
            }
        }
        if (index < state.spaces.size - 1) {
            MenuRow(Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.arc_move_right)) {
                close(); viewModel.moveSpace(space.id, 1)
            }
        }
        if (state.spaces.size > 1) {
            MenuRow(Icons.Outlined.DeleteOutline, stringResource(R.string.arc_delete_space), "arc_menu_delete_space", isDestructive = true) {
                onMenuChange(SidebarMenu.DeleteSpace(space.id))
            }
        }
    }
}

@Composable
private fun FolderPicker(
    state: ArcState,
    spaceId: String,
    currentParent: String?,
    movingFolderId: String?,
    onDismiss: () -> Unit,
    onNewFolder: (() -> Unit)?,
    onPick: (String?) -> Unit
) {
    MenuSheet(title = stringResource(R.string.arc_move_to_folder), onDismiss = onDismiss) {
        if (currentParent != null) {
            MenuRow(Icons.Outlined.ClearAll, stringResource(R.string.arc_out_of_folders)) { onPick(null) }
        }
        state.pinnedRows(spaceId, includeCollapsed = true).forEach { row ->
            val folder = (row.entry as? PinnedEntry.Folder)?.folder ?: return@forEach
            val isOwnChild = movingFolderId != null && isInsideFolder(state.folders, folder.id, movingFolderId)
            if (folder.id == currentParent || isOwnChild) return@forEach
            MenuRow(Icons.Outlined.Folder, folder.title, "arc_pick_${folder.id}", indent = row.depth.coerceAtMost(6)) { onPick(folder.id) }
        }
        if (onNewFolder != null) {
            MenuRow(Icons.Outlined.CreateNewFolder, stringResource(R.string.arc_new_folder), onClick = onNewFolder)
        }
    }
}

// ---------- Building blocks ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuSheet(
    title: String,
    onDismiss: () -> Unit,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp)
                .testTag("arc_menu_sheet")
        ) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            content()
        }
    }
}

@Composable
internal fun MenuRow(
    icon: ImageVector,
    label: String,
    testTag: String = "",
    isDestructive: Boolean = false,
    indent: Int = 0,
    onClick: () -> Unit
) {
    val color = if (isDestructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                ShiiraFeedback.click()
                onClick()
            }
            .heightIn(min = 50.dp)
            .padding(start = (24 + indent * 16).dp, end = 24.dp)
            .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (isDestructive) color else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(18.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** An open tab to choose, with its icon. */
@Composable
private fun TabChoiceRow(tab: BrowserTab, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                ShiiraFeedback.click()
                onClick()
            }
            .heightIn(min = 50.dp)
            .padding(horizontal = 24.dp)
            .testTag("arc_split_with_${tab.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SiteAvatar(tab.title, tab.url, tab.favicon, size = 22.dp)
        Spacer(Modifier.width(18.dp))
        Text(tab.title.ifBlank { tab.url }, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun SpaceRow(space: ArcSpace, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) {
                ShiiraFeedback.selection()
                onClick()
            }
            .heightIn(min = 50.dp)
            .padding(horizontal = 24.dp)
            .testTag("arc_pick_space_${space.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(space.icon, fontSize = 20.sp, modifier = Modifier.width(24.dp))
        Spacer(Modifier.width(16.dp))
        Text(space.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
internal fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("arc_confirm")
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
internal fun NameDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(120) },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("arc_name_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.trim()) },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("arc_name_save")
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

/** Creates a Space, or edits [space]. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun SpaceEditor(
    space: ArcSpace?,
    spaceCount: Int,
    onDismiss: () -> Unit,
    onSave: (title: String, icon: String, color: Long) -> Unit
) {
    var title by rememberSaveable { mutableStateOf(space?.title.orEmpty()) }
    // A new Space starts with the next icon and colour, so two in a row do not look the same.
    var icon by rememberSaveable { mutableStateOf(space?.icon ?: SPACE_ICONS[spaceCount % SPACE_ICONS.size]) }
    var color by rememberSaveable { mutableStateOf(space?.color ?: SPACE_COLORS[spaceCount % SPACE_COLORS.size]) }
    val customIcon = icon.takeIf { it !in SPACE_ICONS }.orEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        val canSave = title.isNotBlank()
        val save = { onSave(title.trim(), icon, color) }
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().testTag("arc_space_editor")) {
            Column(
                // The buttons below stay in view while the keyboard is open.
                modifier = Modifier
                    .weight(1f, fill = false)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Color(color).copy(alpha = 0.32f)),
                        contentAlignment = Alignment.Center
                    ) { Text(icon, fontSize = 22.sp) }
                    Spacer(Modifier.width(14.dp))
                    Text(
                        stringResource(if (space == null) R.string.arc_new_space else R.string.arc_edit_space),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text(stringResource(R.string.arc_space_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) save() }),
                    modifier = Modifier.fillMaxWidth().testTag("arc_space_name_input")
                )
                Text(stringResource(R.string.arc_space_icon), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SPACE_ICONS.forEach { choice ->
                        val chosen = choice == icon
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (chosen) Color(color).copy(alpha = 0.32f) else Color.Transparent)
                                .clickable(role = Role.RadioButton) { icon = choice }
                                .semantics { selected = chosen },
                            contentAlignment = Alignment.Center
                        ) { Text(choice, fontSize = 20.sp) }
                    }
                }
                OutlinedTextField(
                    value = customIcon,
                    onValueChange = { typed -> lastGrapheme(typed)?.let { icon = it } },
                    label = { Text(stringResource(R.string.arc_space_custom_icon)) },
                    singleLine = true,
                    modifier = Modifier.width(160.dp).testTag("arc_space_icon_input")
                )
                Text(stringResource(R.string.arc_space_color), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SPACE_COLORS.forEachIndexed { index, choice ->
                        val chosen = choice == color
                        val description = stringResource(R.string.arc_space_color) + " ${index + 1}"
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .then(if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                                .padding(5.dp)
                                .clip(CircleShape)
                                .background(Color(choice))
                                .clickable(role = Role.RadioButton) { color = choice }
                                .semantics {
                                    contentDescription = description
                                    selected = chosen
                                }
                                .testTag("arc_space_color_$index")
                        )
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)
            ) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
                Spacer(Modifier.width(8.dp))
                Button(onClick = save, enabled = canSave, modifier = Modifier.testTag("arc_space_save")) {
                    Text(stringResource(if (space == null) R.string.arc_space_create else R.string.save))
                }
            }
        }
    }
}

/** The last whole character typed. An emoji can be several code points long. */
internal fun lastGrapheme(text: String): String? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    val iterator = java.text.BreakIterator.getCharacterInstance()
    iterator.setText(trimmed)
    val end = iterator.last()
    val start = iterator.previous()
    return if (start == java.text.BreakIterator.DONE) trimmed else trimmed.substring(start, end)
}
