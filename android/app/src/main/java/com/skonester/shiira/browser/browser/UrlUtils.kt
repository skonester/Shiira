package com.skonester.shiira.browser.browser

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.util.Patterns
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SearchEngine
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object UrlUtils {

    fun isExtensionUrl(url: String): Boolean {
        return url.trim().startsWith("moz-extension://", ignoreCase = true)
    }

    fun isInternalBrowserUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed.equals("about:blank", ignoreCase = true)) return false
        return trimmed.startsWith("moz-extension://", ignoreCase = true) ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("view-source:", ignoreCase = true) ||
            trimmed.startsWith("chrome://", ignoreCase = true) ||
            trimmed.startsWith("resource://", ignoreCase = true)
    }

    fun resolveInputToUrl(
        rawInput: String,
        searchEngine: SearchEngine,
        httpsFirst: Boolean,
        customTemplate: String? = null
    ): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return BrowserTab.NEW_TAB_URL

        // Disallow javascript: injection from Omnibox for safety
        if (trimmed.startsWith("javascript:", ignoreCase = true)) {
            return buildSearchUrl(trimmed, searchEngine, customTemplate)
        }

        if (trimmed.equals("about:blank", ignoreCase = true) ||
            trimmed.equals(BrowserTab.NEW_TAB_URL, ignoreCase = true)
        ) {
            return BrowserTab.NEW_TAB_URL
        }

        // Preserve internal GeckoView & WebExtension schemes (moz-extension://, about:, view-source:, etc.)
        if (isInternalBrowserUrl(trimmed)) {
            return trimmed
        }

        // Explicit scheme
        if (trimmed.startsWith("http://", ignoreCase = true)) {
            val rest = trimmed.substring(7)
            // HTTPS-First must leave loopback, LAN and mDNS hosts alone. A router admin page
            // (192.168.1.1), a NAS (nas.local) or a local dev server (localhost:3000) has no
            // certificate, so rewriting the scheme produced an error page with no way back to
            // http — the exact address the user typed never loaded.
            return if (httpsFirst && !isLocalOrPrivateHost(hostOfAuthority(rest))) {
                // removePrefix is case-sensitive; strip any casing of the scheme.
                "https://$rest"
            } else {
                trimmed
            }
        }
        if (trimmed.startsWith("https://", ignoreCase = true)) {
            return trimmed
        }

        // No whitespace and looks like a domain/host or localhost/IP
        val hasSpaces = trimmed.any { it.isWhitespace() }
        if (!hasSpaces) {
            val matchesDottedQuad = trimmed.matches(IPV4_INPUT_PATTERN)
            val isLocalhost = isLocalOrPrivateHost(hostOfAuthority(trimmed)) ||
                (matchesDottedQuad && isValidIpv4Host(hostOfAuthority(trimmed)))
            if (isLocalhost) {
                return "http://$trimmed"
            }

            if (!matchesDottedQuad && Patterns.WEB_URL.matcher(trimmed).matches() && trimmed.contains('.')) {
                return "https://$trimmed"
            }
        }

        return buildSearchUrl(trimmed, searchEngine, customTemplate)
    }

    /** Bare IPv4 (optionally with port/path) typed into the omnibox, public or private. */
    private val IPV4_INPUT_PATTERN = Regex("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?(/.*)?$")

    internal fun isValidIpv4Host(host: String): Boolean {
        val octets = host.split('.')
        if (octets.size != 4) return false
        return octets.all { part ->
            val value = part.toIntOrNull() ?: return false
            value in 0..255
        }
    }

    /**
     * Host part of `host[:port][/path][?query]`, lowercased, with any userinfo and IPv6
     * brackets removed. `user@example.com:8080/a` -> `example.com`, `[::1]:3000` -> `::1`.
     */
    internal fun hostOfAuthority(authorityAndPath: String): String {
        var rest = authorityAndPath.trim()
        val end = rest.indexOfAny(charArrayOf('/', '?', '#'))
        if (end >= 0) rest = rest.substring(0, end)
        rest = rest.substringAfterLast('@', rest)
        if (rest.startsWith("[")) {
            return rest.substringAfter('[').substringBefore(']').lowercase(Locale.US)
        }
        val colon = rest.lastIndexOf(':')
        if (colon > 0 && rest.indexOf(':') == colon) {
            val port = rest.substring(colon + 1)
            if (port.isNotEmpty() && port.all { it.isDigit() }) rest = rest.substring(0, colon)
        }
        return rest.lowercase(Locale.US).removeSuffix(".")
    }

    /**
     * Loopback, link-local, LAN and mDNS hosts. These rarely have a certificate, so HTTPS-First
     * and the implicit scheme guess both keep them on http instead of breaking the load.
     */
    internal fun isLocalOrPrivateHost(host: String): Boolean {
        val h = host.trim().lowercase(Locale.US).removeSuffix(".")
        if (h.isEmpty()) return false
        if (h == "localhost" || h.endsWith(".localhost")) return true
        if (h == "::1" || h == "0:0:0:0:0:0:0:1") return true
        if (h.contains(':') &&
            (h.startsWith("fe80:") || h.startsWith("fc") || h.startsWith("fd"))
        ) {
            return true
        }
        if (h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".internal") ||
            h.endsWith(".home.arpa")
        ) {
            return true
        }
        val octets = h.split('.')
        if (octets.size != 4) return false
        val parts = octets.map {
            it.toIntOrNull()?.takeIf { octet -> octet in 0..255 } ?: return false
        }
        val first = parts[0]
        val second = parts[1]
        return first == 10 || first == 127 ||
            (first == 192 && second == 168) ||
            (first == 172 && second in 16..31) ||
            (first == 169 && second == 254)
    }

    fun buildSearchUrl(
        query: String,
        searchEngine: SearchEngine,
        customTemplate: String? = null
    ): String {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val template = customTemplate?.takeIf { it.contains("%s") } ?: searchEngine.queryUrlTemplate
        return template.replace("%s", encoded)
    }

    /**
     * Strips embedded ASCII tabs/CR/LF and converts backslashes in the authority/path section of
     * special web schemes (`http`, `https`, `ws`, `wss`) to forward slashes before [Uri.parse],
     * matching WHATWG URL parsing so `https://evil.com\@trusted.com` displays `evil.com`.
     */
    fun normalizeAuthoritySeparators(rawUrl: String): String {
        val stripped = rawUrl.trim().filterNot { it == '\t' || it == '\r' || it == '\n' }
        val schemeSep = stripped.indexOf("://")
        if (schemeSep <= 0) return stripped
        val scheme = stripped.substring(0, schemeSep).lowercase(Locale.US)
        if (scheme !in setOf("http", "https", "ws", "wss")) return stripped
        val afterScheme = stripped.substring(schemeSep + 3)
        val suffixIdx = afterScheme.indexOfAny(charArrayOf('?', '#'))
        val authorityAndPath = if (suffixIdx >= 0) afterScheme.substring(0, suffixIdx) else afterScheme
        val suffix = if (suffixIdx >= 0) afterScheme.substring(suffixIdx) else ""
        return "$scheme://${authorityAndPath.replace('\\', '/')}$suffix"
    }

    fun extractDisplayHost(url: String): String {
        val trimmed = normalizeAuthoritySeparators(url)
        if (trimmed.isBlank() || trimmed == BrowserTab.NEW_TAB_URL) return ""
        if (isExtensionUrl(trimmed)) return "Extension"
        if (trimmed.startsWith("about:", ignoreCase = true)) return trimmed
        return try {
            val uri = Uri.parse(trimmed)
            val host = uri.host ?: return trimmed
            host.removePrefix("www.").removePrefix("m.")
        } catch (_: Exception) {
            trimmed
        }
    }

    fun extractShortDomain(url: String): String {
        val host = extractDisplayHost(url)
        return host.ifBlank { url }
    }

    fun extractFirstLetter(title: String, url: String): String {
        val host = extractDisplayHost(url)
        val candidate = host.firstOrNull { it.isLetterOrDigit() }
            ?: title.firstOrNull { it.isLetterOrDigit() }
            ?: 'B'
        return candidate.uppercaseChar().toString()
    }

    private val TRACKING_QUERY_PARAMS = setOf(
        "utm_source",
        "utm_medium",
        "utm_campaign",
        "utm_term",
        "utm_content",
        "utm_id",
        "fbclid",
        "gclid",
        "dclid",
        "msclkid",
        "mc_cid",
        "mc_eid",
        "igshid",
        "ref_src"
    )

    /**
     * Canonicalizes a bookmark URL so cosmetic variations (`https://www.example.com/page/?utm_source=x`
     * vs `https://example.com/page`) resolve to the same bookmark:
     * - Lowercases scheme and hostname.
     * - Strips leading `www.` from the hostname and removes default ports (`:80` for http, `:443` for https).
     * - Strips common analytics/tracking query parameters (`utm_*`, `fbclid`, `gclid`, etc.).
     * - Strips trailing slashes from the path and drops empty query/fragment suffixes.
     */
    fun normalizeBookmarkUrl(rawUrl: String): String {
        val trimmed = normalizeAuthoritySeparators(rawUrl)
        if (trimmed.isEmpty()) return ""
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep <= 0) return trimmed.trimEnd('/')
        val scheme = trimmed.substring(0, schemeSep).lowercase(Locale.US)
        if (scheme != "http" && scheme != "https") return trimmed

        val afterScheme = trimmed.substring(schemeSep + 3)
        val fragmentIdx = afterScheme.indexOf('#')
        val fragment = if (fragmentIdx >= 0) afterScheme.substring(fragmentIdx + 1) else ""
        val withoutFragment = if (fragmentIdx >= 0) afterScheme.substring(0, fragmentIdx) else afterScheme

        val queryIdx = withoutFragment.indexOf('?')
        val rawQuery = if (queryIdx >= 0) withoutFragment.substring(queryIdx + 1) else ""
        val authorityAndPath = if (queryIdx >= 0) withoutFragment.substring(0, queryIdx) else withoutFragment

        val slashIdx = authorityAndPath.indexOf('/')
        val rawAuthority = if (slashIdx >= 0) authorityAndPath.substring(0, slashIdx) else authorityAndPath
        val rawPath = if (slashIdx >= 0) authorityAndPath.substring(slashIdx) else ""

        if (rawAuthority.isBlank()) return trimmed

        val userInfoIdx = rawAuthority.lastIndexOf('@')
        val userInfo = if (userInfoIdx >= 0) rawAuthority.substring(0, userInfoIdx + 1) else ""
        val hostPort = if (userInfoIdx >= 0) rawAuthority.substring(userInfoIdx + 1) else rawAuthority

        val colonIdx = hostPort.lastIndexOf(':')
        val rawHost = if (colonIdx > 0 && !hostPort.endsWith("]")) hostPort.substring(0, colonIdx) else hostPort
        val rawPort = if (colonIdx > 0 && !hostPort.endsWith("]")) hostPort.substring(colonIdx + 1) else ""

        val cleanHost = rawHost.lowercase(Locale.US).removePrefix("www.")
        val includePort = rawPort.isNotEmpty() &&
            !((scheme == "http" && rawPort == "80") || (scheme == "https" && rawPort == "443"))
        val normalizedAuthority = buildString {
            append(userInfo)
            append(cleanHost)
            if (includePort) {
                append(':')
                append(rawPort)
            }
        }

        val normalizedPath = rawPath.trimEnd('/').takeIf { it.isNotEmpty() && it != "/" } ?: ""

        val filteredQuery = if (rawQuery.isBlank()) {
            ""
        } else {
            rawQuery.split('&')
                .map { it.trim() }
                .filter { part ->
                    if (part.isEmpty()) return@filter false
                    val key = part.substringBefore('=').lowercase(Locale.US)
                    ! key.startsWith("utm_") && key !in TRACKING_QUERY_PARAMS
                }
                .joinToString("&")
        }

        return buildString {
            append(scheme)
            append("://")
            append(normalizedAuthority)
            append(normalizedPath)
            if (filteredQuery.isNotEmpty()) {
                append('?')
                append(filteredQuery)
            }
            if (fragment.isNotEmpty()) {
                append('#')
                append(fragment)
            }
        }
    }

    fun inferDownloadCategory(fileName: String, mimeType: String): String {
        val lowerName = fileName.lowercase(Locale.US)
        val lowerMime = mimeType.lowercase(Locale.US)
        return when {
            lowerMime.startsWith("image/") ||
                lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") || lowerName.endsWith(".webp") ||
                lowerName.endsWith(".gif") -> "Images"

            lowerMime.contains("html") || lowerMime.contains("mht") ||
                lowerName.endsWith(".mht") || lowerName.endsWith(".html") -> "Pages"

            lowerMime.contains("pdf") || lowerMime.contains("document") ||
                lowerMime.contains("text/") || lowerName.endsWith(".pdf") ||
                lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ||
                lowerName.endsWith(".txt") || lowerName.endsWith(".csv") -> "Documents"

            else -> "Other"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatHistorySectionHeader(timestamp: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)

        return when {
            sameYear && dayDiff == 0 -> "Today"
            sameYear && dayDiff == 1 -> "Yesterday"
            else -> SimpleDateFormat("EEEE, MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
        }
    }

    fun formatShortTime(timestamp: Long): String {
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatShortDate(timestamp: Long): String {
        return SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestamp))
    }

    fun formatSyncTimestamp(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        val dayDiff = now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR)
        val time = formatShortTime(timestamp)
        return when {
            sameYear && dayDiff == 0 -> "Today, $time"
            sameYear && dayDiff == 1 -> "Yesterday, $time"
            sameYear -> "${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestamp))}, $time"
            else -> "${formatShortDate(timestamp)}, $time"
        }
    }

    fun colorForDomain(url: String): Long {
        val palette = listOf(
            0xFF1A73E8L,
            0xFF188038L,
            0xFFD93025L,
            0xFFE37400L,
            0xFF8430CEL,
            0xFF007B83L,
            0xFFC5221FL,
            0xFF3F51B5L
        )
        val host = extractDisplayHost(url)
        val index = kotlin.math.abs(host.hashCode()) % palette.size
        return palette[index]
    }

    fun sanitizeDownloadFileName(raw: String): String {
        val cleaned = raw
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim()
            .trim('.')
        return cleaned.ifBlank { "download_${System.currentTimeMillis()}.bin" }
    }
}

enum class ExternalAppLinkKind {
    CUSTOM_SCHEME,
    INTENT_URI,
    APP_LINK
}

data class ExternalAppCandidate(
    val uriString: String,
    val kind: ExternalAppLinkKind,
    val displayTarget: String,
    val appLabel: String,
    val packageName: String?,
    val launchIntent: Intent,
    val fallbackUrl: String? = null,
    val marketFallbackPackage: String? = null
)

private val BLOCKED_EXTERNAL_SCHEMES = setOf(
    "javascript",
    "file",
    "content",
    "data",
    "blob",
    "about",
    "vbscript"
)

private val INTERNAL_WEB_SCHEMES = setOf(
    "http",
    "https",
    "about",
    "data",
    "blob",
    "moz-extension",
    "javascript",
    "resource",
    "chrome",
    "view-source"
)

private val NON_APP_HANDLER_PACKAGES = setOf(
    "android",
    "com.android.internal.app",
    "com.google.android.resolver"
)

private fun queryGenericBrowserPackages(pm: PackageManager, selfPackage: String): Set<String> {
    val probeIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://nonexistent.bansify.invalid/")).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val matches = queryIntentActivitiesCompat(pm, probeIntent)
    return buildSet {
        add(selfPackage)
        addAll(NON_APP_HANDLER_PACKAGES)
        matches.forEach { info ->
            val pkg = info.activityInfo?.packageName
            if (!pkg.isNullOrBlank()) add(pkg)
        }
    }
}

private fun queryIntentActivitiesCompat(pm: PackageManager, intent: Intent): List<ResolveInfo> {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
    }.getOrDefault(emptyList())
}

private fun resolvePackageDisplayLabel(
    pm: PackageManager,
    resolveInfo: ResolveInfo?,
    packageName: String?,
    fallback: String
): String {
    val fromResolve = runCatching { resolveInfo?.loadLabel(pm)?.toString()?.trim() }.getOrNull()
    if (!fromResolve.isNullOrBlank()) return fromResolve
    val cleanPkg = packageName?.trim().orEmpty()
    if (cleanPkg.isNotBlank()) {
        val fromAppInfo = runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(cleanPkg, PackageManager.ApplicationInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(cleanPkg, 0)
            }
            pm.getApplicationLabel(appInfo).toString().trim()
        }.getOrNull()
        if (!fromAppInfo.isNullOrBlank()) return fromAppInfo
        return cleanPkg
    }
    return fallback
}

internal fun isBlockedExternalScheme(scheme: String): Boolean {
    return scheme.isBlank() || scheme.lowercase(Locale.US) in BLOCKED_EXTERNAL_SCHEMES
}

internal fun isHttpOrHttpsUrl(url: String?): Boolean {
    val clean = url?.trim().orEmpty()
    return clean.startsWith("http://", ignoreCase = true) ||
        clean.startsWith("https://", ignoreCase = true)
}

internal fun resolveExternalAppCandidate(
    context: Context,
    uri: Uri,
    allowHttpAppLinks: Boolean
): ExternalAppCandidate? {
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    if (isBlockedExternalScheme(scheme)) return null
    val pm = context.packageManager
    val selfPkg = context.packageName

    if (scheme == "intent") {
        val parsed = runCatching {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
                component = null
                selector = null
                flags = flags and (
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                        Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                    ).inv()
            }
        }.getOrNull() ?: return null

        val explicitPkg = parsed.`package`?.trim()?.takeIf { it.isNotBlank() }
        if (explicitPkg != null && explicitPkg.equals(selfPkg, ignoreCase = true)) return null
        val targetDataScheme = parsed.data?.scheme?.lowercase(Locale.US).orEmpty()
        if (targetDataScheme in BLOCKED_EXTERNAL_SCHEMES) return null

        val fallbackUrl = parsed.getStringExtra("browser_fallback_url")
            ?.trim()
            ?.takeIf { isHttpOrHttpsUrl(it) }

        val matches = queryIntentActivitiesCompat(pm, parsed)
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrBlank() &&
                    !pkg.equals(selfPkg, ignoreCase = true) &&
                    pkg !in NON_APP_HANDLER_PACKAGES
            }
        val bestMatch = matches.firstOrNull()
        val resolvedPkg = bestMatch?.activityInfo?.packageName ?: explicitPkg
        val displayTarget = parsed.data?.let { dataUri ->
            val hostPart = dataUri.host.orEmpty()
            val schemePart = dataUri.scheme.orEmpty()
            if (hostPart.isNotBlank()) "$schemePart://$hostPart" else dataUri.toString()
        } ?: explicitPkg ?: uri.toString()

        val label = resolvePackageDisplayLabel(
            pm = pm,
            resolveInfo = bestMatch,
            packageName = resolvedPkg,
            fallback = displayTarget
        )
        return ExternalAppCandidate(
            uriString = uri.toString(),
            kind = ExternalAppLinkKind.INTENT_URI,
            displayTarget = displayTarget,
            appLabel = label,
            packageName = resolvedPkg,
            launchIntent = parsed,
            fallbackUrl = fallbackUrl,
            marketFallbackPackage = explicitPkg
        )
    }

    if (scheme !in INTERNAL_WEB_SCHEMES) {
        val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val matches = queryIntentActivitiesCompat(pm, viewIntent)
            .filter { info ->
                val pkg = info.activityInfo?.packageName
                !pkg.isNullOrBlank() &&
                    !pkg.equals(selfPkg, ignoreCase = true) &&
                    pkg !in NON_APP_HANDLER_PACKAGES
            }
        val bestMatch = matches.firstOrNull()
        val resolvedPkg = bestMatch?.activityInfo?.packageName
        val displayTarget = buildString {
            append(scheme)
            append("://")
            val host = uri.host?.trim().orEmpty()
            if (host.isNotBlank()) {
                append(host)
            } else {
                append(uri.schemeSpecificPart?.trim()?.take(42).orEmpty())
            }
        }.trimEnd(':')
        val label = resolvePackageDisplayLabel(
            pm = pm,
            resolveInfo = bestMatch,
            packageName = resolvedPkg,
            fallback = "$scheme app"
        )
        return ExternalAppCandidate(
            uriString = uri.toString(),
            kind = ExternalAppLinkKind.CUSTOM_SCHEME,
            displayTarget = displayTarget,
            appLabel = label,
            packageName = resolvedPkg,
            launchIntent = viewIntent,
            fallbackUrl = null,
            marketFallbackPackage = null
        )
    }

    if (!allowHttpAppLinks) return null

    val viewIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
    }
    val genericBrowsers = queryGenericBrowserPackages(pm, selfPkg)
    val dedicatedAppMatches = queryIntentActivitiesCompat(pm, viewIntent)
        .filter { info ->
            val pkg = info.activityInfo?.packageName
            !pkg.isNullOrBlank() && pkg !in genericBrowsers
        }
    val bestApp = dedicatedAppMatches.firstOrNull() ?: return null
    val targetPkg = bestApp.activityInfo.packageName
    val targetedIntent = Intent(Intent.ACTION_VIEW, uri).apply {
        addCategory(Intent.CATEGORY_BROWSABLE)
        setPackage(targetPkg)
    }
    val label = resolvePackageDisplayLabel(
        pm = pm,
        resolveInfo = bestApp,
        packageName = targetPkg,
        fallback = uri.host ?: targetPkg
    )
    return ExternalAppCandidate(
        uriString = uri.toString(),
        kind = ExternalAppLinkKind.APP_LINK,
        displayTarget = UrlUtils.extractDisplayHost(uri.toString()).ifBlank { uri.toString() },
        appLabel = label,
        packageName = targetPkg,
        launchIntent = targetedIntent,
        fallbackUrl = uri.toString(),
        marketFallbackPackage = null
    )
}

internal fun launchResolvedExternalApp(
    context: Context,
    candidate: ExternalAppCandidate,
    onFallbackUrl: (String) -> Unit,
    onError: (String) -> Unit
): Boolean {
    val launchIntent = Intent(candidate.launchIntent).apply {
        if (context !is Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    val launched = try {
        context.startActivity(launchIntent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    } catch (_: Exception) {
        false
    }
    if (launched) return true

    val fallback = candidate.fallbackUrl?.trim().orEmpty()
    if (isHttpOrHttpsUrl(fallback)) {
        onFallbackUrl(fallback)
        return true
    }

    val marketPkg = candidate.marketFallbackPackage?.trim().orEmpty()
    if (candidate.kind == ExternalAppLinkKind.INTENT_URI && marketPkg.isNotBlank()) {
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$marketPkg")).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        val marketLaunched = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (marketLaunched) return true
    }

    val schemeLabel = Uri.parse(candidate.uriString).scheme?.lowercase(Locale.US).orEmpty()
    if (candidate.kind == ExternalAppLinkKind.CUSTOM_SCHEME && schemeLabel.isNotBlank()) {
        onError("No app installed to handle $schemeLabel links")
    } else {
        onError("No installed app can open this link")
    }
    return true
}

internal fun rewriteMobileHostToDesktop(rawUrl: String): String {
    val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return rawUrl
    val host = uri.host ?: return rawUrl
    val lower = host.lowercase(Locale.US)
    val rewrittenHost = when {
        lower == "m.youtube.com" -> "www.youtube.com"
        lower == "m.facebook.com" -> "www.facebook.com"
        lower.contains(".m.") -> lower.replaceFirst(".m.", ".")
        lower.startsWith("m.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("m.")
        lower.startsWith("mobile.") && lower.count { it == '.' } >= 2 -> lower.removePrefix("mobile.")
        else -> return rawUrl
    }
    return uri.buildUpon().encodedAuthority(
        if (uri.port != -1) "$rewrittenHost:${uri.port}" else rewrittenHost
    ).build().toString()
}

internal fun handleExternalBrowserScheme(
    context: Context,
    uri: Uri,
    onFallbackUrl: (String) -> Unit,
    onError: (String) -> Unit
): Boolean {
    val candidate = resolveExternalAppCandidate(
        context = context,
        uri = uri,
        allowHttpAppLinks = false
    ) ?: return false
    return launchResolvedExternalApp(
        context = context,
        candidate = candidate,
        onFallbackUrl = onFallbackUrl,
        onError = onError
    )
}
