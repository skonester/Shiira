package com.skonester.shiira.browser.browser

import android.graphics.Bitmap
import com.skonester.shiira.browser.data.WebAppManifestInfo
import org.json.JSONObject
import java.net.URI

/**
 * Inspects `<link rel="manifest">` and parses Web App Manifest metadata (`name`, `short_name`,
 * `icons`, `theme_color`, `start_url`) for the "Add to Home screen" (honest PWA-lite) feature.
 */
object WebManifestParser {

    /**
     * JavaScript snippet that extracts the manifest link URL, page icon links, theme-color meta,
     * and inline page metadata. If a `<link rel="manifest">` is present, we also fetch its JSON
     * on the Android side or resolve its relative fields cleanly.
     */
    val INSPECT_PAGE_MANIFEST_JS: String = """
        (function() {
            var manifestLink = document.querySelector('link[rel="manifest"]');
            var manifestHref = manifestLink ? manifestLink.href : '';
            var iconLink = document.querySelector('link[rel="apple-touch-icon"], link[rel="icon"], link[rel="shortcut icon"]');
            var iconHref = iconLink ? iconLink.href : '';
            var themeMeta = document.querySelector('meta[name="theme-color"]');
            var themeColor = themeMeta ? (themeMeta.getAttribute('content') || '') : '';
            return JSON.stringify({
                manifestUrl: manifestHref || '',
                pageTitle: document.title || '',
                pageUrl: window.location.href || '',
                pageIconUrl: iconHref || '',
                themeColor: themeColor || ''
            });
        })();
    """.trimIndent()

    /**
     * Parses a raw Web App Manifest JSON string (`manifest.webmanifest` / `manifest.json`)
     * against the base URL and fallback page metadata.
     */
    fun parseManifestJson(
        manifestJson: String?,
        manifestBaseUrl: String,
        fallbackTitle: String,
        fallbackUrl: String,
        fallbackIconUrl: String? = null,
        fallbackThemeColor: String? = null,
        fallbackFavicon: Bitmap? = null
    ): WebAppManifestInfo {
        val cleanFallbackTitle = fallbackTitle.trim().ifBlank {
            UrlUtils.extractShortDomain(fallbackUrl).ifBlank { "Shiira Shortcut" }
        }
        if (manifestJson.isNullOrBlank()) {
            return WebAppManifestInfo(
                name = cleanFallbackTitle,
                shortName = cleanFallbackTitle,
                startUrl = fallbackUrl,
                iconUrl = fallbackIconUrl?.takeIf { it.isNotBlank() },
                iconBitmap = fallbackFavicon,
                themeColor = fallbackThemeColor?.takeIf { it.isNotBlank() },
                hasManifest = false
            )
        }

        return runCatching {
            val obj = JSONObject(manifestJson)
            val rawName = obj.optString("name", "").trim()
            val rawShortName = obj.optString("short_name", "").trim()
            val resolvedName = rawName.ifBlank { rawShortName.ifBlank { cleanFallbackTitle } }
            val resolvedShortName = rawShortName.ifBlank { resolvedName }

            val rawStartUrl = obj.optString("start_url", "").trim()
            val resolvedStartUrl = resolveRelativeUrl(
                baseUrl = manifestBaseUrl.ifBlank { fallbackUrl },
                relativeOrAbsolute = rawStartUrl
            ).ifBlank { fallbackUrl }

            val rawThemeColor = obj.optString("theme_color", "").trim()
                .ifBlank { fallbackThemeColor.orEmpty() }
                .takeIf { it.isNotBlank() }

            var bestIconSrc = ""
            var bestIconSize = -1
            val iconsArray = obj.optJSONArray("icons")
            if (iconsArray != null) {
                for (i in 0 until iconsArray.length()) {
                    val iconObj = iconsArray.optJSONObject(i) ?: continue
                    val src = iconObj.optString("src", "").trim()
                    if (src.isBlank()) continue
                    val sizesStr = iconObj.optString("sizes", "").trim()
                    val parsedSize = sizesStr
                        .split(" ", "x", "X")
                        .mapNotNull { it.toIntOrNull() }
                        .maxOrNull() ?: 0
                    if (parsedSize >= bestIconSize) {
                        bestIconSize = parsedSize
                        bestIconSrc = src
                    }
                }
            }

            val resolvedIconUrl = if (bestIconSrc.isNotBlank()) {
                resolveRelativeUrl(manifestBaseUrl.ifBlank { fallbackUrl }, bestIconSrc)
            } else {
                fallbackIconUrl.orEmpty()
            }.takeIf { it.isNotBlank() }

            WebAppManifestInfo(
                name = resolvedName,
                shortName = resolvedShortName,
                startUrl = resolvedStartUrl,
                iconUrl = resolvedIconUrl,
                iconBitmap = fallbackFavicon,
                themeColor = rawThemeColor,
                hasManifest = true
            )
        }.getOrElse {
            WebAppManifestInfo(
                name = cleanFallbackTitle,
                shortName = cleanFallbackTitle,
                startUrl = fallbackUrl,
                iconUrl = fallbackIconUrl?.takeIf { it.isNotBlank() },
                iconBitmap = fallbackFavicon,
                themeColor = fallbackThemeColor?.takeIf { it.isNotBlank() },
                hasManifest = false
            )
        }
    }

    fun resolveRelativeUrl(baseUrl: String, relativeOrAbsolute: String): String {
        val trimmed = relativeOrAbsolute.trim()
        if (trimmed.isBlank()) return baseUrl
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        return runCatching {
            URI(baseUrl).resolve(trimmed).toString()
        }.getOrDefault(baseUrl)
    }
}
