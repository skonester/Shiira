package com.skonester.shiira.browser.viewmodel

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.DownloadEntity
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.data.SnackbarEvent
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.data.TimeRange
import com.skonester.shiira.browser.arc.clearArchive
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// --- Downloads: live progress, cancel, retry, open, share ----------------

private val incognitoStreamDownloadIds = java.util.concurrent.atomic.AtomicLong(-10_000L)

fun BrowserViewModel.onDownloadRecorded(
    fileName: String,
    url: String,
    mimeType: String,
    sizeBytes: Long,
    localPath: String,
    managerId: Long = -1L,
    isIncognito: Boolean = false
) {
    if (managerId < 0L && localPath.isBlank()) {
        onDownloadFailed(fileName, url, mimeType, sizeBytes, isIncognito = isIncognito)
        return
    }
    viewModelScope.launch {
        if (isIncognito) {
            ShiiraFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(getString(R.string.snackbar_saved_fmt, fileName))
            return@launch
        }
        val status = if (managerId >= 0L) "Downloading" else "Completed"
        val rowId = repository.insertDownload(
            DownloadEntity(
                fileName = fileName,
                url = url,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                status = status,
                localPath = localPath,
                managerId = managerId
            )
        )
        if (managerId >= 0L) {
            ShiiraFeedback.event(SoundEvent.DOWNLOAD_START)
            _downloadProgress.update { it + (rowId to 0.02f) }
            showSnackbar(
                message = getString(R.string.snackbar_downloading_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        } else {
            ShiiraFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(
                message = getString(R.string.snackbar_saved_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        }
    }
}

fun BrowserViewModel.onDownloadFailed(
    fileName: String,
    url: String,
    mimeType: String,
    sizeBytes: Long,
    isIncognito: Boolean = false
) {
    viewModelScope.launch {
        if (!isIncognito) {
            repository.insertDownload(
                DownloadEntity(
                    fileName = fileName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = sizeBytes,
                    category = UrlUtils.inferDownloadCategory(fileName, mimeType),
                    status = "Failed",
                    localPath = "",
                    managerId = -1L
                )
            )
        }
        ShiiraFeedback.event(SoundEvent.DOWNLOAD_FAIL)
        showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
    }
}

suspend fun BrowserViewModel.onStreamDownloadStarted(
    fileName: String,
    url: String,
    mimeType: String,
    totalBytes: Long,
    isIncognito: Boolean = false
): Long {
    if (isIncognito) {
        val ephemeralId = incognitoStreamDownloadIds.decrementAndGet()
        ShiiraFeedback.event(SoundEvent.DOWNLOAD_START)
        _downloadProgress.update { it + (ephemeralId to 0.02f) }
        showSnackbar(getString(R.string.snackbar_downloading_fmt, fileName))
        return ephemeralId
    }
    val rowId = repository.insertDownload(
        DownloadEntity(
            fileName = fileName,
            url = url,
            mimeType = mimeType,
            sizeBytes = totalBytes,
            category = UrlUtils.inferDownloadCategory(fileName, mimeType),
            status = "Downloading",
            localPath = "",
            managerId = -2L
        )
    )
    ShiiraFeedback.event(SoundEvent.DOWNLOAD_START)
    _downloadProgress.update { it + (rowId to 0.02f) }
    showSnackbar(
        message = getString(R.string.snackbar_downloading_fmt, fileName),
        actionLabel = getString(R.string.action_view),
        onAction = { openOverlay(BrowserOverlay.Downloads) }
    )
    return rowId
}

fun BrowserViewModel.onStreamDownloadProgress(downloadId: Long, progress: Float) {
    _downloadProgress.update { current ->
        if (downloadId in current) current + (downloadId to progress.coerceIn(0.02f, 0.99f)) else current
    }
}

fun BrowserViewModel.onStreamDownloadFinished(
    downloadId: Long,
    fileName: String,
    success: Boolean,
    cancelled: Boolean,
    sizeBytes: Long,
    localPath: String,
    isIncognito: Boolean = false
) {
    _downloadProgress.update { it - downloadId }
    if (cancelled) return
    val privateDownload = isIncognito || downloadId <= -10_000L
    viewModelScope.launch {
        if (privateDownload) {
            if (success) {
                ShiiraFeedback.event(SoundEvent.DOWNLOAD_END)
                triggerDownloadSavedChip()
                showSnackbar(getString(R.string.snackbar_saved_fmt, fileName))
            } else {
                ShiiraFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
            }
            return@launch
        }
        if (success) {
            repository.updateDownloadCompleted(downloadId, fileName, "Completed", sizeBytes, localPath)
            ShiiraFeedback.event(SoundEvent.DOWNLOAD_END)
            triggerDownloadSavedChip()
            showSnackbar(
                message = getString(R.string.snackbar_saved_fmt, fileName),
                actionLabel = getString(R.string.action_view),
                onAction = { openOverlay(BrowserOverlay.Downloads) }
            )
        } else {
            repository.updateDownloadStatus(downloadId, "Failed", sizeBytes, localPath)
            ShiiraFeedback.event(SoundEvent.DOWNLOAD_FAIL)
            showSnackbar(getString(R.string.snackbar_download_failed_fmt, fileName))
        }
    }
}

internal fun BrowserViewModel.triggerDownloadSavedChip() {
    savedChipDismissJob?.cancel()
    savedChipDismissJob = viewModelScope.launch {
        _downloadChipSavedVisible.value = true
        delay(3000)
        _downloadChipSavedVisible.value = false
    }
}

internal val BrowserViewModel.downloadManager: DownloadManager?
    get() = getApplication<Application>().getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager

private sealed interface DmPollOutcome {
    data class Missing(val row: DownloadEntity) : DmPollOutcome
    data class Succeeded(val row: DownloadEntity, val bytes: Long, val resolvedUri: String) : DmPollOutcome
    data class Failed(val row: DownloadEntity, val bytes: Long) : DmPollOutcome
    data class Running(val rowId: Long, val progress: Float) : DmPollOutcome
}

internal fun BrowserViewModel.watchDownloads() {
    viewModelScope.launch {
        val finishedStatuses = mutableMapOf<Long, String>()
        val dmTrackedIds = mutableSetOf<Long>()
        val missingTicks = mutableMapOf<Long, Int>()
        repository.activeDownloadsFlow.collectLatest { active ->
            val dmActive = active.filter { it.managerId >= 0L }
            val currentIds = dmActive.map { it.id }.toSet()
            finishedStatuses.keys.retainAll(currentIds)
            missingTicks.keys.retainAll(currentIds)
            if (dmActive.isEmpty()) {
                if (dmTrackedIds.isNotEmpty()) {
                    val staleIds = dmTrackedIds.toSet()
                    dmTrackedIds.clear()
                    _downloadProgress.update { it - staleIds }
                }
                finishedStatuses.clear()
                missingTicks.clear()
                return@collectLatest
            }
            val dm = downloadManager ?: return@collectLatest
            val removedIds = dmTrackedIds - currentIds
            if (removedIds.isNotEmpty()) {
                dmTrackedIds.removeAll(removedIds)
                _downloadProgress.update { it - removedIds }
            }
            dmTrackedIds.addAll(currentIds)

            while (currentCoroutineContext().isActive) {
                val outcomes = withContext(kotlinx.coroutines.Dispatchers.IO) {
                    buildList<DmPollOutcome> {
                        dmActive.forEach { row ->
                            runCatching {
                                dm.query(DownloadManager.Query().setFilterById(row.managerId)).use { cursor ->
                                    if (cursor == null || !cursor.moveToFirst()) {
                                        add(DmPollOutcome.Missing(row))
                                        return@use
                                    }
                                    val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                                    val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                                    val statusCode = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                                    when (statusCode) {
                                        DownloadManager.STATUS_SUCCESSFUL -> {
                                            val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                                            val localUriFallback = if (localUriIdx >= 0) cursor.getString(localUriIdx).orEmpty() else ""
                                            val resolvedUri = runCatching {
                                                dm.getUriForDownloadedFile(row.managerId)?.toString()
                                            }.getOrNull().orEmpty()
                                                .ifBlank { localUriFallback }
                                                .ifBlank { row.localPath }
                                            add(
                                                DmPollOutcome.Succeeded(
                                                    row = row,
                                                    bytes = if (total > 0) total else done,
                                                    resolvedUri = resolvedUri
                                                )
                                            )
                                        }
                                        DownloadManager.STATUS_FAILED -> {
                                            add(DmPollOutcome.Failed(row = row, bytes = done))
                                        }
                                        else -> {
                                            val p = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0.05f
                                            add(DmPollOutcome.Running(rowId = row.id, progress = p))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val progress = mutableMapOf<Long, Float>()
                val completedNow = mutableSetOf<Long>()
                outcomes.forEach { outcome ->
                    when (outcome) {
                        is DmPollOutcome.Missing -> {
                            val row = outcome.row
                            val misses = (missingTicks[row.id] ?: 0) + 1
                            missingTicks[row.id] = misses
                            if (misses >= 4) {
                                completedNow.add(row.id)
                                if (finishedStatuses[row.id] != "Failed") {
                                    finishedStatuses[row.id] = "Failed"
                                    viewModelScope.launch {
                                        repository.updateDownloadStatus(row.id, "Failed", row.sizeBytes, row.localPath)
                                    }
                                }
                            }
                        }
                        is DmPollOutcome.Succeeded -> {
                            val row = outcome.row
                            missingTicks.remove(row.id)
                            completedNow.add(row.id)
                            if (finishedStatuses[row.id] != "Completed") {
                                finishedStatuses[row.id] = "Completed"
                                ShiiraFeedback.event(SoundEvent.DOWNLOAD_END)
                                triggerDownloadSavedChip()
                                viewModelScope.launch {
                                    repository.updateDownloadStatus(
                                        row.id,
                                        "Completed",
                                        outcome.bytes,
                                        outcome.resolvedUri
                                    )
                                    showSnackbar(getString(R.string.snackbar_downloaded_fmt, row.fileName))
                                }
                            }
                        }
                        is DmPollOutcome.Failed -> {
                            val row = outcome.row
                            missingTicks.remove(row.id)
                            completedNow.add(row.id)
                            if (finishedStatuses[row.id] != "Failed") {
                                finishedStatuses[row.id] = "Failed"
                                ShiiraFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                                viewModelScope.launch {
                                    repository.updateDownloadStatus(row.id, "Failed", outcome.bytes, row.localPath)
                                    showSnackbar(getString(R.string.snackbar_download_failed_fmt, row.fileName))
                                }
                            }
                        }
                        is DmPollOutcome.Running -> {
                            missingTicks.remove(outcome.rowId)
                            progress[outcome.rowId] = outcome.progress
                        }
                    }
                }

                _downloadProgress.update { current ->
                    (current - completedNow) + progress
                }
                delay(500)
            }
        }
    }
}

fun BrowserViewModel.cancelDownload(id: Long) {
    viewModelScope.launch {
        com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper.cancelStreamDownload(id)
        val row = repository.getDownloadById(id) ?: return@launch
        if (row.managerId >= 0) runCatching { downloadManager?.remove(row.managerId) }
        repository.deleteDownload(id)
        _downloadProgress.update { it - id }
        showSnackbar(getString(R.string.snackbar_download_cancelled))
    }
}

fun BrowserViewModel.retryDownload(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val currentSettings = settings.value
        if ((!row.url.startsWith("http://", ignoreCase = true) &&
                !row.url.startsWith("https://", ignoreCase = true)) ||
            (currentSettings.geckoHttpsOnlyMode && row.url.startsWith("http://", ignoreCase = true))
        ) {
            showSnackbar(getString(R.string.snackbar_download_restart_failed))
            return@launch
        }
        val uniqueFileName = com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper
            .resolveUniquePublicDownloadName(row.fileName)
        val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
            DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
        } else {
            DownloadManager.Request.VISIBILITY_HIDDEN
        }
        val tab = activeTab.value
        val userAgent = com.skonester.shiira.browser.browser.gecko.GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
        val newId = runCatching {
            downloadManager?.enqueue(
                DownloadManager.Request(Uri.parse(row.url)).apply {
                    setMimeType(row.mimeType.ifBlank { "application/octet-stream" })
                    addRequestHeader("User-Agent", userAgent)
                    setTitle(uniqueFileName)
                    setDescription(getString(R.string.download_manager_description))
                    setNotificationVisibility(notifyVisibility)
                    setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uniqueFileName)
                }
            )
        }.getOrNull()
        if (newId != null && newId >= 0L) {
            repository.updateDownloadManagerId(id, newId, "Downloading")
            _downloadProgress.update { it + (id to 0.02f) }
            showSnackbar(getString(R.string.snackbar_retrying_fmt, uniqueFileName))
        } else {
            com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper.enqueueDirectStreamDownload(
                context = getApplication(),
                url = row.url,
                fileName = uniqueFileName,
                mimeType = row.mimeType.ifBlank { "application/octet-stream" },
                isDesktopSite = tab.isDesktopSite,
                userAgentOverride = userAgent,
                httpsOnly = currentSettings.geckoHttpsOnlyMode,
                notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                onDownloadRecorded = { name, _, _, size, path, _ ->
                    onStreamDownloadFinished(row.id, name, true, false, size, path, isIncognito = false)
                },
                onDownloadFailed = { name, _, _, _ ->
                    viewModelScope.launch {
                        repository.updateDownloadStatus(row.id, "Failed", row.sizeBytes, row.localPath)
                    }
                    _downloadProgress.update { it - row.id }
                    ShiiraFeedback.event(SoundEvent.DOWNLOAD_FAIL)
                    showSnackbar(getString(R.string.snackbar_download_failed_fmt, name))
                },
                onStreamStarted = { name, _, _, _ ->
                    repository.updateDownloadManagerId(row.id, -2L, "Downloading")
                    ShiiraFeedback.event(SoundEvent.DOWNLOAD_START)
                    _downloadProgress.update { it + (row.id to 0.02f) }
                    showSnackbar(getString(R.string.snackbar_retrying_fmt, name))
                    row.id
                },
                onStreamProgress = { dlId, progress ->
                    onStreamDownloadProgress(dlId, progress)
                },
                onStreamFinished = { dlId, name, success, cancelled, size, path ->
                    onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = false)
                }
            )
        }
    }
}

fun BrowserViewModel.enqueueDirectDownload(
    url: String,
    suggestedFileName: String,
    mimeType: String = "application/octet-stream",
    isIncognito: Boolean = false
) {
    val currentSettings = settings.value
    if ((!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)) ||
        (currentSettings.geckoHttpsOnlyMode && url.startsWith("http://", ignoreCase = true))
    ) {
        showSnackbar(getString(R.string.snackbar_download_restart_failed))
        return
    }
    val tab = activeTab.value
    val effectiveUa = com.skonester.shiira.browser.browser.gecko.GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
    val startDownload: (String) -> Unit = { chosenName ->
        val safeFileName = UrlUtils.sanitizeDownloadFileName(chosenName)
        if (isIncognito) {
            com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper.enqueueIncognitoDirectDownload(
                context = getApplication(),
                url = url,
                fileName = safeFileName,
                mimeType = mimeType,
                isDesktopSite = tab.isDesktopSite,
                userAgentOverride = effectiveUa,
                httpsOnly = currentSettings.geckoHttpsOnlyMode,
                notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                onDownloadRecorded = { name, dlUrl, dlMime, size, path, managerId ->
                    onDownloadRecorded(
                        fileName = name,
                        url = dlUrl,
                        mimeType = dlMime,
                        sizeBytes = size,
                        localPath = path,
                        managerId = managerId,
                        isIncognito = true
                    )
                },
                onDownloadFailed = { name, dlUrl, dlMime, size ->
                    onDownloadFailed(name, dlUrl, dlMime, size, isIncognito = true)
                },
                onStreamStarted = { name, dlUrl, dlMime, total ->
                    onStreamDownloadStarted(name, dlUrl, dlMime, total, isIncognito = true)
                },
                onStreamProgress = { dlId, progress ->
                    onStreamDownloadProgress(dlId, progress)
                },
                onStreamFinished = { dlId, name, success, cancelled, size, path ->
                    onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = true)
                }
            )
        } else {
            val uniqueFileName = com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper
                .resolveUniquePublicDownloadName(safeFileName)
            val dm = downloadManager
            val notifyVisibility = if (currentSettings.downloadNotificationsEnabled) {
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            } else {
                DownloadManager.Request.VISIBILITY_HIDDEN
            }
            val managerId = runCatching {
                dm?.enqueue(
                    DownloadManager.Request(Uri.parse(url)).apply {
                        setMimeType(mimeType.ifBlank { "application/octet-stream" })
                        addRequestHeader("User-Agent", effectiveUa)
                        setTitle(uniqueFileName)
                        setDescription(getString(R.string.download_manager_description))
                        setNotificationVisibility(notifyVisibility)
                        setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, uniqueFileName)
                    }
                ) ?: -1L
            }.getOrDefault(-1L)
            if (managerId < 0L) {
                com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper.enqueueDirectStreamDownload(
                    context = getApplication(),
                    url = url,
                    fileName = uniqueFileName,
                    mimeType = mimeType,
                    isDesktopSite = tab.isDesktopSite,
                    userAgentOverride = effectiveUa,
                    httpsOnly = currentSettings.geckoHttpsOnlyMode,
                    notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                    onDownloadRecorded = { name, dlUrl, dlMime, size, path, dlManagerId ->
                        onDownloadRecorded(
                            fileName = name,
                            url = dlUrl,
                            mimeType = dlMime,
                            sizeBytes = size,
                            localPath = path,
                            managerId = dlManagerId,
                            isIncognito = false
                        )
                    },
                    onDownloadFailed = { name, dlUrl, dlMime, size ->
                        onDownloadFailed(name, dlUrl, dlMime, size, isIncognito = false)
                    },
                    onStreamStarted = { name, dlUrl, dlMime, total ->
                        onStreamDownloadStarted(name, dlUrl, dlMime, total, isIncognito = false)
                    },
                    onStreamProgress = { dlId, progress ->
                        onStreamDownloadProgress(dlId, progress)
                    },
                    onStreamFinished = { dlId, name, success, cancelled, size, path ->
                        onStreamDownloadFinished(dlId, name, success, cancelled, size, path, isIncognito = false)
                    }
                )
            } else {
                onDownloadRecorded(
                    fileName = uniqueFileName,
                    url = url,
                    mimeType = mimeType,
                    sizeBytes = 0L,
                    localPath = "",
                    managerId = managerId,
                    isIncognito = false
                )
            }
        }
    }

    if (currentSettings.askWhereToSaveDownloads) {
        requestDownloadConfirmation(
            PendingDownloadConfirmRequest(
                suggestedFileName = UrlUtils.sanitizeDownloadFileName(suggestedFileName),
                url = url,
                mimeType = mimeType,
                sizeBytes = 0L,
                onConfirm = startDownload,
                onCancel = {}
            )
        )
    } else {
        startDownload(suggestedFileName)
    }
}

private fun BrowserViewModel.resolveDownloadedFileUri(row: DownloadEntity): Uri? =
    com.skonester.shiira.browser.browser.DownloadFileHelper.resolveReadableDownload(
        context = getApplication(),
        downloadManager = downloadManager,
        row = row
    )?.uri

fun BrowserViewModel.openDownloadedFile(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val app = getApplication<Application>()
        val resolved = withContext(kotlinx.coroutines.Dispatchers.IO) {
            com.skonester.shiira.browser.browser.DownloadFileHelper.resolveReadableDownload(
                context = app,
                downloadManager = downloadManager,
                row = row
            )
        }
        if (resolved == null) {
            showSnackbar(getString(R.string.snackbar_file_missing))
            return@launch
        }

        if (row.localPath.isBlank() && resolved.localPath.isNotBlank()) {
            withContext(kotlinx.coroutines.Dispatchers.IO) {
                repository.updateDownloadStatus(
                    id = row.id,
                    status = "Completed",
                    sizeBytes = if (resolved.sizeBytes > 0L) resolved.sizeBytes else row.sizeBytes,
                    localPath = resolved.localPath
                )
            }
        }

        val effectiveMime = com.skonester.shiira.browser.browser.DownloadFileHelper.resolveEffectiveMimeType(
            fileName = row.fileName,
            rawMime = resolved.mediaType.ifBlank { row.mimeType }
        )
        val lowerName = row.fileName.lowercase()
        val isPdfFile = effectiveMime == "application/pdf" || lowerName.endsWith(".pdf")
        val isOfflineWebArchive = effectiveMime == "multipart/related" ||
            effectiveMime == "text/html" ||
            lowerName.endsWith(".mht") ||
            lowerName.endsWith(".mhtml") ||
            lowerName.endsWith(".html") ||
            lowerName.endsWith(".htm")

        if (isPdfFile || isOfflineWebArchive) {
            closeOverlay()
            openInAppDocument(
                com.skonester.shiira.browser.data.InAppDocumentItem(
                    title = row.fileName,
                    localPath = resolved.localPath,
                    mimeType = if (effectiveMime == "*/*") {
                        if (isPdfFile) "application/pdf" else "text/html"
                    } else {
                        effectiveMime
                    },
                    sourceUrl = row.url
                )
            )
            return@launch
        }

        val looksLikeMedia = effectiveMime.startsWith("video/") || effectiveMime.startsWith("audio/")
        if (looksLikeMedia) {
            val isHtmlWrapper = withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.skonester.shiira.browser.browser.DownloadFileHelper.isHtmlWrapperContent(app, resolved.uri)
            }
            if (isHtmlWrapper) {
                showSnackbar(getString(R.string.snackbar_download_html_wrapper))
                closeOverlay()
                openInAppDocument(
                    com.skonester.shiira.browser.data.InAppDocumentItem(
                        title = row.fileName,
                        localPath = resolved.localPath,
                        mimeType = "text/html",
                        sourceUrl = row.url
                    )
                )
                return@launch
            }
        }

        val opened = com.skonester.shiira.browser.browser.DownloadFileHelper.openUriWithFallback(
            context = app,
            uri = resolved.uri,
            effectiveMime = effectiveMime
        )
        if (!opened) {
            showSnackbar(getString(R.string.snackbar_no_app_for_file))
        }
    }
}

fun BrowserViewModel.saveOfflinePageForActiveTab() {
    val tab = activeTab.value
    if (tab.isNewTab) return
    val targetUrl = tab.url.trim()
    if (!targetUrl.startsWith("http://", ignoreCase = true) &&
        !targetUrl.startsWith("https://", ignoreCase = true)
    ) {
        showSnackbar("Could not save offline page snapshot")
        return
    }
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val app = getApplication<Application>()
            val baseStem = (tab.title.ifBlank { UrlUtils.extractDisplayHost(targetUrl).ifBlank { "page" } })
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .trim('_', '.')
                .take(40)
                .ifBlank { "page" }
            val dir = File(
                app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: app.filesDir,
                "saved_pages"
            )
            if (!dir.exists()) dir.mkdirs()
            var destFile = File(dir, "$baseStem.html")
            var suffix = 1
            while (destFile.exists() && suffix < 1000) {
                destFile = File(dir, "${baseStem}_$suffix.html")
                suffix++
            }
            val maxBytes = 10 * 1024 * 1024 // 10 MB ceiling to prevent OOM
            val domHtml = runCatching {
                com.skonester.shiira.browser.browser.gecko.EngineCookieSyncBridge.captureDomSnapshot(
                    tabId = tab.id,
                    targetUrl = targetUrl,
                    isIncognito = tab.isIncognito
                )
            }.getOrNull()

            if (!domHtml.isNullOrBlank()) {
                val domBytes = domHtml.toByteArray(Charsets.UTF_8)
                if (domBytes.size > maxBytes) {
                    error("Page exceeds 10 MB offline snapshot limit")
                }
                destFile.writeBytes(domBytes)
            } else {
                if (tab.isIncognito) {
                    error("Incognito offline page requires live DOM snapshot")
                }
                val httpsOnly = settings.value.geckoHttpsOnlyMode
                if (httpsOnly && targetUrl.startsWith("http://", ignoreCase = true)) {
                    error("Blocked cleartext HTTP offline save in HTTPS-Only mode")
                }
                val ua = com.skonester.shiira.browser.browser.gecko.GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
                var currentUrl = targetUrl
                var hops = 0
                var conn: java.net.HttpURLConnection
                while (true) {
                    conn = (java.net.URL(currentUrl).openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 10_000
                        readTimeout = 15_000
                        instanceFollowRedirects = false
                        useCaches = false
                        setRequestProperty("User-Agent", ua)
                    }
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val location = conn.getHeaderField("Location")?.trim().orEmpty()
                        runCatching { conn.disconnect() }
                        if (location.isBlank() || hops >= 5) {
                            error("Too many redirects ($code)")
                        }
                        val nextUrl = java.net.URL(java.net.URL(currentUrl), location).toString()
                        if ((!nextUrl.startsWith("http://", ignoreCase = true) &&
                                !nextUrl.startsWith("https://", ignoreCase = true)) ||
                            (httpsOnly && nextUrl.startsWith("http://", ignoreCase = true))
                        ) {
                            error("Unsupported or insecure redirect scheme")
                        }
                        currentUrl = nextUrl
                        hops++
                        continue
                    }
                    if (code !in 200..299) {
                        runCatching { conn.disconnect() }
                        error("HTTP $code")
                    }
                    break
                }
                try {
                    val contentType = conn.contentType.orEmpty().lowercase()
                    if (contentType.isNotBlank() &&
                        !contentType.contains("html") &&
                        !contentType.startsWith("text/") &&
                        !contentType.contains("xml")
                    ) {
                        error("Unsupported offline snapshot content type")
                    }
                    val buf = ByteArray(16 * 1024)
                    var total = 0L
                    conn.inputStream.use { input ->
                        destFile.outputStream().use { output ->
                            while (true) {
                                val n = input.read(buf)
                                if (n <= 0) break
                                total += n
                                if (total > maxBytes) {
                                    error("Page exceeds 10 MB offline snapshot limit")
                                }
                                output.write(buf, 0, n)
                            }
                        }
                    }
                } catch (t: Throwable) {
                    runCatching { destFile.delete() }
                    throw t
                } finally {
                    conn.disconnect()
                }
            }
            onDownloadRecorded(
                fileName = destFile.name,
                url = targetUrl,
                mimeType = "text/html",
                sizeBytes = destFile.length(),
                localPath = destFile.absolutePath,
                managerId = -1L,
                isIncognito = tab.isIncognito
            )
        }.onFailure {
            showSnackbar("Could not save offline page snapshot")
        }
    }
}

fun BrowserViewModel.shareDownloadedFile(id: Long) {
    viewModelScope.launch {
        val row = repository.getDownloadById(id) ?: return@launch
        val app = getApplication<Application>()
        val effectiveMime = com.skonester.shiira.browser.browser.DownloadFileHelper.resolveEffectiveMimeType(
            fileName = row.fileName,
            rawMime = row.mimeType
        )
        val uri = withContext(kotlinx.coroutines.Dispatchers.IO) {
            resolveDownloadedFileUri(row)
        }
        val intent = if (uri != null) {
            Intent(Intent.ACTION_SEND).apply {
                type = effectiveMime
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, row.fileName)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, row.url)
            }
        }
        runCatching {
            app.startActivity(
                Intent.createChooser(intent, getString(R.string.share))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure { showSnackbar(getString(R.string.snackbar_nothing_to_share)) }
    }
}

// --- Overlays & UI States ---

fun BrowserViewModel.openOverlay(overlay: BrowserOverlay) {
    if (overlay is BrowserOverlay.TabSwitcher) {
        val currentId = _activeTabId.value
        val currentTab = _tabs.value.firstOrNull { it.id == currentId }
        if (currentTab != null && !currentTab.isNewTab) {
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(currentId) { bmp ->
                onThumbnailCaptured(currentId, bmp)
            }
        }
    }
    _overlay.value = overlay
    if (overlay is BrowserOverlay.Settings && overlay.subScreen == SettingsSubScreen.SHIIRA_ACCOUNT) {
        scheduleAutoSync(debounceMs = 500L, minIntervalMs = 45_000L)
    }
}

fun BrowserViewModel.closeOverlay() {
    _overlay.value = BrowserOverlay.None
}

fun BrowserViewModel.navigateSettingsSubScreen(subScreen: SettingsSubScreen) {
    _overlay.value = BrowserOverlay.Settings(subScreen)
    if (subScreen == SettingsSubScreen.SHIIRA_ACCOUNT) {
        scheduleAutoSync(debounceMs = 500L, minIntervalMs = 45_000L)
    }
}

fun BrowserViewModel.navigateSettingsBack() {
    val current = _overlay.value
    if (current is BrowserOverlay.Settings) {
        if (current.closeOnBack) {
            _overlay.value = BrowserOverlay.None
            return
        }
        when (current.subScreen) {
            SettingsSubScreen.MAIN -> _overlay.value = BrowserOverlay.None
            SettingsSubScreen.SAFE_BROWSING,
            SettingsSubScreen.THIRD_PARTY_COOKIES -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.PRIVACY_SECURITY)
            }
            SettingsSubScreen.THEME,
            SettingsSubScreen.TOOLBAR_SHORTCUT -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.APPEARANCE)
            }
            SettingsSubScreen.FEEDBACK,
            SettingsSubScreen.BUG_REPORT,
            SettingsSubScreen.MY_REPORTS -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.HELP_SUPPORT)
            }
            SettingsSubScreen.COMMUNITY_CREDITS,
            SettingsSubScreen.LICENSES -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.ABOUT)
            }
            SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            SettingsSubScreen.DEV_JS_CONSOLE,
            SettingsSubScreen.DEV_PAGE_SOURCE,
            SettingsSubScreen.DEV_DEVICE_INFO,
            SettingsSubScreen.DEV_USER_AGENT,
            SettingsSubScreen.DEV_SITE_DATA,
            SettingsSubScreen.DEV_ERROR_LOG -> {
                _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.DEVELOPER_OPTIONS)
            }
            else -> _overlay.value = BrowserOverlay.Settings(SettingsSubScreen.MAIN)
        }
    } else {
        _overlay.value = BrowserOverlay.None
    }
}

fun BrowserViewModel.setPageInfoVisible(visible: Boolean) { _showPageInfoSheet.value = visible }

fun BrowserViewModel.setFindInPageActive(active: Boolean) {
    _findInPage.value = if (active) FindInPageState(isActive = true) else FindInPageState()
}

fun BrowserViewModel.updateFindQuery(query: String) { _findInPage.update { it.copy(query = query) } }

fun BrowserViewModel.updateFindResults(activeOrdinal: Int, total: Int) {
    _findInPage.update { it.copy(activeMatchOrdinal = activeOrdinal, numberOfMatches = total) }
}

fun BrowserViewModel.showSnackbar(
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    durationLong: Boolean = false,
    onDismiss: (() -> Unit)? = null
) {
    _snackbarEvents.tryEmit(
        SnackbarEvent(
            message = message,
            actionLabel = actionLabel,
            durationLong = durationLong,
            onAction = onAction,
            onDismiss = onDismiss
        )
    )
}

// --- Bookmarks, History, Downloads, Shortcuts, Settings & Clear Browsing Data ---

fun BrowserViewModel.toggleBookmarkForActiveTab() {
    val tab = activeTab.value
    if (tab.isNewTab) return
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(tab.url).ifBlank { tab.url.trim() }
        val existing = repository.getBookmarkByUrl(normalizedUrl)
        if (existing != null) {
            repository.deleteBookmark(existing.id)
            syncEngine.recordBookmarkDeleted(existing.url, accountId, profileId)
            if (existing.url != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(normalizedUrl, accountId, profileId)
            }
            ShiiraFeedback.event(SoundEvent.BOOKMARK_REMOVE)
            showSnackbar(getString(R.string.snackbar_bookmark_removed))
        } else {
            val id = repository.addBookmark(tab.title, normalizedUrl)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            val inserted = BookmarkEntity(id = id, title = tab.title, url = normalizedUrl, profileId = profileId)
            ShiiraFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(
                message = getString(R.string.snackbar_bookmarked),
                actionLabel = getString(R.string.edit),
                onAction = { _editingBookmark.value = inserted }
            )
        }
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.startEditingBookmark(bookmark: BookmarkEntity?) { _editingBookmark.value = bookmark }

fun BrowserViewModel.saveBookmark(id: Long, title: String, url: String, folder: String) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val normalizedUrl = UrlUtils.normalizeBookmarkUrl(url).ifBlank { url.trim() }
        if (id == 0L) {
            repository.addBookmark(title, normalizedUrl, folder)
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            ShiiraFeedback.event(SoundEvent.BOOKMARK_ADD)
            showSnackbar(getString(R.string.snackbar_bookmark_added))
        } else {
            val previous = bookmarks.value.firstOrNull { it.id == id }
            val resolvedProfileId = previous?.profileId?.ifBlank { profileId } ?: profileId
            repository.updateBookmark(
                BookmarkEntity(
                    id = id,
                    title = title,
                    url = normalizedUrl,
                    folder = folder,
                    createdAt = previous?.createdAt ?: System.currentTimeMillis(),
                    profileId = resolvedProfileId
                )
            )
            if (previous != null && UrlUtils.normalizeBookmarkUrl(previous.url) != normalizedUrl) {
                syncEngine.recordBookmarkDeleted(previous.url, accountId, profileId)
            }
            syncEngine.clearPendingBookmarkDeletion(normalizedUrl, accountId, profileId)
            showSnackbar(getString(R.string.snackbar_bookmark_updated))
        }
        _editingBookmark.value = null
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteBookmark(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val existing = bookmarks.value.firstOrNull { it.id == id }
        repository.deleteBookmark(id)
        if (existing != null) syncEngine.recordBookmarkDeleted(existing.url, accountId, profileId)
        ShiiraFeedback.event(SoundEvent.BOOKMARK_REMOVE)
        showSnackbar(getString(R.string.snackbar_bookmark_deleted))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.moveBookmarkToFolder(bookmarkId: Long, targetFolder: String) {
    val cleanFolder = targetFolder.trim().ifBlank { "Mobile bookmarks" }
    viewModelScope.launch {
        repository.moveBookmarkToFolder(bookmarkId, cleanFolder)
        ShiiraFeedback.event(SoundEvent.BOOKMARK_ADD)
        showSnackbar(getString(R.string.snackbar_bookmark_moved_to_folder_fmt, cleanFolder))
    }
}

fun BrowserViewModel.createFolderFromBookmarks(
    firstBookmarkId: Long,
    secondBookmarkId: Long,
    folderName: String
) {
    val cleanFolder = folderName.trim().ifBlank { getString(R.string.bookmark_new_folder_default) }
    viewModelScope.launch {
        repository.createFolderFromBookmarks(firstBookmarkId, secondBookmarkId, cleanFolder)
        ShiiraFeedback.event(SoundEvent.BOOKMARK_ADD)
        showSnackbar(getString(R.string.snackbar_bookmark_folder_created_fmt, cleanFolder))
    }
}

fun BrowserViewModel.renameBookmarkFolder(oldFolder: String, newFolder: String) {
    val cleanOld = oldFolder.trim()
    val cleanNew = newFolder.trim()
    if (cleanOld.isBlank() || cleanNew.isBlank() || cleanOld == cleanNew) return
    viewModelScope.launch {
        repository.renameBookmarkFolder(cleanOld, cleanNew)
        showSnackbar(getString(R.string.snackbar_bookmark_folder_renamed_fmt, cleanNew))
    }
}

fun BrowserViewModel.deleteHistoryItem(id: Long) {
    viewModelScope.launch { repository.deleteHistoryItem(id) }
}

fun BrowserViewModel.deleteDownload(id: Long) {
    viewModelScope.launch {
        com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper.cancelStreamDownload(id)
        val row = repository.getDownloadById(id)
        if (row != null && row.status == "Downloading" && row.managerId >= 0) {
            runCatching { downloadManager?.remove(row.managerId) }
        }
        repository.deleteDownload(id)
        _downloadProgress.update { it - id }
        showSnackbar(getString(R.string.snackbar_download_removed))
    }
}

fun BrowserViewModel.addShortcut(title: String, url: String) {
    val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        repository.addShortcut(
            title = title.ifBlank { UrlUtils.extractDisplayHost(normalized) },
            url = normalized,
            accentColor = UrlUtils.colorForDomain(normalized)
        )
        syncEngine.clearPendingShortcutDeletion(normalized, accountId, profileId)
        showSnackbar(getString(R.string.snackbar_shortcut_added))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.updateShortcut(shortcut: ShortcutEntity) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val previous = shortcuts.value.firstOrNull { it.id == shortcut.id }
        repository.updateShortcut(shortcut)
        if (previous != null && previous.url.trim().lowercase().trimEnd('/') != shortcut.url.trim().lowercase().trimEnd('/')) {
            syncEngine.recordShortcutDeleted(previous.url, accountId, profileId)
        }
        syncEngine.clearPendingShortcutDeletion(shortcut.url, accountId, profileId)
        showSnackbar(getString(R.string.snackbar_shortcut_updated))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.deleteShortcut(id: Long) {
    viewModelScope.launch {
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        val existing = shortcuts.value.firstOrNull { it.id == id }
        repository.deleteShortcut(id)
        if (existing != null) {
            syncEngine.recordShortcutDeleted(existing.url, accountId, profileId)
        }
        showSnackbar(getString(R.string.snackbar_shortcut_removed))
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.reorderShortcuts(ordered: List<ShortcutEntity>) {
    if (ordered.isEmpty()) return
    viewModelScope.launch {
        repository.reorderShortcuts(ordered)
        scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
    }
}

fun BrowserViewModel.updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
    val previous = settings.value
    val preview = transform(previous)
    if (preview.onboardingCompleted != previous.onboardingCompleted) {
        _onboardingOverride.value = preview.onboardingCompleted
    }
    if (preview.clearDataOnExitEnabled != previous.clearDataOnExitEnabled ||
        preview.clearOnExitHistory != previous.clearOnExitHistory ||
        preview.clearOnExitCookies != previous.clearOnExitCookies ||
        preview.clearOnExitCache != previous.clearOnExitCache ||
        preview.clearOnExitTabs != previous.clearOnExitTabs
    ) {
        com.skonester.shiira.browser.browser.ExitDataCleaner.syncWithSettings(getApplication(), preview)
    }
    if (preview.defaultDesktopSite != previous.defaultDesktopSite) {
        _tabs.update { tabs ->
            tabs.map { it.copy(isDesktopSite = preview.defaultDesktopSite) }
        }
        persistNormalTabs()
    }
    viewModelScope.launch { repository.updateSettings(transform) }
    scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 25_000L)
}

fun BrowserViewModel.onExitDataCleared(clearHistory: Boolean, clearTabs: Boolean) {
    if (clearHistory) {
        _recentSearches.value = emptyList()
        sessionVisitedUrls.clear()
        arc.update { it.clearArchive() }
        arc.flush()
    }
    if (clearTabs) {
        tabSerializedStates.clear()
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.clearAllSerializedStates()
        val freshTab = com.skonester.shiira.browser.data.BrowserTab(
            isDesktopSite = settings.value.defaultDesktopSite
        )
        _tabs.value = listOf(freshTab)
        _activeTabId.value = freshTab.id
        _recentlyClosedTabs.value = emptyList()
    }
}

fun BrowserViewModel.completeOnboarding() {
    _onboardingOverride.value = true
    viewModelScope.launch { repository.updateSettings { it.copy(onboardingCompleted = true) } }
}

fun BrowserViewModel.replayOnboarding() {
    _onboardingOverride.value = false
    _overlay.value = BrowserOverlay.None
    viewModelScope.launch { repository.updateSettings { it.copy(onboardingCompleted = false) } }
}

fun BrowserViewModel.toggleIncognitoBlockThirdPartyCookies(block: Boolean) {
    updateSettings {
        it.copy(
            thirdPartyCookiePolicy = if (block) ThirdPartyCookiePolicy.BLOCK_INCOGNITO else ThirdPartyCookiePolicy.ALLOW
        )
    }
}

/**
 * Bulk clear across sites for the selected [timeRange].
 * When [timeRange] is partial (e.g. Last 15 min / 1 hour / 24 hours / 7 days), cookies and site
 * storage are cleared only for hosts visited during that window rather than wiping every
 * saved login from all time.
 */
fun BrowserViewModel.clearBrowsingData(
    timeRange: TimeRange,
    clearHistory: Boolean,
    clearCookies: Boolean,
    clearCache: Boolean,
    clearSiteData: Boolean,
    closeOpenTabs: Boolean
) {
    viewModelScope.launch {
        val isAllTime = timeRange == TimeRange.ALL_TIME
        val cutoff = if (isAllTime) 0L else System.currentTimeMillis() - timeRange.durationMillis

        // Collect URLs visited within the selected time window BEFORE deleting history.
        val rangedUrls = if (!isAllTime && (clearCookies || clearSiteData)) {
            val fromHistory = runCatching { repository.getHistoryUrlsSince(cutoff) }.getOrDefault(emptyList())
            val fromSession = sessionVisitedUrls.entries
                .filter { it.value >= cutoff }
                .map { it.key }
            val fromRecentTabs = _tabs.value
                .filter { !it.isIncognito && !it.isNewTab && it.lastAccessedAt >= cutoff }
                .map { it.url }
            (fromHistory + fromSession + fromRecentTabs).distinct()
        } else {
            emptyList()
        }

        if (clearHistory) {
            repository.clearHistory(timeRange)
            arc.update { it.clearArchive(since = cutoff) }
            _recentSearches.value = emptyList()
            if (isAllTime) {
                sessionVisitedUrls.clear()
            } else {
                sessionVisitedUrls.entries.removeIf { it.value >= cutoff }
            }
        }

        if (isAllTime) {
            if (clearCookies || clearCache || clearSiteData) {
                com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                    clearCookies = clearCookies,
                    clearCache = clearCache,
                    clearSiteData = clearSiteData
                )
            }
        } else {
            val hosts = rangedUrls.mapNotNull { runCatching { Uri.parse(it).host?.lowercase() }.getOrNull() }
                .filter { it.isNotBlank() }
                .toSet()

            if ((clearCookies || clearSiteData) && hosts.isNotEmpty()) {
                hosts.forEach { host ->
                    com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearSiteDataForHost(host)
                }
            }
            if (clearCache) {
                com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                    clearCookies = false,
                    clearCache = true,
                    clearSiteData = false
                )
            }
        }

        if (closeOpenTabs) closeAllTabs(incognitoOnly = false)
        _overlay.value = BrowserOverlay.None
        showSnackbar(getString(R.string.snackbar_cleared_browsing_data))
    }
}

/**
 * Host-scoped cookie & site storage clear for the active tab's site only.
 */
fun BrowserViewModel.clearSiteDataForActiveSite(onAfterClear: () -> Unit) {
    val activeUrl = activeTab.value.url
    val parsedUri = runCatching { Uri.parse(activeUrl) }.getOrNull()
    val host = parsedUri?.host?.lowercase().orEmpty()
    _showPageInfoSheet.value = false

    viewModelScope.launch {
        if (host.isNotBlank()) {
            com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearSiteDataForHost(host)
        }
        onAfterClear()
        showSnackbar(getString(R.string.snackbar_cookies_site_data_cleared))
    }
}
