package com.skonester.shiira.browser.ui.screens

import java.net.URI

/*
 * Pure URL routing helpers for the chrome-less Shiira Services container.
 *
 * Kept free of Android and GeckoView imports on purpose: these functions are unit-tested on the
 * JVM, and a file whose static initialiser touches the Android framework (a Handler, a Looper,
 * Compose, Log) fails with ExceptionInInitializerError in a plain JVM test.
 */

/**
 * Result of classifying a navigation URL inside a Shiira Service container.
 */
sealed interface ServiceNavAction {
    /** Host belongs to `bansify.com` / `*.bansify.com` (or internal web scheme) — keep inside container. */
    data object AllowInContainer : ServiceNavAction

    /** Any non-Shiira http(s) host — open in a real browser tab and close the container. */
    data class OpenInBrowserTab(val url: String) : ServiceNavAction

    /** External intent schemes such as `mailto:` and `tel:` — hand off to Android. */
    data class OpenExternalScheme(val uriString: String) : ServiceNavAction
}

/**
 * Pure URL routing classifier for the chrome-less Shiira Services container:
 * - `*.bansify.com` and `bansify.com` stay inside the container.
 * - Any other http(s) host opens in a real browser tab so the user is never trapped.
 * - `mailto:`, `tel:`, and other non-web schemes delegate to the Android system handler.
 */
fun classifyServiceNavigation(rawUrl: String): ServiceNavAction {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return ServiceNavAction.AllowInContainer

    val scheme = trimmed.substringBefore(':', "").lowercase()
    if (scheme == "about" || scheme == "data" || scheme == "blob" || scheme == "javascript") {
        return ServiceNavAction.AllowInContainer
    }
    if (scheme == "mailto" || scheme == "tel") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }
    if (scheme != "http" && scheme != "https") {
        return ServiceNavAction.OpenExternalScheme(trimmed)
    }

    val host = extractHostLowercase(trimmed)
    return if (isShiiraServiceHost(host)) {
        ServiceNavAction.AllowInContainer
    } else {
        ServiceNavAction.OpenInBrowserTab(trimmed)
    }
}

/**
 * Returns true strictly for `bansify.com` and its subdomains (`*.bansify.com`).
 */
fun isShiiraServiceHost(host: String?): Boolean {
    val clean = host?.trim()?.lowercase().orEmpty()
    if (clean.isEmpty()) return false
    return clean == "bansify.com" || clean.endsWith(".bansify.com")
}

/**
 * Removes the `embed=1` query parameter when promoting a service page into a regular browser tab
 * so the site restores its normal browser navigation chrome.
 */
fun stripServiceEmbedParam(url: String): String {
    val trimmed = url.trim()
    if (!trimmed.contains("embed=1")) return trimmed
    val hashIndex = trimmed.indexOf('#')
    val fragment = if (hashIndex >= 0) trimmed.substring(hashIndex) else ""
    val withoutFragment = if (hashIndex >= 0) trimmed.substring(0, hashIndex) else trimmed
    val qIndex = withoutFragment.indexOf('?')
    if (qIndex < 0) return trimmed
    val base = withoutFragment.substring(0, qIndex)
    val query = withoutFragment.substring(qIndex + 1)
    val remainingParams = query.split('&').filter { it.isNotEmpty() && it != "embed=1" }
    return if (remainingParams.isEmpty()) {
        base + fragment
    } else {
        "$base?${remainingParams.joinToString("&")}$fragment"
    }
}

private fun extractHostLowercase(url: String): String {
    val fromJavaUri = runCatching { URI(url).host }.getOrNull()
    if (!fromJavaUri.isNullOrBlank()) return fromJavaUri.lowercase()
    val afterScheme = url.substringAfter("://", "")
    val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
    val hostPort = authority.substringAfterLast('@')
    return hostPort.substringBefore(':').trim().lowercase()
}
