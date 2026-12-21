package com.skonester.shiira.browser.browser.gecko

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.browser.UserAgentUtils
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.GeckoEtpLevel
import com.skonester.shiira.browser.data.SafeBrowsingLevel
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.data.UserAgentPreset
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings

/**
 * Maps Shiira [BrowserSettings] and per-tab flags to Mozilla [GeckoRuntime] and [GeckoSession]
 * settings (Phase 4.3 Privacy & Core Settings Mapper).
 *
 * Enforces AGENTS.md rules:
 * - Rule 7: Cookie acceptance is driven strictly by user settings.
 * - Rule 8: Never block main-frame navigation; GeckoView ETP only blocks subresource trackers.
 * - Incognito tabs always run with `usePrivateMode(true)` in an ephemeral cookie/storage store.
 * - Non-default browser profiles run with an isolated `contextId` so cookies and logins persist
 *   independently per profile without wiping other profiles on switch.
 */
object GeckoSessionSettingsMapper {

    /**
     * Resolves the GeckoView [ContentBlocking.EtpLevel] constant from [BrowserSettings] so
     * Mozilla GeckoView enables native Firefox ETP behavior and built-in WebCompat shims
     * uniformly across all websites.
     */
    fun resolveEtpLevel(settings: BrowserSettings): Int {
        return when (settings.geckoEtpLevel) {
            GeckoEtpLevel.STRICT -> ContentBlocking.EtpLevel.STRICT
            GeckoEtpLevel.STANDARD -> ContentBlocking.EtpLevel.DEFAULT
            GeckoEtpLevel.OFF -> ContentBlocking.EtpLevel.NONE
        }
    }

    /**
     * Resolves the GeckoView [ContentBlocking.AntiTracking] bitmask from [BrowserSettings].
     */
    fun resolveAntiTrackingFlags(settings: BrowserSettings): Int {
        return when (settings.geckoEtpLevel) {
            GeckoEtpLevel.STRICT -> ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP
            GeckoEtpLevel.STANDARD -> if (settings.safeBrowsingLevel == SafeBrowsingLevel.ENHANCED) {
                ContentBlocking.AntiTracking.STRICT or ContentBlocking.AntiTracking.STP
            } else {
                ContentBlocking.AntiTracking.DEFAULT or ContentBlocking.AntiTracking.STP
            }
            GeckoEtpLevel.OFF -> ContentBlocking.AntiTracking.NONE
        }
    }

    fun resolveStrictSocialTrackingProtection(settings: BrowserSettings): Boolean =
        settings.geckoEtpLevel == GeckoEtpLevel.STRICT ||
            (settings.geckoEtpLevel != GeckoEtpLevel.OFF && settings.safeBrowsingLevel == SafeBrowsingLevel.ENHANCED)

    fun resolveCookiePurging(settings: BrowserSettings): Boolean =
        settings.geckoEtpLevel != GeckoEtpLevel.OFF

    /**
     * Resolves the GeckoView [ContentBlocking.CookieBehavior] constant from [BrowserSettings].
     * Respects:
     * - `cookiesEnabled` master switch
     * - `thirdPartyCookiePolicy` (`ALLOW`, `BLOCK_INCOGNITO`, `BLOCK_ALL`)
     * - `geckoTotalCookieProtection` (dFPI dynamic first-party isolation)
     */
    fun resolveCookieBehavior(settings: BrowserSettings, isIncognitoTab: Boolean = false): Int {
        if (!settings.cookiesEnabled) {
            return ContentBlocking.CookieBehavior.ACCEPT_NONE
        }
        return when (settings.thirdPartyCookiePolicy) {
            ThirdPartyCookiePolicy.BLOCK_ALL -> ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> {
                if (isIncognitoTab) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY
                } else if (settings.geckoTotalCookieProtection) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                } else {
                    ContentBlocking.CookieBehavior.ACCEPT_NON_TRACKERS
                }
            }
            ThirdPartyCookiePolicy.ALLOW -> {
                if (settings.geckoTotalCookieProtection) {
                    ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS
                } else {
                    ContentBlocking.CookieBehavior.ACCEPT_ALL
                }
            }
        }
    }

    /**
     * Resolves the GeckoView [ContentBlocking.SafeBrowsing] bitmask from [SafeBrowsingLevel].
     * - [SafeBrowsingLevel.ENHANCED]: Full default bitmask (malware, unwanted, phishing, and
     *   potentially harmful applications/downloads).
     * - [SafeBrowsingLevel.STANDARD]: Core malware, unwanted software, and phishing lists without
     *   aggressive PUA (`HARMFUL`) interstitials.
     * - [SafeBrowsingLevel.NONE]: Safe Browsing disabled.
     */
    fun resolveSafeBrowsingFlags(level: SafeBrowsingLevel): Int {
        return when (level) {
            SafeBrowsingLevel.ENHANCED -> ContentBlocking.SafeBrowsing.DEFAULT
            SafeBrowsingLevel.STANDARD -> ContentBlocking.SafeBrowsing.MALWARE or
                ContentBlocking.SafeBrowsing.UNWANTED or
                ContentBlocking.SafeBrowsing.PHISHING
            SafeBrowsingLevel.NONE -> ContentBlocking.SafeBrowsing.NONE
        }
    }

    /**
     * Resolves whether GeckoView should natively send `Sec-GPC: 1` and expose
     * `navigator.globalPrivacyControl = true`.
     */
    fun resolveGlobalPrivacyControl(settings: BrowserSettings): Boolean =
        settings.doNotTrackEnabled || settings.geckoEtpLevel != GeckoEtpLevel.OFF

    /**
     * Resolves GeckoView `PermissionDelegate.onContentPermissionRequest` outcomes uniformly across
     * all websites (matching Mozilla Firefox behavior without hardcoded domain allowlists):
     * - `PERMISSION_STORAGE_ACCESS`: honors `cookiesEnabled` and `thirdPartyCookiePolicy`
     *   (including `BLOCK_INCOGNITO` in private tabs unless ETP is explicitly bypassed by the user
     *   for the page), and allows `document.requestStorageAccess()` requests in normal browsing
     *   even under Strict ETP so cross-origin SSO/OAuth frames work on every site.
     * - `PERMISSION_TRACKING`: allowed only when ETP is OFF or explicitly bypassed for the page.
     * - `PERMISSION_AUTOPLAY_*`: follows `mediaAutoplayEnabled`.
     */
    fun resolveContentPermissionValue(
        permission: Int,
        pageUri: String?,
        @Suppress("UNUSED_PARAMETER") thirdPartyOrigin: String?,
        privateMode: Boolean,
        settings: BrowserSettings
    ): Int {
        val pageHost = extractHost(pageUri)
        val allowValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
        val denyValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
        val promptValue = GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT

        return when (permission) {
            GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS -> {
                if (!settings.cookiesEnabled || settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_ALL) {
                    return denyValue
                }
                val siteBypassed = pageHost.isNotBlank() && GeckoEngineController.isHostEtpBypassed(pageHost)
                if (privateMode && settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_INCOGNITO) {
                    return if (siteBypassed) allowValue else denyValue
                }
                allowValue
            }
            GeckoSession.PermissionDelegate.PERMISSION_TRACKING -> {
                if (settings.geckoEtpLevel == GeckoEtpLevel.OFF ||
                    (pageHost.isNotBlank() && GeckoEngineController.isHostEtpBypassed(pageHost))
                ) {
                    allowValue
                } else {
                    denyValue
                }
            }
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> allowValue
            GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE ->
                if (settings.mediaAutoplayEnabled) allowValue else denyValue
            else -> promptValue
        }
    }

    private fun extractHost(rawUrl: String?): String {
        if (rawUrl.isNullOrBlank()) return ""
        return (
            runCatching { java.net.URI(rawUrl.trim()).host }.getOrNull()
                ?: runCatching { Uri.parse(rawUrl.trim())?.host }.getOrNull()
            )?.lowercase().orEmpty().trimEnd('.')
    }

    /**
     * Determines whether Gecko Enhanced Tracking Protection should be active for [url] (normal or
     * [isIncognito]) under [settings], strictly honoring internal browser schemes and user-toggled
     * per-domain ETP bypasses in [GeckoEngineController] across all websites uniformly.
     */
    fun shouldUseTrackingProtection(
        url: String,
        isIncognito: Boolean,
        settings: BrowserSettings
    ): Boolean {
        val trimmedUrl = url.trim()
        if (trimmedUrl.startsWith("moz-extension://", ignoreCase = true) ||
            trimmedUrl.startsWith("about:", ignoreCase = true) ||
            trimmedUrl.startsWith("data:", ignoreCase = true) ||
            trimmedUrl.startsWith("resource:", ignoreCase = true) ||
            trimmedUrl.startsWith("chrome:", ignoreCase = true)
        ) {
            return false
        }
        val host = extractHost(trimmedUrl)
        if (host.isNotBlank() && GeckoEngineController.isHostEtpBypassed(host)) {
            return false
        }
        if (isIncognito && settings.thirdPartyCookiePolicy == ThirdPartyCookiePolicy.BLOCK_INCOGNITO) {
            return true
        }
        return settings.geckoEtpLevel != GeckoEtpLevel.OFF
    }

    /**
     * Determines whether Gecko Enhanced Tracking Protection should be active for [tab] at
     * [currentUrl] under [settings].
     */
    fun shouldUseTrackingProtectionForTab(
        tab: BrowserTab,
        settings: BrowserSettings,
        currentUrl: String = tab.url
    ): Boolean = shouldUseTrackingProtection(
        url = currentUrl,
        isIncognito = tab.isIncognito,
        settings = settings
    )

    /**
     * Resolves GeckoView's HTTPS-Only policy from [BrowserSettings.geckoHttpsOnlyMode].
     */
    fun resolveAllowInsecureConnections(settings: BrowserSettings): Int {
        return if (settings.geckoHttpsOnlyMode) {
            org.mozilla.geckoview.GeckoRuntimeSettings.HTTPS_ONLY
        } else {
            org.mozilla.geckoview.GeckoRuntimeSettings.ALLOW_ALL
        }
    }

    /**
     * Returns true when the Android [context] is currently in OS Dark Mode, falling back to
     * [UiModeManager] if `configuration.uiMode` night bits are unspecified.
     */
    fun isSystemInDarkMode(context: Context): Boolean {
        val uiNight = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (uiNight == Configuration.UI_MODE_NIGHT_YES) return true
        if (uiNight == Configuration.UI_MODE_NIGHT_NO) return false
        val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager
        return uiModeManager?.nightMode == UiModeManager.MODE_NIGHT_YES
    }

    /**
     * Maps Shiira [com.skonester.shiira.browser.data.ThemeMode] to GeckoView `prefers-color-scheme`.
     */
    fun resolvePreferredColorScheme(settings: BrowserSettings): Int {
        return when (settings.themeMode) {
            com.skonester.shiira.browser.data.ThemeMode.DARK -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK
            com.skonester.shiira.browser.data.ThemeMode.LIGHT -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
            com.skonester.shiira.browser.data.ThemeMode.SYSTEM -> org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        }
    }

    /**
     * Resolves an explicit GeckoView `preferredColorScheme` ([COLOR_SCHEME_DARK] or
     * [COLOR_SCHEME_LIGHT]) from [settings] and live [isSystemDark] state so websites always see
     * the exact active theme without depending on GeckoView's cached `GeckoSystemStateListener`.
     */
    fun resolveEffectivePreferredColorScheme(
        settings: BrowserSettings,
        isSystemDark: Boolean
    ): Int {
        return if (isWebsiteDarkModeActive(settings, isSystemDark)) {
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_DARK
        } else {
            org.mozilla.geckoview.GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        }
    }

    /**
     * Returns true when websites should render in dark mode (explicit Dark theme, or System theme
     * while the device is currently in dark mode).
     */
    fun isWebsiteDarkModeActive(settings: BrowserSettings, isSystemDark: Boolean): Boolean {
        return when (settings.themeMode) {
            com.skonester.shiira.browser.data.ThemeMode.DARK -> true
            com.skonester.shiira.browser.data.ThemeMode.LIGHT -> false
            com.skonester.shiira.browser.data.ThemeMode.SYSTEM -> isSystemDark
        }
    }

    /**
     * Resolves the GeckoSession contextual cookie/storage jar ID for [profileId].
     * - Incognito tabs always return `null` so `usePrivateMode(true)` handles ephemeral isolation.
     * - The default profile (`profile_personal`) returns `null` so existing default-profile
     *   cookies and logins remain intact across upgrades.
     * - Additional profiles receive their own dedicated `contextId` matching [profileId].
     */
    fun resolveSessionContextId(profileId: String?, isIncognito: Boolean): String? {
        if (isIncognito) return null
        val clean = profileId?.trim().orEmpty()
        if (clean.isBlank() || clean == com.skonester.shiira.browser.data.BrowserProfileStore.DEFAULT_PROFILE_ID) {
            return null
        }
        return clean
    }

    /**
     * Shiira is English-only, so GeckoView reports English BCP-47 locales
     * (`Accept-Language` & `navigator.languages`).
     */
    val DEFAULT_LOCALES: Array<String> = arrayOf("en-US", "en")

    /**
     * Applies runtime-wide [BrowserSettings] to an initialized [GeckoRuntime].
     */
    fun applyRuntimeSettings(
        runtime: GeckoRuntime,
        settings: BrowserSettings,
        @Suppress("UNUSED_PARAMETER") isIncognitoActive: Boolean = false,
        isSystemDark: Boolean? = null
    ) {
        val rs = runtime.settings
        runCatching { rs.javaScriptEnabled = settings.javascriptEnabled }
        runCatching { rs.remoteDebuggingEnabled = settings.isRemoteDebuggingActive }
        runCatching { rs.setAboutConfigEnabled(settings.developerModeUnlocked && settings.developerOptionsEnabled) }
        runCatching { rs.forceUserScalableEnabled = settings.forceEnableZoom }
        runCatching {
            if (rs.automaticFontSizeAdjustment) {
                rs.automaticFontSizeAdjustment = false
            }
            // When JavaScript is enabled, the built-in GeckoView extension applies full-page CSS
            // zoom so text + layout scale cleanly without double-zooming; fall back to native
            // fontSizeFactor when JavaScript is disabled.
            val desiredFactor = if (settings.javascriptEnabled) {
                1.0f
            } else {
                settings.textZoomPercent.coerceIn(50, 200) / 100f
            }
            rs.fontSizeFactor = desiredFactor
        }
        runCatching { rs.setAllowInsecureConnections(resolveAllowInsecureConnections(settings)) }
        val colorScheme = if (isSystemDark != null) {
            resolveEffectivePreferredColorScheme(settings, isSystemDark)
        } else {
            resolvePreferredColorScheme(settings)
        }
        runCatching { rs.setPreferredColorScheme(colorScheme) }
        runCatching { rs.setLocales(DEFAULT_LOCALES) }
        runCatching { rs.setGlobalPrivacyControl(resolveGlobalPrivacyControl(settings)) }
        runCatching { rs.setFingerprintingProtection(settings.geckoResistFingerprinting) }
        GeckoPromptBridge.popupsAllowed = settings.popupsAllowed
        runCatching { rs.contentBlocking.setEnhancedTrackingProtectionLevel(resolveEtpLevel(settings)) }
        runCatching { rs.contentBlocking.setAntiTracking(resolveAntiTrackingFlags(settings)) }
        runCatching { rs.contentBlocking.setStrictSocialTrackingProtection(resolveStrictSocialTrackingProtection(settings)) }
        runCatching { rs.contentBlocking.setCookiePurging(resolveCookiePurging(settings)) }
        runCatching { rs.contentBlocking.setCookieBehavior(resolveCookieBehavior(settings, isIncognitoTab = false)) }
        runCatching { rs.contentBlocking.setCookieBehaviorPrivateMode(resolveCookieBehavior(settings, isIncognitoTab = true)) }
        runCatching { rs.contentBlocking.setSafeBrowsing(resolveSafeBrowsingFlags(settings.safeBrowsingLevel)) }
    }

    /**
     * Resolves an explicit GeckoView `userAgentOverride` string when the user selects a custom
     * or non-default UA preset in Developer Mode, or `null` when standard GeckoView mobile/desktop
     * behavior should be used.
     */
    fun resolveUserAgentOverride(tab: BrowserTab): String? {
        return when (tab.userAgentPreset) {
            UserAgentPreset.DEFAULT -> null
            UserAgentPreset.FIREFOX_ANDROID -> null
            UserAgentPreset.DESKTOP_FIREFOX -> null
            UserAgentPreset.CHROME_ANDROID -> UserAgentUtils.FALLBACK_CHROME_ANDROID_UA
            UserAgentPreset.DESKTOP_CHROME -> UserAgentUtils.FALLBACK_DESKTOP_CHROME_UA
            UserAgentPreset.CUSTOM -> {
                val trimmed = tab.customUserAgent.trim()
                if (UserAgentUtils.isValidCustomUserAgent(trimmed)) trimmed else null
            }
        }
    }

    /**
     * Returns the human-readable effective User-Agent currently active for [tab] (used in Developer
     * Options diagnostics & User-Agent screen).
     */
    fun resolveEffectiveUserAgent(tab: BrowserTab): String {
        resolveUserAgentOverride(tab)?.let { return it }
        val isDesktop = tab.isDesktopSite || tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX
        return GeckoEngineController.buildGeckoUserAgent(isDesktop = isDesktop)
    }

    /**
     * Applies per-tab and global [BrowserSettings] to an open [GeckoSession].
     */
    fun applySessionSettings(
        session: GeckoSession,
        tab: BrowserTab,
        settings: BrowserSettings,
        currentUrl: String = tab.url
    ) {
        runCatching {
            val s = session.settings
            s.allowJavascript = settings.javascriptEnabled
            s.useTrackingProtection = shouldUseTrackingProtectionForTab(tab, settings, currentUrl)
            val wantDesktop = tab.isDesktopSite ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_CHROME ||
                tab.userAgentPreset == UserAgentPreset.DESKTOP_FIREFOX
            s.userAgentMode = if (wantDesktop) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            s.viewportMode = if (wantDesktop) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            s.userAgentOverride = resolveUserAgentOverride(tab)
        }
    }
}
