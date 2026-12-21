package com.skonester.shiira.browser.ui.components

import androidx.core.net.toUri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.ChromeReaderMode
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.heightIn
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ToolbarShortcut
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme

/**
 * Full-fidelity header bar preview that slides in seamlessly alongside the active header
 * during a Chrome-style horizontal full-header tab swipe, mirroring [ChromeToolbar] layout,
 * surface colors, theme border brush, badges, and buttons across Home and Webpage tabs.
 */
@Composable
internal fun AdjacentHeaderPeekStrip(
    tab: BrowserTab,
    height: Dp,
    horizontalPadding: Dp,
    settings: BrowserSettings,
    tabCount: Int,
    isBottomPlacement: Boolean,
    isTabletTabStripVisible: Boolean,
    inlineExtensionCount: Int = 0,
    availableWidthDp: Int = 0,
    hasUnreadBrowserAlerts: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current

    val peekBarHeight = when {
        tab.isNewTab && isBottomPlacement -> 56.dp
        tab.isNewTab -> 60.dp
        isBottomPlacement -> 48.dp
        else -> 56.dp
    }
    val effectiveHeight = maxOf(height, peekBarHeight)
    val peekPadding = if (tab.isNewTab) 16.dp else horizontalPadding.coerceAtLeast(10.dp)
    val resolvedPadding = if (tab.isNewTab) 16.dp else 10.dp

    val peekToolbarBg = when {
        tab.isIncognito -> if (tab.isNewTab) com.skonester.shiira.browser.ui.theme.IncognitoBackground else com.skonester.shiira.browser.ui.theme.IncognitoSurface
        tab.isNewTab -> expressiveCanvasColor()
        isSimple -> if (isDark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surface
        isBottomPlacement -> if (isDark) ShiiraTokens.DarkSurfaceContainerLow else ShiiraTokens.LightSurfaceContainerLow
        else -> expressiveCanvasColor()
    }
    val showExpressiveWebBackdrop = !tab.isNewTab && !isSimple

    val urlPillBg = when {
        isSimple && isDark -> MaterialTheme.colorScheme.surfaceContainerHigh
        isSimple -> MaterialTheme.colorScheme.surfaceContainerLow
        isDark -> ShiiraTokens.DarkContainerHigh
        else -> ShiiraTokens.LightContainer
    }
    val simpleOutlineVariant = MaterialTheme.colorScheme.outlineVariant
    val simplePrimaryTint = MaterialTheme.colorScheme.primary
    val urlPillBorderBrush = remember(isDark, isSimple, tab.isIncognito, simpleOutlineVariant, simplePrimaryTint) {
        if (isSimple) {
            Brush.horizontalGradient(
                listOf(
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f),
                    simplePrimaryTint.copy(alpha = if (isDark) 0.28f else 0.22f),
                    simpleOutlineVariant.copy(alpha = if (isDark) 0.9f else 0.95f)
                )
            )
        } else {
            val alpha = if (isDark) 0.28f else 0.18f
            if (tab.isIncognito) {
                Brush.horizontalGradient(
                    listOf(
                        ShiiraPastelPalette.Purple.container.copy(alpha = alpha),
                        ShiiraPastelPalette.Blue.container.copy(alpha = alpha)
                    )
                )
            } else {
                val startColor = if (isDark) ShiiraPastelPalette.Purple.container else ShiiraPastelPalette.Purple.onContainer
                val endColor = if (isDark) ShiiraPastelPalette.Cyan.container else ShiiraPastelPalette.Cyan.onContainer
                Brush.horizontalGradient(
                    listOf(startColor.copy(alpha = alpha), endColor.copy(alpha = alpha))
                )
            }
        }
    }

    val desktopPlan = remember(availableWidthDp, tab.isNewTab, tab.isIncognito, inlineExtensionCount) {
        resolveDesktopToolbarPlan(
            widthDp = availableWidthDp,
            isWebPage = !tab.isNewTab,
            isIncognito = tab.isIncognito,
            inlineExtensionCount = inlineExtensionCount
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = effectiveHeight)
            .background(peekToolbarBg)
            .then(
                if (showExpressiveWebBackdrop) {
                    Modifier.drawBehind {
                        drawWebToolbarExpressiveBackdrop(
                            isDark = isDark,
                            isIncognito = tab.isIncognito
                        )
                    }
                } else {
                    Modifier
                }
            )
    ) {
        if (tab.isNewTab) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = effectiveHeight)
                    .padding(horizontal = peekPadding, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (settings.homepageEnabled) {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Purple,
                        onClick = null,
                        testTag = "peek_toolbar_home",
                        size = 44.dp
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Home,
                            contentDescription = stringResource(R.string.cd_home),
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else if (tab.isIncognito) {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Purple,
                        onClick = null,
                        testTag = "peek_toolbar_incognito",
                        size = 44.dp
                    ) { tint ->
                        IncognitoIcon(size = 20.dp, tint = tint)
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (!tab.isIncognito) {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Peach,
                        onClick = null,
                        testTag = "peek_toolbar_profile",
                        size = 44.dp
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.ManageAccounts,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Box {
                        HomeFlowerToolbarButton(
                            pastel = ShiiraPastelPalette.Mint,
                            onClick = null,
                            testTag = "peek_toolbar_alerts",
                            size = 44.dp
                        ) { tint ->
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (hasUnreadBrowserAlerts) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 4.dp, end = 4.dp)
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFEF4444))
                                    .border(1.5.dp, peekToolbarBg, CircleShape)
                            )
                        }
                    }
                }

                if (isTabletTabStripVisible) {
                    DesktopInlineExtensionsRow(
                        activeTabId = tab.id,
                        maxInlineActions = desktopPlan.maxInlineExtensions,
                        buttonSize = 40.dp,
                        onOpenExtensionsManager = {}
                    )
                } else {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Cyan,
                        onClick = null,
                        testTag = "peek_toolbar_tabs",
                        size = 44.dp
                    ) { tint ->
                        ChromeTabCountBadge(count = tabCount, color = tint, size = 20.dp)
                    }
                }

                HomeFlowerToolbarButton(
                    pastel = ShiiraPastelPalette.Peach,
                    onClick = null,
                    testTag = "peek_toolbar_overflow",
                    size = 44.dp
                ) { tint ->
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        } else {
            val navBtnSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 34.dp else 38.dp
            val navIconSize = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 16.dp else 18.dp
            val rowSpacing = if (isTabletTabStripVisible && desktopPlan.compactNavButtons) 4.dp else 6.dp
            val displayUrl = remember(tab.url, tab.title) {
                if (com.skonester.shiira.browser.browser.UrlUtils.isExtensionUrl(tab.url)) {
                    com.skonester.shiira.browser.browser.gecko.ExtensionActionController.resolveDisplayNameForUrl(tab.url)
                        ?: tab.title.takeIf { it.isNotBlank() && it != "Extension" }
                        ?: "Extension"
                } else {
                    tab.url
                        .removePrefix("https://")
                        .removePrefix("http://")
                        .removePrefix("www.")
                        .trimEnd('/')
                        .ifBlank { tab.title.ifBlank { "Tab" } }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = effectiveHeight)
                    .padding(horizontal = resolvedPadding, vertical = if (isTabletTabStripVisible) 5.dp else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(rowSpacing)
            ) {
                if (settings.homepageEnabled) {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Purple,
                        onClick = null,
                        testTag = "peek_web_home",
                        size = navBtnSize
                    ) { tint ->
                        Icon(
                            imageVector = Icons.Outlined.Home,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(navIconSize)
                        )
                    }
                }

                if (isTabletTabStripVisible && desktopPlan.showLeftNavControls) {
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Blue,
                        onClick = null,
                        enabled = tab.canGoBack,
                        testTag = "peek_desktop_back",
                        size = navBtnSize
                    ) { tint ->
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(navIconSize)
                        )
                    }
                    HomeFlowerToolbarButton(
                        pastel = if (tab.isLoading) ShiiraPastelPalette.Rose else ShiiraPastelPalette.Mint,
                        onClick = null,
                        testTag = "peek_desktop_reload",
                        size = navBtnSize
                    ) { tint ->
                        Icon(
                            imageVector = if (tab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(navIconSize)
                        )
                    }
                    HomeFlowerToolbarButton(
                        pastel = ShiiraPastelPalette.Cyan,
                        onClick = null,
                        enabled = tab.canGoForward,
                        testTag = "peek_desktop_forward",
                        size = navBtnSize
                    ) { tint ->
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(navIconSize)
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(urlPillBg)
                        .border(1.1.dp, urlPillBorderBrush, RoundedCornerShape(22.dp))
                        .padding(start = 7.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScallopSecurityBadge(
                        isIncognito = tab.isIncognito,
                        isSecure = tab.isSecure,
                        isDark = isDark,
                        onClick = {}
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Text(
                        text = displayUrl,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 14.5.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isTabletTabStripVisible) {
                    desktopPlan.visibleActions.forEach { action ->
                        when (action) {
                            DesktopAddressBarAction.BOOKMARK -> HomeFlowerToolbarButton(
                                pastel = ShiiraPastelPalette.Peach,
                                onClick = null,
                                testTag = "peek_desktop_bookmark",
                                size = navBtnSize
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.StarBorder,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(navIconSize)
                                )
                            }
                            DesktopAddressBarAction.READER_MODE -> HomeFlowerToolbarButton(
                                pastel = ShiiraPastelPalette.Peach,
                                onClick = null,
                                testTag = "peek_desktop_reader",
                                size = navBtnSize
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.ChromeReaderMode,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(navIconSize)
                                )
                            }
                            DesktopAddressBarAction.SHARE -> HomeFlowerToolbarButton(
                                pastel = ShiiraPastelPalette.Blue,
                                onClick = null,
                                testTag = "peek_desktop_share",
                                size = navBtnSize
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(navIconSize)
                                )
                            }
                            DesktopAddressBarAction.DESKTOP_SITE -> HomeFlowerToolbarButton(
                                pastel = ShiiraPastelPalette.Cyan,
                                onClick = null,
                                activeHighlight = tab.isDesktopSite,
                                testTag = "peek_desktop_site",
                                size = navBtnSize
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.DesktopWindows,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(navIconSize)
                                )
                            }
                            DesktopAddressBarAction.SITE_INFO -> HomeFlowerToolbarButton(
                                pastel = ShiiraPastelPalette.Mint,
                                onClick = null,
                                testTag = "peek_desktop_site_info",
                                size = navBtnSize
                            ) { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(navIconSize)
                                )
                            }
                        }
                    }

                    DesktopInlineExtensionsRow(
                        activeTabId = tab.id,
                        maxInlineActions = desktopPlan.maxInlineExtensions,
                        buttonSize = navBtnSize,
                        onOpenExtensionsManager = {}
                    )
                } else {
                    if (settings.toolbarShortcut != ToolbarShortcut.NONE) {
                        ToolbarShortcutButton(
                            shortcut = settings.toolbarShortcut,
                            isBookmarked = false,
                            isIncognito = tab.isIncognito,
                            onNewTabClick = {},
                            onShareClick = {},
                            onToggleBookmarkClick = {}
                        )
                    }

                    HomeFlowerToolbarButton(
                        pastel = if (tab.isIncognito) ShiiraPastelPalette.Blue else ShiiraPastelPalette.Cyan,
                        onClick = null,
                        testTag = "peek_web_tabs",
                        size = 38.dp
                    ) { tint ->
                        ChromeTabCountBadge(count = tabCount, color = tint)
                    }
                }

                HomeFlowerToolbarButton(
                    pastel = if (tab.isIncognito) ShiiraPastelPalette.Purple else ShiiraPastelPalette.Peach,
                    onClick = null,
                    testTag = "peek_web_overflow",
                    size = 38.dp
                ) { tint ->
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Full-viewport peeking preview of the adjacent tab shown during horizontal header swiping.
 * Displays the captured tab thumbnail when available, or a clean branded page card fallback.
 */
@Composable
internal fun AdjacentTabPeekCard(
    tab: BrowserTab,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var fallbackBitmap by remember(tab.id, tab.url, tab.thumbnail) {
        androidx.compose.runtime.mutableStateOf(
            tab.thumbnail?.takeIf { !it.isRecycled }
                ?: if (!tab.isIncognito && !tab.isNewTab) com.skonester.shiira.browser.browser.ThumbnailStore.peekMemory(tab.id) else null
        )
    }
    androidx.compose.runtime.LaunchedEffect(tab.id, tab.url, tab.thumbnail, tab.isIncognito, tab.isNewTab) {
        if (fallbackBitmap == null && !tab.isIncognito && !tab.isNewTab) {
            val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.skonester.shiira.browser.browser.ThumbnailStore.loadWithFallback(context, tab.id, tab.url)
            }
            if (loaded != null && !loaded.isRecycled) fallbackBitmap = loaded
        }
    }
    val thumbBitmap = remember(fallbackBitmap) { fallbackBitmap?.takeIf { !it.isRecycled }?.asImageBitmap() }
    val faviconBitmap = remember(tab.favicon) { tab.favicon?.asImageBitmap() }
    val host = remember(tab.url) {
        runCatching { tab.url.toUri().host?.removePrefix("www.").orEmpty() }.getOrDefault("")
    }
    val displayTitle = remember(tab.title, host, tab.isNewTab, tab.isIncognito) {
        when {
            tab.isNewTab && tab.isIncognito -> "Incognito Tab"
            tab.isNewTab -> "Home"
            tab.title.isNotBlank() -> tab.title
            host.isNotBlank() -> host
            else -> "Open Tab"
        }
    }
    val bgColor = if (tab.isIncognito) {
        com.skonester.shiira.browser.ui.theme.IncognitoBackground
    } else {
        expressiveCanvasColor()
    }
    val borderColor = if (isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .border(0.75.dp, borderColor)
    ) {
        if (thumbBitmap != null && !tab.isNewTab) {
            Image(
                bitmap = thumbBitmap,
                contentDescription = displayTitle,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
            // Subtle top title pill so the user can clearly identify the incoming tab
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = if (isDark) 0.45f else 0.18f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
                    shadowElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (faviconBitmap != null) {
                            Image(
                                bitmap = faviconBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).clip(CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = displayTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (tab.isIncognito) {
                        Color.White.copy(alpha = 0.12f)
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        when {
                            faviconBitmap != null && !tab.isNewTab -> Image(
                                bitmap = faviconBitmap,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp).clip(CircleShape)
                            )
                            tab.isIncognito -> IncognitoIcon(size = 30.dp, tint = Color.White)
                            tab.isNewTab -> Icon(
                                imageVector = Icons.Outlined.Home,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Outlined.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (tab.isIncognito) Color.White else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (host.isNotBlank() && !tab.isNewTab) {
                    Text(
                        text = host,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (tab.isIncognito) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
