package com.skonester.shiira.browser.data

import java.io.IOException
import java.net.URI

/**
 * Shiira for Android is a fork of Bansify Browser. Bansify's own servers
 * (account sign-in, sync, reports, notifications, avatars on *.bansify.com)
 * belong to that project and are never contacted by Shiira; PairDrop, in
 * a normal tab, is Shiira's only cross-device channel. The inherited self-updater is
 * off too until Shiira publishes its own Android release feed.
 *
 * Every inherited network call that could reach those services passes through
 * here first, so a leftover screen or background job fails closed.
 */
object UpstreamServices {
    const val UPDATER_ENABLED = false

    fun isBansifyHost(url: String): Boolean {
        val host = runCatching { URI(url.trim()).host }.getOrNull()?.lowercase()?.trimEnd('.') ?: return false
        return host == "bansify.com" || host.endsWith(".bansify.com")
    }

    /** Throws for any URL on bansify.com or its subdomains. */
    fun requireAllowed(url: String) {
        if (isBansifyHost(url)) throw IOException("Bansify services are not available in Shiira")
    }

    /** Throws while the updater is disabled. */
    fun requireUpdater() {
        if (!UPDATER_ENABLED) throw IOException("Updates are not available in this Shiira build")
    }
}
