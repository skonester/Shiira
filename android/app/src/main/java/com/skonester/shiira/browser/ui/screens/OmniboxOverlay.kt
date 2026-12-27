package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcCommand
import com.skonester.shiira.browser.arc.ArcSpace
import com.skonester.shiira.browser.arc.ArchivedTab
import com.skonester.shiira.browser.arc.SiteSearch
import com.skonester.shiira.browser.arc.matchCommands
import com.skonester.shiira.browser.arc.matchSiteSearch
import com.skonester.shiira.browser.arc.matchesWords
import com.skonester.shiira.browser.arc.siteSearchUrl
import com.skonester.shiira.browser.arc.ui.CommandBarContent
import com.skonester.shiira.browser.browser.SearchSuggestionsClient
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.HistoryEntity
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.ui.components.SiteAvatar
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.ChromeLinkBlueDark
import com.skonester.shiira.browser.ui.theme.ChromeLinkBlueLight
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlinx.coroutines.delay

internal sealed interface OmniboxItem {
    val key: String

    data class RecentSearch(val query: String) : OmniboxItem {
        override val key = "search_$query"
    }

    data class SiteMatch(
        val id: String,
        val title: String,
        val url: String,
        val displayUrl: String,
        val accentColor: Long? = null
    ) : OmniboxItem {
        override val key = "site_$id"
    }

    data class OpenTabMatch(val tab: BrowserTab) : OmniboxItem {
        override val key = "tab_${tab.id}"
    }

    data class DirectSearch(val query: String, val isUrl: Boolean) : OmniboxItem {
        override val key = "direct_$query"
    }

    data class LiveSuggestion(val query: String) : OmniboxItem {
        override val key = "live_${query.lowercase()}"
    }

    data class Command(val command: ArcCommand) : OmniboxItem {
        override val key = "command_${command.id}"
    }

    data class SpaceMatch(val space: ArcSpace) : OmniboxItem {
        override val key = "space_${space.id}"
    }

    data class ArchivedMatch(val entry: ArchivedTab) : OmniboxItem {
        override val key = "archived_${entry.id}"
    }

    /** Offers to search inside the site that was typed. */
    data class SearchSite(val site: SiteSearch) : OmniboxItem {
        override val key = "site_search_${site.keyword}"
    }
}

/**
 * Pixel-accurate clone of modern Chrome Android Omnibox Overlay:
 * - Top pill search bar with [+] / matching site favicon, inline highlighted autocomplete suffix,
 *   and right-side [X] (when typing) and [Mic] (always visible when empty or has text).
 * - Material 3 Expressive segmented card suggestion list (20dp outer / 4dp inner corners, 2dp gap).
 */
@Composable
fun OmniboxOverlay(
    activeTab: BrowserTab,
    openTabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    shortcuts: List<ShortcutEntity>,
    recentSearches: List<String>,
    settings: BrowserSettings,
    onDismiss: () -> Unit,
    onSubmitUrl: (String) -> Unit,
    onVoiceSearchClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onSwitchToTab: (String) -> Unit,
    onShareCurrentUrl: () -> Unit,
    onCopyCurrentUrl: () -> Unit,
    onSelectSearchEngine: (com.skonester.shiira.browser.data.SearchEngine) -> Unit = {},
    isCommandBar: Boolean = false,
    commandBar: CommandBarContent = CommandBarContent()
) {
    var searchingSite by remember { mutableStateOf<SiteSearch?>(null) }
    BackHandler { if (searchingSite != null) searchingSite = null else onDismiss() }

    val initialText = if (activeTab.isNewTab || isCommandBar) "" else activeTab.url
    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(
                text = initialText,
                selection = TextRange(0, initialText.length)
            )
        )
    }
    // Suppress inline autocomplete whenever the user backspaces, deletes, moves the cursor,
    // adds a space, or edits an existing URL so autocomplete never traps or overrides input.
    var suppressInlineAutocomplete by remember { mutableStateOf(initialText.isNotEmpty()) }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    val rawText = fieldValue.text
    val query = rawText.trim()
    val isDark = LocalIsDarkBrowserTheme.current
    val linkBlue = if (isDark) ChromeLinkBlueDark else ChromeLinkBlueLight

    // Build unified site candidates from shortcuts, bookmarks, and history for rich inline autocomplete
    val allSiteCandidates = remember(shortcuts, bookmarks, history) {
        buildList {
            shortcuts.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "sc_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = it.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/'),
                        accentColor = it.accentColor
                    )
                )
            }
            bookmarks.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "bm_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = it.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
                    )
                )
            }
            history.distinctBy { it.url }.forEach {
                add(
                    OmniboxItem.SiteMatch(
                        id = "hi_${it.id}",
                        title = it.title,
                        url = it.url,
                        displayUrl = it.url.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
                    )
                )
            }
        }.distinctBy { it.displayUrl.lowercase() }
    }

    // Inline Chrome-style domain autocomplete: only active while typing forward at the end of input
    val canShowInlineAutocomplete = searchingSite == null &&
        !suppressInlineAutocomplete &&
        rawText.length >= 2 &&
        !rawText.contains(' ') &&
        !rawText.startsWith("http", ignoreCase = true) &&
        fieldValue.selection.collapsed &&
        fieldValue.selection.end == rawText.length

    val inlineAutocomplete = remember(rawText, canShowInlineAutocomplete, allSiteCandidates) {
        if (!canShowInlineAutocomplete) {
            null
        } else {
            allSiteCandidates.firstOrNull {
                it.displayUrl.startsWith(rawText, ignoreCase = true) && it.displayUrl.length > rawText.length
            }
        }
    }

    var liveSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(query, settings.searchEngine, settings.searchSuggestionsEnabled, activeTab.isIncognito, searchingSite) {
        if (searchingSite != null || !SearchSuggestionsClient.shouldFetchSuggestions(
                query = query,
                searchEngine = settings.searchEngine,
                suggestionsEnabled = settings.searchSuggestionsEnabled,
                isIncognito = activeTab.isIncognito
            )
        ) {
            liveSuggestions = emptyList()
            return@LaunchedEffect
        }
        delay(220L)
        liveSuggestions = SearchSuggestionsClient.fetchSuggestions(
            query = query,
            engine = settings.searchEngine,
            maxResults = 5
        )
    }

    val suggestions = remember(
        query,
        openTabs,
        activeTab.id,
        recentSearches,
        allSiteCandidates,
        inlineAutocomplete,
        liveSuggestions,
        searchingSite,
        isCommandBar,
        commandBar
    ) {
        // Commands, Spaces and archived tabs that match. The command bar puts them first; the
        // address bar keeps search suggestions first.
        val arcMatches = if (query.isEmpty() || searchingSite != null) emptyList() else buildList<OmniboxItem> {
            commandBar.spaces.filter { matchesWords(query, it.title) }.take(3).forEach { add(OmniboxItem.SpaceMatch(it)) }
            matchCommands(commandBar.commands, query, limit = if (isCommandBar) 4 else 2).forEach { add(OmniboxItem.Command(it)) }
            if (query.length >= 2) {
                commandBar.archive.filter { matchesWords(query, it.title, it.url) }
                    .take(if (isCommandBar) 3 else 2).forEach { add(OmniboxItem.ArchivedMatch(it)) }
            }
        }
        buildList<OmniboxItem> {
            if (searchingSite != null) return@buildList
            if (query.isEmpty()) {
                if (isCommandBar) commandBar.commands.take(4).forEach { add(OmniboxItem.Command(it)) }
                recentSearches.take(6).forEach { add(OmniboxItem.RecentSearch(it)) }
                allSiteCandidates.take(6).forEach { add(it) }
            } else {
                inlineAutocomplete?.let { add(it) }

                val isLikelyUrl = query.contains('.') && !query.contains(' ')
                // Keep direct search/navigation for the user's exact typed text right at hand
                add(OmniboxItem.DirectSearch(query = query, isUrl = isLikelyUrl))

                openTabs.filter {
                    it.id != activeTab.id && !it.isNewTab &&
                        (it.title.contains(query, ignoreCase = true) || it.url.contains(query, ignoreCase = true))
                }.take(2).forEach { add(OmniboxItem.OpenTabMatch(it)) }

                matchSiteSearch(query)?.let { add(OmniboxItem.SearchSite(it)) }
                if (isCommandBar) addAll(arcMatches)

                val shownQueries = mutableSetOf(query.lowercase())
                recentSearches
                    .filter { it.contains(query, ignoreCase = true) && !it.equals(query, ignoreCase = true) }
                    .take(3)
                    .forEach {
                        if (shownQueries.add(it.lowercase())) {
                            add(OmniboxItem.RecentSearch(it))
                        }
                    }

                if (!isLikelyUrl) {
                    liveSuggestions.forEach { suggestion ->
                        if (shownQueries.add(suggestion.lowercase())) {
                            add(OmniboxItem.LiveSuggestion(suggestion))
                        }
                    }
                }

                if (!isCommandBar) addAll(arcMatches)

                allSiteCandidates.filter {
                    it.key != inlineAutocomplete?.key &&
                        (it.title.contains(query, ignoreCase = true) || it.displayUrl.contains(query, ignoreCase = true))
                }.take(6).forEach { add(it) }
            }
        }
    }

    Surface(
        color = expressiveCanvasColor(),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Top Rounded Pill Omnibox Bar
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .height(50.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val site = searchingSite
                    if (site != null) {
                        SiteSearchChip(site) { searchingSite = null }
                    } else if (inlineAutocomplete != null) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            SiteAvatar(
                                title = inlineAutocomplete.title,
                                url = inlineAutocomplete.url,
                                accentColor = inlineAutocomplete.accentColor,
                                size = 26.dp
                            )
                        }
                    } else {
                        com.skonester.shiira.browser.ui.components.QuickSearchEngineBadgePicker(
                            currentEngine = settings.searchEngine,
                            onSelectEngine = onSelectSearchEngine,
                            isIncognito = activeTab.isIncognito,
                            testTag = "omnibox_search_engine_picker"
                        )
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (inlineAutocomplete != null) {
                            val suffix = inlineAutocomplete.displayUrl.substring(rawText.length)
                            Text(
                                text = buildAnnotatedString {
                                    withStyle(SpanStyle(color = Color.Transparent)) {
                                        append(rawText)
                                    }
                                    withStyle(
                                        SpanStyle(
                                            color = MaterialTheme.colorScheme.onSurface,
                                            background = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                        )
                                    ) {
                                        append(suffix)
                                    }
                                },
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Clip
                            )
                        }

                        BasicTextField(
                            value = fieldValue,
                            onValueChange = { next ->
                                val prevText = fieldValue.text
                                val nextText = next.text
                                val isDeleting = nextText.length < prevText.length
                                val isCursorMovedOnly = nextText == prevText && next.selection != fieldValue.selection
                                val isTypingForwardAtEnd = nextText.length > prevText.length &&
                                    next.selection.collapsed &&
                                    next.selection.end == nextText.length &&
                                    !nextText.contains(' ')
                                val wasShowingAutocomplete = inlineAutocomplete != null

                                if (isDeleting && wasShowingAutocomplete &&
                                    nextText.length == prevText.length - 1 &&
                                    prevText.startsWith(nextText) &&
                                    next.composition == null
                                ) {
                                    // First backspace removes only the highlighted autocomplete suffix,
                                    // preserving the user's exact typed text (matching Chrome Android).
                                    suppressInlineAutocomplete = true
                                    fieldValue = fieldValue.copy(selection = TextRange(prevText.length))
                                } else {
                                    suppressInlineAutocomplete = when {
                                        isDeleting -> true
                                        isCursorMovedOnly -> true
                                        nextText.isEmpty() -> false
                                        nextText.contains(' ') -> true
                                        isTypingForwardAtEnd -> false
                                        else -> true
                                    }
                                    fieldValue = next
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 16.5.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    val site = searchingSite
                                    val target = when {
                                        query.isBlank() -> ""
                                        site != null -> siteSearchUrl(site, query, settings.sciraScope)
                                        else -> inlineAutocomplete?.url ?: query
                                    }
                                    if (target.isNotBlank()) onSubmitUrl(target)
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .onPreviewKeyEvent { event ->
                                    // Tab and Backspace work as on the desktop when a keyboard is attached.
                                    if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                                    val match = if (searchingSite == null) matchSiteSearch(query) else null
                                    when {
                                        event.key == Key.Tab && match != null -> {
                                            searchingSite = match
                                            fieldValue = TextFieldValue("")
                                            true
                                        }
                                        event.key == Key.Backspace && searchingSite != null && fieldValue.text.isEmpty() -> {
                                            searchingSite = null
                                            true
                                        }
                                        else -> false
                                    }
                                }
                                .testTag("omnibox_text_input"),
                            decorationBox = { inner ->
                                if (fieldValue.text.isEmpty()) {
                                    val site = searchingSite
                                    Text(
                                        text = when {
                                            site != null -> stringResource(R.string.arc_search_site_fmt, site.name)
                                            isCommandBar -> stringResource(R.string.arc_command_placeholder)
                                            else -> stringResource(
                                                R.string.omnibox_search_or_type_url_fmt,
                                                settings.searchEngine.displayName
                                            )
                                        },
                                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.5.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        )
                    }

                    if (fieldValue.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                suppressInlineAutocomplete = false
                                fieldValue = TextFieldValue("")
                            },
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("omnibox_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_clear),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // Microphone is visible whether the field is empty or has text
                    IconButton(
                        onClick = onVoiceSearchClick,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("omnibox_voice_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Mic,
                            contentDescription = stringResource(R.string.cd_voice_search),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (!activeTab.isNewTab && !isCommandBar && searchingSite == null) {
                    item(key = "current_page_card") {
                        OmniboxCurrentPageQuickCard(
                            activeTab = activeTab,
                            linkBlue = linkBlue,
                            onShareCurrentUrl = onShareCurrentUrl,
                            onCopyCurrentUrl = onCopyCurrentUrl,
                            onEditUrl = {
                                suppressInlineAutocomplete = true
                                fieldValue = TextFieldValue(
                                    text = activeTab.url,
                                    selection = TextRange(activeTab.url.length)
                                )
                            }
                        )
                    }
                }

                itemsIndexed(suggestions, key = { _, item -> item.key }) { index, item ->
                    OmniboxSuggestionItemCard(
                        index = index,
                        totalCount = suggestions.size,
                        item = item,
                        query = query,
                        linkBlue = linkBlue,
                        searchEngineName = settings.searchEngine.displayName,
                        onSubmitUrl = onSubmitUrl,
                        onSwitchToTab = onSwitchToTab,
                        onInsertText = { inserted ->
                            suppressInlineAutocomplete = true
                            fieldValue = TextFieldValue(inserted, TextRange(inserted.length))
                        },
                        onFocusSpace = commandBar.onFocusSpace,
                        onRestoreArchived = commandBar.onRestoreArchived,
                        onSearchSite = { site ->
                            searchingSite = site
                            suppressInlineAutocomplete = false
                            fieldValue = TextFieldValue("")
                        }
                    )
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }
}
