package com.skonester.shiira.browser.arc

import java.net.URLDecoder

/*
 * Clean links, Markdown links and bookmark export. Ported from the desktop's page-tools-model.js,
 * whose clean link rules are adapted from Orbe (MIT). See THIRD_PARTY_NOTICES/orbe-MIT.txt.
 */

private val TRACKING = Regex(
    "^(utm_[a-z0-9_]+|fbclid|gclid|gclsrc|dclid|gbraid|wbraid|msclkid|mc_cid|mc_eid|igshid|igsh|yclid|twclid|" +
        "ttclid|li_fat_id|_hsenc|_hsmi|__hssc|__hstc|__hsfp|hsctatracking|mkt_tok|vero_id|vero_conv|oly_anon_id|" +
        "oly_enc_id|s_cid|ref_src|ref_url|rb_clickid|srsltid|_openstat|wickedid|_ga|_gl|si)$",
    RegexOption.IGNORE_CASE
)

private val AMAZON_HOST = Regex(
    "(^|\\.)amazon\\.(com|ca|com\\.mx|com\\.br|co\\.uk|de|fr|it|es|nl|se|pl|com\\.be|ie|com\\.tr|ae|sa|eg|in|" +
        "co\\.jp|com\\.au|sg|cn|co\\.za)$"
)
private val AMAZON_PRODUCT = Regex("/(?:dp|gp/product)/([A-Z0-9]{10})(?:/|$)")

/** On most sites "si" can matter; on these it only says who shared the link. */
private val SHARE_ID_HOST = Regex("(^|\\.)(youtube\\.com|youtu\\.be|spotify\\.com)$")

/** Removes tracking parameters and keeps every other character of the address as it is. */
fun cleanUrl(input: String): String {
    if (!isWebUrl(input)) return input
    val host = hostOf(input)
    if (host.isEmpty()) return input
    val fragmentAt = input.indexOf('#').let { if (it < 0) input.length else it }
    val beforeFragment = input.substring(0, fragmentAt)
    val fragment = input.substring(fragmentAt)
    val base = beforeFragment.substringBefore('?')

    if (AMAZON_HOST.containsMatchIn(host)) {
        AMAZON_PRODUCT.find(base)?.let { product ->
            val origin = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/')
            return "$origin/dp/${product.groupValues[1]}"
        }
    }
    if ('?' !in beforeFragment) return input
    val parameters = beforeFragment.substringAfter('?').split('&')
    val kept = parameters.filterNot { parameter ->
        val name = parameter.substringBefore('=')
        val key = runCatching { URLDecoder.decode(name, "UTF-8") }.getOrDefault(name)
        TRACKING.matches(key) && (!key.equals("si", ignoreCase = true) || SHARE_ID_HOST.containsMatchIn(host))
    }
    if (kept.size == parameters.size) return input
    return base + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + fragment
}

fun markdownLink(title: String, url: String): String {
    val text = title.ifBlank { url }.replace(Regex("[\\r\\n]+"), " ").replace(Regex("[\\\\\\[\\]]")) { "\\" + it.value }
    val target = buildString {
        for (character in url) {
            if (character in "()<>\\" || character.isWhitespace()) append("%%%02X".format(character.code)) else append(character)
        }
    }
    return "[$text]($target)"
}

private fun html(text: String): String = buildString {
    for (character in text) {
        when (character) {
            '&' -> append("&amp;")
            '<' -> append("&lt;")
            '>' -> append("&gt;")
            '"' -> append("&quot;")
            '\'' -> append("&#39;")
            else -> append(character)
        }
    }
}

/** A Space's pinned tabs and folders as a bookmarks file that any browser can import. */
fun ArcState.bookmarksHtml(spaceId: String): String {
    val space = spaces.firstOrNull { it.id == spaceId } ?: return ""
    val body = StringBuilder()
    fun walk(parentId: String?, depth: Int) {
        if (depth > 32) return
        for (entry in siblings(spaceId, parentId)) {
            when (entry) {
                is PinnedEntry.Folder -> {
                    body.append("<DT><H3>").append(html(entry.folder.title)).append("</H3>\n<DL><p>\n")
                    walk(entry.id, depth + 1)
                    body.append("</DL><p>\n")
                }
                is PinnedEntry.Pin -> if (isWebUrl(entry.pin.url)) {
                    body.append("<DT><A HREF=\"").append(html(entry.pin.url)).append("\">")
                        .append(html(entry.pin.label)).append("</A>\n")
                }
            }
        }
    }
    walk(null, 0)
    val title = html(space.title)
    return "<!DOCTYPE NETSCAPE-Bookmark-file-1>\n" +
        "<META HTTP-EQUIV=\"Content-Type\" CONTENT=\"text/html; charset=UTF-8\">\n" +
        "<TITLE>$title</TITLE>\n<H1>$title</H1>\n<DL><p>\n$body</DL><p>\n"
}
