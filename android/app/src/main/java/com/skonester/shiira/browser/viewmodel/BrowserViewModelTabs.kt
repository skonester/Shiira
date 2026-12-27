package com.skonester.shiira.browser.viewmodel

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ClosedTab
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.devices.PairDrop
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

// --- Navigation, Tab Operations, Tab Groups, Permissions & GeckoView Callbacks ---

private fun isSecureBrowserUrl(url: String): Boolean {
    return url.startsWith("https://", ignoreCase = true) ||
        com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(url) ||
        UrlUtils.isExtensionUrl(url) ||
        url.startsWith("about:", ignoreCase = true)
}

fun BrowserViewModel.openUrlInActiveTab(rawInput: String) {
    val trimmed = rawInput.trim()
    val currentSettings = settings.value
    val tab = activeTab.value

    if (!tab.isIncognito &&
        currentSettings.saveSearchHistory &&
        trimmed.isNotEmpty() &&
        trimmed != BrowserTab.NEW_TAB_URL &&
        !com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(trimmed) &&
        !UrlUtils.isInternalBrowserUrl(trimmed) &&
        !trimmed.startsWith("http://", ignoreCase = true) &&
        !trimmed.startsWith("https://", ignoreCase = true) &&
        !trimmed.contains('.')
    ) {
        _recentSearches.update { prev ->
            listOf(trimmed) + prev.filterNot { it.equals(trimmed, ignoreCase = true) }
        }
    }

    val resolved = if (com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(trimmed)) {
        com.skonester.shiira.browser.browser.GeckoEngineController.ABOUT_GECKO_URL
    } else {
        UrlUtils.resolveInputToUrl(
            rawInput = trimmed,
            searchEngine = currentSettings.searchEngine,
            httpsFirst = currentSettings.httpsFirstEnabled && !currentSettings.geckoHttpsOnlyMode,
            customTemplate = currentSettings.effectiveSearchTemplate
        )
    }
    updateTab(tab.id) {
        it.copy(
            url = resolved,
            title = when {
                resolved == BrowserTab.NEW_TAB_URL -> getString(R.string.new_tab)
                com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
                else -> UrlUtils.extractDisplayHost(resolved)
            },
            isSecure = isSecureBrowserUrl(resolved),
            isLoading = resolved != BrowserTab.NEW_TAB_URL,
            progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0,
            lastAccessedAt = System.currentTimeMillis()
        )
    }
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    if (_pageError.value?.tabId == tab.id) {
        _pageError.value = null
    }
    if (resolved != BrowserTab.NEW_TAB_URL) {
        emitLoadUrl(tab.id, resolved)
    }
    persistNormalTabs()
}

fun BrowserViewModel.navigateHome() {
    val leavingTab = activeTab.value
    if (!leavingTab.isNewTab) {
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(leavingTab.id) { bmp ->
            onThumbnailCaptured(leavingTab.id, bmp)
        }
    }
    val currentSettings = settings.value
    val target = if (currentSettings.useCustomHomepage && currentSettings.customHomepageUrl.isNotBlank()) {
        currentSettings.customHomepageUrl
    } else {
        BrowserTab.NEW_TAB_URL
    }
    openUrlInActiveTab(target)
}

fun BrowserViewModel.onSitePermissionRequest(
    tabId: String,
    origin: String,
    permission: SitePermission,
    onResult: (Boolean) -> Unit
) {
    viewModelScope.launch {
        val currentSettings = settings.value
        if (permission == SitePermission.NOTIFICATIONS && !currentSettings.notificationsEnabled) {
            onResult(false)
            return@launch
        }
        val remembered = sitePermissionStore.decisionFor(origin, permission)
        when {
            remembered == true -> onResult(true)
            remembered == false -> onResult(false)
            !currentSettings.sitePermissionPromptsEnabled -> onResult(false)
            permission == SitePermission.NOTIFICATIONS && currentSettings.quietNotificationPrompts -> {
                showQuietNotificationPrompt(origin = origin, onResult = onResult)
            }
            else -> {
                val request = PendingSitePermission(
                    tabId = tabId,
                    origin = origin,
                    permission = permission,
                    onResult = onResult
                )
                if (_pendingPermission.value == null) {
                    ShiiraFeedback.event(SoundEvent.PROMPT)
                    _pendingPermission.value = request
                } else {
                    pendingPermissionQueue.addLast(request)
                }
            }
        }
    }
}

private fun BrowserViewModel.showQuietNotificationPrompt(
    origin: String,
    onResult: (Boolean) -> Unit
) {
    val cleanHost = origin.trim().removePrefix("https://").removePrefix("http://")
        .substringBefore('/').ifBlank { getString(R.string.site_permission_default_origin) }
    val resolved = java.util.concurrent.atomic.AtomicBoolean(false)
    showSnackbar(
        message = getString(R.string.notifications_quiet_prompt_fmt, cleanHost),
        actionLabel = getString(R.string.allow),
        durationLong = true,
        onAction = {
            if (resolved.compareAndSet(false, true)) {
                requestOsNotificationPermission { granted ->
                    if (granted) {
                        viewModelScope.launch {
                            sitePermissionStore.remember(origin, SitePermission.NOTIFICATIONS, true)
                            runCatching { onResult(true) }
                        }
                    } else {
                        runCatching { onResult(false) }
                    }
                }
            }
        },
        onDismiss = {
            if (resolved.compareAndSet(false, true)) {
                runCatching { onResult(false) }
            }
        }
    )
}

internal fun BrowserViewModel.advancePendingPermissionQueue() {
    if (_pendingPermission.value != null || pendingPermissionQueue.isEmpty()) return
    val next = pendingPermissionQueue.removeFirst()
    viewModelScope.launch {
        val currentSettings = settings.value
        val tabStillOpen = _tabs.value.any { it.id == next.tabId }
        if (!tabStillOpen || (next.permission == SitePermission.NOTIFICATIONS && !currentSettings.notificationsEnabled)) {
            runCatching { next.onResult(false) }
            advancePendingPermissionQueue()
            return@launch
        }
        val remembered = sitePermissionStore.decisionFor(next.origin, next.permission)
        when {
            remembered == true -> {
                runCatching { next.onResult(true) }
                advancePendingPermissionQueue()
            }
            remembered == false -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            !currentSettings.sitePermissionPromptsEnabled -> {
                runCatching { next.onResult(false) }
                advancePendingPermissionQueue()
            }
            next.permission == SitePermission.NOTIFICATIONS && currentSettings.quietNotificationPrompts -> {
                showQuietNotificationPrompt(origin = next.origin, onResult = next.onResult)
                advancePendingPermissionQueue()
            }
            _pendingPermission.value == null -> {
                ShiiraFeedback.event(SoundEvent.PROMPT)
                _pendingPermission.value = next
            }
            else -> {
                pendingPermissionQueue.addFirst(next)
            }
        }
    }
}

fun BrowserViewModel.answerPendingPermission(grant: Boolean, remember: Boolean) {
    val pending = _pendingPermission.value ?: return
    _pendingPermission.value = null
    if (remember) {
        viewModelScope.launch {
            sitePermissionStore.remember(pending.origin, pending.permission, grant)
            runCatching { pending.onResult(grant) }
            advancePendingPermissionQueue()
        }
    } else {
        runCatching { pending.onResult(grant) }
        advancePendingPermissionQueue()
    }
}

fun BrowserViewModel.requestExternalAppHandoff(
    request: com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.PendingExternalAppRequest
) {
    val active = _pendingExternalAppPrompt.value
    if (active != null &&
        active.tabId == request.tabId &&
        active.candidate.uriString == request.candidate.uriString
    ) {
        return
    }
    if (pendingExternalAppQueue.any {
            it.tabId == request.tabId && it.candidate.uriString == request.candidate.uriString
        }
    ) {
        return
    }
    if (active == null) {
        ShiiraFeedback.event(SoundEvent.PROMPT)
        _pendingExternalAppPrompt.value = request
    } else {
        pendingExternalAppQueue.addLast(request)
    }
}

fun BrowserViewModel.answerPendingExternalAppPrompt(
    openApp: Boolean,
    alwaysOpen: Boolean = false,
    openInBrowserInstead: Boolean = false
) {
    val pending = _pendingExternalAppPrompt.value ?: return
    val next = if (pendingExternalAppQueue.isNotEmpty()) pendingExternalAppQueue.removeFirst() else null
    _pendingExternalAppPrompt.value = next

    if (openApp && alwaysOpen) {
        updateSettings { it.copy(externalAppLinksMode = com.skonester.shiira.browser.data.ExternalAppLinksMode.ALWAYS_OPEN) }
    }
    if (openApp) {
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.launchExternalCandidateNow(
            context = getApplication(),
            candidate = pending.candidate,
            onFallbackUrl = { fb ->
                pending.onStayInBrowser?.invoke(fb)
                    ?: com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.loadUrlBypassingExternalApps(pending.tabId, fb)
            },
            onError = { msg -> showSnackbar(msg) }
        )
    } else if (openInBrowserInstead && !pending.stayInBrowserUrl.isNullOrBlank()) {
        pending.onStayInBrowser?.invoke(pending.stayInBrowserUrl)
            ?: com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.loadUrlBypassingExternalApps(
                pending.tabId,
                pending.stayInBrowserUrl
            )
    }
}

fun BrowserViewModel.setSiteNotificationAllowed(origin: String, allowed: Boolean) {
    viewModelScope.launch {
        sitePermissionStore.remember(origin, SitePermission.NOTIFICATIONS, allowed)
    }
}

fun BrowserViewModel.focusOrOpenUrlFromNotification(sourceUrl: String?) {
    val cleanUrl = sourceUrl?.trim().orEmpty()
    if (cleanUrl.isBlank()) {
        _overlay.value = BrowserOverlay.None
        return
    }
    val targetHost = UrlUtils.extractDisplayHost(cleanUrl)
    val openTabs = _tabs.value
    val exactMatch = openTabs.firstOrNull { tab ->
        !tab.isIncognito && tab.url.equals(cleanUrl, ignoreCase = true)
    } ?: openTabs.firstOrNull { tab ->
        tab.url.equals(cleanUrl, ignoreCase = true)
    }
    val hostMatch = exactMatch ?: openTabs.firstOrNull { tab ->
        !tab.isIncognito && targetHost.isNotBlank() &&
            UrlUtils.extractDisplayHost(tab.url).equals(targetHost, ignoreCase = true)
    } ?: openTabs.firstOrNull { tab ->
        targetHost.isNotBlank() &&
            UrlUtils.extractDisplayHost(tab.url).equals(targetHost, ignoreCase = true)
    }
    if (hostMatch != null) {
        selectTab(hostMatch.id)
    } else if (cleanUrl.startsWith("https://", ignoreCase = true) ||
        cleanUrl.startsWith("http://", ignoreCase = true)
    ) {
        createNewTab(url = cleanUrl, isIncognito = false)
    } else {
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.forgetSitePermission(origin: String, permission: SitePermission? = null) {
    viewModelScope.launch {
        if (permission != null) {
            sitePermissionStore.forget(origin, permission)
        } else {
            sitePermissionStore.forget(origin)
        }
    }
}

fun BrowserViewModel.forgetAllSitePermissions() {
    viewModelScope.launch { sitePermissionStore.forgetAll() }
}

fun BrowserViewModel.adoptPopupTab(
    tabId: String,
    isIncognito: Boolean,
    initialUrl: String = "about:blank",
    openerTabId: String? = null,
    initialTitle: String? = null,
    selectTab: Boolean = true
) {
    // A peeked page that opens a window becomes a tab first, so the two stay connected.
    if (openerTabId != null && openerTabId == _peek.value?.tab?.id) keepPeek(select = false)
    if (_tabs.value.any { it.id == tabId }) {
        if (selectTab) {
            _activeTabId.value = tabId
            _overlay.value = BrowserOverlay.None
        }
        return
    }
    val resolvedUrl = initialUrl.trim().ifBlank { "about:blank" }
    val popupTab = BrowserTab(
        id = tabId,
        url = resolvedUrl,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolvedUrl != "about:blank" -> UrlUtils.extractDisplayHost(resolvedUrl)
            else -> "Loading..."
        },
        isIncognito = isIncognito,
        isDesktopSite = settings.value.defaultDesktopSite,
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolvedUrl) || resolvedUrl == "about:blank",
        isLoading = true,
        progress = 10
    )
    _tabs.update { it + popupTab }
    if (selectTab) {
        _activeTabId.value = tabId
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.closePopupTab(tabId: String) {
    if (_peek.value?.tab?.id == tabId) closePeek()
    if (_tabs.value.any { it.id == tabId }) {
        closeTab(tabId, allowUndo = false)
    }
}

fun BrowserViewModel.onPageError(tabId: String, url: String, message: String, isSslError: Boolean) {
    _tabs.update { tabs ->
        tabs.map { if (it.id == tabId) it.copy(isLoading = false, progress = 100) else it }
    }
    _pageError.value = PageError(
        tabId = tabId,
        url = url,
        message = message,
        isSslError = isSslError
    )
}

fun BrowserViewModel.dismissPageError() {
    _pageError.value = null
}

fun BrowserViewModel.onRendererGone(tabId: String, didCrash: Boolean) {
    if (_pageError.value?.tabId == tabId) _pageError.value = null
    val targetTab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val isActive = _activeTabId.value == tabId
    updateTab(tabId) {
        it.copy(
            isLoading = isActive && !it.isNewTab,
            progress = if (isActive && !it.isNewTab) 15 else 0
        )
    }
    if (isActive && !targetTab.isNewTab) {
        emitLoadUrl(targetTab.id, targetTab.url)
    }
    val now = System.currentTimeMillis()
    if (isActive || now - lastOomSnackbarMs > 2_500L) {
        lastOomSnackbarMs = now
        showSnackbar(
            message = if (didCrash) {
                getString(R.string.snackbar_tab_crashed)
            } else {
                getString(R.string.snackbar_tab_out_of_memory)
            }
        )
    }
}

fun BrowserViewModel.createNewTab(
    url: String = BrowserTab.NEW_TAB_URL,
    isIncognito: Boolean = false,
    initialTitle: String? = null,
    selectTab: Boolean = true,
    openerTabId: String? = null
) {
    val currentSettings = settings.value
    val resolved = when {
        url == BrowserTab.NEW_TAB_URL -> BrowserTab.NEW_TAB_URL
        com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(url) ->
            com.skonester.shiira.browser.browser.GeckoEngineController.ABOUT_GECKO_URL
        else -> UrlUtils.resolveInputToUrl(
            url,
            currentSettings.searchEngine,
            currentSettings.httpsFirstEnabled && !currentSettings.geckoHttpsOnlyMode,
            currentSettings.effectiveSearchTemplate
        )
    }
    val newTab = BrowserTab(
        url = resolved,
        title = when {
            !initialTitle.isNullOrBlank() -> initialTitle
            resolved == BrowserTab.NEW_TAB_URL ->
                if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab)
            com.skonester.shiira.browser.browser.GeckoEngineController.isGeckoDiagnosticUrl(resolved) -> "about:gecko"
            else -> UrlUtils.extractDisplayHost(resolved)
        },
        isIncognito = isIncognito,
        isDesktopSite = currentSettings.defaultDesktopSite,
        openerTabId = openerTabId,
        isSecure = isSecureBrowserUrl(resolved),
        isLoading = resolved != BrowserTab.NEW_TAB_URL,
        progress = if (resolved != BrowserTab.NEW_TAB_URL) 10 else 0
    )
    _tabs.update { it + newTab }
    if (selectTab) {
        _activeTabId.value = newTab.id
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
    }
    ShiiraFeedback.event(SoundEvent.TAB_OPEN, isIncognito = isIncognito)
    if (resolved != BrowserTab.NEW_TAB_URL) {
        emitLoadUrl(newTab.id, resolved)
    }
    persistNormalTabs()
}

/** Opens PairDrop, in the tab that already has it if there is one. */
fun BrowserViewModel.openPairDrop(url: String? = null) {
    val server = PairDrop.server(getApplication())
    val open = _tabs.value.firstOrNull { !it.isIncognito && PairDrop.isPairDropUrl(it.url, server) }
    if (open == null) {
        createNewTab(url = url ?: server, initialTitle = "PairDrop")
        return
    }
    selectTab(open.id)
    _overlay.value = BrowserOverlay.None
    if (url != null) emitLoadUrl(open.id, url)
}

/** Opens PairDrop with this page ready to send. */
fun BrowserViewModel.sendPageToDevice(pageUrl: String?) {
    val server = PairDrop.server(getApplication())
    val page = PairDrop.sendableUrl(pageUrl)?.takeUnless { PairDrop.isPairDropUrl(it, server) }
    if (page == null) showSnackbar("Only web pages can be sent") else openPairDrop(PairDrop.sendUrl(server, page))
}

fun BrowserViewModel.reorderTab(fromTabId: String, toTabId: String) {
    if (fromTabId == toTabId) return
    _tabs.update { current ->
        val fromIndex = current.indexOfFirst { it.id == fromTabId }
        val toIndex = current.indexOfFirst { it.id == toTabId }
        if (fromIndex < 0 || toIndex < 0 || fromIndex == toIndex) {
            current
        } else {
            val mutable = current.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            mutable
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.selectTab(tabId: String) {
    if (_tabs.value.any { it.id == tabId }) {
        val leaving = _activeTabId.value
        if (leaving != tabId) {
            val leavingTab = _tabs.value.firstOrNull { it.id == leaving }
            if (leavingTab != null && !leavingTab.isNewTab) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(leaving) { bmp ->
                    onThumbnailCaptured(leaving, bmp)
                }
            }
        }
        _activeTabId.value = tabId
        updateTab(tabId) { it.copy(lastAccessedAt = System.currentTimeMillis()) }
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        _readingModeContent.value = null
        persistNormalTabs()
    }
}

/**
 * Enforces [com.skonester.shiira.browser.data.BrowserSettings.autoCloseTabsDays] by closing inactive
 * background normal tabs older than the configured day threshold (never closing the active tab,
 * incognito tabs, or blank new tabs).
 */
fun BrowserViewModel.pruneInactiveTabsIfEnabled() {
    val days = settings.value.autoCloseTabsDays
    if (days <= 0) return
    val cutoff = System.currentTimeMillis() - (days.toLong() * 24L * 60L * 60L * 1000L)
    val activeId = _activeTabId.value
    val currentTabs = _tabs.value
    val stale = currentTabs.filter { tab ->
        !tab.isIncognito &&
            !tab.isNewTab &&
            tab.id != activeId &&
            tab.lastAccessedAt in 1L until cutoff
    }
    if (stale.isEmpty()) return
    val staleIds = stale.map { it.id }.toSet()
    stale.forEach { tab ->
        _recentlyClosedTabs.update { list ->
            listOf(ClosedTab(title = tab.title, url = tab.url)) + list
        }
        cleanupClosedTabState(tab.id, isIncognito = false)
    }
    val remaining = currentTabs.filterNot { it.id in staleIds }
    _tabs.value = remaining.ifEmpty {
        listOf(BrowserTab(isIncognito = false, isDesktopSite = settings.value.defaultDesktopSite))
    }
    if (_tabs.value.none { it.id == _activeTabId.value }) {
        _activeTabId.value = _tabs.value.last().id
    }
    persistNormalTabs()
    showSnackbar("Auto-closed ${stale.size} inactive tab${if (stale.size == 1) "" else "s"}")
}

fun BrowserViewModel.switchAdjacentTab(direction: Int) {
    val current = activeTab.value
    val sameModeTabs = tabsForSwiping(current)
    if (sameModeTabs.size <= 1) return
    val currentIndex = sameModeTabs.indexOfFirst { it.id == current.id }.coerceAtLeast(0)
    val nextIndex = (currentIndex + direction + sameModeTabs.size) % sameModeTabs.size
    val target = sameModeTabs[nextIndex]
    if (target.id != current.id) {
        ShiiraFeedback.selection()
        selectTab(target.id)
    }
}

internal fun BrowserViewModel.cleanupClosedTabState(tabId: String, isIncognito: Boolean) {
    _passwordFieldOrigins.update { it - tabId }
    _detectedVideos.update { it - tabId }
    if (_activeNativeVideoPlayer.value?.tabId == tabId) {
        _activeNativeVideoPlayer.value = null
    }
    if (_pageError.value?.tabId == tabId) {
        _pageError.value = null
    }
    if (pendingPermissionQueue.isNotEmpty()) {
        val iter = pendingPermissionQueue.iterator()
        while (iter.hasNext()) {
            val queued = iter.next()
            if (queued.tabId == tabId) {
                iter.remove()
                runCatching { queued.onResult(false) }
            }
        }
    }
    _pendingPermission.value?.let { pending ->
        if (pending.tabId == tabId) {
            _pendingPermission.value = null
            runCatching { pending.onResult(false) }
            advancePendingPermissionQueue()
        }
    }
    if (pendingExternalAppQueue.isNotEmpty()) {
        pendingExternalAppQueue.removeAll { it.tabId == tabId }
    }
    _pendingExternalAppPrompt.value?.let { pending ->
        if (pending.tabId == tabId) {
            _pendingExternalAppPrompt.value =
                if (pendingExternalAppQueue.isNotEmpty()) pendingExternalAppQueue.removeFirst() else null
        }
    }
    if (!isIncognito) {
        tabSerializedStates.remove(tabId)
        viewModelScope.launch(Dispatchers.IO) { thumbnails.deletePrimaryKeepBackup(tabId) }
    } else {
        tabSerializedStates.remove(tabId)
    }
    emitDestroyedTab(tabId)
}

fun BrowserViewModel.closeTab(tabId: String, allowUndo: Boolean = true) {
    val currentList = _tabs.value
    val target = currentList.firstOrNull { it.id == tabId } ?: return
    val remaining = currentList.filterNot { it.id == tabId }

    if (!target.isIncognito && !target.isNewTab) {
        _recentlyClosedTabs.update { list ->
            listOf(ClosedTab(title = target.title, url = target.url)) + list
        }
    }

    cleanupClosedTabState(tabId, target.isIncognito)

    // Read first: the split ends as soon as the tab is gone.
    val splitPartner = _split.value?.partnerIn(remaining, target)
    if (remaining.isEmpty()) {
        val replacement = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(replacement)
        _activeTabId.value = replacement.id
    } else {
        _tabs.value = remaining
        if (_activeTabId.value == tabId) {
            // The other page of a split stays on screen. Otherwise, with more than one Space,
            // closing a tab stays in the Space on screen.
            val inSameSpace = splitPartner ?: nextTabInSameSpace(target, remaining)
            val opener = target.openerTabId?.let { openerId ->
                remaining.firstOrNull { it.id == openerId }
            }
            val sameMode = remaining.lastOrNull { it.isIncognito == target.isIncognito }
            _activeTabId.value = (inSameSpace ?: opener ?: sameMode ?: remaining.last()).id
        }
    }

    if (allowUndo && !target.isNewTab && !target.isIncognito) {
        showSnackbar(
            message = getString(R.string.snackbar_closed_tab_fmt, target.title.take(28)),
            actionLabel = getString(R.string.undo),
            onAction = {
                val restoredTab = target.copy(
                    id = java.util.UUID.randomUUID().toString(),
                    thumbnail = target.thumbnail?.takeIf { !it.isRecycled },
                    isLoading = true,
                    progress = 10,
                    lastAccessedAt = System.currentTimeMillis()
                )
                arc.relinkReopenedTab(closedTabId = target.id, newTabId = restoredTab.id)
                _tabs.update { it + restoredTab }
                _activeTabId.value = restoredTab.id
                emitLoadUrl(restoredTab.id, restoredTab.url)
                if (restoredTab.thumbnail == null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        val fallback = thumbnails.loadWithFallback(target.id, restoredTab.url)
                        if (fallback != null && !fallback.isRecycled) {
                            updateTab(restoredTab.id) { cur ->
                                if (cur.thumbnail == null) cur.copy(thumbnail = fallback) else cur
                            }
                        }
                    }
                }
                persistNormalTabs()
            }
        )
    }
    ShiiraFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = target.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeOtherTabs(keepTabId: String) {
    val currentList = _tabs.value
    val keeper = currentList.firstOrNull { it.id == keepTabId } ?: return
    val toClose = currentList.filter { it.isIncognito == keeper.isIncognito && it.id != keepTabId }
    if (toClose.isEmpty()) return

    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list ->
                listOf(ClosedTab(title = tab.title, url = tab.url)) + list
            }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }
    val closedIds = toClose.map { it.id }.toSet()
    _tabs.value = currentList.filterNot { it.id in closedIds }
    if (_activeTabId.value in closedIds) {
        _activeTabId.value = keepTabId
    }
    ShiiraFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = keeper.isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.closeAllTabs(incognitoOnly: Boolean) {
    val currentList = _tabs.value
    val toClose = currentList.filter { it.isIncognito == incognitoOnly }
    if (toClose.isNotEmpty()) {
        ShiiraFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = incognitoOnly)
    }
    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list ->
                listOf(ClosedTab(title = tab.title, url = tab.url)) + list
            }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }

    val remaining = currentList.filter { it.isIncognito != incognitoOnly }
    if (remaining.isEmpty()) {
        val fresh = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
        _overlay.value = BrowserOverlay.None
    } else {
        _tabs.value = remaining
        if (remaining.none { it.id == _activeTabId.value }) {
            _activeTabId.value = remaining.last().id
        }
    }

    showSnackbar(
        if (incognitoOnly) {
            getString(R.string.snackbar_closed_all_incognito_tabs)
        } else {
            getString(R.string.snackbar_closed_all_tabs)
        }
    )
    persistNormalTabs()
}

fun BrowserViewModel.toggleDesktopSiteForActiveTab(): Boolean {
    val tab = activeTab.value
    val newValue = !tab.isDesktopSite
    updateTab(tab.id) {
        it.copy(
            isDesktopSite = newValue,
            userAgentPreset = UserAgentPreset.DEFAULT
        )
    }
    persistNormalTabs()
    return newValue
}

@androidx.annotation.VisibleForTesting
internal fun resolveTabSecurityOnPageStart(
    @Suppress("UNUSED_PARAMETER") currentUrl: String,
    currentIsSecure: Boolean,
    nextUrl: String,
    isTransientBlank: Boolean
): Boolean {
    if (isTransientBlank) return currentIsSecure
    return isSecureBrowserUrl(nextUrl)
}

@androidx.annotation.VisibleForTesting
internal fun resolveTabSecurityOnLocationChange(
    currentUrl: String,
    currentIsSecure: Boolean,
    updatedUrl: String,
    reportedIsSecure: Boolean?,
    isTransientBlank: Boolean
): Boolean = when {
    isTransientBlank -> currentIsSecure
    reportedIsSecure != null -> reportedIsSecure
    currentIsSecure &&
        updatedUrl.startsWith("https://", ignoreCase = true) &&
        com.skonester.shiira.browser.data.PasswordCrypto.extractOrigin(updatedUrl) ==
        com.skonester.shiira.browser.data.PasswordCrypto.extractOrigin(currentUrl) -> true
    else -> isSecureBrowserUrl(updatedUrl)
}

fun BrowserViewModel.onWebPageStarted(tabId: String, url: String) {
    val trimmedUrl = url.trim()
    _detectedVideos.update { it - tabId }
    if (_pageError.value?.tabId == tabId) {
        _pageError.value = null
    }
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = nextUrl,
            isSecure = resolveTabSecurityOnPageStart(
                currentUrl = current.url,
                currentIsSecure = current.isSecure,
                nextUrl = nextUrl,
                isTransientBlank = isTransientBlank
            ),
            isLoading = true,
            progress = 15
        )
    }
}

fun BrowserViewModel.onWebPageFinished(
    tabId: String,
    url: String,
    title: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isSecure: Boolean = isSecureBrowserUrl(url)
) {
    val trimmedUrl = url.trim()
    val isTransientBlank = trimmedUrl.isBlank() ||
        trimmedUrl.equals("about:blank", ignoreCase = true) ||
        trimmedUrl == BrowserTab.NEW_TAB_URL
    val tab = _tabs.value.firstOrNull { it.id == tabId }
    updateTab(tabId) { current ->
        val nextUrl = if (isTransientBlank) current.url else trimmedUrl
        val nextTitle = when {
            !isTransientBlank && title.isNotBlank() && !title.equals("about:blank", ignoreCase = true) -> title
            !isTransientBlank && UrlUtils.isExtensionUrl(nextUrl) && current.title.isNotBlank() && current.title != "Extension" ->
                current.title
            !isTransientBlank -> UrlUtils.extractDisplayHost(nextUrl)
            else -> current.title
        }
        current.copy(
            url = nextUrl,
            title = nextTitle,
            isSecure = if (isTransientBlank) current.isSecure else isSecure,
            isLoading = false,
            progress = 100,
            canGoBack = canGoBack,
            canGoForward = canGoForward
        )
    }
    if (!isTransientBlank && tab != null) {
        ShiiraFeedback.event(SoundEvent.PAGE_LOADED, isIncognito = tab.isIncognito)
        // Automatically capture settled preview snapshots for the active webpage so the Tab Switcher
        // and Home Quick Tabs sidebar always have a fresh thumbnail ready.
        if (_activeTabId.value == tabId && !UrlUtils.isInternalBrowserUrl(trimmedUrl)) {
            viewModelScope.launch {
                kotlinx.coroutines.delay(550L)
                if (_activeTabId.value == tabId) {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(tabId) { bmp ->
                        onThumbnailCaptured(tabId, bmp)
                    }
                }
                kotlinx.coroutines.delay(1350L)
                if (_activeTabId.value == tabId) {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(tabId) { bmp ->
                        onThumbnailCaptured(tabId, bmp)
                    }
                }
            }
        }
    }
    val isEligibleVisitedUrl = !isTransientBlank &&
        !com.skonester.shiira.browser.browser.ExitDataCleaner.isExiting &&
        tab != null &&
        !tab.isIncognito &&
        !UrlUtils.isInternalBrowserUrl(trimmedUrl) &&
        !trimmedUrl.startsWith("data:", ignoreCase = true)
    if (isEligibleVisitedUrl) {
        if (sessionVisitedUrls.size > 2000) {
            val cutoff = System.currentTimeMillis() - (24L * 60L * 60L * 1000L)
            sessionVisitedUrls.entries.removeIf { it.value < cutoff }
        }
        sessionVisitedUrls[trimmedUrl] = System.currentTimeMillis()
    }
    val shouldRecordHistory = isEligibleVisitedUrl && settings.value.saveBrowsingHistory
    if (shouldRecordHistory) {
        viewModelScope.launch {
            if (com.skonester.shiira.browser.browser.ExitDataCleaner.isExiting) return@launch
            repository.recordHistory(title, trimmedUrl)
        }
    }
    if (!isTransientBlank && tab != null && !tab.isIncognito) {
        persistNormalTabs()
    }
}

fun BrowserViewModel.onWebProgressChanged(tabId: String, progress: Int) {
    updateTab(tabId) {
        it.copy(
            progress = progress,
            isLoading = progress in 1..99
        )
    }
}

fun BrowserViewModel.onWebTitleReceived(tabId: String, title: String) {
    updateTab(tabId) { it.copy(title = title) }
}

fun BrowserViewModel.onWebFaviconReceived(tabId: String, icon: Bitmap?) {
    if (icon != null) {
        updateTab(tabId) { it.copy(favicon = icon) }
    }
}

internal const val MAX_IN_MEMORY_THUMBNAILS = 16

fun BrowserViewModel.onThumbnailCaptured(tabId: String, bitmap: Bitmap) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val activeId = _activeTabId.value
    _tabs.update { list ->
        val updated = list.map { if (it.id == tabId) it.copy(thumbnail = bitmap) else it }
        val keepIds = updated
            .filter { it.thumbnail != null }
            .sortedByDescending {
                when (it.id) {
                    tabId, activeId -> Long.MAX_VALUE
                    else -> it.lastAccessedAt
                }
            }
            .take(MAX_IN_MEMORY_THUMBNAILS)
            .map { it.id }
            .toSet()
        updated.map { item ->
            if (item.thumbnail != null && item.id !in keepIds) {
                item.copy(thumbnail = null)
            } else {
                item
            }
        }
    }
    if (!tab.isIncognito) {
        val currentUrl = tab.url
        viewModelScope.launch(Dispatchers.IO) { thumbnails.save(tabId, bitmap, currentUrl) }
    }
}

fun BrowserViewModel.onGeckoLocationChanged(
    tabId: String,
    url: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    isSecure: Boolean? = null
) {
    val trimmedUrl = url.trim()
    updateTab(tabId) { current ->
        val isTransientBlank = trimmedUrl.isBlank() ||
            trimmedUrl == BrowserTab.NEW_TAB_URL ||
            (trimmedUrl.equals("about:blank", ignoreCase = true) &&
                !current.isNewTab &&
                !current.url.equals("about:blank", ignoreCase = true))
        val updatedUrl = if (isTransientBlank) current.url else trimmedUrl
        current.copy(
            url = updatedUrl,
            canGoBack = canGoBack,
            canGoForward = canGoForward,
            isSecure = resolveTabSecurityOnLocationChange(
                currentUrl = current.url,
                currentIsSecure = current.isSecure,
                updatedUrl = updatedUrl,
                reportedIsSecure = isSecure,
                isTransientBlank = isTransientBlank
            )
        )
    }
}

fun BrowserViewModel.onGeckoSecurityChanged(tabId: String, isSecure: Boolean) {
    updateTab(tabId) { current ->
        if (current.isNewTab) current else current.copy(isSecure = isSecure)
    }
}
