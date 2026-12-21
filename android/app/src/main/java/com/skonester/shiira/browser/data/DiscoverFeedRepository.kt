package com.skonester.shiira.browser.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import android.util.Xml
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

enum class DiscoverCategory(val label: String) {
    TOP("Top Stories")
}

data class DiscoverArticle(
    val id: String,
    val title: String,
    val description: String,
    val url: String,
    val source: String,
    val publishedAtMs: Long,
    val relativeTime: String,
    val imageUrl: String?,
    val category: DiscoverCategory
)

data class DiscoverFeedState(
    val selectedCategory: DiscoverCategory = DiscoverCategory.TOP,
    val articles: List<DiscoverArticle> = emptyList(),
    val isLoading: Boolean = false,
    val isRefreshingMore: Boolean = false,
    val errorMessage: String? = null,
    val lastUpdatedMs: Long = 0L,
    val refreshScrollNonce: Int = 0
)

/**
 * Lightweight, privacy-safe, daily-cached RSS/Atom news loader for the Home Discover section.
 *
 * Key device-load safeguards:
 * 1. Disk-first cache (`discover_feed_cache_v2.json`) with a 24-hour daily TTL per category.
 * 2. Zero background or periodic polling — fetching occurs ONLY when the user scrolls to Discover
 *    (and today's cache is missing/expired) OR explicitly triggers "Pull More to refresh".
 * 3. Strict 5s timeouts, 450 KB feed byte cap, and max 10 displayed articles per batch.
 */
class DiscoverFeedRepository(private val context: Context) {

    private val fetchMutex = Mutex()
    private val cacheFile: File by lazy {
        File(context.filesDir, "discover_feed_cache_v2.json")
    }

    private data class CategoryCacheEntry(
        val fetchedAtMs: Long,
        val batchOffset: Int,
        val articles: List<DiscoverArticle>
    )

    private val memoryCache = mutableMapOf<DiscoverCategory, CategoryCacheEntry>()

    suspend fun getCachedArticles(category: DiscoverCategory): Pair<List<DiscoverArticle>, Long> =
        withContext(Dispatchers.IO) {
            fetchMutex.withLock {
                ensureDiskLoadedLocked()
                val entry = memoryCache[category]
                if (entry != null) {
                    entry.articles to entry.fetchedAtMs
                } else {
                    emptyList<DiscoverArticle>() to 0L
                }
            }
        }

    suspend fun loadFeed(
        category: DiscoverCategory,
        forceRefresh: Boolean
    ): Result<Pair<List<DiscoverArticle>, Long>> = withContext(Dispatchers.IO) {
        fetchMutex.withLock {
            ensureDiskLoadedLocked()
            val now = System.currentTimeMillis()
            val existing = memoryCache[category]

            if (!forceRefresh &&
                existing != null &&
                existing.articles.isNotEmpty() &&
                (now - existing.fetchedAtMs) < DAILY_CACHE_TTL_MS
            ) {
                return@withContext Result.success(existing.articles to existing.fetchedAtMs)
            }

            val nextBatch = if (forceRefresh && existing != null) {
                existing.batchOffset + 1
            } else {
                existing?.batchOffset ?: 0
            }

            val feeds = feedUrlsFor(category)
            val rotatedFeeds = rotateList(feeds, nextBatch)

            val parsedPool = mutableListOf<DiscoverArticle>()
            val seenKeys = HashSet<String>()
            val seenUrls = HashSet<String>()

            for (feedSpec in rotatedFeeds) {
                val items = runCatching {
                    fetchAndParseFeed(feedSpec.url, feedSpec.fallbackSource, category)
                }.getOrDefault(emptyList())

                for (item in items) {
                    val normKey = normalizeHeadlineKey(item.title)
                    val normUrl = item.url.trim()
                    if (seenKeys.add(normKey) && seenUrls.add(normUrl)) {
                        parsedPool.add(item)
                    }
                }
                if (parsedPool.size >= MAX_POOL_ITEMS) break
            }

            if (parsedPool.isEmpty()) {
                if (existing != null && existing.articles.isNotEmpty()) {
                    return@withContext Result.success(existing.articles to existing.fetchedAtMs)
                }
                return@withContext Result.failure(IllegalStateException("Unable to load daily stories right now."))
            }

            val prevIds = existing?.articles?.map { it.url }?.toSet().orEmpty()
            val freshFirst = if (forceRefresh && prevIds.isNotEmpty()) {
                val unseen = parsedPool.filter { it.url !in prevIds }
                val seen = parsedPool.filter { it.url in prevIds }
                (unseen + seen)
            } else {
                parsedPool
            }

            val finalBatch = freshFirst.take(MAX_VISIBLE_ARTICLES)
            val updatedAt = System.currentTimeMillis()
            memoryCache[category] = CategoryCacheEntry(
                fetchedAtMs = updatedAt,
                batchOffset = nextBatch,
                articles = finalBatch
            )
            saveDiskCacheLocked()
            Result.success(finalBatch to updatedAt)
        }
    }

    private fun ensureDiskLoadedLocked() {
        if (memoryCache.isNotEmpty() || !cacheFile.exists()) return
        runCatching {
            val raw = cacheFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return
            val root = JSONObject(raw)
            DiscoverCategory.entries.forEach { cat ->
                val catObj = root.optJSONObject(cat.name) ?: return@forEach
                val fetchedAt = catObj.optLong("fetchedAtMs", 0L)
                val batchOffset = catObj.optInt("batchOffset", 0)
                val arr = catObj.optJSONArray("articles") ?: JSONArray()
                val list = ArrayList<DiscoverArticle>(arr.length())
                val seenIds = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val title = o.optString("title").trim()
                    val url = o.optString("url").trim()
                    if (title.isBlank() || !isSafeHttpUrl(url)) continue
                    val rawId = o.optString("id").ifBlank { "${cat.name}_${stableIdHash(url)}" }
                    if (!seenIds.add(rawId)) continue
                    val publishedAt = o.optLong("publishedAtMs", fetchedAt)
                    list.add(
                        DiscoverArticle(
                            id = rawId,
                            title = title,
                            description = o.optString("description").trim(),
                            url = url,
                            source = o.optString("source").ifBlank { hostDisplayName(url) },
                            publishedAtMs = publishedAt,
                            relativeTime = formatRelativeTime(publishedAt),
                            imageUrl = o.optString("imageUrl").takeIf { isSafeHttpUrl(it) },
                            category = cat
                        )
                    )
                }
                if (list.isNotEmpty()) {
                    memoryCache[cat] = CategoryCacheEntry(
                        fetchedAtMs = fetchedAt,
                        batchOffset = batchOffset,
                        articles = list
                    )
                }
            }
        }
    }

    private fun saveDiskCacheLocked() {
        runCatching {
            val root = JSONObject()
            memoryCache.forEach { (cat, entry) ->
                val arr = JSONArray()
                entry.articles.forEach { article ->
                    arr.put(
                        JSONObject().apply {
                            put("id", article.id)
                            put("title", article.title)
                            if (article.description.isNotBlank()) {
                                put("description", article.description)
                            }
                            put("url", article.url)
                            put("source", article.source)
                            put("publishedAtMs", article.publishedAtMs)
                            if (!article.imageUrl.isNullOrBlank()) {
                                put("imageUrl", article.imageUrl)
                            }
                        }
                    )
                }
                root.put(
                    cat.name,
                    JSONObject().apply {
                        put("fetchedAtMs", entry.fetchedAtMs)
                        put("batchOffset", entry.batchOffset)
                        put("articles", arr)
                    }
                )
            }
            cacheFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private data class FeedSpec(val url: String, val fallbackSource: String)

    private fun feedUrlsFor(category: DiscoverCategory): List<FeedSpec> = when (category) {
        DiscoverCategory.TOP -> listOf(
            FeedSpec("https://feeds.bbci.co.uk/news/rss.xml", "BBC News"),
            FeedSpec("https://timesofindia.indiatimes.com/rssfeedstopstories.cms", "Times of India"),
            FeedSpec("https://feeds.feedburner.com/ndtvnews-top-stories", "NDTV"),
            FeedSpec("https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en", "Google News")
        )
    }

    private fun <T> rotateList(items: List<T>, offset: Int): List<T> {
        if (items.size <= 1) return items
        val shift = ((offset % items.size) + items.size) % items.size
        if (shift == 0) return items
        return items.drop(shift) + items.take(shift)
    }

    private fun fetchAndParseFeed(
        feedUrl: String,
        fallbackSource: String,
        category: DiscoverCategory
    ): List<DiscoverArticle> {
        var currentUrl = feedUrl
        var redirects = 0
        while (redirects <= 2) {
            val parsed = URL(currentUrl)
            val conn = (parsed.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml;q=0.9")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    val loc = conn.getHeaderField("Location")?.trim().orEmpty()
                    if (loc.isBlank() || redirects >= 2) return emptyList()
                    val resolved = URL(parsed, loc).toString()
                    if (!isSafeHttpUrl(resolved)) return emptyList()
                    currentUrl = resolved
                    redirects++
                    continue
                }
                if (code !in 200..299) return emptyList()
                val bytes = readBoundedBytes(conn.inputStream, MAX_FEED_BYTES) ?: return emptyList()
                return parseRssOrAtomXml(bytes, fallbackSource, category)
            } finally {
                conn.disconnect()
            }
        }
        return emptyList()
    }

    private fun parseRssOrAtomXml(
        bytes: ByteArray,
        fallbackSource: String,
        category: DiscoverCategory
    ): List<DiscoverArticle> {
        val articles = ArrayList<DiscoverArticle>(MAX_POOL_ITEMS)
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")

        var inEntry = false
        var channelTitle = ""
        var inChannelHeader = false

        var title = ""
        var link = ""
        var pubDateRaw = ""
        var sourceName = ""
        var imageUrl: String? = null
        var descriptionRaw = ""

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.orEmpty().lowercase(Locale.ROOT)
                    when {
                        tag == "channel" || tag == "feed" -> {
                            inChannelHeader = true
                        }
                        tag == "item" || tag == "entry" -> {
                            inEntry = true
                            inChannelHeader = false
                            title = ""
                            link = ""
                            pubDateRaw = ""
                            sourceName = ""
                            imageUrl = null
                            descriptionRaw = ""
                        }
                        inChannelHeader && tag == "title" -> {
                            channelTitle = cleanXmlText(safeNextText(parser))
                        }
                        inEntry -> when (tag) {
                            "title" -> title = cleanXmlText(safeNextText(parser))
                            "link" -> {
                                val href = parser.getAttributeValue(null, "href")?.trim().orEmpty()
                                val text = safeNextText(parser).trim()
                                val candidate = href.ifBlank { text }
                                if (isSafeHttpUrl(candidate)) {
                                    link = candidate
                                }
                            }
                            "pubdate", "published", "updated", "dc:date" -> {
                                val raw = safeNextText(parser).trim()
                                if (raw.isNotBlank()) pubDateRaw = raw
                            }
                            "source" -> {
                                val s = cleanXmlText(safeNextText(parser))
                                if (s.isNotBlank()) sourceName = s
                            }
                            "media:content", "media:thumbnail", "thumbnail" -> {
                                val candidate = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                                if (isSafeHttpUrl(candidate)) {
                                    val width = parser.getAttributeValue(null, "width")?.toIntOrNull() ?: 0
                                    // Prefer larger thumbnail if multiple media tags appear.
                                    if (imageUrl == null || width >= 480) {
                                        imageUrl = upgradeHttps(candidate)
                                    }
                                }
                            }
                            "enclosure" -> {
                                val type = parser.getAttributeValue(null, "type").orEmpty().lowercase(Locale.ROOT)
                                val candidate = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                                if (imageUrl == null &&
                                    (type.startsWith("image/") || candidate.looksLikeImageUrl()) &&
                                    isSafeHttpUrl(candidate)
                                ) {
                                    imageUrl = upgradeHttps(candidate)
                                }
                            }
                            "description", "summary", "content", "content:encoded" -> {
                                val raw = safeNextText(parser)
                                if (raw.isNotBlank() && (descriptionRaw.isBlank() || tag == "description" || tag == "summary")) {
                                    descriptionRaw = raw
                                }
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    val tag = parser.name.orEmpty().lowercase(Locale.ROOT)
                    if (inEntry && (tag == "item" || tag == "entry")) {
                        inEntry = false
                        val finalLink = link.trim()
                        val rawTitle = title.trim()
                        if (rawTitle.isNotBlank() && isSafeHttpUrl(finalLink)) {
                            val resolvedSource = sourceName.ifBlank {
                                val dashIdx = rawTitle.lastIndexOf(" - ")
                                if (dashIdx in 12 until rawTitle.length - 2) {
                                    rawTitle.substring(dashIdx + 3).trim()
                                } else {
                                    channelTitle.takeIf { it.isNotBlank() && it.length <= 28 } ?: fallbackSource
                                }
                            }
                            val cleanedTitle = cleanHeadlineSourceSuffix(rawTitle, resolvedSource)
                            val cleanedDesc = cleanDescriptionText(descriptionRaw, cleanedTitle)
                            val thumb = imageUrl ?: extractImageFromHtml(descriptionRaw)
                            val publishedMs = parseDateMs(pubDateRaw) ?: System.currentTimeMillis()
                            articles.add(
                                DiscoverArticle(
                                    id = "${category.name}_${stableIdHash(finalLink)}",
                                    title = cleanedTitle,
                                    description = cleanedDesc,
                                    url = finalLink,
                                    source = resolvedSource.ifBlank { fallbackSource },
                                    publishedAtMs = publishedMs,
                                    relativeTime = formatRelativeTime(publishedMs),
                                    imageUrl = thumb,
                                    category = category
                                )
                            )
                            if (articles.size >= MAX_POOL_ITEMS) break
                        }
                    }
                }
            }
            eventType = parser.next()
        }
        return articles
    }

    private fun safeNextText(parser: XmlPullParser): String = runCatching {
        if (parser.next() == XmlPullParser.TEXT) {
            val result = parser.text.orEmpty()
            parser.nextTag()
            result
        } else {
            ""
        }
    }.getOrDefault("")

    private fun cleanXmlText(raw: String): String {
        if (raw.isBlank()) return ""
        val decoded = HtmlCompat.fromHtml(raw, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
        return decoded.replace(Regex("\\s+"), " ").trim()
    }

    private fun cleanDescriptionText(rawHtml: String, title: String): String {
        if (rawHtml.isBlank()) return ""
        // Remove anchor tags/image tags that only duplicate headlines in aggregator feeds
        val stripped = rawHtml.replace(Regex("<img[^>]*>", RegexOption.IGNORE_CASE), " ")
        val text = cleanXmlText(stripped)
            .replace("\uFFFC", "")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.length < 18) return ""
        val normText = normalizeHeadlineKey(text)
        val normTitle = normalizeHeadlineKey(title)
        if (normTitle.isNotEmpty() && normText.startsWith(normTitle.take(24))) return ""
        return if (text.length <= 180) text else {
            val cut = text.take(180)
            val space = cut.lastIndexOf(' ')
            (if (space > 110) cut.take(space) else cut).trimEnd(',', '.', ';', ':') + "…"
        }
    }

    private fun cleanHeadlineSourceSuffix(title: String, source: String): String {
        val suffix = " - $source"
        return if (source.isNotBlank() && title.endsWith(suffix, ignoreCase = true) && title.length > suffix.length + 10) {
            title.dropLast(suffix.length).trim()
        } else {
            title
        }
    }

    private fun extractImageFromHtml(html: String): String? {
        if (html.isBlank()) return null
        val match = IMG_SRC_REGEX.find(html) ?: return null
        val candidate = match.groupValues.getOrNull(1)?.trim().orEmpty()
        return if (isSafeHttpUrl(candidate)) upgradeHttps(candidate) else null
    }

    private fun parseDateMs(raw: String): Long? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim()
        for (pattern in DATE_PATTERNS) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = true
                }
                fmt.parse(trimmed)?.time?.let { return it }
            }
        }
        return null
    }

    private fun readBoundedBytes(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        stream.use { input ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buf)
                if (read < 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
            return out.toByteArray().takeIf { it.isNotEmpty() }
        }
    }

    private fun normalizeHeadlineKey(title: String): String =
        title.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]"), "").take(48)

    private fun isSafeHttpUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val trimmed = url.trim()
        return trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    private fun upgradeHttps(url: String): String =
        if (url.startsWith("http://", ignoreCase = true)) {
            "https://" + url.substring(7)
        } else {
            url
        }

    private fun String.looksLikeImageUrl(): Boolean {
        val lower = lowercase(Locale.ROOT)
        return lower.contains(".jpg") ||
            lower.contains(".jpeg") ||
            lower.contains(".png") ||
            lower.contains(".webp")
    }

    private fun hostDisplayName(url: String): String = runCatching {
        Uri.parse(url).host.orEmpty().removePrefix("www.")
    }.getOrDefault("News")

    private fun stableIdHash(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(10).joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val DAILY_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_VISIBLE_ARTICLES = 10
        private const val MAX_POOL_ITEMS = 24
        private const val MAX_FEED_BYTES = 450 * 1024
        private const val CONNECT_TIMEOUT_MS = 5_000
        private const val READ_TIMEOUT_MS = 5_000

        private val IMG_SRC_REGEX = Regex("""<img[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        private val DATE_PATTERNS = listOf(
            "EEE, dd MMM yyyy HH:mm:ss Z",
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "dd MMM yyyy HH:mm:ss Z"
        )

        fun formatRelativeTime(publishedAtMs: Long): String {
            if (publishedAtMs <= 0L) return "Today"
            val diffMs = (System.currentTimeMillis() - publishedAtMs).coerceAtLeast(0L)
            val mins = diffMs / 60_000L
            return when {
                mins < 2L -> "Just now"
                mins < 60L -> "${mins}m ago"
                mins < 24L * 60L -> "${mins / 60L}h ago"
                mins < 48L * 60L -> "Yesterday"
                else -> "${mins / (24L * 60L)}d ago"
            }
        }
    }
}

/**
 * Lightweight 16:9 thumbnail cache for Discover cards.
 * Keeps up to 18 wide thumbnails in RAM (~640px max edge) and trims disk cache cleanly.
 */
object DiscoverImageCache {
    private val ramCache = object : LruCache<String, Bitmap>(18) {}
    private val failedUrls = mutableSetOf<String>()
    private const val MAX_THUMB_BYTES = 1024 * 1024
    private const val MAX_THUMB_DIM_PX = 640
    private const val MAX_DISK_FILES = 28

    fun peekMemory(imageUrl: String?): Bitmap? {
        if (imageUrl.isNullOrBlank()) return null
        return synchronized(ramCache) { ramCache.get(imageUrl) }?.takeIf { !it.isRecycled }
    }

    suspend fun load(context: Context, imageUrl: String): Bitmap? {
        if (imageUrl.isBlank()) return null
        peekMemory(imageUrl)?.let { return it }
        synchronized(failedUrls) {
            if (imageUrl in failedUrls) return null
        }

        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "discover_thumbs").apply { if (!exists()) mkdirs() }
            val file = File(dir, hashKey(imageUrl) + ".jpg")

            if (file.exists() && file.length() > 0L) {
                val fromDisk = runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                if (fromDisk != null && !fromDisk.isRecycled) {
                    synchronized(ramCache) { ramCache.put(imageUrl, fromDisk) }
                    return@withContext fromDisk
                }
            }

            val bmp = downloadBoundedBitmap(imageUrl)
            if (bmp != null) {
                synchronized(ramCache) { ramCache.put(imageUrl, bmp) }
                runCatching {
                    file.outputStream().use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    trimDiskDir(dir)
                }
                bmp
            } else {
                synchronized(failedUrls) { failedUrls.add(imageUrl) }
                null
            }
        }
    }

    private fun downloadBoundedBitmap(imageUrl: String): Bitmap? = runCatching {
        val parsed = URL(imageUrl)
        if (parsed.protocol != "https" && parsed.protocol != "http") return null
        val conn = (parsed.openConnection() as HttpURLConnection).apply {
            connectTimeout = 4_000
            readTimeout = 4_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
            )
        }
        try {
            if (conn.responseCode !in 200..299) return null
            if (conn.contentLengthLong > MAX_THUMB_BYTES) return null
            val bytes = conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > MAX_THUMB_BYTES) return null
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            }
            if (bytes.isEmpty()) return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > MAX_THUMB_DIM_PX * 2 || bounds.outHeight / sample > MAX_THUMB_DIM_PX * 2) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun trimDiskDir(dir: File) {
        val files = dir.listFiles() ?: return
        if (files.size <= MAX_DISK_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_DISK_FILES)
            .forEach { runCatching { it.delete() } }
    }

    private fun hashKey(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
