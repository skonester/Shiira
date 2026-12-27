package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.RequiresApi
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.UserAgentUtils
import com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import com.skonester.shiira.browser.updater.RemoteRelease
import com.skonester.shiira.browser.updater.UpdateChecker
import com.skonester.shiira.browser.updater.UpdateInstaller
import com.skonester.shiira.browser.updater.UpdateState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Developer Mode ---

fun BrowserViewModel.onApplicationVersionTapped() {
    val currentSettings = settings.value
    val alreadyUnlocked = currentSettings.developerModeUnlocked && currentSettings.developerOptionsEnabled
    when (val result = unlockCounter.recordTap(System.currentTimeMillis(), alreadyUnlocked)) {
        DeveloperModeTools.UnlockCounter.TapResult.AlreadyUnlocked -> {
            showSnackbar(getString(R.string.dev_mode_already_unlocked_snackbar))
        }
        DeveloperModeTools.UnlockCounter.TapResult.Silent -> Unit
        is DeveloperModeTools.UnlockCounter.TapResult.Countdown -> {
            val remaining = result.remainingTaps
            val msg = if (remaining == 1) {
                getString(R.string.dev_mode_tap_countdown_one)
            } else {
                getString(R.string.dev_mode_tap_countdown_many_fmt, remaining)
            }
            showSnackbar(msg)
        }
        DeveloperModeTools.UnlockCounter.TapResult.Unlocked -> {
            updateSettings {
                it.copy(
                    developerModeUnlocked = true,
                    developerOptionsEnabled = true
                )
            }
            showSnackbar(getString(R.string.dev_mode_unlocked_snackbar))
        }
    }
}

fun BrowserViewModel.setDeveloperOptionsMasterEnabled(enabled: Boolean) {
    if (!enabled) {
        consoleBuffer.clear()
        errorBuffer.clear()
        _consoleEntries.value = emptyList()
        _devErrorEntries.value = emptyList()
        val next = settings.value.copy(
            developerOptionsEnabled = false,
            remoteDebuggingEnabled = false
        )
        GeckoRuntimeProvider.syncSettingsIfInitialized(next)
        updateSettings {
            it.copy(
                developerOptionsEnabled = false,
                remoteDebuggingEnabled = false
            )
        }
        showSnackbar(getString(R.string.dev_options_turned_off_snackbar))
    } else {
        val next = settings.value.copy(
            developerModeUnlocked = true,
            developerOptionsEnabled = true
        )
        GeckoRuntimeProvider.syncSettingsIfInitialized(next)
        updateSettings {
            it.copy(
                developerModeUnlocked = true,
                developerOptionsEnabled = true
            )
        }
    }
}

fun BrowserViewModel.setShowDeveloperToolsInMenu(show: Boolean) {
    updateSettings {
        it.copy(showDeveloperToolsInMenu = show)
    }
}

fun BrowserViewModel.setRemoteDebuggingEnabled(enabled: Boolean) {
    val allowed = enabled && settings.value.developerOptionsEnabled
    val next = settings.value.copy(remoteDebuggingEnabled = allowed)
    GeckoRuntimeProvider.syncSettingsIfInitialized(next)
    updateSettings { it.copy(remoteDebuggingEnabled = allowed) }
}

fun BrowserViewModel.resetDeveloperSettings(onResetUserAgents: (List<BrowserTab>) -> Unit = {}) {
    consoleBuffer.clear()
    errorBuffer.clear()
    _consoleEntries.value = emptyList()
    _devErrorEntries.value = emptyList()
    unlockCounter.reset()

    _tabs.update { list ->
        list.map {
            it.copy(
                userAgentPreset = UserAgentPreset.DEFAULT,
                customUserAgent = ""
            )
        }
    }
    persistNormalTabs()
    onResetUserAgents(_tabs.value)

    val next = settings.value.copy(
        developerModeUnlocked = false,
        developerOptionsEnabled = false,
        showDeveloperToolsInMenu = false,
        remoteDebuggingEnabled = false
    )
    GeckoRuntimeProvider.syncSettingsIfInitialized(next)
    updateSettings {
        it.copy(
            developerModeUnlocked = false,
            developerOptionsEnabled = false,
            showDeveloperToolsInMenu = false,
            remoteDebuggingEnabled = false
        )
    }
    _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
    showSnackbar(getString(R.string.dev_reset_completed_snackbar))
}

fun BrowserViewModel.onConsoleMessage(
    tabId: String,
    level: DeveloperModeTools.ConsoleLevel,
    message: String,
    sourceId: String,
    lineNumber: Int
) {
    val entry = DeveloperModeTools.ConsoleEntry(
        id = consoleIdSeq.getAndIncrement(),
        tabId = tabId,
        level = level,
        message = message,
        sourceId = sourceId,
        lineNumber = lineNumber,
        timestampMs = System.currentTimeMillis()
    )
    consoleBuffer.add(entry)
    _consoleEntries.value = consoleBuffer.snapshot()
}

fun BrowserViewModel.clearConsole() {
    consoleBuffer.clear()
    _consoleEntries.value = emptyList()
}

fun BrowserViewModel.evaluateConsoleSnippet(snippet: String) {
    val clean = snippet.trim()
    if (clean.isEmpty()) return
    val tab = activeTab.value
    val cmdEntry = DeveloperModeTools.ConsoleEntry(
        id = consoleIdSeq.getAndIncrement(),
        tabId = tab.id,
        level = DeveloperModeTools.ConsoleLevel.LOG,
        message = "> $clean",
        sourceId = "console",
        lineNumber = 1,
        timestampMs = System.currentTimeMillis()
    )
    consoleBuffer.add(cmdEntry)
    _consoleEntries.value = consoleBuffer.snapshot()

    val session = GeckoSessionRegistry.getSession(tab.id)
    if (session == null || tab.isNewTab) {
        val errEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.ERROR,
            message = getString(R.string.dev_console_no_active_page),
            sourceId = "console",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(errEntry)
        _consoleEntries.value = consoleBuffer.snapshot()
        return
    }

    val wrappedJs = """
        (function() {
            try {
                var __r = eval(${org.json.JSONObject.quote(clean)});
                if (typeof console !== "undefined" && console.log) {
                    console.log(__r);
                }
            } catch (__e) {
                if (typeof console !== "undefined" && console.error) {
                    console.error(__e && __e.stack ? __e.stack : String(__e));
                }
            }
        })();
    """.trimIndent()

    runCatching {
        session.loadUri("javascript:$wrappedJs")
    }.onSuccess {
        val resultEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.LOG,
            message = "< Executed in GeckoView page context",
            sourceId = "eval",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(resultEntry)
        _consoleEntries.value = consoleBuffer.snapshot()
    }.onFailure { err ->
        val errEntry = DeveloperModeTools.ConsoleEntry(
            id = consoleIdSeq.getAndIncrement(),
            tabId = tab.id,
            level = DeveloperModeTools.ConsoleLevel.ERROR,
            message = err.message ?: "Unable to dispatch JS snippet to GeckoView session",
            sourceId = "eval",
            lineNumber = 1,
            timestampMs = System.currentTimeMillis()
        )
        consoleBuffer.add(errEntry)
        _consoleEntries.value = consoleBuffer.snapshot()
    }
}

fun BrowserViewModel.onDevErrorLogged(
    tabId: String,
    type: DeveloperModeTools.DevErrorType,
    url: String,
    code: String,
    description: String,
    isMainFrame: Boolean
) {
    val tabTitle = _tabs.value.firstOrNull { it.id == tabId }?.title.orEmpty()
    val fullDescription = if (
        type == DeveloperModeTools.DevErrorType.CRASH &&
        tabTitle.isNotBlank() &&
        !description.contains(tabTitle)
    ) {
        "$description ($tabTitle)"
    } else {
        description
    }
    val entry = DeveloperModeTools.DevErrorEntry(
        id = errorIdSeq.getAndIncrement(),
        tabId = tabId,
        type = type,
        url = url,
        code = code,
        description = fullDescription,
        isMainFrame = isMainFrame,
        timestampMs = System.currentTimeMillis()
    )
    errorBuffer.add(entry)
    _devErrorEntries.value = errorBuffer.snapshot()
}

fun BrowserViewModel.clearDevErrors() {
    errorBuffer.clear()
    _devErrorEntries.value = emptyList()
}

fun BrowserViewModel.applyUserAgentToActiveTab(
    preset: UserAgentPreset,
    customUserAgent: String,
    onApplied: (BrowserTab) -> Unit
) {
    val tab = activeTab.value
    val trimmedCustom = customUserAgent.trim()
    if (preset == UserAgentPreset.CUSTOM && !UserAgentUtils.isValidCustomUserAgent(trimmedCustom)) {
        showSnackbar(getString(R.string.dev_ua_custom_invalid_error))
        return
    }
    val updated = tab.copy(
        userAgentPreset = preset,
        customUserAgent = if (preset == UserAgentPreset.CUSTOM) trimmedCustom else tab.customUserAgent
    )
    updateTab(tab.id) { updated }
    onApplied(updated)
}

// ---- Updates -------------------------------------------------------------

fun BrowserViewModel.setAutoCheckUpdates(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setAutoCheck(enabled) }
}

fun BrowserViewModel.setShowUpdatePopup(enabled: Boolean) {
    viewModelScope.launch { updatePrefs.setShowPopup(enabled) }
}

fun BrowserViewModel.setIncludeBetaUpdates(enabled: Boolean) {
    viewModelScope.launch {
        updatePrefs.setIncludeBetaUpdates(enabled)
        val currentState = _updateState.value
        val currentRelease = activeUpdateRelease()
        if (!enabled) {
            val cached = updatePrefs.readMeta().cachedRelease
            if (cached?.isPrerelease == true) {
                updatePrefs.clearCachedUpdateInfo()
            }
            if (currentRelease?.isPrerelease == true && currentState !is UpdateState.Downloading) {
                _showUpdateSheet.value = false
                _updateState.value = UpdateState.Idle
                checkForUpdates(silent = true)
            }
        } else if (currentState !is UpdateState.Downloading && currentState !is UpdateState.Checking) {
            checkForUpdates(silent = true)
        }
    }
}

fun BrowserViewModel.openUpdateSheet() {
    _showUpdateSheet.value = true
}

fun BrowserViewModel.dismissUpdateSheet() {
    _showUpdateSheet.value = false
}

fun BrowserViewModel.activeUpdateRelease(): RemoteRelease? = when (val s = _updateState.value) {
    is UpdateState.Available -> s.release
    is UpdateState.Downloading -> s.release
    is UpdateState.ReadyToInstall -> s.release
    is UpdateState.Failed -> s.release
    else -> null
}

/**
 * Immediate update check on every app launch / foreground open:
 * - Single in-flight check guard (`updateCheckMutex`)
 * - Recovery of pending downloaded APK after app restart
 * - Cleanup of stale pending APK / cached update info when the user has already updated
 * - Always checks GitHub immediately when online and shows the update sheet whenever a newer
 *   release exists, even if the user previously tapped "Skip" or "Remind me in 24h".
 */
fun BrowserViewModel.checkForUpdatesOnLaunch() {
    registerConnectivityUpdateRetryIfNeeded()
    viewModelScope.launch {
        val currentName = appVersionName()
        val currentCode = installedVersionCode().toInt()
        val now = System.currentTimeMillis()
        lastForegroundUpdateCheckMs = now

        // Record first-install timestamp for metadata without skipping the update check
        updatePrefs.recordFirstInstallIfNeeded(now)

        // 1. Recover or clean up any pending downloaded APK from a previous session
        val pendingRec = updatePrefs.pendingApkRecord()
        if (pendingRec != null) {
            val apk = File(pendingRec.path)
            val archiveCode = if (apk.exists()) UpdateInstaller.apkVersionCode(getApplication(), apk) else 0L
            val archiveName = if (apk.exists()) UpdateInstaller.apkVersionName(getApplication(), apk) else ""
            val isStillNewer = apk.exists() && (
                UpdateChecker.compareVersions(pendingRec.versionName, currentName) > 0 ||
                    (archiveName.isNotBlank() && UpdateChecker.compareVersions(archiveName, currentName) > 0) ||
                    archiveCode > currentCode
                )
            if (isStillNewer && UpdateInstaller.verifySignature(getApplication(), apk)) {
                _updateState.value = UpdateState.ReadyToInstall(
                    version = pendingRec.versionName,
                    apkPath = pendingRec.path,
                    release = pendingRec.release
                )
                if (showUpdatePopup.value) {
                    _showUpdateSheet.value = true
                }
                return@launch
            } else {
                runCatching { if (apk.exists()) apk.delete() }
                updatePrefs.clearPendingApk()
            }
        }

        val meta = updatePrefs.readMeta()
        val cached = meta.cachedRelease
        val betaEnabled = meta.includeBetaUpdates

        // 2. If user manually updated to or past the cached release (or turned off beta), clear stale cache
        if (cached != null && ((!betaEnabled && cached.isPrerelease) || !isReleaseNewerThanInstalled(cached, currentName, currentCode))) {
            updatePrefs.clearCachedUpdateInfo()
        }

        if (!autoCheckUpdates.value) return@launch

        // 3. Offline fallback: if offline, surface cached newer release immediately
        val online = isNetworkAvailable()
        if (!online) {
            val validCached = cached?.takeIf {
                (betaEnabled || !it.isPrerelease) && isReleaseNewerThanInstalled(it, currentName, currentCode)
            }
            if (validCached != null) {
                val fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication())
                _updateState.value = UpdateState.Available(
                    release = validCached,
                    fromPlay = fromPlay,
                    isOfflineCached = true
                )
                if (showUpdatePopup.value) {
                    _showUpdateSheet.value = true
                }
            }
            return@launch
        }

        // 4. Online: always check GitHub immediately on app open and show sheet if a new release exists
        loadBrowserAnnouncements(forceRefresh = false)
        checkForUpdates(silent = true)
    }
}

/**
 * Called from [com.skonester.shiira.browser.MainActivity.onResume]:
 * - If the user just returned from granting "Install unknown apps" permission, automatically
 *   continues installing the downloaded update APK.
 * - Otherwise, if the user reopened the app from background, re-triggers [checkForUpdatesOnLaunch]
 *   so any new release (or previously dismissed release) is shown on app open.
 */
fun BrowserViewModel.onActivityResumed() {
    runCatching { pruneInactiveTabsIfEnabled() }
    runCatching { archiveIdleTabs() }
    val app = getApplication<Application>()
    if (pendingInstallAfterPermissionGrant && _updateState.value is UpdateState.ReadyToInstall) {
        if (UpdateInstaller.canInstallPackages(app)) {
            pendingInstallAfterPermissionGrant = false
            installPendingUpdate()
            return
        }
    }
    val now = System.currentTimeMillis()
    if (now - lastForegroundUpdateCheckMs > 4_000L) {
        when (val current = _updateState.value) {
            is UpdateState.Available, is UpdateState.ReadyToInstall -> {
                lastForegroundUpdateCheckMs = now
                if (showUpdatePopup.value) {
                    _showUpdateSheet.value = true
                }
            }
            else -> {
                checkForUpdatesOnLaunch()
            }
        }
    }
    runCatching { scheduleAutoSync(debounceMs = 2_000L, minIntervalMs = 5 * 60_000L) }
}

fun BrowserViewModel.checkForUpdates(silent: Boolean = false) {
    if (_updateState.value is UpdateState.Checking || _updateState.value is UpdateState.Downloading) return
    if (!updateCheckMutex.tryLock()) return
    viewModelScope.launch {
        try {
            _updateState.value = UpdateState.Checking
            val currentName = appVersionName()
            val currentCode = installedVersionCode().toInt()
            val now = System.currentTimeMillis()
            val meta = updatePrefs.readMeta()
            val betaEnabled = meta.includeBetaUpdates

            UpdateChecker.latest(
                currentVersion = currentName,
                currentVersionCode = currentCode,
                isDebugBuild = BuildConfig.DEBUG,
                includeBetaUpdates = betaEnabled
            ).onSuccess { release ->
                updatePrefs.recordCheckResult(release, now)
                if (release == null) {
                    _updateState.value = UpdateState.UpToDate(currentName)
                    _showUpdateSheet.value = false
                } else {
                    val fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication())
                    _updateState.value = UpdateState.Available(release = release, fromPlay = fromPlay)
                    runCatching {
                        com.skonester.shiira.browser.browser.WebNotificationManager.postUpdateAvailableNotification(
                            context = getApplication(),
                            release = release,
                            settings = settings.value
                        )
                    }
                    // Always prompt on app open when showUpdatePopup is enabled, even if previously skipped/snoozed
                    val shouldPrompt = if (silent) {
                        showUpdatePopup.value
                    } else {
                        true
                    }
                    if (shouldPrompt) {
                        ShiiraFeedback.event(SoundEvent.UPDATE_AVAILABLE)
                        _showUpdateSheet.value = true
                    }
                }
            }.onFailure {
                val cached = meta.cachedRelease?.takeIf {
                    (betaEnabled || !it.isPrerelease) && isReleaseNewerThanInstalled(it, currentName, currentCode)
                }
                if (cached != null) {
                    _updateState.value = UpdateState.Available(
                        release = cached,
                        fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication()),
                        isOfflineCached = true
                    )
                    if (showUpdatePopup.value || !silent) {
                        _showUpdateSheet.value = true
                    }
                } else {
                    _updateState.value = if (silent) {
                        UpdateState.Idle
                    } else {
                        UpdateState.Failed(
                            if (com.skonester.shiira.browser.data.UpstreamServices.UPDATER_ENABLED) {
                                "Could not reach the release server"
                            } else {
                                "Android updates are not published yet. New builds will appear on github.com/skonester/Shiira"
                            }
                        )
                    }
                }
            }
        } finally {
            updateCheckMutex.unlock()
        }
    }
}

fun BrowserViewModel.downloadUpdate() {
    val targetRelease = when (val s = _updateState.value) {
        is UpdateState.Available -> s.release
        is UpdateState.Failed -> s.release
        else -> null
    } ?: return

    if (!BuildConfig.SELF_UPDATE_ENABLED || targetRelease.apkUrl.isBlank()) {
        openUpdateOnGitHub(targetRelease.releasePageUrl)
        return
    }

    updateDownloadJob?.cancel()
    updateDownloadJob = viewModelScope.launch {
        _updateState.value = UpdateState.Downloading(
            progress = 0f,
            release = targetRelease,
            downloadedBytes = 0L,
            totalBytes = targetRelease.sizeBytes
        )
        UpdateInstaller.download(getApplication(), targetRelease) { progress, downloaded, total ->
            _updateState.value = UpdateState.Downloading(
                progress = progress,
                release = targetRelease,
                downloadedBytes = downloaded,
                totalBytes = total
            )
        }.onSuccess { apk ->
            if (targetRelease.sizeBytes > 0L && apk.length() != targetRelease.sizeBytes) {
                apk.delete()
                _updateState.value = UpdateState.Failed(
                    message = "Downloaded file size mismatch (corrupt download). Tap Retry.",
                    release = targetRelease
                )
                return@onSuccess
            }
            if (!UpdateInstaller.verifySignature(getApplication(), apk)) {
                apk.delete()
                _updateState.value = UpdateState.Failed(
                    message = "The downloaded APK failed its signature check.",
                    release = targetRelease
                )
                return@onSuccess
            }
            val archiveCode = UpdateInstaller.apkVersionCode(getApplication(), apk)
            val archiveName = UpdateInstaller.apkVersionName(getApplication(), apk)
            val currentName = appVersionName()
            val isNewerArchive = archiveCode > installedVersionCode() ||
                UpdateChecker.compareVersions(targetRelease.versionName, currentName) > 0 ||
                (archiveName.isNotBlank() && UpdateChecker.compareVersions(archiveName, currentName) > 0)
            if (!isNewerArchive) {
                apk.delete()
                _updateState.value = UpdateState.Failed(
                    message = "That build is not newer than the installed one.",
                    release = targetRelease
                )
                return@onSuccess
            }
            updatePrefs.rememberPendingApk(
                path = apk.absolutePath,
                version = targetRelease.versionName,
                release = targetRelease
            )
            ShiiraFeedback.event(SoundEvent.UPDATE_READY)
            _updateState.value = UpdateState.ReadyToInstall(
                version = targetRelease.versionName,
                apkPath = apk.absolutePath,
                release = targetRelease
            )
            installPendingUpdate()
        }.onFailure { err ->
            if (err is CancellationException) {
                _updateState.value = UpdateState.Available(
                    release = targetRelease,
                    fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication())
                )
            } else {
                _updateState.value = UpdateState.Failed(
                    message = err.message?.takeIf { it.isNotBlank() } ?: "The download did not finish",
                    release = targetRelease
                )
            }
        }
    }
}

fun BrowserViewModel.cancelUpdateDownload() {
    val activeRel = activeUpdateRelease()
    updateDownloadJob?.cancel()
    updateDownloadJob = null
    if (activeRel != null) {
        _updateState.value = UpdateState.Available(
            release = activeRel,
            fromPlay = UpdateInstaller.isInstalledFromPlay(getApplication())
        )
    } else {
        _updateState.value = UpdateState.Idle
    }
}

fun BrowserViewModel.installPendingUpdate() {
    val ready = _updateState.value as? UpdateState.ReadyToInstall ?: return
    val apk = File(ready.apkPath)
    if (!apk.exists()) {
        _updateState.value = UpdateState.Failed(
            message = "The downloaded file is gone, download it again",
            release = ready.release
        )
        viewModelScope.launch { updatePrefs.clearPendingApk() }
        return
    }
    val app = getApplication<Application>()
    if (!UpdateInstaller.canInstallPackages(app)) {
        pendingInstallAfterPermissionGrant = true
        val pkgUri = Uri.parse("package:" + app.packageName)
        val settingsIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            buildManageUnknownAppSourcesIntent(pkgUri)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedSettings = launchIntent(settingsIntent)
        if (openedSettings) {
            showSnackbar("Allow installing updates from Shiira — installation will resume automatically")
            return
        }
    }
    pendingInstallAfterPermissionGrant = false
    val installIntent = runCatching { UpdateInstaller.installIntent(app, apk) }.getOrNull()
    if (installIntent == null || !launchIntent(installIntent)) {
        showSnackbar("Unable to launch package installer on this device")
    }
}

@RequiresApi(Build.VERSION_CODES.O)
private fun buildManageUnknownAppSourcesIntent(pkgUri: Uri): Intent =
    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, pkgUri)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

fun BrowserViewModel.skipUpdateVersion(release: RemoteRelease) {
    _showUpdateSheet.value = false
    viewModelScope.launch {
        updatePrefs.skipVersion(release.versionCode, release.versionName)
        showSnackbar("Skipped v${release.versionName.removePrefix("v")} — you'll be notified on the next release")
    }
}

fun BrowserViewModel.remindUpdateLater() {
    _showUpdateSheet.value = false
    viewModelScope.launch {
        updatePrefs.remindMeLater()
        showSnackbar("We'll remind you about this update in 24 hours")
    }
}

fun BrowserViewModel.openUpdateOnGitHub(releasePageUrl: String) {
    _showUpdateSheet.value = false
    val targetUrl = releasePageUrl.ifBlank { "https://github.com/skonester/Shiira/releases" }
    createNewTab(url = targetUrl, isIncognito = false)
}

fun BrowserViewModel.openAboutThisUpdate(release: RemoteRelease) {
    _showUpdateSheet.value = false
    val cleanTag = release.versionName.removePrefix("v").trim()
    val announcement = release.toReleaseAnnouncement()
    _browserAnnouncements.update { current ->
        val existingIndex = current.indexOfFirst { it.cleanTag.equals(cleanTag, ignoreCase = true) }
        if (existingIndex >= 0) {
            current
        } else {
            listOf(announcement) + current
        }
    }
    _overlay.value = BrowserOverlay.BrowserAlerts(focusReleaseTag = cleanTag)
}

internal fun RemoteRelease.toReleaseAnnouncement(): com.skonester.shiira.browser.updater.ReleaseAnnouncement {
    val cleanTag = versionName.removePrefix("v").trim()
    val syntheticTitle = if (isPrerelease) {
        "Shiira v$cleanTag (Beta)"
    } else {
        "Shiira v$cleanTag"
    }
    val fallbackUrl = releasePageUrl.ifBlank {
        "https://github.com/skonester/Shiira/releases/tag/v$cleanTag"
    }
    return com.skonester.shiira.browser.updater.ReleaseAnnouncement(
        tag = "v$cleanTag",
        title = syntheticTitle,
        body = releaseNotes.ifBlank { whatsChangedSummary },
        publishedAt = publishedAt,
        htmlUrl = fallbackUrl,
        isPrerelease = isPrerelease
    )
}

fun BrowserViewModel.openPlayListing() {
    val pkg = getApplication<Application>().packageName
    val market = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("market://details?id=$pkg")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (!launchIntent(market)) {
        launchIntent(
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun BrowserViewModel.isReleaseNewerThanInstalled(
    release: RemoteRelease,
    currentName: String,
    currentCode: Int
): Boolean {
    val cmp = UpdateChecker.compareVersions(release.versionName, currentName.removePrefix("v"))
    if (cmp > 0) return true
    if (cmp == 0 && release.versionCode > 0 && currentCode > 0 && release.versionCode > currentCode) {
        return true
    }
    return false
}

private fun BrowserViewModel.isNetworkAvailable(): Boolean = runCatching {
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
    val net = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(net) ?: return false
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}.getOrDefault(false)

private fun BrowserViewModel.registerConnectivityUpdateRetryIfNeeded() {
    if (connectivityCallbackRegistered) return
    val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            viewModelScope.launch {
                val meta = updatePrefs.readMeta()
                val now = System.currentTimeMillis()
                if (autoCheckUpdates.value && !meta.isRateLimited(now) && _updateState.value is UpdateState.Idle) {
                    checkForUpdates(silent = true)
                }
            }
        }
    }
    connectivityCallbackRegistered = true
    runCatching {
        cm.registerDefaultNetworkCallback(callback)
        connectivityNetworkCallback = callback
    }.onFailure {
        connectivityCallbackRegistered = false
        connectivityNetworkCallback = null
    }
}

private fun BrowserViewModel.launchIntent(intent: Intent): Boolean =
    runCatching { getApplication<Application>().startActivity(intent) }.isSuccess

internal fun BrowserViewModel.appVersionName(): String = runCatching {
    getApplication<Application>().packageManager
        .getPackageInfo(getApplication<Application>().packageName, 0).versionName
}.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }

internal fun BrowserViewModel.installedVersionCode(): Long = runCatching {
    val info = getApplication<Application>().packageManager
        .getPackageInfo(getApplication<Application>().packageName, 0)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        info.longVersionCode
    } else {
        @Suppress("DEPRECATION") info.versionCode.toLong()
    }
}.getOrDefault(BuildConfig.VERSION_CODE.toLong())

private const val RELEASES_PAGE_SIZE = 10

fun BrowserViewModel.loadBrowserAnnouncements(forceRefresh: Boolean = false) {
    if (_isLoadingAnnouncements.value) return
    if (!forceRefresh && _browserAnnouncements.value.isNotEmpty()) return
    viewModelScope.launch {
        _isLoadingAnnouncements.value = true
        _announcementsError.value = null
        UpdateChecker.releasesPage(page = 1, perPage = RELEASES_PAGE_SIZE, currentVersion = appVersionName())
            .onSuccess { pageResult ->
                val list = pageResult.releases
                val activeRel = activeUpdateRelease()
                val merged = if (activeRel != null) {
                    val cleanActive = activeRel.versionName.removePrefix("v").trim()
                    if (list.any { it.cleanTag.equals(cleanActive, ignoreCase = true) }) {
                        list
                    } else {
                        listOf(activeRel.toReleaseAnnouncement()) + list
                    }
                } else {
                    list
                }
                announcementsCurrentPage = pageResult.page
                _hasMoreAnnouncements.value = pageResult.hasMore
                _browserAnnouncements.value = merged
                _isLoadingAnnouncements.value = false
            }
            .onFailure { err ->
                _isLoadingAnnouncements.value = false
                if (_browserAnnouncements.value.isEmpty()) {
                    _announcementsError.value = err.message?.takeIf { it.isNotBlank() }
                        ?: "Could not load release notes right now."
                }
            }
    }
}

fun BrowserViewModel.loadMoreBrowserAnnouncements() {
    if (_isLoadingAnnouncements.value || _isLoadingMoreAnnouncements.value || !_hasMoreAnnouncements.value) return
    val nextPage = (announcementsCurrentPage + 1).coerceAtLeast(2)
    viewModelScope.launch {
        _isLoadingMoreAnnouncements.value = true
        UpdateChecker.releasesPage(page = nextPage, perPage = RELEASES_PAGE_SIZE, currentVersion = appVersionName())
            .onSuccess { pageResult ->
                val existingTags = _browserAnnouncements.value.map { it.cleanTag.lowercase() }.toHashSet()
                val fresh = pageResult.releases.filter { it.cleanTag.lowercase() !in existingTags }
                announcementsCurrentPage = pageResult.page
                _hasMoreAnnouncements.value = pageResult.hasMore
                if (fresh.isNotEmpty()) {
                    _browserAnnouncements.value = _browserAnnouncements.value + fresh
                }
                _isLoadingMoreAnnouncements.value = false
            }
            .onFailure { err ->
                _isLoadingMoreAnnouncements.value = false
                showSnackbar(
                    err.message?.takeIf { it.isNotBlank() } ?: "Could not load older releases."
                )
            }
    }
}

fun BrowserViewModel.markBrowserAlertsSeen() {
    val targetTag = when (val s = _updateState.value) {
        is UpdateState.Available -> s.release.versionName.removePrefix("v").trim()
        is UpdateState.ReadyToInstall -> s.version.removePrefix("v").trim()
        else -> _browserAnnouncements.value.firstOrNull()?.cleanTag
            ?: appVersionName().removePrefix("v").trim()
    }
    viewModelScope.launch {
        updatePrefs.markReleaseTagSeen(targetTag)
    }
}
