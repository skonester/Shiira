package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.roundToInt

/**
 * Chrome Android-style Expanded Tab Group Folder Modal.
 * Opens smoothly over the Tab Switcher when tapping a [TabGroupFolderCard]:
 * - Tappable color dot with inline quick color swatch strip
 * - Tappable title to rename, `+` button to open a new tab directly inside the group, 3-dot menu
 * - 2-column grid of all tabs in the group (strict horizontal swipe-to-close + long-press drag out to ungroup)
 */
@Composable
internal fun TabGroupExpandedModal(
    groupName: String,
    groupColorHex: Long,
    groupTabs: List<BrowserTab>,
    activeTabId: String,
    groupColors: List<Long>,
    cardBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    activeBorderColor: Color,
    onDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCreateTabInGroup: () -> Unit,
    onRemoveTabFromGroup: (String) -> Unit,
    onMoveTabToGroupClick: (BrowserTab) -> Unit,
    onRenameClick: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onUngroupAllClick: () -> Unit,
    onCloseGroupClick: () -> Unit
) {
    BackHandler { onDismiss() }

    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val density = LocalDensity.current
    val accentColor = Color(groupColorHex)

    var showColorStrip by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    // Drag-to-ungroup state inside the expanded folder modal
    var draggedTab by remember { mutableStateOf<BrowserTab?>(null) }
    var dragPointerInRoot by remember { mutableStateOf(Offset.Zero) }
    var dragTotalDistance by remember { mutableFloatStateOf(0f) }
    var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var modalBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
    var ungroupZoneBounds by remember { mutableStateOf<Rect?>(null) }

    val isPointerInUngroupZone = draggedTab != null && (
        (ungroupZoneBounds?.contains(dragPointerInRoot) == true) ||
            (modalBoundsInRoot != null && modalBoundsInRoot?.contains(dragPointerInRoot) == false)
        )

    val modalBg = when {
        isSimpleTheme -> MaterialTheme.colorScheme.surfaceContainerLow
        isDark -> lerp(ShiiraTokens.DarkContainer, accentColor, 0.08f)
        else -> lerp(ShiiraTokens.LightContainer, accentColor, 0.10f)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (isDark) 0.62f else 0.44f))
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlayOriginInRoot = coords.boundsInRoot().topLeft
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 22.dp)
            .testTag("tab_group_expanded_modal"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = modalBg,
            shadowElevation = 18.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.84f)
                .onGloballyPositioned { coords ->
                    if (coords.isAttached) {
                        modalBoundsInRoot = coords.boundsInRoot()
                    }
                }
                .border(
                    width = 1.dp,
                    color = if (isSimpleTheme) MaterialTheme.colorScheme.outlineVariant else accentColor.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(26.dp)
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.18f))
                            .clickable {
                                ShiiraFeedback.selection()
                                showColorStrip = !showColorStrip
                            }
                            .testTag("tab_group_modal_color_dot"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                ShiiraFeedback.click()
                                onRenameClick()
                            }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("tab_group_modal_title")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = groupName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = textColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = stringResource(R.string.tab_group_action_rename),
                                tint = mutedColor.copy(alpha = 0.72f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.tab_group_tabs_count_fmt, groupTabs.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = mutedColor
                        )
                    }

                    IconButton(
                        onClick = {
                            ShiiraFeedback.click()
                            onCreateTabInGroup()
                        },
                        modifier = Modifier.testTag("tab_group_modal_add_tab")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.new_tab),
                            tint = textColor
                        )
                    }

                    Box {
                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                menuExpanded = true
                            },
                            modifier = Modifier.testTag("tab_group_modal_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = stringResource(R.string.cd_tab_group_options),
                                tint = mutedColor
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Edit, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_rename)) },
                                onClick = {
                                    menuExpanded = false
                                    onRenameClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.Palette, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_change_color)) },
                                onClick = {
                                    menuExpanded = false
                                    showColorStrip = !showColorStrip
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Outlined.FolderOff, contentDescription = null) },
                                text = { Text(stringResource(R.string.tab_group_action_ungroup)) },
                                onClick = {
                                    menuExpanded = false
                                    onUngroupAllClick()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Close,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                text = {
                                    Text(
                                        text = stringResource(R.string.tab_group_action_close_group),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCloseGroupClick()
                                }
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            ShiiraFeedback.click()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("tab_group_modal_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = stringResource(R.string.cd_collapse_tab_group),
                            tint = mutedColor
                        )
                    }
                }

                // Inline Quick Color Picker Strip (just like Chrome's group modal)
                AnimatedVisibility(
                    visible = showColorStrip,
                    enter = fadeIn(tween(150)) + expandVertically(tween(180)),
                    exit = fadeOut(tween(120)) + shrinkVertically(tween(150))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        GroupColorSwatchesRow(
                            colors = groupColors,
                            selectedColor = groupColorHex,
                            onSelectColor = { newColor ->
                                ShiiraFeedback.selection()
                                onSelectColor(newColor)
                                showColorStrip = false
                            }
                        )
                    }
                }

                // 2-Column Tab Grid inside this group
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    itemsIndexed(groupTabs, key = { _, tab -> "modal_tab_${tab.id}" }) { idx, tab ->
                        TabGridCard(
                            tab = tab,
                            isActive = tab.id == activeTabId,
                            cardBgColor = cardBgColor,
                            textColor = textColor,
                            mutedColor = mutedColor,
                            activeBorderColor = activeBorderColor,
                            isBeingDragged = draggedTab?.id == tab.id,
                            showGroupChip = false,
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
                            onDragEnd = {
                                val currentDragged = draggedTab
                                val shouldUngroup = isPointerInUngroupZone
                                val moved = dragTotalDistance
                                val tapThresholdPx = with(density) { 14.dp.toPx() }
                                draggedTab = null
                                dragTotalDistance = 0f

                                if (currentDragged != null) {
                                    if (shouldUngroup) {
                                        ShiiraFeedback.selection()
                                        onRemoveTabFromGroup(currentDragged.id)
                                    } else if (moved < tapThresholdPx) {
                                        onMoveTabToGroupClick(currentDragged)
                                    }
                                }
                            },
                            onDragCancel = {
                                draggedTab = null
                                dragTotalDistance = 0f
                            },
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) },
                            onMoveOrGroupClick = { onMoveTabToGroupClick(tab) },
                            onUngroupClick = { onRemoveTabFromGroup(tab.id) },
                            cardIndex = idx
                        )
                    }
                }

                // Drag-to-ungroup drop bar at bottom when dragging a tab inside the modal
                AnimatedVisibility(
                    visible = draggedTab != null,
                    enter = fadeIn(tween(130)) + expandVertically(tween(160)),
                    exit = fadeOut(tween(110)) + shrinkVertically(tween(140))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .onGloballyPositioned { coords ->
                                if (coords.isAttached) {
                                    ungroupZoneBounds = coords.boundsInRoot()
                                }
                            }
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isPointerInUngroupZone) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    cardBgColor
                                }
                            )
                            .border(
                                width = if (isPointerInUngroupZone) 2.dp else 1.dp,
                                color = if (isPointerInUngroupZone) activeBorderColor else mutedColor.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("tab_group_modal_ungroup_zone"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FolderOff,
                            contentDescription = null,
                            tint = if (isPointerInUngroupZone) activeBorderColor else textColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.tab_group_drop_to_ungroup),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isPointerInUngroupZone) activeBorderColor else textColor
                        )
                    }
                }
            }
        }

        // Floating dragged tab preview while dragging a tab out of this group modal
        val activeDragged = draggedTab
        if (activeDragged != null) {
            val localPos = dragPointerInRoot - overlayOriginInRoot
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = cardBgColor,
                shadowElevation = 14.dp,
                tonalElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = (localPos.x - 96.dp.toPx()).roundToInt().coerceAtLeast(8),
                            y = (localPos.y - 34.dp.toPx()).roundToInt().coerceAtLeast(8)
                        )
                    }
                    .width(196.dp)
                    .graphicsLayer {
                        scaleX = 1.05f
                        scaleY = 1.05f
                    }
                    .border(2.dp, activeBorderColor, RoundedCornerShape(18.dp))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SiteAvatar(
                        title = activeDragged.title,
                        url = activeDragged.url,
                        favicon = activeDragged.favicon,
                        size = 24.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDragged.title.ifBlank { stringResource(R.string.new_tab) },
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isPointerInUngroupZone) {
                                stringResource(R.string.tab_group_action_remove_from_group)
                            } else {
                                stringResource(R.string.tab_group_drop_to_ungroup)
                            },
                            fontSize = 11.sp,
                            color = activeBorderColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
