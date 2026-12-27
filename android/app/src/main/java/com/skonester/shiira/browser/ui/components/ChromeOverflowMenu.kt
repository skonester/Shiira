package com.skonester.shiira.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.AddToHomeScreen
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.Crop
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.DownloadDone
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FindInPage
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.theme.LocalExpressivePastelCards
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Shiira Expressive Single-Panel Full-Height 3-Dot Overflow Menu:
 * - Single clean scrollable panel (no two-panel pager or slide dots).
 * - Full vertical height with equal top & bottom margin (`8.dp` top, `8.dp` bottom).
 * - Compact Chrome-like horizontal width (`248.dp`).
 * - Lightweight static grouped cards for lag-free 60fps scrolling.
 * - Shiira Services are omitted from the menu since they live directly on the Home Page dock.
 * - Website `Developer tools` shortcut is only shown when `showDeveloperToolsInMenu == true` (off by default).
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ChromeOverflowMenu(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
    showDeveloperToolsInMenu: Boolean = false,
    onDismiss: () -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onToggleBookmark: () -> Unit,
    onDownloadPage: () -> Unit,
    onReloadOrStop: () -> Unit,
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onAddTabToNewGroup: () -> Unit,
    onHistory: () -> Unit,
    onDeleteBrowsingData: () -> Unit,
    onSiteControls: () -> Unit,
    onDownloads: () -> Unit,
    onBookmarks: () -> Unit,
    onReadingList: () -> Unit = {},
    onRecentTabs: () -> Unit,
    onOpenMail: () -> Unit = {},
    onOpenDrive: () -> Unit = {},
    onOpenAccounts: () -> Unit = {},
    onOpenNotes: () -> Unit = {},
    onShare: () -> Unit,
    onSendToDevice: () -> Unit = {},
    onFindInPage: () -> Unit,
    onPrint: () -> Unit = {},
    onReadingMode: () -> Unit,
    onAddToReadingList: () -> Unit = {},
    onAddToHomeScreen: () -> Unit,
    zoomPercent: Int = 100,
    onZoomChange: (Int) -> Unit = {},
    onToggleDesktopSite: () -> Unit,
    onExtensions: () -> Unit = {},
    activeProfileName: String = "Personal",
    onSwitchProfile: () -> Unit = {},
    onDeveloperTools: () -> Unit = {},
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit,
    onOpenSidebar: () -> Unit = {},
    onBoost: () -> Unit = {},
    onCapture: () -> Unit = {},
    onSplit: () -> Unit = {},
    onOpenLittle: () -> Unit = {},
    pageBrightness: Int = 100,
    onBrightnessChange: (Int) -> Unit = {}
) {
    BackHandler(enabled = expanded) {
        onDismiss()
    }

    val isWebPage = !activeTab.isNewTab
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme.current
    val expressivePastel = LocalExpressivePastelCards.current

    val cardContainer = if (isSimple) {
        if (isDark) androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow
        else androidx.compose.material3.MaterialTheme.colorScheme.surface
    } else expressiveCardColor()
    val menuBorder = when {
        isSimple -> androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.85f else 0.95f)
        isDark -> ShiiraPastelPalette.Purple.container.copy(alpha = 0.24f)
        else -> ShiiraPastelPalette.Purple.onContainer.copy(alpha = 0.14f)
    }
    val dividerColor = when {
        isSimple -> androidx.compose.material3.MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.55f else 0.65f)
        isDark -> Color.White.copy(alpha = 0.10f)
        else -> Color.Black.copy(alpha = 0.08f)
    }
    val scrollState = rememberScrollState()

    LaunchedEffect(expanded) {
        if (expanded) {
            scrollState.scrollTo(0)
        } else {
            OverflowMenuDragCoordinator.clear()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            OverflowMenuDragCoordinator.clear()
        }
    }

    val transformOrigin = if (isBottomPlacement) {
        TransformOrigin(1f, 1f)
    } else {
        TransformOrigin(1f, 0f)
    }

    AnimatedVisibility(
        visible = expanded,
        enter = fadeIn(tween(110)) + scaleIn(tween(125), initialScale = 0.95f, transformOrigin = transformOrigin),
        exit = fadeOut(tween(85)) + scaleOut(tween(95), targetScale = 0.96f, transformOrigin = transformOrigin)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.32f else 0.16f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 8.dp, end = 6.dp),
            contentAlignment = if (isBottomPlacement) Alignment.BottomEnd else Alignment.TopEnd
        ) {
            val menuShape = RoundedCornerShape(22.dp)
            Surface(
                shape = menuShape,
                color = cardContainer,
                shadowElevation = if (isSimple) 22.dp else 16.dp,
                tonalElevation = if (isSimple) 2.dp else 0.dp,
                modifier = Modifier
                    .width(248.dp)
                    .fillMaxHeight()
                    .onGloballyPositioned { coords ->
                        OverflowMenuDragCoordinator.menuBoundsInRoot = coords.boundsInRoot()
                    }
                    .border(1.dp, menuBorder, menuShape)
                    .clip(menuShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("chrome_overflow_menu")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .stepScrollSound()
                        .verticalScroll(scrollState)
                        .padding(vertical = 4.dp)
                        .testTag("overflow_menu_panel_1"),
                    verticalArrangement = Arrangement.Top
                ) {
                    // Top 5 Quick Actions Row with equal consistent spacing
                    MenuTopQuickActionsCard(
                        activeTab = activeTab,
                        isWebPage = isWebPage,
                        isBookmarked = isBookmarked,
                        cardContainer = cardContainer,
                        tagSuffix = "",
                        onDismiss = onDismiss,
                        onBack = onBack,
                        onForward = onForward,
                        onToggleBookmark = onToggleBookmark,
                        onDownloadPage = onDownloadPage,
                        onReloadOrStop = onReloadOrStop
                    )

                    MenuHairlineDivider(dividerColor)

                    // Tabs
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddBox,
                        label = stringResource(R.string.new_tab),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        testTag = "menu_new_tab",
                        onClick = { onDismiss(); onNewTab() }
                    )
                    UnifiedMenuRow(
                        isIncognitoIcon = true,
                        label = stringResource(R.string.new_incognito_tab),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        testTag = "menu_new_incognito_tab",
                        onClick = { onDismiss(); onNewIncognitoTab() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DashboardCustomize,
                        label = stringResource(R.string.menu_add_tab_to_group),
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        testTag = "menu_add_tab_group",
                        onClick = { onDismiss(); onAddTabToNewGroup() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Devices,
                        label = stringResource(R.string.recent_tabs),
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        testTag = "menu_recent_tabs",
                        onClick = { onDismiss(); onRecentTabs() }
                    )

                    UnifiedMenuRow(
                        icon = Icons.Outlined.ViewSidebar,
                        label = stringResource(R.string.arc_sidebar),
                        pastel = ShiiraPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        testTag = "menu_sidebar",
                        onClick = { onDismiss(); onOpenSidebar() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.PictureInPicture,
                        label = stringResource(R.string.arc_little),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        testTag = "menu_little",
                        onClick = { onDismiss(); onOpenLittle() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Splitscreen,
                        label = stringResource(R.string.arc_split),
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_split",
                        onClick = { onDismiss(); onSplit() }
                    )

                    MenuHairlineDivider(dividerColor)

                    // Library
                    UnifiedMenuRow(
                        icon = Icons.Default.Star,
                        label = stringResource(R.string.bookmarks),
                        pastel = ShiiraPastelPalette.Peach,
                        expressivePastel = expressivePastel,
                        testTag = "menu_bookmarks",
                        onClick = { onDismiss(); onBookmarks() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.ChromeReaderMode,
                        label = stringResource(R.string.reading_list_title),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        testTag = "menu_reading_list",
                        onClick = { onDismiss(); onReadingList() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.History,
                        label = stringResource(R.string.history),
                        pastel = ShiiraPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        testTag = "menu_history",
                        onClick = { onDismiss(); onHistory() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DownloadDone,
                        label = stringResource(R.string.downloads),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        testTag = "menu_downloads",
                        onClick = { onDismiss(); onDownloads() }
                    )

                    MenuHairlineDivider(dividerColor)

                    // Page Actions & Tools
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Share,
                        label = stringResource(R.string.share),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_share",
                        onClick = { onDismiss(); onShare() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Devices,
                        label = stringResource(R.string.devices_send_to_device),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_send_to_device",
                        onClick = { onDismiss(); onSendToDevice() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.FindInPage,
                        label = stringResource(R.string.find_in_page),
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_find_in_page",
                        onClick = { onDismiss(); onFindInPage() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Bolt,
                        label = stringResource(R.string.arc_boost_site),
                        pastel = ShiiraPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage && !activeTab.isIncognito,
                        testTag = "menu_boost",
                        onClick = { onDismiss(); onBoost() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Crop,
                        label = stringResource(R.string.arc_capture_page),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage && !activeTab.isIncognito,
                        testTag = "menu_capture",
                        onClick = { onDismiss(); onCapture() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.ChromeReaderMode,
                        label = stringResource(R.string.reading_mode_title),
                        pastel = ShiiraPastelPalette.Peach,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_reading_mode",
                        onClick = { onDismiss(); onReadingMode() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.AddBox,
                        label = stringResource(R.string.menu_add_to_reading_list),
                        pastel = ShiiraPastelPalette.Blue,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_add_to_reading_list",
                        onClick = { onDismiss(); onAddToReadingList() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DesktopWindows,
                        label = stringResource(R.string.desktop_site),
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        toggleChecked = activeTab.isDesktopSite,
                        testTag = "menu_desktop_site",
                        onClick = { onDismiss(); onToggleDesktopSite() }
                    )
                    UnifiedMenuZoomRow(
                        zoomPercent = zoomPercent,
                        pastel = ShiiraPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        onZoomChange = onZoomChange
                    )
                    UnifiedMenuPercentRow(
                        icon = Icons.Outlined.BrightnessMedium,
                        label = stringResource(R.string.arc_brightness_short),
                        percent = pageBrightness,
                        range = com.skonester.shiira.browser.arc.MIN_PAGE_BRIGHTNESS..100,
                        decreaseLabel = stringResource(R.string.arc_brightness_down),
                        increaseLabel = stringResource(R.string.arc_brightness_up),
                        testTag = "menu_brightness",
                        pastel = ShiiraPastelPalette.Cyan,
                        expressivePastel = expressivePastel,
                        onChange = onBrightnessChange
                    )
                    UnifiedMenuRow(
                        icon = Icons.AutoMirrored.Outlined.AddToHomeScreen,
                        label = stringResource(R.string.add_to_home_screen),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_add_to_home_screen",
                        onClick = { onDismiss(); onAddToHomeScreen() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Print,
                        label = stringResource(R.string.menu_print),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        enabled = isWebPage,
                        testTag = "menu_print",
                        onClick = { onDismiss(); onPrint() }
                    )
                    if (isWebPage) {
                        UnifiedMenuRow(
                            icon = Icons.Outlined.Tune,
                            label = stringResource(R.string.site_settings_title),
                            pastel = ShiiraPastelPalette.Cyan,
                            expressivePastel = expressivePastel,
                            testTag = "menu_site_controls",
                            onClick = { onDismiss(); onSiteControls() }
                        )
                    }

                    MenuHairlineDivider(dividerColor)

                    // Extensions, Privacy, optional Developer Tools & Settings
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Extension,
                        label = "Extensions",
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        testTag = "menu_extensions",
                        onClick = { onDismiss(); onExtensions() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.DeleteOutline,
                        label = stringResource(R.string.delete_browsing_data),
                        pastel = ShiiraPastelPalette.Rose,
                        expressivePastel = expressivePastel,
                        testTag = "menu_delete_browsing_data",
                        onClick = { onDismiss(); onDeleteBrowsingData() }
                    )
                    if (showDeveloperToolsInMenu) {
                        UnifiedMenuRow(
                            icon = Icons.Outlined.Code,
                            label = "Developer tools",
                            pastel = ShiiraPastelPalette.Peach,
                            expressivePastel = expressivePastel,
                            showChevron = true,
                            testTag = "menu_developer_tools",
                            onClick = { onDismiss(); onDeveloperTools() }
                        )
                    }
                    UnifiedMenuRow(
                        icon = Icons.AutoMirrored.Outlined.HelpOutline,
                        label = stringResource(R.string.help_and_feedback),
                        pastel = ShiiraPastelPalette.Mint,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        testTag = "menu_help_about",
                        onClick = { onDismiss(); onHelpAndFeedback() }
                    )
                    UnifiedMenuRow(
                        icon = Icons.Outlined.Settings,
                        label = stringResource(R.string.settings),
                        pastel = ShiiraPastelPalette.Purple,
                        expressivePastel = expressivePastel,
                        showChevron = true,
                        testTag = "menu_settings",
                        onClick = { onDismiss(); onSettings() }
                    )
                }
            }
        }
    }
}
