package com.skonester.shiira.browser.ui.screens.support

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.ReportNotificationHelper
import com.skonester.shiira.browser.data.CommunityReportApi
import com.skonester.shiira.browser.data.RemoteReportDetail
import com.skonester.shiira.browser.data.RemoteReportNotification
import com.skonester.shiira.browser.data.ReportTrackingStore
import com.skonester.shiira.browser.data.TrackedReportEntry
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.ExpressiveSettingsSectionTitle
import com.skonester.shiira.browser.ui.screens.NotificationPrivacyNoticeCard
import kotlinx.coroutines.launch

@Composable
fun MyReportsScreen(
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var tracked by remember { mutableStateOf(ReportTrackingStore.loadTrackedReports(context)) }
    var notifications by remember { mutableStateOf<List<RemoteReportNotification>>(emptyList()) }
    var unreadCount by remember { mutableStateOf(0) }
    var loadingNotifs by remember { mutableStateOf(false) }

    var selectedReportId by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<RemoteReportDetail?>(null) }
    var detailLoading by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var replyText by remember { mutableStateOf("") }
    var sendingReply by remember { mutableStateOf(false) }

    fun refreshUpdates() {
        scope.launch {
            loadingNotifs = true
            tracked = ReportTrackingStore.loadTrackedReports(context)
            val tokens = ReportTrackingStore.getFollowTokens(context)
            CommunityReportApi.fetchNotifications(followTokens = tokens)
                .onSuccess { payload ->
                    notifications = payload.items
                    unreadCount = payload.unreadCount
                    ReportTrackingStore.recordPollTimestamp(context)
                    ReportNotificationHelper.notifyNewUpdates(context, payload.items)
                }
            loadingNotifs = false
        }
    }

    fun openReport(reportId: String) {
        selectedReportId = reportId
        detail = null
        detailError = null
        replyText = ""
        detailLoading = true
        scope.launch {
            val token = ReportTrackingStore.getFollowTokenFor(context, reportId)
            CommunityReportApi.fetchReportDetail(reportId, followToken = token)
                .onSuccess { detail = it }
                .onFailure { detailError = it.message ?: "Unable to load report." }
            detailLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshUpdates()
    }

    Surface(
        color = expressiveCanvasColor(),
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "my_reports_header") {
                ExpressivePastelHeroHeader(
                    title = "My reports & updates",
                    subtitle = "Follow status updates, Fixed in version notes, and Shiira Team replies.",
                    icon = Icons.Outlined.Notifications,
                    pastel = ShiiraPastelPalette.Blue,
                    onBack = onBack,
                    inScrollableList = true
                )
            }

            item(key = "my_reports_actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (unreadCount > 0) {
                            ShiiraPastelPalette.Mint.container
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (unreadCount > 0) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(ShiiraPastelPalette.Mint.onContainer)
                                )
                            }
                            Text(
                                text = if (unreadCount > 0) "$unreadCount unread update${if (unreadCount == 1) "" else "s"}" else "All caught up",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = if (unreadCount > 0) {
                                    ShiiraPastelPalette.Mint.onContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (unreadCount > 0) {
                            TextButton(
                                onClick = {
                                    scope.launch {
                                        val tokens = ReportTrackingStore.getFollowTokens(context)
                                        if (CommunityReportApi.markAllNotificationsRead(tokens)) {
                                            notifications = notifications.map { it.copy(isRead = true) }
                                            unreadCount = 0
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("my_reports_mark_read")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DoneAll,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Mark read")
                            }
                        }
                        IconButton(
                            onClick = { refreshUpdates() },
                            modifier = Modifier.testTag("my_reports_refresh")
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Refresh updates")
                        }
                    }
                }
            }

            item(key = "my_reports_privacy_note") {
                NotificationPrivacyNoticeCard(
                    title = stringResource(R.string.my_reports_privacy_note_title),
                    body = stringResource(R.string.my_reports_privacy_note_body),
                    testTag = "my_reports_privacy_notice"
                )
            }

            if (loadingNotifs && notifications.isEmpty()) {
                item(key = "notifs_loading") {
                    Row(
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Checking for updates…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (notifications.isNotEmpty()) {
                val visibleNotifs = notifications.take(15)
                item(key = "updates_title") {
                    ExpressiveSettingsSectionTitle("Recent updates")
                }
                itemsIndexed(visibleNotifs, key = { _, n -> n.id }) { idx, notif ->
                    ExpressiveGroupedCard(
                        index = idx,
                        totalCount = visibleNotifs.size,
                        pastel = if (notif.isRead) ShiiraPastelPalette.Blue else ShiiraPastelPalette.Mint
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openReport(notif.reportId) }
                                .padding(horizontal = 16.dp, vertical = 13.dp)
                                .testTag("my_report_notif_${notif.id}"),
                            verticalAlignment = Alignment.Top
                        ) {
                            if (!notif.isRead) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 6.dp)
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(ShiiraPastelPalette.Mint.onContainer)
                                )
                                Spacer(Modifier.width(10.dp))
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = notif.title,
                                    fontWeight = if (notif.isRead) FontWeight.Medium else FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = notif.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (notif.newStatus.isNotBlank()) {
                                        StatusBadgePill(status = notif.newStatus)
                                    }
                                    if (notif.fixedInVersion.isNotBlank()) {
                                        MetaPill(label = "v${notif.fixedInVersion}", isMint = true)
                                    }
                                    if (notif.createdAt > 0L) {
                                        Text(
                                            text = formatReportRelativeTime(notif.createdAt),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .padding(start = 6.dp, top = 2.dp)
                                    .size(18.dp)
                            )
                        }
                    }
                }
            }

            item(key = "tracked_title") {
                Spacer(Modifier.height(6.dp))
                ExpressiveSettingsSectionTitle("Submitted from this device (${tracked.size})")
            }

            if (tracked.isEmpty()) {
                item(key = "tracked_empty") {
                    ExpressiveGroupedCard(index = 0, totalCount = 1) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(ShiiraPastelPalette.Blue.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = ShiiraPastelPalette.Blue.onContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Text(
                                text = "No tracked reports yet",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Reports you submit from Bug Report or Send Feedback stay linked anonymously here so you can chat with the Shiira Team and see when fixes ship.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(tracked, key = { _, e -> e.id }) { idx, entry: TrackedReportEntry ->
                    ExpressiveGroupedCard(index = idx, totalCount = tracked.size) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openReport(entry.id) }
                                .padding(horizontal = 14.dp, vertical = 13.dp)
                                .testTag("tracked_report_${entry.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ShiiraPastelPalette.Blue.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Forum,
                                    contentDescription = null,
                                    tint = ShiiraPastelPalette.Blue.onContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = entry.title.ifBlank { entry.id },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.5.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = entry.id,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (entry.createdAt > 0L) {
                                        Text(
                                            text = "· ${formatReportRelativeTime(entry.createdAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Open discussion",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    val activeReportId = selectedReportId
    if (activeReportId != null) {
        MyReportDetailDialog(
            reportId = activeReportId,
            detail = detail,
            loading = detailLoading,
            error = detailError,
            replyText = replyText,
            sendingReply = sendingReply,
            onReplyChange = { replyText = it },
            onCopyId = { id -> onShowSnackbar("Copied $id") },
            onDismiss = { selectedReportId = null },
            onSendReply = {
                val activeDetail = detail ?: return@MyReportDetailDialog
                sendingReply = true
                scope.launch {
                    val token = ReportTrackingStore.getFollowTokenFor(context, activeReportId)
                    CommunityReportApi.postReporterReply(activeReportId, replyText, followToken = token)
                        .onSuccess { comment ->
                            detail = activeDetail.copy(comments = activeDetail.comments + comment)
                            replyText = ""
                            onShowSnackbar("Reply posted.")
                        }
                        .onFailure { err ->
                            onShowSnackbar(err.message ?: "Could not post reply.")
                        }
                    sendingReply = false
                }
            }
        )
    }
}
