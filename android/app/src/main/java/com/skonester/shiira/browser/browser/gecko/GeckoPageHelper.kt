package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Html
import androidx.annotation.VisibleForTesting
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.WebAppManifestInfo
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Provides feature parity for Mozilla GeckoView tabs:
 * - Reading Mode & Reading List offline article extraction
 * - PWA / Add to Home Screen manifest inspection
 * - Native GeckoView PDF-backed Android PrintManager printing (`GeckoSession.saveAsPdf()`)
 */
object GeckoPageHelper {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private const val MAX_HTML_CHARS = 512 * 1024
    private const val MAX_REDIRECTS = 4

    internal fun resolveCharsetFromContentType(contentType: String?): java.nio.charset.Charset {
        if (contentType.isNullOrBlank()) return Charsets.UTF_8
        val match = Regex("""charset\s*=\s*["']?([A-Za-z0-9._-]+)["']?""", RegexOption.IGNORE_CASE)
            .find(contentType)
            ?.groupValues
            ?.getOrNull(1)
            ?.trim()
        if (match.isNullOrBlank()) return Charsets.UTF_8
        return runCatching { java.nio.charset.Charset.forName(match) }.getOrDefault(Charsets.UTF_8)
    }

    internal fun readFullyUpTo(reader: java.io.Reader, maxChars: Int = MAX_HTML_CHARS): String {
        val sb = StringBuilder(minOf(maxChars, 16 * 1024))
        val chunk = CharArray(8192)
        while (sb.length < maxChars) {
            val remaining = maxChars - sb.length
            val read = reader.read(chunk, 0, minOf(chunk.size, remaining))
            if (read < 0) break
            if (read > 0) sb.append(chunk, 0, read)
        }
        return sb.toString()
    }

    internal fun extractManifestHrefFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val linkRegex = Regex("(?is)<link\\b([^>]*)>")
        val relManifestRegex = Regex("""(?is)\brel\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
        val hrefRegex = Regex("""(?is)\bhref\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""")
        for (match in linkRegex.findAll(html)) {
            val attrs = match.groupValues[1]
            val relMatch = relManifestRegex.find(attrs) ?: continue
            val relValue = (relMatch.groupValues[1].ifEmpty { relMatch.groupValues[2].ifEmpty { relMatch.groupValues[3] } })
                .lowercase()
                .split(Regex("\\s+"))
            if ("manifest" !in relValue) continue
            val hrefMatch = hrefRegex.find(attrs) ?: continue
            val rawHref = (hrefMatch.groupValues[1].ifEmpty { hrefMatch.groupValues[2].ifEmpty { hrefMatch.groupValues[3] } })
                .replace("&amp;", "&")
                .trim()
            if (rawHref.isNotBlank()) return rawHref
        }
        return null
    }

    internal fun extractReadableParagraphsFromHtml(
        html: String,
        fallbackTitle: String,
        decodeHtmlFn: (String) -> String = { raw ->
            raw.replace(Regex("(?is)<[^>]+>"), " ")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    ): Pair<String, List<String>> {
        val cleaned = html
            .replace(Regex("(?is)<(script|style|noscript|svg|nav|footer|header|aside)[^>]*>.*?</\\1>"), " ")
        val extractedTitle = Regex("(?is)<title[^>]*>(.*?)</title>")
            .find(html)
            ?.groupValues
            ?.getOrNull(1)
            ?.let(decodeHtmlFn)
            ?.takeIf { it.isNotBlank() }
            ?: fallbackTitle

        val blockRegex = Regex("(?is)<(h1|h2|h3|p|li|blockquote)[^>]*>(.*?)</\\1>")
        val paragraphs = blockRegex.findAll(cleaned)
            .map { decodeHtmlFn(it.groupValues[2]) }
            .filter { it.length >= 24 }
            .distinct()
            .take(80)
            .toList()
            .ifEmpty {
                val fallbackText = decodeHtmlFn(cleaned)
                if (fallbackText.isNotBlank()) listOf(fallbackText.take(2000)) else emptyList()
            }
        return extractedTitle to paragraphs
    }

    @VisibleForTesting
    internal fun isAllowedFetchUrl(url: String, httpsOnly: Boolean): Boolean {
        val trimmed = url.trim()
        return if (httpsOnly) {
            trimmed.startsWith("https://", ignoreCase = true)
        } else {
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
        }
    }

    private fun fetchHtmlSync(
        url: String,
        isDesktop: Boolean = false,
        userAgentOverride: String? = null,
        httpsOnly: Boolean = false
    ): String? {
        var currentUrl = url.trim()
        val ua = userAgentOverride?.takeIf { it.isNotBlank() }
            ?: GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktop)
        for (hop in 0..MAX_REDIRECTS) {
            if (!isAllowedFetchUrl(currentUrl, httpsOnly = httpsOnly)) {
                return null
            }
            val result = runCatching {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", ua)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                }
                try {
                    val code = conn.responseCode
                    if (code in 300..399) {
                        val loc = conn.getHeaderField("Location")?.trim()
                        if (!loc.isNullOrBlank()) {
                            return@runCatching Result.success(URL(URL(currentUrl), loc).toString() to null)
                        }
                        return@runCatching Result.success(null to null)
                    }
                    if (code !in 200..299) {
                        return@runCatching Result.success(null to null)
                    }
                    val charset = resolveCharsetFromContentType(conn.contentType)
                    val body = conn.inputStream.bufferedReader(charset).use { reader ->
                        readFullyUpTo(reader, MAX_HTML_CHARS)
                    }
                    Result.success(null to body)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull() ?: return null

            val (nextRedirect, body) = result.getOrNull() ?: return null
            if (body != null) return body
            if (nextRedirect != null && hop < MAX_REDIRECTS) {
                currentUrl = nextRedirect
            } else {
                return null
            }
        }
        return null
    }

    private fun decodeHtml(raw: String): String {
        return Html.fromHtml(raw, Html.FROM_HTML_MODE_LEGACY)
            .toString()
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun extractReadableArticle(
        tab: BrowserTab,
        settings: BrowserSettings = BrowserSettings(),
        onResult: (title: String, paragraphs: List<String>) -> Unit
    ) {
        val url = tab.url
        val isDesktop = tab.isDesktopSite
        val effectiveUa = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
        val fallbackTitle = tab.title.ifBlank { UrlUtils.extractDisplayHost(url) }
        ioScope.launch {
            val domHtml = runCatching {
                EngineCookieSyncBridge.captureDomSnapshot(tab.id, url, tab.isIncognito)
            }.getOrNull().orEmpty()
            val html = if (domHtml.isNotBlank()) {
                domHtml
            } else if (!tab.isIncognito) {
                fetchHtmlSync(
                    url = url,
                    isDesktop = isDesktop,
                    userAgentOverride = effectiveUa,
                    httpsOnly = settings.geckoHttpsOnlyMode
                ).orEmpty()
            } else {
                ""
            }
            val (extractedTitle, paragraphs) = extractReadableParagraphsFromHtml(
                html = html,
                fallbackTitle = fallbackTitle,
                decodeHtmlFn = ::decodeHtml
            )
            mainHandler.post { onResult(extractedTitle, paragraphs) }
        }
    }

    fun inspectWebAppManifest(
        tab: BrowserTab,
        settings: BrowserSettings = BrowserSettings(),
        onResult: (WebAppManifestInfo) -> Unit
    ) {
        val pageUrl = tab.url
        val isDesktop = tab.isDesktopSite
        val effectiveUa = GeckoSessionSettingsMapper.resolveEffectiveUserAgent(tab)
        val fallbackLabel = tab.title.ifBlank { UrlUtils.extractShortDomain(pageUrl).ifBlank { "Web shortcut" } }
        val fallback = WebAppManifestInfo(
            name = fallbackLabel,
            shortName = fallbackLabel.take(24),
            startUrl = pageUrl,
            iconBitmap = tab.favicon,
            hasManifest = false
        )
        ioScope.launch {
            val resolved = runCatching {
                val captured = EngineCookieSyncBridge.inspectWebManifest(tab.id, pageUrl, tab.isIncognito)
                if (captured != null) {
                    val fullName = captured.name.ifBlank { captured.shortName }.ifBlank { fallbackLabel }
                    val shortName = captured.shortName.ifBlank { fullName }.take(24)
                    return@runCatching WebAppManifestInfo(
                        name = fullName.take(30),
                        shortName = shortName,
                        startUrl = captured.startUrl.ifBlank { pageUrl },
                        iconBitmap = tab.favicon,
                        themeColor = captured.themeColor,
                        hasManifest = true
                    )
                }
                if (tab.isIncognito) {
                    // Never leak Incognito page URLs outside GeckoView via HttpURLConnection.
                    return@runCatching fallback
                }
                val html = EngineCookieSyncBridge.captureDomSnapshot(tab.id, pageUrl, isIncognito = false)
                    .orEmpty()
                    .ifBlank {
                        fetchHtmlSync(
                            url = pageUrl,
                            isDesktop = isDesktop,
                            userAgentOverride = effectiveUa,
                            httpsOnly = settings.geckoHttpsOnlyMode
                        ).orEmpty()
                    }
                val href = extractManifestHrefFromHtml(html) ?: return@runCatching fallback

                val manifestUrl = URL(URL(pageUrl), href).toString()
                val rawManifest = fetchHtmlSync(
                    url = manifestUrl,
                    isDesktop = isDesktop,
                    userAgentOverride = effectiveUa,
                    httpsOnly = settings.geckoHttpsOnlyMode
                ) ?: return@runCatching fallback
                val json = JSONObject(rawManifest)
                val fullName = json.optString("name").ifBlank { json.optString("short_name") }.ifBlank { fallbackLabel }
                val shortName = json.optString("short_name").ifBlank { fullName }.take(24)
                val startRaw = json.optString("start_url").ifBlank { pageUrl }
                val startUrl = runCatching { URL(URL(manifestUrl), startRaw).toString() }.getOrDefault(pageUrl)
                val themeColor = json.optString("theme_color").takeIf { it.isNotBlank() }
                WebAppManifestInfo(
                    name = fullName.take(30),
                    shortName = shortName,
                    startUrl = startUrl,
                    iconBitmap = tab.favicon,
                    themeColor = themeColor,
                    hasManifest = true
                )
            }.getOrDefault(fallback)

            mainHandler.post { onResult(resolved) }
        }
    }

    /**
     * Prints the active GeckoView tab natively using [org.mozilla.geckoview.GeckoSession.saveAsPdf]
     * streamed through Android's [PrintManager] without spawning any secondary engine.
     */
    fun printPage(
        context: Context,
        tab: BrowserTab,
        onError: (String) -> Unit
    ) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null || tab.isNewTab || tab.url.isBlank()) {
            onError(context.getString(R.string.snackbar_nothing_to_print))
            return
        }
        val session = GeckoSessionRegistry.getSession(tab.id)
        if (session == null || !session.isOpen) {
            onError(context.getString(R.string.snackbar_printing_unavailable))
            return
        }
        val jobName = tab.title.ifBlank { context.getString(R.string.app_name) }
        val pdfFileName = UrlUtils.sanitizeDownloadFileName("$jobName.pdf")

        mainHandler.post {
            runCatching {
                session.saveAsPdf().accept(
                    { pdfStream ->
                        if (pdfStream == null) {
                            mainHandler.post {
                                onError(context.getString(R.string.snackbar_printing_unavailable))
                            }
                            return@accept
                        }
                        ioScope.launch {
                            val tempPdf = runCatching {
                                val printDir = File(context.cacheDir, "gecko_print").apply { mkdirs() }
                                val outFile = File(printDir, "print_${System.currentTimeMillis()}.pdf")
                                pdfStream.use { input ->
                                    FileOutputStream(outFile).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                                outFile
                            }.getOrNull()

                            mainHandler.post {
                                if (tempPdf == null || !tempPdf.exists() || tempPdf.length() <= 0L) {
                                    runCatching { tempPdf?.delete() }
                                    onError(context.getString(R.string.snackbar_printing_unavailable))
                                    return@post
                                }
                                val adapter = object : PrintDocumentAdapter() {
                                    override fun onLayout(
                                        oldAttributes: PrintAttributes?,
                                        newAttributes: PrintAttributes,
                                        cancellationSignal: CancellationSignal?,
                                        callback: LayoutResultCallback,
                                        extras: Bundle?
                                    ) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback.onLayoutCancelled()
                                            return
                                        }
                                        val info = PrintDocumentInfo.Builder(pdfFileName)
                                            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                                            .build()
                                        callback.onLayoutFinished(info, true)
                                    }

                                    override fun onWrite(
                                        pages: Array<out PageRange>,
                                        destination: ParcelFileDescriptor,
                                        cancellationSignal: CancellationSignal?,
                                        callback: WriteResultCallback
                                    ) {
                                        if (cancellationSignal?.isCanceled == true) {
                                            callback.onWriteCancelled()
                                            return
                                        }
                                        runCatching {
                                            FileInputStream(tempPdf).use { input ->
                                                FileOutputStream(destination.fileDescriptor).use { output ->
                                                    input.copyTo(output)
                                                }
                                            }
                                            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                                        }.onFailure { err ->
                                            callback.onWriteFailed(err.message ?: "Unable to write print PDF")
                                        }
                                    }

                                    override fun onFinish() {
                                        runCatching { tempPdf.delete() }
                                    }
                                }
                                runCatching {
                                    printManager.print(
                                        jobName,
                                        adapter,
                                        PrintAttributes.Builder().build()
                                    )
                                }.onFailure {
                                    runCatching { tempPdf.delete() }
                                    onError(context.getString(R.string.snackbar_printing_unavailable))
                                }
                            }
                        }
                    },
                    { _ ->
                        mainHandler.post {
                            onError(context.getString(R.string.snackbar_printing_unavailable))
                        }
                    }
                )
            }.onFailure {
                onError(context.getString(R.string.snackbar_printing_unavailable))
            }
        }
    }

    /**
     * Quick heuristic for whether a URL looks like a readable article/blog/wiki page suitable for
     * offering the "Simplified view" Reading Mode banner.
     */
    fun isLikelyReadableArticleUrl(url: String): Boolean {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return false
        }
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path.orEmpty()
        if (host.isBlank() || path.length < 8) return false
        if (host.contains("google.") && (path.startsWith("/search") || path == "/")) return false
        if (host.contains("youtube.") || host.contains("instagram.") || host.contains("whatsapp.")) return false
        val segments = path.split('/').filter { it.isNotBlank() }
        return segments.size >= 2 || path.contains('-') || host.contains("wikipedia.org") || host.contains("medium.com")
    }
}
