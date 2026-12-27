package com.skonester.shiira.browser.viewmodel

import android.app.Application
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.LinkDestination
import com.skonester.shiira.browser.arc.LinkRouting
import com.skonester.shiira.browser.arc.PeekPage
import com.skonester.shiira.browser.arc.SiteData
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.FindInPageState
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// --- Peek, Little Shiira and link routing ---
//
// A peeked page uses the same GeckoSessionRegistry as a tab, so downloads, permissions and
// tracking protection work in it. Keeping it as a tab hands over the live page without a reload.

private fun BrowserViewModel.peekTab(url: String, isIncognito: Boolean): BrowserTab {
    val onPage = url != BrowserTab.NEW_TAB_URL
    return BrowserTab(
        id = "peek_${UUID.randomUUID()}",
        url = url,
        title = if (onPage) UrlUtils.extractDisplayHost(url) else getString(R.string.arc_little),
        isIncognito = isIncognito,
        isDesktopSite = settings.value.defaultDesktopSite,
        isSecure = url.startsWith("https://", ignoreCase = true),
        isLoading = onPage,
        progress = if (onPage) 10 else 0
    )
}

private fun BrowserViewModel.showPeek(page: PeekPage) {
    closePeek()
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _peek.value = page
}

/** Previews a link over the page on screen, without leaving that page. */
fun BrowserViewModel.openPeek(url: String) {
    if (!isWebUrl(url)) return
    val source = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: return
    showPeek(
        PeekPage(
            kind = PeekPage.Kind.PEEK,
            tab = peekTab(url, source.isIncognito),
            underTabId = source.id,
            spaceId = if (source.isIncognito) null else arc.state.value.spaceOfTab(source.id)
        )
    )
}

/** Opens Little Shiira: a quick page over the browser that is not a tab yet. */
fun BrowserViewModel.openLittle(url: String = BrowserTab.NEW_TAB_URL, fromOtherApp: Boolean = false) {
    // It is an ordinary page, so it never sits on top of a private one.
    if (_tabs.value.firstOrNull { it.id == _activeTabId.value }?.isIncognito == true) {
        val normal = _tabs.value.filterNot { it.isIncognito }.maxByOrNull { it.lastAccessedAt }
        if (normal != null) selectTab(normal.id) else createNewTab()
    }
    showPeek(
        PeekPage(
            kind = PeekPage.Kind.LITTLE,
            tab = peekTab(url, isIncognito = false),
            underTabId = _activeTabId.value,
            spaceId = null,
            fromOtherApp = fromOtherApp
        )
    )
}

/** Opens what was typed in Little Shiira's address field. */
fun BrowserViewModel.submitInLittle(input: String) {
    val page = _peek.value ?: return
    if (input.isBlank()) return
    val current = settings.value
    val url = UrlUtils.resolveInputToUrl(
        input.trim(),
        current.searchEngine,
        current.httpsFirstEnabled && !current.geckoHttpsOnlyMode,
        current.effectiveSearchTemplate
    )
    if (!isWebUrl(url)) {
        showSnackbar(getString(R.string.arc_little_web_only))
        return
    }
    if (page.isEmpty) {
        _peek.value = page.copy(tab = page.tab.copy(url = url, title = UrlUtils.extractDisplayHost(url), isLoading = true, progress = 10))
    } else {
        GeckoSessionRegistry.loadUrl(page.tab.id, url, current)
    }
}

fun BrowserViewModel.closePeek() {
    val page = _peek.value ?: return
    _peek.value = null
    if (_pageError.value?.tabId == page.tab.id) _pageError.value = null
    GeckoSessionRegistry.destroy(page.tab.id)
}

/** Keeps the peeked page as a tab, exactly as it is now: scroll position, forms and all. */
fun BrowserViewModel.keepPeek(spaceId: String? = null, select: Boolean = true) {
    val page = _peek.value ?: return
    if (page.isEmpty) return
    val live = GeckoSessionRegistry.peekManaged(page.tab.id)
    val url = live?.url?.value?.takeIf { isWebUrl(it) } ?: page.tab.url
    val loading = live?.isLoading?.value ?: true
    val tab = page.tab.copy(
        url = url,
        title = live?.title?.value.orEmpty().ifBlank { UrlUtils.extractDisplayHost(url) },
        isSecure = live?.isSecure?.value ?: url.startsWith("https://", ignoreCase = true),
        isLoading = loading,
        progress = if (loading) live?.progress?.value ?: 10 else 100,
        canGoBack = live?.canGoBack?.value == true,
        canGoForward = live?.canGoForward?.value == true,
        // A page another app opened has no tab of ours to go back to.
        openerTabId = page.underTabId.takeIf { page.kind == PeekPage.Kind.PEEK },
        lastAccessedAt = System.currentTimeMillis()
    )
    val state = arc.state.value
    val space = listOfNotNull(spaceId, page.spaceId, state.activeSpaceId).first { id -> state.spaces.any { it.id == id } }
    // The panel lets go of the page before the tab takes it over.
    _peek.value = null
    live?.let { GeckoSessionRegistry.detachViewIfAttached(it) }
    if (!tab.isIncognito) {
        arc.update {
            it.copy(tabSpaces = it.tabSpaces + (tab.id to space), activeSpaceId = if (select) space else it.activeSpaceId)
        }
    }
    _tabs.value = _tabs.value + tab
    if (select) selectTab(tab.id)
    persistNormalTabs()
}

/** Keeps the peeked page as a tab next to the page it was opened from. */
fun BrowserViewModel.keepPeekInSplit() {
    val page = _peek.value ?: return
    if (page.isEmpty) return
    keepPeek(select = false)
    openSplit(page.tab.id)
}

/** Closes the panel when the tab under it is no longer the one on screen. */
internal fun BrowserViewModel.watchPeek() {
    viewModelScope.launch {
        _activeTabId.collect { active -> if (_peek.value?.underTabId?.let { it != active } == true) closePeek() }
    }
}

// ---------- Links from other apps ----------

/**
 * Opens a link that another app sent, following the user's Link Routing. Returns false when no
 * routing is set up, and then the browser opens it as it always has.
 */
fun BrowserViewModel.routeIncomingLink(url: String): Boolean {
    val profileId = activeProfile.value.id
    val routing = SiteData.readRouting(getApplication<Application>(), profileId)
    if (!routing.isInUse || !isWebUrl(url)) return false
    viewModelScope.launch {
        // On a cold start the saved tabs and Spaces are still being read.
        withTimeoutOrNull(5_000L) {
            while (!isInitialTabsRestored || !arc.isLoaded(profileId)) delay(25L)
        }
        when (val destination = routing.destinationFor(url, arc.state.value.spaces.map { it.id })) {
            LinkDestination.Little -> openLittle(url, fromOtherApp = true)
            LinkDestination.Main -> openIncomingLinkInTab(url)
            is LinkDestination.Space -> {
                closePeek()
                arc.update { it.copy(activeSpaceId = destination.spaceId) }
                createNewTab(url = url)
            }
        }
    }
    return true
}

/** The browser's own way of opening a link from another app. */
fun BrowserViewModel.openIncomingLinkInTab(url: String) {
    if (settings.value.openExternalLinksInNewTab) createNewTab(url = url, isIncognito = false) else openUrlInActiveTab(url)
}

fun BrowserViewModel.saveLinkRouting(routing: LinkRouting) = siteData.setRouting(routing)

/** Opens a link from a page in a new tab of another Space. */
fun BrowserViewModel.openLinkInSpace(url: String, spaceId: String) {
    val space = arc.state.value.spaces.firstOrNull { it.id == spaceId } ?: return
    if (!isWebUrl(url)) return
    val stay = _activeTabId.value
    createNewTab(url = url, selectTab = false)
    val opened = _tabs.value.last().id
    if (opened == stay) return
    arc.update { it.copy(tabSpaces = it.tabSpaces + (opened to spaceId)) }
    showSnackbar(
        message = getString(R.string.arc_opened_in_space_fmt, "${space.icon} ${space.title}"),
        actionLabel = getString(R.string.arc_view),
        onAction = { selectTab(opened) }
    )
}
