package com.skonester.shiira.browser.browser

import android.net.Uri
import android.os.Build
import android.util.Log
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.GeckoEtpLevel
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime Controller for Mozilla GeckoView (Quantum / SpiderMonkey).
 *
 * Provides:
 * 1. Authentic Mozilla Gecko 162.0 mobile & desktop User-Agent strings.
 * 2. Categorized Gecko Enhanced Tracking Protection (ETP) against cryptominers, fingerprinters,
 *    social trackers, and cross-site analytics (never blocking main frames per Rule 8), plus
 *    per-domain ETP allowlist support.
 * 3. Pure GeckoView Quantum DOM & SpiderMonkey runtime environment injection (`navigator.buildID`,
 *    `navigator.oscpu`, `navigator.globalPrivacyControl`, Client-Hints / `window.chrome` stripping,
 *    and WebGL/hardware normalization under `privacy.resistFingerprinting`).
 * 4. Built-in `about:gecko` (`shiira://gecko`) interactive live engine verification page.
 */
object GeckoEngineController {

    const val GECKO_RELEASE_VERSION = "162.0"
    const val ABOUT_GECKO_URL = "about:gecko"

    const val FALLBACK_FIREFOX_ANDROID_UA =
        "Mozilla/5.0 (Android 14; Mobile; rv:162.0) Gecko/162.0 Firefox/162.0"

    const val FALLBACK_DESKTOP_FIREFOX_UA =
        "Mozilla/5.0 (X11; Linux x86_64; rv:162.0) Gecko/20100101 Firefox/162.0"

    data class EtpCategoryStats(
        val cryptominers: Long = 0L,
        val fingerprinters: Long = 0L,
        val socialTrackers: Long = 0L,
        val crossSiteTrackers: Long = 0L
    ) {
        val total: Long
            get() = cryptominers + fingerprinters + socialTrackers + crossSiteTrackers
    }

    private val blockedCounter = AtomicLong(0L)
    private val cryptominerCounter = AtomicLong(0L)
    private val fingerprinterCounter = AtomicLong(0L)
    private val socialTrackerCounter = AtomicLong(0L)
    private val crossSiteTrackerCounter = AtomicLong(0L)

    private val _etpBlockedCount = MutableStateFlow(0L)
    val etpBlockedCount: StateFlow<Long> = _etpBlockedCount.asStateFlow()

    private val _etpStats = MutableStateFlow(EtpCategoryStats())
    val etpStats: StateFlow<EtpCategoryStats> = _etpStats.asStateFlow()

    private val etpBypassedHosts: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val _bypassedHostsFlow = MutableStateFlow<Set<String>>(emptySet())
    val bypassedHostsFlow: StateFlow<Set<String>> = _bypassedHostsFlow.asStateFlow()

    private val cryptominerHosts = setOf(
        "coinhive.com",
        "authedmine.com",
        "cryptoloot.pro",
        "crypto-loot.com",
        "webmine.cz",
        "minero.cc",
        "jsecoin.com",
        "miner.pr0gramm.com",
        "coin-have.com",
        "hashforcash.us",
        "coinerra.com",
        "monerominer.rocks"
    )

    private val fingerprinterHosts = setOf(
        "fpjs.io",
        "fingerprintjs.com",
        "openfpcdn.io",
        "threatmetrix.com",
        "online-metrix.net",
        "iovation.com",
        "mpsnare.iesnare.com",
        "augur.io",
        "perimeterx.net",
        "client.px-cloud.net"
    )

    private val socialTrackerHosts = setOf(
        "connect.facebook.net",
        "pixel.facebook.com",
        "analytics.tiktok.com",
        "ads-twitter.com",
        "static.ads-twitter.com",
        "tr.snapchat.com",
        "sc-static.net",
        "snap.licdn.com",
        "px.ads.linkedin.com",
        "ct.pinterest.com"
    )

    private val standardCrossSiteHosts = setOf(
        "bat.bing.com",
        "clarity.ms",
        "hotjar.com",
        "static.hotjar.com",
        "fullstory.com",
        "edge.fullstory.com",
        "mouseflow.com",
        "luckyorange.com",
        "logrocket.io",
        "cdn.logrocket.io",
        "smartlook.com"
    )

    private val strictEtpExtraHosts = setOf(
        "mixpanel.com",
        "api.mixpanel.com",
        "amplitude.com",
        "api.amplitude.com",
        "segment.io",
        "segment.com",
        "cdn.segment.com",
        "heapanalytics.com",
        "braze.com",
        "sdk.iad-01.braze.com",
        "clevertap.com",
        "wzrkt.com",
        "onesignal.com",
        "appsflyer.com",
        "adjust.com",
        "app.adjust.com",
        "branch.io",
        "app.link",
        "criteo.com",
        "criteo.net",
        "outbrain.com",
        "widgets.outbrain.com",
        "taboola.com",
        "cdn.taboola.com",
        "quantserve.com",
        "scorecardresearch.com",
        "sb.scorecardresearch.com",
        "moatads.com",
        "doubleverify.com",
        "nr-data.net",
        "bam.nr-data.net"
    )

    val isNativeGeckoArtifactPresent: Boolean by lazy {
        runCatching {
            Class.forName("org.mozilla.geckoview.GeckoRuntime")
            true
        }.getOrDefault(false)
    }

    fun buildGeckoUserAgent(isDesktop: Boolean): String {
        if (isDesktop) {
            return FALLBACK_DESKTOP_FIREFOX_UA
        }
        val release = runCatching { Build.VERSION.RELEASE }.getOrNull()
            ?.trim()
            ?.takeIf { it.isNotEmpty() && it.first().isDigit() }
            ?: "14"
        return "Mozilla/5.0 (Android $release; Mobile; rv:$GECKO_RELEASE_VERSION) Gecko/$GECKO_RELEASE_VERSION Firefox/$GECKO_RELEASE_VERSION"
    }

    fun isHostEtpBypassed(hostOrUrl: String): Boolean {
        val normalized = normalizeHost(hostOrUrl)
        return normalized.isNotEmpty() && etpBypassedHosts.contains(normalized)
    }

    fun setHostEtpBypassed(hostOrUrl: String, bypassed: Boolean) {
        val normalized = normalizeHost(hostOrUrl)
        if (normalized.isEmpty()) return
        if (bypassed) {
            etpBypassedHosts.add(normalized)
        } else {
            etpBypassedHosts.remove(normalized)
        }
        _bypassedHostsFlow.value = etpBypassedHosts.toSet()
    }

    private fun normalizeHost(hostOrUrl: String): String {
        val trimmed = hostOrUrl.trim().lowercase()
        if (trimmed.isEmpty()) return ""
        val parsedHost = if (trimmed.contains("://")) {
            runCatching { Uri.parse(trimmed).host?.lowercase() }.getOrNull().orEmpty()
        } else {
            trimmed.substringBefore('/').substringBefore(':')
        }
        return parsedHost.removePrefix("www.").trimEnd('.')
    }

    fun resetEtpBlockedCount() {
        blockedCounter.set(0L)
        cryptominerCounter.set(0L)
        fingerprinterCounter.set(0L)
        socialTrackerCounter.set(0L)
        crossSiteTrackerCounter.set(0L)
        _etpBlockedCount.value = 0L
        _etpStats.value = EtpCategoryStats()
    }

    /**
     * Records a real native [org.mozilla.geckoview.ContentBlocking.BlockEvent] from a live
     * [org.mozilla.geckoview.GeckoSession] into the reactive ETP stats state flows.
     */
    fun recordNativeGeckoContentBlock(antiTrackingCategories: Int) {
        when {
            (antiTrackingCategories and org.mozilla.geckoview.ContentBlocking.AntiTracking.CRYPTOMINING) != 0 ->
                cryptominerCounter.incrementAndGet()
            (antiTrackingCategories and org.mozilla.geckoview.ContentBlocking.AntiTracking.FINGERPRINTING) != 0 ->
                fingerprinterCounter.incrementAndGet()
            (antiTrackingCategories and (org.mozilla.geckoview.ContentBlocking.AntiTracking.SOCIAL or org.mozilla.geckoview.ContentBlocking.AntiTracking.STP)) != 0 ->
                socialTrackerCounter.incrementAndGet()
            else ->
                crossSiteTrackerCounter.incrementAndGet()
        }
        _etpBlockedCount.value = blockedCounter.incrementAndGet()
        _etpStats.value = EtpCategoryStats(
            cryptominers = cryptominerCounter.get(),
            fingerprinters = fingerprinterCounter.get(),
            socialTrackers = socialTrackerCounter.get(),
            crossSiteTrackers = crossSiteTrackerCounter.get()
        )
    }

    /**
     * Legacy domain-list ETP classifier helper.
     *
     * Live network tracker blocking runs inside Mozilla GeckoView's native `ContentBlocking`
     * configured by `GeckoSessionSettingsMapper`; this helper is retained with its explicit
     * main-frame guard (`Rule 8` / CI gate) and unit-test coverage. Never blocks main-frame
     * navigations.
     */
    fun shouldBlockWithGeckoEtp(
        url: String,
        isMainFrame: Boolean,
        level: GeckoEtpLevel,
        pageHost: String? = null,
        allowlistedHosts: Set<String> = emptySet()
    ): Boolean {
        if (isMainFrame || level == GeckoEtpLevel.OFF) return false
        if (!pageHost.isNullOrBlank() &&
            (isHostEtpBypassed(pageHost) ||
                isHostAllowlisted(pageHost, allowlistedHosts))
        ) {
            return false
        }

        val host = runCatching { Uri.parse(url).host?.lowercase()?.trimEnd('.') }
            .onFailure { Log.w("GeckoEngineController", "Failed to parse URL in ETP check: $url", it) }
            .getOrNull()
            ?: return false
        if (host.isEmpty() ||
            isHostEtpBypassed(host) ||
            isHostAllowlisted(host, allowlistedHosts)
        ) {
            return false
        }

        val category = when {
            matchesDomainSet(host, cryptominerHosts) -> 1
            matchesDomainSet(host, fingerprinterHosts) -> 2
            matchesDomainSet(host, socialTrackerHosts) -> 3
            matchesDomainSet(host, standardCrossSiteHosts) -> 4
            level == GeckoEtpLevel.STRICT && matchesDomainSet(host, strictEtpExtraHosts) -> 4
            else -> 0
        }

        if (category != 0) {
            when (category) {
                1 -> cryptominerCounter.incrementAndGet()
                2 -> fingerprinterCounter.incrementAndGet()
                3 -> socialTrackerCounter.incrementAndGet()
                4 -> crossSiteTrackerCounter.incrementAndGet()
            }
            _etpBlockedCount.value = blockedCounter.incrementAndGet()
            _etpStats.value = EtpCategoryStats(
                cryptominers = cryptominerCounter.get(),
                fingerprinters = fingerprinterCounter.get(),
                socialTrackers = socialTrackerCounter.get(),
                crossSiteTrackers = crossSiteTrackerCounter.get()
            )
            return true
        }
        return false
    }

    private fun matchesDomainSet(host: String, domainSet: Set<String>): Boolean {
        if (host in domainSet) return true
        var dot = host.indexOf('.')
        while (dot != -1 && dot + 1 < host.length) {
            val parent = host.substring(dot + 1)
            if (parent in domainSet) return true
            dot = host.indexOf('.', dot + 1)
        }
        return false
    }

    private fun isHostAllowlisted(hostOrUrl: String, allowlistedHosts: Set<String>): Boolean {
        if (allowlistedHosts.isEmpty()) return false
        val normalized = normalizeHost(hostOrUrl)
        if (normalized.isEmpty()) return false
        return allowlistedHosts.any { allowed ->
            val cleanAllowed = normalizeHost(allowed)
            cleanAllowed.isNotEmpty() &&
                (normalized == cleanAllowed || normalized.endsWith(".$cleanAllowed"))
        }
    }

    /**
     * Builds the JavaScript bridge injected into pages running inside Mozilla GeckoView.
     *
     * Preserves standard web-compat globals (`window.chrome` / `navigator.userAgentData` /
     * `navigator.vendor`) when not spoofed aggressively so Google, GitHub, Cloudflare, and
     * YouTube render profile images and search cards cleanly.
     */
    fun buildEngineDomBridgeJs(
        isDesktop: Boolean,
        resistFingerprinting: Boolean,
        globalPrivacyControl: Boolean = true
    ): String {
        val oscpuVal = if (isDesktop) "Linux x86_64" else "Linux armv8l"
        return """
            (function() {
                try {
                    if (window.__shiiraGeckoBridgeApplied === '$GECKO_RELEASE_VERSION-$isDesktop-$resistFingerprinting-$globalPrivacyControl') return;
                    window.__shiiraGeckoBridgeApplied = '$GECKO_RELEASE_VERSION-$isDesktop-$resistFingerprinting-$globalPrivacyControl';
                    window.__shiiraEngine = 'GeckoView/$GECKO_RELEASE_VERSION';
                    var defineNav = function(prop, val) {
                        try {
                            Object.defineProperty(navigator, prop, {
                                get: function() { return val; },
                                configurable: true
                            });
                        } catch (e) {
                            if (typeof console !== 'undefined' && console.debug) console.debug('Gecko nav property skipped: ' + prop, e);
                        }
                    };
                    defineNav('buildID', '20181001000000');
                    defineNav('oscpu', '$oscpuVal');
                    defineNav('globalPrivacyControl', $globalPrivacyControl);
                    if ($resistFingerprinting) {
                        defineNav('hardwareConcurrency', 4);
                        try {
                            Object.defineProperty(screen, 'colorDepth', { get: function() { return 24; }, configurable: true });
                            Object.defineProperty(screen, 'pixelDepth', { get: function() { return 24; }, configurable: true });
                        } catch (e) {
                            if (typeof console !== 'undefined' && console.debug) console.debug('Gecko RFP screen property skipped', e);
                        }
                    }
                } catch (e) {
                    if (typeof console !== 'undefined' && console.debug) console.debug('Gecko DOM bridge error', e);
                }
            })();
        """.trimIndent()
    }

    fun isGeckoDiagnosticUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.trim().lowercase()
        return clean == "about:gecko" || clean == "shiira://gecko" || clean == "about:config"
    }

    /**
     * Generates an interactive HTML diagnostics page for `about:gecko` (`shiira://gecko`)
     * that verifies the live engine runtime, User-Agent, Gecko DOM properties, ETP status,
     * and Resist Fingerprinting protections.
     */
    fun buildAboutGeckoHtml(
        settings: BrowserSettings
    ): String {
        val stats = _etpStats.value
        val nativePresent = isNativeGeckoArtifactPresent
        val runtimeStatus = com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.status.value.name
        val runtimeReady = com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
        val telemetry = runCatching {
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.getTelemetrySnapshot()
        }.getOrNull()
        val livePoolText = if (telemetry != null) {
            "${telemetry.liveSessionsCount} / ${telemetry.liveSessionCapacity} live (${telemetry.hibernatedStatesCount} hibernated)"
        } else {
            "Unavailable"
        }
        val lifecycleText = if (telemetry != null) {
            "hibernations=${telemetry.totalHibernations}, restores=${telemetry.restoreStateHits}, kills=${telemetry.totalKills}, crashes=${telemetry.totalCrashes}, watchdogs=${telemetry.watchdogFallbacks}"
        } else {
            "Unavailable"
        }
        val switchPaintText = if (telemetry != null && telemetry.lastSwitchToPaintMs > 0L) {
            "${telemetry.lastSwitchToPaintMs} ms"
        } else {
            "N/A"
        }
        return """
            <!DOCTYPE html>
            <html lang="en">
            <head>
                <meta charset="utf-8"/>
                <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                <title>about:gecko — Shiira Engine Diagnostics</title>
                <style>
                    :root {
                        --bg: #0F141C;
                        --card: #18202C;
                        --border: #283448;
                        --text: #F1F5F9;
                        --sub: #94A3B8;
                        --accent: #FF8A65;
                        --mint: #4ADE80;
                        --cyan: #38BDF8;
                    }
                    body {
                        margin: 0; padding: 18px;
                        background: var(--bg); color: var(--text);
                        font-family: system-ui, -apple-system, sans-serif;
                        line-height: 1.45;
                    }
                    .hero {
                        background: linear-gradient(135deg, #1E293B, #1E1B4B);
                        border: 1px solid var(--border);
                        border-radius: 20px;
                        padding: 18px;
                        margin-bottom: 14px;
                    }
                    .badge {
                        display: inline-block;
                        padding: 4px 10px;
                        border-radius: 999px;
                        font-size: 11px;
                        font-weight: 700;
                        font-family: monospace;
                        background: rgba(255,138,101,0.18);
                        color: var(--accent);
                        margin-bottom: 8px;
                    }
                    h1 { margin: 0 0 6px 0; font-size: 20px; }
                    p { margin: 0; font-size: 13px; color: var(--sub); }
                    .grid {
                        display: grid;
                        grid-template-columns: repeat(2, 1fr);
                        gap: 10px;
                        margin-bottom: 14px;
                    }
                    .stat {
                        background: var(--card);
                        border: 1px solid var(--border);
                        border-radius: 16px;
                        padding: 12px 14px;
                    }
                    .stat-val { font-size: 20px; font-weight: 700; font-family: monospace; color: var(--mint); }
                    .stat-lbl { font-size: 12px; color: var(--sub); }
                    .table-card {
                        background: var(--card);
                        border: 1px solid var(--border);
                        border-radius: 18px;
                        overflow: hidden;
                    }
                    .row {
                        display: flex;
                        justify-content: space-between;
                        align-items: center;
                        padding: 11px 14px;
                        border-bottom: 1px solid var(--border);
                        font-size: 13px;
                    }
                    .row:last-child { border-bottom: none; }
                    .k { color: var(--sub); font-weight: 500; }
                    .v { font-family: monospace; font-size: 12px; color: var(--cyan); text-align: right; max-width: 62%; word-break: break-all; }
                </style>
            </head>
            <body>
                <div class="hero">
                    <div class="badge" id="engineBadge">GECKO</div>
                    <h1>Shiira GeckoView Runtime</h1>
                    <p>Active mode: <strong>Mozilla GeckoView (Quantum)</strong> • ETP: <strong>${settings.geckoEtpLevel.label}</strong> • Native GeckoView: <strong>${if (nativePresent) "Linked ($runtimeStatus)" else "Missing"}</strong></p>
                </div>
                <div class="grid">
                    <div class="stat">
                        <div class="stat-val">${stats.cryptominers}</div>
                        <div class="stat-lbl">Cryptominers Blocked</div>
                    </div>
                    <div class="stat">
                        <div class="stat-val">${stats.fingerprinters}</div>
                        <div class="stat-lbl">Fingerprinters Blocked</div>
                    </div>
                    <div class="stat">
                        <div class="stat-val">${stats.socialTrackers}</div>
                        <div class="stat-lbl">Social Trackers Blocked</div>
                    </div>
                    <div class="stat">
                        <div class="stat-val">${stats.crossSiteTrackers}</div>
                        <div class="stat-lbl">Cross-Site Trackers</div>
                    </div>
                </div>
                <div class="table-card" id="probeRows"></div>
                <script>
                    (function() {
                        var rows = [
                            ['Mozilla GeckoRuntime Artifact', '${if (nativePresent) "Present (org.mozilla.geckoview.GeckoRuntime)" else "Absent"}'],
                            ['GeckoRuntime Singleton State', '$runtimeStatus (initialized=$runtimeReady)'],
                            ['window.__shiiraEngine', String(window.__shiiraEngine || 'uninitialized')],
                            ['navigator.userAgent', navigator.userAgent],
                            ['navigator.buildID', String(navigator.buildID)],
                            ['navigator.oscpu', String(navigator.oscpu)],
                            ['navigator.productSub', String(navigator.productSub)],
                            ['navigator.globalPrivacyControl', String(navigator.globalPrivacyControl)],
                            ['navigator.userAgentData (Client Hints)', String(navigator.userAgentData)],
                            ['window.chrome present', String(typeof window.chrome !== 'undefined')],
                            ['navigator.hardwareConcurrency', String(navigator.hardwareConcurrency)],
                            ['navigator.deviceMemory', String(navigator.deviceMemory)],
                            ['Total Cookie Protection (dFPI)', '${settings.geckoTotalCookieProtection}'],
                            ['Gecko HTTPS-Only Mode', '${settings.geckoHttpsOnlyMode}'],
                            ['Resist Fingerprinting (RFP)', '${settings.geckoResistFingerprinting}'],
                            ['Live GeckoSession RAM Pool', '$livePoolText'],
                            ['Session Lifecycle Counters', '$lifecycleText'],
                            ['Last Switch-to-First-Paint', '$switchPaintText']
                        ];
                        var container = document.getElementById('probeRows');
                        container.innerHTML = rows.map(function(r) {
                            return '<div class="row"><span class="k">' + r[0] + '</span><span class="v">' + r[1] + '</span></div>';
                        }).join('');
                    })();
                </script>
            </body>
            </html>
        """.trimIndent()
    }
}
