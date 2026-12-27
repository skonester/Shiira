package com.skonester.shiira.browser.arc.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcState
import com.skonester.shiira.browser.arc.ArchivedTab
import com.skonester.shiira.browser.arc.hostOf
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction
import com.skonester.shiira.browser.ui.components.ExpressivePillSearchBar
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor

/** "12 hours", "7 days" or "Never", for the automatic archiving choices. */
@Composable
internal fun archiveHoursLabel(hours: Int): String = when {
    hours <= 0 -> stringResource(R.string.arc_archive_never)
    hours % 24 == 0 && hours > 24 -> pluralStringResource(R.plurals.arc_days, hours / 24, hours / 24)
    else -> pluralStringResource(R.plurals.arc_hours, hours, hours)
}

/** Whether an archived tab matches every word typed. */
internal fun ArchivedTab.matches(query: String): Boolean {
    val words = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val text = "$title $url".lowercase()
    return words.all { it in text }
}

@Composable
fun ArchiveScreen(
    state: ArcState,
    onClose: () -> Unit,
    onRestore: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onOpenSettings: () -> Unit
) {
    BackHandler { onClose() }
    var query by rememberSaveable { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    val shown = remember(state.archive, query) { state.archive.filter { it.matches(query) } }
    val spaces = remember(state.spaces) { state.spaces.associateBy { it.id } }
    val hours = state.options.archiveHours

    Scaffold(
        containerColor = expressiveCanvasColor(),
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.arc_archive_title),
                onBack = onClose,
                backTestTag = "arc_archive_back",
                actions = if (state.archive.isEmpty()) null else {
                    {
                        ExpressiveHeaderScallopAction(
                            icon = Icons.Outlined.DeleteSweep,
                            contentDescription = stringResource(R.string.arc_archive_clear),
                            onClick = { confirmClear = true },
                            pastel = ShiiraPastelPalette.Rose
                        )
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).navigationBarsPadding().testTag("arc_archive_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "note") {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                    Text(
                        text = if (hours > 0) stringResource(R.string.arc_archive_on, archiveHoursLabel(hours))
                        else stringResource(R.string.arc_archive_off),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onOpenSettings) { Text(stringResource(R.string.arc_archive_change)) }
                }
            }
            if (state.archive.isNotEmpty()) {
                item(key = "search") {
                    ExpressivePillSearchBar(
                        query = query,
                        onQueryChange = { query = it },
                        placeholder = stringResource(R.string.arc_archive_search),
                        testTag = "arc_archive_search",
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }
            }
            if (shown.isEmpty()) {
                item(key = "empty") { EmptyArchive(noMatch = state.archive.isNotEmpty()) }
            }
            itemsIndexed(shown, key = { _, entry -> entry.id }) { index, entry ->
                ExpressiveGroupedCard(index = index, totalCount = shown.size) {
                    ArchivedRow(entry, spaces[entry.spaceId]?.icon, onRestore, onRemove)
                }
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.arc_archive_clear_title),
            body = stringResource(R.string.arc_archive_clear_body),
            confirm = stringResource(R.string.arc_archive_clear),
            onDismiss = { confirmClear = false }
        ) {
            confirmClear = false
            onClear()
        }
    }
}

@Composable
private fun ArchivedRow(entry: ArchivedTab, spaceIcon: String?, onRestore: (String) -> Unit, onRemove: (String) -> Unit) {
    val justNow = stringResource(R.string.arc_just_now)
    val age = remember(entry.archivedAt) {
        val now = System.currentTimeMillis()
        if (now - entry.archivedAt < DateUtils.MINUTE_IN_MILLIS) justNow
        else DateUtils.getRelativeTimeSpanString(entry.archivedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onRestore(entry.id) }
            .testTag("arc_archived_${entry.id}")
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SiteAvatar(title = entry.title, url = entry.url, size = 36.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = entry.title.ifBlank { entry.url },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOfNotNull(spaceIcon, hostOf(entry.url), age).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { onRemove(entry.id) }, modifier = Modifier.testTag("arc_archived_remove_${entry.id}")) {
            Icon(
                Icons.Default.Close,
                contentDescription = stringResource(R.string.remove),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EmptyArchive(noMatch: Boolean) {
    ExpressiveGroupedCard(index = 0, totalCount = 1) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Outlined.Inventory2,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(if (noMatch) R.string.arc_archive_no_match else R.string.arc_archive_empty),
                style = MaterialTheme.typography.titleMedium
            )
            if (!noMatch) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.arc_archive_empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
