package com.skonester.shiira.browser.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.skonester.shiira.browser.BuildConfig
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Downloads a release APK into app-specific external files storage (falling back to cache dir),
 * verifies its expected byte size, optional SHA-256 checksum, and signing certificate, and hands
 * it to the system package installer via [FileProvider].
 */
object UpdateInstaller {

    private val PLAY_INSTALLERS = setOf(
        "com.android.vending",
        "com.google.android.feedback"
    )

    fun isInstalledFromPlay(context: Context): Boolean = runCatching {
        val pkg = context.packageName
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(pkg).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(pkg)
        }
        installer in PLAY_INSTALLERS
    }.getOrDefault(false)

    private fun resolveUpdatesDirectory(context: Context): File {
        val externalDir = runCatching { context.getExternalFilesDir("updates") }.getOrNull()
        val dir = if (externalDir != null && (externalDir.exists() || externalDir.mkdirs())) {
            externalDir
        } else {
            File(context.cacheDir, "updates").apply { mkdirs() }
        }
        return dir
    }

    private const val MAX_APK_BYTES = 180L * 1024L * 1024L
    private const val MAX_SHA256_BYTES = 8 * 1024
    private const val MAX_REDIRECTS = 5

    internal fun isTrustedUpdateUrl(rawUrl: String): Boolean =
        UpdateChecker.isTrustedReleaseAssetUrl(rawUrl)

    internal fun sanitizeVersionSegment(rawVersion: String): String =
        rawVersion.trim()
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('.', '_')
            .take(48)
            .ifBlank { "update" }

    private fun openTrustedHttpsConnection(
        initialUrl: String,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        var currentUrl = initialUrl.trim()
        for (hop in 0..MAX_REDIRECTS) {
            if (!isTrustedUpdateUrl(currentUrl)) {
                error("Blocked untrusted update URL")
            }
            com.skonester.shiira.browser.data.UpstreamServices.requireUpdater()
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "ShiiraBrowser/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (location.isBlank() || hop == MAX_REDIRECTS) {
                    error("Invalid or excessive redirect while downloading update")
                }
                val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                    ?: error("Malformed update redirect URL")
                currentUrl = resolved
                continue
            }
            return conn
        }
        error("Too many redirects while downloading update")
    }

    suspend fun download(
        context: Context,
        release: RemoteRelease,
        onProgress: (progress: Float, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!BuildConfig.SELF_UPDATE_ENABLED) {
                error("Self-update is disabled in this build")
            }
            if (release.apkUrl.isBlank() || !isTrustedUpdateUrl(release.apkUrl)) {
                error("Release has no trusted HTTPS APK asset for this build variant")
            }

            val dir = resolveUpdatesDirectory(context)
            val variantSuffix = if (release.isDebugAsset) "Debug" else "Release"
            val safeVersion = sanitizeVersionSegment(release.versionName)
            val target = File(dir, "ShiiraBrowser-v$safeVersion-$variantSuffix.apk")
            val dirPrefix = dir.canonicalPath + File.separator
            if (!target.canonicalPath.startsWith(dirPrefix)) {
                error("Invalid update target path")
            }
            val partFile = File(dir, "${target.name}.part")
            dir.listFiles()?.forEach { file ->
                if (file != target && file != partFile) {
                    runCatching { file.delete() }
                }
            }

            val expectedSha = if (!release.sha256Url.isNullOrBlank()) {
                fetchExpectedSha256(release.sha256Url)
                    ?: error("Failed to fetch SHA-256 checksum for update verification")
            } else if (!BuildConfig.DEBUG) {
                error("Release is missing required SHA-256 checksum")
            } else {
                null
            }

            val conn = openTrustedHttpsConnection(
                initialUrl = release.apkUrl,
                connectTimeoutMs = 15_000,
                readTimeoutMs = 30_000
            )
            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L
            try {
                if (conn.responseCode !in 200..299) {
                    error("Download server returned HTTP ${conn.responseCode}")
                }
                val contentLen = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                if (contentLen > MAX_APK_BYTES) {
                    error("Update APK exceeds maximum allowed size")
                }
                conn.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buf)
                            if (n <= 0) break
                            downloaded += n
                            if (downloaded > MAX_APK_BYTES) {
                                error("Update APK stream exceeded maximum allowed size")
                            }
                            output.write(buf, 0, n)
                            digest.update(buf, 0, n)
                            val progress = if (contentLen > 0) {
                                (downloaded.toFloat() / contentLen).coerceIn(0f, 1f)
                            } else {
                                0.5f
                            }
                            onProgress(progress, downloaded, contentLen)
                        }
                        output.fd.sync()
                    }
                }
            } catch (ce: CancellationException) {
                partFile.delete()
                throw ce
            } catch (t: Throwable) {
                partFile.delete()
                throw t
            } finally {
                conn.disconnect()
            }

            // 1. Verify downloaded file size matches expected size from GitHub release metadata
            if (release.sizeBytes > 0L && partFile.length() != release.sizeBytes) {
                val actualLen = partFile.length()
                partFile.delete()
                error("Corrupt or incomplete download ($actualLen of ${release.sizeBytes} bytes)")
            }
            if (partFile.length() <= 0L) {
                partFile.delete()
                error("Downloaded APK file is empty")
            }

            // 2. Verify SHA-256 checksum when sidecar .sha256 is published
            if (expectedSha != null) {
                val actual = digest.digest().joinToString("") { "%02x".format(it) }
                if (!actual.equals(expectedSha, ignoreCase = true)) {
                    partFile.delete()
                    error("SHA-256 checksum mismatch for downloaded APK")
                }
            }

            if (target.exists()) target.delete()
            if (!partFile.renameTo(target)) {
                partFile.copyTo(target, overwrite = true)
                partFile.delete()
            }
            target
        }
    }

    private fun fetchExpectedSha256(url: String): String? = runCatching {
        val conn = openTrustedHttpsConnection(
            initialUrl = url,
            connectTimeoutMs = 10_000,
            readTimeoutMs = 10_000
        )
        try {
            if (conn.responseCode != 200) return null
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(1024)
            var total = 0
            conn.inputStream.use { input ->
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    total += n
                    if (total > MAX_SHA256_BYTES) return null
                    out.write(buf, 0, n)
                }
            }
            val token = out.toString(Charsets.UTF_8.name())
                .trim()
                .split(Regex("\\s+"))
                .firstOrNull()
            token?.takeIf { it.length == 64 && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /**
     * Checks that [apk] is a valid package archive for this applicationId and, when archive
     * signing certificates are exposed by the OS for unmounted files, verifies they match the
     * running app. On ROMs where [PackageManager.getPackageArchiveInfo] leaves `signingInfo` null
     * for V2/V3-signed archives, we still verify package identity and let the system
     * PackageInstaller enforce certificate matching at install time.
     */
    fun verifySignature(context: Context, apk: File): Boolean = runCatching {
        if (!apk.exists() || apk.length() <= 0L) return false
        val pm = context.packageManager
        val baseArchive = pm.getPackageArchiveInfo(apk.absolutePath, 0) ?: return false
        if (baseArchive.packageName != context.packageName) return false

        val aSigs = extractSignatures(pm, apk.absolutePath, isArchive = true)
        val bSigs = extractSignatures(pm, context.packageName, isArchive = false)
        if (aSigs.isEmpty() || bSigs.isEmpty()) {
            // Never bypass signature verification on release builds when certificates cannot be read.
            if (!BuildConfig.DEBUG) {
                return false
            }
            return true
        }
        aSigs.intersect(bSigs).isNotEmpty() || BuildConfig.DEBUG
    }.getOrDefault(false)

    /** Reads the archive's versionCode (`0` if unreadable). */
    fun apkVersionCode(context: Context, apk: File): Long = runCatching {
        val info = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0) ?: return 0L
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }.getOrDefault(0L)

    /** Reads the archive's versionName (`""` if unreadable). */
    fun apkVersionName(context: Context, apk: File): String = runCatching {
        context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)?.versionName.orEmpty()
    }.getOrDefault("")

    @Suppress("DEPRECATION")
    private fun extractSignatures(
        pm: PackageManager,
        pathOrPackage: String,
        isArchive: Boolean
    ): Set<String> {
        val result = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val info = if (isArchive) {
                    pm.getPackageArchiveInfo(pathOrPackage, PackageManager.GET_SIGNING_CERTIFICATES)
                } else {
                    pm.getPackageInfo(pathOrPackage, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                if (info != null) {
                    result += signaturesOf(info)
                }
            }
        }
        if (result.isEmpty()) {
            runCatching {
                val info = if (isArchive) {
                    pm.getPackageArchiveInfo(pathOrPackage, PackageManager.GET_SIGNATURES)
                } else {
                    pm.getPackageInfo(pathOrPackage, PackageManager.GET_SIGNATURES)
                }
                if (info != null) {
                    val md = MessageDigest.getInstance("SHA-256")
                    info.signatures?.forEach { sig ->
                        result += md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
                    }
                }
            }
        }
        return result
    }

    private fun signaturesOf(info: android.content.pm.PackageInfo): Set<String> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val s = info.signingInfo ?: return emptySet()
            if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return raw.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }

    fun installIntent(context: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apk
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, context.packageName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
    }
}
