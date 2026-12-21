package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.ScrollableState
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.gecko.ExtensionActionController
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import kotlin.math.abs
import org.mozilla.geckoview.WebExtension

/**
 * Adds a subtle desktop mouse hover fill and a crisp keyboard focus ring without changing touch UX.
 */
fun Modifier.desktopHoverAndFocus(
    shape: Shape = RoundedCornerShape(12.dp),
    hoverColor: Color? = null,
    focusColor: Color? = null,
    interactionSource: MutableInteractionSource? = null
): Modifier = composed {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val isHovered by source.collectIsHoveredAsState()
    val isFocused by source.collectIsFocusedAsState()
    val resolvedHover = hoverColor ?: MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val resolvedFocus = focusColor ?: MaterialTheme.colorScheme.primary
    this
        .hoverable(source)
        .then(
            if (isHovered) Modifier.background(resolvedHover, shape) else Modifier
        )
        .then(
            if (isFocused) Modifier.border(2.dp, resolvedFocus, shape) else Modifier
        )
}

/**
 * Triggers [onRightClick] when the user presses the secondary (right) mouse button on desktop.
 * Touch events are ignored so normal tap/long-press gestures are completely unaffected.
 */
fun Modifier.desktopRightClick(
    key: Any? = Unit,
    onRightClick: () -> Unit
): Modifier = pointerInput(key) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                val isMouseOrStylus = event.changes.any {
                    it.type == PointerType.Mouse || it.type == PointerType.Stylus
                }
                if (isMouseOrStylus) {
                    event.changes.forEach { it.consume() }
                    ShiiraFeedback.selection()
                    onRightClick()
                }
            }
        }
    }
}

/**
 * Enables desktop mouse click-drag panning and smooth eased mouse-wheel scrolling on any
 * Compose [ScrollableState] (e.g. Home `LazyColumn`, settings lists, tab grids).
 *
 * Strictly ignores [PointerType.Touch] so phone/tablet finger scrolling is 100% unchanged.
 */
fun Modifier.desktopMouseDragAndWheelScroll(
    scrollableState: ScrollableState,
    wheelStepDp: Dp = 140.dp
): Modifier = composed {
    val wheelStepPx = with(LocalDensity.current) { wheelStepDp.toPx() }
    this
        .pointerInput(scrollableState, wheelStepPx) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Scroll) {
                        val change = event.changes.firstOrNull() ?: continue
                        val scrollY = change.scrollDelta.y
                        if (abs(scrollY) > 0.001f) {
                            change.consume()
                            scrollableState.dispatchRawDelta(scrollY * wheelStepPx)
                        }
                    }
                }
            }
        }
        .pointerInput(scrollableState) {
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                if (down.type != PointerType.Mouse) return@awaitEachGesture
                if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture

                var totalDy = 0f
                var totalDx = 0f
                var dragging = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val delta = change.positionChange()
                    totalDx += delta.x
                    totalDy += delta.y
                    if (!dragging) {
                        if (abs(totalDy) > slop && abs(totalDy) > abs(totalDx)) {
                            dragging = true
                        }
                    }
                    if (dragging) {
                        change.consume()
                        val dy = -delta.y
                        if (abs(dy) > 0.25f) {
                            scrollableState.dispatchRawDelta(dy)
                        }
                    }
                }
            }
        }
}

/**
 * Desktop-mode inline Extensions cluster:
 * - Shows active extension browser/page action buttons inline (deduplicated by extension id),
 *   including live badge counters (e.g. uBlock Origin's blocked count).
 * - Tap opens the extension popup via the exact same path as [ExtensionToolbarBottomSheet] /
 *   [ExtensionPopupSheet].
 * - Long-press or right-click opens the extension's full options/panel page.
 * - Followed by the Extensions puzzle icon button opening the Extensions Manager screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DesktopInlineExtensionsRow(
    activeTabId: String,
    maxInlineActions: Int,
    buttonSize: Dp = 36.dp,
    onOpenExtensionsManager: () -> Unit,
    onShowSnackbar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val installed by ExtensionManager.extensions.collectAsState()
    val snapshots by ExtensionActionController.actionSnapshots.collectAsState()
    val icons by ExtensionActionController.extensionIcons.collectAsState()

    val inlineExtensions: List<Pair<WebExtension, ExtensionActionController.ExtensionActionSnapshot>> =
        remember(installed, snapshots, maxInlineActions) {
            if (maxInlineActions <= 0) {
                emptyList()
            } else {
                val eligible = installed.mapNotNull { ext ->
                    val snap = snapshots[ext.id] ?: return@mapNotNull null
                    val extEnabled = ext.metaData.enabled != false
                    if (!extEnabled || !snap.hasAction) null else ext to snap
                }
                deduplicateByExtensionId(eligible) { it.first.id }.take(maxInlineActions)
            }
        }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        inlineExtensions.forEach { (ext, snap) ->
            val iconBmp = snap.iconBitmap ?: icons[ext.id]
            val badgeText = snap.badgeText?.trim().orEmpty().take(5)
            val badgeBg = snap.badgeBackgroundColor?.let { Color(it) }
                ?: MaterialTheme.colorScheme.primary
            val badgeFg = snap.badgeTextColor?.let { Color(it) }
                ?: Color.White
            val shape = if (isSimple) RoundedCornerShape((buttonSize.value * 0.34f).dp) else RoundedCornerShape(12.dp)
            val fill = when {
                isSimple -> if (isDark) {
                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f)
                } else {
                    Color.White.copy(alpha = 0.92f)
                }
                isDark -> ShiiraTokens.DarkContainerHighest
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val borderColor = if (isSimple) {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.72f else 0.88f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.35f)
            }
            val openOptionsOrPopup: () -> Unit = {
                val openedOptions = ExtensionActionController.openExtensionOptions(ext)
                if (!openedOptions) {
                    ExtensionActionController.openExtensionPopupOrOptions(
                        context = context,
                        extension = ext,
                        activeTabId = activeTabId
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(buttonSize)
                    .clip(shape)
                    .background(fill, shape)
                    .border(0.9.dp, borderColor, shape)
                    .desktopHoverAndFocus(shape = shape)
                    .desktopRightClick(key = "ext_rc_${ext.id}", onRightClick = openOptionsOrPopup)
                    .combinedClickable(
                        enabled = snap.enabled,
                        onClick = {
                            ShiiraFeedback.click()
                            val opened = ExtensionActionController.openExtensionPopupOrOptions(
                                context = context,
                                extension = ext,
                                activeTabId = activeTabId
                            )
                            if (!opened) {
                                onShowSnackbar("This extension does not provide a popup panel or options page")
                            }
                        },
                        onLongClick = {
                            ShiiraFeedback.selection()
                            openOptionsOrPopup()
                        }
                    )
                    .testTag("desktop_inline_ext_${ext.id}"),
                contentAlignment = Alignment.Center
            ) {
                if (iconBmp != null && !iconBmp.isRecycled) {
                    Image(
                        bitmap = remember(iconBmp) { iconBmp.asImageBitmap() },
                        contentDescription = snap.title ?: ext.metaData.name ?: ext.id,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = snap.title ?: ext.metaData.name ?: ext.id,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(17.dp)
                    )
                }
                if (badgeText.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 1.dp, bottom = 1.dp)
                            .widthIn(min = 14.dp, max = 26.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(badgeBg)
                            .padding(horizontal = 2.5.dp, vertical = 0.5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = badgeText,
                            color = badgeFg,
                            fontSize = 8.sp,
                            lineHeight = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        }

        // Primary Extensions Manager button (replaces duplicate "+" New Tab button in desktop mode)
        HomeFlowerToolbarButton(
            pastel = ShiiraPastelPalette.Purple,
            onClick = onOpenExtensionsManager,
            testTag = "desktop_toolbar_extensions_button",
            size = buttonSize
        ) { tint ->
            Icon(
                imageVector = Icons.Outlined.Extension,
                contentDescription = stringResource(R.string.report_cat_extensions),
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
