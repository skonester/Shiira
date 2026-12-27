package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.ArcOptions
import com.skonester.shiira.browser.arc.MIN_PAGE_BRIGHTNESS
import com.skonester.shiira.browser.arc.OpenTab
import com.skonester.shiira.browser.arc.PinSection
import com.skonester.shiira.browser.arc.SidebarMenu
import com.skonester.shiira.browser.arc.addFolder
import com.skonester.shiira.browser.arc.addSpace
import com.skonester.shiira.browser.arc.archiveTabs
import com.skonester.shiira.browser.arc.bookmarksHtml
import com.skonester.shiira.browser.arc.cleanUrl
import com.skonester.shiira.browser.arc.clearArchive
import com.skonester.shiira.browser.arc.editSpace
import com.skonester.shiira.browser.arc.favoriteTab
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.arc.linkPin
import com.skonester.shiira.browser.arc.markdownLink
import com.skonester.shiira.browser.arc.moveSpace
import com.skonester.shiira.browser.arc.moveTabToSpace
import com.skonester.shiira.browser.arc.newArcId
import com.skonester.shiira.browser.arc.openTabIdsInSpace
import com.skonester.shiira.browser.arc.pinTab
import com.skonester.shiira.browser.arc.placePin
import com.skonester.shiira.browser.arc.removeArchived
import com.skonester.shiira.browser.arc.removeSpace
import com.skonester.shiira.browser.arc.repointPin
import com.skonester.shiira.browser.arc.tabToShow
import com.skonester.shiira.browser.arc.tabsToArchive
import com.skonester.shiira.browser.arc.todayTabs
import com.skonester.shiira.browser.arc.unpin
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.FindInPageState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Spaces, pinned tabs, favorites, folders and the archive ---
//
// The rules live in browser/arc/ArcRules.kt. These functions connect them to the open tabs.
// Private tabs are left out in openTabs(), so none of this ever sees one.

private fun BrowserTab.toOpenTab() = OpenTab(
    id = id,
    url = url,
    title = title,
    openerTabId = openerTabId,
    isNewTab = isNewTab,
    lastAccessedAt = lastAccessedAt
)

internal fun BrowserViewModel.openTabs(): List<OpenTab> =
    _tabs.value.filterNot { it.isIncognito }.map { it.toOpenTab() }

internal fun BrowserViewModel.watchArc() {
    viewModelScope.launch {
        activeProfile.collect { profile ->
            closePeek()
            siteData.open(profile.id)
            notes.open(profile.id)
            arc.open(profile.id)
            reconcileArc()
            archiveIdleTabs()
        }
    }
    viewModelScope.launch {
        combine(_tabs, _activeTabId) { tabs, activeId ->
            activeId to tabs.filterNot { it.isIncognito }.map { Triple(it.id, it.url, it.title) }
        }.distinctUntilChanged().collect { reconcileArc() }
    }
    watchPeek()
    watchPages()
    watchSplit()
    watchMutedTabs()
}

/** Matches Spaces and pins to the open tabs, once the profile's saved tabs are back. */
internal fun BrowserViewModel.reconcileArc() {
    if (!isInitialTabsRestored) return
    arc.reconcile(activeProfile.value.id, openTabs(), _activeTabId.value)
}

fun BrowserViewModel.saveArcNow() {
    arc.flush()
    notes.flush()
}

fun BrowserViewModel.showArcMenu(menu: SidebarMenu?) {
    _arcMenu.value = menu
}

/** Opens what was typed in the command bar in a new tab, or in this one if it is still empty. */
fun BrowserViewModel.openFromCommandBar(input: String) {
    val current = activeTab.value
    if (!current.isNewTab) createNewTab(isIncognito = current.isIncognito)
    openUrlInActiveTab(input)
}

fun BrowserViewModel.reopenLastClosedTab() {
    val closed = _recentlyClosedTabs.value.firstOrNull() ?: return
    _recentlyClosedTabs.value = _recentlyClosedTabs.value.drop(1)
    createNewTab(url = closed.url, initialTitle = closed.title)
}

/** Copies a tab's address without tracking parameters, as the desktop's Copy Link does. */
fun BrowserViewModel.copyTabLink(tabId: String, markdown: Boolean = false) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    copyLink(tab.title, tab.url, markdown)
}

fun BrowserViewModel.copyLink(title: String, url: String, markdown: Boolean = false) {
    val link = cleanUrl(url)
    val text = if (markdown) markdownLink(title, link) else link
    val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    runCatching { clipboard?.setPrimaryClip(ClipData.newPlainText("URL", text.take(65_536))) }
        .onSuccess { showSnackbar(getString(R.string.snackbar_link_copied)) }
}

/** Writes a Space's pinned tabs to the bookmarks file the user chose. */
fun BrowserViewModel.exportSpace(spaceId: String, target: Uri) {
    val content = arc.state.value.bookmarksHtml(spaceId)
    viewModelScope.launch {
        val saved = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = getApplication<Application>().contentResolver
                requireNotNull(resolver.openOutputStream(target, "wt")).use { it.write(content.toByteArray()) }
            }.isSuccess
        }
        showSnackbar(getString(if (saved) R.string.arc_exported else R.string.arc_export_failed))
    }
}

fun BrowserViewModel.updateArcOptions(transform: (ArcOptions) -> ArcOptions) =
    arc.update { it.copy(options = transform(it.options)) }

fun BrowserViewModel.setPageBrightness(percent: Int) =
    updateArcOptions { it.copy(pageBrightness = percent.coerceIn(MIN_PAGE_BRIGHTNESS, 100)) }

/** Runs [action] without letting it close the sidebar or another open panel. */
private inline fun BrowserViewModel.keepingOverlay(action: () -> Unit) {
    val current = _overlay.value
    action()
    _overlay.value = current
}

private fun BrowserViewModel.loadInTab(tabId: String, url: String) {
    updateTab(tabId) { it.copy(url = url, isLoading = true, progress = 10) }
    emitLoadUrl(tabId, url)
}

// ---------- Spaces ----------

/** Tabs the toolbar swipe and next/previous-tab shortcuts move through. */
internal fun BrowserViewModel.tabsForSwiping(current: BrowserTab): List<BrowserTab> {
    // The other page of a split is on screen already.
    val partner = _split.value?.partnerOf(current.id)
    val sameMode = _tabs.value.filter { it.isIncognito == current.isIncognito && it.id != partner }
    val state = arc.state.value
    if (current.isIncognito || state.spaces.size < 2) return sameMode
    val space = state.spaceOfTab(current.id) ?: state.activeSpaceId
    return sameMode.filter { it.id == current.id || (state.spaceOfTab(it.id) ?: space) == space }
}

/**
 * The tab to show after [closing] closes, when there is more than one Space: another tab of the
 * same Space, or a new one if that was the last. Null keeps the browser's usual choice.
 */
internal fun BrowserViewModel.nextTabInSameSpace(closing: BrowserTab, remaining: List<BrowserTab>): BrowserTab? {
    val state = arc.state.value
    if (closing.isIncognito || state.spaces.size < 2) return null
    val space = state.spaceOfTab(closing.id) ?: state.activeSpaceId
    val inSpace = remaining.filter { !it.isIncognito && state.spaceOfTab(it.id) == space }
    inSpace.firstOrNull { it.id == closing.openerTabId }?.let { return it }
    inSpace.maxByOrNull { it.lastAccessedAt }?.let { return it }
    val fresh = BrowserTab(isDesktopSite = settings.value.defaultDesktopSite)
    arc.update { it.copy(tabSpaces = it.tabSpaces + (fresh.id to space)) }
    _tabs.value = remaining + fresh
    return fresh
}

fun BrowserViewModel.focusSpace(spaceId: String) {
    val state = arc.state.value
    if (state.spaces.none { it.id == spaceId }) return
    val showing = _tabs.value.firstOrNull { it.id == _activeTabId.value }
    if (spaceId == state.activeSpaceId && showing?.isIncognito == false) return
    arc.update { it.copy(activeSpaceId = spaceId) }
    showTabOfSpace(spaceId)
}

private fun BrowserViewModel.showTabOfSpace(spaceId: String) = keepingOverlay {
    val target = arc.state.value.tabToShow(openTabs(), spaceId)
    if (target != null) selectTab(target) else createNewTab()
}

fun BrowserViewModel.focusAdjacentSpace(step: Int) {
    val ordered = arc.state.value.orderedSpaces
    if (ordered.size < 2) return
    val index = ordered.indexOfFirst { it.id == arc.state.value.activeSpaceId }
    focusSpace(ordered[(index + step + ordered.size) % ordered.size].id)
}

fun BrowserViewModel.createSpace(title: String, icon: String, color: Long) {
    val id = newArcId("s-")
    arc.update { it.addSpace(title, icon, color, id) }
    focusSpace(id)
}

fun BrowserViewModel.editSpace(spaceId: String, title: String, icon: String, color: Long) =
    arc.update { it.editSpace(spaceId, title, icon, color) }

fun BrowserViewModel.moveSpace(spaceId: String, step: Int) = arc.update { it.moveSpace(spaceId, step) }

/** Deletes a Space and closes its tabs. The caller asks first. */
fun BrowserViewModel.deleteSpace(spaceId: String) {
    val state = arc.state.value
    if (state.spaces.size < 2) return
    val closing = state.openTabIdsInSpace(spaceId)
    if (state.activeSpaceId == spaceId) {
        focusSpace(state.orderedSpaces.first { it.id != spaceId }.id)
    }
    arc.update { it.removeSpace(spaceId) }
    closeQuietly(closing)
}

private fun BrowserViewModel.closeQuietly(tabIds: Set<String>) = keepingOverlay {
    tabIds.forEach { closeTab(it, allowUndo = false) }
}

fun BrowserViewModel.moveTabToSpace(tabId: String, spaceId: String) {
    val space = arc.state.value.spaces.firstOrNull { it.id == spaceId } ?: return
    if (openTabs().none { it.id == tabId }) return
    val leaving = arc.state.value.activeSpaceId
    val wasShowing = _activeTabId.value == tabId
    arc.update { it.moveTabToSpace(tabId, spaceId) }
    if (wasShowing && spaceId != leaving) showTabOfSpace(leaving)
    showSnackbar(getString(R.string.arc_moved_to_space_fmt, "${space.icon} ${space.title}"))
}

// ---------- Pinned tabs and favorites ----------

/** Pins an open tab, or unpins it if it is pinned already. */
fun BrowserViewModel.togglePin(tabId: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val pin = arc.state.value.pinForTab(tabId)
    if (pin != null) {
        arc.update { it.unpin(pin.id) }
        showSnackbar(getString(R.string.arc_tab_unpinned))
        return
    }
    if (!canPin(tab)) return
    arc.update { it.pinTab(tab.toOpenTab()) }
    showSnackbar(getString(R.string.arc_tab_pinned))
}

fun BrowserViewModel.addTabToFavorites(tabId: String) {
    val tab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    if (!canPin(tab)) return
    arc.update { it.favoriteTab(tab.toOpenTab()) }
    showSnackbar(getString(R.string.arc_added_to_favorites))
}

private fun BrowserViewModel.canPin(tab: BrowserTab): Boolean {
    if (!tab.isIncognito && isWebUrl(tab.url)) return true
    showSnackbar(getString(if (tab.isIncognito) R.string.arc_private_not_pinned else R.string.arc_open_page_first))
    return false
}

/** Shows a pin or favorite: its open tab, or its page in a new tab. */
fun BrowserViewModel.openPin(pinId: String) {
    val pin = arc.state.value.pins.firstOrNull { it.id == pinId } ?: return
    val linked = _tabs.value.firstOrNull { it.id == pin.tabId }
    if (linked != null) {
        // A pinned tab left on the home page goes back to its pinned address.
        if (linked.isNewTab) loadInTab(linked.id, pin.url)
        selectTab(linked.id)
        return
    }
    val current = _tabs.value.firstOrNull { it.id == _activeTabId.value }
    val state = arc.state.value
    val canReuse = current != null && !current.isIncognito && current.isNewTab && !current.canGoBack &&
        state.pinForTab(current.id) == null
    if (canReuse) {
        arc.update { it.linkPin(pinId, current.id) }
        updateTab(current.id) { it.copy(title = pin.label, lastAccessedAt = System.currentTimeMillis()) }
        loadInTab(current.id, pin.url)
        _overlay.value = BrowserOverlay.None
        _findInPage.value = FindInPageState()
        persistNormalTabs()
    } else {
        createNewTab(url = pin.url, initialTitle = pin.label)
        val opened = _activeTabId.value
        arc.update { it.linkPin(pinId, opened) }
    }
}

/** Closes a pin's tab but keeps the pin, like the desktop's "Unload Tab". */
fun BrowserViewModel.closePinTab(pinId: String) {
    val tabId = arc.state.value.pins.firstOrNull { it.id == pinId }?.tabId ?: return
    closeQuietly(setOf(tabId))
}

/** Removes a pin or favorite and closes its tab. */
fun BrowserViewModel.deletePin(pinId: String) {
    val pin = arc.state.value.pins.firstOrNull { it.id == pinId } ?: return
    arc.update { it.unpin(pinId) }
    pin.tabId?.let { closeQuietly(setOf(it)) }
}

/** Takes a pin's tab back to the page that was pinned. */
fun BrowserViewModel.returnToPinnedPage(pinId: String) {
    val pin = arc.state.value.pins.firstOrNull { it.id == pinId } ?: return
    openPin(pinId)
    pin.tabId?.let { loadInTab(it, pin.url) }
}

/** Makes the page now open in a pin's tab the one it opens from now on. */
fun BrowserViewModel.useCurrentPageForPin(pinId: String) {
    val pin = arc.state.value.pins.firstOrNull { it.id == pinId } ?: return
    val tab = _tabs.value.firstOrNull { it.id == pin.tabId } ?: return
    arc.update { it.repointPin(pinId, tab.url, tab.title) }
    showSnackbar(getString(R.string.arc_pinned_page_updated))
}

/** Creates a folder, and moves a pin or an open tab into it when one is given. */
fun BrowserViewModel.createFolder(title: String, parentId: String? = null, pinId: String? = null, tabId: String? = null) {
    val folderId = newArcId("f-")
    val tab = openTabs().firstOrNull { it.id == tabId }
    arc.update { state ->
        val spaceId = state.folders.firstOrNull { it.id == parentId }?.spaceId
            ?: state.pins.firstOrNull { it.id == pinId }?.spaceId
            ?: tab?.let { state.spaceOfTab(it.id) }
            ?: state.activeSpaceId
        val withFolder = state.addFolder(title, spaceId, parentId, folderId)
        when {
            pinId != null -> withFolder.placePin(pinId, PinSection.PINNED, spaceId, folderId)
            tab != null -> withFolder.pinTab(tab, parentId = folderId)
            else -> withFolder
        }
    }
}

fun BrowserViewModel.movePinToSpace(pinId: String, spaceId: String) {
    val pin = arc.state.value.pins.firstOrNull { it.id == pinId } ?: return
    if (pin.tabId != null) moveTabToSpace(pin.tabId, spaceId)
    else arc.update { it.placePin(pinId, PinSection.PINNED, spaceId, null) }
}

/** Closes a tab from the sidebar, which stays open. */
fun BrowserViewModel.closeTabFromSidebar(tabId: String) = keepingOverlay { closeTab(tabId) }

/** The other Today tabs in the same Space as [tabId]. */
fun BrowserViewModel.otherTodayTabs(tabId: String): Set<String> {
    val state = arc.state.value
    val spaceId = state.spaceOfTab(tabId) ?: state.activeSpaceId
    return state.todayTabs(openTabs(), spaceId).map { it.id }.filterNot { it == tabId }.toSet()
}

fun BrowserViewModel.closeOtherTodayTabs(keepTabId: String) {
    val others = otherTodayTabs(keepTabId)
    if (_activeTabId.value in others) keepingOverlay { selectTab(keepTabId) }
    closeQuietly(others)
}

fun BrowserViewModel.updateArc(
    transform: (com.skonester.shiira.browser.arc.ArcState) -> com.skonester.shiira.browser.arc.ArcState
) = arc.update(transform)

// ---------- Archive ----------

fun BrowserViewModel.archiveTab(tabId: String) = archiveAndClose(openTabs().filter { it.id == tabId && isWebUrl(it.url) })

/** Arc's "Clear": the Today tabs of a Space go to the archive. A local file stays open, as it could not be reopened. */
fun BrowserViewModel.clearTodayTabs(spaceId: String = arc.state.value.activeSpaceId) {
    val today = arc.state.value.todayTabs(openTabs(), spaceId).filter { !it.isNewTab && isWebUrl(it.url) }
    if (today.isEmpty()) return
    archiveAndClose(today)
    val count = today.size
    showSnackbar(
        message = getApplication<Application>().resources
            .getQuantityString(R.plurals.arc_tabs_archived, count, count),
        actionLabel = getString(R.string.arc_view_archive),
        onAction = { openOverlay(BrowserOverlay.Archive) }
    )
}

private fun BrowserViewModel.archiveAndClose(tabs: List<OpenTab>) {
    if (tabs.isEmpty()) return
    arc.update { it.archiveTabs(tabs, System.currentTimeMillis()) }
    closeQuietly(tabs.map { it.id }.toSet())
}

/** Archives Today tabs left unopened for longer than the user chose. */
internal fun BrowserViewModel.archiveIdleTabs() {
    if (!isInitialTabsRestored || !arc.isLoaded(activeProfile.value.id)) return
    val open = openTabs()
    val playing = open.map { it.id }.filter { GeckoMediaSessionController.isTabPlaying(it) }.toSet()
    val inUse = playing + setOfNotNull(_split.value?.partnerOf(_activeTabId.value))
    val idle = arc.state.value.tabsToArchive(open, _activeTabId.value, System.currentTimeMillis(), inUse)
    archiveAndClose(idle)
}

/** Reopens an archived tab in the Space it came from. */
fun BrowserViewModel.restoreArchivedTab(archivedId: String) {
    val entry = arc.state.value.archive.firstOrNull { it.id == archivedId } ?: return
    arc.update { state ->
        val space = entry.spaceId?.takeIf { id -> state.spaces.any { it.id == id } } ?: state.activeSpaceId
        state.removeArchived(setOf(archivedId)).copy(activeSpaceId = space)
    }
    createNewTab(url = entry.url, initialTitle = entry.title)
}

fun BrowserViewModel.removeArchivedTab(archivedId: String) = arc.update { it.removeArchived(setOf(archivedId)) }

fun BrowserViewModel.clearArchive() = arc.update { it.clearArchive() }
