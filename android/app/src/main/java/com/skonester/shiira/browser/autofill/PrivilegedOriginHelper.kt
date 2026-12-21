package com.skonester.shiira.browser.autofill

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.credentials.provider.CallingAppInfo
import com.skonester.shiira.browser.data.PasskeyCrypto
import org.json.JSONArray
import org.json.JSONObject

/**
 * Resolves the verified WebAuthn caller origin for Android 14+ Credential Provider requests.
 *
 * Dynamically trusts **this app's own package & live signing certificate(s)** (covers debug and
 * release builds safely without hardcoding fingerprints) so Shiira's GeckoView calls
 * receive the real website origin (`https://github.com`) and `clientDataHash` instead of being
 * rewritten to `android:apk-key-hash:...`.
 */
@RequiresApi(34)
object PrivilegedOriginHelper {

    data class ResolvedOrigin(
        val origin: String,
        val isPrivilegedBrowser: Boolean
    )

    private fun buildOwnPrivilegedAllowlistJson(context: Context): String {
        val certs = readPackageCertSha256Fingerprints(context, context.packageName)
        if (certs.isEmpty()) return """{"apps":[]}"""
        val certArray = JSONArray()
        certs.forEach { colonHex ->
            certArray.put(
                JSONObject().apply {
                    put("build", "release")
                    put("cert_fingerprint_sha256", colonHex)
                }
            )
            certArray.put(
                JSONObject().apply {
                    put("build", "userdebug")
                    put("cert_fingerprint_sha256", colonHex)
                }
            )
        }
        val appEntry = JSONObject().apply {
            put("type", "android")
            put(
                "info",
                JSONObject().apply {
                    put("package_name", context.packageName)
                    put("signatures", certArray)
                }
            )
        }
        return JSONObject().put("apps", JSONArray().put(appEntry)).toString()
    }

    private fun readPackageCertSha256Fingerprints(context: Context, packageName: String): List<String> {
        return runCatching {
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                @Suppress("DEPRECATION")
                PackageManager.GET_SIGNATURES
            }
            val pkgInfo = context.packageManager.getPackageInfo(packageName, flags)
            val rawCerts = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo
                if (signingInfo == null) emptyList()
                else if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners.map { it.toByteArray() }
                } else {
                    signingInfo.signingCertificateHistory.map { it.toByteArray() }
                }
            } else {
                @Suppress("DEPRECATION")
                pkgInfo.signatures?.map { it.toByteArray() }.orEmpty()
            }
            rawCerts.map { bytes ->
                PasskeyCrypto.sha256(bytes).joinToString(":") { "%02X".format(it) }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    fun resolveCallerOrigin(
        context: Context,
        callingAppInfo: CallingAppInfo?,
        fallbackRpId: String? = null
    ): ResolvedOrigin {
        if (callingAppInfo == null) {
            val cleanRp = fallbackRpId?.trim()?.lowercase().orEmpty()
            val inferred = if (cleanRp.isNotBlank()) "https://$cleanRp" else ""
            return ResolvedOrigin(origin = inferred, isPrivilegedBrowser = false)
        }

        val allowlistJson = buildOwnPrivilegedAllowlistJson(context)
        val privilegedOrigin = runCatching {
            callingAppInfo.getOrigin(allowlistJson)
        }.getOrNull()
        if (!privilegedOrigin.isNullOrBlank()) {
            return ResolvedOrigin(
                origin = privilegedOrigin.trim(),
                isPrivilegedBrowser = true
            )
        }

        // For native Android apps (non-privileged callers), compute android:apk-key-hash:<sha256>.
        val certBytes = runCatching {
            val info = callingAppInfo.signingInfo
            if (info.hasMultipleSigners()) {
                info.apkContentsSigners.firstOrNull()?.toByteArray()
            } else {
                info.signingCertificateHistory.firstOrNull()?.toByteArray()
            }
        }.getOrNull()
        if (certBytes != null) {
            val digest = PasskeyCrypto.sha256(certBytes)
            return ResolvedOrigin(
                origin = "android:apk-key-hash:${PasskeyCrypto.toBase64Url(digest)}",
                isPrivilegedBrowser = false
            )
        }

        val cleanRp = fallbackRpId?.trim()?.lowercase().orEmpty()
        val inferred = if (cleanRp.isNotBlank()) "https://$cleanRp" else ""
        return ResolvedOrigin(origin = inferred, isPrivilegedBrowser = false)
    }

    fun isCallingPackageSelf(context: Context, callingAppInfo: CallingAppInfo?): Boolean {
        return callingAppInfo != null && callingAppInfo.packageName == context.packageName
    }
}
