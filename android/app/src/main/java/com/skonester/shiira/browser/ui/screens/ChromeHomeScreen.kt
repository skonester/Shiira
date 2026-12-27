package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.DiscoverFeedState
import com.skonester.shiira.browser.data.SearchBarPosition
import com.skonester.shiira.browser.data.SciraScope
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.DiscoverArticleCard
import com.skonester.shiira.browser.ui.components.DiscoverEmptyErrorCard
import com.skonester.shiira.browser.ui.components.DiscoverLoadingPlaceholderCard
import com.skonester.shiira.browser.ui.components.DiscoverPullMoreFooterCard
import com.skonester.shiira.browser.ui.components.DiscoverSectionHeader
import com.skonester.shiira.browser.ui.components.HomeReportFeedbackCard
import com.skonester.shiira.browser.ui.components.desktopMouseDragAndWheelScroll
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Shiira Home / New Tab Page:
 * 1. Top Header Bar (`HomeTopStatusBar`)
 * 2. Brand Header ("Shiira" + "Quiet by default")
 * 3. Unified Search Pill (`SearchPill`) either below the Brand Header (`SearchBarPosition.TOP`, default)
 *    or pinned at the bottom (`SearchBarPosition.BOTTOM`), configurable in Settings -> Homepage
 * 4. Two-part Quick Shortcuts:
 *    - Part 1: Website Shortcuts Dock Card (6 per row)
 *    - Part 2: Bookmarks Dock Card (6 per row)
 * 5. Shiira Apps / Services Dock Card (controlled by `settings.showNtpShiiraServices`)
 * 6. Quick Access Dock Card (`HomeReportFeedbackCard`)
 * 7. Daily Discover News Section (`DiscoverSectionHeader` + cached news + "Pull More to refresh")
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ChromeHomeScreen(
    isIncognito: Boolean,
    settings: BrowserSettings,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity> = emptyList(),
    topSystemBarPadding: Dp = 0.dp,
    topHeaderBar: (@Composable () -> Unit)? = null,
    onSearchClick: () -> Unit,
    onVoiceSearchClick: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onAddShortcut: (title: String, url: String) -> Unit,
    onUpdateShortcut: (ShortcutEntity) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onReorderShortcuts: (List<ShortcutEntity>) -> Unit = {},
    onToggleIncognitoBlockThirdParty: (Boolean) -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onSelectSearchEngine: (SearchEngine) -> Unit = {},
    onSelectSciraScope: (SciraScope) -> Unit = {},
    onCustomizeHomeClick: () -> Unit = {},
    onOpenBugReport: () -> Unit = {},
    onOpenFeatureFeedback: () -> Unit = {},
    onOpenBrowserAlerts: () -> Unit = {},
    hasUnreadBrowserAlerts: Boolean = false,
    onOpenCommunity: () -> Unit = {},
    discoverState: DiscoverFeedState = DiscoverFeedState(),
    onHydrateDiscoverCache: () -> Unit = {},
    onDiscoverVisible: () -> Unit = {},
    onRefreshDiscoverMore: (Boolean) -> Unit = {},
    onOpenHelpSupport: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val dark = LocalIsDarkBrowserTheme.current
    val background = if (isIncognito) {
        com.skonester.shiira.browser.ui.theme.IncognitoBackground
    } else {
        com.skonester.shiira.browser.ui.components.expressiveCanvasColor()
    }
    val ambientPrimaryContainer = MaterialTheme.colorScheme.primaryContainer
    val ambientTertiaryContainer = MaterialTheme.colorScheme.tertiaryContainer
    val searchAtTop = settings.searchBarPosition == SearchBarPosition.TOP
    val showDiscoverSection = !isIncognito && settings.showNtpDiscover
    val hasTopDockSection = settings.showNtpShortcuts || settings.showNtpBookmarks

    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var editingShortcut by remember { mutableStateOf<ShortcutEntity?>(null) }

    val listState = rememberLazyListState()
    val canScrollDown by remember {
        derivedStateOf { listState.canScrollForward }
    }

    // Exact index where the Discover section starts so "Pull More to refresh" scrolls
    // back cleanly to the Discover header instead of jumping to the very top of Home.
    val discoverStartIndex = remember(topHeaderBar != null, searchAtTop, isIncognito, hasTopDockSection) {
        var idx = 0
        idx += 1 // ntp_top_bar or ntp_top_spacer
        idx += 1 // ntp_wordmark
        if (searchAtTop) idx += 1 // ntp_top_search_bar
        if (!isIncognito) {
            if (hasTopDockSection) idx += 1 // ntp_quick_actions_and_rows
            // ntp_community_report_box is not shown in Shiira
        }
        idx
    }

    val isSearchPinned by remember(searchAtTop) {
        derivedStateOf {
            searchAtTop && (
                listState.firstVisibleItemIndex > 2 ||
                    (listState.firstVisibleItemIndex == 2 && listState.firstVisibleItemScrollOffset > 0)
                )
        }
    }

    var quickAccessHeightPx by remember { mutableIntStateOf(0) }
    var pinnedSearchHeightPx by remember { mutableIntStateOf(0) }

    // Visibility-gated lazy trigger: Discover only loads over the network once today
    // if the user actually scrolls down to view it.
    val isDiscoverVisible by remember(showDiscoverSection) {
        derivedStateOf {
            if (!showDiscoverSection) return@derivedStateOf false
            listState.layoutInfo.visibleItemsInfo.any { info ->
                val key = info.key as? String
                key != null && key.startsWith("ntp_discover_")
            }
        }
    }

    LaunchedEffect(showDiscoverSection) {
        if (showDiscoverSection) {
            onHydrateDiscoverCache()
        }
    }

    LaunchedEffect(isDiscoverVisible) {
        if (isDiscoverVisible) {
            onDiscoverVisible()
        }
    }

    // If the user scrolled past the loading placeholder while waiting for initial articles,
    // keep them cleanly anchored at the Discover header when the articles arrive so LazyColumn
    // never jumps unpredictably when the loading item key is replaced.
    var prevArticleCount by remember { mutableIntStateOf(discoverState.articles.size) }
    LaunchedEffect(discoverState.articles.size) {
        val hadZeroNowLoaded = prevArticleCount == 0 && discoverState.articles.isNotEmpty()
        prevArticleCount = discoverState.articles.size
        if (hadZeroNowLoaded && showDiscoverSection && listState.firstVisibleItemIndex > discoverStartIndex) {
            kotlinx.coroutines.yield()
            val quickAccessIdx = (discoverStartIndex - 1).coerceAtLeast(0)
            if (searchAtTop && quickAccessHeightPx > pinnedSearchHeightPx && pinnedSearchHeightPx > 0) {
                listState.scrollToItem(
                    index = quickAccessIdx,
                    scrollOffset = quickAccessHeightPx - pinnedSearchHeightPx
                )
            } else {
                listState.scrollToItem(index = discoverStartIndex, scrollOffset = 0)
            }
        }
    }

    var lastHandledScrollNonce by remember { mutableIntStateOf(discoverState.refreshScrollNonce) }
    LaunchedEffect(discoverState.refreshScrollNonce) {
        if (discoverState.refreshScrollNonce > lastHandledScrollNonce) {
            lastHandledScrollNonce = discoverState.refreshScrollNonce
            if (showDiscoverSection) {
                kotlinx.coroutines.yield()
                val quickAccessIdx = (discoverStartIndex - 1).coerceAtLeast(0)
                if (searchAtTop && quickAccessHeightPx > pinnedSearchHeightPx && pinnedSearchHeightPx > 0) {
                    listState.animateScrollToItem(
                        index = quickAccessIdx,
                        scrollOffset = quickAccessHeightPx - pinnedSearchHeightPx
                    )
                } else {
                    listState.animateScrollToItem(index = discoverStartIndex, scrollOffset = 0)
                }
            }
        }
    }

    val density = LocalDensity.current
    val pullMoreThresholdPx = with(density) { 128.dp.toPx() }
    var pullMoreOffsetPx by remember { mutableFloatStateOf(0f) }
    val pullMoreProgress by remember {
        derivedStateOf { (pullMoreOffsetPx / pullMoreThresholdPx).coerceIn(0f, 1f) }
    }

    val discoverNestedScroll = remember(showDiscoverSection, discoverState.isRefreshingMore, pullMoreThresholdPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!showDiscoverSection) return Offset.Zero
                if (source != NestedScrollSource.UserInput) {
                    if (pullMoreOffsetPx != 0f) pullMoreOffsetPx = 0f
                    return Offset.Zero
                }
                if (pullMoreOffsetPx > 0f && available.y > 0f) {
                    val consumed = minOf(pullMoreOffsetPx, available.y)
                    pullMoreOffsetPx -= consumed
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!showDiscoverSection || discoverState.isRefreshingMore || source != NestedScrollSource.UserInput) {
                    return Offset.Zero
                }
                // Only engage Pull-More when the list is ALREADY resting at the bottom (consumed.y == 0f),
                // never on the same downward swipe that just scrolled into the bottom.
                if (!listState.canScrollForward &&
                    consumed.y == 0f &&
                    available.y < -1f &&
                    isDiscoverVisible
                ) {
                    val delta = (-available.y) * 0.45f
                    pullMoreOffsetPx = (pullMoreOffsetPx + delta).coerceIn(0f, pullMoreThresholdPx * 1.2f)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (showDiscoverSection &&
                    pullMoreOffsetPx >= pullMoreThresholdPx &&
                    available.y <= 100f &&
                    !discoverState.isRefreshingMore
                ) {
                    pullMoreOffsetPx = 0f
                    onRefreshDiscoverMore(true)
                } else {
                    pullMoreOffsetPx = 0f
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                pullMoreOffsetPx = 0f
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(background)
            .drawBehind {
                if (!isIncognito) {
                    drawAmbientSettingsCanvas(
                        isDark = dark,
                        primaryPastel = ShiiraPastelPalette.Purple,
                        includeTopGradientWash = true,
                        accentContainerColor = ambientPrimaryContainer,
                        accentCompanionColor = ambientTertiaryContainer
                    )
                }
            }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val discoverColumns = when {
                maxWidth >= 1120.dp -> 4
                maxWidth >= 820.dp -> 3
                maxWidth >= 560.dp -> 2
                else -> 1
            }
            val discoverRows = remember(discoverState.articles, discoverColumns) {
                if (discoverColumns <= 1) emptyList() else discoverState.articles.chunked(discoverColumns)
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .desktopMouseDragAndWheelScroll(listState)
                    .nestedScroll(discoverNestedScroll)
                    .stepScrollSound()
                    .testTag("ntp_feed_lazy_column"),
                contentPadding = PaddingValues(bottom = 12.dp),
            ) {
                if (topHeaderBar != null) {
                    item(key = "ntp_top_bar", contentType = "top_bar") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topSystemBarPadding)
                        ) {
                            topHeaderBar()
                        }
                    }
                } else {
                    item(key = "ntp_top_spacer", contentType = "spacer") {
                        Spacer(Modifier.height(topSystemBarPadding + 16.dp))
                    }
                }

                item(key = "ntp_wordmark", contentType = "wordmark") {
                    Wordmark(
                        isIncognito = isIncognito,
                        currentSearchEngine = settings.searchEngine,
                        onSelectSearchEngine = onSelectSearchEngine,
                        onVoiceSearchClick = onVoiceSearchClick
                    )
                }

                if (searchAtTop) {
                    item(key = "ntp_top_search_bar", contentType = "search_bar") {
                        // The chips stay in this item because isSearchPinned and
                        // discoverStartIndex count the items above the page content.
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp, bottom = 4.dp)
                                    .alpha(if (isSearchPinned) 0f else 1f)
                                    .testTag("ntp_top_search_bar_container")
                            ) {
                                SearchPill(
                                    isIncognito = isIncognito,
                                    currentSearchEngine = settings.searchEngine,
                                    onSelectSearchEngine = onSelectSearchEngine,
                                    onSearchClick = onSearchClick,
                                    onVoiceSearchClick = onVoiceSearchClick,
                                )
                            }
                            HomeSearchEngineChips(
                                selectedEngine = settings.searchEngine,
                                sciraScope = settings.sciraScope,
                                isIncognito = isIncognito,
                                onSelectEngine = onSelectSearchEngine,
                                onSelectSciraScope = onSelectSciraScope
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }
                }

            if (isIncognito) {
                item(key = "ntp_incognito_card") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(6.dp))
                        IncognitoCard(
                            blockThirdParty = settings.thirdPartyCookiePolicy != ThirdPartyCookiePolicy.ALLOW,
                            onToggle = onToggleIncognitoBlockThirdParty,
                        )
                    }
                }
                return@LazyColumn
            }

            if (hasTopDockSection) {
                item(key = "ntp_quick_actions_and_rows") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Spacer(Modifier.height(4.dp))

                        if (settings.showNtpShortcuts) {
                            HomeCardSectionHeader(
                                title = stringResource(R.string.home_shortcuts_section),
                                actionLabel = stringResource(R.string.home_add_shortcut_action),
                                onActionClick = { showAddShortcutDialog = true },
                                headerTestTag = "ntp_shortcuts_section_header",
                                actionTestTag = "ntp_shortcuts_add_action"
                            )
                            HomeShortcutsDockCard(
                                shortcuts = shortcuts,
                                onOpenUrl = onOpenUrl,
                                onOpenService = onOpenService,
                                onAddClick = { showAddShortcutDialog = true },
                                onEditShortcut = { editingShortcut = it },
                                onDeleteShortcut = onDeleteShortcut,
                                onReorderShortcuts = onReorderShortcuts
                            )
                            Spacer(Modifier.height(14.dp))
                        }

                        if (settings.showNtpBookmarks) {
                            HomeCardSectionHeader(
                                title = stringResource(R.string.home_bookmarks_section),
                                actionLabel = stringResource(R.string.see_all),
                                onActionClick = onOpenBookmarks,
                                headerTestTag = "ntp_bookmarks_section_header",
                                actionTestTag = "ntp_bookmarks_see_all"
                            )
                            HomeBookmarksDockCard(
                                bookmarks = bookmarks,
                                onOpenUrl = onOpenUrl
                            )
                            Spacer(Modifier.height(14.dp))
                        }

                    }
                }
            }

            // Shiira: the Bansify report/feedback card is not shown.

            if (showDiscoverSection) {
                item(key = "ntp_discover_header", contentType = "discover_header") {
                    DiscoverSectionHeader(
                        isRefreshing = discoverState.isRefreshingMore,
                        onRefreshClick = { onRefreshDiscoverMore(false) }
                    )
                }

                when {
                    discoverState.isLoading && discoverState.articles.isEmpty() -> {
                        item(key = "ntp_discover_loading", contentType = "discover_skeleton") {
                            if (discoverColumns == 1) {
                                DiscoverLoadingPlaceholderCard()
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    repeat(discoverColumns) {
                                        DiscoverLoadingPlaceholderCard(
                                            modifier = Modifier.weight(1f),
                                            applyOuterPadding = false,
                                            compactDesktop = true
                                        )
                                    }
                                }
                            }
                        }
                    }

                    discoverState.articles.isEmpty() && discoverState.errorMessage != null -> {
                        item(key = "ntp_discover_error", contentType = "discover_error") {
                            DiscoverEmptyErrorCard(
                                message = discoverState.errorMessage,
                                onRetry = { onRefreshDiscoverMore(false) }
                            )
                        }
                    }

                    discoverState.articles.isNotEmpty() -> {
                        if (discoverColumns == 1) {
                            items(
                                items = discoverState.articles,
                                key = { article -> "ntp_discover_article_${article.id}" },
                                contentType = { "discover_article" }
                            ) { article ->
                                DiscoverArticleCard(
                                    article = article,
                                    onClick = { onOpenUrl(article.url) }
                                )
                            }
                        } else {
                            items(
                                items = discoverRows,
                                key = { row -> "ntp_discover_row_${row.first().id}" },
                                contentType = { "discover_article_row" }
                            ) { row ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Max)
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    row.forEach { article ->
                                        DiscoverArticleCard(
                                            article = article,
                                            onClick = { onOpenUrl(article.url) },
                                            modifier = Modifier.weight(1f).fillMaxHeight(),
                                            applyOuterPadding = false,
                                            compactDesktop = true
                                        )
                                    }
                                    repeat(discoverColumns - row.size) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        item(key = "ntp_discover_footer", contentType = "discover_footer") {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                DiscoverPullMoreFooterCard(
                                    pullProgress = pullMoreProgress,
                                    isRefreshing = discoverState.isRefreshingMore,
                                    onTriggerRefresh = { onRefreshDiscoverMore(true) }
                                )
                            }
                        }
                    }
                }
            }
            }

            if (isSearchPinned) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(background.copy(alpha = 0.96f))
                        .padding(top = topSystemBarPadding)
                        .onSizeChanged { pinnedSearchHeightPx = it.height }
                        .testTag("ntp_pinned_search_bar_container")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 6.dp)
                    ) {
                        SearchPill(
                            isIncognito = isIncognito,
                            currentSearchEngine = settings.searchEngine,
                            onSelectSearchEngine = onSelectSearchEngine,
                            onSearchClick = onSearchClick,
                            onVoiceSearchClick = onVoiceSearchClick,
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }

        // Bottom-sticky Search Bar when user selects Bottom position in Homepage settings
        if (!searchAtTop) {
            val dockWithBottomToolbar = topHeaderBar == null
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (canScrollDown || dockWithBottomToolbar) background else Color.Transparent)
                    .navigationBarsPadding()
                    .testTag("ntp_bottom_search_bar_container")
            ) {
                if (canScrollDown) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
                HomeSearchEngineChips(
                    selectedEngine = settings.searchEngine,
                    sciraScope = settings.sciraScope,
                    isIncognito = isIncognito,
                    onSelectEngine = onSelectSearchEngine,
                    onSelectSciraScope = onSelectSciraScope
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, bottom = if (topHeaderBar == null) 8.dp else 12.dp)
                ) {
                    SearchPill(
                        isIncognito = isIncognito,
                        currentSearchEngine = settings.searchEngine,
                        onSelectSearchEngine = onSelectSearchEngine,
                        onSearchClick = onSearchClick,
                        onVoiceSearchClick = onVoiceSearchClick,
                    )
                }
            }
        }
    }

    if (showAddShortcutDialog) {
        AddOrEditShortcutDialog(
            initialTitle = "",
            initialUrl = "",
            isEditing = false,
            onDismiss = { showAddShortcutDialog = false },
            onSave = { title, url ->
                onAddShortcut(title, url)
                showAddShortcutDialog = false
            },
            onDelete = null
        )
    }

    editingShortcut?.let { target ->
        AddOrEditShortcutDialog(
            initialTitle = target.title,
            initialUrl = target.url,
            isEditing = true,
            onDismiss = { editingShortcut = null },
            onSave = { title, url ->
                onUpdateShortcut(target.copy(title = title, url = url))
                editingShortcut = null
            },
            onDelete = {
                onDeleteShortcut(target.id)
                editingShortcut = null
            }
        )
    }
}

@Composable
internal fun IncognitoCard(
    blockThirdParty: Boolean,
    onToggle: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(18.dp),
    ) {
        Text(
            text = stringResource(R.string.home_incognito_card_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.home_incognito_card_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.incognito_block_third_party_cookies_title),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = stringResource(R.string.home_incognito_block_cookies_subtitle),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = blockThirdParty, onCheckedChange = onToggle)
        }
    }
}

@Composable
internal fun AddOrEditShortcutDialog(
    initialTitle: String,
    initialUrl: String,
    isEditing: Boolean,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit,
    onDelete: (() -> Unit)?
) {
    var title by remember(initialTitle) { mutableStateOf(initialTitle) }
    var url by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (isEditing) R.string.shortcut_edit_title else R.string.shortcut_add_title
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(stringResource(R.string.field_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(R.string.homepage_url_label)) },
                    placeholder = { Text(stringResource(R.string.placeholder_example_https_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isEditing && onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(text = stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanUrl = url.trim().let {
                        if (it.isNotEmpty() && !it.startsWith("http://") && !it.startsWith("https://")) "https://$it" else it
                    }
                    val cleanTitle = title.trim().ifBlank { cleanUrl.hostLabel() }
                    if (cleanUrl.isNotBlank()) onSave(cleanTitle, cleanUrl)
                },
                enabled = url.isNotBlank()
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
