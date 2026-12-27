package com.skonester.shiira.browser.arc

import org.json.JSONArray
import org.json.JSONObject

/*
 * Boosts: the user's own CSS for a site, and Zap, which hides chosen parts of it. Ported from the
 * desktop's boosts-service.js and boost-selectors.js. The selector checks are adapted from Orbe
 * (MIT). See THIRD_PARTY_NOTICES/orbe-MIT.txt.
 */

const val MAX_BOOST_CSS = 50_000
const val MAX_BOOST_ZAPS = 200
const val MAX_BOOSTS = 300
private const val MAX_SELECTOR = 500

data class Boost(
    val enabled: Boolean = true,
    val css: String = "",
    /** CSS selectors of the parts Zap hides. */
    val zaps: List<String> = emptyList()
) {
    val isEmpty: Boolean get() = css.isBlank() && zaps.isEmpty()

    /** The style sheet for the page, or an empty string when there is nothing to change. */
    fun styleSheet(): String {
        if (!enabled || isEmpty) return ""
        return (listOf(css) + zaps.map { "$it { display: none !important; }" }).joinToString("\n").trim()
    }

    fun sanitized(): Boost = copy(
        css = css.take(MAX_BOOST_CSS),
        zaps = zaps.filter { isValidSelector(it) && !isTooBroad(it) }.distinct().take(MAX_BOOST_ZAPS)
    )
}

/** The site a Boost belongs to, or null for pages that cannot have one. */
fun boostOrigin(url: String): String? = parseWebAddress(url)?.origin

private val CSS_ESCAPE = Regex("\\\\([0-9a-fA-F]{1,6})[ \\t\\n\\r\\u000c]?")

private fun unescapeCss(text: String): String =
    CSS_ESCAPE.replace(text) { match ->
        val code = match.groupValues[1].toInt(16)
        if (code in 1..0x10ffff && code !in 0xd800..0xdfff) String(Character.toChars(code)) else "\ufffd"
    }.replace(Regex("\\\\(.)"), "$1")

private val BROAD = Regex("^(html|body|\\*)?(:root|:scope)*$")

/** Whether a selector would hide the whole page. */
fun isTooBroad(selector: String): Boolean {
    var text = selector.lowercase()
    val not = Regex(":not\\([^()]*\\)")
    repeat(8) { text = not.replace(text, "") }
    text = Regex(":(is|where)\\(([^()]*)\\)").replace(text) { match ->
        if (match.groupValues[2].split(',').any { BROAD.matches(it.trim()) }) "*" else match.value
    }
    val parts = text.split(Regex("\\s*[>+~]\\s*|\\s+")).filter { it.isNotEmpty() }
    return parts.isEmpty() || parts.all { BROAD.matches(it) }
}

/** Whether a selector is one plain selector that cannot close its rule or load anything. */
fun isValidSelector(selector: String): Boolean {
    if (selector.isEmpty() || selector.length > MAX_SELECTOR || selector.trim() != selector) return false
    if (selector.any { it.code < 0x20 || it.code == 0x7f || it in "{};@<" }) return false
    if ("/*" in selector || "*/" in selector) return false
    val url = Regex("url\\s*\\(", RegexOption.IGNORE_CASE)
    if (url.containsMatchIn(selector) || url.containsMatchIn(unescapeCss(selector))) return false
    val open = ArrayDeque<Char>()
    var quote: Char? = null
    var index = 0
    while (index < selector.length) {
        val character = selector[index]
        when {
            character == '\\' -> {
                if (index == selector.lastIndex) return false
                index++
            }
            quote != null -> if (character == quote) quote = null
            character == '"' || character == '\'' -> quote = character
            character == '(' || character == '[' -> open.addLast(character)
            character == ')' -> if (open.removeLastOrNull() != '(') return false
            character == ']' -> if (open.removeLastOrNull() != '[') return false
            character == ',' && open.isEmpty() -> return false
        }
        index++
    }
    return quote == null && open.isEmpty()
}

/** Saves [boost] for a site, or forgets the site when nothing is left. Null means the limit is reached. */
fun Map<String, Boost>.withBoost(origin: String, boost: Boost): Map<String, Boost>? {
    val clean = boost.sanitized()
    if (clean.isEmpty) return this - origin
    if (origin !in this && size >= MAX_BOOSTS) return null
    return this + (origin to clean)
}

internal object BoostsJson {
    fun encode(boosts: Map<String, Boost>): String = JSONObject().apply {
        boosts.forEach { (origin, boost) ->
            put(origin, JSONObject().put("enabled", boost.enabled).put("css", boost.css).put("zaps", JSONArray(boost.zaps)))
        }
    }.toString()

    fun decode(text: String): Map<String, Boost> {
        val root = JSONObject(text)
        return root.keys().asSequence().filter { boostOrigin(it) == it }.take(MAX_BOOSTS).mapNotNull { origin ->
            val saved = root.optJSONObject(origin) ?: return@mapNotNull null
            val zaps = saved.optJSONArray("zaps") ?: JSONArray()
            val boost = Boost(
                enabled = saved.optBoolean("enabled", true),
                css = saved.optString("css"),
                zaps = (0 until zaps.length()).map { zaps.optString(it) }
            ).sanitized()
            if (boost.isEmpty) null else origin to boost
        }.toMap()
    }
}
