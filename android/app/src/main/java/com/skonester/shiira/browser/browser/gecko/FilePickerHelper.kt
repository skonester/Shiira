package com.skonester.shiira.browser.browser.gecko

import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.Collections
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/**
 * Helpers for HTML `<input type="file">` uploads:
 * - Normalizes `accept` MIME types & extensions without degrading specific requests to wildcard all-types
 * - Tracks single-shot launch & completion guards per prompt ID
 * - Maintains a persisted, bounded recent-uploads strip (skipped in Incognito)
 * - Uses `FileProvider` URIs for external camera intents (never exposes `file://` to other apps)
 * - Stages picked files into `cacheDir/upload_staging/<token>/<cleanName>` and returns `Uri.fromFile(...)`
 *   specifically for GeckoView's `PromptDelegate.FilePrompt.confirm(...)`, because GeckoView 133 only
 *   resolves `file://` URIs (or `content://` cursors exposing `_data`, which `FileProvider` omits).
 *
 * Never creates a `Handler(Looper.getMainLooper())` at initialization time so JVM unit tests work.
 */
object FilePickerHelper {

    private const val TAG = "FilePickerHelper"

    enum class VisualMediaMode {
        NONE,
        IMAGE_ONLY,
        VIDEO_ONLY,
        IMAGE_AND_VIDEO
    }

    data class AcceptSpec(
        val rawEntries: List<String>,
        val mimeTypes: List<String>,
        val extensions: List<String>,
        val acceptsAny: Boolean,
        val allowsImages: Boolean,
        val allowsVideos: Boolean,
        val allowsOther: Boolean,
        val showCameraPhoto: Boolean,
        val showCameraVideo: Boolean,
        val showPhotosVideos: Boolean,
        val showFiles: Boolean,
        val visualMediaMode: VisualMediaMode
    ) {
        val documentMimeTypes: Array<String>
            get() = if (acceptsAny || mimeTypes.isEmpty()) arrayOf("*/*") else mimeTypes.toTypedArray()

        val summaryLabel: String
            get() = when {
                acceptsAny -> "Any file"
                allowsImages && allowsVideos && !allowsOther -> "Photos & videos"
                allowsImages && !allowsVideos && !allowsOther -> "Images"
                allowsVideos && !allowsImages && !allowsOther -> "Videos"
                extensions.isNotEmpty() -> extensions.take(3).joinToString(", ") { it.uppercase(Locale.US) }
                else -> mimeTypes.take(2).joinToString(", ")
            }
    }

    data class RecentUploadItem(
        val uriString: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val timestamp: Long,
        val localPath: String = ""
    )

    data class StagedUploadFile(
        val uri: Uri,
        val localPath: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long
    )

    /**
     * Guards against relaunching a system picker for the same prompt ID or completing/dismissing
     * one prompt more than once.
     */
    class SingleShotPromptGuard {
        private val lock = Any()
        private val launchedIds = Collections.newSetFromMap(LinkedHashMap<Long, Boolean>())
        private val completedIds = Collections.newSetFromMap(LinkedHashMap<Long, Boolean>())

        fun tryMarkLaunched(promptId: Long): Boolean = synchronized(lock) {
            if (promptId in launchedIds || promptId in completedIds) return false
            trimIfNeeded(launchedIds)
            launchedIds.add(promptId)
            true
        }

        fun isLaunched(promptId: Long): Boolean = synchronized(lock) { promptId in launchedIds }

        fun tryMarkCompleted(promptId: Long): Boolean = synchronized(lock) {
            if (promptId in completedIds) return false
            trimIfNeeded(completedIds)
            completedIds.add(promptId)
            launchedIds.remove(promptId)
            true
        }

        fun isCompleted(promptId: Long): Boolean = synchronized(lock) { promptId in completedIds }

        fun reset(promptId: Long) = synchronized(lock) {
            launchedIds.remove(promptId)
            completedIds.remove(promptId)
        }

        private fun trimIfNeeded(set: MutableSet<Long>) {
            if (set.size >= 128) {
                val first = set.firstOrNull()
                if (first != null) set.remove(first)
            }
        }
    }

    val promptGuard = SingleShotPromptGuard()

    private const val PREFS_RECENT = "shiira_recent_uploads"
    private const val KEY_RECENT_JSON = "items_json"
    private const val MAX_RECENT_ITEMS = 12
    private const val MAX_STAGED_FILE_BYTES = 250L * 1024L * 1024L
    private const val MIN_FREE_BUFFER_BYTES = 24L * 1024L * 1024L
    private const val STAGING_TTL_MS = 7L * 24L * 60L * 60L * 1000L
    private const val CAMERA_DIR = "camera_captures"
    private const val STAGING_DIR = "upload_staging"

    private val recentLock = Any()
    private val recentItems = ArrayDeque<RecentUploadItem>()
    @Volatile
    private var recentLoadedFromDisk = false

    private val EXTENSION_MIME_MAP = mapOf(
        ".jpg" to "image/jpeg",
        ".jpeg" to "image/jpeg",
        ".png" to "image/png",
        ".webp" to "image/webp",
        ".gif" to "image/gif",
        ".bmp" to "image/bmp",
        ".svg" to "image/svg+xml",
        ".heic" to "image/heic",
        ".heif" to "image/heif",
        ".avif" to "image/avif",
        ".mp4" to "video/mp4",
        ".mov" to "video/quicktime",
        ".webm" to "video/webm",
        ".mkv" to "video/x-matroska",
        ".avi" to "video/x-msvideo",
        ".3gp" to "video/3gpp",
        ".mp3" to "audio/mpeg",
        ".wav" to "audio/wav",
        ".m4a" to "audio/mp4",
        ".ogg" to "audio/ogg",
        ".flac" to "audio/flac",
        ".pdf" to "application/pdf",
        ".doc" to "application/msword",
        ".docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        ".xls" to "application/vnd.ms-excel",
        ".xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        ".ppt" to "application/vnd.ms-powerpoint",
        ".pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        ".txt" to "text/plain",
        ".csv" to "text/csv",
        ".json" to "application/json",
        ".xml" to "application/xml",
        ".html" to "text/html",
        ".htm" to "text/html",
        ".zip" to "application/zip",
        ".gz" to "application/gzip",
        ".tar" to "application/x-tar",
        ".rar" to "application/vnd.rar",
        ".7z" to "application/x-7z-compressed",
        ".apk" to "application/vnd.android.package-archive"
    )

    private val MIME_EXTENSION_FALLBACK = mapOf(
        "image/jpeg" to ".jpg",
        "image/png" to ".png",
        "image/webp" to ".webp",
        "image/gif" to ".gif",
        "image/heic" to ".heic",
        "image/heif" to ".heif",
        "image/avif" to ".avif",
        "video/mp4" to ".mp4",
        "video/quicktime" to ".mov",
        "video/webm" to ".webm",
        "audio/mpeg" to ".mp3",
        "audio/wav" to ".wav",
        "application/pdf" to ".pdf",
        "application/zip" to ".zip",
        "text/plain" to ".txt",
        "text/csv" to ".csv",
        "application/json" to ".json"
    )

    /**
     * Normalizes HTML `accept` entries (MIME types, wildcards, extensions, or comma-separated lists)
     * without silently collapsing specific requests to wildcard all-types.
     */
    fun normalizeAcceptTypes(rawTypes: Array<String>?): AcceptSpec {
        val tokens = rawTypes.orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase(Locale.US) }
            .filter { it.isNotEmpty() }

        if (tokens.isEmpty() || tokens.any { it == "*/*" || it == "*" }) {
            return AcceptSpec(
                rawEntries = tokens,
                mimeTypes = listOf("*/*"),
                extensions = emptyList(),
                acceptsAny = true,
                allowsImages = true,
                allowsVideos = true,
                allowsOther = true,
                showCameraPhoto = true,
                showCameraVideo = true,
                showPhotosVideos = true,
                showFiles = true,
                visualMediaMode = VisualMediaMode.IMAGE_AND_VIDEO
            )
        }

        val mimes = LinkedHashSet<String>()
        val extensions = LinkedHashSet<String>()
        var allowsImages = false
        var allowsVideos = false
        var allowsOther = false

        for (token in tokens) {
            when {
                token.startsWith(".") -> {
                    extensions.add(token)
                    val mapped = EXTENSION_MIME_MAP[token]
                    if (mapped != null) {
                        mimes.add(mapped)
                        when {
                            mapped.startsWith("image/") -> allowsImages = true
                            mapped.startsWith("video/") -> allowsVideos = true
                            else -> allowsOther = true
                        }
                    } else {
                        allowsOther = true
                    }
                }
                token.contains("/") -> {
                    val clean = token.substringBefore(';').trim()
                    if (clean.isEmpty()) continue
                    val parts = clean.split('/')
                    if (parts.size != 2 || parts[0].isEmpty() || parts[1].isEmpty()) continue
                    if (clean == "*/*") {
                        return normalizeAcceptTypes(arrayOf("*/*"))
                    }
                    mimes.add(clean)
                    when {
                        clean.startsWith("image/") -> allowsImages = true
                        clean.startsWith("video/") -> allowsVideos = true
                        else -> allowsOther = true
                    }
                }
                else -> {
                    val asExt = ".$token"
                    val mapped = EXTENSION_MIME_MAP[asExt]
                    if (mapped != null) {
                        extensions.add(asExt)
                        mimes.add(mapped)
                        when {
                            mapped.startsWith("image/") -> allowsImages = true
                            mapped.startsWith("video/") -> allowsVideos = true
                            else -> allowsOther = true
                        }
                    }
                }
            }
        }

        if (mimes.isEmpty() && extensions.isEmpty()) {
            return AcceptSpec(
                rawEntries = tokens,
                mimeTypes = listOf("*/*"),
                extensions = emptyList(),
                acceptsAny = true,
                allowsImages = true,
                allowsVideos = true,
                allowsOther = true,
                showCameraPhoto = true,
                showCameraVideo = true,
                showPhotosVideos = true,
                showFiles = true,
                visualMediaMode = VisualMediaMode.IMAGE_AND_VIDEO
            )
        }

        val visualMediaMode = when {
            allowsImages && allowsVideos -> VisualMediaMode.IMAGE_AND_VIDEO
            allowsImages -> VisualMediaMode.IMAGE_ONLY
            allowsVideos -> VisualMediaMode.VIDEO_ONLY
            else -> VisualMediaMode.NONE
        }
        val showPhotosVideos = allowsImages || allowsVideos
        // Do not offer a dead-end "Files" tile when the site strictly requests images or videos only.
        val showFiles = allowsOther || !showPhotosVideos

        return AcceptSpec(
            rawEntries = tokens,
            mimeTypes = mimes.toList(),
            extensions = extensions.toList(),
            acceptsAny = false,
            allowsImages = allowsImages,
            allowsVideos = allowsVideos,
            allowsOther = allowsOther,
            showCameraPhoto = allowsImages,
            showCameraVideo = allowsVideos,
            showPhotosVideos = showPhotosVideos,
            showFiles = showFiles,
            visualMediaMode = visualMediaMode
        )
    }

    /** Caps a selected URI list cleanly to respect single vs multiple selection prompts. */
    fun resolveSelection(uris: List<Uri>, allowMultiple: Boolean): List<Uri> =
        if (allowMultiple) uris.distinct() else uris.take(1)

    /**
     * Validates URIs immediately before handing them to GeckoView's `FilePrompt.confirm`.
     * For `file://` URIs, confirms the underlying file exists and is readable so Gecko never
     * receives dead paths.
     */
    fun filterReadableUploadUris(uris: List<Uri>): List<Uri> = uris.filter { uri ->
        when (uri.scheme?.lowercase(Locale.US)) {
            "file" -> {
                val path = uri.path ?: return@filter false
                val file = File(path)
                file.exists() && file.isFile && file.canRead() && file.length() > 0L
            }
            "content" -> true
            else -> false
        }
    }

    fun isLikelyImage(mimeType: String, displayName: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        if (m.startsWith("image/")) return true
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    }

    fun isLikelyVideo(mimeType: String, displayName: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        if (m.startsWith("video/")) return true
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in setOf("mp4", "mov", "webm", "mkv", "avi", "3gp")
    }

    fun fileBadgeLabel(mimeType: String, displayName: String): String {
        val ext = displayName.substringAfterLast('.', "")
            .trim()
            .uppercase(Locale.US)
            .take(4)
        if (ext.isNotEmpty() && ext != displayName.uppercase(Locale.US)) return ext
        val m = mimeType.lowercase(Locale.US)
        return when {
            m == "application/pdf" -> "PDF"
            m.startsWith("video/") -> "VID"
            m.startsWith("audio/") -> "AUD"
            m.startsWith("image/") -> "IMG"
            m.contains("zip") || m.contains("rar") || m.contains("tar") -> "ZIP"
            m.contains("text") -> "TXT"
            else -> "FILE"
        }
    }

    /** Safely decodes a compact thumbnail bitmap for image previews without blowing up memory. */
    fun loadThumbnailBitmap(localPath: String, maxPx: Int = 180): Bitmap? {
        if (localPath.isBlank()) return null
        val file = File(localPath)
        if (!file.exists() || !file.canRead() || file.length() <= 0L) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(localPath, bounds)
            val width = bounds.outWidth
            val height = bounds.outHeight
            if (width <= 0 || height <= 0) return null
            var sample = 1
            while ((width / sample) > maxPx * 2 || (height / sample) > maxPx * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(localPath, opts)
        }.getOrNull()
    }

    fun recordRecentUpload(context: Context?, item: RecentUploadItem, persist: Boolean = true) {
        synchronized(recentLock) {
            if (context != null && !recentLoadedFromDisk) {
                loadRecentFromPrefsLocked(context)
            }
            val key = item.localPath.ifBlank { item.uriString }
            recentItems.removeAll { it.localPath.ifBlank { it.uriString } == key }
            recentItems.addFirst(item)
            while (recentItems.size > MAX_RECENT_ITEMS) {
                recentItems.removeLast()
            }
            if (persist && context != null) {
                saveRecentToPrefsLocked(context)
            }
        }
    }

    fun recordRecentUpload(item: RecentUploadItem) {
        recordRecentUpload(context = null, item = item, persist = false)
    }

    fun getRecentUploads(acceptSpec: AcceptSpec, context: Context? = null): List<RecentUploadItem> {
        val snapshot = synchronized(recentLock) {
            if (context != null && !recentLoadedFromDisk) {
                loadRecentFromPrefsLocked(context)
            }
            // Drop any remembered entry whose staged file was pruned or deleted.
            val iter = recentItems.iterator()
            var changed = false
            while (iter.hasNext()) {
                val entry = iter.next()
                if (entry.localPath.isNotBlank()) {
                    val f = File(entry.localPath)
                    if (!f.exists() || !f.canRead() || f.length() <= 0L) {
                        iter.remove()
                        changed = true
                    }
                }
            }
            if (changed && context != null) {
                saveRecentToPrefsLocked(context)
            }
            recentItems.toList()
        }
        if (acceptSpec.acceptsAny) return snapshot
        return snapshot.filter { matchesAcceptSpec(it.mimeType, it.displayName, acceptSpec) }
    }

    fun clearRecentUploads(context: Context) {
        synchronized(recentLock) {
            recentItems.clear()
            recentLoadedFromDisk = true
            runCatching {
                context.applicationContext
                    .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                    .edit()
                    .remove(KEY_RECENT_JSON)
                    .apply()
            }
        }
    }

    private fun loadRecentFromPrefsLocked(context: Context) {
        recentLoadedFromDisk = true
        runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                .getString(KEY_RECENT_JSON, null)
                .orEmpty()
            if (raw.isBlank()) return
            val arr = JSONArray(raw)
            recentItems.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val localPath = obj.optString("localPath")
                val uriString = obj.optString("uriString")
                if (localPath.isNotBlank()) {
                    val f = File(localPath)
                    if (!f.exists() || !f.canRead() || f.length() <= 0L) continue
                } else if (uriString.isBlank()) {
                    continue
                }
                recentItems.addLast(
                    RecentUploadItem(
                        uriString = uriString.ifBlank { Uri.fromFile(File(localPath)).toString() },
                        displayName = obj.optString("displayName").ifBlank { "file" },
                        mimeType = obj.optString("mimeType"),
                        sizeBytes = obj.optLong("sizeBytes", 0L),
                        timestamp = obj.optLong("timestamp", 0L),
                        localPath = localPath
                    )
                )
                if (recentItems.size >= MAX_RECENT_ITEMS) break
            }
        }
    }

    private fun saveRecentToPrefsLocked(context: Context) {
        runCatching {
            val arr = JSONArray()
            for (item in recentItems) {
                if (item.localPath.isBlank()) continue
                arr.put(
                    JSONObject().apply {
                        put("uriString", item.uriString)
                        put("displayName", item.displayName)
                        put("mimeType", item.mimeType)
                        put("sizeBytes", item.sizeBytes)
                        put("timestamp", item.timestamp)
                        put("localPath", item.localPath)
                    }
                )
            }
            context.applicationContext
                .getSharedPreferences(PREFS_RECENT, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_RECENT_JSON, arr.toString())
                .apply()
        }
    }

    fun matchesAcceptSpec(mimeType: String, displayName: String, spec: AcceptSpec): Boolean {
        if (spec.acceptsAny) return true
        val lowerMime = mimeType.lowercase(Locale.US)
        val lowerName = displayName.lowercase(Locale.US)
        if (spec.mimeTypes.any { req ->
                req == "*/*" ||
                    req == lowerMime ||
                    (req.endsWith("/*") && lowerMime.startsWith(req.removeSuffix("*")))
            }
        ) {
            return true
        }
        return spec.extensions.any { ext -> lowerName.endsWith(ext) }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    /** Creates a `FileProvider`-backed capture URI in `cacheDir/camera_captures/` for external camera apps. */
    fun createCameraCaptureUri(context: Context, isVideo: Boolean): Uri {
        val dir = File(context.cacheDir, CAMERA_DIR).apply { mkdirs() }
        pruneOldEntries(dir)
        val ext = if (isVideo) ".mp4" else ".jpg"
        val prefix = if (isVideo) "vid_" else "img_"
        val file = File(dir, "$prefix${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}$ext")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Stages any chosen URI (Photo Picker, SAF OpenDocument, Camera FileProvider, clipboard image,
     * or recent upload) into `cacheDir/upload_staging/<token>/<cleanName>` and returns a `file://`
     * URI because GeckoView 133's `FilePrompt.getFile()` rejects `FileProvider` `content://` URIs
     * (they do not expose the `_data` column).
     */
    fun stageUriForGeckoUpload(context: Context, sourceUri: Uri): StagedUploadFile? {
        // Reuse an already-staged readable local file directly without copying again.
        if (sourceUri.scheme?.lowercase(Locale.US) == "file") {
            val existing = sourceUri.path?.let { File(it) }
            if (existing != null && existing.exists() && existing.isFile && existing.canRead() && existing.length() > 0L) {
                val stagingRoot = File(context.cacheDir, STAGING_DIR).canonicalPath
                if (runCatching { existing.canonicalPath.startsWith(stagingRoot) }.getOrDefault(false)) {
                    val mime = guessMimeType(existing.name, "")
                    return StagedUploadFile(
                        uri = Uri.fromFile(existing),
                        localPath = existing.absolutePath,
                        displayName = existing.name,
                        mimeType = mime,
                        sizeBytes = existing.length()
                    )
                }
            }
        }

        val (rawName, rawMime, _) = queryDisplayMeta(context, sourceUri)
        val resolvedMime = guessMimeType(rawName, rawMime)
        val safeName = sanitizeFileName(rawName, resolvedMime)

        return runCatching {
            val stagingRoot = File(context.cacheDir, STAGING_DIR).apply { mkdirs() }
            pruneOldEntries(stagingRoot)
            if (stagingRoot.usableSpace in 1L..MIN_FREE_BUFFER_BYTES) {
                Log.w(TAG, "Low cache storage while staging upload")
                return null
            }
            val tokenDir = File(stagingRoot, "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}")
            tokenDir.mkdirs()
            val target = File(tokenDir, safeName)

            val input = context.contentResolver.openInputStream(sourceUri)
            if (input == null) {
                tokenDir.deleteRecursively()
                return null
            }

            var totalBytes = 0L
            input.use { stream ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val read = stream.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > MAX_STAGED_FILE_BYTES) {
                            tokenDir.deleteRecursively()
                            Log.w(TAG, "Selected upload exceeds max staging cap")
                            return null
                        }
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }

            if (totalBytes <= 0L || !target.exists() || target.length() <= 0L) {
                tokenDir.deleteRecursively()
                return null
            }

            StagedUploadFile(
                uri = Uri.fromFile(target),
                localPath = target.absolutePath,
                displayName = safeName,
                mimeType = resolvedMime,
                sizeBytes = target.length()
            )
        }.onFailure { err ->
            Log.e(TAG, "Failed to stage upload URI", err)
        }.getOrNull()
    }

    fun queryDisplayMeta(context: Context, uri: Uri): Triple<String, String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "file" } ?: "file"
        var size = 0L
        val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx).ifBlank { name }
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                    }
                }
            }
        }
        return Triple(name, mime, size)
    }

    /** Returns an image URI from the system clipboard when present and allowed by [acceptSpec]. */
    fun findClipboardImageUri(context: Context, acceptSpec: AcceptSpec): Uri? {
        if (!acceptSpec.allowsImages && !acceptSpec.acceptsAny) return null
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            val clip = cm.primaryClip ?: return null
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                val mime = context.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
                if (mime.startsWith("image/")) return uri
            }
            null
        }.getOrNull()
    }

    internal fun guessMimeType(displayName: String, reportedMime: String): String {
        val cleanMime = reportedMime.trim().lowercase(Locale.US)
        if (cleanMime.isNotEmpty() && cleanMime != "application/octet-stream" && cleanMime != "*/*") {
            return cleanMime
        }
        val dotIdx = displayName.lastIndexOf('.')
        if (dotIdx >= 0 && dotIdx < displayName.lastIndex) {
            val ext = displayName.substring(dotIdx).lowercase(Locale.US)
            EXTENSION_MIME_MAP[ext]?.let { return it }
            runCatching {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.removePrefix("."))
            }.getOrNull()?.let { if (it.isNotBlank()) return it.lowercase(Locale.US) }
        }
        return cleanMime.ifBlank { "application/octet-stream" }
    }

    internal fun sanitizeFileName(raw: String, mimeType: String): String {
        val cleaned = raw
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_', '.')
            .take(80)
            .ifBlank { "upload" }
        val hasExtension = cleaned.contains('.') && cleaned.substringAfterLast('.').length in 1..10
        if (hasExtension) return cleaned
        val lowerMime = mimeType.lowercase(Locale.US)
        val extFromMap = MIME_EXTENSION_FALLBACK[lowerMime]
            ?: runCatching {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(lowerMime)?.let { ".$it" }
            }.getOrNull()
            .orEmpty()
        return cleaned + extFromMap
    }

    private fun pruneOldEntries(dir: File) {
        val cutoff = System.currentTimeMillis() - STAGING_TTL_MS
        dir.listFiles()?.forEach { entry ->
            if (entry.lastModified() < cutoff) {
                runCatching { entry.deleteRecursively() }
            }
        }
    }
}
