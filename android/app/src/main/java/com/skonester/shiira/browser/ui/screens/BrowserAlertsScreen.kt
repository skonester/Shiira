package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.FormattedChangelogCatalog
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.components.expressiveCardColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.updater.ReleaseAnnouncement
import com.skonester.shiira.browser.updater.UpdateState

/**
 * Dedicated in-app **Browser Updates & Alerts** center.
 *
 * Distinct from website / push notification permissions (Settings -> Notifications):
 * surfaces app update status, rich categorized release catalogs, and live browser engine
 * & shield status styled with onboarding-style full-pill (`CircleShape`) actions.
 */
@Composable
fun BrowserAlertsScreen(
    updateState: UpdateState,
    announcements: List<ReleaseAnnouncement>,
    isLoadingAnnouncements: Boolean,
    isLoadingMoreAnnouncements: Boolean = false,
    hasMoreAnnouncements: Boolean = false,
    announcementsError: String?,
    settings: BrowserSettings,
    etpBlockedCount: Long,
    recentWebNotifications: List<com.skonester.shiira.browser.browser.WebNotificationManager.RecentWebNotification> = emptyList(),
    focusReleaseTag: String? = null,
    onClearRecentWebNotifications: () -> Unit = {},
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit = {},
    onMarkAllRead: () -> Unit,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenWebsiteNotificationsSettings: () -> Unit
) {
    BackHandler { onBack() }

    LaunchedEffect(Unit) {
        onRefresh()
        onMarkAllRead()
    }

    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvasBg = expressiveCanvasColor()
    val listState = rememberLazyListState()

    val cleanFocusTag = remember(focusReleaseTag) {
        focusReleaseTag?.removePrefix("v")?.trim()?.takeIf { it.isNotBlank() }
    }
    val focusedReleaseIndex = remember(cleanFocusTag, announcements) {
        if (cleanFocusTag == null) {
            -1
        } else {
            announcements.indexOfFirst { it.cleanTag.equals(cleanFocusTag, ignoreCase = true) }
        }
    }

    // Number of header items before announcements LazyColumn items start
    val recentWebSectionItemCount = if (recentWebNotifications.isNotEmpty()) {
        1 + recentWebNotifications.take(6).size
    } else {
        0
    }
    val releasesStartListIndex = 4 + recentWebSectionItemCount + 1

    LaunchedEffect(cleanFocusTag, focusedReleaseIndex) {
        if (cleanFocusTag != null && focusedReleaseIndex >= 0) {
            listState.animateScrollToItem(releasesStartListIndex + focusedReleaseIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(canvasBg)
            .drawBehind {
                if (!isSimple) {
                    drawAmbientSettingsCanvas(
                        isDark = isDark,
                        primaryPastel = ShiiraPastelPalette.Blue,
                        includeTopGradientWash = true
                    )
                }
            }
            .navigationBarsPadding()
            .testTag("browser_alerts_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ExpressiveTopHeader(
            title = stringResource(R.string.browser_alerts_title),
            onBack = onBack,
            backTestTag = "browser_alerts_back_button",
            actions = {
                ExpressiveHeaderScallopAction(
                    icon = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.browser_alerts_check_now),
                    onClick = {
                        onCheckForUpdates()
                        onRefresh()
                    },
                    pastel = ShiiraPastelPalette.Blue,
                    modifier = Modifier.testTag("browser_alerts_refresh_button")
                )
            }
        )

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "alerts_scope_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Campaign,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Text(
                            text = stringResource(R.string.browser_alerts_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            item(key = "alerts_update_status_card") {
                BrowserUpdateNotificationCard(
                    updateState = updateState,
                    onCheckForUpdates = onCheckForUpdates,
                    onDownloadUpdate = onDownloadUpdate,
                    onCancelDownload = onCancelDownload,
                    onInstallUpdate = onInstallUpdate,
                    onOpenUpdateSheet = onOpenUpdateSheet
                )
            }

            item(key = "alerts_status_heading") {
                Text(
                    text = stringResource(R.string.browser_alerts_status_section),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            item(key = "alerts_browser_status_card") {
                val engineLabel = "Mozilla GeckoView Engine"
                val shieldSummary = buildString {
                    append("ETP ${settings.geckoEtpLevel.label}")
                    if (etpBlockedCount > 0L) append(" ($etpBlockedCount blocked)")
                    append(" • ")
                    append(if (settings.httpsFirstEnabled) "HTTPS-First on" else "HTTPS-First off")
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = expressiveCardColor(),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Shiira v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = engineLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = shieldSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (recentWebNotifications.isNotEmpty()) {
                item(key = "alerts_recent_web_heading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.notifications_recent_section),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Surface(
                            onClick = {
                                ShiiraFeedback.click()
                                onClearRecentWebNotifications()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.clear_all),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                itemsIndexed(
                    items = recentWebNotifications.take(6),
                    key = { idx, item -> "web_notif_${item.id}_$idx" }
                ) { index, notif ->
                    ExpressiveGroupedCard(
                        index = index,
                        totalCount = recentWebNotifications.take(6).size,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = notif.sourceUrl.isNotBlank()) {
                                    ShiiraFeedback.click()
                                    onOpenUrl(notif.sourceUrl)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = notif.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = notif.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (notif.text.isNotBlank()) {
                                Text(
                                    text = notif.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item(key = "alerts_releases_heading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.browser_alerts_releases_section),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isLoadingAnnouncements) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (announcements.isNotEmpty()) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = "Showing ${announcements.size}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (announcements.isEmpty() && !isLoadingAnnouncements) {
                item(key = "alerts_releases_empty") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = announcementsError ?: "No recent release announcements loaded yet.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                AlertsPillButton(
                                    label = "Retry",
                                    isPrimary = true,
                                    onClick = onRefresh,
                                    modifier = Modifier.weight(1f)
                                )
                                AlertsPillButton(
                                    label = "Open Releases",
                                    isPrimary = false,
                                    onClick = { onOpenUrl("https://github.com/skonester/Shiira/releases") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            } else {
                val activeReleaseTag = when (updateState) {
                    is UpdateState.Available -> updateState.release.versionName.removePrefix("v").trim()
                    is UpdateState.ReadyToInstall -> updateState.version.removePrefix("v").trim()
                    is UpdateState.Downloading -> updateState.release?.versionName?.removePrefix("v")?.trim()
                    else -> null
                }

                itemsIndexed(
                    items = announcements,
                    key = { _, item -> "release_${item.tag}" }
                ) { index, item ->
                    val isInstalled = item.cleanTag.equals(
                        BuildConfig.VERSION_NAME.removePrefix("v"),
                        ignoreCase = true
                    )
                    val isPendingUpdate = activeReleaseTag != null &&
                        item.cleanTag.equals(activeReleaseTag, ignoreCase = true)
                    val isFocused = cleanFocusTag != null &&
                        item.cleanTag.equals(cleanFocusTag, ignoreCase = true)

                    ReleaseAnnouncementCard(
                        index = index,
                        totalCount = announcements.size,
                        announcement = item,
                        isInstalled = isInstalled,
                        isPendingUpdate = isPendingUpdate,
                        isFocused = isFocused,
                        onOpenUrl = onOpenUrl,
                        onOpenReleasePage = { onOpenUrl(item.htmlUrl) }
                    )
                }

                if (hasMoreAnnouncements) {
                    item(key = "alerts_releases_load_more") {
                        Surface(
                            onClick = {
                                if (!isLoadingMoreAnnouncements) {
                                    ShiiraFeedback.click()
                                    onLoadMore()
                                }
                            },
                            enabled = !isLoadingMoreAnnouncements,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("browser_alerts_load_more_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLoadingMoreAnnouncements) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Loading older releases…",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Outlined.ExpandMore,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Load more releases (10)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "alerts_website_notif_link") {
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    onClick = {
                        ShiiraFeedback.click()
                        onOpenWebsiteNotificationsSettings()
                    },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_alerts_website_notif_link")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.browser_alerts_website_notif_link),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.browser_alerts_website_notif_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertsPillButton(
    label: String,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    enabled: Boolean = true,
    isDestructive: Boolean = false
) {
    val container = when {
        !enabled -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f)
        isDestructive -> MaterialTheme.colorScheme.errorContainer
        isPrimary -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val content = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
        isDestructive -> MaterialTheme.colorScheme.onErrorContainer
        isPrimary -> MaterialTheme.colorScheme.onPrimary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = {
            if (enabled) {
                ShiiraFeedback.click()
                onClick()
            }
        },
        enabled = enabled,
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
            }
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isPrimary) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BrowserUpdateNotificationCard(
    updateState: UpdateState,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenUpdateSheet: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isHighlighted = updateState is UpdateState.Available ||
        updateState is UpdateState.Downloading ||
        updateState is UpdateState.ReadyToInstall

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.36f else 0.72f)
        } else {
            expressiveCardColor()
        },
        border = BorderStroke(
            1.dp,
            if (isHighlighted) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("browser_alerts_update_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (isHighlighted) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (updateState is UpdateState.UpToDate) {
                            Icons.Outlined.CheckCircle
                        } else {
                            Icons.Outlined.SystemUpdate
                        },
                        contentDescription = null,
                        tint = if (isHighlighted) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    val heading = when (updateState) {
                        is UpdateState.Available -> {
                            val prefix = if (updateState.release.isPrerelease) "Beta update available" else "Update available"
                            "$prefix: v${updateState.release.versionName.removePrefix("v")}"
                        }
                        is UpdateState.Downloading -> "Downloading update… ${(updateState.progress * 100).toInt()}%"
                        is UpdateState.ReadyToInstall -> "Ready to install v${updateState.version.removePrefix("v")}"
                        is UpdateState.Checking -> "Checking for browser updates…"
                        is UpdateState.UpToDate -> "Shiira is up to date"
                        is UpdateState.Failed -> "Update check failed"
                        UpdateState.Idle -> "App update channel"
                    }
                    val detail = when (updateState) {
                        is UpdateState.Available -> {
                            val sizeLabel = if (updateState.release.sizeBytes > 0L) {
                                UrlUtils.formatFileSize(updateState.release.sizeBytes)
                            } else {
                                "Signed APK"
                            }
                            "Version v${updateState.release.versionName.removePrefix("v")} ($sizeLabel) • Review full catalog below"
                        }
                        is UpdateState.Downloading -> {
                            if (updateState.totalBytes > 0L) {
                                "${UrlUtils.formatFileSize(updateState.downloadedBytes)} / ${UrlUtils.formatFileSize(updateState.totalBytes)}"
                            } else {
                                UrlUtils.formatFileSize(updateState.downloadedBytes)
                            }
                        }
                        is UpdateState.ReadyToInstall -> "Verified APK is downloaded and ready to install."
                        is UpdateState.Checking -> "Contacting Shiira GitHub Releases…"
                        is UpdateState.UpToDate -> "Running latest build v${updateState.currentVersion.removePrefix("v")}"
                        is UpdateState.Failed -> updateState.message
                        UpdateState.Idle -> "Installed v${BuildConfig.VERSION_NAME} (${BuildConfig.ENGINE_VARIANT})"
                    }
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 17.sp
                    )
                }
            }

            if (updateState is UpdateState.Downloading) {
                LinearProgressIndicator(
                    progress = { updateState.progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (updateState) {
                    is UpdateState.Available -> {
                        AlertsPillButton(
                            label = stringResource(
                                if (BuildConfig.SELF_UPDATE_ENABLED) R.string.update_sheet_download_install
                                else R.string.update_action_open_release_page
                            ),
                            isPrimary = true,
                            icon = Icons.Outlined.Download,
                            onClick = onDownloadUpdate,
                            modifier = Modifier.weight(1f)
                        )
                        AlertsPillButton(
                            label = "Sheet",
                            isPrimary = false,
                            onClick = onOpenUpdateSheet
                        )
                    }

                    is UpdateState.ReadyToInstall -> {
                        AlertsPillButton(
                            label = stringResource(R.string.update_sheet_install_now),
                            isPrimary = true,
                            icon = Icons.Outlined.SystemUpdate,
                            onClick = onInstallUpdate,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is UpdateState.Downloading -> {
                        AlertsPillButton(
                            label = stringResource(R.string.update_sheet_cancel_download),
                            isPrimary = false,
                            isDestructive = true,
                            icon = Icons.Outlined.Close,
                            onClick = onCancelDownload,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    is UpdateState.Checking -> {
                        AlertsPillButton(
                            label = "Checking…",
                            isPrimary = false,
                            enabled = false,
                            onClick = {},
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    else -> {
                        AlertsPillButton(
                            label = stringResource(R.string.browser_alerts_check_now),
                            isPrimary = false,
                            icon = Icons.Outlined.Refresh,
                            onClick = onCheckForUpdates,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReleaseAnnouncementCard(
    index: Int,
    totalCount: Int,
    announcement: ReleaseAnnouncement,
    isInstalled: Boolean,
    isPendingUpdate: Boolean,
    isFocused: Boolean,
    onOpenUrl: (String) -> Unit,
    onOpenReleasePage: () -> Unit
) {
    val initiallyExpanded = isFocused || isPendingUpdate || index == 0
    var expanded by remember(announcement.tag, isFocused) { mutableStateOf(initiallyExpanded) }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "release_card_chevron"
    )
    val dateLabel = remember(announcement.publishedAt) {
        announcement.publishedAt.substringBefore('T').ifBlank { "" }
    }
    val isSimple = LocalIsSimpleTheme.current
    val isDark = LocalIsDarkBrowserTheme.current

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("release_catalog_card_${announcement.cleanTag}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    ShiiraFeedback.click()
                    expanded = !expanded
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        isPendingUpdate -> MaterialTheme.colorScheme.primary
                        isInstalled -> MaterialTheme.colorScheme.primaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                ) {
                    Text(
                        text = announcement.tag,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isPendingUpdate -> MaterialTheme.colorScheme.onPrimary
                            isInstalled -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }

                when {
                    isPendingUpdate -> {
                        val badgeContainer = if (isSimple || isDark) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            ShiiraPastelPalette.Mint.container
                        }
                        val badgeContent = if (isSimple || isDark) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            ShiiraPastelPalette.Mint.onContainer
                        }
                        Surface(shape = CircleShape, color = badgeContainer) {
                            Text(
                                text = "NEW UPDATE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeContent,
                                letterSpacing = 0.5.sp,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    isInstalled -> {
                        Text(
                            text = "INSTALLED",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            letterSpacing = 0.6.sp
                        )
                    }

                    announcement.isPrerelease -> {
                        Text(
                            text = "BETA",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.tertiary,
                            letterSpacing = 0.6.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                if (dateLabel.isNotBlank()) {
                    Text(
                        text = dateLabel,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Icon(
                    imageVector = Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse release catalog" else "Expand release catalog",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(20.dp)
                        .rotate(chevronRotation)
                )
            }

            Text(
                text = announcement.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) 3 else 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!expanded) {
                Text(
                    text = announcement.summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                    )

                    FormattedChangelogCatalog(
                        markdown = announcement.body.ifBlank { announcement.summaryText },
                        onOpenCompareUrl = { url -> onOpenReleasePageOrUrl(url, onOpenReleasePage) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Surface(
                            onClick = {
                                ShiiraFeedback.click()
                                onOpenReleasePage()
                            },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.browser_alerts_open_release_notes),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun onOpenReleasePageOrUrl(url: String, fallback: () -> Unit) {
    if (url.isBlank()) fallback() else fallback()
}
