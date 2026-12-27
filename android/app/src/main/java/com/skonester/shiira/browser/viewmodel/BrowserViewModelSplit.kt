package com.skonester.shiira.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.SplitLayout
import com.skonester.shiira.browser.arc.SplitView
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.data.BrowserTab
import kotlinx.coroutines.launch

// --- Split View ---
//
// The two tabs stay ordinary tabs. While one of them is active both are shown, and any other tab
// is shown on its own, so the pair is there again when the user comes back to it.

/** The tab shown next to [tab] right now, if any. */
internal fun SplitView.partnerIn(tabs: List<BrowserTab>, tab: BrowserTab): BrowserTab? {
    if (tab.isNewTab) return null
    val partner = partnerOf(tab.id) ?: return null
    return tabs.firstOrNull { it.id == partner && !it.isNewTab }
}

/** Tabs that can go next to the one on screen: ordinary tabs next to ordinary ones, private next to private. */
internal fun BrowserViewModel.splitCandidates(): List<BrowserTab> {
    val active = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: return emptyList()
    val state = arc.state.value
    return _tabs.value
        .filter { it.id != active.id && !it.isNewTab && it.isIncognito == active.isIncognito }
        .sortedWith(
            // Tabs of the Space on screen first.
            compareByDescending<BrowserTab> { active.isIncognito || state.spaceOfTab(it.id).let { space -> space == null || space == state.activeSpaceId } }
                .thenByDescending { it.lastAccessedAt }
        )
}

/** Shows the active tab next to another one. */
fun BrowserViewModel.openSplit(tabId: String) {
    val active = _tabs.value.firstOrNull { it.id == _activeTabId.value }
    if (active == null || active.isNewTab) {
        showSnackbar(getString(R.string.arc_split_open_page_first))
        return
    }
    if (splitCandidates().none { it.id == tabId }) return
    closeOverlay()
    val current = _split.value
    _split.value = when {
        current == null || active.id !in current -> SplitView(active.id, tabId)
        // The page that stays keeps its place.
        active.id == current.firstId -> current.copy(secondId = tabId)
        else -> current.copy(firstId = tabId)
    }
}

/** Opens a link in a new tab next to the active one. */
fun BrowserViewModel.openLinkInSplit(url: String) {
    val active = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: return
    if (!isWebUrl(url) || active.isNewTab) return
    val before = _tabs.value.mapTo(HashSet()) { it.id }
    createNewTab(url = url, isIncognito = active.isIncognito, selectTab = false, openerTabId = active.id)
    _tabs.value.lastOrNull { it.id !in before }?.let { openSplit(it.id) }
}

/** Asks which tab goes next to this one, or what to do with the split that is there. */
fun BrowserViewModel.showSplitMenu() {
    val active = _tabs.value.firstOrNull { it.id == _activeTabId.value } ?: return
    closeOverlay()
    when {
        _split.value?.partnerIn(_tabs.value, active) != null -> showArcMenu(SidebarMenu.Split)
        active.isNewTab -> showSnackbar(getString(R.string.arc_split_open_page_first))
        splitCandidates().isEmpty() -> showSnackbar(getString(R.string.arc_split_no_other_tab))
        else -> showArcMenu(SidebarMenu.PickSplit)
    }
}

fun BrowserViewModel.closeSplit() {
    _split.value = null
}

fun BrowserViewModel.swapSplit() {
    _split.value = _split.value?.swapped()
}

fun BrowserViewModel.resizeSplit(ratio: Float) {
    _split.value = _split.value?.resized(ratio)
}

fun BrowserViewModel.arrangeSplit(layout: SplitLayout) {
    _split.value = _split.value?.copy(layout = layout)
}

/** Ends the split when one of its tabs is closed, moved to another profile, or put away. */
internal fun BrowserViewModel.watchSplit() {
    viewModelScope.launch {
        _tabs.collect { tabs ->
            val split = _split.value ?: return@collect
            if (tabs.none { it.id == split.firstId } || tabs.none { it.id == split.secondId }) closeSplit()
        }
    }
}
