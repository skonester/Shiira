package com.skonester.shiira.browser.browser

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.view.WindowManager
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONTokener

/**
 * Pure logic and inspection utilities for Developer Mode.
 *
 * Kept free of Compose dependencies so all ring buffers, unlock counters, cookie parsers,
 * source truncators, and JS console formatters can be verified in fast JVM unit tests.
 */
object DeveloperModeTools {

    const val CONSOLE_BUFFER_CAPACITY = 500
    const val ERROR_LOG_BUFFER_CAPACITY = 200
    const val DEFAULT_PAGE_SOURCE_MAX_CHARS = 200_000
    const val LOCAL_STORAGE_PREVIEW_MAX_CHARS = 200
    const val UNLOCK_REQUIRED_TAPS = 7
    const val UNLOCK_WINDOW_MS = 5_000L

    /**
     * Tracks taps on "Application version" in Settings -> About.
     * Unlocks Developer Mode when [requiredTaps] occur within [windowMs] milliseconds.
     */
    class UnlockCounter(
        private val requiredTaps: Int = UNLOCK_REQUIRED_TAPS,
        private val windowMs: Long = UNLOCK_WINDOW_MS
    ) {
        private val tapTimestamps = ArrayDeque<Long>()

        sealed interface TapResult {
            data object AlreadyUnlocked : TapResult
            data object Silent : TapResult
            data class Countdown(val remainingTaps: Int) : TapResult
            data object Unlocked : TapResult
        }

        @Synchronized
        fun recordTap(nowMs: Long, isAlreadyUnlocked: Boolean = false): TapResult {
            if (isAlreadyUnlocked) {
                return TapResult.AlreadyUnlocked
            }
            val cutoff = nowMs - windowMs
            while (tapTimestamps.isNotEmpty() && tapTimestamps.first() < cutoff) {
                tapTimestamps.removeFirst()
            }
            tapTimestamps.addLast(nowMs)
            val count = tapTimestamps.size
            if (count >= requiredTaps) {
                tapTimestamps.clear()
                return TapResult.Unlocked
            }
            val remaining = requiredTaps - count
            return if (remaining in 1..4) {
                TapResult.Countdown(remaining)
            } else {
                TapResult.Silent
            }
        }

        @Synchronized
        fun reset() {
            tapTimestamps.clear()
        }
    }

    /**
     * Fixed-capacity ring buffer that retains only the newest [capacity] entries in insertion order.
     */
    class RingBuffer<T>(val capacity: Int) {
        init {
            require(capacity > 0) { "Capacity must be positive" }
        }

        private val deque = ArrayDeque<T>(capacity)

        @Synchronized
        fun add(item: T) {
            if (deque.size >= capacity) {
                deque.removeFirst()
            }
            deque.addLast(item)
        }

        @Synchronized
        fun snapshot(): List<T> = deque.toList()

        @Synchronized
        fun clear() {
            deque.clear()
        }

        @Synchronized
        fun removeIf(unwanted: (T) -> Boolean): Boolean = deque.removeAll(unwanted)

        @Synchronized
        fun size(): Int = deque.size
    }

    enum class ConsoleLevel(val badgeLabel: String) {
        LOG("LOG"),
        WARN("WARN"),
        ERROR("ERR");

        companion object {
            fun fromLevelName(level: String?): ConsoleLevel =
                when (level?.trim()?.lowercase()) {
                    "warn", "warning" -> WARN
                    "err", "error" -> ERROR
                    else -> LOG
                }
        }
    }

    data class ConsoleEntry(
        val id: Long,
        val tabId: String,
        val level: ConsoleLevel,
        val message: String,
        val sourceId: String,
        val lineNumber: Int,
        val timestampMs: Long = System.currentTimeMillis()
    ) {
        val formattedSource: String
            get() = when {
                sourceId.isBlank() -> "eval"
                lineNumber > 0 -> "${sourceId.substringAfterLast('/').ifBlank { sourceId }}:$lineNumber"
                else -> sourceId.substringAfterLast('/').ifBlank { sourceId }
            }
    }

    enum class DevErrorType(val badgeLabel: String) {
        NETWORK("NET"),
        SSL("SSL"),
        CRASH("CRASH")
    }

    data class DevErrorEntry(
        val id: Long,
        val tabId: String,
        val type: DevErrorType,
        val url: String,
        val code: String,
        val description: String,
        val isMainFrame: Boolean = true,
        val timestampMs: Long = System.currentTimeMillis()
    )

    data class TruncatedSource(
        val content: String,
        val isTruncated: Boolean,
        val originalLengthChars: Int,
        val displayedLengthChars: Int
    ) {
        val originalSizeKb: Int
            get() = ((originalLengthChars + 1023) / 1024).coerceAtLeast(1)

        val displayedSizeKb: Int
            get() = ((displayedLengthChars + 1023) / 1024).coerceAtLeast(1)
    }

    /**
     * Truncates page source strings above [maxChars] so large (e.g. 5 MB) HTML documents never
     * freeze Compose or exhaust memory, while reporting the exact original character/KB size.
     */
    fun truncateSource(
        rawSource: String,
        maxChars: Int = DEFAULT_PAGE_SOURCE_MAX_CHARS
    ): TruncatedSource {
        val safeMax = maxChars.coerceAtLeast(1)
        return if (rawSource.length <= safeMax) {
            TruncatedSource(
                content = rawSource,
                isTruncated = false,
                originalLengthChars = rawSource.length,
                displayedLengthChars = rawSource.length
            )
        } else {
            TruncatedSource(
                content = rawSource.substring(0, safeMax),
                isTruncated = true,
                originalLengthChars = rawSource.length,
                displayedLengthChars = safeMax
            )
        }
    }

    data class SiteCookieEntry(
        val name: String,
        val value: String
    )

    /**
     * Parses a cookie header string (`"a=1; b=2"`) into individual name/value pairs.
     * Empty, blank, or malformed tokens without a valid name and `=` are skipped.
     */
    fun parseCookies(rawCookieHeader: String?): List<SiteCookieEntry> {
        if (rawCookieHeader.isNullOrBlank()) return emptyList()
        val results = mutableListOf<SiteCookieEntry>()
        val parts = rawCookieHeader.split(';')
        for (part in parts) {
            val trimmed = part.trim()
            if (trimmed.isEmpty()) continue
            val eqIndex = trimmed.indexOf('=')
            if (eqIndex <= 0) continue
            val name = trimmed.substring(0, eqIndex).trim()
            val value = trimmed.substring(eqIndex + 1).trim()
            if (name.isEmpty() || name.any { it.isWhitespace() || it == ';' || it == ',' }) {
                continue
            }
            results.add(SiteCookieEntry(name = name, value = value))
        }
        return results
    }

    data class LocalStorageEntry(
        val key: String,
        val value: String
    ) {
        val isValueTruncated: Boolean
            get() = value.length > LOCAL_STORAGE_PREVIEW_MAX_CHARS

        val previewValue: String
            get() = if (isValueTruncated) {
                value.take(LOCAL_STORAGE_PREVIEW_MAX_CHARS) + "…"
            } else {
                value
            }
    }

    /**
     * Unwraps a JSON-encoded JS evaluation return value.
     */
    fun decodeJsEvalResult(rawResult: String?): String {
        if (rawResult == null) return "undefined"
        val trimmed = rawResult.trim()
        if (trimmed.isEmpty() || trimmed == "null") return "null"
        return try {
            val next = JSONTokener(trimmed).nextValue()
            when (next) {
                null -> "null"
                is String -> next
                else -> next.toString()
            }
        } catch (_: Exception) {
            trimmed
        }
    }

    fun formatTimestamp(timestampMs: Long): String {
        return runCatching {
            SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
        }.getOrDefault("")
    }

    // --- Device and GeckoView Engine Info Collection ---

    data class InfoField(
        val label: String,
        val value: String
    )

    data class InfoSection(
        val title: String,
        val fields: List<InfoField>
    )

    data class DeviceDiagnostics(
        val versionName: String,
        val versionCode: Int,
        val packageName: String,
        val installSource: String,
        val signatureSha256Prefix: String,
        val abiList: String,
        val geckoVersion: String,
        val runtimeStatus: String,
        val loadedExtensionsCount: Int,
        val nativeGeckoRuntime: Boolean,
        val defaultUserAgent: String,
        val screenDp: String,
        val screenDensityDpi: String,
        val screenDpr: String,
        val refreshRateHz: String,
        val isLandscape: Boolean,
        val manufacturer: String,
        val model: String,
        val androidVersion: String,
        val sdkLevel: Int,
        val darkModeSupported: Boolean,
        val trackingProtectionSupported: Boolean,
        val webExtensionsSupported: Boolean,
        val saveAsPdfSupported: Boolean,
        val liveSessionsCount: Int = 0,
        val liveSessionCapacity: Int = 8,
        val hibernatedStatesCount: Int = 0,
        val totalHibernations: Long = 0L,
        val totalKills: Long = 0L,
        val totalCrashes: Long = 0L,
        val restoreStateHits: Long = 0L,
        val watchdogFallbacks: Long = 0L,
        val lastSwitchToPaintMs: Long = 0L
    )

    fun collectDiagnostics(context: Context): DeviceDiagnostics {
        val pm = context.packageManager
        val pkgName = context.packageName

        val installInstaller = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(pkgName).installingPackageName
            } else {
                @Suppress("DEPRECATION")
                pm.getInstallerPackageName(pkgName)
            }
        }.getOrNull().orEmpty()

        val installSourceLabel = when {
            installInstaller == "com.android.vending" -> "Google Play ($installInstaller)"
            installInstaller.isNotBlank() -> "Installer ($installInstaller)"
            else -> "Sideload / ADB"
        }

        val signatureHex = extractSignatureSha256Prefix(pm, pkgName)
        val abis = Build.SUPPORTED_ABIS?.joinToString(", ").orEmpty().ifBlank { "Unknown" }

        val runtimeStatus = runCatching { GeckoRuntimeProvider.status.value.name }.getOrDefault("UNINITIALIZED")
        val extCount = runCatching { ExtensionManager.extensions.value.size }.getOrDefault(0)
        val nativeGecko = GeckoEngineController.isNativeGeckoArtifactPresent
        val defaultUa = GeckoEngineController.buildGeckoUserAgent(isDesktop = false)

        val dm = context.resources.displayMetrics
        val config = context.resources.configuration
        val widthDp = config.screenWidthDp
        val heightDp = config.screenHeightDp
        val screenDp = "${widthDp} × ${heightDp} dp"
        val densityDpi = "${dm.densityDpi} dpi"
        val dpr = String.format(Locale.US, "%.2fx", dm.density)

        val refreshRate = runCatching {
            @Suppress("DEPRECATION")
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                context.display
            } else {
                (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
            }
            val rate = display?.refreshRate ?: 60f
            String.format(Locale.US, "%.0f Hz", rate)
        }.getOrDefault("60 Hz")

        val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

        val telemetry = runCatching { GeckoSessionRegistry.getTelemetrySnapshot() }.getOrNull()

        return DeviceDiagnostics(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            packageName = pkgName,
            installSource = installSourceLabel,
            signatureSha256Prefix = signatureHex,
            abiList = abis,
            geckoVersion = GeckoEngineController.GECKO_RELEASE_VERSION,
            runtimeStatus = runtimeStatus,
            loadedExtensionsCount = extCount,
            nativeGeckoRuntime = nativeGecko,
            defaultUserAgent = defaultUa,
            screenDp = screenDp,
            screenDensityDpi = densityDpi,
            screenDpr = dpr,
            refreshRateHz = refreshRate,
            isLandscape = isLandscape,
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Unknown" },
            model = Build.MODEL.orEmpty().ifBlank { "Unknown" },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
            sdkLevel = Build.VERSION.SDK_INT,
            darkModeSupported = true,
            trackingProtectionSupported = nativeGecko,
            webExtensionsSupported = nativeGecko,
            saveAsPdfSupported = nativeGecko,
            liveSessionsCount = telemetry?.liveSessionsCount ?: 0,
            liveSessionCapacity = telemetry?.liveSessionCapacity ?: 8,
            hibernatedStatesCount = telemetry?.hibernatedStatesCount ?: 0,
            totalHibernations = telemetry?.totalHibernations ?: 0L,
            totalKills = telemetry?.totalKills ?: 0L,
            totalCrashes = telemetry?.totalCrashes ?: 0L,
            restoreStateHits = telemetry?.restoreStateHits ?: 0L,
            watchdogFallbacks = telemetry?.watchdogFallbacks ?: 0L,
            lastSwitchToPaintMs = telemetry?.lastSwitchToPaintMs ?: 0L
        )
    }

    private fun extractSignatureSha256Prefix(pm: PackageManager, packageName: String): String {
        return try {
            val bytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signers = info.signingInfo?.apkContentsSigners
                signers?.firstOrNull()?.toByteArray()
            } else {
                @Suppress("DEPRECATION")
                val info = pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
                @Suppress("DEPRECATION")
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (bytes == null || bytes.isEmpty()) return "Unsigned / Debug"
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            digest.joinToString("") { "%02x".format(it) }.take(16)
        } catch (_: Throwable) {
            "Unavailable"
        }
    }
}
