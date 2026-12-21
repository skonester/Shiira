package com.skonester.shiira.browser.browser

import com.skonester.shiira.browser.data.UserAgentPreset

/**
 * User-agent handling and normalization utilities for Shiira.
 *
 * Strips legacy embedded tokens (`; wv` / `Version/4.0`) if present in an upstream or custom UA
 * string and constructs desktop or mobile presets cleanly so bot-protection checks do not treat
 * user-driven browsing as an embedded app frame.
 */
object UserAgentUtils {

    const val FALLBACK_CHROME_ANDROID_UA =
        "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    const val FALLBACK_DESKTOP_CHROME_UA =
        "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    /**
     * Removes legacy embedded container markers (`; wv`, `Version/4.0`) while keeping the engine version.
     * Safe to call twice; returns the input unchanged if it carries neither marker.
     */
    fun normalize(rawUserAgent: String): String {
        var ua = rawUserAgent
        ua = ua.replace("; wv)", ")")
        ua = ua.replace("; wv;", ";")
        ua = ua.replace(" wv)", ")")
        ua = ua.replace("Version/4.0 ", "")
        return ua.trim()
    }

    /**
     * Builds a desktop UA from the device's own UA so the engine version always matches.
     * Returns [mobileUserAgent] unchanged when it cannot find the platform section.
     */
    fun toDesktop(mobileUserAgent: String): String {
        val versionPart = mobileUserAgent.substringAfter("(KHTML, like Gecko)", "")
            .trim()
            .replace(" Mobile", "")
        if (versionPart.isBlank()) return mobileUserAgent
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) $versionPart"
    }

    /**
     * Builds a clean Chrome Android UA (using Chrome's reduced platform token `Linux; Android 10; K`)
     * while preserving the device's real Chromium version when present.
     */
    fun toChromeAndroid(deviceUserAgent: String): String {
        val normalized = normalize(deviceUserAgent)
        val chromeMatch = Regex("Chrome/([0-9.]+)").find(normalized)?.groupValues?.getOrNull(1)
        val chromeVersion = chromeMatch?.takeIf { it.isNotBlank() } ?: "131.0.0.0"
        return "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVersion Mobile Safari/537.36"
    }

    /**
     * Validates a custom user-agent string entered in Developer Mode.
     * Must look like a browser UA (contains a product/version slash token, reasonable length, no control chars).
     */
    fun isValidCustomUserAgent(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.length < 8 || trimmed.length > 512) return false
        if (trimmed.any { it == '\n' || it == '\r' || it.code < 32 }) return false
        val slashIndex = trimmed.indexOf('/')
        return slashIndex in 1 until trimmed.lastIndex
    }

    /**
     * Resolves a per-tab [UserAgentPreset] into the effective User-Agent string.
     * - [UserAgentPreset.DEFAULT] restores the normalized device UA.
     * - [UserAgentPreset.CHROME_ANDROID] returns a Chrome Android mobile UA with the engine version.
     * - [UserAgentPreset.DESKTOP_CHROME] returns a Desktop Chrome UA with the engine version.
     * - [UserAgentPreset.CUSTOM] returns [customUserAgent] if valid, otherwise falls back to [deviceDefaultUa].
     */
    fun resolvePreset(
        preset: UserAgentPreset,
        deviceDefaultUa: String,
        customUserAgent: String = ""
    ): String {
        val baseUa = normalize(deviceDefaultUa).ifBlank { FALLBACK_CHROME_ANDROID_UA }
        return when (preset) {
            UserAgentPreset.DEFAULT -> baseUa
            UserAgentPreset.CHROME_ANDROID -> toChromeAndroid(baseUa)
            UserAgentPreset.DESKTOP_CHROME -> {
                val desktop = toDesktop(baseUa)
                if (desktop != baseUa && desktop.contains("X11; Linux x86_64")) {
                    desktop
                } else {
                    FALLBACK_DESKTOP_CHROME_UA
                }
            }
            UserAgentPreset.FIREFOX_ANDROID -> GeckoEngineController.buildGeckoUserAgent(isDesktop = false)
            UserAgentPreset.DESKTOP_FIREFOX -> GeckoEngineController.buildGeckoUserAgent(isDesktop = true)
            UserAgentPreset.CUSTOM -> {
                if (isValidCustomUserAgent(customUserAgent)) {
                    customUserAgent.trim()
                } else {
                    baseUa
                }
            }
        }
    }

    /** Extracts the Chromium major version number from a User-Agent string, or "Unknown" if absent. */
    fun extractChromiumMajorVersion(userAgent: String): String {
        val match = Regex("Chrome/(\\d+)\\.").find(userAgent)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: "Unknown"
    }
}
