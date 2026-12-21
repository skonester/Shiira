package com.skonester.shiira.browser.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OfflinePin
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.ReadingListEntity
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingListScreen(
    items: List<ReadingListEntity>,
    canSaveCurrentPage: Boolean,
    onClose: () -> Unit,
    onOpenItemOffline: (ReadingListEntity) -> Unit,
    onToggleRead: (ReadingListEntity) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onSaveCurrentPage: () -> Unit
) {
    BackHandler { onClose() }

    val canvasBg = expressiveCanvasColor()
    var filterMode by remember { mutableStateOf(0) } // 0 = All, 1 = Unread, 2 = Read
    val filteredItems = remember(items, filterMode) {
        when (filterMode) {
            1 -> items.filter { !it.isRead }
            2 -> items.filter { it.isRead }
            else -> items
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.reading_list_title),
                onBack = onClose,
                backTestTag = "reading_list_close_button",
                actions = if (canSaveCurrentPage) {
                    {
                        com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                            icon = Icons.Default.Add,
                            contentDescription = stringResource(R.string.menu_add_to_reading_list),
                            onClick = onSaveCurrentPage,
                            pastel = ShiiraPastelPalette.Blue
                        )
                    }
                } else {
                    null
                }
            )
        },
        floatingActionButton = {
            if (canSaveCurrentPage) {
                FloatingActionButton(
                    onClick = onSaveCurrentPage,
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("reading_list_add_current_fab")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.menu_add_to_reading_list)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = filterMode == 0,
                        onClick = { filterMode = 0 },
                        shape = RoundedCornerShape(50),
                        label = { Text(stringResource(R.string.filter_all)) },
                        modifier = Modifier.testTag("reading_list_filter_all")
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == 1,
                        onClick = { filterMode = 1 },
                        shape = RoundedCornerShape(50),
                        label = { Text(stringResource(R.string.reading_list_unread)) },
                        modifier = Modifier.testTag("reading_list_filter_unread")
                    )
                }
                item {
                    FilterChip(
                        selected = filterMode == 2,
                        onClick = { filterMode = 2 },
                        shape = RoundedCornerShape(50),
                        label = { Text(stringResource(R.string.reading_list_read)) },
                        modifier = Modifier.testTag("reading_list_filter_read")
                    )
                }
            }

            if (filteredItems.isEmpty()) {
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
                                imageVector = Icons.Outlined.MenuBook,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.reading_list_empty_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.reading_list_empty_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("reading_list_column"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    itemsIndexed(filteredItems, key = { _, it -> it.id }) { idx, item ->
                        ExpressiveGroupedCard(index = idx, totalCount = filteredItems.size) {
                            ReadingListRow(
                                item = item,
                                onOpenOffline = { onOpenItemOffline(item) },
                                onToggleRead = { onToggleRead(item) },
                                onDelete = { onDeleteItem(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReadingListRow(
    item: ReadingListEntity,
    onOpenOffline: () -> Unit,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormatted = remember(item.savedAt) {
        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.savedAt))
    }
    val decodedBitmap = remember(item.thumbnailBase64) {
        if (item.thumbnailBase64.isNotBlank()) {
            try {
                val bytes = Base64.decode(item.thumbnailBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenOffline)
            .testTag("reading_list_item_${item.id}")
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap,
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            )
        } else {
            SiteAvatar(title = item.title, url = item.url, size = 44.dp)
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title.ifBlank { item.url },
                fontSize = 15.sp,
                fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.Medium,
                textDecoration = if (item.isRead) TextDecoration.LineThrough else TextDecoration.None,
                color = if (item.isRead) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${item.domain} • $dateFormatted",
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.articleText.isNotBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    val mintPair = ShiiraPastelPalette.Mint
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = mintPair.containerColor()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.OfflinePin,
                                contentDescription = null,
                                tint = mintPair.contentColor(),
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = stringResource(R.string.reading_list_offline_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = mintPair.contentColor()
                            )
                        }
                    }
                }
            }
        }

        IconButton(
            onClick = onToggleRead,
            modifier = Modifier.testTag("reading_list_toggle_read_${item.id}")
        ) {
            Icon(
                imageVector = if (item.isRead) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle,
                contentDescription = stringResource(
                    if (item.isRead) R.string.reading_list_mark_unread else R.string.reading_list_mark_read
                ),
                tint = if (item.isRead) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }

        IconButton(
            onClick = onDelete,
            modifier = Modifier.testTag("reading_list_delete_${item.id}")
        ) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error
            )
        }
    }
}
