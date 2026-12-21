package com.skonester.shiira.browser.updater

import com.skonester.shiira.browser.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Checks GitHub Releases (`skonester/Shiira`) for a build newer than the installed one,
 * matching the exact build variant (`BuildConfig.DEBUG` -> `*-Debug.apk`,
 * `!BuildConfig.DEBUG` -> `*-Release.apk`) and never offering `.aab` bundles on device.
 */
object UpdateChecker {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/skonester/Shiira/releases/latest"
    private const val RELEASES_LIST_URL =
        "https://api.github.com/repos/skonester/Shiira/releases?per_page=15"
    private const val MAX_RELEASE_JSON_BYTES = 2 * 1024 * 1024

    internal fun isTrustedReleaseAssetUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (!uri.userInfo.isNullOrEmpty()) return false
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return false
        return host == "github.com" ||
            host.endsWith(".github.com") ||
            host.endsWith(".githubusercontent.com")
    }

    @Volatile
    private var cachedEtag: String? = null

    @Volatile
    private var cachedReleaseJson: String? = null

    @Volatile
    private var cachedListEtag: String? = null

    @Volatile
    private var cachedListJson: String? = null

    private fun defaultSupportedAbis(): List<String> =
        runCatching { android.os.Build.SUPPORTED_ABIS?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .map { it.lowercase(Locale.US) }
            .filter { it.isNotBlank() }

    private val knownAbiTags = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    private fun detectAbiTag(lowerAssetName: String): String? {
        // Check x86_64 before x86 so x86_64 is never misclassified as x86.
        for (abi in knownAbiTags) {
            if (lowerAssetName.contains("-$abi-") ||
                lowerAssetName.contains("_${abi}_") ||
                lowerAssetName.contains("-$abi.") ||
                lowerAssetName.contains("_$abi.")
            ) {
                return abi
            }
        }
        return null
    }

    suspend fun latest(
        currentVersion: String,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        includeBetaUpdates: Boolean = false,
        supportedAbis: List<String> = defaultSupportedAbis()
    ): Result<RemoteRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val targetUrl = if (includeBetaUpdates) RELEASES_LIST_URL else LATEST_RELEASE_URL
            val existingEtag = if (includeBetaUpdates) cachedListEtag else cachedEtag
            val existingJson = if (includeBetaUpdates) cachedListJson else cachedReleaseJson
            com.skonester.shiira.browser.data.UpstreamServices.requireUpdater()
            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ShiiraBrowser/$currentVersion")
                if (!existingEtag.isNullOrBlank() && !existingJson.isNullOrBlank()) {
                    setRequestProperty("If-None-Match", existingEtag)
                }
            }
            try {
                val code = conn.responseCode
                val raw = when {
                    code == HttpURLConnection.HTTP_NOT_MODIFIED && !existingJson.isNullOrBlank() -> existingJson
                    code == HttpURLConnection.HTTP_OK -> {
                        val body = readBoundedUtf8(conn.inputStream, MAX_RELEASE_JSON_BYTES)
                        conn.getHeaderField("ETag")?.takeIf { it.isNotBlank() }?.let { etag ->
                            if (includeBetaUpdates) {
                                cachedListEtag = etag
                                cachedListJson = body
                            } else {
                                cachedEtag = etag
                                cachedReleaseJson = body
                            }
                        }
                        body
                    }
                    else -> error("GitHub answered HTTP $code")
                }
                if (includeBetaUpdates) {
                    parseLatestReleaseFromArray(
                        rawJsonArray = raw,
                        currentVersion = currentVersion,
                        currentVersionCode = currentVersionCode,
                        isDebugBuild = isDebugBuild,
                        supportedAbis = supportedAbis,
                        allowPrerelease = true
                    )
                } else {
                    parseLatestRelease(
                        rawJson = raw,
                        currentVersion = currentVersion,
                        currentVersionCode = currentVersionCode,
                        isDebugBuild = isDebugBuild,
                        supportedAbis = supportedAbis,
                        allowPrerelease = false
                    )
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    data class ReleasePageResult(
        val releases: List<ReleaseAnnouncement>,
        val hasMore: Boolean,
        val page: Int
    )

    internal fun parseReleasesPage(
        rawJsonArray: String,
        page: Int,
        perPage: Int,
        linkHeader: String? = null
    ): ReleasePageResult {
        val arr = JSONArray(rawJsonArray)
        val parsed = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false)) continue
                val tag = obj.optString("tag_name", "").trim()
                if (tag.isEmpty()) continue
                val htmlUrl = obj.optString("html_url", "").trim()
                if (htmlUrl.isNotEmpty() && !isTrustedReleaseAssetUrl(htmlUrl)) continue
                add(
                    ReleaseAnnouncement(
                        tag = tag,
                        title = obj.optString("name", "").trim().ifBlank { "Shiira $tag" },
                        body = obj.optString("body", "").trim(),
                        publishedAt = obj.optString("published_at", "").trim(),
                        htmlUrl = htmlUrl.ifBlank { "https://github.com/skonester/Shiira/releases" },
                        isPrerelease = obj.optBoolean("prerelease", false)
                    )
                )
            }
        }
        val linkHasNext = linkHeader?.contains("rel=\"next\"", ignoreCase = true) == true
        val hasMore = if (linkHeader != null) linkHasNext else arr.length() >= perPage
        return ReleasePageResult(
            releases = parsed,
            hasMore = hasMore,
            page = page
        )
    }

    suspend fun releasesPage(
        page: Int = 1,
        perPage: Int = 10,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): Result<ReleasePageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val safePage = page.coerceAtLeast(1)
            val safePerPage = perPage.coerceIn(1, 50)
            val url = "https://api.github.com/repos/skonester/Shiira/releases?per_page=$safePerPage&page=$safePage"
            com.skonester.shiira.browser.data.UpstreamServices.requireUpdater()
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "ShiiraBrowser/$currentVersion")
            }
            try {
                val code = conn.responseCode
                if (code != HttpURLConnection.HTTP_OK) {
                    error("GitHub answered HTTP $code")
                }
                val raw = readBoundedUtf8(conn.inputStream, MAX_RELEASE_JSON_BYTES)
                val linkHeader = conn.getHeaderField("Link")
                parseReleasesPage(
                    rawJsonArray = raw,
                    page = safePage,
                    perPage = safePerPage,
                    linkHeader = linkHeader
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun recentReleases(
        currentVersion: String = BuildConfig.VERSION_NAME,
        limit: Int = 10
    ): Result<List<ReleaseAnnouncement>> =
        releasesPage(page = 1, perPage = limit, currentVersion = currentVersion)
            .map { it.releases.take(limit) }

    /**
     * Scans a GitHub Releases JSON array and returns the highest-version eligible release
     * newer than [currentVersion]/[currentVersionCode]. When [allowPrerelease] is true,
     * pre-release tags (beta/rc/alpha) compete alongside stable releases using [compareVersions].
     */
    internal fun parseLatestReleaseFromArray(
        rawJsonArray: String,
        currentVersion: String,
        currentVersionCode: Int = 0,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        supportedAbis: List<String> = defaultSupportedAbis(),
        allowPrerelease: Boolean = true
    ): RemoteRelease? {
        val arr = JSONArray(rawJsonArray)
        var best: RemoteRelease? = null
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val candidate = parseReleaseObject(
                json = obj,
                currentVersion = currentVersion,
                currentVersionCode = currentVersionCode,
                isDebugBuild = isDebugBuild,
                supportedAbis = supportedAbis,
                allowPrerelease = allowPrerelease
            ) ?: continue
            val existing = best
            if (existing == null) {
                best = candidate
            } else {
                val cmp = compareVersions(candidate.versionName, existing.versionName)
                if (cmp > 0 || (cmp == 0 && candidate.versionCode > existing.versionCode)) {
                    best = candidate
                }
            }
        }
        return best
    }

    /**
     * Parses a GitHub Release JSON payload and selects the APK asset matching [isDebugBuild]
     * and the device's [supportedAbis]:
     * - Prefers the device's primary ABI (`arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86`),
     *   falling back to `universal`, then legacy untagged APKs.
     * - Never selects `.aab` files.
     */
    internal fun parseLatestRelease(
        rawJson: String,
        currentVersion: String,
        currentVersionCode: Int = 0,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        supportedAbis: List<String> = defaultSupportedAbis(),
        allowPrerelease: Boolean = false
    ): RemoteRelease? = parseReleaseObject(
        json = JSONObject(rawJson),
        currentVersion = currentVersion,
        currentVersionCode = currentVersionCode,
        isDebugBuild = isDebugBuild,
        supportedAbis = supportedAbis,
        allowPrerelease = allowPrerelease
    )

    private fun parseReleaseObject(
        json: JSONObject,
        currentVersion: String,
        currentVersionCode: Int = 0,
        isDebugBuild: Boolean = BuildConfig.DEBUG,
        supportedAbis: List<String> = defaultSupportedAbis(),
        allowPrerelease: Boolean = false
    ): RemoteRelease? {
        if (json.optBoolean("draft", false)) return null
        val isPrerelease = json.optBoolean("prerelease", false)
        if (isPrerelease && !allowPrerelease) {
            return null
        }
        val tag = json.optString("tag_name").removePrefix("v").trim()
        if (tag.isEmpty()) return null

        val remoteVersionCode = inferVersionCode(tag, json.optString("body", ""))
        val versionComparison = compareVersions(tag, currentVersion.removePrefix("v").trim())
        val isNewerByName = versionComparison > 0
        val isNewerByCode = currentVersionCode > 0 &&
            remoteVersionCode > currentVersionCode &&
            versionComparison >= 0
        if (!isNewerByName && !isNewerByCode) return null

        val pageUrl = json.optString("html_url")
        val releaseNotes = json.optString("body", "").trim()
        val publishedAt = json.optString("published_at", "").trim()
        val assets = json.optJSONArray("assets") ?: JSONArray()

        data class AssetCandidate(
            val name: String,
            val url: String,
            val size: Long,
            val isDebug: Boolean,
            val isExplicitRelease: Boolean,
            val abiTag: String?,
            val isUniversal: Boolean
        )

        val apkCandidates = mutableListOf<AssetCandidate>()
        val sha256Map = mutableMapOf<String, String>()

        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name", "").trim()
            val url = a.optString("browser_download_url", "").trim()
            if (name.isEmpty() || url.isEmpty() || !isTrustedReleaseAssetUrl(url)) continue
            val lower = name.lowercase(Locale.US)

            // Never consider Play Store AAB bundles for on-device updates.
            if (lower.endsWith(".aab") || lower.endsWith(".aab.sha256")) continue

            if (lower.endsWith(".apk.sha256")) {
                val targetApkName = name.removeSuffix(".sha256")
                sha256Map[targetApkName.lowercase(Locale.US)] = url
                continue
            }

            if (lower.endsWith(".apk")) {
                val isDebug = lower.contains("-debug") || lower.contains("_debug") || lower.contains(".debug.")
                val isExplicitRelease = lower.contains("-release") || lower.contains("_release") || lower.contains(".release.")
                val abiTag = detectAbiTag(lower)
                val isUniversal = lower.contains("-universal") || lower.contains("_universal") || lower.contains(".universal.")
                apkCandidates.add(
                    AssetCandidate(
                        name = name,
                        url = url,
                        size = a.optLong("size", 0L),
                        isDebug = isDebug,
                        isExplicitRelease = isExplicitRelease,
                        abiTag = abiTag,
                        isUniversal = isUniversal
                    )
                )
            }
        }

        val buildTypeMatches = if (isDebugBuild) {
            apkCandidates.filter { it.isDebug }
        } else {
            apkCandidates.filter { it.isExplicitRelease && !it.isDebug }
                .ifEmpty { apkCandidates.filter { !it.isDebug } }
        }

        val normalizedAbis = supportedAbis.map { it.lowercase(Locale.US) }
        val chosenAsset: AssetCandidate? =
            normalizedAbis.firstNotNullOfOrNull { abi ->
                buildTypeMatches.firstOrNull { it.abiTag == abi }
            }
                ?: buildTypeMatches.firstOrNull { it.isUniversal }
                ?: buildTypeMatches.firstOrNull { it.abiTag == null }
                ?: buildTypeMatches.firstOrNull()

        val chosenSha256 = chosenAsset?.let { sha256Map[it.name.lowercase(Locale.US)] }

        return RemoteRelease(
            versionName = tag,
            versionCode = remoteVersionCode,
            apkUrl = chosenAsset?.url.orEmpty(),
            assetName = chosenAsset?.name.orEmpty(),
            isDebugAsset = chosenAsset?.isDebug ?: isDebugBuild,
            sha256Url = chosenSha256,
            sizeBytes = chosenAsset?.size ?: 0L,
            releaseNotes = releaseNotes,
            publishedAt = publishedAt,
            releasePageUrl = pageUrl,
            isPrerelease = isPrerelease
        )
    }

    /**
     * Infers the integer Android `versionCode` from a release tag (`1.0.221` -> `221`) or an
     * explicit `versionCode: 221` line in the release notes.
     */
    internal fun inferVersionCode(versionName: String, releaseNotes: String = ""): Int {
        val explicitMatch = Regex("""(?i)version[_\s-]*code\s*[:=]\s*(\d+)""")
            .find(releaseNotes)
            ?.groupValues
            ?.getOrNull(1)
            ?.toIntOrNull()
        if (explicitMatch != null && explicitMatch > 0) return explicitMatch

        val core = versionName.trim().removePrefix("v").substringBefore('-')
        val parts = core.split('.').mapNotNull { it.toIntOrNull() }
        if (parts.size >= 3 && parts[0] == 1 && parts[1] == 0 && parts[2] >= 100) {
            return parts[2]
        }
        if (parts.isNotEmpty()) {
            val last = parts.last()
            if (last >= 100) return last
        }
        return 0
    }

    /**
     * Compares dotted version strings segment by segment as integers ("1.0.100" > "1.0.99").
     * A pre-release suffix (`-alpha`, `-beta`, `-rc1`) ranks below the final release with the
     * same numeric segments, so a beta user is still offered the final build.
     */
    internal fun compareVersions(a: String, b: String): Int {
        val aCore = a.substringBefore('-')
        val bCore = b.substringBefore('-')
        val aSuffix = a.substringAfter('-', missingDelimiterValue = "")
        val bSuffix = b.substringAfter('-', missingDelimiterValue = "")

        val aParts = aCore.split('.').map { it.toIntOrNull() ?: 0 }
        val bParts = bCore.split('.').map { it.toIntOrNull() ?: 0 }
        val len = maxOf(aParts.size, bParts.size)
        for (i in 0 until len) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return when {
            aSuffix.isEmpty() && bSuffix.isEmpty() -> 0
            aSuffix.isEmpty() -> 1
            bSuffix.isEmpty() -> -1
            else -> aSuffix.compareTo(bSuffix)
        }
    }

    private fun readBoundedUtf8(input: java.io.InputStream, maxBytes: Int): String {
        input.use { stream ->
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n <= 0) break
                total += n
                if (total > maxBytes) {
                    error("GitHub release metadata exceeded size limit")
                }
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }
}
