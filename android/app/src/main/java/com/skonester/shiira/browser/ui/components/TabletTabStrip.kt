package com.skonester.shiira.browser.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.IncognitoBackground
import com.skonester.shiira.browser.ui.theme.IncognitoOnSurface
import com.skonester.shiira.browser.ui.theme.IncognitoOnSurfaceVariant
import com.skonester.shiira.browser.ui.theme.IncognitoPrimary
import com.skonester.shiira.browser.ui.theme.IncognitoSurface
import com.skonester.shiira.browser.ui.theme.IncognitoSurfaceContainerHigh
import com.skonester.shiira.browser.ui.theme.LocalAppFontStyle
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.ui.theme.resolveFontFamily
import kotlin.math.roundToInt

/**
 * Desktop & Tablet Chrome-style horizontal top tab strip (`screenWidthDp >= 600` or Desktop mode).
 *
 * Designed so the active tab docks flush at the bottom of the strip (`bottomStart = 0.dp, bottomEnd = 0.dp`)
 * and shares the exact background color of the toolbar below it (zero cut-off seam), while each tab
 * is infused with Shiira's colorful Material 3 Expressive pastel palette, subtle floral & fluid
 * watermarks, real website favicons, and a clean 12-lobe scallop flower "+" button right after the tabs.
 */
@Composable
fun TabletTabStrip(
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit = {},
    onNewTabClick: () -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit,
    onOpenTabGroupsGrid: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimpleTheme = LocalIsSimpleTheme.current
    val isIncognito = activeTab.isIncognito
    val appFont = resolveFontFamily(LocalAppFontStyle.current)
    val themeScheme = MaterialTheme.colorScheme
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val scrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tabSlotWidthPx = with(density) { 196.dp.toPx() }

    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var tabDropdownExpanded by remember { mutableStateOf(false) }
    var contextMenuTabId by remember { mutableStateOf<String?>(null) }

    // Dock the active tab seamlessly into the exact surface rendered directly beneath the strip
    val activeDockSurface = when {
        isIncognito && activeTab.isNewTab -> IncognitoBackground
        isIncognito -> IncognitoSurface
        activeTab.isNewTab -> expressiveCanvasColor()
        isSimpleTheme -> if (isDark) themeScheme.surfaceContainerLow else themeScheme.surface
        else -> expressiveCanvasColor()
    }
    val stripBackdrop = when {
        isIncognito -> IncognitoSurfaceContainerHigh
        isSimpleTheme -> lerp(
            if (isDark) themeScheme.surfaceContainerLowest else themeScheme.surfaceContainerHigh,
            themeScheme.primary,
            if (isDark) 0.08f else 0.06f
        )
        else -> lerp(
            themeScheme.surfaceContainerHigh,
            themeScheme.primary,
            if (isDark) 0.14f else 0.09f
        )
    }

    Surface(
        color = stripBackdrop,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("tablet_tab_strip")
    ) {
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxWidth()
                .height(46.dp)
                .then(
                    if (!isSimpleTheme && !isIncognito) {
                        Modifier.drawBehind {
                            // Subtle ambient fluid wave tinted with the active theme primary
                            drawPath(
                                path = buildWaveRibbonPath(
                                    width = size.width,
                                    height = size.height,
                                    startXRatio = 0.55f,
                                    crestRatio = 0.26f
                                ),
                                color = themeScheme.primaryContainer.copy(alpha = if (isDark) 0.22f else 0.45f)
                            )
                        }
                    } else {
                        Modifier
                    }
                )
                .padding(start = 8.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            // Scrollable row of tabs + "+" button right after the last tab (authentic Desktop Chrome layout)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(scrollState)
                    .pointerInput(scrollState) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Scroll) {
                                    val change = event.changes.firstOrNull() ?: continue
                                    val delta = if (abs(change.scrollDelta.x) > abs(change.scrollDelta.y)) {
                                        change.scrollDelta.x
                                    } else {
                                        change.scrollDelta.y
                                    }
                                    if (abs(delta) > 0.001f) {
                                        change.consume()
                                        scrollScope.launch {
                                            scrollState.animateScrollBy(delta * 120f)
                                        }
                                    }
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                visibleTabs.forEachIndexed { index, tab ->
                    val isSelected = tab.id == activeTab.id
                    val isDragging = draggingTabId == tab.id
                    val defaultTitle = if (tab.isIncognito) {
                        stringResource(R.string.new_incognito_tab)
                    } else {
                        stringResource(R.string.new_tab)
                    }

                    val tabPastel = remember(tab.id, tab.url, index) {
                        if (tab.isNewTab) shiiraPastelPair(index) else shiiraPastelPairForKey(tab.url.ifBlank { tab.id })
                    }
                    val groupColor = tab.groupColor?.let { Color(it) }
                    val accentTone = groupColor ?: if (isDark) tabPastel.container else tabPastel.onContainer

                    // Active tab docks flush at the bottom (0.dp bottom corners) and matches toolbarSurface
                    val tabShape = if (isSelected) {
                        RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 0.dp, bottomEnd = 0.dp)
                    } else {
                        RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp, bottomStart = 8.dp, bottomEnd = 8.dp)
                    }

                    val tabBg = when {
                        isSelected -> activeDockSurface
                        isIncognito -> IncognitoSurface.copy(alpha = 0.72f)
                        isSimpleTheme -> if (isDark) {
                            lerp(themeScheme.surfaceContainer, themeScheme.primary, 0.04f)
                        } else {
                            lerp(themeScheme.surfaceContainerLow, themeScheme.primary, 0.03f)
                        }
                        isDark -> lerp(themeScheme.surfaceContainer, tabPastel.container, 0.12f)
                        else -> lerp(themeScheme.surfaceContainerLowest, themeScheme.primaryContainer, 0.34f)
                    }

                    val tabTextColor = when {
                        isIncognito && isSelected -> IncognitoOnSurface
                        isIncognito -> IncognitoOnSurfaceVariant
                        isSelected -> themeScheme.onSurface
                        isSimpleTheme -> themeScheme.onSurfaceVariant
                        isDark -> themeScheme.onSurfaceVariant
                        else -> themeScheme.onSurface.copy(alpha = 0.80f)
                    }
                    val tabBorderColor = when {
                        isIncognito && isSelected -> IncognitoPrimary.copy(alpha = 0.28f)
                        isIncognito -> Color.White.copy(alpha = 0.09f)
                        isSimpleTheme && isSelected -> themeScheme.primary.copy(alpha = if (isDark) 0.32f else 0.22f)
                        isSimpleTheme -> themeScheme.outlineVariant.copy(alpha = if (isDark) 0.85f else 0.78f)
                        isSelected -> themeScheme.primary.copy(alpha = if (isDark) 0.30f else 0.18f)
                        else -> accentTone.copy(alpha = if (isDark) 0.18f else 0.12f)
                    }

                    Box(
                        modifier = Modifier
                            .zIndex(if (isDragging) 10f else if (isSelected) 3f else 1f)
                            .offset {
                                IntOffset(if (isDragging) dragOffsetX.roundToInt() else 0, 0)
                            }
                            .padding(bottom = if (isSelected) 0.dp else 3.dp)
                            .widthIn(min = 148.dp, max = 216.dp)
                            .height(if (isSelected) 40.dp else 34.dp)
                            .clip(tabShape)
                            .background(tabBg)
                            .border(
                                width = if (isSelected) 0.8.dp else 1.dp,
                                color = tabBorderColor,
                                shape = tabShape
                            )
                            .drawBehind {
                                if (isIncognito) {
                                    if (isSelected || groupColor != null) {
                                        drawRect(
                                            color = (groupColor ?: IncognitoPrimary).copy(alpha = if (isSelected) 0.85f else 0.50f),
                                            topLeft = Offset.Zero,
                                            size = Size(size.width, if (isSelected) 2.5.dp.toPx() else 2.dp.toPx())
                                        )
                                    }
                                } else if (isSimpleTheme) {
                                    val barColor = groupColor ?: if (isSelected) themeScheme.primary else null
                                    if (barColor != null) {
                                        drawRect(
                                            color = barColor.copy(alpha = if (isSelected) 0.92f else 0.55f),
                                            topLeft = Offset.Zero,
                                            size = Size(size.width, if (isSelected) 2.5.dp.toPx() else 2.dp.toPx())
                                        )
                                    }
                                } else {
                                    // Theme-aware expressive top accent strip + subtle corner flower
                                    val topBarColor = groupColor ?: if (isSelected) themeScheme.primary else themeScheme.primaryContainer
                                    drawRect(
                                        color = topBarColor.copy(alpha = if (isSelected) (if (isDark) 0.82f else 0.95f) else 0.45f),
                                        topLeft = Offset.Zero,
                                        size = Size(size.width, if (isSelected) 3.dp.toPx() else 2.dp.toPx())
                                    )
                                    drawPath(
                                        path = buildPolarFlowerPath(
                                            cx = size.width - 18.dp.toPx(),
                                            cy = size.height * 0.52f,
                                            baseRadius = 14.dp.toPx(),
                                            amplitude = 2.4.dp.toPx(),
                                            petals = 12,
                                            phaseRad = 0.2f
                                        ),
                                        color = themeScheme.primaryContainer.copy(
                                            alpha = if (isSelected) (if (isDark) 0.24f else 0.52f) else (if (isDark) 0.14f else 0.30f)
                                        )
                                    )
                                }
                            }
                            .desktopHoverAndFocus(shape = tabShape)
                            .desktopRightClick(key = "tab_rc_${tab.id}") {
                                contextMenuTabId = tab.id
                            }
                            .clickable {
                                ShiiraFeedback.selection()
                                onSelectTab(tab.id)
                            }
                            .pointerInput(tab.id, visibleTabs.size) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingTabId = tab.id
                                        dragOffsetX = 0f
                                    },
                                    onDragCancel = {
                                        draggingTabId = null
                                        dragOffsetX = 0f
                                    },
                                    onDragEnd = {
                                        draggingTabId = null
                                        dragOffsetX = 0f
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        dragOffsetX += dragAmount.x
                                        val currentIdx = visibleTabs.indexOfFirst { it.id == tab.id }
                                        if (currentIdx >= 0 && tabSlotWidthPx > 0f) {
                                            if (dragOffsetX > tabSlotWidthPx * 0.65f && currentIdx < visibleTabs.lastIndex) {
                                                val targetId = visibleTabs[currentIdx + 1].id
                                                onReorderTab(tab.id, targetId)
                                                dragOffsetX -= tabSlotWidthPx
                                            } else if (dragOffsetX < -tabSlotWidthPx * 0.65f && currentIdx > 0) {
                                                val targetId = visibleTabs[currentIdx - 1].id
                                                onReorderTab(tab.id, targetId)
                                                dragOffsetX += tabSlotWidthPx
                                            }
                                        }
                                    }
                                )
                            }
                            .padding(start = 10.dp, end = 6.dp)
                            .testTag("tablet_strip_tab_${tab.id}"),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (groupColor != null) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(groupColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            if (tab.isIncognito && tab.isNewTab) {
                                IncognitoIcon(
                                    size = 16.dp,
                                    tint = tabTextColor
                                )
                            } else {
                                SiteAvatar(
                                    title = tab.title,
                                    url = tab.url,
                                    favicon = tab.favicon,
                                    size = 19.dp
                                )
                            }
                            Spacer(modifier = Modifier.width(7.dp))
                            Text(
                                text = tab.title.ifBlank { defaultTitle },
                                fontFamily = appFont,
                                fontSize = 12.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tabTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        ShiiraFeedback.click()
                                        onCloseTab(tab.id)
                                    }
                                    .testTag("tablet_strip_close_${tab.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.cd_close_tab),
                                    tint = tabTextColor.copy(alpha = 0.78f),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = contextMenuTabId == tab.id,
                            onDismissRequest = { contextMenuTabId = null },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = themeScheme.surfaceContainerHigh,
                            modifier = Modifier.width(200.dp)
                        ) {
                            TabStripSimpleMenuItem(
                                icon = Icons.Default.Add,
                                label = stringResource(R.string.new_tab),
                                onClick = {
                                    contextMenuTabId = null
                                    onNewTabClick()
                                }
                            )
                            TabStripSimpleMenuItem(
                                icon = Icons.Default.Close,
                                label = stringResource(R.string.close_tab),
                                onClick = {
                                    contextMenuTabId = null
                                    onCloseTab(tab.id)
                                }
                            )
                            if (visibleTabs.size > 1) {
                                TabStripSimpleMenuItem(
                                    icon = Icons.Outlined.CloseFullscreen,
                                    label = "Close other tabs",
                                    onClick = {
                                        contextMenuTabId = null
                                        onCloseOtherTabs(tab.id)
                                    }
                                )
                            }
                        }
                    }
                }

                // "+" button right after the last tab
                val addFill = when {
                    isIncognito -> IncognitoSurface
                    isSimpleTheme -> themeScheme.surfaceContainerHigh
                    else -> themeScheme.primaryContainer
                }
                val addStroke = when {
                    isIncognito -> Color.White.copy(alpha = 0.14f)
                    isSimpleTheme -> themeScheme.outlineVariant
                    else -> themeScheme.primary.copy(alpha = if (isDark) 0.34f else 0.18f)
                }
                val addTint = when {
                    isIncognito -> IncognitoOnSurface
                    isSimpleTheme -> themeScheme.primary
                    else -> themeScheme.onPrimaryContainer
                }

                Box(
                    modifier = Modifier
                        .padding(start = 2.dp, bottom = 3.dp)
                        .size(34.dp)
                        .then(
                            if (isSimpleTheme || isIncognito) {
                                Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(addFill, RoundedCornerShape(10.dp))
                                    .border(1.dp, addStroke, RoundedCornerShape(10.dp))
                            } else {
                                Modifier
                            }
                        )
                        .clickable {
                            ShiiraFeedback.click()
                            onNewTabClick()
                        }
                        .testTag("tablet_strip_new_tab_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isSimpleTheme && !isIncognito) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val flower = buildScallop12Path(size)
                            drawPath(path = flower, color = addFill)
                            drawPath(path = flower, color = addStroke, style = Stroke(width = 1.1.dp.toPx()))
                        }
                    }
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = stringResource(R.string.new_tab),
                        tint = addTint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            // Right-pinned Tab Switcher Grid + Count Pill Button
            val gridFill = when {
                isIncognito -> IncognitoSurface
                isSimpleTheme -> themeScheme.surfaceContainerHigh
                else -> themeScheme.secondaryContainer
            }
            val gridStroke = when {
                isIncognito -> Color.White.copy(alpha = 0.14f)
                isSimpleTheme -> themeScheme.outlineVariant
                else -> themeScheme.primary.copy(alpha = if (isDark) 0.28f else 0.16f)
            }
            val gridTint = when {
                isIncognito -> IncognitoOnSurface
                isSimpleTheme -> themeScheme.primary
                else -> themeScheme.onSecondaryContainer
            }

            Row(
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .height(32.dp)
                    .clip(ShiiraTokens.FullShape)
                    .background(gridFill)
                    .border(1.dp, gridStroke, ShiiraTokens.FullShape)
                    .clickable {
                        ShiiraFeedback.click()
                        onOpenTabGroupsGrid()
                    }
                    .padding(horizontal = 10.dp)
                    .testTag("tablet_strip_grid_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.GridView,
                    contentDescription = stringResource(R.string.cd_tabs),
                    tint = gridTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = visibleTabs.size.toString(),
                    fontFamily = appFont,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = gridTint
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Far-right Chrome-style grouped Tab Strip Dropdown
            Box {
                Box(
                    modifier = Modifier
                        .padding(bottom = 4.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(gridFill)
                        .border(1.dp, gridStroke, CircleShape)
                        .desktopHoverAndFocus(shape = CircleShape)
                        .clickable {
                            ShiiraFeedback.click()
                            tabDropdownExpanded = !tabDropdownExpanded
                        }
                        .testTag("tablet_strip_dropdown_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "All open tabs",
                        tint = gridTint,
                        modifier = Modifier.size(18.dp)
                    )
                }

                TabStripAllTabsDropdown(
                    expanded = tabDropdownExpanded,
                    tabs = tabs,
                    activeTab = activeTab,
                    onDismiss = { tabDropdownExpanded = false },
                    onSelectTab = { tabId ->
                        tabDropdownExpanded = false
                        onSelectTab(tabId)
                    },
                    onCloseTab = onCloseTab,
                    onCloseOtherTabs = { keepId ->
                        tabDropdownExpanded = false
                        onCloseOtherTabs(keepId)
                    },
                    onReorderTab = onReorderTab,
                    onNewTabClick = {
                        tabDropdownExpanded = false
                        onNewTabClick()
                    }
                )
            }
        }
    }
}

@Composable
private fun TabStripSimpleMenuItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .desktopHoverAndFocus(shape = RoundedCornerShape(10.dp))
            .clickable {
                ShiiraFeedback.click()
                onClick()
            }
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(17.dp)
        )
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TabStripAllTabsDropdown(
    expanded: Boolean,
    tabs: List<BrowserTab>,
    activeTab: BrowserTab,
    onDismiss: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseOtherTabs: (String) -> Unit,
    onReorderTab: (fromTabId: String, toTabId: String) -> Unit,
    onNewTabClick: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val appFont = resolveFontFamily(LocalAppFontStyle.current)
    val themeScheme = MaterialTheme.colorScheme
    val visibleTabs = remember(tabs, activeTab.isIncognito) {
        tabs.filter { it.isIncognito == activeTab.isIncognito }
    }
    val entries = remember(visibleTabs, activeTab.id, activeTab.isIncognito) {
        val items = visibleTabs.mapIndexed { idx, tab ->
            TabStripDropdownItem(
                id = tab.id,
                title = tab.title,
                url = tab.url,
                groupName = tab.groupName,
                groupColor = tab.groupColor,
                isActive = tab.id == activeTab.id,
                isIncognito = tab.isIncognito,
                isNewTab = tab.isNewTab,
                originalIndex = idx
            )
        }
        buildTabStripDropdownEntries(items, activeTab.isIncognito)
    }
    val tabById = remember(visibleTabs) { visibleTabs.associateBy { it.id } }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        containerColor = if (isDark) themeScheme.surfaceContainerHigh else themeScheme.surface,
        tonalElevation = 8.dp,
        shadowElevation = 16.dp,
        modifier = Modifier
            .width(320.dp)
            .heightIn(max = 440.dp)
            .border(
                1.dp,
                themeScheme.outlineVariant.copy(alpha = if (isDark) 0.7f else 0.85f),
                RoundedCornerShape(20.dp)
            )
            .testTag("tablet_strip_all_tabs_dropdown")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Header row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "${if (activeTab.isIncognito) "Incognito" else "Open"} tabs (${visibleTabs.size})",
                    fontFamily = appFont,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = themeScheme.onSurface
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (visibleTabs.size > 1) {
                        Text(
                            text = "Close others",
                            fontFamily = appFont,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = themeScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .desktopHoverAndFocus(shape = RoundedCornerShape(8.dp))
                                .clickable {
                                    ShiiraFeedback.click()
                                    onCloseOtherTabs(activeTab.id)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("tablet_strip_dropdown_close_others")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(themeScheme.primaryContainer)
                            .desktopHoverAndFocus(shape = CircleShape)
                            .clickable {
                                ShiiraFeedback.click()
                                onNewTabClick()
                            }
                            .testTag("tablet_strip_dropdown_new_tab"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = stringResource(R.string.new_tab),
                            tint = themeScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.7.dp, color = themeScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 4.dp)
            ) {
                entries.forEach { entry ->
                    when (entry) {
                        is TabStripDropdownEntry.GroupHeader -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(entry.groupColor?.let { Color(it) } ?: themeScheme.outline)
                                )
                                Text(
                                    text = "${entry.groupName} (${entry.count})",
                                    fontFamily = appFont,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = themeScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        is TabStripDropdownEntry.TabRow -> {
                            val tab = tabById[entry.item.id] ?: return@forEach
                            val idx = visibleTabs.indexOfFirst { it.id == tab.id }
                            val isSelected = tab.id == activeTab.id
                            val defaultTitle = if (tab.isIncognito) {
                                stringResource(R.string.new_incognito_tab)
                            } else {
                                stringResource(R.string.new_tab)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 1.5.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) themeScheme.primaryContainer.copy(alpha = if (isDark) 0.55f else 0.72f)
                                        else Color.Transparent
                                    )
                                    .desktopHoverAndFocus(shape = RoundedCornerShape(12.dp))
                                    .clickable {
                                        ShiiraFeedback.selection()
                                        onSelectTab(tab.id)
                                    }
                                    .padding(start = 10.dp, end = 6.dp, top = 7.dp, bottom = 7.dp)
                                    .testTag("tablet_strip_dropdown_tab_${tab.id}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (tab.isIncognito && tab.isNewTab) {
                                    IncognitoIcon(size = 18.dp, tint = themeScheme.onSurface)
                                } else {
                                    SiteAvatar(
                                        title = tab.title,
                                        url = tab.url,
                                        favicon = tab.favicon,
                                        size = 20.dp
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = tab.title.ifBlank { defaultTitle },
                                    fontFamily = appFont,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (isSelected) themeScheme.onPrimaryContainer else themeScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Outlined.Check,
                                        contentDescription = null,
                                        tint = themeScheme.primary,
                                        modifier = Modifier
                                            .padding(horizontal = 3.dp)
                                            .size(15.dp)
                                    )
                                }
                                if (idx > 0) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .desktopHoverAndFocus(shape = CircleShape)
                                            .clickable {
                                                onReorderTab(tab.id, visibleTabs[idx - 1].id)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowUpward,
                                            contentDescription = "Move tab up",
                                            tint = themeScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                if (idx in 0 until visibleTabs.lastIndex) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .desktopHoverAndFocus(shape = CircleShape)
                                            .clickable {
                                                onReorderTab(tab.id, visibleTabs[idx + 1].id)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ArrowDownward,
                                            contentDescription = "Move tab down",
                                            tint = themeScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .desktopHoverAndFocus(shape = CircleShape)
                                        .clickable {
                                            ShiiraFeedback.click()
                                            onCloseTab(tab.id)
                                        }
                                        .testTag("tablet_strip_dropdown_close_${tab.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.cd_close_tab),
                                        tint = themeScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
