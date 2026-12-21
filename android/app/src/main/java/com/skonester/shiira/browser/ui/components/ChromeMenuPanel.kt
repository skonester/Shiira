package com.skonester.shiira.browser.ui.components

import androidx.compose.runtime.Composable
import com.skonester.shiira.browser.data.BrowserTab

/**
 * Delegates to [ChromeOverflowMenu] so all 3-dot menu invocations render Chrome's
 * authentic floating right-aligned overflow menu instead of a full-screen bottom sheet.
 */
@Composable
fun ChromeMenuPanel(
    expanded: Boolean,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomPlacement: Boolean = false,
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
    onToggleDesktopSite: () -> Unit,
    onSettings: () -> Unit,
    onHelpAndFeedback: () -> Unit,
) {
    ChromeOverflowMenu(
        expanded = expanded,
        activeTab = activeTab,
        isBookmarked = isBookmarked,
        isBottomPlacement = isBottomPlacement,
        onDismiss = onDismiss,
        onBack = onBack,
        onForward = onForward,
        onToggleBookmark = onToggleBookmark,
        onDownloadPage = onDownloadPage,
        onReloadOrStop = onReloadOrStop,
        onNewTab = onNewTab,
        onNewIncognitoTab = onNewIncognitoTab,
        onAddTabToNewGroup = onAddTabToNewGroup,
        onHistory = onHistory,
        onDeleteBrowsingData = onDeleteBrowsingData,
        onSiteControls = onSiteControls,
        onDownloads = onDownloads,
        onBookmarks = onBookmarks,
        onReadingList = onReadingList,
        onRecentTabs = onRecentTabs,
        onOpenMail = onOpenMail,
        onOpenDrive = onOpenDrive,
        onOpenAccounts = onOpenAccounts,
        onOpenNotes = onOpenNotes,
        onShare = onShare,
        onSendToDevice = onSendToDevice,
        onFindInPage = onFindInPage,
        onPrint = onPrint,
        onReadingMode = onReadingMode,
        onAddToReadingList = onAddToReadingList,
        onAddToHomeScreen = onAddToHomeScreen,
        onToggleDesktopSite = onToggleDesktopSite,
        onSettings = onSettings,
        onHelpAndFeedback = onHelpAndFeedback
    )
}
