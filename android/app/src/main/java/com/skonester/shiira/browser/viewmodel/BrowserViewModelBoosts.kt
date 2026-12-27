package com.skonester.shiira.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.Boost
import com.skonester.shiira.browser.arc.ZapState
import com.skonester.shiira.browser.arc.boostOrigin
import com.skonester.shiira.browser.arc.isTooBroad
import com.skonester.shiira.browser.arc.isValidSelector
import com.skonester.shiira.browser.browser.gecko.ArcPageBridge
import com.skonester.shiira.browser.browser.gecko.EngineCookieSyncBridge
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.FindInPageState
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// --- Boosts, Zap and links that open in Peek ---
//
// A Boost is the user's own CSS for a site. Zap adds to it by hiding what the user taps. Private
// pages get none of this: they send nothing here and receive no Boost.

/** Answers the pages. Set while the browser is on screen, see ArcPageHost. */
internal class PageHost(private val viewModel: BrowserViewModel) : ArcPageBridge.Host {
    override fun optionsFor(tabId: String, isPrivate: Boolean, url: String): ArcPageBridge.PageOptions {
        // Links in a preview stay in it.
        val isPeek = viewModel.peek.value?.tab?.id == tabId
        return ArcPageBridge.PageOptions(
            peekEnabled = !isPeek && viewModel.arcState.value.options.peekLinks,
            pinned = !isPrivate && viewModel.arcState.value.pinForTab(tabId) != null,
            css = if (isPrivate) "" else boostOrigin(url)?.let { viewModel.boosts.value[it] }?.styleSheet().orEmpty(),
            console = viewModel.settings.value.developerOptionsEnabled
        )
    }

    override fun onConsole(tabId: String, lines: List<ArcPageBridge.ConsoleLine>) = viewModel.onConsoleMessages(tabId, lines)

    override fun onPeekLink(tabId: String, url: String) {
        if (tabId == viewModel.activeTabId.value) viewModel.openPeek(url)
    }

    override fun onZapMarked(tabId: String, mark: ArcPageBridge.ZapMark) = viewModel.onZapMarked(tabId, mark)
    override fun onZapTaken(tabId: String, url: String, selector: String) = viewModel.onZapTaken(tabId, url, selector)
    override fun onPageLeft(tabId: String) = viewModel.onZapPageLeft(tabId)
}

/** Tells open pages when their Boost, pin or Peek setting changes. */
internal fun BrowserViewModel.watchPages() {
    viewModelScope.launch {
        combine(arcState, boosts) { state, boosts ->
            Triple(state.pins.mapNotNull { it.tabId }.toSet(), state.options.peekLinks, boosts)
        }.distinctUntilChanged().collect { ArcPageBridge.refresh() }
    }
    viewModelScope.launch {
        settings.map { it.developerOptionsEnabled }.distinctUntilChanged().collect { enabled ->
            EngineCookieSyncBridge.updatePageConsole(enabled)
            ArcPageBridge.refresh()
        }
    }
    // What a tab wrote to the console goes when the tab does.
    viewModelScope.launch {
        tabs.map { list -> list.map { it.id }.toSet() }.distinctUntilChanged().collect { open -> forgetConsoleOfClosedTabs(open) }
    }
}

/** The site a tab's Boost is for, or null when it cannot have one. */
fun BrowserViewModel.boostSiteOf(tab: BrowserTab): String? =
    if (tab.isIncognito || tab.isNewTab) null else boostOrigin(tab.url)

fun BrowserViewModel.openBoostEditor(origin: String? = boostSiteOf(activeTab.value)) {
    if (origin == null) {
        showSnackbar(getString(R.string.arc_boost_open_site))
        return
    }
    stopZap()
    _boostEditor.value = origin
}

fun BrowserViewModel.closeBoostEditor() {
    _boostEditor.value = null
}

/** Saves a site's Boost and says so if there is no room for another. */
fun BrowserViewModel.saveBoost(origin: String, boost: Boost): Boolean {
    val saved = siteData.setBoost(origin, boost)
    if (!saved) showSnackbar(getString(R.string.arc_boost_limit))
    return saved
}

// ---------- Zap ----------

fun BrowserViewModel.startZap() {
    val tab = activeTab.value
    val origin = boostSiteOf(tab)
    if (origin == null || !ArcPageBridge.startZap(tab.id)) {
        showSnackbar(getString(R.string.arc_boost_open_site))
        return
    }
    _boostEditor.value = null
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _zap.value = ZapState(tab.id, origin)
}

fun BrowserViewModel.stopZap() {
    val current = _zap.value ?: return
    _zap.value = null
    ArcPageBridge.stopZap(current.tabId)
}

fun BrowserViewModel.widenZap() {
    _zap.value?.let { ArcPageBridge.widenZap(it.tabId) }
}

fun BrowserViewModel.narrowZap() {
    _zap.value?.let { ArcPageBridge.narrowZap(it.tabId) }
}

fun BrowserViewModel.hideMarked() {
    _zap.value?.takeIf { it.mark?.marked == true }?.let { ArcPageBridge.takeZap(it.tabId) }
}

/** Shows the last part hidden since Zap started. */
fun BrowserViewModel.undoZap() {
    val current = _zap.value ?: return
    val last = current.hidden.lastOrNull() ?: return
    val boost = boosts.value[current.origin] ?: return
    if (saveBoost(current.origin, boost.copy(zaps = boost.zaps - last))) {
        _zap.value = current.copy(hidden = current.hidden.dropLast(1))
    }
}

internal fun BrowserViewModel.onZapMarked(tabId: String, mark: ArcPageBridge.ZapMark) {
    val current = _zap.value ?: return
    if (current.tabId == tabId) _zap.value = current.copy(mark = mark)
}

internal fun BrowserViewModel.onZapTaken(tabId: String, url: String, selector: String) {
    val current = _zap.value ?: return
    if (current.tabId != tabId || boostOrigin(url) != current.origin) return
    val before = boosts.value[current.origin] ?: Boost()
    val isUsable = isValidSelector(selector) && !isTooBroad(selector) && selector !in before.zaps
    // Hiding something on a site whose Boost is off turns the Boost on, or nothing would happen.
    val isSaved = isUsable && saveBoost(current.origin, before.copy(enabled = true, zaps = before.zaps + selector)) &&
        boosts.value[current.origin]?.zaps?.contains(selector) == true
    if (!isSaved) showSnackbar(getString(R.string.arc_zap_cannot_hide))
    _zap.value = current.copy(mark = null, hidden = if (isSaved) current.hidden + selector else current.hidden)
}

internal fun BrowserViewModel.onZapPageLeft(tabId: String) {
    if (_zap.value?.tabId == tabId) _zap.value = null
}
