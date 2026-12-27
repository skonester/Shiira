package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.SiteSearch
import com.skonester.shiira.browser.arc.hostOf
import com.skonester.shiira.browser.arc.ui.vector
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.SiteAvatar

@Composable
internal fun OmniboxCurrentPageQuickCard(
    activeTab: BrowserTab,
    linkBlue: Color,
    onShareCurrentUrl: () -> Unit,
    onCopyCurrentUrl: () -> Unit,
    onEditUrl: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SiteAvatar(
                title = activeTab.title,
                url = activeTab.url,
                favicon = activeTab.favicon,
                size = 30.dp
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeTab.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = activeTab.url,
                    style = MaterialTheme.typography.bodySmall,
                    color = linkBlue,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onShareCurrentUrl, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Share,
                    contentDescription = stringResource(R.string.share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onCopyCurrentUrl, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Outlined.ContentCopy,
                    contentDescription = stringResource(R.string.cd_copy_link),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(
                onClick = onEditUrl,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.cd_edit_url),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
internal fun OmniboxSuggestionItemCard(
    index: Int,
    totalCount: Int,
    item: OmniboxItem,
    query: String,
    linkBlue: Color,
    searchEngineName: String,
    onSubmitUrl: (String) -> Unit,
    onSwitchToTab: (String) -> Unit,
    onInsertText: (String) -> Unit,
    onFocusSpace: (String) -> Unit = {},
    onRestoreArchived: (String) -> Unit = {},
    onSearchSite: (SiteSearch) -> Unit = {}
) {
    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier.fillMaxWidth()
    ) {
        when (item) {
            is OmniboxItem.Command -> CommandBarRow(
                title = highlightMatch(item.command.label, query),
                testTag = "omnibox_command_${item.command.id}",
                onClick = item.command.run
            ) { CommandBarIcon(item.command.icon.vector()) }

            is OmniboxItem.SpaceMatch -> CommandBarRow(
                title = AnnotatedString(stringResource(R.string.arc_go_to_space_fmt, item.space.title)),
                testTag = "omnibox_space_${item.space.id}",
                onClick = { onFocusSpace(item.space.id) }
            ) { Text(item.space.icon, fontSize = 18.sp, modifier = Modifier.width(22.dp)) }

            is OmniboxItem.ArchivedMatch -> CommandBarRow(
                title = highlightMatch(item.entry.title.ifBlank { item.entry.url }, query),
                subtitle = stringResource(R.string.arc_archived_from_fmt, hostOf(item.entry.url)),
                testTag = "omnibox_archived_${item.entry.id}",
                onClick = { onRestoreArchived(item.entry.id) }
            ) { CommandBarIcon(Icons.Outlined.Inventory2) }

            is OmniboxItem.SearchSite -> CommandBarRow(
                title = AnnotatedString(stringResource(R.string.arc_search_site_fmt, item.site.name)),
                subtitle = stringResource(R.string.arc_search_site_hint),
                testTag = "omnibox_search_site",
                onClick = { onSearchSite(item.site) }
            ) { SiteAvatar(title = item.site.name, url = "https://${item.site.keyword}/", size = 22.dp) }

            is OmniboxItem.RecentSearch -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmitUrl(item.query) }
                        .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = highlightMatch(item.query, query),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onInsertText(item.query) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NorthWest,
                            contentDescription = stringResource(R.string.cd_insert_query),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            is OmniboxItem.SiteMatch -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmitUrl(item.url) }
                        .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SiteAvatar(
                        title = item.title,
                        url = item.url,
                        accentColor = item.accentColor,
                        size = 28.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = highlightMatch(item.title, query),
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = highlightMatch(item.displayUrl, query),
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                            color = linkBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onInsertText(item.displayUrl) },
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.NorthWest,
                            contentDescription = stringResource(R.string.cd_insert_url),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            is OmniboxItem.OpenTabMatch -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSwitchToTab(item.tab.id) }
                        .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Tab,
                        contentDescription = null,
                        tint = linkBlue,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.tab.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(
                                R.string.omnibox_switch_to_tab_fmt,
                                UrlUtils.extractShortDomain(item.tab.url)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = linkBlue,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            is OmniboxItem.DirectSearch -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmitUrl(item.query) }
                        .testTag("omnibox_submit_row")
                        .padding(start = 16.dp, end = 12.dp, top = 13.dp, bottom = 13.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.query,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (item.isUrl) {
                                stringResource(R.string.omnibox_open_website)
                            } else {
                                stringResource(
                                    R.string.omnibox_engine_search_fmt,
                                    // "Brave search", not "Brave Search search".
                                    searchEngineName.removeSuffix(" Search")
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is OmniboxItem.LiveSuggestion -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSubmitUrl(item.query) }
                        .testTag("omnibox_live_suggestion_row")
                        .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Text(
                        text = highlightMatch(item.query, query),
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { onInsertText(item.query) },
                        modifier = Modifier.testTag("omnibox_live_suggestion_insert")
                    ) {
                        Icon(
                            imageVector = Icons.Default.NorthWest,
                            contentDescription = stringResource(R.string.cd_insert_query),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandBarIcon(icon: ImageVector) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp)
    )
}

/** A row for a command, Space, archived tab or site search. */
@Composable
private fun CommandBarRow(
    title: AnnotatedString,
    testTag: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    leading: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 16.dp, vertical = if (subtitle == null) 13.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.5.sp),
                color = MaterialTheme.colorScheme.onSurface,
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
    }
}

/** Shows which site is being searched. Tapping it goes back to the ordinary address bar. */
@Composable
internal fun SiteSearchChip(site: SiteSearch, onRemove: () -> Unit) {
    val description = stringResource(R.string.arc_leave_site_search_fmt, site.name)
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            .clickable(onClick = onRemove)
            .semantics { contentDescription = description }
            .testTag("omnibox_site_chip")
            .padding(start = 8.dp, end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SiteAvatar(title = site.name, url = "https://${site.keyword}/", size = 20.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = site.name,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

internal fun highlightMatch(text: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(text)
    val startIndex = text.indexOf(query, ignoreCase = true)
    if (startIndex < 0) return AnnotatedString(text)
    val endIndex = (startIndex + query.length).coerceAtMost(text.length)
    return buildAnnotatedString {
        append(text.substring(0, startIndex))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
            append(text.substring(startIndex, endIndex))
        }
        append(text.substring(endIndex))
    }
}
