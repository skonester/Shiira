package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DownloadForOffline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.DownloadEntity
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePillSearchBar
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    onClose: () -> Unit,
    onOpenDownloadUrl: (String) -> Unit,
    onShareDownload: (DownloadEntity) -> Unit,
    onDeleteDownload: (Long) -> Unit,
    onOpenDownloadsSettings: () -> Unit,
    downloadProgress: Map<Long, Float> = emptyMap(),
    onOpenFile: (Long) -> Unit = {},
    onCancelDownload: (Long) -> Unit = {},
    onRetryDownload: (Long) -> Unit = {}
) {
    BackHandler { onClose() }

    val canvasBg = expressiveCanvasColor()
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = listOf(
        "All" to R.string.downloads_cat_all,
        "Pages" to R.string.downloads_cat_pages,
        "Images" to R.string.downloads_cat_images,
        "Documents" to R.string.downloads_cat_documents,
        "Other" to R.string.downloads_cat_other
    )

    val filtered = remember(downloads, searchQuery, selectedCategory) {
        downloads.filter { dl ->
            val matchesCat = selectedCategory == "All" || dl.category == selectedCategory
            val matchesQuery = searchQuery.isBlank() ||
                dl.fileName.contains(searchQuery, ignoreCase = true) ||
                dl.url.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesQuery
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.downloads),
                onBack = onClose,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.cd_download_settings),
                        onClick = onOpenDownloadsSettings
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            item(key = "search_pill") {
                ExpressivePillSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = stringResource(R.string.downloads_search_placeholder),
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            item(key = "category_chips") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories, key = { it.first }) { (categoryKey, labelRes) ->
                        val isSelected = selectedCategory == categoryKey
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                ShiiraTokens.surfaceContainer()
                            },
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable { selectedCategory = categoryKey }
                        ) {
                            Text(
                                text = stringResource(labelRes),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    ShiiraTokens.onSurfaceVariant()
                                },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty_downloads") {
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
                                    imageVector = Icons.Outlined.DownloadForOffline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = stringResource(R.string.downloads_empty_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.downloads_empty_subtitle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                item(key = "downloads_section_header") {
                    Text(
                        text = "${filtered.size} files",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 8.dp, bottom = 8.dp)
                    )
                }

                itemsIndexed(filtered, key = { _, it -> it.id }) { idx, item ->
                    var itemMenu by remember { mutableStateOf(false) }
                    val (icon, pastelPair) = when (item.category) {
                        "Pages" -> Icons.Outlined.Language to ShiiraPastelPalette.Blue
                        "Images" -> Icons.Outlined.Image to ShiiraPastelPalette.Purple
                        "Documents" -> Icons.Outlined.Description to ShiiraPastelPalette.Mint
                        else -> Icons.Outlined.InsertDriveFile to ShiiraPastelPalette.Peach
                    }
                    val pct = ((downloadProgress[item.id] ?: 0f) * 100).toInt()
                    val statusLabel = when (item.status) {
                        "Downloading" -> stringResource(R.string.downloads_status_downloading_pct, pct)
                        "Failed" -> stringResource(R.string.downloads_status_failed)
                        else -> UrlUtils.formatShortDate(item.downloadedAt)
                    }

                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 1.dp)) {
                        ExpressiveGroupedCard(index = idx, totalCount = filtered.size) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (item.status == "Completed" && item.localPath.isNotBlank()) {
                                            onOpenFile(item.id)
                                        } else {
                                            onOpenDownloadUrl(item.url)
                                        }
                                    }
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(pastelPair.containerColor()),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = pastelPair.contentColor(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.fileName,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = buildString {
                                            append(UrlUtils.formatFileSize(item.sizeBytes))
                                            append(" • ")
                                            append(UrlUtils.extractShortDomain(item.url))
                                            append(" • ")
                                            append(statusLabel)
                                        },
                                        fontSize = 12.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = if (item.status == "Failed") {
                                            MaterialTheme.colorScheme.error
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.status == "Downloading") {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { downloadProgress[item.id] ?: 0f },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Box {
                                    IconButton(onClick = { itemMenu = true }) {
                                        Icon(
                                            imageVector = Icons.Default.MoreVert,
                                            contentDescription = stringResource(R.string.cd_download_options),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = itemMenu,
                                        onDismissRequest = { itemMenu = false }
                                    ) {
                                        if (item.status == "Completed" && item.localPath.isNotBlank()) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.downloads_action_open_file)) },
                                                onClick = {
                                                    itemMenu = false
                                                    onOpenFile(item.id)
                                                }
                                            )
                                        }
                                        if (item.status == "Downloading") {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        stringResource(R.string.downloads_action_cancel),
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    itemMenu = false
                                                    onCancelDownload(item.id)
                                                }
                                            )
                                        }
                                        if (item.status == "Failed") {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.downloads_action_retry)) },
                                                onClick = {
                                                    itemMenu = false
                                                    onRetryDownload(item.id)
                                                }
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.downloads_action_open_source)) },
                                            onClick = {
                                                itemMenu = false
                                                onOpenDownloadUrl(item.url)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.action_share)) },
                                            onClick = {
                                                itemMenu = false
                                                onShareDownload(item)
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    stringResource(R.string.action_delete),
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            },
                                            onClick = {
                                                itemMenu = false
                                                onDeleteDownload(item.id)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
