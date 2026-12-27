package com.skonester.shiira.browser.browser

import com.skonester.shiira.browser.data.SearchEngine
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fetches live HTTPS search autocomplete suggestions from the user's chosen search engine.
 * Never sends cookies or identifying headers, enforces a strict response-size cap, and is
 * skipped entirely in Incognito mode, for URLs, for Custom engines, or when disabled.
 */
object SearchSuggestionsClient {

    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 2500
    private const val MAX_RESPONSE_BYTES = 64 * 1024

    fun shouldFetchSuggestions(
        query: String,
        searchEngine: SearchEngine,
        suggestionsEnabled: Boolean,
        isIncognito: Boolean
    ): Boolean {
        if (!suggestionsEnabled || isIncognito) return false
        if (searchEngine == SearchEngine.CUSTOM) return false
        val trimmed = query.trim()
        if (trimmed.length < 2) return false
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("shiira://", ignoreCase = true)
        ) {
            return false
        }
        val looksLikeDomain = !trimmed.contains(' ') && trimmed.contains('.')
        return !looksLikeDomain
    }

    internal fun buildSuggestionUrl(query: String, engine: SearchEngine): String? {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || engine == SearchEngine.CUSTOM) return null
        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        return when (engine) {
            SearchEngine.GOOGLE -> "https://suggestqueries.google.com/complete/search?client=firefox&q=$encoded"
            SearchEngine.DUCKDUCKGO -> "https://duckduckgo.com/ac/?q=$encoded&type=list"
            SearchEngine.BING -> "https://api.bing.com/osjson.aspx?query=$encoded"
            SearchEngine.YAHOO -> "https://search.yahoo.com/sugg/gossip/gossip-us-ura/?output=sd1&command=$encoded"
            SearchEngine.BRAVE -> "https://search.brave.com/api/suggest?q=$encoded"
            SearchEngine.ECOSIA -> "https://ac.ecosia.org/autocomplete?q=$encoded&type=list"
            // Scira has no suggestion service, so its suggestions come from DuckDuckGo.
            SearchEngine.SCIRA -> "https://duckduckgo.com/ac/?q=$encoded&type=list"
            SearchEngine.CUSTOM -> null
        }
    }

    suspend fun fetchSuggestions(
        query: String,
        engine: SearchEngine,
        maxResults: Int = 5
    ): List<String> = withContext(Dispatchers.IO) {
        val urlString = buildSuggestionUrl(query, engine) ?: return@withContext emptyList()
        var connection: HttpURLConnection? = null
        try {
            val url = URL(urlString)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                return@withContext emptyList()
            }
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext emptyList()
            }
            val body = readBoundedBody(connection)
            parseSuggestions(body, engine, query.trim(), maxResults)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            emptyList()
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun readBoundedBody(connection: HttpURLConnection): String {
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
        var total = 0
        connection.inputStream.use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > MAX_RESPONSE_BYTES) break
                out.write(buffer, 0, read)
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    internal fun parseSuggestions(
        rawJson: String,
        engine: SearchEngine,
        originalQuery: String,
        maxResults: Int
    ): List<String> {
        val trimmedJson = rawJson.trim()
        if (trimmedJson.isEmpty() || maxResults <= 0) return emptyList()

        val candidates = mutableListOf<String>()
        runCatching {
            when {
                engine == SearchEngine.YAHOO && trimmedJson.startsWith("{") -> {
                    val obj = JSONObject(trimmedJson)
                    val results = obj.optJSONArray("r") ?: return@runCatching
                    for (i in 0 until results.length()) {
                        val entry = results.optJSONObject(i) ?: continue
                        val value = entry.optString("k").trim()
                        if (value.isNotEmpty()) candidates.add(value)
                    }
                }
                trimmedJson.startsWith("{") -> {
                    val obj = JSONObject(trimmedJson)
                    val arr = obj.optJSONArray("suggestions") ?: return@runCatching
                    for (i in 0 until arr.length()) {
                        val value = arr.optString(i).trim()
                        if (value.isNotEmpty()) candidates.add(value)
                    }
                }
                trimmedJson.startsWith("[") -> {
                    val root = JSONArray(trimmedJson)
                    val items = root.optJSONArray(1) ?: return@runCatching
                    for (i in 0 until items.length()) {
                        val value = items.optString(i).trim()
                        if (value.isNotEmpty()) candidates.add(value)
                    }
                }
            }
        }

        return candidates
            .map { it.replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotEmpty() && !it.equals(originalQuery, ignoreCase = true) }
            .distinctBy { it.lowercase() }
            .take(maxResults)
    }
}
