package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevPageSourceScreen(
    activeTab: BrowserTab,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var isLoading by remember { mutableStateOf(false) }
    var truncatedSource by remember { mutableStateOf<DeveloperModeTools.TruncatedSource?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val lines = remember(truncatedSource) {
        truncatedSource?.content?.lines() ?: emptyList()
    }

    val matchingLineIndices = remember(lines, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) {
            emptyList()
        } else {
            lines.mapIndexedNotNull { index, line ->
                if (line.contains(q, ignoreCase = true)) index else null
            }
        }
    }

    LaunchedEffect(matchingLineIndices) {
        activeMatchIdx = 0
        if (matchingLineIndices.isNotEmpty()) {
            listState.scrollToItem(matchingLineIndices[0])
        }
    }

    LaunchedEffect(activeTab.id, activeTab.url) {
        if (activeTab.isNewTab || activeTab.url.isBlank()) {
            truncatedSource = null
            isLoading = false
        } else {
            isLoading = true
            val html = withContext(Dispatchers.IO) {
                fetchPageSourceHtml(activeTab.url, activeTab.isDesktopSite)
            }
            truncatedSource = DeveloperModeTools.truncateSource(html)
            isLoading = false
        }
    }

    val copiedMsg = stringResource(R.string.dev_page_source_copied)

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = stringResource(R.string.dev_row_page_source_title),
                onBack = onBack,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.dev_action_copy_all),
                        onClick = {
                            val text = truncatedSource?.content.orEmpty()
                            if (text.isNotEmpty()) {
                                copyTextToClipboard(context, "page_source", text)
                                onShowSnackbar(copiedMsg)
                            }
                        },
                        enabled = !truncatedSource?.content.isNullOrEmpty(),
                        modifier = Modifier.testTag("dev_page_source_copy_all")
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
            when {
                activeTab.isNewTab -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(R.string.dev_page_source_empty_ntp),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                isLoading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.dev_page_source_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                else -> {
                    // Search bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(stringResource(R.string.dev_page_source_search_hint)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = stringResource(R.string.dev_page_source_search_hint)
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { searchQuery = "" }) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = stringResource(R.string.cd_clear)
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dev_page_source_search_input")
                        )
                        if (searchQuery.isNotBlank()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (matchingLineIndices.isEmpty()) {
                                    "0/0"
                                } else {
                                    "${activeMatchIdx + 1}/${matchingLineIndices.size}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        activeMatchIdx =
                                            (activeMatchIdx - 1 + matchingLineIndices.size) % matchingLineIndices.size
                                        scope.launch {
                                            listState.animateScrollToItem(matchingLineIndices[activeMatchIdx])
                                        }
                                    }
                                },
                                enabled = matchingLineIndices.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.dev_page_source_prev_match)
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (matchingLineIndices.isNotEmpty()) {
                                        activeMatchIdx = (activeMatchIdx + 1) % matchingLineIndices.size
                                        scope.launch {
                                            listState.animateScrollToItem(matchingLineIndices[activeMatchIdx])
                                        }
                                    }
                                },
                                enabled = matchingLineIndices.isNotEmpty()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.dev_page_source_next_match)
                                )
                            }
                        }
                    }

                    // Truncation notice banner if > 200 KB
                    val src = truncatedSource
                    if (src != null && src.isTruncated) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.dev_page_source_truncated_banner_fmt,
                                    src.displayedSizeKb,
                                    src.originalSizeKb
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Monospace line-by-line virtualized reader
                    SelectionContainer {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp)
                        ) {
                            itemsIndexed(lines) { idx, line ->
                                val isMatch = searchQuery.isNotBlank() &&
                                    line.contains(searchQuery.trim(), ignoreCase = true)
                                val isCurrentMatch = matchingLineIndices.getOrNull(activeMatchIdx) == idx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(
                                            when {
                                                isCurrentMatch -> MaterialTheme.colorScheme.primaryContainer
                                                isMatch -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                                                else -> Color.Transparent
                                            }
                                        )
                                        .padding(vertical = 2.dp, horizontal = 4.dp)
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.5.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.width(42.dp)
                                    )
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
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

private fun fetchPageSourceHtml(url: String, isDesktop: Boolean): String {
    val trimmed = url.trim()
    if (!trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true)
    ) {
        return "<!-- Page source inspection is available for http:// and https:// URLs. Current URL: $trimmed -->"
    }
    return runCatching {
        val conn = (URL(trimmed).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", GeckoEngineController.buildGeckoUserAgent(isDesktop))
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val maxBytes = 512 * 1024
            val buffer = ByteArray(16 * 1024)
            val out = java.io.ByteArrayOutputStream()
            stream.use { input ->
                var total = 0
                while (total < maxBytes) {
                    val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                    if (read <= 0) break
                    out.write(buffer, 0, read)
                    total += read
                }
            }
            out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }.getOrElse { err ->
        "<!-- Unable to fetch page source for $trimmed: ${err.message ?: err.javaClass.simpleName} -->"
    }
}

