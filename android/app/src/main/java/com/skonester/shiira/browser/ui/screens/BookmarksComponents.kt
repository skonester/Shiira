package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DriveFileMove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

internal data class FolderBentoSpec(
    val folderKey: String,
    val count: Int,
    val subtitle: String,
    val pastel: ShiiraPastelPair,
    val icon: ImageVector
)

internal sealed interface BookmarkDropTarget {
    data class OntoBookmark(val targetBookmarkId: Long) : BookmarkDropTarget
    data class ExistingFolder(val folderName: String) : BookmarkDropTarget
    data object MoveToRoot : BookmarkDropTarget
}

@Composable
internal fun FolderPastelBentoCard(
    spec: FolderBentoSpec,
    isSelected: Boolean,
    isDropTargetHighlighted: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isSimpleTheme = LocalIsSimpleTheme.current
    val containerColor = if (isSimpleTheme) MaterialTheme.colorScheme.surfaceContainerHigh else spec.pastel.containerColor()
    val contentColor = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else spec.pastel.contentColor()
    val highlightColor = MaterialTheme.colorScheme.primary
    Surface(
        shape = ShiiraTokens.CardShape,
        color = when {
            isDropTargetHighlighted -> highlightColor.copy(alpha = 0.16f)
            isSelected -> ShiiraTokens.surfaceContainerHigh()
            else -> ShiiraTokens.surfaceContainer()
        },
        modifier = modifier
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    onBoundsChanged(coords.boundsInRoot())
                }
            }
            .graphicsLayer {
                val s = if (isDropTargetHighlighted) 1.03f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(ShiiraTokens.CardShape)
            .then(
                if (isDropTargetHighlighted) {
                    Modifier.border(2.dp, highlightColor, ShiiraTokens.CardShape)
                } else {
                    Modifier
                }
            )
            .clickable(onClick = onClick)
            .testTag("bookmark_folder_card_${spec.folderKey}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(containerColor, ShiiraTokens.BadgeShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = spec.count.toString(),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ShiiraTokens.onSurfaceVariant()
                )
            }
            Column {
                Text(
                    text = spec.folderKey,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = spec.subtitle,
                    fontSize = 12.sp,
                    color = ShiiraTokens.onSurfaceVariant(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun BookmarksEmptyStateCard(isSearching: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 28.dp),
        contentAlignment = Alignment.Center
    ) {
        ExpressiveGroupedCard(index = 0, totalCount = 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = stringResource(
                        if (isSearching) R.string.bookmarks_no_matching else R.string.no_bookmarks
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.bookmarks_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun BookmarkItemCardRow(
    index: Int,
    totalCount: Int,
    bookmark: BookmarkEntity,
    isBeingDragged: Boolean = false,
    isDropTargetHighlighted: Boolean = false,
    onBoundsChanged: (Rect) -> Unit = {},
    onDragStart: (Offset) -> Unit = {},
    onDragBy: (Offset) -> Unit = {},
    onDragEnd: () -> Unit = {},
    onDragCancel: () -> Unit = {},
    onOpenUrl: (String) -> Unit,
    onOpenInNewTab: (String, Boolean) -> Unit,
    onEditBookmark: (BookmarkEntity) -> Unit,
    onCopyUrl: (String) -> Unit,
    onDeleteBookmark: (Long) -> Unit,
    onMoveToRootFolder: (() -> Unit)? = null
) {
    var itemMenuExpanded by remember { mutableStateOf(false) }
    var rowTopLeftInRoot by remember { mutableStateOf(Offset.Zero) }
    val primaryColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = Modifier
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    val rect = coords.boundsInRoot()
                    rowTopLeftInRoot = rect.topLeft
                    onBoundsChanged(rect)
                }
            }
            .graphicsLayer {
                alpha = if (isBeingDragged) 0.42f else 1f
                val s = if (isDropTargetHighlighted) 1.02f else 1f
                scaleX = s
                scaleY = s
            }
            .then(
                if (isDropTargetHighlighted) {
                    Modifier.border(2.dp, primaryColor, RoundedCornerShape(18.dp))
                } else {
                    Modifier
                }
            )
            .pointerInput(bookmark.id) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { localOffset ->
                        onDragStart(rowTopLeftInRoot + localOffset)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        onDragBy(dragAmount)
                    },
                    onDragEnd = {
                        onDragEnd()
                    },
                    onDragCancel = {
                        onDragCancel()
                    }
                )
            }
            .testTag("bookmark_row_${bookmark.id}")
    ) {
        ExpressiveGroupedCard(index = index, totalCount = totalCount) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenUrl(bookmark.url) }
                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SiteAvatar(title = bookmark.title, url = bookmark.url, size = 38.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bookmark.title.ifBlank { bookmark.url },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = UrlUtils.extractShortDomain(bookmark.url).ifBlank { bookmark.url },
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { itemMenuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = stringResource(R.string.cd_bookmark_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = itemMenuExpanded,
                        onDismissRequest = { itemMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open_in_new_tab)) },
                            onClick = {
                                itemMenuExpanded = false
                                onOpenInNewTab(bookmark.url, false)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.open_in_incognito_tab)) },
                            onClick = {
                                itemMenuExpanded = false
                                onOpenInNewTab(bookmark.url, true)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.edit)) },
                            onClick = {
                                itemMenuExpanded = false
                                onEditBookmark(bookmark)
                            }
                        )
                        if (onMoveToRootFolder != null && bookmark.folder.ifBlank { "Mobile bookmarks" } != "Mobile bookmarks") {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.bookmark_folder_mobile_bookmarks)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.DriveFileMove,
                                        contentDescription = null
                                    )
                                },
                                onClick = {
                                    itemMenuExpanded = false
                                    onMoveToRootFolder()
                                }
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.copy_link)) },
                            onClick = {
                                itemMenuExpanded = false
                                onCopyUrl(bookmark.url)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(R.string.delete),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                itemMenuExpanded = false
                                onDeleteBookmark(bookmark.id)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RenameBookmarkFolderDialog(
    initialFolderName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var folderName by remember(initialFolderName) { mutableStateOf(initialFolderName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.bookmark_rename_folder_title)) },
        text = {
            OutlinedTextField(
                value = folderName,
                onValueChange = { folderName = it },
                label = { Text(stringResource(R.string.bookmark_folder_name_label)) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bookmark_folder_rename_input")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = folderName.trim()
                    if (trimmed.isNotBlank()) {
                        onConfirm(trimmed)
                    }
                },
                enabled = folderName.isNotBlank(),
                modifier = Modifier.testTag("bookmark_folder_rename_confirm")
            ) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
