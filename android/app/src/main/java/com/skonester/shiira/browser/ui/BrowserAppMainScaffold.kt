package com.skonester.shiira.browser.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.*
import com.skonester.shiira.browser.data.AddressBarPosition
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.DownloadEntity
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.HistoryEntity
import com.skonester.shiira.browser.data.ReadingListEntity
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.ui.components.ChromeToolbar
import com.skonester.shiira.browser.ui.components.PasswordFillSuggestionBar
import com.skonester.shiira.browser.ui.components.TabletTabStrip
import com.skonester.shiira.browser.ui.components.ToolbarDownloadChipState
import com.skonester.shiira.browser.ui.screens.ChromeHomeScreen
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun BrowserAppMainScaffold(
    viewModel: BrowserViewModel,
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    tabCountForCurrentMode: Int,
    settings: BrowserSettings,
    accountState: ShiiraAccountState,
    isBookmarked: Boolean,
    findInPage: FindInPageState,
    isBottomAddressBar: Boolean,
    isTabletLayout: Boolean,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    downloadChipState: ToolbarDownloadChipState,
    activeTabFillableCredentials: List<CredentialEntity>,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    downloads: List<DownloadEntity>,
    readingList: List<ReadingListEntity>,
    pageError: PageError?,
    onLaunchVoiceSearch: () -> Unit,
    onOpenReadingMode: () -> Unit = {}
) {
    val context = LocalContext.current
    var dismissedFillKey by remember { mutableStateOf<Pair<String, String>?>(null) }
    var dismissedSimplifiedUrl by remember { mutableStateOf<String?>(null) }

    val activeProfile by viewModel.activeProfile.collectAsState()
    val hasUnreadBrowserAlerts by viewModel.hasUnreadBrowserAlerts.collectAsState()
    val discoverState by viewModel.discoverState.collectAsState()
    val geckoFullscreenTabId =
        com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge.fullscreenTabId.collectAsState().value

    val swipeScope = rememberCoroutineScope()
    val headerDragOffset = remember { Animatable(0f) }
    var viewportWidthPx by remember { mutableFloatStateOf(0f) }
    var isSettlingTabSwipe by remember { mutableStateOf(false) }

    // With more than one Space, a swipe stays in the Space on screen.
    val arcState by viewModel.arcState.collectAsState()
    val split by viewModel.split.collectAsState()
    val splitPartner = split?.partnerIn(tabs, activeTab)
    val sameModeTabs = remember(tabs, activeTab.id, activeTab.isIncognito, arcState) {
        viewModel.tabsForSwiping(activeTab)
    }
    val currentTabIndex = sameModeTabs.indexOfFirst { it.id == activeTab.id }.coerceAtLeast(0)
    val prevTab = if (sameModeTabs.size > 1) {
        sameModeTabs[(currentTabIndex - 1 + sameModeTabs.size) % sameModeTabs.size]
    } else null
    val nextTab = if (sameModeTabs.size > 1) {
        sameModeTabs[(currentTabIndex + 1) % sameModeTabs.size]
    } else null

    LaunchedEffect(activeTab.id) {
        if (!isSettlingTabSwipe && headerDragOffset.value != 0f) {
            headerDragOffset.snapTo(0f)
        }
    }

    val captureActiveTabThumbnail: () -> Unit = {
        if (!activeTab.isNewTab) {
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
                viewModel.onThumbnailCaptured(activeTab.id, bmp)
            }
        }
    }

    val handleHeaderHorizontalDragOffset: (Float) -> Unit = { rawDx ->
        if (!isSettlingTabSwipe) {
            val maxDrag = viewportWidthPx.coerceAtLeast(1f)
            val clamped = rawDx.coerceIn(-maxDrag, maxDrag)
            swipeScope.launch { headerDragOffset.snapTo(clamped) }
        }
    }

    val handleHeaderHorizontalDragEnd: (Float, Float) -> Unit = { totalDx, velocityX ->
        if (!isSettlingTabSwipe) {
            val width = viewportWidthPx.coerceAtLeast(1f)
            val commitByDistance = abs(totalDx) >= width * 0.24f
            val commitByVelocity = abs(velocityX) >= 950f && abs(totalDx) >= width * 0.08f
            val direction = when {
                (commitByDistance || commitByVelocity) && totalDx < 0f && nextTab != null -> 1
                (commitByDistance || commitByVelocity) && totalDx > 0f && prevTab != null -> -1
                else -> 0
            }
            if (direction != 0) {
                isSettlingTabSwipe = true
                captureActiveTabThumbnail()
                swipeScope.launch {
                    val target = if (direction > 0) -width else width
                    headerDragOffset.animateTo(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 155, easing = FastOutSlowInEasing)
                    )
                    viewModel.switchAdjacentTab(direction)
                    headerDragOffset.snapTo(0f)
                    isSettlingTabSwipe = false
                }
            } else {
                swipeScope.launch {
                    headerDragOffset.animateTo(
                        targetValue = 0f,
                        animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
                    )
                }
            }
        }
    }

    val toolbarComposable: @Composable (Boolean) -> Unit = { inScrollableHome ->
        ChromeToolbar(
            activeTab = activeTab,
            tabCount = tabCountForCurrentMode,
            settings = settings,
            accountState = accountState,
            isBookmarked = isBookmarked,
            findInPage = findInPage,
            isBottomPlacement = isBottomAddressBar,
            isTabletTabStripVisible = isTabletLayout,
            overflowMenuExpanded = overflowMenuExpanded,
            onOverflowMenuChange = onOverflowMenuChange,
            onHomeClick = {
                captureActiveTabThumbnail()
                viewModel.navigateHome()
            },
            onAccountClick = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SHIIRA_ACCOUNT))
            },
            onProfileSwitcherClick = {
                viewModel.setProfileSwitcherVisible(true)
            },
            onProfileLongClick = {
                viewModel.setProfileSwitcherVisible(true)
            },
            activeProfile = activeProfile,
            onOmniboxClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
            onVoiceSearchClick = onLaunchVoiceSearch,
            onOpenMailClick = {
                viewModel.openOverlay(BrowserOverlay.Service( com.skonester.shiira.browser.data.ServiceId.MAIL ))
            },
            downloadChipState = downloadChipState,
            onDownloadChipClick = { viewModel.openOverlay(BrowserOverlay.Downloads) },
            onPageInfoClick = { viewModel.setPageInfoVisible(true) },
            onTabSwitcherClick = {
                if (!activeTab.isNewTab) {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(activeTab.id) { bmp ->
                        viewModel.onThumbnailCaptured(activeTab.id, bmp)
                    }
                }
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
            },
            onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
            onNewIncognitoTabClick = { viewModel.createNewTab(isIncognito = true) },
            onCloseActiveTabClick = { viewModel.closeTab(activeTab.id) },
            onAddTabToNewGroupClick = { viewModel.addActiveTabToNewGroup() },
            onSwipeSwitchTab = { direction ->
                captureActiveTabThumbnail()
                viewModel.switchAdjacentTab(direction)
            },
            headerDragOffsetX = headerDragOffset.value,
            translateHeaderContent = !inScrollableHome,
            prevTabPreview = prevTab,
            nextTabPreview = nextTab,
            onHeaderHorizontalDragOffset = handleHeaderHorizontalDragOffset,
            onHeaderHorizontalDragEnd = handleHeaderHorizontalDragEnd,
            onCopyUrl = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
            onPasteAndGo = { input -> viewModel.openUrlInActiveTab(input) },
            onToggleAddressBarPosition = {
                val nextPos = if (isBottomAddressBar) AddressBarPosition.TOP else AddressBarPosition.BOTTOM
                if (activeTab.isNewTab) {
                    viewModel.updateSettings { it.copy(homeToolbarPosition = nextPos) }
                    val message = if (nextPos == AddressBarPosition.BOTTOM) {
                        "Home toolbar moved to bottom"
                    } else {
                        "Home toolbar moved to top"
                    }
                    viewModel.showSnackbar(message)
                } else {
                    viewModel.updateSettings { it.copy(addressBarPosition = nextPos) }
                    val message = if (nextPos == AddressBarPosition.BOTTOM) {
                        "Address bar moved to bottom"
                    } else {
                        "Address bar moved to top"
                    }
                    viewModel.showSnackbar(message)
                }
            },
            onEditUrlClick = {
                val seed = if (activeTab.isNewTab) "" else activeTab.url
                viewModel.openOverlay(BrowserOverlay.Omnibox(seed))
            },
            onShareClick = {
                if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
            },
            onToggleBookmarkClick = { viewModel.toggleBookmarkForActiveTab() },
            onFindQueryChange = { query ->
                viewModel.updateFindQuery(query)
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.findInPage(activeTab.id, query)
            },
            onFindNext = { forward ->
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.findNext(activeTab.id, forward)
            },
            onCloseFindInPage = {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.clearFindMatches(activeTab.id)
                viewModel.setFindInPageActive(false)
            },
            onShieldClick = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.BLOCKING_PERMISSIONS))
            },
            onSelectSearchEngine = { engine ->
                viewModel.updateSettings { it.copy(searchEngine = engine) }
            },
            onExtensionsClick = {
                viewModel.setExtensionsToolbarSheetVisible(true)
            },
            onOpenExtensionsManager = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            onBackClick = {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.goBack(activeTab.id)
            },
            onForwardClick = {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.goForward(activeTab.id)
            },
            onReloadOrStopClick = {
                if (activeTab.isLoading) {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.stopLoading(activeTab.id)
                } else {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                        activeTab.id,
                        fallbackUrl = activeTab.url
                    )
                }
            },
            onReaderModeClick = onOpenReadingMode,
            onToggleDesktopSiteClick = {
                val enabled = viewModel.toggleDesktopSiteForActiveTab()
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            },
            onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
            onOpenBrowserAlerts = {
                viewModel.openOverlay(BrowserOverlay.BrowserAlerts())
            },
            hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
            onOpenSidebar = { viewModel.openOverlay(BrowserOverlay.Sidebar) },
            showSidebarButtonOnPages = arcState.options.sidebarButtonOnPages,
            inScrollableHome = inScrollableHome,
            overflowMenuContent = {}
        )
    }

    val tabletStripComposable: @Composable () -> Unit = {
        TabletTabStrip(
            tabs = tabs,
            activeTab = activeTab,
            onSelectTab = { tabId ->
                if (tabId != activeTab.id) {
                    captureActiveTabThumbnail()
                }
                viewModel.selectTab(tabId)
            },
            onCloseTab = { tabId -> viewModel.closeTab(tabId) },
            onCloseOtherTabs = { keepTabId -> viewModel.closeOtherTabs(keepTabId) },
            onNewTabClick = {
                captureActiveTabThumbnail()
                viewModel.createNewTab(isIncognito = activeTab.isIncognito)
            },
            onReorderTab = { fromTabId, toTabId -> viewModel.reorderTab(fromTabId, toTabId) },
            onOpenTabGroupsGrid = {
                captureActiveTabThumbnail()
                viewModel.openOverlay(BrowserOverlay.TabSwitcher(showIncognito = activeTab.isIncognito))
            }
        )
    }

    val isStandaloneApp by viewModel.isStandaloneWebAppMode.collectAsState()
    val isGeckoFullscreen = geckoFullscreenTabId != null && geckoFullscreenTabId == activeTab.id && !activeTab.isNewTab
    val hideChromeForWebApp = (isStandaloneApp && !activeTab.isNewTab) || isGeckoFullscreen

    val scaffoldBg = when {
        isGeckoFullscreen -> Color.Black
        activeTab.isIncognito -> com.skonester.shiira.browser.ui.theme.IncognitoBackground
        !activeTab.isNewTab && (isBottomAddressBar || hideChromeForWebApp) -> MaterialTheme.colorScheme.surface
        else -> com.skonester.shiira.browser.ui.components.expressiveCanvasColor()
    }

    val topSystemBarInsetHeight = WindowInsets.statusBars
        .union(WindowInsets.displayCutout)
        .asPaddingValues()
        .calculateTopPadding()
        .coerceAtLeast(24.dp)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        containerColor = scaffoldBg,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (!hideChromeForWebApp && isTabletLayout) {
                    tabletStripComposable()
                }
                if (!hideChromeForWebApp && !isBottomAddressBar && !activeTab.isNewTab) {
                    toolbarComposable(false)
                } else if (!isTabletLayout && !activeTab.isNewTab && (isBottomAddressBar || hideChromeForWebApp)) {
                    // Dedicated status-bar + display-cutout shield for webpages (Home extends edge-to-edge behind status bar)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(topSystemBarInsetHeight)
                            .background(scaffoldBg)
                    )
                }
            }
        },
        bottomBar = {
            if (!hideChromeForWebApp && isBottomAddressBar) toolbarComposable(false)
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .navigationBarsPadding()
                .imePadding()
        ) {
            val activeOrigin = remember(activeTab.url) {
                com.skonester.shiira.browser.data.PasswordCrypto.extractOrigin(activeTab.url)
            }
            val currentFillKey = activeTab.id to activeOrigin
            val showPasswordFillSheet = !activeTab.isNewTab &&
                !activeTab.isIncognito &&
                activeTabFillableCredentials.isNotEmpty() &&
                dismissedFillKey != currentFillKey

            if (!activeTab.isNewTab &&
                !isGeckoFullscreen &&
                !activeTab.isLoading &&
                settings.simplifiedViewEnabled &&
                pageError == null &&
                dismissedSimplifiedUrl != activeTab.url &&
                com.skonester.shiira.browser.browser.gecko.GeckoPageHelper.isLikelyReadableArticleUrl(activeTab.url)
            ) {
                com.skonester.shiira.browser.ui.components.SimplifiedViewBanner(
                    onOpenSimplified = {
                        dismissedSimplifiedUrl = activeTab.url
                        onOpenReadingMode()
                    },
                    onDismiss = {
                        dismissedSimplifiedUrl = activeTab.url
                    }
                )
            }

            val dragPx = headerDragOffset.value
            val incomingPeekTab = when {
                dragPx > 0f -> prevTab
                dragPx < 0f -> nextTab
                else -> null
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clipToBounds()
                    .onSizeChanged { viewportWidthPx = it.width.toFloat() }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(dragPx.roundToInt(), 0) }
                ) {
                    if (activeTab.isNewTab) {
                        ChromeHomeScreen(
                        isIncognito = activeTab.isIncognito,
                        settings = settings,
                        shortcuts = shortcuts,
                        bookmarks = bookmarks,
                        topSystemBarPadding = if (!isTabletLayout) topSystemBarInsetHeight else 0.dp,
                        topHeaderBar = if (!isBottomAddressBar) {
                            { toolbarComposable(true) }
                        } else {
                            null
                        },
                        onSearchClick = { viewModel.openOverlay(BrowserOverlay.Omnibox()) },
                        onVoiceSearchClick = onLaunchVoiceSearch,
                        onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                        onAddShortcut = { title, url -> viewModel.addShortcut(title, url) },
                        onUpdateShortcut = { shortcut -> viewModel.updateShortcut(shortcut) },
                        onDeleteShortcut = { id -> viewModel.deleteShortcut(id) },
                        onReorderShortcuts = { ordered -> viewModel.reorderShortcuts(ordered) },
                        onToggleIncognitoBlockThirdParty = { block ->
                            viewModel.toggleIncognitoBlockThirdPartyCookies(block)
                        },
                        onOpenDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
                        onOpenBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
                        onOpenService = { serviceId -> viewModel.openOverlay(BrowserOverlay.Service(serviceId)) },
                        onSelectSearchEngine = { engine ->
                            viewModel.updateSettings { it.copy(searchEngine = engine) }
                        },
                        onSelectSciraScope = { scope ->
                            viewModel.updateSettings { it.copy(sciraScope = scope) }
                        },
                        onCustomizeHomeClick = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.HOMEPAGE,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenBugReport = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.BUG_REPORT,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenFeatureFeedback = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.FEEDBACK,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenBrowserAlerts = {
                            viewModel.openOverlay(BrowserOverlay.BrowserAlerts())
                        },
                        hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                        onOpenCommunity = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.COMMUNITY_CREDITS,
                                    closeOnBack = true
                                )
                            )
                        },
                        discoverState = discoverState,
                        onHydrateDiscoverCache = { viewModel.hydrateDiscoverCacheIfPresent() },
                        onDiscoverVisible = { viewModel.onDiscoverVisible() },
                        onRefreshDiscoverMore = { scrollBack -> viewModel.refreshDiscoverMore(scrollBack) },
                        onOpenHelpSupport = {
                            viewModel.openOverlay(
                                BrowserOverlay.Settings(
                                    subScreen = SettingsSubScreen.HELP_SUPPORT,
                                    closeOnBack = true
                                )
                            )
                        },
                        onOpenSettings = {
                            viewModel.openOverlay(BrowserOverlay.Settings())
                        }
                    )
                    } else if (splitPartner != null) {
                        split?.let { pair ->
                            com.skonester.shiira.browser.arc.ui.SplitPanes(
                                split = pair,
                                first = if (pair.firstId == activeTab.id) activeTab else splitPartner,
                                second = if (pair.firstId == activeTab.id) splitPartner else activeTab,
                                activeId = activeTab.id,
                                settings = settings,
                                pageError = pageError,
                                fullscreenId = activeTab.id.takeIf { isGeckoFullscreen },
                                onSelect = { viewModel.selectTab(it) },
                                onResize = { viewModel.resizeSplit(it) },
                                onMenu = { viewModel.showArcMenu(com.skonester.shiira.browser.arc.SidebarMenu.Split) },
                                onRetry = { error ->
                                    viewModel.dismissPageError()
                                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(error.tabId, fallbackUrl = error.url)
                                },
                                onCloseTab = { tabId ->
                                    viewModel.dismissPageError()
                                    viewModel.closeTab(tabId)
                                }
                            )
                        }
                    } else {
                        com.skonester.shiira.browser.ui.gecko.GeckoViewContainer(
                            activeTab = activeTab,
                            settings = settings,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    com.skonester.shiira.browser.arc.ui.PageDim(viewModel)
                }

                if (activeTab.isNewTab) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight(0.75f)
                            .width(28.dp)
                            .pointerInput(activeTab.id, activeTab.isIncognito) {
                                var totalDrag = 0f
                                var triggered = false
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        totalDrag = 0f
                                        triggered = false
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (!triggered && (dragAmount < 0f || totalDrag < 0f)) {
                                            change.consume()
                                            totalDrag += dragAmount
                                            if (totalDrag <= -56f) {
                                                triggered = true
                                                com.skonester.shiira.browser.feedback.ShiiraFeedback.selection()
                                                viewModel.openOverlay(
                                                    BrowserOverlay.TabSwitcher(
                                                        showIncognito = activeTab.isIncognito
                                                    )
                                                )
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        totalDrag = 0f
                                        triggered = false
                                    },
                                    onDragCancel = {
                                        totalDrag = 0f
                                        triggered = false
                                    }
                                )
                            }
                            .testTag("home_swipe_tab_switcher_zone")
                    )
                }

                if (incomingPeekTab != null && viewportWidthPx > 0f) {
                    val peekOffsetPx = if (dragPx > 0f) dragPx - viewportWidthPx else dragPx + viewportWidthPx
                    com.skonester.shiira.browser.ui.components.AdjacentTabPeekCard(
                        tab = incomingPeekTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .offset { IntOffset(peekOffsetPx.roundToInt(), 0) }
                    )
                }

                if (!activeTab.isNewTab) {
                    val detectedVideo by viewModel.activeTabDetectedVideo.collectAsState()
                    val activeNativeVideo by viewModel.activeNativeVideoPlayer.collectAsState()
                    val video = detectedVideo
                    if (video != null && activeNativeVideo == null && pageError == null) {
                        com.skonester.shiira.browser.ui.components.FloatingNativeVideoPill(
                            video = video,
                            onOpenNativePlayer = { viewModel.openNativeVideoPlayer(video) },
                            onDismiss = { viewModel.dismissDetectedVideoForTab(activeTab.id) },
                            modifier = Modifier
                                .align(androidx.compose.ui.Alignment.BottomEnd)
                                .padding(end = 16.dp, bottom = 68.dp)
                        )
                    }
                }

                if (isGeckoFullscreen) {
                    com.skonester.shiira.browser.ui.components.GeckoFullscreenExitPill(
                        onExit = { com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge.exitFullscreen() },
                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd)
                    )
                }

                if (pageError != null && pageError.tabId == activeTab.id && splitPartner == null) {
                    PageErrorOverlay(
                        error = pageError,
                        onRetry = {
                            viewModel.dismissPageError()
                            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                                pageError.tabId,
                                fallbackUrl = pageError.url.ifBlank { activeTab.url }
                            )
                        },
                        onClose = {
                            viewModel.dismissPageError()
                            viewModel.closeTab(pageError.tabId)
                        }
                    )
                }
            }

            if (showPasswordFillSheet) {
                PasswordFillSuggestionBar(
                    credentials = activeTabFillableCredentials,
                    onSelectCredential = { username, plainPassword ->
                        com.skonester.shiira.browser.browser.gecko.GeckoJsBridge.fillCredentialInTab(
                            activeTab.id,
                            username,
                            plainPassword
                        )
                        dismissedFillKey = currentFillKey
                    },
                    onDismiss = {
                        dismissedFillKey = currentFillKey
                    },
                    onOpenPasswordManager = {
                        dismissedFillKey = currentFillKey
                        viewModel.openOverlay(
                            BrowserOverlay.Settings(
                                subScreen = SettingsSubScreen.AUTOFILL,
                                closeOnBack = true
                            )
                        )
                    }
                )
            }
        }
    }
}
