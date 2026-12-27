package com.skonester.shiira.browser.arc.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.arc.MediaCommand
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcFolder
import com.skonester.shiira.browser.arc.ArcPin
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.ArcState
import com.skonester.shiira.browser.arc.OpenTab
import com.skonester.shiira.browser.arc.PinnedEntry
import com.skonester.shiira.browser.arc.TabMedia
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.arc.pinnedRows
import com.skonester.shiira.browser.arc.todayTabs
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.SiteAvatar
import kotlinx.coroutines.flow.drop

/** What the sidebar can ask for. The host connects these to the view model. */
class ArcSidebarActions(
    val onOpenCommandBar: () -> Unit = {},
    val onNewTab: () -> Unit = {},
    val onSelectTab: (String) -> Unit = {},
    val onCloseTab: (String) -> Unit = {},
    val onOpenPin: (String) -> Unit = {},
    val onClosePinTab: (String) -> Unit = {},
    val onToggleFolder: (String) -> Unit = {},
    val onFocusSpace: (String) -> Unit = {},
    val onClearToday: () -> Unit = {},
    val onOpenArchive: () -> Unit = {},
    val onOpenNotes: () -> Unit = {},
    val onMenu: (SidebarMenu) -> Unit = {},
    val onMediaCommand: (String, MediaCommand) -> Unit = { _, _ -> },
    val onMediaSeek: (String, Long) -> Unit = { _, _ -> },
    val onMediaDismiss: (TabMedia) -> Unit = {}
)

/** The tab that shares the screen with the active one. */
internal val LocalSplitPartner = compositionLocalOf<String?> { null }

/** Tabs the user muted. */
internal val LocalMutedTabs = compositionLocalOf<Set<String>> { emptySet() }

private val RowShape = RoundedCornerShape(12.dp)

/** The panel's background: the theme's surface, tinted from the top with the Space's colour. */
@Composable
internal fun sidebarBrush(spaceColor: Color): Brush {
    val base = MaterialTheme.colorScheme.surfaceContainerLow
    val tint by animateColorAsState(spaceColor, label = "space_tint")
    return Brush.verticalGradient(
        listOf(
            tint.copy(alpha = 0.26f).compositeOver(base),
            tint.copy(alpha = 0.10f).compositeOver(base),
            base
        )
    )
}

@Composable
fun ArcSidebar(
    state: ArcState,
    tabs: List<BrowserTab>,
    activeTabId: String,
    actions: ArcSidebarActions,
    modifier: Modifier = Modifier,
    /** Background tabs that play something, best one first. */
    players: List<TabMedia> = emptyList()
) {
    val normalTabs = remember(tabs) { tabs.filterNot { it.isIncognito } }
    val tabById = remember(normalTabs) { normalTabs.associateBy { it.id } }
    val open = remember(normalTabs) {
        normalTabs.map { OpenTab(it.id, it.url, it.title, it.openerTabId, it.isNewTab, it.lastAccessedAt) }
    }
    val space = state.activeSpace

    Column(modifier = modifier.testTag("arc_sidebar")) {
        SpaceHeader(space, onMenu = { actions.onMenu(SidebarMenu.Space(space.id)) })
        CommandPill(onClick = actions.onOpenCommandBar)
        FavoritesGrid(state.favorites, tabById, activeTabId, actions)
        SpacePager(
            state = state,
            open = open,
            tabById = tabById,
            activeTabId = activeTabId,
            actions = actions,
            modifier = Modifier.weight(1f).fillMaxWidth()
        )
        val isShort = LocalConfiguration.current.screenHeightDp < 480
        players.take(if (isShort) 1 else players.size).forEach { media ->
            key(media.tabId) {
                MiniPlayer(
                    media = media,
                    tab = tabById[media.tabId],
                    isMuted = media.tabId in LocalMutedTabs.current,
                    compact = isShort,
                    onOpen = { actions.onSelectTab(media.tabId) },
                    onCommand = { actions.onMediaCommand(media.tabId, it) },
                    onSeek = { actions.onMediaSeek(media.tabId, it) },
                    onDismiss = { actions.onMediaDismiss(media) }
                )
            }
        }
        SpaceSwitcher(state, actions)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpaceHeader(space: ArcSpace, onMenu: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, end = 4.dp, top = 6.dp)
            .clip(RowShape)
            .combinedClickable(onClick = onMenu, onLongClick = onMenu)
            .heightIn(min = 48.dp)
            .padding(start = 8.dp)
            .testTag("arc_space_header"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(space.icon, fontSize = 20.sp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = space.title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        SmallIconButton(Icons.Default.MoreHoriz, stringResource(R.string.arc_space_menu), onMenu, "arc_space_menu_button")
    }
}

@Composable
private fun CommandPill(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f))
            .clickable(role = Role.Button) {
                ShiiraFeedback.click()
                onClick()
            }
            .padding(horizontal = 14.dp)
            .testTag("arc_command_pill"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = stringResource(R.string.arc_command_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private const val FAVORITES_PER_ROW = 4

@Composable
private fun FavoritesGrid(
    favorites: List<ArcPin>,
    tabById: Map<String, BrowserTab>,
    activeTabId: String,
    actions: ArcSidebarActions
) {
    if (favorites.isEmpty()) return
    // Two rows fit without pushing the tabs off a small screen; more rows scroll.
    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 128.dp)
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("arc_favorites"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(favorites.chunked(FAVORITES_PER_ROW), key = { row -> row.first().id }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { pin ->
                    FavoriteTile(pin, tabById[pin.tabId], pin.tabId == activeTabId, actions, Modifier.weight(1f))
                }
                repeat(FAVORITES_PER_ROW - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FavoriteTile(
    pin: ArcPin,
    tab: BrowserTab?,
    isActive: Boolean,
    actions: ArcSidebarActions,
    modifier: Modifier
) {
    val label = pin.label
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 0.16f else 0.07f))
            .combinedClickable(
                role = Role.Button,
                onClick = {
                    ShiiraFeedback.click()
                    actions.onOpenPin(pin.id)
                },
                onLongClick = { actions.onMenu(SidebarMenu.Pin(pin.id)) }
            )
            .semantics {
                contentDescription = label
                selected = isActive
            }
            .testTag("arc_favorite_${pin.id}"),
        contentAlignment = Alignment.Center
    ) {
        SiteAvatar(
            title = label,
            url = pin.url,
            favicon = tab?.favicon,
            size = 24.dp,
            modifier = Modifier.alpha(if (tab == null) 0.7f else 1f)
        )
    }
}

@Composable
private fun SpacePager(
    state: ArcState,
    open: List<OpenTab>,
    tabById: Map<String, BrowserTab>,
    activeTabId: String,
    actions: ArcSidebarActions,
    modifier: Modifier
) {
    val spaces = state.orderedSpaces
    val activeIndex = spaces.indexOfFirst { it.id == state.activeSpaceId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = activeIndex) { spaces.size }
    val currentSpaces by rememberUpdatedState(spaces)
    val currentActiveId by rememberUpdatedState(state.activeSpaceId)
    val currentActions by rememberUpdatedState(actions)

    LaunchedEffect(activeIndex, spaces.size) {
        if (pager.currentPage != activeIndex) pager.animateScrollToPage(activeIndex)
    }
    // A swipe that settles on another Space opens it. The first value is only the starting page.
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            val landed = currentSpaces.getOrNull(page) ?: return@collect
            if (landed.id != currentActiveId) {
                ShiiraFeedback.selection()
                currentActions.onFocusSpace(landed.id)
            }
        }
    }

    HorizontalPager(
        state = pager,
        key = { page -> spaces.getOrNull(page)?.id ?: page },
        userScrollEnabled = spaces.size > 1,
        modifier = modifier
    ) { page ->
        val space = spaces.getOrNull(page) ?: return@HorizontalPager
        SpaceTabs(state, space, open, tabById, activeTabId, actions)
    }
}

@Composable
private fun SpaceTabs(
    state: ArcState,
    space: ArcSpace,
    open: List<OpenTab>,
    tabById: Map<String, BrowserTab>,
    activeTabId: String,
    actions: ArcSidebarActions
) {
    val pinned = remember(state.pins, state.folders, space.id) { state.pinnedRows(space.id) }
    val today = remember(state.pins, state.tabSpaces, state.activeSpaceId, open, space.id) {
        // Newest first, as on the desktop.
        state.todayTabs(open, space.id).asReversed()
    }
    val folderSizes = remember(state.pins, state.folders) {
        (state.pins.map { it.parentId } + state.folders.map { it.parentId }).groupingBy { it }.eachCount()
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier.fillMaxSize().testTag("arc_space_list_${space.id}"),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        items(pinned, key = { "pinned_" + it.entry.id }) { row ->
            val indent = (row.depth.coerceAtMost(6) * 16).dp
            when (val entry = row.entry) {
                is PinnedEntry.Pin -> PinRow(entry.pin, tabById[entry.pin.tabId], activeTabId, indent, actions, Modifier.animateItem())
                is PinnedEntry.Folder ->
                    FolderRow(entry.folder, folderSizes[entry.folder.id] ?: 0, indent, actions, Modifier.animateItem())
            }
        }
        if (pinned.isEmpty() && state.favorites.isEmpty()) {
            item(key = "pin_hint") {
                Text(
                    text = stringResource(R.string.arc_pin_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                )
            }
        }
        item(key = "today_header") {
            TodayHeader(canClear = today.any { !it.isNewTab && isWebUrl(it.url) }, onClear = actions.onClearToday)
        }
        item(key = "new_tab") { NewTabRow(actions.onNewTab) }
        itemsIndexed(today, key = { _, tab -> "tab_" + tab.id }) { _, tab ->
            TodayRow(tab, tabById[tab.id], tab.id == activeTabId, actions, Modifier.animateItem())
        }
    }
}

@Composable
private fun TodayHeader(canClear: Boolean, onClear: () -> Unit) {
    val clearDescription = stringResource(R.string.arc_clear_description)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(start = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(R.string.arc_today),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Box(
            Modifier.weight(1f).height(1.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
        )
        if (canClear) {
            Text(
                text = stringResource(R.string.arc_clear),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clip(RowShape)
                    .clickable(role = Role.Button) {
                        ShiiraFeedback.click()
                        onClear()
                    }
                    .semantics { contentDescription = clearDescription }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("arc_clear_today")
            )
        }
    }
}

@Composable
private fun NewTabRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RowShape)
            .clickable(role = Role.Button) {
                ShiiraFeedback.click()
                onClick()
            }
            .padding(horizontal = 10.dp)
            .testTag("arc_new_tab"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Default.Add,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.arc_new_tab),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TodayRow(
    tab: OpenTab,
    browserTab: BrowserTab?,
    isActive: Boolean,
    actions: ArcSidebarActions,
    modifier: Modifier
) {
    SidebarRow(
        label = tab.title.ifBlank { tab.url },
        isActive = isActive,
        isBeside = tab.id == LocalSplitPartner.current,
        isMuted = tab.id in LocalMutedTabs.current,
        testTag = "arc_tab_${tab.id}",
        onClick = { actions.onSelectTab(tab.id) },
        onLongClick = { actions.onMenu(SidebarMenu.Tab(tab.id)) },
        leading = { SiteAvatar(tab.title, tab.url, browserTab?.favicon, size = 22.dp) },
        trailing = {
            SmallIconButton(
                Icons.Default.Close,
                stringResource(R.string.cd_close_tab),
                onClick = { actions.onCloseTab(tab.id) },
                testTag = "arc_close_${tab.id}"
            )
        },
        modifier = modifier
    )
}

@Composable
private fun PinRow(
    pin: ArcPin,
    tab: BrowserTab?,
    activeTabId: String,
    indent: androidx.compose.ui.unit.Dp,
    actions: ArcSidebarActions,
    modifier: Modifier
) {
    SidebarRow(
        label = pin.label,
        isActive = tab != null && tab.id == activeTabId,
        isBeside = tab != null && tab.id == LocalSplitPartner.current,
        isMuted = tab != null && tab.id in LocalMutedTabs.current,
        testTag = "arc_pin_${pin.id}",
        onClick = { actions.onOpenPin(pin.id) },
        onLongClick = { actions.onMenu(SidebarMenu.Pin(pin.id)) },
        leading = {
            SiteAvatar(pin.label, pin.url, tab?.favicon, size = 22.dp, modifier = Modifier.alpha(if (tab == null) 0.65f else 1f))
        },
        trailing = {
            // Closing a pin's tab keeps the pin, like the desktop's "Unload Tab".
            if (tab != null) {
                SmallIconButton(
                    Icons.Default.Close,
                    stringResource(R.string.cd_close_tab),
                    onClick = { actions.onClosePinTab(pin.id) },
                    testTag = "arc_close_pin_${pin.id}"
                )
            }
        },
        indent = indent,
        modifier = modifier
    )
}

@Composable
private fun FolderRow(
    folder: ArcFolder,
    count: Int,
    indent: androidx.compose.ui.unit.Dp,
    actions: ArcSidebarActions,
    modifier: Modifier
) {
    SidebarRow(
        label = folder.title,
        isActive = false,
        testTag = "arc_folder_${folder.id}",
        onClick = { actions.onToggleFolder(folder.id) },
        onLongClick = { actions.onMenu(SidebarMenu.Folder(folder.id)) },
        leading = {
            Icon(
                if (folder.collapsed) Icons.Outlined.Folder else Icons.Outlined.FolderOpen,
                contentDescription = stringResource(if (folder.collapsed) R.string.arc_expand else R.string.arc_collapse),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        },
        trailing = {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        },
        indent = indent,
        modifier = modifier
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SidebarRow(
    label: String,
    isActive: Boolean,
    testTag: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    indent: androidx.compose.ui.unit.Dp = 0.dp,
    isBeside: Boolean = false,
    isMuted: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = indent)
            .height(46.dp)
            .clip(RowShape)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 0.12f else if (isBeside) 0.06f else 0f))
            .combinedClickable(
                role = Role.Button,
                onClick = {
                    ShiiraFeedback.click()
                    onClick()
                },
                onLongClick = onLongClick
            )
            .semantics { selected = isActive }
            .padding(start = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (isMuted) {
            Icon(
                Icons.AutoMirrored.Outlined.VolumeOff,
                contentDescription = stringResource(R.string.arc_media_muted),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp).size(16.dp)
            )
        }
        if (isBeside) {
            Icon(
                Icons.Outlined.Splitscreen,
                contentDescription = stringResource(R.string.arc_split_beside),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp).size(16.dp)
            )
        }
        trailing()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpaceSwitcher(state: ArcState, actions: ArcSidebarActions) {
    val listState = rememberLazyListState()
    val spaces = state.orderedSpaces
    val activeIndex = spaces.indexOfFirst { it.id == state.activeSpaceId }
    LaunchedEffect(activeIndex) {
        val visible = listState.layoutInfo.visibleItemsInfo.map { it.index }
        if (activeIndex >= 0 && activeIndex !in visible) listState.animateScrollToItem(activeIndex)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmallIconButton(Icons.Outlined.Inventory2, stringResource(R.string.arc_view_archive), actions.onOpenArchive, "arc_open_archive")
        SmallIconButton(Icons.Outlined.EditNote, stringResource(R.string.arc_notes_title), actions.onOpenNotes, "arc_open_notes")
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            LazyRow(
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.testTag("arc_space_switcher")
            ) {
                items(spaces, key = { it.id }) { space ->
                    val active = space.id == state.activeSpaceId
                    val color = Color(space.color)
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (active) color.copy(alpha = 0.30f) else Color.Transparent)
                            .then(if (active) Modifier.border(1.5.dp, color.copy(alpha = 0.75f), CircleShape) else Modifier)
                            .combinedClickable(
                                role = Role.Tab,
                                onClick = {
                                    ShiiraFeedback.selection()
                                    actions.onFocusSpace(space.id)
                                },
                                onLongClick = { actions.onMenu(SidebarMenu.Space(space.id)) }
                            )
                            .semantics {
                                contentDescription = space.title
                                selected = active
                            }
                            .testTag("arc_space_${space.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(space.icon, fontSize = 18.sp, modifier = Modifier.alpha(if (active) 1f else 0.7f))
                    }
                }
            }
        }
        SmallIconButton(Icons.Default.Add, stringResource(R.string.arc_new), { actions.onMenu(SidebarMenu.New) }, "arc_new")
    }
}

/** A 44dp touch target with a small icon. */
@Composable
internal fun SmallIconButton(icon: ImageVector, description: String, onClick: () -> Unit, testTag: String) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
