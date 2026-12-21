package com.skonester.shiira.browser.viewmodel

import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ClosedTab
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.ReadingModeContent
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import kotlinx.coroutines.flow.update

// --- Reading Mode & Tab Groups ---

fun BrowserViewModel.showReadingMode(content: ReadingModeContent) {
    _readingModeContent.value = content
}

fun BrowserViewModel.closeReadingMode() {
    _readingModeContent.value = null
}

fun BrowserViewModel.addActiveTabToNewGroup() {
    val tab = activeTab.value
    val cleanExisting = tab.groupName?.trim().orEmpty()
    if (cleanExisting.isNotEmpty()) {
        showSnackbar(getString(R.string.snackbar_added_to_group_fmt, cleanExisting))
        return
    }
    val existingNames = _tabs.value
        .filter { it.isIncognito == tab.isIncognito }
        .mapNotNull { it.groupName?.trim()?.takeIf(String::isNotEmpty) }
        .toSet()
    var index = groupCounter.coerceAtLeast(1)
    var candidate = getString(R.string.tab_group_name_fmt, index)
    while (existingNames.any { it.equals(candidate, ignoreCase = true) }) {
        index++
        candidate = getString(R.string.tab_group_name_fmt, index)
    }
    groupCounter = index + 1
    val color = groupColors[(index - 1).mod(groupColors.size)]
    updateTab(tab.id) { it.copy(groupName = candidate, groupColor = color) }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_added_to_group_fmt, candidate))
}

fun BrowserViewModel.createNewTabInGroup(
    groupName: String,
    groupColor: Long,
    isIncognito: Boolean
) {
    val cleanName = groupName.trim().ifBlank {
        getString(R.string.tab_group_name_fmt, groupCounter++)
    }
    val newTab = BrowserTab(
        url = BrowserTab.NEW_TAB_URL,
        title = if (isIncognito) getString(R.string.new_incognito_tab) else getString(R.string.new_tab),
        isIncognito = isIncognito,
        isDesktopSite = settings.value.defaultDesktopSite,
        groupName = cleanName,
        groupColor = groupColor,
        isSecure = true,
        isLoading = false,
        progress = 0
    )
    _tabs.update { it + newTab }
    _activeTabId.value = newTab.id
    _overlay.value = BrowserOverlay.None
    _findInPage.value = FindInPageState()
    _readingModeContent.value = null
    ShiiraFeedback.event(SoundEvent.TAB_OPEN, isIncognito = isIncognito)
    persistNormalTabs()
}

fun BrowserViewModel.assignTabToGroup(
    tabId: String,
    groupName: String,
    groupColor: Long?
) {
    val cleanName = groupName.trim()
    if (cleanName.isBlank()) {
        removeTabFromGroup(tabId)
        return
    }
    val targetTab = _tabs.value.firstOrNull { it.id == tabId } ?: return
    val existingGroupColor = _tabs.value
        .firstOrNull {
            it.isIncognito == targetTab.isIncognito &&
                it.groupName.equals(cleanName, ignoreCase = true) &&
                it.groupColor != null
        }
        ?.groupColor
    val resolvedColor = existingGroupColor
        ?: groupColor
        ?: groupColors[(groupCounter++).mod(groupColors.size)]
    updateTab(tabId) {
        it.copy(groupName = cleanName, groupColor = resolvedColor)
    }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_added_to_group_fmt, cleanName))
}

fun BrowserViewModel.createTabGroupWithTabs(
    tabIds: List<String>,
    groupName: String,
    groupColor: Long
) {
    val idSet = tabIds.toSet()
    if (idSet.isEmpty()) return
    val cleanName = groupName.trim().ifBlank {
        getString(R.string.tab_group_name_fmt, groupCounter++)
    }
    _tabs.update { current ->
        current.map { tab ->
            if (tab.id in idSet) tab.copy(groupName = cleanName, groupColor = groupColor) else tab
        }
    }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_added_to_group_fmt, cleanName))
}

fun BrowserViewModel.renameTabGroup(
    oldName: String,
    newName: String,
    isIncognito: Boolean
) {
    val cleanNew = newName.trim()
    if (cleanNew.isBlank() || cleanNew == oldName) return
    _tabs.update { current ->
        current.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == oldName) {
                tab.copy(groupName = cleanNew)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.recolorTabGroup(
    groupName: String,
    newColor: Long,
    isIncognito: Boolean
) {
    _tabs.update { current ->
        current.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                tab.copy(groupColor = newColor)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
}

fun BrowserViewModel.removeTabFromGroup(tabId: String) {
    updateTab(tabId) { it.copy(groupName = null, groupColor = null) }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_tab_removed_from_group))
}

fun BrowserViewModel.ungroupAllInGroup(groupName: String, isIncognito: Boolean) {
    _tabs.update { current ->
        current.map { tab ->
            if (tab.isIncognito == isIncognito && tab.groupName == groupName) {
                tab.copy(groupName = null, groupColor = null)
            } else {
                tab
            }
        }
    }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_group_ungrouped_fmt, groupName))
}

fun BrowserViewModel.closeTabGroup(groupName: String, isIncognito: Boolean) {
    val currentList = _tabs.value
    val toClose = currentList.filter { it.isIncognito == isIncognito && it.groupName == groupName }
    if (toClose.isEmpty()) return
    val closeIds = toClose.map { it.id }.toSet()
    ShiiraFeedback.event(SoundEvent.TAB_CLOSE, isIncognito = isIncognito)
    toClose.forEach { tab ->
        if (!tab.isIncognito && !tab.isNewTab) {
            _recentlyClosedTabs.update { list ->
                listOf(ClosedTab(title = tab.title, url = tab.url)) + list
            }
        }
        cleanupClosedTabState(tab.id, tab.isIncognito)
    }
    val remaining = currentList.filterNot { it.id in closeIds }
    if (remaining.isEmpty()) {
        val fresh = BrowserTab(
            isIncognito = false,
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(fresh)
        _activeTabId.value = fresh.id
    } else {
        _tabs.value = remaining
        if (_activeTabId.value in closeIds) {
            val sameMode = remaining.lastOrNull { it.isIncognito == isIncognito }
            _activeTabId.value = (sameMode ?: remaining.last()).id
        }
    }
    persistNormalTabs()
    showSnackbar(getString(R.string.snackbar_closed_group_fmt, groupName))
}
