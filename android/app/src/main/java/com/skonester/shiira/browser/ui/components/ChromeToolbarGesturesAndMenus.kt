package com.skonester.shiira.browser.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPasteGo
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.withTimeoutOrNull

internal data class MenuRowHitTarget(
    val bounds: Rect,
    val enabled: Boolean,
    val onAction: () -> Unit
)

/**
 * Pure hit-testing helper shared by [OverflowMenuDragCoordinator] and [TabQuickMenuDragCoordinator].
 * Returns null whenever [pointerPos] is outside [menuBounds], over a gap/divider, or on a disabled row.
 */
internal fun resolveMenuHitKey(
    pointerPos: Offset,
    menuBounds: Rect?,
    targets: Map<String, MenuRowHitTarget>
): String? {
    if (menuBounds == null || !menuBounds.contains(pointerPos)) return null
    for ((key, target) in targets) {
        if (target.enabled && target.bounds.contains(pointerPos)) {
            return key
        }
    }
    return null
}

/**
 * Converts a composable's root-relative bounds into physical screen coordinates.
 * Needed when hit-testing across Activity and Popup windows (e.g. [ChromeTabQuickMenuPopup]).
 */
internal fun LayoutCoordinates.boundsOnScreen(hostView: View): Rect {
    val rootBounds = boundsInRoot()
    val loc = IntArray(2)
    hostView.getLocationOnScreen(loc)
    return Rect(
        left = rootBounds.left + loc[0],
        top = rootBounds.top + loc[1],
        right = rootBounds.right + loc[0],
        bottom = rootBounds.bottom + loc[1]
    )
}

internal fun LayoutCoordinates.originOnScreen(hostView: View): Offset {
    val rootPos = positionInRoot()
    val loc = IntArray(2)
    hostView.getLocationOnScreen(loc)
    return Offset(rootPos.x + loc[0], rootPos.y + loc[1])
}

/**
 * Coordinates exact bounds-based drag-to-select between the 3-dot toolbar button and [ChromeOverflowMenu].
 * Both live in the Activity window root coordinate space (`boundsInRoot()`).
 */
internal object OverflowMenuDragCoordinator {
    var menuBoundsInRoot: Rect? = null
    private val rowTargets = LinkedHashMap<String, MenuRowHitTarget>()
    var highlightedRowKey by mutableStateOf<String?>(null)

    fun registerRow(key: String, bounds: Rect, enabled: Boolean, onAction: () -> Unit) {
        rowTargets[key] = MenuRowHitTarget(bounds = bounds, enabled = enabled, onAction = onAction)
    }

    fun unregisterRow(key: String) {
        rowTargets.remove(key)
        if (highlightedRowKey == key) {
            highlightedRowKey = null
        }
    }

    fun resolveHitKey(pointerRootPos: Offset): String? {
        return resolveMenuHitKey(pointerRootPos, menuBoundsInRoot, rowTargets)
    }

    fun triggerKey(key: String?): Boolean {
        val target = key?.let { rowTargets[it] }
        highlightedRowKey = null
        if (target != null && target.enabled) {
            target.onAction()
            return true
        }
        return false
    }

    fun clear() {
        highlightedRowKey = null
        menuBoundsInRoot = null
        rowTargets.clear()
    }
}

/**
 * Coordinates exact screen-coordinate drag-to-select between the Tab switcher button
 * and the Popup-window [ChromeTabQuickMenuPopup].
 */
internal object TabQuickMenuDragCoordinator {
    var menuBoundsOnScreen: Rect? = null
    private val rowTargets = LinkedHashMap<String, MenuRowHitTarget>()
    var highlightedRowKey by mutableStateOf<String?>(null)

    fun registerRow(key: String, boundsOnScreen: Rect, enabled: Boolean, onAction: () -> Unit) {
        rowTargets[key] = MenuRowHitTarget(bounds = boundsOnScreen, enabled = enabled, onAction = onAction)
    }

    fun unregisterRow(key: String) {
        rowTargets.remove(key)
        if (highlightedRowKey == key) {
            highlightedRowKey = null
        }
    }

    fun resolveHitKey(pointerScreenPos: Offset): String? {
        return resolveMenuHitKey(pointerScreenPos, menuBoundsOnScreen, rowTargets)
    }

    fun triggerKey(key: String?): Boolean {
        val target = key?.let { rowTargets[it] }
        highlightedRowKey = null
        if (target != null && target.enabled) {
            target.onAction()
            return true
        }
        return false
    }

    fun clear() {
        highlightedRowKey = null
        menuBoundsOnScreen = null
        rowTargets.clear()
    }
}

/**
 * Full-header horizontal swipe modifier matching Chrome Android:
 * - Observes pointer events across the entire toolbar (address bar, buttons, or blank space).
 * - Only engages when movement is clearly horizontal and no popup/overflow menu is open.
 * - Immediately yields vertical drags (3-dot pull-down, tab button slide, address bar vertical swipe)
 *   and quick taps cleanly to child handlers.
 */
internal fun Modifier.chromeHeaderHorizontalSwipe(
    key: Any?,
    enabled: Boolean,
    onHorizontalDragOffset: (Float) -> Unit,
    onHorizontalDragEnd: (totalDx: Float, velocityX: Float) -> Unit
): Modifier = pointerInput(key, enabled) {
    if (!enabled) return@pointerInput
    val touchSlop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var totalDx = 0f
        var totalDy = 0f
        var lockedHorizontal = false
        var abortedVertical = false
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) {
                if (lockedHorizontal) {
                    val vx = velocityTracker.calculateVelocity().x
                    onHorizontalDragEnd(totalDx, vx)
                }
                break
            }

            velocityTracker.addPosition(change.uptimeMillis, change.position)
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y

            if (abortedVertical) continue

            if (!lockedHorizontal) {
                val absX = abs(totalDx)
                val absY = abs(totalDy)
                if (absX > touchSlop && absX > absY * 1.15f) {
                    lockedHorizontal = true
                    change.consume()
                    onHorizontalDragOffset(totalDx)
                } else if (absY > touchSlop && absY >= absX * 1.05f) {
                    abortedVertical = true
                }
            } else {
                change.consume()
                onHorizontalDragOffset(totalDx)
            }
        }
    }
}

/**
 * Chrome-style unified gesture detector for the Address Bar pill:
 * - Single tap -> opens Omnibox.
 * - Long press (hold) -> opens Address Bar Context Menu (Copy link, Move to bottom/top, Paste & Go, etc.).
 * - Swipe Up / Down -> opens the Tab Switcher (all tabs view).
 * (Horizontal tab swiping is handled smoothly across the entire header by [chromeHeaderHorizontalSwipe].)
 */
internal fun Modifier.chromeAddressBarGestures(
    key: Any?,
    onTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeOpenAllTabs: () -> Unit
): Modifier = pointerInput(key) {
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis
    val verticalThresholdPx = 28.dp.toPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var dragging = false
        var longPressed = false
        var canceledByParent = false

        val earlyResult = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                if (change.isConsumed) {
                    canceledByParent = true
                    return@withTimeoutOrNull false
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                if (hypot(totalDx, totalDy) > touchSlop) {
                    dragging = true
                    if (abs(totalDy) > abs(totalDx)) {
                        change.consume()
                    }
                    return@withTimeoutOrNull false
                }
            }
            false
        }

        if (canceledByParent) {
            return@awaitEachGesture
        }

        if (earlyResult == null && !dragging) {
            longPressed = true
            ShiiraFeedback.selection()
            onLongPress()
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                if (event.changes.none { it.pressed }) break
            }
            return@awaitEachGesture
        }

        if (earlyResult == true && !dragging && !longPressed) {
            ShiiraFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            if (change.isConsumed) {
                canceledByParent = true
                break
            }
            val delta = change.positionChange()
            totalDx += delta.x
            totalDy += delta.y
            if (abs(totalDy) > abs(totalDx)) {
                change.consume()
            }
        }

        if (!canceledByParent && abs(totalDy) > abs(totalDx) && abs(totalDy) >= verticalThresholdPx) {
            ShiiraFeedback.selection()
            onSwipeOpenAllTabs()
        }
    }
}

/**
 * Chrome-style gesture detector for Toolbar buttons (Tab Counter & 3-Dot Overflow):
 * - Single tap -> calls [onTap].
 * - When [openMenuOnImmediateDrag] is `true` (3-dot button):
 *   Hold OR immediate drag opens the menu and performs exact bounds hit-testing under the finger.
 *   Moving outside menu bounds immediately clears highlight and selects nothing on release.
 * - When [openMenuOnImmediateDrag] is `false` (Tab Switcher button — matches Chrome):
 *   Quick tap OR immediate vertical slide opens the Tab Switcher screen ([onImmediateVerticalSlide]).
 *   Holding past the long-press timeout opens the Tab Quick Options popup with exact screen-space hit-testing.
 */
internal fun Modifier.chromeHoldOrDragMenuTrigger(
    key: Any?,
    openMenuOnImmediateDrag: Boolean,
    anchorOriginProvider: () -> Offset,
    onTap: () -> Unit,
    onImmediateVerticalSlide: (() -> Unit)? = null,
    onOpenMenu: () -> Unit,
    resolveHitKey: (Offset) -> String?,
    onHighlightKeyChange: (String?) -> Unit,
    onSelectKey: (String) -> Unit
): Modifier = pointerInput(key, openMenuOnImmediateDrag) {
    val touchSlop = viewConfiguration.touchSlop * 0.85f
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var totalDx = 0f
        var totalDy = 0f
        var menuOpened = false
        var currentHighlight: String? = null
        var canceledByParent = false

        val earlyResult = withTimeoutOrNull(longPressTimeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Main)
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) return@withTimeoutOrNull true
                if (change.isConsumed) {
                    canceledByParent = true
                    return@withTimeoutOrNull false
                }
                val delta = change.positionChange()
                totalDx += delta.x
                totalDy += delta.y
                val dist = hypot(totalDx, totalDy)
                if (dist > touchSlop) {
                    if (openMenuOnImmediateDrag) {
                        if (abs(totalDy) >= abs(totalDx) * 0.65f) {
                            change.consume()
                            menuOpened = true
                            ShiiraFeedback.selection()
                            onOpenMenu()
                            return@withTimeoutOrNull false
                        }
                        // Horizontal move before menu opens yields to full-header tab swipe.
                        canceledByParent = true
                        return@withTimeoutOrNull false
                    } else {
                        if (abs(totalDy) > abs(totalDx) * 1.05f) {
                            // Chrome Tab button behavior: immediate tap-and-slide opens Tab Switcher screen.
                            change.consume()
                            ShiiraFeedback.selection()
                            (onImmediateVerticalSlide ?: onTap).invoke()
                            while (true) {
                                val rest = awaitPointerEvent(PointerEventPass.Main)
                                if (rest.changes.none { it.pressed }) break
                            }
                            canceledByParent = true
                            return@withTimeoutOrNull false
                        }
                        // Horizontal move yields to full-header tab swipe.
                        canceledByParent = true
                        return@withTimeoutOrNull false
                    }
                }
            }
            false
        }

        if (canceledByParent) {
            return@awaitEachGesture
        }

        if (earlyResult == true && !menuOpened) {
            ShiiraFeedback.click()
            onTap()
            return@awaitEachGesture
        }

        if (earlyResult == null && !menuOpened) {
            menuOpened = true
            ShiiraFeedback.selection()
            onOpenMenu()
        }

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Main)
            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
            if (change == null || !change.pressed) break
            change.consume()

            val pointerGlobalPos = anchorOriginProvider() + change.position
            val nextHitKey = resolveHitKey(pointerGlobalPos)
            if (nextHitKey != currentHighlight) {
                currentHighlight = nextHitKey
                if (nextHitKey != null) {
                    ShiiraFeedback.dialTick()
                }
                onHighlightKeyChange(nextHitKey)
            }
        }

        val finalKey = currentHighlight
        onHighlightKeyChange(null)
        if (finalKey != null) {
            ShiiraFeedback.click()
            onSelectKey(finalKey)
        }
    }
}

/**
 * Chrome-style Tab Quick Popup Menu:
 * 1. Close tab (with horizontal divider underneath)
 * 2. New tab
 * 3. New Incognito tab
 * 4. Add tab to new group
 */
@Composable
internal fun ChromeTabQuickMenuPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onCloseActiveTabClick: () -> Unit,
    onNewTabClick: () -> Unit,
    onNewIncognitoTabClick: () -> Unit,
    onAddTabToNewGroupClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val surfaceBg = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val highlightedKey = TabQuickMenuDragCoordinator.highlightedRowKey

    DisposableEffect(expanded) {
        if (!expanded) {
            TabQuickMenuDragCoordinator.clear()
        }
        onDispose {
            TabQuickMenuDragCoordinator.clear()
        }
    }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = {
            TabQuickMenuDragCoordinator.clear()
            onDismiss()
        },
        offset = DpOffset(x = (-12).dp, y = 6.dp),
        shape = RoundedCornerShape(22.dp),
        containerColor = surfaceBg,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .width(236.dp)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .testTag("tab_quick_dropdown_menu")
    ) {
        val popupView = LocalView.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { coords ->
                    TabQuickMenuDragCoordinator.menuBoundsOnScreen = coords.boundsOnScreen(popupView)
                }
        ) {
            TabQuickMenuRow(
                icon = Icons.Default.Close,
                label = stringResource(R.string.close_tab),
                highlighted = highlightedKey == "tab_quick_close_tab",
                registerDragTarget = true,
                testTag = "tab_quick_close_tab",
                onClick = { onDismiss(); onCloseActiveTabClick() }
            )
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                thickness = 0.7.dp,
                color = dividerColor
            )
            TabQuickMenuRow(
                icon = Icons.Default.Add,
                label = stringResource(R.string.new_tab),
                highlighted = highlightedKey == "tab_quick_new_tab",
                registerDragTarget = true,
                testTag = "tab_quick_new_tab",
                onClick = { onDismiss(); onNewTabClick() }
            )
            TabQuickMenuRow(
                isIncognitoIcon = true,
                label = stringResource(R.string.new_incognito_tab),
                highlighted = highlightedKey == "tab_quick_new_incognito_tab",
                registerDragTarget = true,
                testTag = "tab_quick_new_incognito_tab",
                onClick = { onDismiss(); onNewIncognitoTabClick() }
            )
            TabQuickMenuRow(
                icon = Icons.Outlined.DashboardCustomize,
                label = stringResource(R.string.menu_add_tab_to_group),
                highlighted = highlightedKey == "tab_quick_add_to_group",
                registerDragTarget = true,
                testTag = "tab_quick_add_to_group",
                onClick = { onDismiss(); onAddTabToNewGroupClick() }
            )
        }
    }
}

@Composable
private fun TabQuickMenuRow(
    icon: ImageVector? = null,
    isIncognitoIcon: Boolean = false,
    label: String,
    highlighted: Boolean,
    registerDragTarget: Boolean = false,
    testTag: String,
    onClick: () -> Unit
) {
    val highlightBg = if (highlighted) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent
    val contentTint = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    val popupView = LocalView.current
    val currentOnClick by rememberUpdatedState(onClick)

    if (registerDragTarget) {
        DisposableEffect(testTag) {
            onDispose {
                TabQuickMenuDragCoordinator.unregisterRow(testTag)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (registerDragTarget) {
                    Modifier.onGloballyPositioned { coords ->
                        TabQuickMenuDragCoordinator.registerRow(
                            key = testTag,
                            boundsOnScreen = coords.boundsOnScreen(popupView),
                            enabled = true,
                            onAction = { currentOnClick() }
                        )
                    }
                } else Modifier
            )
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(highlightBg)
            .clickable { ShiiraFeedback.click(); onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isIncognitoIcon) {
            IncognitoIcon(size = 20.dp, tint = contentTint)
        } else if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(20.dp))
        }
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            fontSize = 15.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = contentTint,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
internal fun AddressBarContextMenu(
    expanded: Boolean,
    currentUrl: String,
    isBottomPlacement: Boolean,
    onDismiss: () -> Unit,
    onCopyUrl: (String) -> Unit,
    onPasteAndGo: (String) -> Unit,
    onToggleAddressBarPosition: () -> Unit,
    onEditUrl: () -> Unit,
    onShareUrl: () -> Unit,
    onPageInfoClick: () -> Unit
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val surfaceBg = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainer
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.09f)
    val dividerColor = if (isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)

    val clipboardText = remember(expanded) { if (!expanded) "" else readClipboardText(context) }
    val cleanUrl = remember(currentUrl) { stripTrackingParameters(currentUrl) }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        containerColor = surfaceBg,
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        modifier = Modifier
            .width(268.dp)
            .border(1.dp, borderColor, RoundedCornerShape(22.dp))
            .testTag("address_bar_context_menu")
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                text = currentUrl,
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        HorizontalDivider(thickness = 0.6.dp, color = dividerColor)

        TabQuickMenuRow(
            icon = Icons.Outlined.ContentCopy,
            label = "Copy link",
            highlighted = false,
            testTag = "address_bar_menu_copy_link",
            onClick = { onDismiss(); onCopyUrl(currentUrl) }
        )
        if (cleanUrl != currentUrl) {
            TabQuickMenuRow(
                icon = Icons.Outlined.AutoFixHigh,
                label = "Copy clean link (no trackers)",
                highlighted = false,
                testTag = "address_bar_menu_copy_clean_link",
                onClick = { onDismiss(); onCopyUrl(cleanUrl) }
            )
        }
        if (clipboardText.isNotBlank()) {
            TabQuickMenuRow(
                icon = Icons.Outlined.ContentPasteGo,
                label = if (clipboardText.startsWith("http")) "Open copied link" else "Search copied text",
                highlighted = false,
                testTag = "address_bar_menu_paste_go",
                onClick = { onDismiss(); onPasteAndGo(clipboardText) }
            )
        }
        TabQuickMenuRow(
            icon = Icons.Outlined.Edit,
            label = "Edit URL",
            highlighted = false,
            testTag = "address_bar_menu_edit_url",
            onClick = { onDismiss(); onEditUrl() }
        )
        TabQuickMenuRow(
            icon = Icons.Outlined.Share,
            label = "Share link",
            highlighted = false,
            testTag = "address_bar_menu_share_link",
            onClick = { onDismiss(); onShareUrl() }
        )
        HorizontalDivider(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp), thickness = 0.6.dp, color = dividerColor)
        TabQuickMenuRow(
            icon = if (isBottomPlacement) Icons.Outlined.VerticalAlignTop else Icons.Outlined.VerticalAlignBottom,
            label = if (isBottomPlacement) "Move address bar to top" else "Move address bar to bottom",
            highlighted = false,
            testTag = "address_bar_menu_toggle_position",
            onClick = { onDismiss(); onToggleAddressBarPosition() }
        )
        TabQuickMenuRow(
            icon = Icons.Outlined.Lock,
            label = "Site info & permissions",
            highlighted = false,
            testTag = "address_bar_menu_site_info",
            onClick = { onDismiss(); onPageInfoClick() }
        )
    }
}

private fun readClipboardText(context: Context): String = runCatching {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    val clip = cm?.primaryClip
    if (clip != null && clip.itemCount > 0) clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty() else ""
}.getOrDefault("")

private val TRACKING_QUERY_PARAMS = setOf(
    "fbclid", "gclid", "dclid", "msclkid", "twclid", "igshid", "mc_eid", "oly_enc_id",
    "oly_anon_id", "_hsenc", "_hsmi", "vero_id", "mkt_tok", "si", "ref", "ref_src"
)

internal fun stripTrackingParameters(url: String): String = runCatching {
    val uri = Uri.parse(url)
    val names = uri.queryParameterNames
    if (names.isEmpty()) return url
    val kept = names.filterNot { key ->
        val lower = key.lowercase()
        lower.startsWith("utm_") || TRACKING_QUERY_PARAMS.contains(lower)
    }
    if (kept.size == names.size) return url
    val builder = uri.buildUpon().clearQuery()
    kept.forEach { key -> uri.getQueryParameters(key).forEach { value -> builder.appendQueryParameter(key, value) } }
    builder.build().toString()
}.getOrDefault(url)
