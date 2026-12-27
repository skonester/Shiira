package com.skonester.shiira.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.SitePermissionDecision
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.components.buildScallop12Path
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.screens.settings.SoundVibrationSettingsSection
import com.skonester.shiira.browser.ui.screens.settings.TvSettingsSection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.ui.theme.resolveDeviceFormFactor
import com.skonester.shiira.browser.updater.UpdateState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSubScreenContent(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onOpenDeleteBrowsingData: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    etpBlockedCount: Long = 0,
    sitePermissionDecisions: List<SitePermissionDecision> = emptyList(),
    onResetEtpBlockedCount: () -> Unit = {},
    onForgetSitePermission: (String, com.skonester.shiira.browser.data.SitePermission) -> Unit = { _, _ -> },
    onForgetAllSitePermissions: () -> Unit = {},
    onToggleSiteNotification: (String, Boolean) -> Unit = { _, _ -> },
    onRequestOsNotificationPermission: ((Boolean) -> Unit) -> Unit = { it(false) },
    updateState: UpdateState = UpdateState.Idle,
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
    credentials: List<CredentialEntity> = emptyList(),
    onSaveCredential: (id: Long, origin: String, username: String, plainPassword: String) -> Unit = { _, _, _, _ -> },
    onDeleteCredential: (Long) -> Unit = {},
    onDeleteAllCredentials: () -> Unit = {},
    savedAddresses: List<com.skonester.shiira.browser.data.SavedAddress>? = null,
    onSaveAddress: ((com.skonester.shiira.browser.data.SavedAddress) -> Unit)? = null,
    onDeleteAddress: ((String) -> Unit)? = null,
    onApplicationVersionClick: () -> Unit = {},
    onOpenGeckoDiagnostics: () -> Unit = {},
    activeTab: BrowserTab = BrowserTab(),
    onShowSnackbar: (String) -> Unit = {},
    onOpenUrl: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val tokens = ShiiraTokens
    val isDarkTokens = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val pageCanvas = expressiveCanvasColor()

    val siteSettingsAllowedCount = remember(settings) {
        listOf(
            settings.javascriptEnabled,
            settings.cookiesEnabled,
            settings.popupsAllowed,
            settings.defaultDesktopSite,
            settings.mediaAutoplayEnabled
        ).count { it }
    }
    val siteSettingsBlockedCount = 5 - siteSettingsAllowedCount

    val config = LocalConfiguration.current
    val resolvedFormFactor = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)

    val heroSpec: SubScreenHeroSpec? = resolveSubScreenHeroSpec(
        subScreen = subScreen,
        settings = settings,
        resolvedFormFactor = resolvedFormFactor,
        siteSettingsAllowedCount = siteSettingsAllowedCount,
        siteSettingsBlockedCount = siteSettingsBlockedCount,
        etpBlockedCount = etpBlockedCount,
        credentialsCount = credentials.size
    )

    val geckoEngineVersion = GeckoEngineController.GECKO_RELEASE_VERSION
    val geckoEngineDisplay = "Mozilla GeckoView ($geckoEngineVersion)"

    val activePastel = heroSpec?.pastel ?: ShiiraPastelPalette.Peach

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides activePastel) {
        Scaffold(
            containerColor = pageCanvas,
            contentWindowInsets = WindowInsets(0, 0, 0, 0)
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(pageCanvas)
                    .drawBehind {
                        drawAmbientSettingsCanvas(
                            isDark = isDarkTokens,
                            primaryPastel = activePastel,
                            includeTopGradientWash = true
                        )
                    }
                    .stepScrollSound()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                item(key = "subscreen_header") {
                    if (subScreen == SettingsSubScreen.ABOUT) {
                        val copyFill = if (isDarkTokens) tokens.DarkContainerHighest else tokens.CardBlue.copy(alpha = 0.78f)
                        val copyStroke = if (isDarkTokens) tokens.CardBlue.copy(alpha = 0.28f) else tokens.OnCardBlue.copy(alpha = 0.14f)
                        val copyTint = if (isSimpleTheme) MaterialTheme.colorScheme.onSurfaceVariant else if (isDarkTokens) tokens.CardBlue else tokens.OnCardBlue
                        ExpressiveTopHeader(
                            title = "About Shiira",
                            onBack = onBack,
                            inScrollableList = true,
                            actions = {
                                Box(
                                    modifier = Modifier
                                        .size(if (isSimpleTheme) 48.dp else 52.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val summary = buildString {
                                                appendLine("Shiira ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                                                appendLine("Package: ${BuildConfig.APPLICATION_ID}")
                                                appendLine("Engine: $geckoEngineDisplay")
                                                appendLine("OS: Android ${Build.VERSION.RELEASE}; ${Build.MODEL}")
                                            }
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("About Shiira", summary))
                                            Toast.makeText(context, "Build info copied", Toast.LENGTH_SHORT).show()
                                        }
                                        .testTag("about_copy_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!isSimpleTheme) {
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            val flowerPath = buildScallop12Path(size)
                                            drawPath(path = flowerPath, color = copyFill)
                                            drawPath(path = flowerPath, color = copyStroke, style = Stroke(width = 1.2.dp.toPx()))
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Copy build info",
                                        tint = copyTint,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        )
                    } else if (heroSpec != null) {
                        ExpressivePastelHeroHeader(
                            title = heroSpec.title,
                            subtitle = heroSpec.subtitle,
                            icon = heroSpec.icon,
                            pastel = heroSpec.pastel,
                            onBack = onBack,
                            inScrollableList = true
                        )
                    }
                }

                when (subScreen) {
                    SettingsSubScreen.DEVICE_DISPLAY -> {
                        item(key = "device_display_content") {
                            DeviceDisplaySettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings,
                                onOpenTvSettings = { onNavigateSubScreen(SettingsSubScreen.TV_SETTINGS) }
                            )
                        }
                    }

                    SettingsSubScreen.TV_SETTINGS -> {
                        item(key = "tv_settings_content") {
                            TvSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    SettingsSubScreen.SOUND_VIBRATION -> {
                        item(key = "sound_vibration_content") {
                            SoundVibrationSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }

                    SettingsSubScreen.SEARCH_ENGINE -> {
                        settingsSearchEngineItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ADDRESS_BAR -> {
                        settingsAddressBarItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.SAFETY_CHECK -> {
                        settingsSafetyCheckItems(settings, credentials, onNavigateSubScreen)
                    }

                    SettingsSubScreen.DEFAULT_BROWSER -> {
                        settingsDefaultBrowserItems(context)
                    }

                    SettingsSubScreen.AUTOFILL -> {
                        settingsAutofillItems(
                            settings = settings,
                            credentials = credentials,
                            onUpdateSettings = onUpdateSettings,
                            onSaveCredential = onSaveCredential,
                            onDeleteCredential = onDeleteCredential,
                            onDeleteAllCredentials = onDeleteAllCredentials,
                            savedAddresses = savedAddresses,
                            onSaveAddress = onSaveAddress,
                            onDeleteAddress = onDeleteAddress,
                            activeTab = activeTab,
                            onShowSnackbar = onShowSnackbar
                        )
                    }

                    SettingsSubScreen.APPEARANCE -> {
                        settingsAppearanceItems(
                            settings = settings,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onUpdateSettings = onUpdateSettings
                        )
                    }

                    SettingsSubScreen.THEME -> {
                        settingsThemeItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                        settingsToolbarShortcutItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.HOMEPAGE -> {
                        settingsHomepageItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.TABS -> {
                        settingsTabsItems(context, settings, onUpdateSettings)
                    }

                    SettingsSubScreen.NOTIFICATIONS -> {
                        settingsNotificationsItems(
                            context = context,
                            settings = settings,
                            sitePermissionDecisions = sitePermissionDecisions,
                            onUpdateSettings = onUpdateSettings,
                            onToggleSiteNotification = onToggleSiteNotification,
                            onForgetSitePermission = onForgetSitePermission,
                            onRequestOsNotificationPermission = onRequestOsNotificationPermission,
                            onOpenUrl = onOpenUrl,
                            onShowSnackbar = onShowSnackbar
                        )
                    }

                    SettingsSubScreen.BLOCKING_PERMISSIONS -> {
                        settingsBlockingPermissionsItems(
                            settings = settings,
                            etpBlockedCount = etpBlockedCount,
                            sitePermissionDecisions = sitePermissionDecisions,
                            onUpdateSettings = onUpdateSettings,
                            onResetEtpBlockedCount = onResetEtpBlockedCount,
                            onOpenExtensions = { onNavigateSubScreen(SettingsSubScreen.EXTENSIONS) },
                            onForgetSitePermission = onForgetSitePermission,
                            onForgetAllSitePermissions = onForgetAllSitePermissions
                        )
                    }

                    SettingsSubScreen.PRIVACY_SECURITY -> {
                        settingsPrivacySecurityItems(
                            settings = settings,
                            onOpenDeleteBrowsingData = onOpenDeleteBrowsingData,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onUpdateSettings = onUpdateSettings
                        )
                    }

                    SettingsSubScreen.SAFE_BROWSING -> {
                        settingsSafeBrowsingItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                        settingsThirdPartyCookiesItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.SITE_SETTINGS -> {
                        settingsSiteSettingsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ACCESSIBILITY -> {
                        settingsAccessibilityItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.DOWNLOADS_SETTINGS -> {
                        settingsDownloadsItems(settings, onUpdateSettings)
                    }

                    SettingsSubScreen.ABOUT -> {
                        settingsAboutItems(
                            geckoEngineVersion = geckoEngineVersion,
                            geckoEngineDisplay = geckoEngineDisplay,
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
                            onApplicationVersionClick = onApplicationVersionClick,
                            onNavigateSubScreen = onNavigateSubScreen,
                            onReplayOnboarding = {
                                onUpdateSettings { it.copy(onboardingCompleted = false) }
                            },
                            onCancelUpdateDownload = onCancelUpdateDownload,
                            onOpenUpdateSheet = onOpenUpdateSheet,
                            onOpenUrl = onOpenUrl
                        )
                    }

                    SettingsSubScreen.MAIN,
                    SettingsSubScreen.SPACES,
                    SettingsSubScreen.LINK_ROUTING,
                    SettingsSubScreen.BOOSTS,
                    SettingsSubScreen.LICENSES,
                    SettingsSubScreen.EXTENSIONS,
                    SettingsSubScreen.SHIIRA_ACCOUNT,
                    SettingsSubScreen.SHIIRA_SERVICES,
                    SettingsSubScreen.HELP_SUPPORT,
                    SettingsSubScreen.FEEDBACK,
                    SettingsSubScreen.BUG_REPORT,
                    SettingsSubScreen.MY_REPORTS,
                    SettingsSubScreen.COMMUNITY_CREDITS,
                    SettingsSubScreen.DEVELOPER_OPTIONS,
                    SettingsSubScreen.DEV_REMOTE_DEBUGGING,
                    SettingsSubScreen.DEV_JS_CONSOLE,
                    SettingsSubScreen.DEV_PAGE_SOURCE,
                    SettingsSubScreen.DEV_DEVICE_INFO,
                    SettingsSubScreen.DEV_USER_AGENT,
                    SettingsSubScreen.DEV_SITE_DATA,
                    SettingsSubScreen.DEV_ERROR_LOG,
                    SettingsSubScreen.APP_CRASH_LOGS -> Unit
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }
}
