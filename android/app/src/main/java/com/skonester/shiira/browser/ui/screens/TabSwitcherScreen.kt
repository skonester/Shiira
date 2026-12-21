package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.IncognitoOnSurface
import com.skonester.shiira.browser.ui.theme.IncognitoOnSurfaceVariant
import com.skonester.shiira.browser.ui.theme.IncognitoPrimary
import com.skonester.shiira.browser.ui.theme.IncognitoSurfaceContainer
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal val DEFAULT_GROUP_COLORS = listOf(
    0xFF8AB4F8L,
    0xFFF28B82L,
    0xFFFDD663L,
    0xFF81C995L,
    0xFFC58AF9L,
    0xFF78D9ECL
)

internal sealed interface TabDropTarget {
    data class CreateGroupWithTab(val targetTabId: String) : TabDropTarget
    data class AddToExistingGroup(val groupName: String, val groupColor: Long?) : TabDropTarget
    data object RemoveFromGroup : TabDropTarget
}

private sealed interface TabGridEntry {
    val key: String

    data class GroupFolder(
        val groupName: String,
        val groupColorHex: Long,
        val tabs: List<BrowserTab>
    ) : TabGridEntry {
        override val key: String = "group_folder_$groupName"
    }

    data class SingleTab(
        val tab: BrowserTab
    ) : TabGridEntry {
        override val key: String = "tab_${tab.id}"
    }
}

internal fun resolveTabDropTarget(
    draggedTab: BrowserTab,
    pointerInRoot: Offset,
    ungroupDropBounds: Rect?,
    groupHeaderBounds: Map<String, Rect>,
    tabBounds: Map<String, Rect>,
    tabsById: Map<String, BrowserTab>
): TabDropTarget? {
    val draggedGroup = draggedTab.groupName?.takeIf { it.isNotBlank() }

    if (draggedGroup != null && ungroupDropBounds != null && ungroupDropBounds.contains(pointerInRoot)) {
        return TabDropTarget.RemoveFromGroup
    }

    for ((groupName, rect) in groupHeaderBounds) {
        if (groupName != draggedGroup && rect.contains(pointerInRoot)) {
            val color = tabsById.values.firstOrNull { it.groupName == groupName }?.groupColor
            return TabDropTarget.AddToExistingGroup(groupName = groupName, groupColor = color)
        }
    }

    for ((targetTabId, rect) in tabBounds) {
        if (targetTabId != draggedTab.id && rect.contains(pointerInRoot)) {
            val targetTab = tabsById[targetTabId] ?: continue
            val targetGroup = targetTab.groupName?.takeIf { it.isNotBlank() }
            return if (targetGroup != null) {
                if (targetGroup == draggedGroup) {
                    null
                } else {
                    TabDropTarget.AddToExistingGroup(
                        groupName = targetGroup,
                        groupColor = targetTab.groupColor
                    )
                }
            } else {
                TabDropTarget.CreateGroupWithTab(targetTabId)
            }
        }
    }

    return null
}

@Composable
fun TabSwitcherScreen(
    tabs: List<BrowserTab>,
    activeTabId: String,
    initialShowIncognito: Boolean,
    onDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCreateNewTab: (isIncognito: Boolean) -> Unit,
    onCreateNewTabInGroup: (groupName: String, groupColor: Long, isIncognito: Boolean) -> Unit = { _, _, incog ->
        onCreateNewTab(incog)
    },
    onCloseAllTabs: (incognitoOnly: Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    groupColors: List<Long> = DEFAULT_GROUP_COLORS,
    onCreateGroupWithTabs: (tabIds: List<String>, groupName: String, groupColor: Long) -> Unit = { _, _, _ -> },
    onAssignTabToGroup: (tabId: String, groupName: String, groupColor: Long?) -> Unit = { _, _, _ -> },
    onRemoveTabFromGroup: (tabId: String) -> Unit = {},
    onRenameGroup: (oldName: String, newName: String, isIncognito: Boolean) -> Unit = { _, _, _ -> },
    onRecolorGroup: (groupName: String, newColor: Long, isIncognito: Boolean) -> Unit = { _, _, _ -> },
    onUngroupAll: (groupName: String, isIncognito: Boolean) -> Unit = { _, _ -> },
    onCloseGroup: (groupName: String, isIncognito: Boolean) -> Unit = { _, _ -> }
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val density = LocalDensity.current
    var showingIncognito by remember(initialShowIncognito) { mutableStateOf(initialShowIncognito) }
    var menuExpanded by remember { mutableStateOf(false) }

    val normalTabs = remember(tabs) { tabs.filter { !it.isIncognito } }
    val incognitoTabs = remember(tabs) { tabs.filter { it.isIncognito } }
    val displayedTabs = if (showingIncognito) incognitoTabs else normalTabs
    val displayedTabsById = remember(displayedTabs) { displayedTabs.associateBy { it.id } }

    val groupedMap = remember(displayedTabs) {
        displayedTabs
            .filter { !it.groupName.isNullOrBlank() }
            .groupBy { it.groupName.orEmpty() }
    }
    val existingGroupNames = remember(groupedMap) { groupedMap.keys.toList() }

    // Unified Chrome 2-column grid entries: GroupFolder cards + SingleTab cards in natural order
    val gridEntries = remember(displayedTabs, groupedMap) {
        val seenGroups = HashSet<String>()
        val result = ArrayList<TabGridEntry>(displayedTabs.size)
        for (tab in displayedTabs) {
            val gName = tab.groupName?.takeIf { it.isNotBlank() }
            if (gName != null) {
                if (seenGroups.add(gName)) {
                    val gTabs = groupedMap[gName].orEmpty()
                    if (gTabs.isNotEmpty()) {
                        result.add(
                            TabGridEntry.GroupFolder(
                                groupName = gName,
                                groupColorHex = gTabs.first().groupColor ?: DEFAULT_GROUP_COLORS.first(),
                                tabs = gTabs
                            )
                        )
                    }
                }
            } else {
                result.add(TabGridEntry.SingleTab(tab))
            }
        }
        result
    }

    // Currently open Chrome Tab Group Folder modal (null = showing main grid)
    var expandedGroupName by rememberSaveable { mutableStateOf<String?>(null) }

    // Close expanded group modal automatically if its tabs were all closed/ungrouped
    LaunchedEffect(groupedMap, expandedGroupName) {
        val openName = expandedGroupName
        if (openName != null && groupedMap[openName].isNullOrEmpty()) {
            expandedGroupName = null
        }
    }

    BackHandler {
        if (expandedGroupName != null) {
            expandedGroupName = null
        } else {
            onDismiss()
        }
    }

    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var renamingGroup by remember { mutableStateOf<String?>(null) }
    var recoloringGroup by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var closingGroupConfirm by remember { mutableStateOf<String?>(null) }
    var movingTabToGroup by remember { mutableStateOf<BrowserTab?>(null) }

    // Tap-and-hold drag-to-group state on the main 2-column grid
    val gridState = rememberLazyGridState()
    var draggedTab by remember { mutableStateOf<BrowserTab?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragTotalDistance by remember { mutableFloatStateOf(0f) }
    var containerOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var gridBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    val tabBounds = remember { mutableStateMapOf<String, Rect>() }
    val groupFolderBounds = remember { mutableStateMapOf<String, Rect>() }

    LaunchedEffect(gridEntries) {
        val visibleTabIds = gridEntries
            .filterIsInstance<TabGridEntry.SingleTab>()
            .map { it.tab.id }
            .toSet()
        tabBounds.keys.toList().forEach { id ->
            if (id !in visibleTabIds) tabBounds.remove(id)
        }
        val activeGroups = groupedMap.keys
        groupFolderBounds.keys.toList().forEach { name ->
            if (name !in activeGroups) groupFolderBounds.remove(name)
        }
    }

    val activeDropTarget by remember(displayedTabsById) {
        derivedStateOf {
            val active = draggedTab ?: return@derivedStateOf null
            resolveTabDropTarget(
                draggedTab = active,
                pointerInRoot = dragPointerInRoot,
                ungroupDropBounds = null,
                groupHeaderBounds = groupFolderBounds,
                tabBounds = tabBounds,
                tabsById = displayedTabsById
            )
        }
    }

    // Auto-scroll LazyVerticalGrid when dragged tab approaches top or bottom edge
    LaunchedEffect(draggedTab?.id, dragPointerInRoot) {
        val active = draggedTab ?: return@LaunchedEffect
        val bounds = gridBoundsInRoot ?: return@LaunchedEffect
        val edgeZonePx = with(density) { 76.dp.toPx() }
        val stepPx = with(density) { 15.dp.toPx() }
        while (draggedTab?.id == active.id) {
            val y = dragPointerInRoot.y
            when {
                y in (bounds.top - edgeZonePx)..(bounds.top + edgeZonePx) -> {
                    gridState.scrollBy(-stepPx)
                }
                y in (bounds.bottom - edgeZonePx)..(bounds.bottom + edgeZonePx) -> {
                    gridState.scrollBy(stepPx)
                }
            }
            delay(16L)
        }
    }

    val completeTabDragDrop: () -> Unit = {
        val dragged = draggedTab
        val target = activeDropTarget
        val movedDistance = dragTotalDistance
        val tapThresholdPx = with(density) { 14.dp.toPx() }
        draggedTab = null
        dragTotalDistance = 0f

        if (dragged != null) {
            when (target) {
                is TabDropTarget.CreateGroupWithTab -> {
                    var idx = existingGroupNames.size + 1
                    var candidateName = "Group $idx"
                    while (candidateName in existingGroupNames) {
                        idx++
                        candidateName = "Group $idx"
                    }
                    val color = groupColors[(idx - 1) % groupColors.size]
                    onCreateGroupWithTabs(
                        listOf(target.targetTabId, dragged.id),
                        candidateName,
                        color
                    )
                    ShiiraFeedback.selection()
                }
                is TabDropTarget.AddToExistingGroup -> {
                    onAssignTabToGroup(dragged.id, target.groupName, target.groupColor)
                    ShiiraFeedback.selection()
                }
                TabDropTarget.RemoveFromGroup -> {
                    onRemoveTabFromGroup(dragged.id)
                    ShiiraFeedback.selection()
                }
                null -> {
                    if (movedDistance < tapThresholdPx) {
                        movingTabToGroup = dragged
                    }
                }
            }
        }
    }

    val isSimpleTheme = LocalIsSimpleTheme.current
    val bgColor = when {
        showingIncognito -> IncognitoBackground
        isSimpleTheme -> MaterialTheme.colorScheme.background
        isDark -> ShiiraTokens.DarkBackground
        else -> ShiiraTokens.LightBackground
    }
    val cardBgColor = when {
        showingIncognito -> IncognitoSurfaceContainer
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainer
        isDark -> ShiiraTokens.DarkContainer
        else -> ShiiraTokens.LightContainer
    }
    val textColor = when {
        showingIncognito -> IncognitoOnSurface
        isSimpleTheme -> MaterialTheme.colorScheme.onSurface
        isDark -> ShiiraTokens.DarkOnSurface
        else -> ShiiraTokens.LightOnSurface
    }
    val mutedColor = when {
        showingIncognito -> IncognitoOnSurfaceVariant
        isSimpleTheme -> MaterialTheme.colorScheme.onSurfaceVariant
        isDark -> ShiiraTokens.DarkOnSurfaceVariant
        else -> ShiiraTokens.LightOnSurfaceVariant
    }
    val activeBorderColor = if (showingIncognito) IncognitoPrimary else MaterialTheme.colorScheme.primary
    val canvasPastel = if (showingIncognito) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Cyan

    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.DisposableEffect(isDark, showingIncognito) {
            val window = (view.context as? android.app.Activity)?.window
            val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
            controller?.isAppearanceLightStatusBars = !(isDark || showingIncognito)
            controller?.isAppearanceLightNavigationBars = !(isDark || showingIncognito)
            onDispose {
                controller?.isAppearanceLightStatusBars = !isDark
                controller?.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    Surface(
        color = bgColor,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        containerOriginInRoot = coords.boundsInRoot().topLeft
                    }
                }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDark || showingIncognito,
                            primaryPastel = canvasPastel,
                            includeTopGradientWash = true
                        )
                    }
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                TabSwitcherTopBar(
                    isDark = isDark,
                    showingIncognito = showingIncognito,
                    normalTabCount = normalTabs.size,
                    incognitoTabCount = incognitoTabs.size,
                    hasDisplayedTabs = displayedTabs.isNotEmpty(),
                    mutedColor = mutedColor,
                    menuExpanded = menuExpanded,
                    onSelectNormalSegment = {
                        expandedGroupName = null
                        showingIncognito = false
                    },
                    onSelectIncognitoSegment = {
                        expandedGroupName = null
                        showingIncognito = true
                    },
                    onCreateNewTab = onCreateNewTab,
                    onOpenNewGroupDialog = { showCreateGroupDialog = true },
                    onSetMenuExpanded = { menuExpanded = it },
                    onCloseAllTabs = onCloseAllTabs,
                    onOpenSettings = onOpenSettings
                )

                if (displayedTabs.isEmpty()) {
                    TabSwitcherEmptyState(
                        isDark = isDark,
                        showingIncognito = showingIncognito,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCreateNewTab = onCreateNewTab
                    )
                } else {
                    // Authentic Chrome 2-Column Tab Grid (folders + tabs side-by-side)
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    gridBoundsInRoot = coords.boundsInRoot()
                                }
                            }
                    ) {
                        val columns = if (maxWidth < 540.dp) {
                            GridCells.Fixed(2)
                        } else {
                            GridCells.Adaptive(minSize = 188.dp)
                        }

                        LazyVerticalGrid(
                            state = gridState,
                            columns = columns,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .stepScrollSound()
                        ) {
                            itemsIndexed(gridEntries, key = { _, entry -> entry.key }) { idx, entry ->
                                when (entry) {
                                    is TabGridEntry.GroupFolder -> {
                                        val isGroupDropHighlighted =
                                            (activeDropTarget as? TabDropTarget.AddToExistingGroup)?.groupName == entry.groupName
                                        val containsActive = entry.tabs.any { it.id == activeTabId }
                                        TabGroupFolderCard(
                                            groupName = entry.groupName,
                                            groupColorHex = entry.groupColorHex,
                                            groupTabs = entry.tabs,
                                            containsActiveTab = containsActive,
                                            cardBgColor = cardBgColor,
                                            textColor = textColor,
                                            mutedColor = mutedColor,
                                            activeBorderColor = activeBorderColor,
                                            isDropTargetHighlighted = isGroupDropHighlighted,
                                            onBoundsChanged = { rect ->
                                                groupFolderBounds[entry.groupName] = rect
                                            },
                                            onOpenGroup = { expandedGroupName = entry.groupName },
                                            onRenameClick = { renamingGroup = entry.groupName },
                                            onRecolorClick = { recoloringGroup = entry.groupName to entry.groupColorHex },
                                            onUngroupAllClick = {
                                                if (expandedGroupName == entry.groupName) expandedGroupName = null
                                                onUngroupAll(entry.groupName, showingIncognito)
                                            },
                                            onCloseGroupClick = { closingGroupConfirm = entry.groupName }
                                        )
                                    }

                                    is TabGridEntry.SingleTab -> {
                                        val tab = entry.tab
                                        val isActive = tab.id == activeTabId
                                        val isDropHighlighted =
                                            (activeDropTarget as? TabDropTarget.CreateGroupWithTab)?.targetTabId == tab.id
                                        TabGridCard(
                                            tab = tab,
                                            isActive = isActive,
                                            cardBgColor = cardBgColor,
                                            textColor = textColor,
                                            mutedColor = mutedColor,
                                            activeBorderColor = activeBorderColor,
                                            isBeingDragged = draggedTab?.id == tab.id,
                                            isDropTargetHighlighted = isDropHighlighted,
                                            showGroupChip = false,
                                            onBoundsChanged = { rect -> tabBounds[tab.id] = rect },
                                            onDragStart = { startRootPos ->
                                                ShiiraFeedback.selection()
                                                draggedTab = tab
                                                dragPointerInRoot = startRootPos
                                                dragTotalDistance = 0f
                                            },
                                            onDragBy = { delta ->
                                                dragPointerInRoot += delta
                                                dragTotalDistance += delta.getDistance()
                                            },
                                            onDragEnd = completeTabDragDrop,
                                            onDragCancel = {
                                                draggedTab = null
                                                dragTotalDistance = 0f
                                            },
                                            onSelect = { onSelectTab(tab.id) },
                                            onClose = { onCloseTab(tab.id) },
                                            onMoveOrGroupClick = { movingTabToGroup = tab },
                                            onUngroupClick = null,
                                            cardIndex = idx
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Floating lifted miniature card while dragging a tab to group
            val activeDraggedTab = draggedTab
            if (activeDraggedTab != null) {
                val localPos = dragPointerInRoot - containerOriginInRoot
                val thumb = remember(activeDraggedTab.thumbnail) { activeDraggedTab.thumbnail?.asImageBitmap() }
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = cardBgColor,
                    shadowElevation = 14.dp,
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (localPos.x - 86.dp.toPx()).roundToInt().coerceAtLeast(8),
                                y = (localPos.y - 54.dp.toPx()).roundToInt().coerceAtLeast(8)
                            )
                        }
                        .width(172.dp)
                        .graphicsLayer {
                            scaleX = 1.04f
                            scaleY = 1.04f
                        }
                        .border(2.dp, activeBorderColor, RoundedCornerShape(20.dp))
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SiteAvatar(
                                title = activeDraggedTab.title,
                                url = activeDraggedTab.url,
                                favicon = activeDraggedTab.favicon,
                                size = 20.dp
                            )
                            Text(
                                text = activeDraggedTab.title.ifBlank { stringResource(R.string.new_tab) },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (thumb != null && !activeDraggedTab.isNewTab) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Image(
                                bitmap = thumb,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(74.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = when (val drop = activeDropTarget) {
                                is TabDropTarget.CreateGroupWithTab ->
                                    stringResource(R.string.tab_group_new_group)
                                is TabDropTarget.AddToExistingGroup ->
                                    drop.groupName
                                TabDropTarget.RemoveFromGroup ->
                                    stringResource(R.string.tab_group_action_remove_from_group)
                                null ->
                                    stringResource(R.string.tab_group_drag_hint)
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = activeBorderColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Chrome-style Expanded Tab Group Folder Modal
            val openGroup = expandedGroupName
            val openGroupTabs = if (openGroup != null) groupedMap[openGroup].orEmpty() else emptyList()
            AnimatedVisibility(
                visible = openGroup != null && openGroupTabs.isNotEmpty(),
                enter = fadeIn(tween(150)) + scaleIn(tween(170), initialScale = 0.94f),
                exit = fadeOut(tween(120)) + scaleOut(tween(130), targetScale = 0.95f)
            ) {
                if (openGroup != null && openGroupTabs.isNotEmpty()) {
                    val openColor = openGroupTabs.first().groupColor ?: DEFAULT_GROUP_COLORS.first()
                    TabGroupExpandedModal(
                        groupName = openGroup,
                        groupColorHex = openColor,
                        groupTabs = openGroupTabs,
                        activeTabId = activeTabId,
                        groupColors = groupColors,
                        cardBgColor = cardBgColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        activeBorderColor = activeBorderColor,
                        onDismiss = { expandedGroupName = null },
                        onSelectTab = { tabId ->
                            expandedGroupName = null
                            onSelectTab(tabId)
                        },
                        onCloseTab = onCloseTab,
                        onCreateTabInGroup = {
                            expandedGroupName = null
                            onCreateNewTabInGroup(openGroup, openColor, showingIncognito)
                        },
                        onRemoveTabFromGroup = onRemoveTabFromGroup,
                        onMoveTabToGroupClick = { tab -> movingTabToGroup = tab },
                        onRenameClick = { renamingGroup = openGroup },
                        onSelectColor = { newColor ->
                            onRecolorGroup(openGroup, newColor, showingIncognito)
                        },
                        onUngroupAllClick = {
                            expandedGroupName = null
                            onUngroupAll(openGroup, showingIncognito)
                        },
                        onCloseGroupClick = {
                            closingGroupConfirm = openGroup
                        }
                    )
                }
            }
        }
    }

    TabSwitcherDialogsHost(
        showCreateGroupDialog = showCreateGroupDialog,
        onDismissCreateGroup = { showCreateGroupDialog = false },
        renamingGroup = renamingGroup,
        onDismissRenamingGroup = { renamingGroup = null },
        recoloringGroup = recoloringGroup,
        onDismissRecoloringGroup = { recoloringGroup = null },
        closingGroupConfirm = closingGroupConfirm,
        onDismissClosingGroupConfirm = { closingGroupConfirm = null },
        movingTabToGroup = movingTabToGroup,
        onDismissMovingTabToGroup = { movingTabToGroup = null },
        displayedTabs = displayedTabs,
        activeTabId = activeTabId,
        showingIncognito = showingIncognito,
        groupedMap = groupedMap,
        existingGroupNames = existingGroupNames,
        groupColors = groupColors,
        collapsedGroupNames = emptySet(),
        onUpdateCollapsedGroupNames = {},
        onCreateGroupWithTabs = onCreateGroupWithTabs,
        onAssignTabToGroup = onAssignTabToGroup,
        onRemoveTabFromGroup = onRemoveTabFromGroup,
        onRenameGroup = { oldName, newName, isIncog ->
            if (expandedGroupName == oldName) {
                expandedGroupName = newName
            }
            onRenameGroup(oldName, newName, isIncog)
        },
        onRecolorGroup = onRecolorGroup,
        onCloseGroup = { groupName, isIncog ->
            if (expandedGroupName == groupName) {
                expandedGroupName = null
            }
            onCloseGroup(groupName, isIncog)
        }
    )
}
