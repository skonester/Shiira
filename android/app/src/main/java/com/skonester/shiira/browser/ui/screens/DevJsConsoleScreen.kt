package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor

private enum class ConsoleFilter { ALL, LOG, WARN, ERROR }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevJsConsoleScreen(
    activeTab: BrowserTab,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    onBack: () -> Unit,
    onEvaluateSnippet: (String) -> Unit,
    onClearConsole: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    var filter by remember { mutableStateOf(ConsoleFilter.ALL) }
    var inputCode by remember { mutableStateOf("") }

    val filteredEntries = remember(consoleEntries, filter, activeTab.id) {
        val tabEntries = consoleEntries.filter { it.tabId == activeTab.id }
        when (filter) {
            ConsoleFilter.ALL -> tabEntries
            ConsoleFilter.LOG -> tabEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.LOG }
            ConsoleFilter.WARN -> tabEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.WARN }
            ConsoleFilter.ERROR -> tabEntries.filter { it.level == DeveloperModeTools.ConsoleLevel.ERROR }
        }
    }

    val copiedAllMsg = stringResource(R.string.dev_console_copied_all)
    val clearedMsg = stringResource(R.string.dev_console_cleared)

    fun copyAll() {
        val text = filteredEntries.joinToString("\n") { entry ->
            val ts = DeveloperModeTools.formatTimestamp(entry.timestampMs)
            val src = if (entry.sourceId.isNotBlank()) " (${entry.sourceId}:${entry.lineNumber})" else ""
            "[$ts] [${entry.level.badgeLabel}] ${entry.message}$src"
        }
        copyTextToClipboard(context, "console_log", text)
        onShowSnackbar(copiedAllMsg)
    }

    fun runInput() {
        val snippet = inputCode.trim()
        if (snippet.isNotEmpty()) {
            onEvaluateSnippet(snippet)
            inputCode = ""
        }
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = "JS console",
                onBack = onBack,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.dev_action_copy_all),
                        onClick = { copyAll() },
                        enabled = filteredEntries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_console_copy_all")
                    )
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.dev_action_clear),
                        onClick = {
                            onClearConsole()
                            onShowSnackbar(clearedMsg)
                        },
                        enabled = consoleEntries.isNotEmpty(),
                        modifier = Modifier.testTag("dev_console_clear"),
                        pastel = com.skonester.shiira.browser.ui.components.ShiiraPastelPalette.Rose
                    )
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding)
        ) {
            // Active page subtitle + Filter chips
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Text(
                    text = if (activeTab.isNewTab) {
                        stringResource(R.string.dev_console_no_active_page)
                    } else {
                        stringResource(
                            R.string.dev_console_active_tab_fmt,
                            UrlUtils.extractDisplayHost(activeTab.url).ifBlank { activeTab.url }
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = filter == ConsoleFilter.ALL,
                        onClick = { filter = ConsoleFilter.ALL },
                        label = { Text(stringResource(R.string.dev_filter_all)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.LOG,
                        onClick = { filter = ConsoleFilter.LOG },
                        label = { Text(stringResource(R.string.dev_filter_log)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.WARN,
                        onClick = { filter = ConsoleFilter.WARN },
                        label = { Text(stringResource(R.string.dev_filter_warn)) }
                    )
                    FilterChip(
                        selected = filter == ConsoleFilter.ERROR,
                        onClick = { filter = ConsoleFilter.ERROR },
                        label = { Text(stringResource(R.string.dev_filter_errors)) }
                    )
                }
            }

            // Console entries list
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
            ) {
                if (filteredEntries.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.dev_console_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    SelectionContainer {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredEntries, key = { it.id }) { entry ->
                                ConsoleEntryRow(entry = entry)
                            }
                        }
                    }
                }
            }

            // Input bar at bottom
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = inputCode,
                        onValueChange = { inputCode = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.dev_console_input_hint),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp
                        ),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { runInput() }),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dev_console_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { runInput() },
                        enabled = inputCode.isNotBlank(),
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("dev_console_run_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.dev_console_run_cd),
                            tint = if (inputCode.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConsoleEntryRow(entry: DeveloperModeTools.ConsoleEntry) {
    val isError = entry.level == DeveloperModeTools.ConsoleLevel.ERROR
    val isWarn = entry.level == DeveloperModeTools.ConsoleLevel.WARN

    val containerColor = when {
        isError -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
        isWarn -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val badgeBg = when {
        isError -> MaterialTheme.colorScheme.error
        isWarn -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val badgeText = when {
        isError -> MaterialTheme.colorScheme.onError
        isWarn -> MaterialTheme.colorScheme.onTertiary
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = entry.level.badgeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = badgeText,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                if (entry.sourceId.isNotBlank()) {
                    val shortSource = entry.sourceId.substringAfterLast('/').ifBlank { entry.sourceId }
                    Text(
                        text = "$shortSource:${entry.lineNumber}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = DeveloperModeTools.formatTimestamp(entry.timestampMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = entry.message,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                ),
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
