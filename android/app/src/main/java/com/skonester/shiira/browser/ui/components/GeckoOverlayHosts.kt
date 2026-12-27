package com.skonester.shiira.browser.ui.components

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Preview
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.isWebUrl
import com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge
import com.skonester.shiira.browser.browser.gecko.GeckoContextMenuRequest
import com.skonester.shiira.browser.viewmodel.PendingDownloadConfirmRequest

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeckoOverlayHosts(
    onOpenInNewTab: (url: String, isIncognito: Boolean) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (title: String, url: String) -> Unit,
    onDownloadUrl: (url: String, suggestedName: String, isIncognito: Boolean) -> Unit,
    /** Null while a preview is already open. */
    onPeek: ((url: String) -> Unit)? = null,
    /** Null when there is no other Space to open it in. */
    onOpenInSpace: ((url: String) -> Unit)? = null,
    onOpenInSplit: ((url: String) -> Unit)? = null
) {
    val contextMenu by GeckoContextMenuBridge.pendingContextMenu.collectAsState()
    val fullscreenTabId by GeckoContextMenuBridge.fullscreenTabId.collectAsState()
    val pendingAndroidPerm by GeckoContextMenuBridge.pendingAndroidPermission.collectAsState()

    val multiPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val allGranted = grants.isNotEmpty() && grants.values.all { it }
        GeckoContextMenuBridge.resolveAndroidPermissions(allGranted)
    }

    LaunchedEffect(pendingAndroidPerm) {
        val req = pendingAndroidPerm ?: return@LaunchedEffect
        multiPermLauncher.launch(req.permissions.toTypedArray())
    }

    BackHandler(enabled = fullscreenTabId != null) {
        GeckoContextMenuBridge.exitFullscreen()
    }

    contextMenu?.let { req ->
        GeckoContextMenuSheet(
            request = req,
            onDismiss = { GeckoContextMenuBridge.dismissContextMenu() },
            onOpenInNewTab = { url, incog ->
                GeckoContextMenuBridge.dismissContextMenu()
                onOpenInNewTab(url, incog)
            },
            onCopyLink = { url ->
                GeckoContextMenuBridge.dismissContextMenu()
                onCopyLink(url)
            },
            onShareLink = { title, url ->
                GeckoContextMenuBridge.dismissContextMenu()
                onShareLink(title, url)
            },
            onDownloadUrl = { url, name, incog ->
                GeckoContextMenuBridge.dismissContextMenu()
                onDownloadUrl(url, name, incog)
            },
            onPeek = onPeek?.let { peek ->
                { url ->
                    GeckoContextMenuBridge.dismissContextMenu()
                    peek(url)
                }
            },
            onOpenInSpace = onOpenInSpace?.takeIf { !req.isIncognito }?.let { open ->
                { url ->
                    GeckoContextMenuBridge.dismissContextMenu()
                    open(url)
                }
            },
            onOpenInSplit = onOpenInSplit?.let { open ->
                { url ->
                    GeckoContextMenuBridge.dismissContextMenu()
                    open(url)
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GeckoContextMenuSheet(
    request: GeckoContextMenuRequest,
    onDismiss: () -> Unit,
    onOpenInNewTab: (String, Boolean) -> Unit,
    onCopyLink: (String) -> Unit,
    onShareLink: (String, String) -> Unit,
    onDownloadUrl: (String, String, Boolean) -> Unit,
    onPeek: ((String) -> Unit)?,
    onOpenInSpace: ((String) -> Unit)?,
    onOpenInSplit: ((String) -> Unit)?
) {
    val targetUrl = request.linkUrl?.takeIf { it.isNotBlank() } ?: request.srcUrl.orEmpty()
    val displayTitle = request.title?.takeIf { it.isNotBlank() }
        ?: request.altText?.takeIf { it.isNotBlank() }
        ?: targetUrl

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = displayTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (targetUrl.isNotBlank() && targetUrl != displayTitle) {
                Text(
                    text = targetUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))

            if (!request.linkUrl.isNullOrBlank()) {
                val isWebLink = isWebUrl(request.linkUrl)
                if (onPeek != null && isWebLink) {
                    ContextMenuRow(
                        icon = Icons.Outlined.Preview,
                        label = stringResource(R.string.arc_peek),
                        tag = "gecko_ctx_peek",
                        onClick = { onPeek(request.linkUrl) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                    label = "Open in new tab",
                    tag = "gecko_ctx_open_new_tab",
                    onClick = { onOpenInNewTab(request.linkUrl, request.isIncognito) }
                )
                if (onOpenInSplit != null && isWebLink) {
                    ContextMenuRow(
                        icon = Icons.Outlined.Splitscreen,
                        label = stringResource(R.string.arc_split_open),
                        tag = "gecko_ctx_open_in_split",
                        onClick = { onOpenInSplit(request.linkUrl) }
                    )
                }
                if (onOpenInSpace != null && isWebLink) {
                    ContextMenuRow(
                        icon = Icons.Outlined.SpaceDashboard,
                        label = stringResource(R.string.arc_open_in_space) + "…",
                        tag = "gecko_ctx_open_in_space",
                        onClick = { onOpenInSpace(request.linkUrl) }
                    )
                }
                ContextMenuRow(
                    icon = Icons.Outlined.PrivacyTip,
                    label = "Open in Incognito tab",
                    tag = "gecko_ctx_open_incognito",
                    onClick = { onOpenInNewTab(request.linkUrl, true) }
                )
                ContextMenuRow(
                    icon = Icons.Outlined.ContentCopy,
                    label = "Copy link address",
                    tag = "gecko_ctx_copy_link",
                    onClick = { onCopyLink(request.linkUrl) }
                )
                ContextMenuRow(
                    icon = Icons.Outlined.Share,
                    label = "Share link",
                    tag = "gecko_ctx_share_link",
                    onClick = { onShareLink(displayTitle, request.linkUrl) }
                )
            }

            if (request.isImage && !request.srcUrl.isNullOrBlank()) {
                ContextMenuRow(
                    icon = Icons.Outlined.Download,
                    label = "Download image",
                    tag = "gecko_ctx_download_image",
                    onClick = {
                        val fallbackName = "image_${System.currentTimeMillis()}.jpg"
                        onDownloadUrl(request.srcUrl, fallbackName, request.isIncognito)
                    }
                )
                if (request.linkUrl.isNullOrBlank()) {
                    ContextMenuRow(
                        icon = Icons.AutoMirrored.Outlined.OpenInNew,
                        label = "Open image in new tab",
                        tag = "gecko_ctx_open_image",
                        onClick = { onOpenInNewTab(request.srcUrl, request.isIncognito) }
                    )
                    ContextMenuRow(
                        icon = Icons.Outlined.ContentCopy,
                        label = "Copy image URL",
                        tag = "gecko_ctx_copy_image_url",
                        onClick = { onCopyLink(request.srcUrl) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContextMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun DownloadConfirmDialog(
    request: PendingDownloadConfirmRequest,
    onConfirm: (fileName: String) -> Unit,
    onCancel: () -> Unit
) {
    var fileName by remember(request) { mutableStateOf(request.suggestedFileName) }

    AlertDialog(
        onDismissRequest = onCancel,
        icon = { Icon(Icons.Outlined.Download, contentDescription = null) },
        title = { Text("Download file") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Confirm file name before saving to Downloads.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it.take(120) },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("download_confirm_filename_input")
                )
                if (request.url.isNotBlank()) {
                    Text(
                        text = request.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(fileName.trim().ifBlank { request.suggestedFileName }) },
                modifier = Modifier.testTag("download_confirm_button")
            ) {
                Text("Download")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag("download_cancel_button")
            ) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun SimplifiedViewBanner(
    onOpenSimplified: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.AutoStories,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "Simplified view available",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(
                onClick = onOpenSimplified,
                modifier = Modifier.testTag("simplified_view_open_button")
            ) {
                Text("Open")
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("simplified_view_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss simplified view",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun GeckoFullscreenExitPill(
    onExit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .padding(16.dp)
            .testTag("gecko_exit_fullscreen_button")
            .clickable(onClick = onExit),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.65f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.FullscreenExit,
                contentDescription = "Exit fullscreen",
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Exit fullscreen",
                style = MaterialTheme.typography.labelMedium,
                color = androidx.compose.ui.graphics.Color.White
            )
        }
    }
}
