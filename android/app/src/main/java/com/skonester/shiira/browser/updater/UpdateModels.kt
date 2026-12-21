package com.skonester.shiira.browser.updater

import org.json.JSONObject

/**
 * Metadata for a release published on GitHub, matched to the running build variant
 * (`ShiiraBrowser-v*-Debug.apk` for debug builds, `ShiiraBrowser-v*-Release.apk` for release builds).
 */
data class RemoteRelease(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val assetName: String,
    val isDebugAsset: Boolean,
    val sha256Url: String?,
    val sizeBytes: Long,
    val releaseNotes: String,
    val publishedAt: String,
    val releasePageUrl: String,
    val isPrerelease: Boolean = false
) {
    /**
     * Produces a concise "What's changed" summary from [releaseNotes] while preserving the
     * full markdown body for the expandable notes box.
     */
    val whatsChangedSummary: String
        get() {
            val cleanedLines = releaseNotes
                .lines()
                .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("#").trim() }
                .filter { it.isNotBlank() && !it.startsWith("Full Changelog", ignoreCase = true) }
            if (cleanedLines.isEmpty()) {
                return "Performance improvements, ad-blocker updates, and stability fixes."
            }
            return cleanedLines.take(3).joinToString(" • ").take(240)
        }

    fun toJsonString(): String = JSONObject().apply {
        put("versionName", versionName)
        put("versionCode", versionCode)
        put("apkUrl", apkUrl)
        put("assetName", assetName)
        put("isDebugAsset", isDebugAsset)
        put("sha256Url", sha256Url ?: "")
        put("sizeBytes", sizeBytes)
        put("releaseNotes", releaseNotes)
        put("publishedAt", publishedAt)
        put("releasePageUrl", releasePageUrl)
        put("isPrerelease", isPrerelease)
    }.toString()

    companion object {
        fun fromJsonString(raw: String?): RemoteRelease? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val versionName = obj.optString("versionName", "").trim()
                val apkUrl = obj.optString("apkUrl", "").trim()
                val releasePageUrl = obj.optString("releasePageUrl", "").trim()
                if (versionName.isEmpty() || (apkUrl.isEmpty() && releasePageUrl.isEmpty())) {
                    return null
                }
                RemoteRelease(
                    versionName = versionName,
                    versionCode = obj.optInt("versionCode", UpdateChecker.inferVersionCode(versionName)),
                    apkUrl = apkUrl,
                    assetName = obj.optString("assetName", ""),
                    isDebugAsset = obj.optBoolean("isDebugAsset", false),
                    sha256Url = obj.optString("sha256Url", "").takeIf { it.isNotBlank() },
                    sizeBytes = obj.optLong("sizeBytes", 0L),
                    releaseNotes = obj.optString("releaseNotes", ""),
                    publishedAt = obj.optString("publishedAt", ""),
                    releasePageUrl = releasePageUrl,
                    isPrerelease = obj.optBoolean("isPrerelease", false)
                )
            }.getOrNull()
        }
    }
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(
        val release: RemoteRelease,
        val fromPlay: Boolean,
        val isOfflineCached: Boolean = false
    ) : UpdateState
    data class Downloading(
        val progress: Float,
        val release: RemoteRelease? = null,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L
    ) : UpdateState
    data class ReadyToInstall(
        val version: String,
        val apkPath: String,
        val release: RemoteRelease? = null
    ) : UpdateState
    data class Failed(
        val message: String,
        val release: RemoteRelease? = null
    ) : UpdateState
}

/**
 * Published release summary fetched from GitHub Releases for the in-app Updates & Alerts center.
 */
data class ReleaseAnnouncement(
    val tag: String,
    val title: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isPrerelease: Boolean = false
) {
    val cleanTag: String
        get() = tag.removePrefix("v").trim()

    val summaryText: String
        get() {
            val cleaned = body.lines()
                .map { it.trim().removePrefix("-").removePrefix("*").removePrefix("#").trim() }
                .filter { it.isNotBlank() && !it.startsWith("Full Changelog", ignoreCase = true) }
            return if (cleaned.isEmpty()) {
                "Stability improvements, engine refinements, and security updates."
            } else {
                cleaned.take(3).joinToString(" • ").take(240)
            }
        }
}
