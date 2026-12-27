package com.skonester.shiira.browser.arc

import org.json.JSONArray
import org.json.JSONObject

/*
 * Where links from other apps open. Ported from the desktop's link-routing-settings.js, whose
 * site and path matching is adapted from Orbe (MIT). See THIRD_PARTY_NOTICES/orbe-MIT.txt.
 */

const val MAX_ROUTE_RULES = 100
private const val SPACE_PREFIX = "space:"

/** Where a link opens: a normal tab, Little Shiira, or a chosen Space. */
sealed interface LinkDestination {
    data object Main : LinkDestination
    data object Little : LinkDestination
    data class Space(val spaceId: String) : LinkDestination

    val saved: String
        get() = when (this) {
            Main -> "main"
            Little -> "little"
            is Space -> SPACE_PREFIX + spaceId
        }

    companion object {
        fun fromSaved(value: String?): LinkDestination = when {
            value == "little" -> Little
            value != null && value.startsWith(SPACE_PREFIX) && value.length > SPACE_PREFIX.length ->
                Space(value.removePrefix(SPACE_PREFIX))
            else -> Main
        }
    }
}

data class RouteRule(val match: String, val to: LinkDestination)

data class LinkRouting(
    val defaultDestination: LinkDestination = LinkDestination.Main,
    val rules: List<RouteRule> = emptyList()
) {
    /** Whether any link would open somewhere other than a normal tab. */
    val isInUse: Boolean
        get() = defaultDestination != LinkDestination.Main || rules.isNotEmpty()

    /** The first matching rule wins. A deleted Space falls back to a normal tab. */
    fun destinationFor(url: String, spaceIds: Collection<String>): LinkDestination {
        val chosen = rules.firstOrNull { routeMatches(it.match, url) }?.to ?: defaultDestination
        return if (chosen is LinkDestination.Space && chosen.spaceId !in spaceIds) LinkDestination.Main else chosen
    }
}

private data class RouteParts(val host: String, val port: String, val path: String)

private fun routeParts(text: String): RouteParts? {
    var value = text.trim()
    if (value.isEmpty() || value.length > 200 || value.any { it.isWhitespace() || it in "\\@?#" }) return null
    value = value.replace(Regex("^https?://", RegexOption.IGNORE_CASE), "").removePrefix("*.")
    if ("://" in value) return null
    val address = parseWebAddress("https://$value") ?: return null
    val host = address.host.removePrefix("www.")
    if (host.isEmpty()) return null
    return RouteParts(host, address.port, address.path.trimEnd('/'))
}

/** The tidy form of a site rule such as "github.com/MyOrg", or null if it is not one. */
fun routeText(text: String): String? = routeParts(text)?.let {
    it.host + (if (it.port.isEmpty()) "" else ":${it.port}") + it.path
}

/** A site includes its subdomains; a path matches whole segments and its capital letters. */
fun routeMatches(rule: String, url: String): Boolean {
    val parts = routeParts(rule) ?: return false
    val address = parseWebAddress(url) ?: return false
    if (address.host != parts.host && !address.host.endsWith(".${parts.host}")) return false
    val port = address.port.ifEmpty { if (address.scheme == "https") "443" else "80" }
    if (parts.port.isNotEmpty() && port != parts.port) return false
    return parts.path.isEmpty() || address.path == parts.path || address.path.startsWith(parts.path + "/")
}

internal object LinkRoutingJson {
    fun encode(routing: LinkRouting): String = JSONObject().apply {
        put("defaultDestination", routing.defaultDestination.saved)
        put("rules", JSONArray().also { array ->
            routing.rules.forEach { array.put(JSONObject().put("match", it.match).put("to", it.to.saved)) }
        })
    }.toString()

    fun decode(text: String): LinkRouting {
        val root = JSONObject(text)
        val rules = root.optJSONArray("rules") ?: JSONArray()
        return LinkRouting(
            defaultDestination = LinkDestination.fromSaved(root.optString("defaultDestination")),
            rules = (0 until rules.length()).mapNotNull { index ->
                val rule = rules.optJSONObject(index) ?: return@mapNotNull null
                routeText(rule.optString("match"))?.let { RouteRule(it, LinkDestination.fromSaved(rule.optString("to"))) }
            }.distinctBy { it.match }.take(MAX_ROUTE_RULES)
        )
    }
}
