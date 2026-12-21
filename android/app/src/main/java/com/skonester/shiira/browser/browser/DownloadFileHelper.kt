package com.skonester.shiira.browser.browser

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.skonester.shiira.browser.data.DownloadEntity
import java.io.File

internal data class ResolvedDownloadInfo(
    val uri: Uri,
    val localPath: String,
    val sizeBytes: Long,
    val mediaType: String
)

/**
 * Resolves reliable MIME types, DownloadManager URIs, and safe external viewer intents for
 * downloaded files (preventing broken video opens when servers send application/octet-stream,
 * empty MIME headers, or HTML redirect wrappers).
 */
internal object DownloadFileHelper {

    private val GENERIC_MIME_TYPES = setOf(
        "",
        "*/*",
        "application/octet-stream",
        "binary/octet-stream",
        "application/x-unknown",
        "application/download",
        "application/force-download",
        "unknown/unknown"
    )

    private val EXTENSION_MIME_FALLBACK = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "f4v" to "video/mp4",
        "webm" to "video/webm",
        "mkv" to "video/x-matroska",
        "mov" to "video/quicktime",
        "3gp" to "video/3gpp",
        "3gpp" to "video/3gpp",
        "avi" to "video/x-msvideo",
        "ts" to "video/mp2t",
        "flv" to "video/x-flv",
        "wmv" to "video/x-ms-wmv",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/ogg",
        "flac" to "audio/flac",
        "pdf" to "application/pdf",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "svg" to "image/svg+xml",
        "apk" to "application/vnd.android.package-archive",
        "zip" to "application/zip",
        "html" to "text/html",
        "htm" to "text/html",
        "mht" to "multipart/related",
        "mhtml" to "multipart/related"
    )

    fun resolveEffectiveMimeType(fileName: String, rawMime: String?): String {
        val cleaned = rawMime
            ?.substringBefore(';')
            ?.trim()
            ?.lowercase()
            .orEmpty()
        if (cleaned !in GENERIC_MIME_TYPES) {
            return cleaned
        }
        val ext = fileName.substringAfterLast('.', "").trim().lowercase()
        if (ext.isNotEmpty()) {
            EXTENSION_MIME_FALLBACK[ext]?.let { return it }
            runCatching {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it.lowercase() }
        }
        return "*/*"
    }

    fun resolveLocalDownloadFile(localPath: String): File {
        val cleanPath = if (localPath.startsWith("file://", ignoreCase = true)) {
            Uri.parse(localPath).path ?: localPath.removePrefix("file://")
        } else {
            localPath
        }
        return File(cleanPath)
    }

    fun resolveReadableDownload(
        context: Context,
        downloadManager: DownloadManager?,
        row: DownloadEntity
    ): ResolvedDownloadInfo? {
        if (row.localPath.startsWith("content://", ignoreCase = true)) {
            val uri = runCatching { Uri.parse(row.localPath) }.getOrNull()
            if (uri != null) {
                return ResolvedDownloadInfo(
                    uri = uri,
                    localPath = row.localPath,
                    sizeBytes = row.sizeBytes,
                    mediaType = row.mimeType
                )
            }
        }

        if (row.localPath.isNotBlank()) {
            val localFile = resolveLocalDownloadFile(row.localPath)
            if (localFile.exists() && localFile.isFile) {
                val uri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", localFile)
                }.getOrNull()
                if (uri != null) {
                    return ResolvedDownloadInfo(
                        uri = uri,
                        localPath = localFile.absolutePath,
                        sizeBytes = localFile.length(),
                        mediaType = row.mimeType
                    )
                }
            }
        }

        if (row.managerId >= 0L && downloadManager != null) {
            queryDownloadManagerInfo(downloadManager, row)?.let { return it }
        }

        if (row.fileName.isNotBlank()) {
            val publicFile = runCatching {
                File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    row.fileName
                )
            }.getOrNull()
            if (publicFile != null && publicFile.exists() && publicFile.isFile) {
                val uri = runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", publicFile)
                }.getOrNull()
                if (uri != null) {
                    return ResolvedDownloadInfo(
                        uri = uri,
                        localPath = publicFile.absolutePath,
                        sizeBytes = publicFile.length(),
                        mediaType = row.mimeType
                    )
                }
            }
        }

        return null
    }

    private fun queryDownloadManagerInfo(
        dm: DownloadManager,
        row: DownloadEntity
    ): ResolvedDownloadInfo? = runCatching {
        dm.query(DownloadManager.Query().setFilterById(row.managerId)).use { cursor ->
            if (cursor == null || !cursor.moveToFirst()) return@use null
            val statusIdx = cursor.getColumnIndex(DownloadManager.COLUMN_STATUS)
            val status = if (statusIdx >= 0) cursor.getInt(statusIdx) else -1
            if (status != DownloadManager.STATUS_SUCCESSFUL && status != -1) {
                return@use null
            }
            val totalIdx = cursor.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
            val doneIdx = cursor.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
            val mediaIdx = cursor.getColumnIndex(DownloadManager.COLUMN_MEDIA_TYPE)
            val localUriIdx = cursor.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)

            val total = if (totalIdx >= 0) cursor.getLong(totalIdx) else -1L
            val done = if (doneIdx >= 0) cursor.getLong(doneIdx) else 0L
            val dmMediaType = if (mediaIdx >= 0) cursor.getString(mediaIdx).orEmpty() else ""
            val dmLocalUri = if (localUriIdx >= 0) cursor.getString(localUriIdx).orEmpty() else ""

            val resolvedUri = runCatching { dm.getUriForDownloadedFile(row.managerId) }.getOrNull()
                ?: dmLocalUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                ?: return@use null

            val resolvedSize = when {
                total > 0L -> total
                done > 0L -> done
                else -> row.sizeBytes
            }
            ResolvedDownloadInfo(
                uri = resolvedUri,
                localPath = resolvedUri.toString(),
                sizeBytes = resolvedSize,
                mediaType = dmMediaType.ifBlank { row.mimeType }
            )
        }
    }.getOrNull()

    fun isHtmlWrapperContent(context: Context, uri: Uri): Boolean = runCatching {
        val buf = ByteArray(512)
        val count = context.contentResolver.openInputStream(uri)?.use { input ->
            input.read(buf)
        } ?: return@runCatching false
        if (count <= 0) return@runCatching false
        val startOffset = if (count >= 3 &&
            buf[0] == 0xEF.toByte() &&
            buf[1] == 0xBB.toByte() &&
            buf[2] == 0xBF.toByte()
        ) {
            3
        } else {
            0
        }
        val prefix = String(buf, startOffset, count - startOffset, Charsets.UTF_8)
            .trimStart()
            .lowercase()
        prefix.startsWith("<!doctype html") ||
            prefix.startsWith("<html") ||
            prefix.startsWith("<head") ||
            prefix.startsWith("<body") ||
            prefix.startsWith("<script")
    }.getOrDefault(false)

    fun openUriWithFallback(
        context: Context,
        uri: Uri,
        effectiveMime: String
    ): Boolean {
        val candidates = buildList {
            add(effectiveMime)
            when {
                effectiveMime.startsWith("video/") && effectiveMime != "video/*" -> add("video/*")
                effectiveMime.startsWith("audio/") && effectiveMime != "audio/*" -> add("audio/*")
                effectiveMime.startsWith("image/") && effectiveMime != "image/*" -> add("image/*")
            }
        }
        for (mime in candidates) {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { context.startActivity(intent) }.isSuccess) {
                return true
            }
        }
        return false
    }
}
