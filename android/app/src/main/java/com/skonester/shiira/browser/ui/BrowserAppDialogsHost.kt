package com.skonester.shiira.browser.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.PendingPasswordCapture
import com.skonester.shiira.browser.data.ReadingModeContent
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.data.WebAppManifestInfo
import com.skonester.shiira.browser.ui.components.AddToHomeScreenDialog
import com.skonester.shiira.browser.ui.components.BookmarkEditDialog
import com.skonester.shiira.browser.ui.components.PageInfoBottomSheet
import com.skonester.shiira.browser.ui.components.ReadingModeOverlay
import com.skonester.shiira.browser.ui.components.SavePasswordBottomSheet
import com.skonester.shiira.browser.ui.components.SitePermissionDialog
import com.skonester.shiira.browser.viewmodel.*

@Composable
internal fun BrowserAppDialogsAndSheetsHost(
    viewModel: BrowserViewModel,
    activeTab: BrowserTab,
    settings: BrowserSettings,
    isDarkNow: Boolean,
    pendingPermission: PendingSitePermission?,
    onRequestOsPermission: (String, Boolean) -> Unit,
    signInError: String?,
    readingMode: ReadingModeContent?,
    showPageInfo: Boolean,
    editingBookmark: BookmarkEntity?,
    pendingPasswordCapture: PendingPasswordCapture?,
    pendingHomeScreenShortcut: WebAppManifestInfo?
) {
    val context = LocalContext.current

    // Shiira: pages sent from paired devices (PeerPayload Connect), opened only on request.
    IncomingLinkDialogHost(onOpen = { url, title -> viewModel.createNewTab(url = url, initialTitle = title) })

    pendingPermission?.let { pending ->
        SitePermissionDialog(
            pending = pending,
            onAnswer = { grant, remember ->
                if (!grant) {
                    viewModel.answerPendingPermission(false, remember)
                } else {
                    val androidPermission = when (pending.permission) {
                        SitePermission.CAMERA -> Manifest.permission.CAMERA
                        SitePermission.MICROPHONE -> Manifest.permission.RECORD_AUDIO
                        SitePermission.LOCATION -> Manifest.permission.ACCESS_FINE_LOCATION
                        SitePermission.NOTIFICATIONS ->
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                Manifest.permission.POST_NOTIFICATIONS
                            } else {
                                null
                            }
                    }
                    val alreadyGranted = androidPermission == null ||
                        ContextCompat.checkSelfPermission(context, androidPermission) ==
                        PackageManager.PERMISSION_GRANTED
                    if (alreadyGranted) {
                        viewModel.answerPendingPermission(true, remember)
                    } else {
                        onRequestOsPermission(androidPermission, remember)
                    }
                }
            }
        )
    }

    val pendingExternalApp = viewModel.pendingExternalAppPrompt.collectAsState().value
    pendingExternalApp?.let { request ->
        com.skonester.shiira.browser.ui.components.ExternalAppHandoffDialog(
            pending = request,
            onAnswer = { openApp, alwaysOpen, openInBrowserInstead ->
                viewModel.answerPendingExternalAppPrompt(
                    openApp = openApp,
                    alwaysOpen = alwaysOpen,
                    openInBrowserInstead = openInBrowserInstead
                )
            }
        )
    }

    signInError?.let { detail ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissSignInError() },
            title = { Text(stringResource(R.string.dialog_signin_failed_title)) },
            text = {
                Text(detail + "\n\nApp " + BuildConfig.VERSION_NAME)
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissSignInError() }) {
                    Text(stringResource(R.string.dialog_close_button))
                }
            }
        )
    }

    readingMode?.let { article ->
        ReadingModeOverlay(
            content = article,
            initialDark = isDarkNow,
            onClose = { viewModel.closeReadingMode() }
        )
    }

    val activeNativeVideo = viewModel.activeNativeVideoPlayer.collectAsState().value
    if (activeNativeVideo != null) {
        com.skonester.shiira.browser.ui.components.NativeVideoPlayerOverlay(
            title = activeNativeVideo.title.ifBlank { activeTab.title },
            directVideoUrl = activeNativeVideo.videoUrl,
            activeTabId = activeNativeVideo.tabId.ifBlank { activeTab.id },
            userAgent = com.skonester.shiira.browser.browser.GeckoEngineController.buildGeckoUserAgent(isDesktop = activeTab.isDesktopSite),
            onClose = {
                viewModel.closeNativeVideoPlayer()
            }
        )
    }

    if (showPageInfo && !activeTab.isNewTab) {
        PageInfoBottomSheet(
            tab = activeTab,
            cookiesAllowed = settings.cookiesEnabled,
            onToggleSiteGeckoEtp = { enabled ->
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.updateSettingsForAll(viewModel.tabs.value, settings)
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url,
                    bypassCache = true
                )
                viewModel.showSnackbar(
                    if (enabled) "Gecko ETP enabled for this site" else "Gecko ETP bypassed for this site"
                )
            },
            onDismiss = { viewModel.setPageInfoVisible(false) },
            onClearSiteData = {
                viewModel.clearSiteDataForActiveSite {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                        activeTab.id,
                        fallbackUrl = activeTab.url,
                        bypassCache = true
                    )
                }
            },
            onOpenSiteSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SITE_SETTINGS))
            },
            onShareUrl = { shareBrowserText(context, activeTab.title, activeTab.url) }
        )
    }

    val showExtensionsSheet = viewModel.showExtensionsToolbarSheet.collectAsState().value
    if (showExtensionsSheet) {
        com.skonester.shiira.browser.ui.components.ExtensionToolbarBottomSheet(
            activeTab = activeTab,
            onDismiss = { viewModel.setExtensionsToolbarSheetVisible(false) },
            onReloadActiveTab = {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url
                )
            },
            onOpenExtensionPopup = { ext ->
                val opened = com.skonester.shiira.browser.browser.gecko.ExtensionActionController.openExtensionPopupOrOptions(
                    context = context,
                    extension = ext,
                    activeTabId = activeTab.id
                )
                if (!opened) {
                    viewModel.showSnackbar("This extension does not provide a popup panel or options page")
                }
            },
            onOpenExtensionOptions = { extUrl, extTitle ->
                val allowPrivate = activeTab.isIncognito &&
                    com.skonester.shiira.browser.browser.gecko.ExtensionManager.extensions.value.any { ext ->
                        val base = ext.metaData.baseUrl
                        !base.isNullOrBlank() &&
                            extUrl.startsWith(base, ignoreCase = true) &&
                            ext.metaData.allowedInPrivateBrowsing == true
                    }
                viewModel.createNewTab(
                    url = extUrl,
                    isIncognito = allowPrivate,
                    initialTitle = extTitle,
                    openerTabId = activeTab.id
                )
            },
            onOpenExtensionsManager = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
            },
            onBrowseAmoStore = {
                viewModel.createNewTab(
                    url = com.skonester.shiira.browser.browser.gecko.ExtensionManager.AMO_ANDROID_STORE_URL,
                    isIncognito = activeTab.isIncognito,
                    openerTabId = activeTab.id
                )
            },
            onShowSnackbar = { msg -> viewModel.showSnackbar(msg) }
        )
    }

    val activeExtPopup = com.skonester.shiira.browser.browser.gecko.ExtensionActionController
        .activePopup
        .collectAsState()
        .value
    val extIcons = com.skonester.shiira.browser.browser.gecko.ExtensionActionController
        .extensionIcons
        .collectAsState()
        .value
    activeExtPopup?.let { popup ->
        com.skonester.shiira.browser.ui.components.ExtensionPopupSheet(
            popup = popup,
            iconBitmap = extIcons[popup.extensionId],
            onOpenOptionsPage = { url, title ->
                val allowPrivate = activeTab.isIncognito &&
                    com.skonester.shiira.browser.browser.gecko.ExtensionManager.extensions.value
                        .firstOrNull { it.id == popup.extensionId }
                        ?.metaData?.allowedInPrivateBrowsing == true
                viewModel.createNewTab(
                    url = url,
                    isIncognito = allowPrivate,
                    initialTitle = title,
                    openerTabId = activeTab.id
                )
            },
            onDismiss = {
                com.skonester.shiira.browser.browser.gecko.ExtensionActionController.dismissPopup()
            }
        )
    }

    val activeInAppDoc = viewModel.activeInAppDocument.collectAsState().value
    if (activeInAppDoc != null) {
        com.skonester.shiira.browser.ui.components.InAppDocumentViewerOverlay(
            document = activeInAppDoc,
            onClose = { viewModel.closeInAppDocument() }
        )
    }

    editingBookmark?.let { bm ->
        BookmarkEditDialog(
            bookmark = bm,
            onDismiss = { viewModel.startEditingBookmark(null) },
            onSave = { id, title, url, folder ->
                viewModel.saveBookmark(id, title, url, folder)
            },
            onDelete = { id -> viewModel.deleteBookmark(id) }
        )
    }

    pendingPasswordCapture?.let { capture ->
        SavePasswordBottomSheet(
            capture = capture,
            onDismiss = { viewModel.dismissPendingPasswordCapture(neverSaveForSite = false) },
            onNeverSave = { viewModel.dismissPendingPasswordCapture(neverSaveForSite = true) },
            onConfirmSave = { username, plainPassword ->
                viewModel.confirmSavePendingPassword(username, plainPassword)
            }
        )
    }

    val pendingPasskeyPrompt = com.skonester.shiira.browser.browser.gecko.PasskeyVaultBridge
        .pendingPrompt
        .collectAsState()
        .value
    pendingPasskeyPrompt?.let { prompt ->
        com.skonester.shiira.browser.ui.components.PasskeyPromptSheet(
            prompt = prompt,
            onDismissCancel = {
                com.skonester.shiira.browser.browser.gecko.PasskeyVaultBridge.cancel(prompt.requestId)
            },
            onUseOtherProvider = {
                com.skonester.shiira.browser.browser.gecko.PasskeyVaultBridge.fallbackToOtherProvider(prompt.requestId)
            }
        )
    }

    pendingHomeScreenShortcut?.let { manifestInfo ->
        AddToHomeScreenDialog(
            manifestInfo = manifestInfo,
            onDismiss = { viewModel.dismissAddToHomeScreenSheet() },
            onConfirmAdd = { label, startUrl, mode ->
                viewModel.dismissAddToHomeScreenSheet()
                createBrowserLauncherShortcut(context, viewModel, activeTab, label, startUrl, mode)
            }
        )
    }

    val showProfileSwitcher = viewModel.showProfileSwitcherSheet.collectAsState().value
    if (showProfileSwitcher) {
        val profiles = viewModel.profiles.collectAsState().value
        val activeProfile = viewModel.activeProfile.collectAsState().value
        val profileAccounts = viewModel.profileAccounts.collectAsState().value
        com.skonester.shiira.browser.ui.components.ProfileSwitcherBottomSheet(
            profiles = profiles,
            activeProfile = activeProfile,
            profileAccounts = profileAccounts,
            onDismiss = { viewModel.setProfileSwitcherVisible(false) },
            onSelectProfile = { profileId -> viewModel.switchBrowserProfile(profileId) },
            onCreateProfile = { name, colorHex ->
                viewModel.createAndSwitchBrowserProfile(name = name, colorHex = colorHex)
            },
            onCreateProfileAndSignIn = { colorHex ->
                viewModel.createAndSwitchBrowserProfile(
                    name = "Profile ${profiles.size + 1}",
                    colorHex = colorHex,
                    startSignInAfterCreate = true
                )
            },
            onRenameProfile = { profileId, newName ->
                viewModel.renameBrowserProfile(profileId, newName)
            },
            onDeleteProfile = { profileId -> viewModel.deleteBrowserProfile(profileId) },
            onSignInActiveProfile = { viewModel.startShiiraSignIn() },
            onOpenAccountSettings = {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.SHIIRA_ACCOUNT))
            }
        )
    }

    val showUpdateSheet = viewModel.showUpdateSheet.collectAsState().value
    val currentUpdateState = viewModel.updateState.collectAsState().value
    val activeRelease = viewModel.activeUpdateRelease()
    if (showUpdateSheet && activeRelease != null) {
        com.skonester.shiira.browser.ui.components.UpdateAvailableSheet(
            updateState = currentUpdateState,
            release = activeRelease,
            currentVersionName = BuildConfig.VERSION_NAME,
            currentVersionCode = BuildConfig.VERSION_CODE,
            onDownloadAndInstall = { viewModel.downloadUpdate() },
            onCancelDownload = { viewModel.cancelUpdateDownload() },
            onInstallReady = { viewModel.installPendingUpdate() },
            onAboutThisUpdate = { rel -> viewModel.openAboutThisUpdate(rel) },
            onDismiss = { viewModel.dismissUpdateSheet() }
        )
    }

    val pendingExtensionInstall = com.skonester.shiira.browser.browser.gecko.ExtensionManager
        .pendingInstallPrompt
        .collectAsState()
        .value
    pendingExtensionInstall?.let { prompt ->
        com.skonester.shiira.browser.ui.components.ExtensionInstallDialog(prompt = prompt)
    }

    val pendingUserscriptInstall = com.skonester.shiira.browser.browser.gecko.UserscriptManager
        .pendingInstallPrompt
        .collectAsState()
        .value
    pendingUserscriptInstall?.let { prompt ->
        com.skonester.shiira.browser.ui.components.UserscriptInstallDialog(prompt = prompt)
    }

    val pendingDownloadConfirm = viewModel.pendingDownloadConfirm.collectAsState().value
    pendingDownloadConfirm?.let { req ->
        com.skonester.shiira.browser.ui.components.DownloadConfirmDialog(
            request = req,
            onConfirm = { finalName -> viewModel.confirmPendingDownload(finalName) },
            onCancel = { viewModel.cancelPendingDownload() }
        )
    }

    val peek by viewModel.peek.collectAsState()
    val arcState by viewModel.arcState.collectAsState()
    com.skonester.shiira.browser.ui.components.GeckoOverlayHosts(
        onOpenInNewTab = { url, incog ->
            viewModel.createNewTab(
                url = url,
                isIncognito = incog,
                openerTabId = activeTab.id
            )
        },
        onCopyLink = { url -> copyBrowserUrlToClipboard(context, viewModel, url) },
        onShareLink = { title, url -> shareBrowserText(context, title, url) },
        onDownloadUrl = { url, suggestedName, incog ->
            viewModel.enqueueDirectDownload(
                url = url,
                suggestedFileName = suggestedName,
                isIncognito = incog
            )
        },
        onPeek = if (peek == null) { url -> viewModel.openPeek(url) } else null,
        onOpenInSplit = if (peek == null) { url -> viewModel.openLinkInSplit(url) } else null,
        onOpenInSpace = if (arcState.spaces.size > 1) {
            { url -> viewModel.showArcMenu(com.skonester.shiira.browser.arc.SidebarMenu.PickSpace(link = url)) }
        } else null
    )

    com.skonester.shiira.browser.ui.components.GeckoPromptDialogHost()
}
