package com.skonester.shiira.browser.arc.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.miniPlayers
import com.skonester.shiira.browser.arc.toggleFolder
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.viewmodel.*
import kotlin.math.roundToInt

private val PanelShape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)

/** Slides the sidebar in over the page. Its menus can also open on their own, from a command. */
@Composable
internal fun ArcSidebarHost(
    visible: Boolean,
    viewModel: BrowserViewModel,
    tabs: List<BrowserTab>,
    activeTab: BrowserTab
) {
    val state by viewModel.arcState.collectAsStateWithLifecycle()
    val menu by viewModel.arcMenu.collectAsStateWithLifecycle()
    BackHandler(enabled = visible) { viewModel.closeOverlay() }

    val actions = remember(viewModel) {
        ArcSidebarActions(
            onOpenCommandBar = { viewModel.openOverlay(BrowserOverlay.Omnibox(asCommandBar = true)) },
            onNewTab = { viewModel.createNewTab() },
            onSelectTab = { viewModel.selectTab(it) },
            onCloseTab = { viewModel.closeTabFromSidebar(it) },
            onOpenPin = { viewModel.openPin(it) },
            onClosePinTab = { viewModel.closePinTab(it) },
            onToggleFolder = { id -> viewModel.updateArc { it.toggleFolder(id) } },
            onFocusSpace = { viewModel.focusSpace(it) },
            onClearToday = { viewModel.clearTodayTabs() },
            onOpenArchive = { viewModel.openOverlay(BrowserOverlay.Archive) },
            onOpenNotes = { viewModel.openNotes() },
            onMenu = { viewModel.showArcMenu(it) },
            onMediaCommand = { tabId, command -> viewModel.controlMedia(tabId, command) },
            onMediaSeek = { tabId, position -> viewModel.seekMedia(tabId, position) },
            onMediaDismiss = { viewModel.dismissMedia(it) }
        )
    }

    AnimatedVisibility(visible = visible, enter = fadeIn(tween(160)), exit = fadeOut(tween(140))) {
        val closeLabel = stringResource(R.string.arc_close_sidebar)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.42f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { viewModel.closeOverlay() }
                )
                .semantics { contentDescription = closeLabel }
                .testTag("arc_sidebar_scrim")
        )
    }
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(tween(210)) { -it },
        exit = slideOutHorizontally(tween(170)) { -it }
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            val panelWidth = (maxWidth * 0.86f).coerceAtMost(340.dp)
            val closeDistance = with(LocalDensity.current) { panelWidth.toPx() * 0.3f }
            var drag by remember { mutableFloatStateOf(0f) }
            val paneName = stringResource(R.string.arc_sidebar)
            Box(
                modifier = Modifier
                    .offset { IntOffset(drag.roundToInt(), 0) }
                    .width(panelWidth)
                    .fillMaxHeight()
                    .shadow(16.dp, PanelShape)
                    .clip(PanelShape)
                    .background(sidebarBrush(Color(state.activeSpace.color)))
                    // Taps on the panel's empty parts must not reach the scrim behind it.
                    .pointerInput(Unit) { detectTapGestures { } }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta -> drag = (drag + delta).coerceAtMost(0f) },
                        onDragStopped = { velocity ->
                            if (drag < -closeDistance || velocity < -900f) viewModel.closeOverlay() else drag = 0f
                        }
                    )
                    .semantics { paneTitle = paneName }
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
            ) {
                val split by viewModel.split.collectAsStateWithLifecycle()
                val partner = split?.partnerIn(tabs, activeTab)?.id
                val media by GeckoMediaSessionController.tabMedia.collectAsStateWithLifecycle()
                val dismissed by viewModel.dismissedMedia.collectAsStateWithLifecycle()
                val muted by GeckoMediaSessionController.mutedTabs.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalSplitPartner provides partner, LocalMutedTabs provides muted) {
                    ArcSidebar(
                        state = state,
                        tabs = tabs,
                        activeTabId = activeTab.id,
                        actions = actions,
                        modifier = Modifier.fillMaxSize(),
                        players = miniPlayers(media, tabs, setOfNotNull(activeTab.id, partner), dismissed)
                    )
                }
            }
        }
    }

    ArcMenuHost(menu = menu, state = state, tabs = tabs, viewModel = viewModel, onMenuChange = { viewModel.showArcMenu(it) })
}
