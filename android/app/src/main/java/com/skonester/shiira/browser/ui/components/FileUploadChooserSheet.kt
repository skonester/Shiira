package com.skonester.shiira.browser.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.browser.gecko.FilePickerHelper
import com.skonester.shiira.browser.browser.gecko.GeckoPromptBridge.PendingPrompt
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class UploadSourceAction(
    val key: String,
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Compact, horizontal Material 3 source chooser for HTML `<input type="file">` prompts.
 * - Strict `accept` filtering (hides dead-end sources)
 * - Uses `FileProvider` for external camera capture, `PickVisualMedia` for gallery (zero broad storage perms)
 * - Stages chosen files into `cacheDir/upload_staging/<token>/<cleanName>` as `file://` URIs so
 *   GeckoView 133's `FilePrompt.getFile()` delivers them reliably to websites
 * - Persists a compact horizontal **Recent** strip (with live image thumbnails) across uploads/restarts
 *   on normal tabs (skipped in Incognito).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FileUploadChooserSheet(prompt: PendingPrompt.FilePicker) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val acceptSpec = remember(prompt.id) { FilePickerHelper.normalizeAcceptTypes(prompt.mimeTypes) }
    var recentUploads by remember(prompt.id) {
        mutableStateOf(
            if (prompt.isPrivate) emptyList()
            else FilePickerHelper.getRecentUploads(acceptSpec, context)
        )
    }
    val clipboardImageUri = remember(prompt.id) { FilePickerHelper.findClipboardImageUri(context, acceptSpec) }
    val stagedFiles = remember(prompt.id) { mutableStateListOf<FilePickerHelper.StagedUploadFile>() }
    var isStaging by remember(prompt.id) { mutableStateOf(false) }
    var statusMessage by remember(prompt.id) { mutableStateOf<String?>(null) }
    var pendingCaptureUri by remember(prompt.id) { mutableStateOf<Uri?>(null) }
    var pendingCameraIsVideo by remember(prompt.id) { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(prompt.id) {
        if (!prompt.isSessionAlive()) {
            prompt.dismiss()
        }
    }

    fun handleIncomingUris(rawUris: List<Uri>) {
        if (rawUris.isEmpty()) return
        if (!prompt.isSessionAlive()) {
            prompt.dismiss()
            return
        }
        val limited = FilePickerHelper.resolveSelection(rawUris, prompt.allowMultiple)
        isStaging = true
        statusMessage = null
        scope.launch {
            val staged = withContext(Dispatchers.IO) {
                limited.mapNotNull { uri ->
                    FilePickerHelper.stageUriForGeckoUpload(context, uri)?.also { item ->
                        if (!prompt.isPrivate) {
                            FilePickerHelper.recordRecentUpload(
                                context = context,
                                item = FilePickerHelper.RecentUploadItem(
                                    uriString = item.uri.toString(),
                                    displayName = item.displayName,
                                    mimeType = item.mimeType,
                                    sizeBytes = item.sizeBytes,
                                    timestamp = System.currentTimeMillis(),
                                    localPath = item.localPath
                                ),
                                persist = true
                            )
                        }
                    }
                }
            }
            isStaging = false
            if (staged.isEmpty()) {
                statusMessage = "Couldn't read that file. Try another source."
                return@launch
            }
            if (!prompt.isPrivate) {
                recentUploads = FilePickerHelper.getRecentUploads(acceptSpec, context)
            }
            if (!prompt.allowMultiple) {
                prompt.confirm(context, listOf(staged.first().uri))
            } else {
                staged.forEach { file ->
                    if (stagedFiles.none { it.localPath == file.localPath }) {
                        stagedFiles.add(file)
                    }
                }
            }
        }
    }

    val singleDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) handleIncomingUris(listOf(uri))
    }

    val multiDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val singlePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) handleIncomingUris(listOf(uri))
    }

    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val getContentFallbackLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris ->
        if (uris.isNotEmpty()) handleIncomingUris(uris)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (ok && uri != null) {
            handleIncomingUris(listOf(uri))
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { ok ->
        val uri = pendingCaptureUri
        pendingCaptureUri = null
        if (ok && uri != null) {
            handleIncomingUris(listOf(uri))
        }
    }

    fun launchCamera(isVideo: Boolean) {
        if (!FilePickerHelper.promptGuard.isLaunched(prompt.id)) {
            FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        }
        val captureUri = runCatching { FilePickerHelper.createCameraCaptureUri(context, isVideo) }
            .getOrElse {
                statusMessage = "Camera capture is unavailable."
                return
            }
        pendingCaptureUri = captureUri
        runCatching {
            context.grantUriPermission(context.packageName, captureUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (isVideo) captureVideoLauncher.launch(captureUri)
            else takePictureLauncher.launch(captureUri)
        }.onFailure {
            pendingCaptureUri = null
            statusMessage = "No camera app available."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera(pendingCameraIsVideo)
        else statusMessage = "Camera permission denied. Choose another source."
    }

    fun requestCamera(isVideo: Boolean) {
        pendingCameraIsVideo = isVideo
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) launchCamera(isVideo)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    fun launchPhotosVideos() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val visualType = when (acceptSpec.visualMediaMode) {
            FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> ActivityResultContracts.PickVisualMedia.ImageOnly
            FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> ActivityResultContracts.PickVisualMedia.VideoOnly
            else -> ActivityResultContracts.PickVisualMedia.ImageAndVideo
        }
        runCatching {
            if (prompt.allowMultiple) multiPhotoLauncher.launch(PickVisualMediaRequest(visualType))
            else singlePhotoLauncher.launch(PickVisualMediaRequest(visualType))
        }.onFailure {
            val fallbackMime = when (acceptSpec.visualMediaMode) {
                FilePickerHelper.VisualMediaMode.IMAGE_ONLY -> "image/*"
                FilePickerHelper.VisualMediaMode.VIDEO_ONLY -> "video/*"
                else -> "image/*"
            }
            runCatching { getContentFallbackLauncher.launch(fallbackMime) }
                .onFailure { statusMessage = "No photo picker available." }
        }
    }

    fun launchDocuments() {
        FilePickerHelper.promptGuard.tryMarkLaunched(prompt.id)
        val mimes = acceptSpec.documentMimeTypes
        runCatching {
            if (prompt.allowMultiple) multiDocLauncher.launch(mimes)
            else singleDocLauncher.launch(mimes)
        }.onFailure {
            statusMessage = "No file manager available for ${acceptSpec.summaryLabel}."
        }
    }

    val colors = MaterialTheme.colorScheme
    val sourceActions = buildList {
        if (acceptSpec.showPhotosVideos) {
            add(
                UploadSourceAction(
                    key = "photos",
                    label = if (acceptSpec.visualMediaMode == FilePickerHelper.VisualMediaMode.VIDEO_ONLY) "Videos" else "Photos",
                    icon = Icons.Outlined.PhotoLibrary,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    testTag = "file_upload_photos_videos",
                    onClick = { launchPhotosVideos() }
                )
            )
        }
        if (acceptSpec.showCameraPhoto) {
            add(
                UploadSourceAction(
                    key = "camera_photo",
                    label = "Camera",
                    icon = Icons.Outlined.CameraAlt,
                    containerColor = colors.secondaryContainer,
                    contentColor = colors.onSecondaryContainer,
                    testTag = "file_upload_camera_photo",
                    onClick = { requestCamera(isVideo = false) }
                )
            )
        }
        if (acceptSpec.showCameraVideo) {
            add(
                UploadSourceAction(
                    key = "camera_video",
                    label = "Video",
                    icon = Icons.Outlined.Videocam,
                    containerColor = colors.tertiaryContainer,
                    contentColor = colors.onTertiaryContainer,
                    testTag = "file_upload_camera_video",
                    onClick = { requestCamera(isVideo = true) }
                )
            )
        }
        if (acceptSpec.showFiles) {
            add(
                UploadSourceAction(
                    key = "files",
                    label = "Files",
                    icon = Icons.Outlined.FolderOpen,
                    containerColor = colors.surfaceContainerHighest,
                    contentColor = colors.onSurface,
                    testTag = "file_upload_files",
                    onClick = { launchDocuments() }
                )
            )
        }
        if (clipboardImageUri != null) {
            add(
                UploadSourceAction(
                    key = "paste",
                    label = "Paste",
                    icon = Icons.Outlined.ContentPaste,
                    containerColor = colors.primaryContainer,
                    contentColor = colors.onPrimaryContainer,
                    testTag = "file_upload_paste_clipboard",
                    onClick = { handleIncomingUris(listOf(clipboardImageUri)) }
                )
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = { prompt.dismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = colors.surfaceContainerLow,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(34.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.outlineVariant)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact single-line header with filter pills + close icon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (prompt.allowMultiple) "Upload files" else prompt.title.ifBlank { "Upload file" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = colors.surfaceContainerHigh
                    ) {
                        Text(
                            text = acceptSpec.summaryLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    if (prompt.allowMultiple) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = colors.primaryContainer
                        ) {
                            Text(
                                text = "Multi",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = colors.onPrimaryContainer,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { prompt.dismiss() },
                    modifier = Modifier.testTag("file_upload_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cancel upload",
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            AnimatedVisibility(visible = isStaging) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(3.dp)
                        .clip(CircleShape)
                )
            }

            if (!statusMessage.isNullOrBlank()) {
                Surface(
                    color = colors.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                ) {
                    Text(
                        text = statusMessage.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onErrorContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Horizontal action tiles (tight, thumb-friendly, never tall)
            if (sourceActions.size <= 4) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    sourceActions.forEach { action ->
                        HorizontalSourceTile(
                            action = action,
                            enabled = !isStaging,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(sourceActions, key = { it.key }) { action ->
                        HorizontalSourceTile(
                            action = action,
                            enabled = !isStaging,
                            modifier = Modifier.width(82.dp)
                        )
                    }
                }
            }

            // Remembered recent uploads as a compact horizontal thumbnail carousel
            if (recentUploads.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 18.dp, end = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.History,
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recent",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            color = colors.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${recentUploads.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.outline
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = {
                                FilePickerHelper.clearRecentUploads(context)
                                recentUploads = emptyList()
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("file_upload_clear_recent")
                        ) {
                            Text(
                                text = "Clear",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(recentUploads, key = { it.localPath.ifBlank { it.uriString } }) { recent ->
                            val isSelected = stagedFiles.any {
                                recent.localPath.isNotBlank() && it.localPath == recent.localPath
                            }
                            RecentUploadThumbCard(
                                item = recent,
                                selected = isSelected,
                                onClick = {
                                    val targetUri = if (recent.localPath.isNotBlank()) {
                                        Uri.fromFile(File(recent.localPath))
                                    } else {
                                        Uri.parse(recent.uriString)
                                    }
                                    if (prompt.allowMultiple && isSelected) {
                                        stagedFiles.removeAll { it.localPath == recent.localPath }
                                    } else {
                                        handleIncomingUris(listOf(targetUri))
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // Compact horizontal multi-select preview bar + primary Attach CTA
            if (prompt.allowMultiple && stagedFiles.isNotEmpty()) {
                Column(
                    modifier = Modifier.padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(stagedFiles, key = { it.localPath }) { staged ->
                            StagedFileChip(
                                item = staged,
                                onRemove = { stagedFiles.remove(staged) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { prompt.dismiss() },
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = { prompt.confirm(context, stagedFiles.map { it.uri }) },
                            enabled = !isStaging,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("file_upload_attach_button")
                        ) {
                            Text("Attach (${stagedFiles.size})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HorizontalSourceTile(
    action: UploadSourceAction,
    enabled: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = modifier
            .heightIn(min = 80.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled, onClick = action.onClick)
            .border(
                width = 0.75.dp,
                color = colors.outlineVariant.copy(alpha = 0.55f),
                shape = RoundedCornerShape(18.dp)
            )
            .testTag(action.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(action.containerColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    tint = action.contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = action.label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun RecentUploadThumbCard(
    item: FilePickerHelper.RecentUploadItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isImage = remember(item.mimeType, item.displayName) {
        FilePickerHelper.isLikelyImage(item.mimeType, item.displayName)
    }
    val isVideo = remember(item.mimeType, item.displayName) {
        FilePickerHelper.isLikelyVideo(item.mimeType, item.displayName)
    }
    val badge = remember(item.mimeType, item.displayName) {
        FilePickerHelper.fileBadgeLabel(item.mimeType, item.displayName)
    }
    val thumb: Bitmap? by produceState<Bitmap?>(initialValue = null, item.localPath, isImage) {
        value = if (isImage && item.localPath.isNotBlank()) {
            withContext(Dispatchers.IO) { FilePickerHelper.loadThumbnailBitmap(item.localPath, 160) }
        } else {
            null
        }
    }

    Column(
        modifier = Modifier
            .width(78.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(74.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(
                    when {
                        thumb != null -> colors.surfaceContainerHighest
                        isVideo -> colors.tertiaryContainer
                        badge == "PDF" -> colors.errorContainer
                        else -> colors.secondaryContainer
                    }
                )
                .border(
                    width = if (selected) 2.dp else 0.75.dp,
                    color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(13.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            val bitmap = thumb
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = item.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(
                        imageVector = when {
                            isImage -> Icons.Outlined.Image
                            isVideo -> Icons.Outlined.Videocam
                            else -> Icons.Outlined.Description
                        },
                        contentDescription = item.displayName,
                        tint = when {
                            isVideo -> colors.onTertiaryContainer
                            badge == "PDF" -> colors.onErrorContainer
                            else -> colors.onSecondaryContainer
                        },
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = when {
                            isVideo -> colors.onTertiaryContainer
                            badge == "PDF" -> colors.onErrorContainer
                            else -> colors.onSecondaryContainer
                        },
                        maxLines = 1
                    )
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(colors.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Check,
                        contentDescription = "Selected",
                        tint = colors.onPrimary,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = item.displayName,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        val sizeText = FilePickerHelper.formatFileSize(item.sizeBytes)
        if (sizeText.isNotBlank()) {
            Text(
                text = sizeText,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = colors.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StagedFileChip(
    item: FilePickerHelper.StagedUploadFile,
    onRemove: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceContainerHigh,
        modifier = Modifier.border(
            width = 0.75.dp,
            color = colors.primary.copy(alpha = 0.35f),
            shape = RoundedCornerShape(14.dp)
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.width(104.dp)) {
                Text(
                    text = item.displayName,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sizeText = FilePickerHelper.formatFileSize(item.sizeBytes)
                if (sizeText.isNotBlank()) {
                    Text(
                        text = sizeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove ${item.displayName}",
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
