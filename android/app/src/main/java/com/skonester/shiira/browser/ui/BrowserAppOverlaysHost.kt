package com.skonester.shiira.browser.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ui.ArchiveScreen
import com.skonester.shiira.browser.arc.ui.BoostsHost
import com.skonester.shiira.browser.arc.ui.LinkRoutingHost
import com.skonester.shiira.browser.arc.ui.NotesHost
import com.skonester.shiira.browser.arc.ui.SpacesSettingsHost
import com.skonester.shiira.browser.arc.ui.commandBarContent
import com.skonester.shiira.browser.browser.*
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ClosedTab
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.DownloadEntity
import com.skonester.shiira.browser.data.HistoryEntity
import com.skonester.shiira.browser.data.ReadingListEntity
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.data.SitePermissionDecision
import com.skonester.shiira.browser.ui.components.ChromeOverflowMenu
import com.skonester.shiira.browser.ui.screens.BookmarksScreen
import com.skonester.shiira.browser.ui.screens.DeleteBrowsingDataScreen
import com.skonester.shiira.browser.ui.screens.DownloadsScreen
import com.skonester.shiira.browser.ui.screens.HistoryScreen
import com.skonester.shiira.browser.ui.screens.LicensesScreen
import com.skonester.shiira.browser.ui.screens.OmniboxOverlay
import com.skonester.shiira.browser.ui.screens.ReadingListScreen
import com.skonester.shiira.browser.ui.screens.RecentTabsScreen
import com.skonester.shiira.browser.ui.screens.ServiceScreen
import com.skonester.shiira.browser.ui.screens.SettingsScreen
import com.skonester.shiira.browser.ui.screens.TabSwitcherScreen
import com.skonester.shiira.browser.updater.UpdateState
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun BrowserAppOverflowMenuHost(
    overflowMenuExpanded: Boolean,
    onDismissOverflow: () -> Unit,
    activeTab: BrowserTab,
    isBookmarked: Boolean,
    isBottomAddressBar: Boolean,
    settings: BrowserSettings,
    viewModel: BrowserViewModel,
    onNavigateBackInCurrentTab: () -> Unit,
    onOpenReadingModeForCurrentTab: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit,
    onPinCurrentPageToHomeScreen: () -> Unit
) {
    val context = LocalContext.current
    val nothingToPrintMsg = stringResource(R.string.snackbar_nothing_to_print)
    val desktopSiteEnabledMsg = stringResource(R.string.snackbar_desktop_site_enabled)
    val mobileSiteEnabledMsg = stringResource(R.string.snackbar_mobile_site_enabled)

    ChromeOverflowMenu(
        expanded = overflowMenuExpanded,
        activeTab = activeTab,
        isBookmarked = isBookmarked,
        isBottomPlacement = isBottomAddressBar,
        onDismiss = onDismissOverflow,
        onBack = onNavigateBackInCurrentTab,
        onForward = {
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.goForward(activeTab.id)
        },
        onToggleBookmark = { viewModel.toggleBookmarkForActiveTab() },
        onDownloadPage = {
            viewModel.saveOfflinePageForActiveTab()
        },
        onReloadOrStop = {
            if (activeTab.isLoading) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.stopLoading(activeTab.id)
            } else {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url
                )
            }
        },
        onNewTab = { viewModel.createNewTab(isIncognito = false) },
        onNewIncognitoTab = { viewModel.createNewTab(isIncognito = true) },
        onAddTabToNewGroup = { viewModel.addActiveTabToNewGroup() },
        onHistory = { viewModel.openOverlay(BrowserOverlay.History) },
        onDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
        onSiteControls = { viewModel.setPageInfoVisible(true) },
        onDownloads = { viewModel.openOverlay(BrowserOverlay.Downloads) },
        onBookmarks = { viewModel.openOverlay(BrowserOverlay.Bookmarks) },
        onReadingList = { viewModel.openOverlay(BrowserOverlay.ReadingList) },
        onRecentTabs = { viewModel.openOverlay(BrowserOverlay.RecentTabs) },
        onOpenMail = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.MAIL)) },
        onOpenDrive = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.DRIVE)) },
        onOpenAccounts = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.ACCOUNTS)) },
        onOpenNotes = { viewModel.openOverlay(BrowserOverlay.Service(ServiceId.NOTES)) },
        onShare = {
            if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
        },
        onSendToDevice = {
            when {
                activeTab.isIncognito -> viewModel.showSnackbar("Private tabs are never sent")
                activeTab.isNewTab -> Unit
                else -> context.startActivity(
                    android.content.Intent(context, com.skonester.shiira.browser.devices.DevicesActionActivity::class.java)
                        .setAction(android.content.Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_TEXT, activeTab.url)
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, activeTab.title)
                )
            }
        },
        onFindInPage = { viewModel.setFindInPageActive(true) },
        onPrint = {
            if (!activeTab.isNewTab) {
                com.skonester.shiira.browser.browser.gecko.GeckoPageHelper.printPage(context, activeTab) { msg ->
                    viewModel.showSnackbar(msg)
                }
            } else {
                viewModel.showSnackbar(nothingToPrintMsg)
            }
        },
        onReadingMode = onOpenReadingModeForCurrentTab,
        onAddToReadingList = onAddCurrentPageToReadingList,
        onAddToHomeScreen = onPinCurrentPageToHomeScreen,
        pageBrightness = viewModel.arcState.collectAsState().value.options.pageBrightness,
        onBrightnessChange = { viewModel.setPageBrightness(it) },
        zoomPercent = settings.textZoomPercent,
        onZoomChange = { newZoom ->
            val clamped = newZoom.coerceIn(50, 200)
            viewModel.updateSettings { it.copy(textZoomPercent = clamped) }
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.setPageZoomPercent(
                zoomPercent = clamped,
                settings = settings.copy(textZoomPercent = clamped)
            )
        },
        onToggleDesktopSite = {
            val enabled = viewModel.toggleDesktopSiteForActiveTab()
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.setDesktopSite(activeTab.id, enabled)
            viewModel.showSnackbar(
                if (enabled) desktopSiteEnabledMsg else mobileSiteEnabledMsg
            )
        },
        onExtensions = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
        },
        activeProfileName = viewModel.activeProfile.collectAsState().value.name,
        onSwitchProfile = {
            viewModel.setProfileSwitcherVisible(true)
        },
        showDeveloperToolsInMenu = settings.developerOptionsEnabled && settings.showDeveloperToolsInMenu,
        onDeveloperTools = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS))
        },
        onSettings = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
        },
        onHelpAndFeedback = {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT))
        },
        onOpenSidebar = { viewModel.openOverlay(BrowserOverlay.Sidebar) },
        onBoost = { viewModel.openBoostEditor() },
        onCapture = { viewModel.capturePage() },
        onSplit = { viewModel.showSplitMenu() },
        onOpenLittle = { viewModel.openLittle() }
    )
}

@Composable
internal fun BrowserAppOverlaysHost(
    overlay: BrowserOverlay,
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    tabs: List<BrowserTab>,
    bookmarks: List<BookmarkEntity>,
    history: List<HistoryEntity>,
    downloads: List<DownloadEntity>,
    shortcuts: List<ShortcutEntity>,
    readingList: List<ReadingListEntity>,
    recentlyClosed: List<ClosedTab>,
    recentSearches: List<String>,
    settings: BrowserSettings,
    accountState: ShiiraAccountState,
    updateState: UpdateState,
    autoCheckUpdates: Boolean,
    showUpdatePopup: Boolean,
    includeBetaUpdates: Boolean,
    downloadProgress: Map<Long, Float>,
    etpBlockedCount: Long,
    sitePermissionDecisions: List<SitePermissionDecision>,
    credentials: List<CredentialEntity>,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry>,
    onLaunchVoiceSearch: () -> Unit,
    onAddCurrentPageToReadingList: () -> Unit
) {
    val context = LocalContext.current

    when (val currentOverlay = overlay) {
        BrowserOverlay.None -> Unit

        // Drawn by ArcSidebarHost, which animates it in and out.
        BrowserOverlay.Sidebar -> Unit

        BrowserOverlay.Archive -> {
            ArchiveScreen(
                state = viewModel.arcState.collectAsState().value,
                onClose = { viewModel.closeOverlay() },
                onRestore = { id -> viewModel.restoreArchivedTab(id) },
                onRemove = { id -> viewModel.removeArchivedTab(id) },
                onClear = { viewModel.clearArchive() },
                onOpenSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SPACES, closeOnBack = true))
                }
            )
        }

        BrowserOverlay.Notes -> NotesHost(viewModel)

        is BrowserOverlay.Omnibox -> {
            val arcState = viewModel.arcState.collectAsState().value
            OmniboxOverlay(
                isCommandBar = currentOverlay.asCommandBar,
                commandBar = remember(arcState, activeTab.id, activeTab.url, activeTab.title) {
                    commandBarContent(context, viewModel, arcState, activeTab)
                },
                activeTab = activeTab,
                openTabs = tabs,
                bookmarks = bookmarks,
                history = history,
                shortcuts = shortcuts,
                recentSearches = recentSearches,
                settings = settings,
                onDismiss = { viewModel.closeOverlay() },
                onSubmitUrl = { input ->
                    if (currentOverlay.asCommandBar) viewModel.openFromCommandBar(input)
                    else viewModel.openUrlInActiveTab(input)
                },
                onVoiceSearchClick = onLaunchVoiceSearch,
                onNewTabClick = { viewModel.createNewTab(isIncognito = false) },
                onSwitchToTab = { tabId -> viewModel.selectTab(tabId) },
                onShareCurrentUrl = {
                    if (!activeTab.isNewTab) shareBrowserText(context, activeTab.title, activeTab.url)
                },
                onCopyCurrentUrl = {
                    if (!activeTab.isNewTab) copyBrowserUrlToClipboard(context, viewModel, activeTab.url)
                },
                onSelectSearchEngine = { engine ->
                    viewModel.updateSettings { it.copy(searchEngine = engine) }
                }
            )
        }

        is BrowserOverlay.TabSwitcher -> {
            TabSwitcherScreen(
                tabs = tabs,
                activeTabId = activeTab.id,
                initialShowIncognito = currentOverlay.showIncognito,
                onDismiss = { viewModel.closeOverlay() },
                onSelectTab = { tabId -> viewModel.selectTab(tabId) },
                onCloseTab = { tabId -> viewModel.closeTab(tabId) },
                onCreateNewTab = { incognito -> viewModel.createNewTab(isIncognito = incognito) },
                onCreateNewTabInGroup = { groupName, groupColor, incognito ->
                    viewModel.createNewTabInGroup(groupName, groupColor, incognito)
                },
                onCloseAllTabs = { incognitoOnly -> viewModel.closeAllTabs(incognitoOnly) },
                onOpenSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
                },
                onAssignTabToGroup = { tabId, groupName, groupColor ->
                    viewModel.assignTabToGroup(tabId, groupName, groupColor)
                },
                onCreateGroupWithTabs = { tabIds, groupName, groupColor ->
                    viewModel.createTabGroupWithTabs(tabIds, groupName, groupColor)
                },
                onRenameGroup = { oldName, newName, isIncognito ->
                    viewModel.renameTabGroup(oldName, newName, isIncognito)
                },
                onRecolorGroup = { groupName, newColor, isIncognito ->
                    viewModel.recolorTabGroup(groupName, newColor, isIncognito)
                },
                onRemoveTabFromGroup = { tabId ->
                    viewModel.removeTabFromGroup(tabId)
                },
                onUngroupAll = { groupName, isIncognito ->
                    viewModel.ungroupAllInGroup(groupName, isIncognito)
                },
                onCloseGroup = { groupName, isIncognito ->
                    viewModel.closeTabGroup(groupName, isIncognito)
                }
            )
        }

        BrowserOverlay.Bookmarks -> {
            BookmarksScreen(
                bookmarks = bookmarks,
                accountState = accountState,
                onClose = { viewModel.closeOverlay() },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onOpenInNewTab = { url, incog -> viewModel.createNewTab(url = url, isIncognito = incog) },
                onAddBookmark = {
                    viewModel.startEditingBookmark(
                        BookmarkEntity(
                            id = 0L,
                            title = if (activeTab.isNewTab) "" else activeTab.title,
                            url = if (activeTab.isNewTab) "https://" else activeTab.url
                        )
                    )
                },
                onEditBookmark = { bm -> viewModel.startEditingBookmark(bm) },
                onDeleteBookmark = { id -> viewModel.deleteBookmark(id) },
                onCopyUrl = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
                onOpenSyncSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SHIIRA_ACCOUNT))
                },
                onOpenReadingList = {
                    viewModel.openOverlay(BrowserOverlay.ReadingList)
                },
                onMoveBookmarkToFolder = { bookmarkId, targetFolder ->
                    viewModel.moveBookmarkToFolder(bookmarkId, targetFolder)
                },
                onCreateFolderFromBookmarks = { firstId, secondId, folderName ->
                    viewModel.createFolderFromBookmarks(firstId, secondId, folderName)
                },
                onRenameFolder = { oldFolder, newFolder ->
                    viewModel.renameBookmarkFolder(oldFolder, newFolder)
                },
                onImport = { viewModel.showArcMenu(com.skonester.shiira.browser.arc.SidebarMenu.PickBookmarks) }
            )
        }

        BrowserOverlay.ReadingList -> {
            ReadingListScreen(
                items = readingList,
                canSaveCurrentPage = !activeTab.isNewTab,
                onClose = { viewModel.closeOverlay() },
                onOpenItemOffline = { item -> viewModel.openReadingListItemOffline(item) },
                onToggleRead = { item -> viewModel.toggleReadingListItemRead(item) },
                onDeleteItem = { id -> viewModel.deleteReadingListItem(id) },
                onSaveCurrentPage = onAddCurrentPageToReadingList
            )
        }

        BrowserOverlay.History -> {
            HistoryScreen(
                history = history,
                onClose = { viewModel.closeOverlay() },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) }
            )
        }

        BrowserOverlay.Downloads -> {
            DownloadsScreen(
                downloads = downloads,
                onClose = { viewModel.closeOverlay() },
                onOpenDownloadUrl = { url -> viewModel.openUrlInActiveTab(url) },
                onShareDownload = { dl -> viewModel.shareDownloadedFile(dl.id) },
                downloadProgress = downloadProgress,
                onOpenFile = { id -> viewModel.openDownloadedFile(id) },
                onCancelDownload = { id -> viewModel.cancelDownload(id) },
                onRetryDownload = { id -> viewModel.retryDownload(id) },
                onDeleteDownload = { id -> viewModel.deleteDownload(id) },
                onOpenDownloadsSettings = {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DOWNLOADS_SETTINGS))
                }
            )
        }

        BrowserOverlay.RecentTabs -> {
            val remoteTabs = viewModel.remoteTabs.collectAsState().value
            RecentTabsScreen(
                recentlyClosedTabs = recentlyClosed,
                remoteTabs = remoteTabs,
                onClose = { viewModel.closeOverlay() },
                onReopenTab = { url -> viewModel.createNewTab(url = url, isIncognito = false) },
                onOpenFullHistory = { viewModel.openOverlay(BrowserOverlay.History) }
            )
        }

        BrowserOverlay.DeleteBrowsingData -> {
            DeleteBrowsingDataScreen(
                historyCount = history.size,
                openNormalTabCount = tabs.count { !it.isIncognito },
                onBack = { viewModel.closeOverlay() },
                onConfirmClear = { range, clearHist, clearCookies, clearCache, clearSiteData, closeTabs ->
                    viewModel.clearBrowsingData(
                        timeRange = range,
                        clearHistory = clearHist,
                        clearCookies = clearCookies,
                        clearCache = clearCache,
                        clearSiteData = clearSiteData,
                        closeOpenTabs = closeTabs
                    )
                }
            )
        }

        is BrowserOverlay.Settings -> if (currentOverlay.subScreen == SettingsSubScreen.SPACES) {
            SpacesSettingsHost(viewModel)
        } else if (currentOverlay.subScreen == SettingsSubScreen.LINK_ROUTING) {
            LinkRoutingHost(viewModel)
        } else if (currentOverlay.subScreen == SettingsSubScreen.BOOSTS) {
            BoostsHost(viewModel)
        } else if (currentOverlay.subScreen == SettingsSubScreen.LICENSES) {
            LicensesScreen(onBack = { viewModel.navigateSettingsBack() })
        } else {
            val hasSyncPassphrase = viewModel.hasSyncPassphrase.collectAsState().value
            val savedAddresses = viewModel.savedAddresses.collectAsState().value
            SettingsScreen(
                subScreen = currentOverlay.subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                includeBetaUpdates = includeBetaUpdates,
                onCheckForUpdates = { viewModel.checkForUpdates() },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onCancelUpdateDownload = { viewModel.cancelUpdateDownload() },
                onInstallUpdate = { viewModel.installPendingUpdate() },
                onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                onOpenPlayListing = { viewModel.openPlayListing() },
                onSetAutoCheckUpdates = { viewModel.setAutoCheckUpdates(it) },
                onSetShowUpdatePopup = { viewModel.setShowUpdatePopup(it) },
                onSetIncludeBetaUpdates = { viewModel.setIncludeBetaUpdates(it) },
                settings = settings,
                accountState = accountState,
                bookmarksCount = bookmarks.size,
                historyCount = history.size,
                openTabsCount = tabs.count { !it.isIncognito },
                shortcutsCount = shortcuts.size,
                downloadsCount = downloads.size,
                onBack = { viewModel.navigateSettingsBack() },
                onNavigateSubScreen = { sub -> viewModel.navigateSettingsSubScreen(sub) },
                onOpenDeleteBrowsingData = { viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData) },
                onUpdateSettings = { transform -> viewModel.updateSettings(transform) },
                onSignInShiira = { _, _, _ -> viewModel.startShiiraSignIn() },
                onUpdateShiiraProfile = { name, email, color ->
                    viewModel.updateShiiraProfile(name, email, color)
                },
                onSignOutShiira = { viewModel.signOutShiiraAccount() },
                onUpdateShiiraSync = { transform -> viewModel.updateShiiraSync(transform) },
                onSyncNow = { viewModel.triggerManualSync() },
                etpBlockedCount = etpBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetEtpBlockedCount = { GeckoEngineController.resetEtpBlockedCount() },
                onForgetSitePermission = { origin, permission -> viewModel.forgetSitePermission(origin, permission) },
                onForgetAllSitePermissions = { viewModel.forgetAllSitePermissions() },
                onToggleSiteNotification = { origin, allowed -> viewModel.setSiteNotificationAllowed(origin, allowed) },
                onRequestOsNotificationPermission = { cb -> viewModel.requestOsNotificationPermission(cb) },
                credentials = credentials,
                onSaveCredential = { id, origin, username, plainPassword ->
                    viewModel.saveManualCredential(id, origin, username, plainPassword)
                },
                onDeleteCredential = { id -> viewModel.deleteCredential(id) },
                onDeleteAllCredentials = { viewModel.deleteAllCredentials() },
                savedAddresses = savedAddresses,
                onSaveAddress = { addr -> viewModel.saveAddress(addr) },
                onDeleteAddress = { id -> viewModel.deleteAddress(id) },
                activeTab = activeTab,
                deviceDefaultUserAgent = GeckoEngineController.buildGeckoUserAgent(isDesktop = activeTab.isDesktopSite),
                effectiveUserAgent = com.skonester.shiira.browser.browser.gecko.GeckoSessionSettingsMapper.resolveEffectiveUserAgent(activeTab),
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onApplicationVersionClick = { viewModel.onApplicationVersionTapped() },
                onSetDeveloperOptionsMasterEnabled = { enabled ->
                    viewModel.setDeveloperOptionsMasterEnabled(enabled)
                },
                onSetRemoteDebuggingEnabled = { enabled ->
                    viewModel.setRemoteDebuggingEnabled(enabled)
                },
                onResetDeveloperSettings = {
                    viewModel.resetDeveloperSettings()
                    val resetTab = activeTab.copy(
                        userAgentPreset = com.skonester.shiira.browser.data.UserAgentPreset.DEFAULT,
                        customUserAgent = ""
                    )
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.applyUserAgentForTab(
                        tab = resetTab,
                        settings = settings,
                        reloadIfOpen = false
                    )
                },
                onEvaluateConsoleSnippet = { snippet ->
                    viewModel.evaluateConsoleSnippet(snippet = snippet)
                },
                onClearConsole = { viewModel.clearConsole() },
                onClearDevErrors = { viewModel.clearDevErrors() },
                onApplyUserAgent = { preset, customUa ->
                    viewModel.applyUserAgentToActiveTab(preset, customUa) { updatedTab ->
                        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.applyUserAgentForTab(
                            tab = updatedTab,
                            settings = settings,
                            reloadIfOpen = true
                        )
                    }
                },
                onShowSnackbar = { msg -> viewModel.showSnackbar(msg) },
                onOpenService = { serviceId -> viewModel.openOverlay(BrowserOverlay.Service(serviceId)) },
                onOpenGeckoDiagnostics = {
                    viewModel.openUrlInActiveTab(GeckoEngineController.ABOUT_GECKO_URL)
                },
                onBrowseAmoInGeckoTab = { amoUrl ->
                    viewModel.createNewTab(
                        url = amoUrl,
                        isIncognito = activeTab.isIncognito,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPage = { extUrl, extTitle ->
                    val allowPrivateExt = activeTab.isIncognito &&
                        com.skonester.shiira.browser.browser.gecko.ExtensionManager.extensions.value.any { ext ->
                            val base = ext.metaData.baseUrl
                            !base.isNullOrBlank() &&
                                extUrl.startsWith(base, ignoreCase = true) &&
                                ext.metaData.allowedInPrivateBrowsing == true
                        }
                    viewModel.createNewTab(
                        url = extUrl,
                        isIncognito = allowPrivateExt,
                        initialTitle = extTitle,
                        openerTabId = activeTab.id
                    )
                },
                onOpenExtensionPopupById = { extId ->
                    val ext = com.skonester.shiira.browser.browser.gecko.ExtensionManager.extensions.value
                        .firstOrNull { it.id == extId }
                    if (ext != null) {
                        viewModel.closeOverlay()
                        val opened = com.skonester.shiira.browser.browser.gecko.ExtensionActionController.openExtensionPopupOrOptions(
                            context = context,
                            extension = ext,
                            activeTabId = activeTab.id
                        )
                        if (!opened) {
                            viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                        }
                    }
                },
                hasSyncPassphrase = hasSyncPassphrase,
                onSetSyncPassphrase = { phrase -> viewModel.setSyncPassphrase(phrase) },
                onOpenUrl = { url -> viewModel.openUrlInActiveTab(url) }
            )
        }

        is BrowserOverlay.Service -> {
            val activeProfileId = viewModel.activeProfile.collectAsState().value.id
            ServiceScreen(
                serviceId = currentOverlay.id,
                activeProfileId = activeProfileId,
                settings = settings,
                onClose = { viewModel.closeOverlay() },
                onOpenInRealTab = { url ->
                    viewModel.createNewTab(url = url, isIncognito = false)
                    viewModel.closeOverlay()
                },
                onSitePermissionRequest = { tabId, origin, perm, cb ->
                    viewModel.onSitePermissionRequest(tabId, origin, perm, cb)
                }
            )
        }

        is BrowserOverlay.BrowserAlerts -> {
            val announcements = viewModel.browserAnnouncements.collectAsState().value
            val isLoadingAnnouncements = viewModel.isLoadingAnnouncements.collectAsState().value
            val isLoadingMoreAnnouncements = viewModel.isLoadingMoreAnnouncements.collectAsState().value
            val hasMoreAnnouncements = viewModel.hasMoreAnnouncements.collectAsState().value
            val announcementsError = viewModel.announcementsError.collectAsState().value
            val recentWebNotifications = WebNotificationManager.recentNotifications.collectAsState().value
            com.skonester.shiira.browser.ui.screens.BrowserAlertsScreen(
                updateState = updateState,
                announcements = announcements,
                isLoadingAnnouncements = isLoadingAnnouncements,
                isLoadingMoreAnnouncements = isLoadingMoreAnnouncements,
                hasMoreAnnouncements = hasMoreAnnouncements,
                announcementsError = announcementsError,
                settings = settings,
                etpBlockedCount = etpBlockedCount,
                recentWebNotifications = recentWebNotifications,
                focusReleaseTag = currentOverlay.focusReleaseTag,
                onClearRecentWebNotifications = { WebNotificationManager.clearRecentNotifications() },
                onBack = { viewModel.closeOverlay() },
                onRefresh = { viewModel.loadBrowserAnnouncements(forceRefresh = true) },
                onLoadMore = { viewModel.loadMoreBrowserAnnouncements() },
                onMarkAllRead = { viewModel.markBrowserAlertsSeen() },
                onCheckForUpdates = { viewModel.checkForUpdates(silent = false) },
                onDownloadUpdate = { viewModel.downloadUpdate() },
                onCancelDownload = { viewModel.cancelUpdateDownload() },
                onInstallUpdate = { viewModel.installPendingUpdate() },
                onOpenUpdateSheet = { viewModel.openUpdateSheet() },
                onOpenUrl = { url ->
                    viewModel.closeOverlay()
                    viewModel.openUrlInActiveTab(url)
                },
                onOpenWebsiteNotificationsSettings = {
                    viewModel.openOverlay(
                        BrowserOverlay.Settings(
                            subScreen = SettingsSubScreen.NOTIFICATIONS,
                            closeOnBack = true
                        )
                    )
                }
            )
        }
    }
}
