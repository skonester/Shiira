package com.skonester.shiira.browser.devices

import android.content.Context
import java.io.File
import java.net.URI
import java.util.Base64

/**
 * Sending pages, text and files to other devices with PairDrop
 * (https://github.com/schlagmichdoch/PairDrop, GPL-3.0). PairDrop runs in a normal tab: it finds
 * devices on the same network, remembers paired ones, and shows what arrives. Shiira desktop
 * builds the same addresses in src/renderer/modules/pairdrop.js.
 */
object PairDrop {
    const val DEFAULT_SERVER = "https://pairdrop.net/"

    private const val PREFS = "shiira_devices"
    private const val KEY_SERVER = "pairdrop_server"
    private const val MAX_URL_LENGTH = 8192
    private val SCHEME = Regex("^[a-z][a-z0-9+.-]*://", RegexOption.IGNORE_CASE)

    fun server(context: Context): String =
        parseServer(prefs(context).getString(KEY_SERVER, null)) ?: DEFAULT_SERVER

    /** Saves another PairDrop server; blank goes back to the default. False if it isn't an address. */
    fun setServer(context: Context, input: String): Boolean {
        val server = if (input.isBlank()) DEFAULT_SERVER else parseServer(input) ?: return false
        prefs(context).edit().putString(KEY_SERVER, server.takeIf { it != DEFAULT_SERVER }).apply()
        return true
    }

    /** A PairDrop server's address without query or fragment, or null if it can't be one. */
    fun parseServer(input: String?): String? {
        val text = input?.trim().orEmpty()
        if (text.isEmpty()) return null
        val uri = runCatching { URI(if (SCHEME.containsMatchIn(text)) text else "https://$text") }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return null
        if (uri.host.isNullOrEmpty() || uri.rawUserInfo != null) return null
        val port = if (uri.port >= 0) ":${uri.port}" else ""
        return "$scheme://${uri.host.lowercase()}$port${uri.rawPath.orEmpty().trimEnd('/')}/"
    }

    /** Opens PairDrop with [text] ready to send. After the "#" it never reaches PairDrop's server. */
    fun sendUrl(server: String, text: String): String =
        "$server?base64text=hash#" + Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_8))

    fun pairUrl(server: String): String = "$server?init=pair"

    fun isPairDropUrl(url: String?, server: String): Boolean = url != null && (url.startsWith(server, ignoreCase = true) || "$url/" == server)

    /** A web address that may be sent, or null. */
    fun sendableUrl(value: String?): String? {
        val url = value?.trim() ?: return null
        if (url.length > MAX_URL_LENGTH || url.any { it.isWhitespace() || it.isISOControl() }) return null
        val afterScheme = when {
            url.startsWith("https://", ignoreCase = true) -> url.substring(8)
            url.startsWith("http://", ignoreCase = true) -> url.substring(7)
            else -> return null
        }
        val authority = afterScheme.takeWhile { it != '/' && it != '?' && it != '#' }
        return url.takeIf { authority.isNotEmpty() && '@' !in authority }
    }

    private val URL_IN_TEXT = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

    /** The web address in text shared by another app, which often looks like "Title https://…". */
    fun urlInSharedText(text: String?): String? {
        val match = URL_IN_TEXT.find(text.orEmpty()) ?: return null
        return sendableUrl(match.value.trimEnd('.', ',', ')', ']', '"', '\''))
    }

    /** Removes the keys and pairings of the PeerPayload device sharing that 1.0 and 1.1 had. */
    fun removeOldDeviceSharing(context: Context) {
        File(context.filesDir, "connect").deleteRecursively()
        prefs(context).edit().remove("enabled").apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
