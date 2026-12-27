package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.shiiraPastelPair
import com.skonester.shiira.browser.ui.screens.settings.ShiiraSettingsHome
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalCompactDensity
import com.skonester.shiira.browser.ui.theme.LocalExpressivePastelCards
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    accountState: ShiiraAccountState,
    bookmarksCount: Int,
    historyCount: Int,
    openTabsCount: Int,
    shortcutsCount: Int,
    downloadsCount: Int,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onSignInShiira: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onUpdateShiiraProfile: (displayName: String, email: String, avatarColorHex: Long) -> Unit,
    onSignOutShiira: () -> Unit,
    onUpdateShiiraSync: ((ShiiraAccountState) -> ShiiraAccountState) -> Unit,
    onSyncNow: () -> Unit,
    etpBlockedCount: Long = 0,
    sitePermissionDecisions: List<com.skonester.shiira.browser.data.SitePermissionDecision> = emptyList(),
    onResetEtpBlockedCount: () -> Unit = {},
    onForgetSitePermission: (String, com.skonester.shiira.browser.data.SitePermission) -> Unit = { _, _ -> },
    onForgetAllSitePermissions: () -> Unit = {},
    onToggleSiteNotification: (String, Boolean) -> Unit = { _, _ -> },
    onRequestOsNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(false) },
    updateState: com.skonester.shiira.browser.updater.UpdateState = com.skonester.shiira.browser.updater.UpdateState.Idle,
    autoCheckUpdates: Boolean = true,
    showUpdatePopup: Boolean = true,
    includeBetaUpdates: Boolean = false,
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: () -> Unit = {},
    onInstallUpdate: () -> Unit = {},
    onOpenPlayListing: () -> Unit = {},
    onSetAutoCheckUpdates: (Boolean) -> Unit = {},
    onSetShowUpdatePopup: (Boolean) -> Unit = {},
    onSetIncludeBetaUpdates: (Boolean) -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    credentials: List<com.skonester.shiira.browser.data.CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    savedAddresses: List<com.skonester.shiira.browser.data.SavedAddress>? = null,
    onSaveAddress: ((com.skonester.shiira.browser.data.SavedAddress) -> Unit)? = null,
    onDeleteAddress: ((String) -> Unit)? = null,
    activeTab: BrowserTab = BrowserTab(),
    deviceDefaultUserAgent: String = "",
    effectiveUserAgent: String = "",
    consoleEntries: List<DeveloperModeTools.ConsoleEntry> = emptyList(),
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry> = emptyList(),
    onApplicationVersionClick: () -> Unit = {},
    onSetDeveloperOptionsMasterEnabled: (Boolean) -> Unit = {},
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit = {},
    onResetDeveloperSettings: () -> Unit = {},
    onEvaluateConsoleSnippet: (String) -> Unit = {},
    onClearConsole: () -> Unit = {},
    onClearDevErrors: () -> Unit = {},
    onApplyUserAgent: (UserAgentPreset, String) -> Unit = { _, _ -> },
    onShowSnackbar: (String) -> Unit = {},
    onOpenService: (ServiceId) -> Unit = {},
    onOpenGeckoDiagnostics: () -> Unit = {},
    onBrowseAmoInGeckoTab: (String) -> Unit = {},
    onOpenExtensionPage: (url: String, title: String) -> Unit = { url, _ -> onBrowseAmoInGeckoTab(url) },
    onOpenExtensionPopupById: (String) -> Unit = {},
    hasSyncPassphrase: Boolean = false,
    onSetSyncPassphrase: (String?) -> Unit = {},
    onOpenUrl: (String) -> Unit = {},
    onOpenPairDrop: (String?) -> Unit = {}
) {
    BackHandler { onBack() }

    when (subScreen) {
        SettingsSubScreen.EXTENSIONS -> {
            ExtensionsScreen(
                settings = settings,
                onBack = onBack,
                onUpdateSettings = onUpdateSettings,
                onBrowseAmoInGeckoTab = onBrowseAmoInGeckoTab,
                onOpenExtensionPage = onOpenExtensionPage,
                onOpenExtensionPopup = { ext -> onOpenExtensionPopupById(ext.id) },
                onShowSnackbar = onShowSnackbar
            )
        }

        // Shiira: the account route opens Devices (sending with PairDrop);
        // Bansify Account, Sync and services are not part of Shiira.
        SettingsSubScreen.SHIIRA_ACCOUNT, SettingsSubScreen.SHIIRA_SERVICES -> {
            ShiiraDevicesScreen(
                activeTabUrl = activeTab.url,
                activeTabIsIncognito = activeTab.isIncognito,
                onBack = onBack,
                onOpenPairDrop = onOpenPairDrop,
                onShowSnackbar = onShowSnackbar
            )
        }

        // Bansify's feedback and report screens post to Bansify's servers; Shiira
        // sends people to its GitHub issues instead.
        SettingsSubScreen.FEEDBACK, SettingsSubScreen.BUG_REPORT, SettingsSubScreen.MY_REPORTS -> {
            ShiiraIssuesScreen(onBack = onBack, onOpenUrl = onOpenUrl)
        }


        SettingsSubScreen.HELP_SUPPORT -> {
            com.skonester.shiira.browser.ui.screens.support.HelpSupportScreen(
                settings = settings,
                etpBlockedCount = etpBlockedCount,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onShowSnackbar = onShowSnackbar,
                onOpenPublicReports = {
                    onOpenUrl(com.skonester.shiira.browser.data.CommunityReportApi.PUBLIC_REPORTS_URL)
                }
            )
        }




        SettingsSubScreen.COMMUNITY_CREDITS -> {
            com.skonester.shiira.browser.ui.screens.support.CommunityCreditsScreen(
                onBack = onBack,
                onOpenUrl = onOpenUrl
            )
        }

        SettingsSubScreen.DEVELOPER_OPTIONS,
        SettingsSubScreen.DEV_REMOTE_DEBUGGING,
        SettingsSubScreen.DEV_JS_CONSOLE,
        SettingsSubScreen.DEV_PAGE_SOURCE,
        SettingsSubScreen.DEV_DEVICE_INFO,
        SettingsSubScreen.DEV_USER_AGENT,
        SettingsSubScreen.DEV_SITE_DATA,
        SettingsSubScreen.DEV_ERROR_LOG,
        SettingsSubScreen.APP_CRASH_LOGS -> {
            DeveloperOptionsScreenContent(
                subScreen = subScreen,
                settings = settings,
                activeTab = activeTab,
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                effectiveUserAgent = effectiveUserAgent,
                consoleEntries = consoleEntries,
                devErrorEntries = devErrorEntries,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onSetMasterEnabled = onSetDeveloperOptionsMasterEnabled,
                onSetShowDevToolsInMenu = { enabled ->
                    onUpdateSettings { it.copy(showDeveloperToolsInMenu = enabled) }
                },
                onSetRemoteDebuggingEnabled = onSetRemoteDebuggingEnabled,
                onResetDeveloperSettings = onResetDeveloperSettings,
                onEvaluateConsoleSnippet = onEvaluateConsoleSnippet,
                onClearConsole = onClearConsole,
                onClearDevErrors = onClearDevErrors,
                onApplyUserAgent = onApplyUserAgent,
                onShowSnackbar = onShowSnackbar
            )
        }

        SettingsSubScreen.MAIN -> {
            ShiiraSettingsHome(
                settings = settings,
                appVersion = com.skonester.shiira.browser.BuildConfig.VERSION_NAME,
                preferenceCount = 21,
                onBack = onBack,
                onNavigate = onNavigateSubScreen,
                onReplayOnboarding = {
                    onUpdateSettings { it.copy(onboardingCompleted = false) }
                }
            )
        }

        else -> {
            SettingsSubScreenContent(
                subScreen = subScreen,
                updateState = updateState,
                autoCheckUpdates = autoCheckUpdates,
                showUpdatePopup = showUpdatePopup,
                includeBetaUpdates = includeBetaUpdates,
                onCheckForUpdates = onCheckForUpdates,
                onDownloadUpdate = onDownloadUpdate,
                onInstallUpdate = onInstallUpdate,
                onOpenPlayListing = onOpenPlayListing,
                onSetAutoCheckUpdates = onSetAutoCheckUpdates,
                onSetShowUpdatePopup = onSetShowUpdatePopup,
                onSetIncludeBetaUpdates = onSetIncludeBetaUpdates,
                onCancelUpdateDownload = onCancelUpdateDownload,
                onOpenUpdateSheet = onOpenUpdateSheet,
                settings = settings,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onOpenDeleteBrowsingData = onOpenDeleteBrowsingData,
                onUpdateSettings = onUpdateSettings,
                etpBlockedCount = etpBlockedCount,
                sitePermissionDecisions = sitePermissionDecisions,
                onResetEtpBlockedCount = onResetEtpBlockedCount,
                onForgetSitePermission = onForgetSitePermission,
                onForgetAllSitePermissions = onForgetAllSitePermissions,
                onToggleSiteNotification = onToggleSiteNotification,
                onRequestOsNotificationPermission = onRequestOsNotificationPermission,
                credentials = credentials,
                onSaveCredential = onSaveCredential,
                onDeleteCredential = onDeleteCredential,
                onDeleteAllCredentials = onDeleteAllCredentials,
                savedAddresses = savedAddresses,
                onSaveAddress = onSaveAddress,
                onDeleteAddress = onDeleteAddress,
                onApplicationVersionClick = onApplicationVersionClick,
                onOpenGeckoDiagnostics = onOpenGeckoDiagnostics,
                activeTab = activeTab,
                onShowSnackbar = onShowSnackbar,
                onOpenUrl = onOpenUrl
            )
        }
    }
}

@Composable
fun ExpressiveSettingsSectionTitle(title: String) {
    val isDark = LocalIsDarkBrowserTheme.current
    val accent = MaterialTheme.colorScheme.primary
    Text(
        text = title.uppercase(),
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 2.dp, top = 12.dp, bottom = 8.dp)
    )
}

@Composable
fun ExpressiveSettingsCardRow(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String? = null,
    testTag: String = "",
    icon: ImageVector? = null,
    pastel: ShiiraPastelPair = shiiraPastelPair(index),
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val expressivePastel = LocalExpressivePastelCards.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val badgeBg = if (expressivePastel) {
        pastel.container
    } else {
        if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest
    }
    val badgeFg = if (expressivePastel) {
        pastel.onContainer
    } else {
        MaterialTheme.colorScheme.primary
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .then(if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(badgeBg, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = badgeFg,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        color = onVariant,
                        fontSize = 13.sp
                    )
                }
            }
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = onVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
