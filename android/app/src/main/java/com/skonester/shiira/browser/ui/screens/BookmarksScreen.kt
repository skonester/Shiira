package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressivePillSearchBar
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal fun resolveBookmarkDropTarget(
    draggedBookmarkId: Long,
    draggedCurrentFolder: String,
    pointerInRoot: Offset,
    rootDropBounds: Rect?,
    folderBounds: Map<String, Rect>,
    bookmarkBounds: Map<Long, Rect>
): BookmarkDropTarget? {
    if (draggedCurrentFolder != "Mobile bookmarks" &&
        rootDropBounds != null &&
        rootDropBounds.contains(pointerInRoot)
    ) {
        return BookmarkDropTarget.MoveToRoot
    }
    for ((folderKey, rect) in folderBounds) {
        if (folderKey != "All" &&
            folderKey != "Reading list" &&
            folderKey != draggedCurrentFolder &&
            rect.contains(pointerInRoot)
        ) {
            return BookmarkDropTarget.ExistingFolder(folderKey)
        }
    }
    for ((bookmarkId, rect) in bookmarkBounds) {
        if (bookmarkId != draggedBookmarkId && rect.contains(pointerInRoot)) {
            return BookmarkDropTarget.OntoBookmark(bookmarkId)
        }
    }
    return null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntity>,
    accountState: ShiiraAccountState,
    onClose: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenInNewTab: (String, Boolean) -> Unit,
    onAddBookmark: () -> Unit,
    onEditBookmark: (BookmarkEntity) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onCopyUrl: (String) -> Unit,
    onOpenSyncSettings: () -> Unit,
    onOpenReadingList: () -> Unit = {},
    onMoveBookmarkToFolder: (bookmarkId: Long, targetFolder: String) -> Unit = { _, _ -> },
    onCreateFolderFromBookmarks: (firstId: Long, secondId: Long, folderName: String) -> Unit = { _, _, _ -> },
    onRenameFolder: (oldFolder: String, newFolder: String) -> Unit = { _, _ -> },
    onImport: (() -> Unit)? = null
) {
    BackHandler { onClose() }

    val canvasBg = expressiveCanvasColor()
    val density = LocalDensity.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("All") }

    // Drag-and-drop state
    val listState = rememberLazyListState()
    var draggedBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var containerOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var lazyColumnBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var rootDropBounds by remember { mutableStateOf<Rect?>(null) }
    val folderBounds = remember { mutableStateMapOf<String, Rect>() }
    val bookmarkBounds = remember { mutableStateMapOf<Long, Rect>() }
    var pendingFolderRename by remember { mutableStateOf<String?>(null) }

    val defaultFolderBaseName = stringResource(R.string.bookmark_new_folder_default)

    val customFolders = remember(bookmarks) {
        val defaultSet = setOf("Mobile bookmarks", "Favorites", "Reading list")
        bookmarks.map { it.folder.ifBlank { "Mobile bookmarks" } }
            .distinct()
            .filter { it !in defaultSet }
    }

    val filterChips = remember(bookmarks.size, customFolders) {
        buildList {
            add("All" to null as Int?)
            add("Mobile bookmarks" to R.string.bookmark_folder_mobile_bookmarks)
            add("Favorites" to R.string.bookmark_folder_favorites)
            customFolders.forEach { folder -> add(folder to null) }
            add("Reading list" to R.string.bookmark_folder_reading_list)
        }
    }

    val filtered = remember(bookmarks, searchQuery, selectedFolder) {
        bookmarks.filter { bm ->
            val effectiveFolder = bm.folder.ifBlank { "Mobile bookmarks" }
            val matchesFolder = selectedFolder == "All" || effectiveFolder == selectedFolder
            val matchesQuery = searchQuery.isBlank() ||
                bm.title.contains(searchQuery, ignoreCase = true) ||
                bm.url.contains(searchQuery, ignoreCase = true) ||
                effectiveFolder.contains(searchQuery, ignoreCase = true)
            matchesFolder && matchesQuery
        }
    }

    // Keep bounds maps clean as filtered list changes
    LaunchedEffect(filtered) {
        val activeIds = filtered.map { it.id }.toSet()
        bookmarkBounds.keys.toList().forEach { id ->
            if (id !in activeIds) bookmarkBounds.remove(id)
        }
    }

    val activeDropTarget by remember {
        derivedStateOf {
            val active = draggedBookmark ?: return@derivedStateOf null
            resolveBookmarkDropTarget(
                draggedBookmarkId = active.id,
                draggedCurrentFolder = active.folder.ifBlank { "Mobile bookmarks" },
                pointerInRoot = dragPointerInRoot,
                rootDropBounds = rootDropBounds,
                folderBounds = folderBounds,
                bookmarkBounds = bookmarkBounds
            )
        }
    }

    // Auto-scroll LazyColumn when dragged item hovers near top or bottom edge
    LaunchedEffect(draggedBookmark?.id, dragPointerInRoot) {
        val active = draggedBookmark ?: return@LaunchedEffect
        val bounds = lazyColumnBoundsInRoot ?: return@LaunchedEffect
        val edgeZonePx = with(density) { 72.dp.toPx() }
        val stepPx = with(density) { 14.dp.toPx() }
        while (draggedBookmark?.id == active.id) {
            val y = dragPointerInRoot.y
            when {
                y in (bounds.top - edgeZonePx)..(bounds.top + edgeZonePx) -> {
                    listState.scrollBy(-stepPx)
                }
                y in (bounds.bottom - edgeZonePx)..(bounds.bottom + edgeZonePx) -> {
                    listState.scrollBy(stepPx)
                }
            }
            delay(16L)
        }
    }

    val bentoFolders = remember(bookmarks, customFolders) {
        val allFolderNames = buildList {
            add("Mobile bookmarks")
            add("Favorites")
            addAll(customFolders)
            add("Reading list")
        }.take(6)

        allFolderNames.mapIndexed { idx, folderName ->
            val itemsInFolder = bookmarks.filter {
                (it.folder.ifBlank { "Mobile bookmarks" }) == folderName
            }
            val domainsPreview = itemsInFolder
                .map { UrlUtils.extractShortDomain(it.url) }
                .distinct()
                .take(2)
                .joinToString(", ")
                .ifBlank {
                    if (folderName == "Reading list") "Offline articles" else "Tap to browse"
                }
            val pair = when (idx % 4) {
                0 -> ShiiraPastelPalette.Purple
                1 -> ShiiraPastelPalette.Mint
                2 -> ShiiraPastelPalette.Blue
                else -> ShiiraPastelPalette.Peach
            }
            val icon = when (folderName) {
                "Favorites" -> Icons.Outlined.StarOutline
                "Reading list" -> Icons.Outlined.MenuBook
                else -> Icons.Outlined.Folder
            }
            FolderBentoSpec(
                folderKey = folderName,
                count = itemsInFolder.size,
                subtitle = domainsPreview,
                pastel = pair,
                icon = icon
            )
        }
    }

    val completeDragDrop: () -> Unit = {
        val dragged = draggedBookmark
        val target = activeDropTarget
        draggedBookmark = null
        if (dragged != null && target != null) {
            when (target) {
                is BookmarkDropTarget.OntoBookmark -> {
                    val existingFolders = bookmarks
                        .map { it.folder.ifBlank { "Mobile bookmarks" } }
                        .toSet()
                    var folderCandidate = defaultFolderBaseName
                    var suffix = 2
                    while (folderCandidate in existingFolders) {
                        folderCandidate = "$defaultFolderBaseName $suffix"
                        suffix++
                    }
                    onCreateFolderFromBookmarks(dragged.id, target.targetBookmarkId, folderCandidate)
                    selectedFolder = folderCandidate
                    pendingFolderRename = folderCandidate
                }
                is BookmarkDropTarget.ExistingFolder -> {
                    onMoveBookmarkToFolder(dragged.id, target.folderName)
                }
                BookmarkDropTarget.MoveToRoot -> {
                    onMoveBookmarkToFolder(dragged.id, "Mobile bookmarks")
                }
            }
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.bookmarks),
                onBack = onClose,
                actions = {
                    if (onImport != null) {
                        com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                            icon = Icons.Outlined.FileOpen,
                            contentDescription = stringResource(R.string.arc_import_title),
                            onClick = onImport,
                            pastel = ShiiraPastelPalette.Mint
                        )
                    }
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.CreateNewFolder,
                        contentDescription = stringResource(R.string.bookmark_add_title),
                        onClick = onAddBookmark,
                        pastel = ShiiraPastelPalette.Purple
                    )
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddBookmark,
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.bookmark_add_title))
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        val rect = coords.boundsInRoot()
                        containerOriginInRoot = rect.topLeft
                        lazyColumnBoundsInRoot = rect
                    }
                }
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                // Search Pill
                item(key = "search_pill") {
                    ExpressivePillSearchBar(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = stringResource(R.string.bookmarks_search_placeholder),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }

                // Shiira Account Bookmarks Sync Pill Card
                item(key = "sync_banner") {
                    val syncActive = accountState.effectiveBookmarksSync
                    val mintPair = ShiiraPastelPalette.Mint
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (syncActive) mintPair.containerColor() else ShiiraTokens.surfaceContainer(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenSyncSettings)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (syncActive) Icons.Outlined.CloudDone else Icons.Outlined.CloudOff,
                                contentDescription = null,
                                tint = if (syncActive) mintPair.contentColor() else ShiiraTokens.onSurfaceVariant(),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = when {
                                    !accountState.isSignedIn -> stringResource(R.string.bookmarks_sign_in_to_sync)
                                    syncActive -> stringResource(R.string.bookmarks_synced_with_fmt, accountState.email)
                                    else -> stringResource(R.string.bookmarks_sync_off_tap_manage)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (syncActive) mintPair.contentColor() else ShiiraTokens.onSurfaceVariant(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Folder Filter Chips (also act as drop targets for dragging a bookmark into a folder)
                item(key = "filter_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filterChips, key = { it.first }) { (folderKey, labelRes) ->
                            val isSelected = selectedFolder == folderKey
                            val isDropHighlighted =
                                (activeDropTarget as? BookmarkDropTarget.ExistingFolder)?.folderName == folderKey
                            val chipLabel = when {
                                folderKey == "All" -> "${stringResource(R.string.filter_all)} ${bookmarks.size}"
                                labelRes != null -> stringResource(labelRes)
                                else -> folderKey
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = when {
                                    isDropHighlighted -> MaterialTheme.colorScheme.primaryContainer
                                    isSelected -> MaterialTheme.colorScheme.primary
                                    else -> ShiiraTokens.surfaceContainer()
                                },
                                modifier = Modifier
                                    .onGloballyPositioned { coords ->
                                        if (coords.isAttached && folderKey != "All" && folderKey != "Reading list") {
                                            folderBounds[folderKey] = coords.boundsInRoot()
                                        }
                                    }
                                    .clip(RoundedCornerShape(50))
                                    .then(
                                        if (isDropHighlighted) {
                                            Modifier.border(
                                                2.dp,
                                                MaterialTheme.colorScheme.primary,
                                                RoundedCornerShape(50)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable {
                                        if (folderKey == "Reading list") {
                                            onOpenReadingList()
                                        } else {
                                            selectedFolder = folderKey
                                        }
                                    }
                            ) {
                                Text(
                                    text = chipLabel,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = when {
                                        isDropHighlighted -> MaterialTheme.colorScheme.onPrimaryContainer
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        else -> ShiiraTokens.onSurfaceVariant()
                                    },
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Folders 2-Column Pastel Bento Grid (when not actively searching)
                if (searchQuery.isBlank() && bentoFolders.isNotEmpty()) {
                    item(key = "folders_section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Text(
                                text = "Folders",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
                            )
                            val rows = bentoFolders.chunked(2)
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                rows.forEach { rowSpecs ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        rowSpecs.forEach { spec ->
                                            val isFolderDropTarget =
                                                (activeDropTarget as? BookmarkDropTarget.ExistingFolder)?.folderName == spec.folderKey
                                            FolderPastelBentoCard(
                                                spec = spec,
                                                isSelected = selectedFolder == spec.folderKey,
                                                isDropTargetHighlighted = isFolderDropTarget,
                                                onBoundsChanged = { rect ->
                                                    if (spec.folderKey != "Reading list") {
                                                        folderBounds[spec.folderKey] = rect
                                                    }
                                                },
                                                onClick = {
                                                    if (spec.folderKey == "Reading list") {
                                                        onOpenReadingList()
                                                    } else {
                                                        selectedFolder = if (selectedFolder == spec.folderKey) {
                                                            "All"
                                                        } else {
                                                            spec.folderKey
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        if (rowSpecs.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Saved pages section header / breadcrumb drop target (moves bookmark up to Mobile bookmarks)
                item(key = "saved_pages_header") {
                    val isRootDropHighlighted = activeDropTarget is BookmarkDropTarget.MoveToRoot
                    val showMoveToRootBanner =
                        draggedBookmark != null &&
                            draggedBookmark?.folder?.ifBlank { "Mobile bookmarks" } != "Mobile bookmarks"
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    rootDropBounds = coords.boundsInRoot()
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .then(
                                    if (showMoveToRootBanner) {
                                        Modifier
                                            .background(
                                                if (isRootDropHighlighted) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    ShiiraTokens.surfaceContainer()
                                                }
                                            )
                                            .border(
                                                width = if (isRootDropHighlighted) 2.dp else 1.dp,
                                                color = if (isRootDropHighlighted) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                },
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                    } else {
                                        Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    }
                                )
                                .testTag("bookmark_header_root_drop_zone"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (showMoveToRootBanner) {
                                    Icon(
                                        imageVector = Icons.Outlined.DriveFileMove,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = when {
                                        showMoveToRootBanner -> stringResource(R.string.bookmark_drop_move_to_root)
                                        selectedFolder == "All" -> "Saved pages"
                                        else -> "$selectedFolder (${filtered.size})"
                                    },
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (!showMoveToRootBanner && selectedFolder in customFolders) {
                                Text(
                                    text = stringResource(R.string.edit),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { pendingFolderRename = selectedFolder }
                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item(key = "empty_state") {
                        BookmarksEmptyStateCard(isSearching = searchQuery.isNotBlank())
                    }
                } else {
                    itemsIndexed(filtered, key = { _, bm -> bm.id }) { idx, bm ->
                        val isTargetBookmark =
                            (activeDropTarget as? BookmarkDropTarget.OntoBookmark)?.targetBookmarkId == bm.id
                        BookmarkItemCardRow(
                            index = idx,
                            totalCount = filtered.size,
                            bookmark = bm,
                            isBeingDragged = draggedBookmark?.id == bm.id,
                            isDropTargetHighlighted = isTargetBookmark,
                            onBoundsChanged = { rect -> bookmarkBounds[bm.id] = rect },
                            onDragStart = { startRootPos ->
                                ShiiraFeedback.selection()
                                draggedBookmark = bm
                                dragPointerInRoot = startRootPos
                            },
                            onDragBy = { delta ->
                                dragPointerInRoot += delta
                            },
                            onDragEnd = completeDragDrop,
                            onDragCancel = {
                                draggedBookmark = null
                            },
                            onOpenUrl = onOpenUrl,
                            onOpenInNewTab = onOpenInNewTab,
                            onEditBookmark = onEditBookmark,
                            onCopyUrl = onCopyUrl,
                            onDeleteBookmark = onDeleteBookmark,
                            onMoveToRootFolder = {
                                onMoveBookmarkToFolder(bm.id, "Mobile bookmarks")
                            }
                        )
                    }
                }
            }

            // Floating lifted card preview while dragging a bookmark
            val activeDragged = draggedBookmark
            if (activeDragged != null) {
                val localOffset = dragPointerInRoot - containerOriginInRoot
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shadowElevation = 10.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (localOffset.x - 120.dp.toPx()).roundToInt().coerceAtLeast(12),
                                y = (localOffset.y - 32.dp.toPx()).roundToInt().coerceAtLeast(8)
                            )
                        }
                        .width(260.dp)
                        .graphicsLayer {
                            scaleX = 1.04f
                            scaleY = 1.04f
                        }
                        .border(
                            1.5.dp,
                            MaterialTheme.colorScheme.primary,
                            RoundedCornerShape(18.dp)
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SiteAvatar(
                            title = activeDragged.title,
                            url = activeDragged.url,
                            size = 28.dp
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeDragged.title.ifBlank { activeDragged.url },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when (val drop = activeDropTarget) {
                                    is BookmarkDropTarget.OntoBookmark ->
                                        stringResource(R.string.bookmark_new_folder_default)
                                    is BookmarkDropTarget.ExistingFolder ->
                                        drop.folderName
                                    BookmarkDropTarget.MoveToRoot ->
                                        stringResource(R.string.bookmark_folder_mobile_bookmarks)
                                    null ->
                                        UrlUtils.extractShortDomain(activeDragged.url)
                                },
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    pendingFolderRename?.let { folderToRename ->
        RenameBookmarkFolderDialog(
            initialFolderName = folderToRename,
            onDismiss = { pendingFolderRename = null },
            onConfirm = { newName ->
                val cleanNew = newName.trim()
                if (cleanNew.isNotBlank() && cleanNew != folderToRename) {
                    onRenameFolder(folderToRename, cleanNew)
                    if (selectedFolder == folderToRename) {
                        selectedFolder = cleanNew
                    }
                }
                pendingFolderRename = null
            }
        )
    }
}
