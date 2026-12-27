package com.skonester.shiira.browser.arc

import java.net.IDN

/** The parts of a web address that rules compare. Hosts are lower case, in their ASCII form. */
data class WebAddress(val scheme: String, val host: String, val port: String, val path: String) {
    /** What identifies a site to Boosts: scheme, host and any unusual port. */
    val origin: String
        get() = "$scheme://$host" + if (port.isEmpty() || port == defaultPort(scheme)) "" else ":$port"
}

private val WEB_ADDRESS = Regex("^(https?)://([^/?#\\\\]*)([^?#]*)", RegexOption.IGNORE_CASE)
private val HOST_NAME = Regex("^(?:[a-z0-9_](?:[a-z0-9_.-]*[a-z0-9_])?|\\[[a-f0-9:.]+])$")

private fun defaultPort(scheme: String) = if (scheme == "https") "443" else "80"

/** Reads an http or https address, or returns null. Addresses that carry a sign-in are refused. */
fun parseWebAddress(url: String): WebAddress? {
    if (url.length > 8_192 || url.any { it.code < 0x20 }) return null
    val match = WEB_ADDRESS.find(url.trim()) ?: return null
    val scheme = match.groupValues[1].lowercase()
    val authority = match.groupValues[2]
    if (authority.isEmpty() || '@' in authority) return null
    val portAt = authority.lastIndexOf(':').takeIf { it > authority.lastIndexOf(']') }
    val port = portAt?.let { authority.substring(it + 1) }.orEmpty()
    if (port.isNotEmpty() && port.toIntOrNull()?.takeIf { it in 1..65_535 } == null) return null
    val rawHost = (portAt?.let { authority.substring(0, it) } ?: authority).trimEnd('.')
    val host = when {
        rawHost.startsWith("[") -> rawHost.lowercase()
        else -> runCatching { IDN.toASCII(rawHost, IDN.ALLOW_UNASSIGNED) }.getOrNull()?.lowercase() ?: return null
    }
    if (!HOST_NAME.matches(host)) return null
    return WebAddress(scheme, host, port.trimStart('0'), normalizedPath(match.groupValues[3]))
}

/** Resolves "." and "..", and writes characters the way a browser sends them. */
private fun normalizedPath(raw: String): String {
    val segments = ArrayList<String>()
    val parts = raw.removePrefix("/").split('/')
    parts.forEachIndexed { index, part ->
        when (part.lowercase().replace("%2e", ".")) {
            "." -> if (index == parts.lastIndex) segments.add("")
            ".." -> {
                segments.removeLastOrNull()
                if (index == parts.lastIndex) segments.add("")
            }
            else -> segments.add(part)
        }
    }
    val path = "/" + segments.joinToString("/")
    return buildString {
        for (byte in path.toByteArray()) {
            val code = byte.toInt() and 0xff
            if (code in 0x21..0x7e && code.toChar() !in "\"<>`{}") append(code.toChar()) else append("%%%02X".format(code))
        }
    }.replace(Regex("%[a-f0-9]{2}", RegexOption.IGNORE_CASE)) { it.value.uppercase() }
}
