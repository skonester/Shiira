package com.skonester.shiira.browser.ui

import android.content.Context
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.viewmodel.*

/**
 * Activity-level hardware keyboard shortcut dispatcher for Shiira.
 *
 * Intercepted inside [com.skonester.shiira.browser.MainActivity.dispatchKeyEvent] BEFORE the focused
 * browser view consumes key events, so all standard Chrome/Desktop browser
 * keyboard shortcuts work reliably across phones, tablets, Chromebooks, and DeX.
 */
object BrowserShortcutDispatcher {
    @Volatile
    var activeHandler: ((KeyEvent) -> Boolean)? = null
}

@Composable
internal fun BindBrowserKeyboardShortcuts(
    viewModel: BrowserViewModel,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit
) {
    val context = LocalContext.current

    SideEffect {
        BrowserShortcutDispatcher.activeHandler = { event ->
            handleBrowserKeyEvent(
                event = event,
                context = context,
                viewModel = viewModel,
                overflowMenuExpanded = overflowMenuExpanded,
                onOverflowMenuChange = onOverflowMenuChange,
                onNavigateBackInCurrentTab = onNavigateBackInCurrentTab
            )
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            BrowserShortcutDispatcher.activeHandler = null
        }
    }
}

private fun handleBrowserKeyEvent(
    event: KeyEvent,
    context: Context,
    viewModel: BrowserViewModel,
    overflowMenuExpanded: Boolean,
    onOverflowMenuChange: (Boolean) -> Unit,
    onNavigateBackInCurrentTab: () -> Unit
): Boolean {
    if (event.action != KeyEvent.ACTION_DOWN) return false

    val isCtrl = event.isCtrlPressed || event.isMetaPressed
    val isShift = event.isShiftPressed
    val isAlt = event.isAltPressed
    val keyCode = event.keyCode

    val activeTab = viewModel.activeTab.value
    val tabs = viewModel.tabs.value
    val settings = viewModel.settings.value
    val overlay = viewModel.overlay.value
    val findInPage = viewModel.findInPage.value

    fun adjustZoom(targetPercent: Int) {
        val clamped = targetPercent.coerceIn(50, 200)
        ShiiraFeedback.dialTick()
        viewModel.updateSettings { it.copy(textZoomPercent = clamped) }
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.setPageZoomPercent(
            zoomPercent = clamped,
            settings = settings.copy(textZoomPercent = clamped)
        )
        viewModel.showSnackbar("Zoom: $clamped%")
    }

    // With more than one Space, tab shortcuts stay in the Space on screen.
    fun cycleTabs(delta: Int) {
        val modeTabs = viewModel.tabsForSwiping(activeTab)
        if (modeTabs.size <= 1) return
        val currentIdx = modeTabs.indexOfFirst { it.id == activeTab.id }.coerceAtLeast(0)
        val nextIdx = (currentIdx + delta + modeTabs.size) % modeTabs.size
        ShiiraFeedback.selection()
        viewModel.selectTab(modeTabs[nextIdx].id)
    }

    fun selectTabByNumber(oneBasedIndex: Int) {
        val modeTabs = viewModel.tabsForSwiping(activeTab)
        if (modeTabs.isEmpty()) return
        val target = if (oneBasedIndex == 9) {
            modeTabs.last()
        } else {
            modeTabs.getOrNull(oneBasedIndex - 1) ?: return
        }
        ShiiraFeedback.selection()
        viewModel.selectTab(target.id)
    }

    fun triggerPrint() {
        if (!activeTab.isNewTab) {
            com.skonester.shiira.browser.browser.gecko.GeckoPageHelper.printPage(context, activeTab) { msg ->
                viewModel.showSnackbar(msg)
            }
        } else {
            viewModel.showSnackbar(context.getString(R.string.snackbar_nothing_to_print))
        }
    }

    // 1. Function keys & Escape (without modifiers)
    when (keyCode) {
        KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> {
            when {
                viewModel.activeNativeVideoPlayer.value != null -> {
                    viewModel.closeNativeVideoPlayer()
                    return true
                }
                overflowMenuExpanded -> {
                    onOverflowMenuChange(false)
                    return true
                }
                viewModel.peek.value != null -> {
                    viewModel.closePeek()
                    return true
                }
                findInPage.isActive -> {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.clearFindMatches(activeTab.id)
                    viewModel.setFindInPageActive(false)
                    return true
                }
                overlay is BrowserOverlay.Service -> {
                    if (com.skonester.shiira.browser.ui.screens.ServiceBackDispatcher.activeBackHandler?.invoke() == true) {
                        return true
                    }
                    viewModel.closeOverlay()
                    return true
                }
                overlay != BrowserOverlay.None -> {
                    viewModel.closeOverlay()
                    return true
                }
                keyCode == KeyEvent.KEYCODE_ESCAPE && activeTab.isLoading -> {
                    com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.stopLoading(activeTab.id)
                    return true
                }
            }
        }
        KeyEvent.KEYCODE_F5 -> {
            if (!activeTab.isNewTab) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url
                )
                return true
            }
        }
        KeyEvent.KEYCODE_F6 -> {
            viewModel.openOverlay(BrowserOverlay.Omnibox(if (activeTab.isNewTab) "" else activeTab.url))
            return true
        }
        KeyEvent.KEYCODE_F3 -> {
            if (!activeTab.isNewTab) {
                viewModel.setFindInPageActive(true)
                return true
            }
        }
        KeyEvent.KEYCODE_F12 -> {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEV_JS_CONSOLE))
            return true
        }
    }

    // 2. Alt + Key shortcuts
    if (isAlt && !isCtrl) {
        // Alt+1 to Alt+9 open a Space, as on the desktop.
        if (keyCode in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9) {
            val space = viewModel.arcState.value.orderedSpaces.getOrNull(keyCode - KeyEvent.KEYCODE_1) ?: return false
            ShiiraFeedback.selection()
            viewModel.focusSpace(space.id)
            return true
        }
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                onNavigateBackInCurrentTab()
                return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.goForward(activeTab.id)
                return true
            }
            KeyEvent.KEYCODE_MOVE_HOME, KeyEvent.KEYCODE_HOME -> {
                val homeTarget = settings.customHomepageUrl.trim().takeIf {
                    settings.homepageEnabled && settings.useCustomHomepage && it.isNotEmpty()
                } ?: BrowserTab.NEW_TAB_URL
                viewModel.openUrlInActiveTab(homeTarget)
                return true
            }
            KeyEvent.KEYCODE_D -> {
                viewModel.openOverlay(BrowserOverlay.Omnibox(if (activeTab.isNewTab) "" else activeTab.url))
                return true
            }
            KeyEvent.KEYCODE_F -> {
                onOverflowMenuChange(!overflowMenuExpanded)
                return true
            }
            KeyEvent.KEYCODE_E -> {
                if (isShift) {
                    viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
                    onOverflowMenuChange(false)
                } else {
                    onOverflowMenuChange(!overflowMenuExpanded)
                }
                return true
            }
        }
    }

    // 3. Ctrl / Cmd + Key shortcuts
    if (!isCtrl) return false

    // Ctrl+Alt shortcuts, the same as on the desktop.
    if (isAlt) {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                viewModel.focusAdjacentSpace(1)
                return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                viewModel.focusAdjacentSpace(-1)
                return true
            }
            KeyEvent.KEYCODE_N -> {
                viewModel.openLittle()
                return true
            }
        }
    }

    return when (keyCode) {
        KeyEvent.KEYCODE_C -> {
            // Without Shift this is "copy" in the page.
            val canCopy = isShift && com.skonester.shiira.browser.arc.isWebUrl(activeTab.url)
            if (canCopy) viewModel.copyTabLink(activeTab.id, markdown = isAlt)
            canCopy
        }
        KeyEvent.KEYCODE_T -> {
            if (isShift) {
                val recent = viewModel.recentlyClosedTabs.value.firstOrNull()
                if (recent != null) {
                    viewModel.createNewTab(url = recent.url, isIncognito = false)
                }
            } else {
                viewModel.createNewTab(isIncognito = activeTab.isIncognito)
            }
            onOverflowMenuChange(false)
            true
        }
        KeyEvent.KEYCODE_N -> {
            viewModel.createNewTab(isIncognito = isShift)
            onOverflowMenuChange(false)
            true
        }
        KeyEvent.KEYCODE_P -> {
            if (isShift) {
                viewModel.createNewTab(isIncognito = true)
            } else {
                triggerPrint()
            }
            onOverflowMenuChange(false)
            true
        }
        KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_F4 -> {
            if (viewModel.peek.value != null) viewModel.closePeek() else viewModel.closeTab(activeTab.id)
            true
        }
        KeyEvent.KEYCODE_TAB -> {
            cycleTabs(if (isShift) -1 else 1)
            true
        }
        KeyEvent.KEYCODE_PAGE_DOWN -> {
            cycleTabs(1)
            true
        }
        KeyEvent.KEYCODE_PAGE_UP -> {
            cycleTabs(-1)
            true
        }
        KeyEvent.KEYCODE_1 -> { selectTabByNumber(1); true }
        KeyEvent.KEYCODE_2 -> {
            // With Shift this captures the page, as on the desktop.
            if (isShift) viewModel.capturePage() else selectTabByNumber(2)
            true
        }
        KeyEvent.KEYCODE_3 -> { selectTabByNumber(3); true }
        KeyEvent.KEYCODE_4 -> { selectTabByNumber(4); true }
        KeyEvent.KEYCODE_5 -> { selectTabByNumber(5); true }
        KeyEvent.KEYCODE_6 -> { selectTabByNumber(6); true }
        KeyEvent.KEYCODE_7 -> { selectTabByNumber(7); true }
        KeyEvent.KEYCODE_8 -> { selectTabByNumber(8); true }
        KeyEvent.KEYCODE_9 -> { selectTabByNumber(9); true }
        KeyEvent.KEYCODE_L -> {
            viewModel.openOverlay(BrowserOverlay.Omnibox(if (activeTab.isNewTab) "" else activeTab.url))
            true
        }
        KeyEvent.KEYCODE_R -> {
            if (!activeTab.isNewTab) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.reload(
                    activeTab.id,
                    fallbackUrl = activeTab.url,
                    bypassCache = isShift
                )
            }
            true
        }
        KeyEvent.KEYCODE_EQUALS, KeyEvent.KEYCODE_PLUS, KeyEvent.KEYCODE_NUMPAD_ADD -> {
            adjustZoom(settings.textZoomPercent + 10)
            true
        }
        KeyEvent.KEYCODE_MINUS, KeyEvent.KEYCODE_NUMPAD_SUBTRACT -> {
            adjustZoom(settings.textZoomPercent - 10)
            true
        }
        KeyEvent.KEYCODE_0, KeyEvent.KEYCODE_NUMPAD_0 -> {
            adjustZoom(100)
            true
        }
        KeyEvent.KEYCODE_F -> {
            if (!activeTab.isNewTab) {
                viewModel.setFindInPageActive(true)
            }
            true
        }
        KeyEvent.KEYCODE_G -> {
            if (findInPage.isActive) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.findNext(activeTab.id, forward = !isShift)
            } else if (!activeTab.isNewTab) {
                viewModel.setFindInPageActive(true)
            }
            true
        }
        KeyEvent.KEYCODE_D -> {
            if (isShift) {
                viewModel.togglePin(activeTab.id)
            } else if (!activeTab.isNewTab) {
                viewModel.toggleBookmarkForActiveTab()
            }
            true
        }
        KeyEvent.KEYCODE_BACKSLASH -> {
            if (!isShift) return false
            if (viewModel.split.value?.contains(activeTab.id) == true) viewModel.closeSplit() else viewModel.showSplitMenu()
            true
        }
        KeyEvent.KEYCODE_A -> {
            // Without Shift this is "select all" in the page.
            if (isShift) viewModel.openOverlay(BrowserOverlay.Archive)
            isShift
        }
        KeyEvent.KEYCODE_H -> {
            viewModel.openOverlay(BrowserOverlay.History)
            true
        }
        KeyEvent.KEYCODE_J -> {
            viewModel.openOverlay(BrowserOverlay.Downloads)
            true
        }
        KeyEvent.KEYCODE_B -> {
            viewModel.openOverlay(BrowserOverlay.Bookmarks)
            true
        }
        KeyEvent.KEYCODE_O -> {
            if (isShift) {
                viewModel.openOverlay(BrowserOverlay.Bookmarks)
                true
            } else if (viewModel.peek.value != null) {
                // Keeps the page in Peek or Little Shiira as a tab, as on the desktop.
                viewModel.keepPeek()
                true
            } else {
                false
            }
        }
        KeyEvent.KEYCODE_DEL, KeyEvent.KEYCODE_FORWARD_DEL -> {
            if (isShift) {
                viewModel.openOverlay(BrowserOverlay.DeleteBrowsingData)
                true
            } else {
                false
            }
        }
        KeyEvent.KEYCODE_S -> {
            if (isShift) {
                viewModel.openOverlay(
                    if (overlay == BrowserOverlay.Sidebar) BrowserOverlay.None else BrowserOverlay.Sidebar
                )
            } else if (!activeTab.isNewTab) {
                viewModel.saveOfflinePageForActiveTab()
            }
            true
        }
        KeyEvent.KEYCODE_U -> {
            if (!activeTab.isNewTab) {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEV_PAGE_SOURCE))
            }
            true
        }
        KeyEvent.KEYCODE_I -> {
            if (isShift) {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.DEV_JS_CONSOLE))
                true
            } else {
                false
            }
        }
        KeyEvent.KEYCODE_COMMA -> {
            viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.MAIN))
            true
        }
        KeyEvent.KEYCODE_E -> {
            if (isShift) {
                viewModel.openOverlay(BrowserOverlay.Settings(SettingsSubScreen.EXTENSIONS))
                onOverflowMenuChange(false)
                true
            } else {
                false
            }
        }
        else -> false
    }
}
