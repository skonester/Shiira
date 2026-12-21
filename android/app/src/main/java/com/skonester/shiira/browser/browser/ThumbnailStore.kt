package com.skonester.shiira.browser.browser

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.util.LruCache
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/**
 * 3-tier atomic persistent preview store for browser tabs (normal tabs only; Incognito is never written to disk).
 *
 * 1. **In-memory LRU (`LruCache`)** — instant zero-flicker reads across Tab Switcher, Quick Tabs sidebar, and swipe peeks.
 * 2. **Primary tab snapshot (`filesDir/tab_thumbs/<tabId>.jpg`)** — written atomically via `.tmp` → `renameTo` to prevent corrupt 0-byte files.
 * 3. **Backup & site-level fallback (`filesDir/tab_thumbs_backup/`)**:
 *    - `tab_<tabId>.jpg` — mirror copy that auto-heals primary if a file goes missing or gets damaged.
 *    - `url_<sha256>.jpg` — last good preview for the exact normalized URL (so Undo-closed, restored, and duplicate tabs always keep a real preview).
 *    - `host_<sha256>.jpg` — last good preview for the domain (so even brand-new tabs on a visited site show a real preview immediately while loading).
 */
class ThumbnailStore(private val context: Context) {

    private val primaryDir: File
        get() = File(context.applicationContext.filesDir, PRIMARY_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private val backupDir: File
        get() = File(context.applicationContext.filesDir, BACKUP_DIR_NAME).apply {
            if (!exists()) mkdirs()
        }

    private fun primaryFile(tabId: String): File = File(primaryDir, "${safeFileKey(tabId)}.jpg")

    private fun backupTabFile(tabId: String): File = File(backupDir, "tab_${safeFileKey(tabId)}.jpg")

    private fun backupUrlFile(url: String): File? {
        val normalized = normalizeUrlKey(url) ?: return null
        return File(backupDir, "url_${sha256Short(normalized)}.jpg")
    }

    private fun backupHostFile(url: String): File? {
        val host = extractHostKey(url) ?: return null
        return File(backupDir, "host_${sha256Short(host)}.jpg")
    }

    /**
     * Atomically saves a validated non-blank tab snapshot to primary storage, tab mirror backup,
     * and (for real http/https URLs) URL-level and host-level fallback caches.
     */
    fun save(tabId: String, bitmap: Bitmap, url: String = "") {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return
        if (!hasMeaningfulContent(bitmap)) return

        val safeTabKey = safeFileKey(tabId)
        synchronized(ioLock) {
            putMemory(memoryKeyTab(safeTabKey), bitmap)
            writeAtomicJpeg(primaryFile(tabId), bitmap)
            writeAtomicJpeg(backupTabFile(tabId), bitmap)

            if (url.isNotBlank()) {
                backupUrlFile(url)?.let { urlFile ->
                    writeAtomicJpeg(urlFile, bitmap)
                    putMemory(memoryKeyFile(urlFile), bitmap)
                }
                backupHostFile(url)?.let { hostFile ->
                    writeAtomicJpeg(hostFile, bitmap)
                    putMemory(memoryKeyFile(hostFile), bitmap)
                }
            }
            trimBackupDirIfNeeded()
        }
    }

    /** Loads the exact primary snapshot (falling back to the tab mirror backup if primary was lost). */
    fun load(tabId: String): Bitmap? = loadWithFallback(tabId = tabId, url = "")

    /**
     * Resolves the best available preview bitmap without ever returning a corrupt image:
     * RAM cache → exact tab file → mirror backup (auto-heals primary) → URL backup → host backup.
     */
    fun loadWithFallback(tabId: String, url: String): Bitmap? {
        val safeTabKey = safeFileKey(tabId)
        memoryCache.get(memoryKeyTab(safeTabKey))?.takeIf { !it.isRecycled }?.let { return it }

        synchronized(ioLock) {
            val primary = primaryFile(tabId)
            decodeScaled(primary)?.let { bmp ->
                putMemory(memoryKeyTab(safeTabKey), bmp)
                return bmp
            }

            val mirror = backupTabFile(tabId)
            decodeScaled(mirror)?.let { bmp ->
                // Auto-heal missing/damaged primary copy from mirror backup.
                runCatching { mirror.copyTo(primary, overwrite = true) }
                putMemory(memoryKeyTab(safeTabKey), bmp)
                return bmp
            }

            if (url.isNotBlank()) {
                backupUrlFile(url)?.let { urlFile ->
                    memoryCache.get(memoryKeyFile(urlFile))?.takeIf { !it.isRecycled }?.let { cached ->
                        putMemory(memoryKeyTab(safeTabKey), cached)
                        return cached
                    }
                    decodeScaled(urlFile)?.let { bmp ->
                        putMemory(memoryKeyFile(urlFile), bmp)
                        putMemory(memoryKeyTab(safeTabKey), bmp)
                        return bmp
                    }
                }

                backupHostFile(url)?.let { hostFile ->
                    memoryCache.get(memoryKeyFile(hostFile))?.takeIf { !it.isRecycled }?.let { cached ->
                        return cached
                    }
                    decodeScaled(hostFile)?.let { bmp ->
                        putMemory(memoryKeyFile(hostFile), bmp)
                        return bmp
                    }
                }
            }
        }
        return null
    }

    /**
     * Removes the primary active-tab file when a tab is closed while retaining the mirror/URL/host
     * fallback copies (bounded by LRU caps) so Undo, Restore, or reopening the site keeps its preview.
     */
    fun deletePrimaryKeepBackup(tabId: String) {
        val safeTabKey = safeFileKey(tabId)
        synchronized(ioLock) {
            memoryCache.remove(memoryKeyTab(safeTabKey))
            runCatching { primaryFile(tabId).delete() }
            // Touch backup timestamp so a just-closed tab stays hot for Undo/reopen.
            runCatching {
                val mirror = backupTabFile(tabId)
                if (mirror.exists()) mirror.setLastModified(System.currentTimeMillis())
            }
        }
    }

    fun delete(tabId: String) {
        val safeTabKey = safeFileKey(tabId)
        synchronized(ioLock) {
            memoryCache.remove(memoryKeyTab(safeTabKey))
            runCatching { primaryFile(tabId).delete() }
            runCatching { backupTabFile(tabId).delete() }
        }
    }

    /** Drops orphan primary files not in [keep] and trims backup files within LRU bounds. */
    fun prune(keep: Set<String>) {
        val safeKeep = keep.map { safeFileKey(it) }.toSet()
        synchronized(ioLock) {
            runCatching {
                primaryDir.listFiles()?.forEach { file ->
                    if (file.extension == "tmp" || file.nameWithoutExtension !in safeKeep) {
                        file.delete()
                    }
                }
            }
            trimBackupDirIfNeeded(protectedTabKeys = safeKeep)
        }
    }

    private fun trimBackupDirIfNeeded(protectedTabKeys: Set<String> = emptySet()) {
        runCatching {
            val all = backupDir.listFiles() ?: return@runCatching
            all.filter { it.extension == "tmp" }.forEach { it.delete() }

            val tabFiles = all.filter { it.name.startsWith("tab_") && it.extension == "jpg" }
            if (tabFiles.size > MAX_TAB_BACKUPS) {
                tabFiles
                    .filter { it.nameWithoutExtension.removePrefix("tab_") !in protectedTabKeys }
                    .sortedBy { it.lastModified() }
                    .take((tabFiles.size - MAX_TAB_BACKUPS).coerceAtLeast(0))
                    .forEach { file ->
                        memoryCache.remove(memoryKeyFile(file))
                        file.delete()
                    }
            }

            val urlFiles = all.filter { it.name.startsWith("url_") && it.extension == "jpg" }
            if (urlFiles.size > MAX_URL_BACKUPS) {
                urlFiles.sortedBy { it.lastModified() }
                    .take(urlFiles.size - MAX_URL_BACKUPS)
                    .forEach { file ->
                        memoryCache.remove(memoryKeyFile(file))
                        file.delete()
                    }
            }

            val hostFiles = all.filter { it.name.startsWith("host_") && it.extension == "jpg" }
            if (hostFiles.size > MAX_HOST_BACKUPS) {
                hostFiles.sortedBy { it.lastModified() }
                    .take(hostFiles.size - MAX_HOST_BACKUPS)
                    .forEach { file ->
                        memoryCache.remove(memoryKeyFile(file))
                        file.delete()
                    }
            }
        }
    }

    companion object {
        private const val PRIMARY_DIR_NAME = "tab_thumbs"
        private const val BACKUP_DIR_NAME = "tab_thumbs_backup"
        private const val MAX_THUMB_EDGE_PX = 720
        private const val MAX_TAB_BACKUPS = 60
        private const val MAX_URL_BACKUPS = 60
        private const val MAX_HOST_BACKUPS = 40
        private const val MAX_MEMORY_BYTES = 8 * 1024 * 1024 // ~8 MB cap for RGB_565 previews

        private val ioLock = Any()

        private val memoryCache = object : LruCache<String, Bitmap>(MAX_MEMORY_BYTES) {
            override fun sizeOf(key: String, value: Bitmap): Int =
                if (value.isRecycled) 0 else value.byteCount.coerceAtLeast(1)
        }

        private fun memoryKeyTab(safeTabKey: String): String = "t:$safeTabKey"
        private fun memoryKeyFile(file: File): String = "f:${file.name}"

        private fun putMemory(key: String, bitmap: Bitmap) {
            if (!bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
                memoryCache.put(key, bitmap)
            }
        }

        /** Quick in-memory lookup suitable for synchronous Compose initial state without disk I/O. */
        fun peekMemory(tabId: String): Bitmap? =
            memoryCache.get(memoryKeyTab(safeFileKey(tabId)))?.takeIf { !it.isRecycled }

        /** Convenience static lookup with full fallback chain for Composables on Dispatchers.IO. */
        fun loadWithFallback(context: Context, tabId: String, url: String): Bitmap? =
            ThumbnailStore(context.applicationContext).loadWithFallback(tabId, url)

        /** Synchronously deletes every primary and backup tab preview from disk and RAM. */
        fun clearAllSync(context: Context) {
            synchronized(ioLock) {
                memoryCache.evictAll()
                val appFiles = context.applicationContext.filesDir
                listOf(PRIMARY_DIR_NAME, BACKUP_DIR_NAME).forEach { dirName ->
                    runCatching {
                        val dir = File(appFiles, dirName)
                        if (dir.exists()) {
                            dir.listFiles()?.forEach { it.delete() }
                        }
                    }
                }
            }
        }

        /**
         * Fast 9x9 grid variance check (81 samples) to reject completely blank, uninitialized,
         * or fully transparent GPU capture frames so they never overwrite a valid preview.
         */
        fun hasMeaningfulContent(bitmap: Bitmap): Boolean {
            if (bitmap.isRecycled || bitmap.width < 4 || bitmap.height < 4) return false
            return runCatching {
                val steps = 9
                val firstX = (bitmap.width - 1) / 2
                val firstY = (bitmap.height - 1) / 2
                val reference = bitmap.getPixel(firstX, firstY)
                var hasOpaquePixel = Color.alpha(reference) > 12
                var differsFromRef = false
                for (row in 0 until steps) {
                    val y = ((row.toFloat() / (steps - 1)) * (bitmap.height - 1)).toInt()
                    for (col in 0 until steps) {
                        val x = ((col.toFloat() / (steps - 1)) * (bitmap.width - 1)).toInt()
                        val pixel = bitmap.getPixel(x, y)
                        if (Color.alpha(pixel) > 12) hasOpaquePixel = true
                        if (pixel != reference) {
                            val dr = kotlin.math.abs(Color.red(pixel) - Color.red(reference))
                            val dg = kotlin.math.abs(Color.green(pixel) - Color.green(reference))
                            val db = kotlin.math.abs(Color.blue(pixel) - Color.blue(reference))
                            if (dr + dg + db >= 10) {
                                differsFromRef = true
                                break
                            }
                        }
                    }
                    if (differsFromRef && hasOpaquePixel) break
                }
                hasOpaquePixel && differsFromRef
            }.getOrDefault(true)
        }

        private fun writeAtomicJpeg(target: File, bitmap: Bitmap) {
            runCatching {
                val parent = target.parentFile ?: return@runCatching
                if (!parent.exists()) parent.mkdirs()
                val tmp = File(parent, "${target.nameWithoutExtension}.${System.nanoTime()}.tmp")
                tmp.outputStream().use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
                    out.flush()
                }
                if (tmp.length() > 0L) {
                    if (!tmp.renameTo(target)) {
                        tmp.copyTo(target, overwrite = true)
                        tmp.delete()
                    }
                } else {
                    tmp.delete()
                }
            }
        }

        private fun decodeScaled(file: File): Bitmap? = runCatching {
            if (!file.exists() || file.length() <= 64L) return@runCatching null
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > MAX_THUMB_EDGE_PX ||
                boundsOpts.outHeight / sampleSize > MAX_THUMB_EDGE_PX
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
        }.getOrNull()

        private fun safeFileKey(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80).ifBlank { "tab" }

        private fun normalizeUrlKey(url: String): String? {
            val trimmed = url.trim()
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return null
            }
            return runCatching {
                val uri = Uri.parse(trimmed)
                val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.")?.takeIf { it.isNotBlank() }
                    ?: return@runCatching null
                val path = (uri.encodedPath ?: "").trimEnd('/')
                val query = uri.encodedQuery?.takeIf { it.isNotBlank() && it.length <= 120 }
                buildString {
                    append(host)
                    append(path)
                    if (query != null) append('?').append(query)
                }
            }.getOrNull()
        }

        private fun extractHostKey(url: String): String? {
            val trimmed = url.trim()
            if (!trimmed.startsWith("http://", ignoreCase = true) &&
                !trimmed.startsWith("https://", ignoreCase = true)
            ) {
                return null
            }
            return runCatching {
                Uri.parse(trimmed).host
                    ?.lowercase(Locale.ROOT)
                    ?.removePrefix("www.")
                    ?.takeIf { it.isNotBlank() }
            }.getOrNull()
        }

        private fun sha256Short(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return buildString(16) {
                for (i in 0 until 8) {
                    append(String.format(Locale.ROOT, "%02x", digest[i]))
                }
            }
        }
    }
}
