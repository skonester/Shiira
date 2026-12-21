package com.skonester.shiira.browser.browser.gecko

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import com.skonester.shiira.browser.browser.UrlUtils
import java.net.HttpURLConnection
import java.net.URL
import java.util.Collections
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Privacy-respecting favicon loader for GeckoView tabs:
 * - Resolves `moz-extension://` tabs directly from [ExtensionActionController.extensionIcons].
 * - Fetches `/favicon.ico` directly from the page's own origin (never sending browsing history
 *   to third-party favicon proxy APIs), decodes safely with a 64px ceiling, and caches only
 *   non-incognito icons in a small in-memory [LruCache].
 */
object GeckoFaviconFetcher {

    private const val MAX_ICON_PX = 128
    private const val MIN_CRISP_ICON_PX = 48
    private const val MAX_ICON_BYTES = 512 * 1024
    private const val CONNECT_TIMEOUT_MS = 3_500
    private const val READ_TIMEOUT_MS = 3_500

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val cache = object : LruCache<String, Bitmap>(64) {}
    private val inFlightOrigins = Collections.synchronizedSet(mutableSetOf<String>())
    private val failedOrigins = Collections.synchronizedSet(mutableSetOf<String>())

    fun fetchForPage(
        url: String,
        isIncognito: Boolean,
        tabId: String = "",
        onResult: (Bitmap) -> Unit
    ) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return

        if (UrlUtils.isExtensionUrl(cleanUrl)) {
            val basePrefix = runCatching {
                val u = Uri.parse(cleanUrl)
                val host = u.host?.takeIf { it.isNotBlank() } ?: return@runCatching null
                "moz-extension://$host"
            }.getOrNull() ?: return
            val extId = ExtensionManager.extensions.value.firstOrNull { ext ->
                val opts = ext.metaData?.optionsPageUrl.orEmpty()
                val base = ext.metaData?.baseUrl.orEmpty()
                opts.startsWith(basePrefix, ignoreCase = true) ||
                    base.startsWith(basePrefix, ignoreCase = true)
            }?.id
            val extBmp = extId?.let { ExtensionActionController.extensionIcons.value[it] }
            if (extBmp != null && !extBmp.isRecycled) {
                onResult(extBmp)
            }
            return
        }

        val parsed = runCatching { Uri.parse(cleanUrl) }.getOrNull() ?: return
        val scheme = parsed.scheme?.lowercase().orEmpty()
        val host = parsed.host?.lowercase().orEmpty()
        if ((scheme != "http" && scheme != "https") || host.isBlank()) return
        val portSuffix = if (parsed.port > 0) ":${parsed.port}" else ""
        val origin = "$scheme://$host$portSuffix"

        if (!isIncognito) {
            val cached = cache.get(origin)?.takeIf { !it.isRecycled }
                ?: com.skonester.shiira.browser.browser.FaviconCache.get(cleanUrl)?.takeIf { !it.isRecycled }
            if (cached != null && cached.width >= MIN_CRISP_ICON_PX) {
                onResult(cached)
                return
            }
            if (origin in failedOrigins) return
        }

        if (!inFlightOrigins.add(origin)) return

        scope.launch {
            try {
                val extracted = if (tabId.isNotBlank()) {
                    EngineCookieSyncBridge.extractPageIcons(
                        tabId = tabId,
                        targetUrl = cleanUrl,
                        isIncognito = isIncognito
                    )
                } else {
                    null
                }

                val highResCandidates = buildList {
                    extracted?.rasterUrls?.forEach { candidate ->
                        if (!candidate.endsWith(".ico", ignoreCase = true)) {
                            add(candidate)
                        }
                    }
                    add("$origin/apple-touch-icon.png")
                    add("$origin/apple-touch-icon-precomposed.png")
                }.distinct()

                var bestDirect: Bitmap? = null
                for (candidate in highResCandidates) {
                    val bmp = runCatching { downloadAndDecodeIcon(candidate) }.getOrNull() ?: continue
                    if (bestDirect == null || bmp.width > bestDirect.width) {
                        bestDirect = bmp
                    }
                    if (bmp.width >= MIN_CRISP_ICON_PX) {
                        break
                    }
                }

                var finalBitmap: Bitmap? = bestDirect?.takeIf { it.width >= MIN_CRISP_ICON_PX }

                if (finalBitmap == null && !isIncognito) {
                    val explicitNonSvg = extracted?.rasterUrls?.firstOrNull()
                    finalBitmap = com.skonester.shiira.browser.browser.FaviconCache.loadOrFetch(
                        url = cleanUrl,
                        explicitIconUrl = explicitNonSvg
                    )
                }

                if (finalBitmap == null) {
                    val fallbackCandidates = buildList {
                        extracted?.rasterUrls?.filter { it.endsWith(".ico", ignoreCase = true) }?.forEach { add(it) }
                        add("$origin/favicon.ico")
                    }.distinct()
                    for (candidate in fallbackCandidates) {
                        val bmp = runCatching { downloadAndDecodeIcon(candidate) }.getOrNull()
                        if (bmp != null && (bestDirect == null || bmp.width > bestDirect.width)) {
                            bestDirect = bmp
                            break
                        }
                    }
                    finalBitmap = bestDirect
                }

                if (finalBitmap != null && !finalBitmap.isRecycled) {
                    if (!isIncognito) {
                        cache.put(origin, finalBitmap)
                        com.skonester.shiira.browser.browser.FaviconCache.put(cleanUrl, finalBitmap)
                    }
                    withContext(Dispatchers.Main) {
                        onResult(finalBitmap)
                    }
                } else if (!isIncognito) {
                    failedOrigins.add(origin)
                }
            } catch (_: Throwable) {
                if (!isIncognito) {
                    failedOrigins.add(origin)
                }
            } finally {
                inFlightOrigins.remove(origin)
            }
        }
    }

    private fun downloadAndDecodeIcon(iconUrl: String): Bitmap? {
        val conn = (URL(iconUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.instanceFollowRedirects = true
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("Accept", "image/png,image/webp,image/x-icon,image/*;q=0.8")
            val code = conn.responseCode
            if (code !in 200..299) return null
            val bytes = conn.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_ICON_BYTES) return null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > MAX_ICON_PX * 2 ||
                bounds.outHeight / sampleSize > MAX_ICON_PX * 2
            ) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            if (decoded.width > MAX_ICON_PX || decoded.height > MAX_ICON_PX) {
                val scale = MAX_ICON_PX.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled !== decoded) decoded.recycle()
                scaled
            } else {
                decoded
            }
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    fun clearCache() {
        cache.evictAll()
        failedOrigins.clear()
    }
}
