package com.skonester.shiira.browser.arc.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MAX_SPLIT_RATIO
import com.skonester.shiira.browser.arc.MIN_SPLIT_RATIO
import com.skonester.shiira.browser.arc.PaneRect
import com.skonester.shiira.browser.arc.SplitLayout
import com.skonester.shiira.browser.arc.SplitView
import com.skonester.shiira.browser.arc.splitRects
import com.skonester.shiira.browser.browser.gecko.ExtensionActionController
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.viewmodel.PageError
import com.skonester.shiira.browser.ui.PageErrorOverlay
import com.skonester.shiira.browser.ui.gecko.GeckoViewContainer
import kotlinx.coroutines.delay

/**
 * Two pages at once, with a bar between them to drag or tap. Touching a page makes its tab the
 * active one, so the toolbar and every menu act on it.
 */
@Composable
internal fun SplitPanes(
    split: SplitView,
    first: BrowserTab,
    second: BrowserTab,
    activeId: String,
    settings: BrowserSettings,
    pageError: PageError?,
    /** The page that fills the screen, such as a video. */
    fullscreenId: String?,
    onSelect: (String) -> Unit,
    onResize: (Float) -> Unit,
    onMenu: () -> Unit,
    onRetry: (PageError) -> Unit,
    onCloseTab: (String) -> Unit
) {
    MoveKeyboardFocus(activeId, split.partnerOf(activeId))
    SplitArea(split, activeId, fullscreenId, onSelect, onResize, onMenu) { tabId ->
        val tab = if (tabId == first.id) first else second
        GeckoViewContainer(
            activeTab = tab,
            settings = settings,
            // Extensions know one active tab, and the last page to be drawn would become it.
            onAttached = if (tabId == activeId) null else {
                {
                    GeckoSessionRegistry.peekManaged(activeId)?.let { ExtensionActionController.setTabActive(activeId, it.session, true) }
                }
            }
        )
        if (pageError != null && pageError.tabId == tabId) {
            PageErrorOverlay(error = pageError, onRetry = { onRetry(pageError) }, onClose = { onCloseTab(tabId) })
        }
    }
    LaunchedEffect(activeId) {
        GeckoSessionRegistry.peekManaged(activeId)?.let { ExtensionActionController.setTabActive(activeId, it.session, true) }
    }
}

/** A tab chosen from a menu gets the hardware keyboard too, if the other page had it. */
@Composable
private fun MoveKeyboardFocus(activeId: String, partnerId: String?) {
    LaunchedEffect(activeId) {
        val other = partnerId?.let { GeckoSessionRegistry.peekManaged(it)?.attachedView } ?: return@LaunchedEffect
        if (other.isFocused) GeckoSessionRegistry.peekManaged(activeId)?.attachedView?.requestFocus()
    }
}

/** Where the panes and the bar go. The pages themselves come from [page]. */
@Composable
internal fun SplitArea(
    split: SplitView,
    activeId: String,
    fullscreenId: String?,
    onSelect: (String) -> Unit,
    onResize: (Float) -> Unit,
    onMenu: () -> Unit,
    page: @Composable (String) -> Unit
) {
    val density = LocalDensity.current
    val keyboard = WindowInsets.ime.getBottom(density)
    // While the keyboard slides, the pages keep their size. Laying out two pages for every frame
    // of it is slow, so they change once, when it has stopped.
    var settledKeyboard by remember { mutableIntStateOf(keyboard) }
    LaunchedEffect(keyboard) {
        delay(90L)
        settledKeyboard = keyboard
    }
    val settled = remember { SettledArea() }
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(MaterialTheme.colorScheme.surfaceContainerHighest).testTag("arc_split")) {
        val width = constraints.maxWidth
        if (keyboard == settledKeyboard || settled.width != width) {
            settled.width = width
            settled.height = constraints.maxHeight
            settled.keyboard = keyboard
        }
        val height = settled.height
        val isTyping = settled.keyboard > 0
        val gap = with(density) { 12.dp.roundToPx() }
        // The keyboard must not turn a tall screen into a wide one.
        val fullHeight = height + settled.keyboard
        val layout = split.layoutFor(width, fullHeight)
        val rects = splitRects(width, height, gap, split.shareNow(activeId, layout, isTyping), layout)

        // Always in the same order, so that swapping moves the pages instead of making them again.
        for (id in listOf(split.firstId, split.secondId).sorted()) {
            if (fullscreenId != null && fullscreenId != id) continue
            key(id) {
                val area = when {
                    fullscreenId == id -> PaneRect(0, 0, width, height)
                    id == split.firstId -> rects.first
                    else -> rects.second
                }
                SplitPane(area, isActive = id == activeId, showsBorder = fullscreenId == null, onSelect = { onSelect(id) }, testTag = "arc_split_pane_$id") { page(id) }
            }
        }
        if (fullscreenId == null) SplitDivider(rects.divider, width, height, gap, split.ratio, layout, onResize, onMenu)
    }
}

/** The room the pages were last laid out in. */
private class SettledArea(var width: Int = 0, var height: Int = 0, var keyboard: Int = 0)

@Composable
private fun SplitPane(
    area: PaneRect,
    isActive: Boolean,
    showsBorder: Boolean,
    onSelect: () -> Unit,
    testTag: String,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val select by rememberUpdatedState(onSelect)
    val active by rememberUpdatedState(isActive)
    Box(
        Modifier
            .offset { IntOffset(area.x, area.y) }
            // May be taller than the room there is while the keyboard moves.
            .wrapContentSize(Alignment.TopStart, unbounded = true)
            .size(with(density) { area.width.toDp() }, with(density) { area.height.toDp() })
            .clipToBounds()
            .background(MaterialTheme.colorScheme.background)
            // Only watches: the page gets the same touch.
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    if (!active) select()
                }
            }
            .testTag(testTag)
    ) {
        content()
        if (isActive && showsBorder) Box(Modifier.fillMaxSize().border(2.dp, MaterialTheme.colorScheme.primary))
    }
}

/** The bar between the pages: drag it to give one more room, tap it for the options. */
@Composable
private fun SplitDivider(
    bar: PaneRect,
    width: Int,
    height: Int,
    gap: Int,
    ratio: Float,
    layout: SplitLayout,
    onResize: (Float) -> Unit,
    onMenu: () -> Unit
) {
    val density = LocalDensity.current
    val isColumns = layout == SplitLayout.COLUMNS
    val room = ((if (isColumns) width else height) - gap).coerceAtLeast(1).toFloat()
    // The pages keep their size until the finger lifts: laying them out for every step is slow.
    var dragged by remember { mutableStateOf<Float?>(null) }
    val current by rememberUpdatedState(ratio)
    val resize by rememberUpdatedState(onResize)
    val label = stringResource(R.string.arc_split_options)
    val reach = with(density) { 8.dp.roundToPx() }
    val shown = dragged?.let { (room * it).toInt() } ?: if (isColumns) bar.x else bar.y

    if (dragged != null) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)))
    Box(
        modifier = Modifier
            .offset { if (isColumns) IntOffset(shown - reach, 0) else IntOffset(0, shown - reach) }
            .size(
                with(density) { (if (isColumns) gap + reach * 2 else width).toDp() },
                with(density) { (if (isColumns) height else gap + reach * 2).toDp() }
            )
            .draggable(
                orientation = if (isColumns) Orientation.Horizontal else Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    dragged = ((dragged ?: current) + delta / room).coerceIn(MIN_SPLIT_RATIO, MAX_SPLIT_RATIO)
                },
                onDragStarted = { dragged = current },
                onDragStopped = {
                    dragged?.let(resize)
                    dragged = null
                }
            )
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onMenu)
            .semantics { contentDescription = label }
            .testTag("arc_split_divider"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .then(with(density) { if (isColumns) Modifier.size(gap.toDp(), height.toDp()) else Modifier.size(width.toDp(), gap.toDp()) })
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        )
        Box(
            Modifier
                .then(if (isColumns) Modifier.size(4.dp, 44.dp) else Modifier.size(44.dp, 4.dp))
                .clip(RoundedCornerShape(2.dp))
                .background(if (dragged != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        )
    }
}
