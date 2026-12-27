package com.skonester.shiira.browser.viewmodel

import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MediaCommand
import com.skonester.shiira.browser.arc.TabMedia
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController
import kotlinx.coroutines.launch

// --- The sidebar's mini player ---

fun BrowserViewModel.controlMedia(tabId: String, command: MediaCommand) = GeckoMediaSessionController.control(tabId, command)

fun BrowserViewModel.seekMedia(tabId: String, positionMs: Long) = GeckoMediaSessionController.seek(tabId, positionMs)

fun BrowserViewModel.setTabMuted(tabId: String, muted: Boolean) = GeckoMediaSessionController.setMuted(tabId, muted)

/** Says why a tab is silent when the user comes back to one they muted. */
internal fun BrowserViewModel.watchMutedTabs() {
    viewModelScope.launch {
        _activeTabId.collect { tabId ->
            if (tabId !in GeckoMediaSessionController.mutedTabs.value) return@collect
            showSnackbar(
                message = getString(R.string.arc_media_tab_muted),
                actionLabel = getString(R.string.arc_media_unmute),
                onAction = { setTabMuted(tabId, false) }
            )
        }
    }
}

/** Pauses a tab and puts its player away until it plays again, as on the desktop. */
fun BrowserViewModel.dismissMedia(media: TabMedia) {
    _dismissedMedia.value += media.tabId to media.startedAt
    GeckoMediaSessionController.pause(media.tabId)
}
