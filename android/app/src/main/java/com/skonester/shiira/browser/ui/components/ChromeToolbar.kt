package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.SearchBarPosition
import com.skonester.shiira.browser.data.ToolbarShortcut
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

sealed interface ToolbarDownloadChipState {
    data object Hidden : ToolbarDownloadChipState
    data class Active(val progress: Float, val activeCount: Int) : ToolbarDownloadChipState
    data object Saved : ToolbarDownloadChipState
}

/** Opens Spaces, favorites and pinned tabs, like the sidebar button on the desktop. */
@Composable
private fun SidebarToolbarButton(onClick: () -> Unit, size: Dp, iconSize: Dp) {
    HomeFlowerToolbarButton(
        pastel = ShiiraPastelPalette.Blue,
        onClick = onClick,
        testTag = "toolbar_sidebar_button",
        size = size
    ) { tint ->
        Icon(
            imageVector = Icons.Outlined.ViewSidebar,
            contentDescription = stringResource(R.string.arc_open_sidebar),
            tint = tint,
            // The symbol has its panel on the right; Shiira's is on the left.
            modifier = Modifier.size(iconSize).graphicsLayer { scaleX = -1f }
        )
    }
}

/**
 * Shiira Expressive Browser Toolbar with full Chrome gestures:
 * - Entire header (home or webpage): horizontal swipe moves the whole header and peeks adjacent tab pages.
 * - Address bar: tap for Omnibox, vertical swipe for Tab Switcher, long-press for context menu.
 * - Tab switcher button: tap or immediate vertical slide opens Tab Switcher; hold opens quick options popup
 *   (`Close tab`, `New tab`, `New Incognito tab`, `Add tab to new group`) with exact screen-space hit-testing.
 * - 3-dot button: hold or drag down opens overflow menu with exact boundsInRoot hit-testing (leaving menu clears selection).
 */
@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeToolbar(
    activeTab: BrowserTab,
    tabCount: Int,
    settings: BrowserSettings,
    accountState: ShiiraAccountState,
    isBookmarked: Boolean,
    findInPage: FindInPageState,
    isBottomPlacement: Boolean,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onHomeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onOmniboxClick: () -> Unit,
    onVoiceSearchClick: () -> Unit = {},
    onOpenMailClick: () -> Unit = {},
    downloadChipState: ToolbarDownloadChipState = ToolbarDownloadChipState.Hidden,
    onDownloadChipClick: () -> Unit = {},
    onPageInfoClick: () -> Unit,
    onTabSwitcherClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onShareClick: () -> Unit,
    onToggleBookmarkClick: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFindInPage: () -> Unit,
    isTabletTabStripVisible: Boolean = false,
    onShieldClick: () -> Unit = {},
    inScrollableHome: Boolean = false,
    activeProfile: com.skonester.shiira.browser.data.BrowserProfile? = null,
    onProfileSwitcherClick: () -> Unit = onAccountClick,
    onProfileLongClick: () -> Unit = {},
    onAddTabToNewGroupClick: () -> Unit = {},
    onSwipeSwitchTab: (direction: Int) -> Unit = {},
    headerDragOffsetX: Float = 0f,
    translateHeaderContent: Boolean = true,
    prevTabPreview: BrowserTab? = null,
    nextTabPreview: BrowserTab? = null,
    onHeaderHorizontalDragOffset: (Float) -> Unit = {},
    onHeaderHorizontalDragEnd: (totalDx: Float, velocityX: Float) -> Unit = { _, _ -> },
    onCopyUrl: (String) -> Unit = {},
    onPasteAndGo: (String) -> Unit = {},
    onToggleAddressBarPosition: () -> Unit = {},
    onEditUrlClick: () -> Unit = onOmniboxClick,
    onSelectSearchEngine: (com.skonester.shiira.browser.data.SearchEngine) -> Unit = {},
    onExtensionsClick: () -> Unit = {},
    onOpenExtensionsManager: () -> Unit = onExtensionsClick,
    onBackClick: () -> Unit = {},
    onForwardClick: () -> Unit = {},
    onReloadOrStopClick: () -> Unit = {},
    onReaderModeClick: () -> Unit = {},
    onToggleDesktopSiteClick: () -> Unit = {},
    onShowSnackbar: (String) -> Unit = {},
    onOpenBrowserAlerts: () -> Unit = {},
    hasUnreadBrowserAlerts: Boolean = false,
    onOpenSidebar: () -> Unit = {},
    showSidebarButtonOnPages: Boolean = true,
    overflowMenuContent: @Composable () -> Unit
) {
    var tabQuickMenuExpanded by remember { mutableStateOf(false) }
    var addressBarMenuExpanded by remember { mutableStateOf(false) }
    var headerWidthPx by remember { mutableFloatStateOf(0f) }
    var tabButtonScreenOrigin by remember { mutableStateOf(Offset.Zero) }
    var overflowButtonRootOrigin by remember { mutableStateOf(Offset.Zero) }

    val hostView = LocalView.current
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme.current

    val toolbarBg = when {
        inScrollableHome -> Color.Transparent
        activeTab.isIncognito -> if (activeTab.isNewTab) com.skonester.shiira.browser.ui.theme.IncognitoBackground else com.skonester.shiira.browser.ui.theme.IncognitoSurface
        activeTab.isNewTab -> expressiveCanvasColor()
        isSimple -> if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
        isBottomPlacement -> if (isDark) ShiiraTokens.DarkSurfaceContainerLow else ShiiraTokens.LightSurfaceContainerLow
        else -> expressiveCanvasColor()
    }

    val insetModifier = when {
        isBottomPlacement -> Modifier.navigationBarsPadding()
        isTabletTabStripVisible || inScrollableHome -> Modifier
        else -> Modifier.statusBarsPadding()
    }

    val urlPillBg = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        isSimple -> MaterialTheme.colorScheme.surfaceContainerLow
        isDark -> ShiiraTokens.DarkContainerHigh
        else -> ShiiraTokens.LightContainer
    }
    val simpleOutlineVariant = MaterialTheme.colorScheme.outlineVariant
    val simplePrimaryTint = MaterialTheme.colorScheme.primary
    val urlPillBorderBrush = remember(isDark, isSimple, activeTab.isIncognito, simpleOutlineVariant, simplePrimaryTint) {
        if (isSimple) {
            Brush.horizontalGradient(
                listOf(
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f),
                    simplePrimaryTint.copy(alpha = if (isDark) 0.28f else 0.22f),
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f)
                )
            )
        } else {
            val alpha = if (isDark) 0.28f else 0.18f
            if (activeTab.isIncognito) {
                Brush.horizontalGradient(
                    listOf(
                        ShiiraPastelPalette.Purple.container.copy(alpha = alpha),
                        ShiiraPastelPalette.Blue.container.copy(alpha = alpha)
                    )
                )
            } else {
                val startColor = if (isDark) ShiiraPastelPalette.Purple.container else ShiiraPastelPalette.Purple.onContainer
                val endColor = if (isDark) ShiiraPastelPalette.Cyan.container else ShiiraPastelPalette.Cyan.onContainer
                Brush.horizontalGradient(
                    listOf(startColor.copy(alpha = alpha), endColor.copy(alpha = alpha))
                )
            }
        }
    }

    val showExpressiveWebBackdrop = !activeTab.isNewTab && !inScrollableHome && !findInPage.isActive && !isSimple
    val isAnyMenuOpen = overflowMenuExpanded || tabQuickMenuExpanded || addressBarMenuExpanded
    val canSwipeTabs = !findInPage.isActive && !isAnyMenuOpen && (prevTabPreview != null || nextTabPreview != null)
    val incomingHeaderTab = when {
        headerDragOffsetX > 0f -> prevTabPreview
        headerDragOffsetX < 0f -> nextTabPreview
        else -> null
    }
    val activeTranslationX = if (translateHeaderContent) headerDragOffsetX else 0f

    Surface(
        color = toolbarBg,
        tonalElevation = if (isSimple && !inScrollableHome && !activeTab.isNewTab) 1.dp else 0.dp,
        shadowElevation = if (isSimple && !inScrollableHome && !activeTab.isNewTab) 2.dp else 0.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (showExpressiveWebBackdrop) {
                        Modifier.drawBehind {
                            drawWebToolbarExpressiveBackdrop(
                                isDark = isDark,
                                isIncognito = activeTab.isIncognito
                            )
                        }
                    } else Modifier
                )
                .then(insetModifier)
        ) {
            if (isBottomPlacement) {
                if (!activeTab.isNewTab) {
                    ProgressOrDivider(activeTab)
                } else if (settings.searchBarPosition != SearchBarPosition.BOTTOM) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }

            if (findInPage.isActive) {
                FindInPageBar(
                    state = findInPage,
                    onQueryChange = onFindQueryChange,
                    onFindNext = onFindNext,
                    onClose = onCloseFindInPage
                )
            } else {
                val barHeight = when {
                    activeTab.isNewTab && isBottomPlacement -> 56.dp
                    activeTab.isNewTab -> 60.dp
                    isBottomPlacement -> 48.dp
                    else -> 56.dp
                }
                val barPadding = if (activeTab.isNewTab) 16.dp else 10.dp

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (translateHeaderContent) Modifier.clipToBounds() else Modifier)
                        .onSizeChanged { headerWidthPx = it.width.toFloat() }
                        .chromeHeaderHorizontalSwipe(
                            key = "header_swipe_${activeTab.id}_${isBottomPlacement}_${prevTabPreview?.id}_${nextTabPreview?.id}",
                            enabled = canSwipeTabs,
                            onHorizontalDragOffset = onHeaderHorizontalDragOffset,
                            onHorizontalDragEnd = onHeaderHorizontalDragEnd
                        )
                ) {
                    val availableWidthDp = maxWidth.value.toInt()
                    val installedExtsForCount by com.skonester.shiira.browser.browser.gecko.ExtensionManager.extensions.collectAsState()
                    val extSnapshotsForCount by com.skonester.shiira.browser.browser.gecko.ExtensionActionController.actionSnapshots.collectAsState()
                    val inlineExtCount = remember(installedExtsForCount, extSnapshotsForCount) {
                        installedExtsForCount.count { ext ->
                            ext.metaData.enabled != false && extSnapshotsForCount[ext.id]?.hasAction == true
                        }
                    }
                    val desktopPlan = remember(availableWidthDp, activeTab.isNewTab, activeTab.isIncognito, inlineExtCount) {
                        resolveDesktopToolbarPlan(
                            widthDp = availableWidthDp,
                            isWebPage = !activeTab.isNewTab,
                            isIncognito = activeTab.isIncognito,
                            inlineExtensionCount = inlineExtCount
                        )
                    }

                    if (activeTab.isNewTab) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = barHeight)
                                .graphicsLayer { translationX = activeTranslationX }
                                .padding(horizontal = barPadding, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Without room for all six buttons, a long press on Home opens it.
                            if (availableWidthDp >= 340 || !settings.homepageEnabled) {
                                SidebarToolbarButton(onClick = onOpenSidebar, size = 44.dp, iconSize = 20.dp)
                            }
                            if (settings.homepageEnabled) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Purple,
                                    onClick = onHomeClick,
                                    onLongClick = onOpenSidebar,
                                    testTag = "toolbar_home_button",
                                    size = 44.dp
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.Outlined.Home,
                                        contentDescription = stringResource(R.string.cd_home),
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else if (activeTab.isIncognito) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Purple,
                                    onClick = null,
                                    testTag = "toolbar_incognito_badge",
                                    size = 44.dp
                                ) { tint ->
                                    IncognitoIcon(size = 20.dp, tint = tint)
                                }
                            }

                            Spacer(modifier = Modifier.weight(1f))

                            if (!activeTab.isIncognito) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Peach,
                                    onClick = onProfileSwitcherClick,
                                    onLongClick = onProfileLongClick,
                                    testTag = "toolbar_profile_switcher_button",
                                    size = 44.dp
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.Outlined.ManageAccounts,
                                        contentDescription = activeProfile?.name ?: "Browser profile",
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Box {
                                    HomeFlowerToolbarButton(
                                        pastel = ShiiraPastelPalette.Mint,
                                        onClick = onOpenBrowserAlerts,
                                        testTag = "toolbar_browser_notifications_button",
                                        size = 44.dp
                                    ) { tint ->
                                        Icon(
                                            imageVector = Icons.Outlined.Notifications,
                                            contentDescription = stringResource(R.string.cd_browser_alerts),
                                            tint = tint,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    if (hasUnreadBrowserAlerts) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 4.dp, end = 4.dp)
                                                .size(9.dp)
                                                .clip(CircleShape)
                                                .background(Color(0xFFEF4444))
                                                .border(1.5.dp, toolbarBg.takeIf { it != Color.Transparent } ?: expressiveCanvasColor(), CircleShape)
                                                .testTag("toolbar_browser_notifications_red_dot")
                                        )
                                    }
                                }
                            }

                            if (isTabletTabStripVisible) {
                                DesktopInlineExtensionsRow(
                                    activeTabId = activeTab.id,
                                    maxInlineActions = desktopPlan.maxInlineExtensions,
                                    buttonSize = 40.dp,
                                    onOpenExtensionsManager = onOpenExtensionsManager,
                                    onShowSnackbar = onShowSnackbar
                                )
                            }

                            if (!isTabletTabStripVisible) {
                                Box(
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        tabButtonScreenOrigin = coords.originOnScreen(hostView)
                                    }
                                ) {
                                    HomeFlowerToolbarButton(
                                        pastel = ShiiraPastelPalette.Cyan,
                                        onClick = onTabSwitcherClick,
                                        gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                            key = "ntp_tab_trigger_$isBottomPlacement",
                                            openMenuOnImmediateDrag = false,
                                            anchorOriginProvider = { tabButtonScreenOrigin },
                                            onTap = onTabSwitcherClick,
                                            onImmediateVerticalSlide = onTabSwitcherClick,
                                            onOpenMenu = { tabQuickMenuExpanded = true },
                                            resolveHitKey = { TabQuickMenuDragCoordinator.resolveHitKey(it) },
                                            onHighlightKeyChange = { TabQuickMenuDragCoordinator.highlightedRowKey = it },
                                            onSelectKey = { key -> TabQuickMenuDragCoordinator.triggerKey(key) }
                                        ),
                                        testTag = "tab_switcher_button",
                                        size = 44.dp
                                    ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint, size = 20.dp) }

                                    ChromeTabQuickMenuPopup(
                                        expanded = tabQuickMenuExpanded,
                                        onDismiss = { tabQuickMenuExpanded = false; TabQuickMenuDragCoordinator.clear() },
                                        onCloseActiveTabClick = onCloseActiveTabClick,
                                        onNewTabClick = onNewTabClick,
                                        onNewIncognitoTabClick = onNewIncognitoTabClick,
                                        onAddTabToNewGroupClick = onAddTabToNewGroupClick
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    overflowButtonRootOrigin = coords.positionInRoot()
                                }
                            ) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Peach,
                                    onClick = { onOverflowMenuChange(true) },
                                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                        key = "ntp_overflow_trigger_$isBottomPlacement",
                                        openMenuOnImmediateDrag = true,
                                        anchorOriginProvider = { overflowButtonRootOrigin },
                                        onTap = { onOverflowMenuChange(true) },
                                        onOpenMenu = { onOverflowMenuChange(true) },
                                        resolveHitKey = { OverflowMenuDragCoordinator.resolveHitKey(it) },
                                        onHighlightKeyChange = { OverflowMenuDragCoordinator.highlightedRowKey = it },
                                        onSelectKey = { key -> OverflowMenuDragCoordinator.triggerKey(key) }
                                    ),
                                    testTag = "overflow_menu_button",
                                    size = 44.dp
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = stringResource(R.string.cd_more_options),
                                        tint = tint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                overflowMenuContent()
                            }
                        }
                    } else {
                        val navBtnSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 34.dp else 38.dp
                        val navIconSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 16.dp else 18.dp
                        val rowSpacing = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 4.dp else 6.dp

                        // Webpage Header: Desktop mode uses Home -> Back -> Reload/Stop -> Forward -> [URL pill] -> Desktop Actions -> Inline Extensions -> Extensions -> 3-dot
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = barHeight)
                                .graphicsLayer { translationX = activeTranslationX }
                                .padding(horizontal = barPadding, vertical = if (isTabletTabStripVisible) 5.dp else 0.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(rowSpacing)
                        ) {
                            // Narrow screens keep the room for the address; Home still opens it on a long press.
                            if (showSidebarButtonOnPages && availableWidthDp >= 380) {
                                SidebarToolbarButton(onClick = onOpenSidebar, size = navBtnSize, iconSize = navIconSize)
                            }
                            if (settings.homepageEnabled) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Purple,
                                    onClick = onHomeClick,
                                    onLongClick = onOpenSidebar,
                                    testTag = "toolbar_home_button",
                                    size = navBtnSize
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.Outlined.Home,
                                        contentDescription = stringResource(R.string.cd_home),
                                        tint = tint,
                                        modifier = Modifier.size(navIconSize)
                                    )
                                }
                            }

                            if (isTabletTabStripVisible && desktopPlan.showLeftNavControls) {
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Blue,
                                    onClick = onBackClick,
                                    enabled = activeTab.canGoBack,
                                    testTag = "desktop_toolbar_back_button",
                                    size = navBtnSize
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back),
                                        tint = tint,
                                        modifier = Modifier.size(navIconSize)
                                    )
                                }
                                HomeFlowerToolbarButton(
                                    pastel = if (activeTab.isLoading) ShiiraPastelPalette.Rose else ShiiraPastelPalette.Mint,
                                    onClick = onReloadOrStopClick,
                                    testTag = if (activeTab.isLoading) "desktop_toolbar_stop_button" else "desktop_toolbar_reload_button",
                                    size = navBtnSize
                                ) { tint ->
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                                        contentDescription = stringResource(if (activeTab.isLoading) R.string.cd_stop else R.string.cd_reload),
                                        tint = tint,
                                        modifier = Modifier.size(navIconSize)
                                    )
                                }
                                HomeFlowerToolbarButton(
                                    pastel = ShiiraPastelPalette.Cyan,
                                    onClick = onForwardClick,
                                    enabled = activeTab.canGoForward,
                                    testTag = "desktop_toolbar_forward_button",
                                    size = navBtnSize
                                ) { tint ->
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                                        contentDescription = stringResource(R.string.cd_forward),
                                        tint = tint,
                                        modifier = Modifier.size(navIconSize)
                                    )
                                }
                            }

                            val displayUrl = remember(activeTab.url, activeTab.title) {
                                if (com.skonester.shiira.browser.browser.UrlUtils.isExtensionUrl(activeTab.url)) {
                                    val extName = com.skonester.shiira.browser.browser.gecko.ExtensionActionController.resolveDisplayNameForUrl(activeTab.url)
                                    extName
                                        ?: activeTab.title.takeIf { it.isNotBlank() && it != "Extension" }
                                        ?: "Extension"
                                } else {
                                    activeTab.url
                                        .removePrefix("https://")
                                        .removePrefix("http://")
                                        .removePrefix("www.")
                                        .trimEnd('/')
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 42.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(urlPillBg)
                                        .border(1.1.dp, urlPillBorderBrush, RoundedCornerShape(22.dp))
                                        .desktopHoverAndFocus(shape = RoundedCornerShape(22.dp))
                                        .desktopRightClick(key = "url_rc_${activeTab.id}") {
                                            addressBarMenuExpanded = true
                                        }
                                        .chromeAddressBarGestures(
                                            key = activeTab.id to isBottomPlacement,
                                            onTap = onOmniboxClick,
                                            onLongPress = { addressBarMenuExpanded = true },
                                            onSwipeOpenAllTabs = onTabSwitcherClick
                                        )
                                        .testTag("omnibox_bar")
                                        .padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ScallopSecurityBadge(
                                        isIncognito = activeTab.isIncognito,
                                        isSecure = activeTab.isSecure,
                                        isDark = isDark,
                                        onClick = onPageInfoClick
                                    )

                                    Spacer(modifier = Modifier.width(8.dp))

                                    Text(
                                        text = displayUrl,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            fontSize = 14.5.sp,
                                            lineHeight = 20.sp,
                                            fontWeight = FontWeight.Medium
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                AddressBarContextMenu(
                                    expanded = addressBarMenuExpanded,
                                    currentUrl = activeTab.url,
                                    isBottomPlacement = isBottomPlacement,
                                    onDismiss = { addressBarMenuExpanded = false },
                                    onCopyUrl = onCopyUrl,
                                    onPasteAndGo = onPasteAndGo,
                                    onToggleAddressBarPosition = onToggleAddressBarPosition,
                                    onEditUrl = onEditUrlClick,
                                    onShareUrl = onShareClick,
                                    onPageInfoClick = onPageInfoClick
                                )
                            }

                            if (isTabletTabStripVisible) {
                                desktopPlan.visibleActions.forEach { action ->
                                    when (action) {
                                        DesktopAddressBarAction.BOOKMARK -> {
                                            HomeFlowerToolbarButton(
                                                pastel = if (isBookmarked) ShiiraPastelPalette.Rose else ShiiraPastelPalette.Peach,
                                                onClick = onToggleBookmarkClick,
                                                activeHighlight = isBookmarked,
                                                testTag = "desktop_toolbar_bookmark_button",
                                                size = navBtnSize
                                            ) { tint ->
                                                Icon(
                                                    imageVector = if (isBookmarked) Icons.Default.Star else Icons.Outlined.StarBorder,
                                                    contentDescription = stringResource(R.string.cd_bookmark),
                                                    tint = tint,
                                                    modifier = Modifier.size(navIconSize)
                                                )
                                            }
                                        }
                                        DesktopAddressBarAction.READER_MODE -> {
                                            HomeFlowerToolbarButton(
                                                pastel = ShiiraPastelPalette.Peach,
                                                onClick = onReaderModeClick,
                                                testTag = "desktop_toolbar_reader_button",
                                                size = navBtnSize
                                            ) { tint ->
                                                Icon(
                                                    imageVector = Icons.Outlined.ChromeReaderMode,
                                                    contentDescription = stringResource(R.string.reading_mode_title),
                                                    tint = tint,
                                                    modifier = Modifier.size(navIconSize)
                                                )
                                            }
                                        }
                                        DesktopAddressBarAction.SHARE -> {
                                            HomeFlowerToolbarButton(
                                                pastel = ShiiraPastelPalette.Blue,
                                                onClick = onShareClick,
                                                testTag = "desktop_toolbar_share_button",
                                                size = navBtnSize
                                            ) { tint ->
                                                Icon(
                                                    imageVector = Icons.Outlined.Share,
                                                    contentDescription = stringResource(R.string.share),
                                                    tint = tint,
                                                    modifier = Modifier.size(navIconSize)
                                                )
                                            }
                                        }
                                        DesktopAddressBarAction.DESKTOP_SITE -> {
                                            HomeFlowerToolbarButton(
                                                pastel = ShiiraPastelPalette.Cyan,
                                                onClick = onToggleDesktopSiteClick,
                                                activeHighlight = activeTab.isDesktopSite,
                                                testTag = "desktop_toolbar_desktop_site_button",
                                                size = navBtnSize
                                            ) { tint ->
                                                Icon(
                                                    imageVector = Icons.Outlined.DesktopWindows,
                                                    contentDescription = stringResource(R.string.desktop_site),
                                                    tint = tint,
                                                    modifier = Modifier.size(navIconSize)
                                                )
                                            }
                                        }
                                        DesktopAddressBarAction.SITE_INFO -> {
                                            HomeFlowerToolbarButton(
                                                pastel = ShiiraPastelPalette.Mint,
                                                onClick = onPageInfoClick,
                                                testTag = "desktop_toolbar_site_info_button",
                                                size = navBtnSize
                                            ) { tint ->
                                                Icon(
                                                    imageVector = Icons.Outlined.Tune,
                                                    contentDescription = stringResource(R.string.cd_page_info),
                                                    tint = tint,
                                                    modifier = Modifier.size(navIconSize)
                                                )
                                            }
                                        }
                                    }
                                }

                                DesktopInlineExtensionsRow(
                                    activeTabId = activeTab.id,
                                    maxInlineActions = desktopPlan.maxInlineExtensions,
                                    buttonSize = navBtnSize,
                                    onOpenExtensionsManager = onOpenExtensionsManager,
                                    onShowSnackbar = onShowSnackbar
                                )
                            } else if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
                                ToolbarShortcutButton(
                                    shortcut = settings.toolbarShortcut,
                                    isBookmarked = isBookmarked,
                                    isIncognito = activeTab.isIncognito,
                                    onNewTabClick = onNewTabClick,
                                    onShareClick = onShareClick,
                                    onToggleBookmarkClick = onToggleBookmarkClick
                                )
                            }

                            if (!isTabletTabStripVisible) {
                                Box(
                                    modifier = Modifier.onGloballyPositioned { coords ->
                                        tabButtonScreenOrigin = coords.originOnScreen(hostView)
                                    }
                                ) {
                                    HomeFlowerToolbarButton(
                                        pastel = if (activeTab.isIncognito) ShiiraPastelPalette.Blue else ShiiraPastelPalette.Cyan,
                                        onClick = onTabSwitcherClick,
                                        gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                            key = "web_tab_trigger_${activeTab.id}_$isBottomPlacement",
                                            openMenuOnImmediateDrag = false,
                                            anchorOriginProvider = { tabButtonScreenOrigin },
                                            onTap = onTabSwitcherClick,
                                            onImmediateVerticalSlide = onTabSwitcherClick,
                                            onOpenMenu = { tabQuickMenuExpanded = true },
                                            resolveHitKey = { TabQuickMenuDragCoordinator.resolveHitKey(it) },
                                            onHighlightKeyChange = { TabQuickMenuDragCoordinator.highlightedRowKey = it },
                                            onSelectKey = { key -> TabQuickMenuDragCoordinator.triggerKey(key) }
                                        ),
                                        testTag = "tab_switcher_button",
                                        size = 38.dp
                                    ) { tint -> ChromeTabCountBadge(count = tabCount, color = tint) }

                                    ChromeTabQuickMenuPopup(
                                        expanded = tabQuickMenuExpanded,
                                        onDismiss = { tabQuickMenuExpanded = false; TabQuickMenuDragCoordinator.clear() },
                                        onCloseActiveTabClick = onCloseActiveTabClick,
                                        onNewTabClick = onNewTabClick,
                                        onNewIncognitoTabClick = onNewIncognitoTabClick,
                                        onAddTabToNewGroupClick = onAddTabToNewGroupClick
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier.onGloballyPositioned { coords ->
                                    overflowButtonRootOrigin = coords.positionInRoot()
                                }
                            ) {
                                HomeFlowerToolbarButton(
                                    pastel = if (activeTab.isIncognito) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Peach,
                                    onClick = { onOverflowMenuChange(true) },
                                    gestureModifier = Modifier.chromeHoldOrDragMenuTrigger(
                                        key = "web_overflow_trigger_${activeTab.id}_$isBottomPlacement",
                                        openMenuOnImmediateDrag = true,
                                        anchorOriginProvider = { overflowButtonRootOrigin },
                                        onTap = { onOverflowMenuChange(true) },
                                        onOpenMenu = { onOverflowMenuChange(true) },
                                        resolveHitKey = { OverflowMenuDragCoordinator.resolveHitKey(it) },
                                        onHighlightKeyChange = { OverflowMenuDragCoordinator.highlightedRowKey = it },
                                        onSelectKey = { key -> OverflowMenuDragCoordinator.triggerKey(key) }
                                    ),
                                    testTag = "overflow_menu_button",
                                    size = 38.dp
                                ) { tint ->
                                    Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.cd_more_options), tint = tint, modifier = Modifier.size(18.dp))
                                }
                                overflowMenuContent()
                            }
                        }
                    }

                    if (incomingHeaderTab != null && headerWidthPx > 0f && translateHeaderContent) {
                        val peekTx = if (headerDragOffsetX > 0f) {
                            headerDragOffsetX - headerWidthPx
                        } else {
                            headerDragOffsetX + headerWidthPx
                        }
                        AdjacentHeaderPeekStrip(
                            tab = incomingHeaderTab,
                            height = barHeight,
                            horizontalPadding = barPadding,
                            settings = settings,
                            tabCount = tabCount,
                            isBottomPlacement = isBottomPlacement,
                            isTabletTabStripVisible = isTabletTabStripVisible,
                            inlineExtensionCount = inlineExtCount,
                            availableWidthDp = availableWidthDp,
                            hasUnreadBrowserAlerts = hasUnreadBrowserAlerts,
                            modifier = Modifier.graphicsLayer { translationX = peekTx }
                        )
                    }
                }
            }

            if (!isBottomPlacement) ProgressOrDivider(activeTab)
        }
    }
}
