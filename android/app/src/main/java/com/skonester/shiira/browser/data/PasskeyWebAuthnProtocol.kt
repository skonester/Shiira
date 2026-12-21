package com.skonester.shiira.browser.data

import java.net.URI
import java.util.Base64
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-JVM WebAuthn Level 2/3 protocol helpers shared by both:
 * 1) Android 14+ [com.skonester.shiira.browser.autofill.ShiiraCredentialProviderService] /
 *    [com.skonester.shiira.browser.autofill.CredentialProviderTrampolineActivity]
 * 2) In-browser GeckoView Passkey Vault bridge (works on Android 8–16+ even without OS provider)
 *
 * Zero Android framework imports so every security check and JSON serializer is unit-testable.
 */
object PasskeyWebAuthnProtocol {

    data class CreationRequest(
        val rpId: String,
        val rpName: String,
        val userIdB64Url: String,
        val userName: String,
        val userDisplayName: String,
        val challengeB64Url: String,
        val excludeCredentialIds: Set<String>,
        val supportsEs256: Boolean,
        val residentKey: String,
        val userVerification: String,
        val authenticatorAttachment: String?
    )

    data class AssertionRequest(
        val rpId: String,
        val challengeB64Url: String,
        val allowCredentialIds: Set<String>,
        val userVerification: String,
        val mediation: String?
    )

    private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "net.uk",
        "co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in", "ac.in", "gov.in",
        "com.au", "net.au", "org.au", "edu.au", "gov.au",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "ed.jp", "go.jp",
        "com.br", "net.br", "org.br", "gov.br",
        "co.nz", "org.nz", "net.nz", "ac.nz",
        "co.za", "org.za", "net.za",
        "com.mx", "org.mx", "net.mx",
        "com.cn", "net.cn", "org.cn", "gov.cn",
        "com.tw", "org.tw", "net.tw",
        "com.hk", "org.hk", "net.hk",
        "com.sg", "org.sg", "net.sg",
        "co.kr", "or.kr", "ne.kr",
        "com.tr", "org.tr", "net.tr",
        "com.ar", "org.ar",
        "co.id", "or.id", "web.id",
        "com.my", "net.my", "org.my",
        "com.ph", "net.ph", "org.ph",
        "com.vn", "net.vn", "org.vn",
        "co.th", "or.th", "in.th",
        "github.io", "gitlab.io", "pages.dev", "workers.dev", "web.app", "vercel.app", "netlify.app"
    )

    /** Normalizes base64 / base64url strings into unpadded base64url form for reliable matching. */
    fun normalizeBase64Url(value: String?): String {
        if (value.isNullOrBlank()) return ""
        return value.trim()
            .replace("=", "")
            .replace('+', '-')
            .replace('/', '_')
    }

    fun decodeBase64UrlSafe(value: String?): ByteArray? {
        val norm = normalizeBase64Url(value)
        if (norm.isEmpty()) return null
        return runCatching {
            val padded = when (norm.length % 4) {
                2 -> "$norm=="
                3 -> "$norm="
                else -> norm
            }
            Base64.getUrlDecoder().decode(padded)
        }.getOrNull()
    }

    fun extractHostFromOrigin(origin: String?): String {
        if (origin.isNullOrBlank()) return ""
        return runCatching {
            val uri = URI(origin.trim())
            uri.host?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        }.getOrDefault("")
    }

    fun isSecureWebAuthnOrigin(origin: String?): Boolean {
        if (origin.isNullOrBlank()) return false
        return runCatching {
            val uri = URI(origin.trim())
            val scheme = uri.scheme?.lowercase().orEmpty()
            val host = uri.host?.lowercase().orEmpty()
            if (host.isBlank()) return@runCatching false
            when (scheme) {
                "https" -> true
                "http" -> host == "localhost" || host == "127.0.0.1"
                else -> false
            }
        }.getOrDefault(false)
    }

    /**
     * Enforces WebAuthn RP ID scope rules:
     * - [origin] must be a secure WebAuthn origin (`https://...` or loopback `http://localhost`).
     * - [rpId] must equal the origin host OR be a registrable parent domain of the origin host.
     * - Public suffixes (e.g. `com`, `co.uk`, `github.io`) are rejected.
     * - IP literals only match themselves exactly.
     */
    fun isValidRpIdForOrigin(rpId: String?, origin: String?): Boolean {
        if (!isSecureWebAuthnOrigin(origin)) return false
        val cleanRp = rpId?.trim()?.trimEnd('.')?.lowercase().orEmpty()
        val originHost = extractHostFromOrigin(origin)
        if (cleanRp.isBlank() || originHost.isBlank()) return false
        if (cleanRp.contains("/") || cleanRp.contains(":") || cleanRp.contains(" ")) return false
        if (cleanRp == originHost) return true

        // IP addresses and localhost can only match exact host.
        val isIpOrLocal = cleanRp == "localhost" ||
            originHost == "localhost" ||
            cleanRp.all { it.isDigit() || it == '.' } ||
            originHost.all { it.isDigit() || it == '.' }
        if (isIpOrLocal) return false

        // Reject single-label TLDs and multi-part public suffixes.
        val labels = cleanRp.split('.').filter { it.isNotBlank() }
        if (labels.size < 2) return false
        if (labels.size == 2 && cleanRp in MULTI_PART_PUBLIC_SUFFIXES) return false

        return originHost.endsWith(".$cleanRp")
    }

    fun parseCredentialIdSet(array: JSONArray?): Set<String> {
        if (array == null || array.length() == 0) return emptySet()
        return buildSet {
            for (i in 0 until array.length()) {
                val id = array.optJSONObject(i)?.optString("id")
                    ?: array.optString(i)
                val norm = normalizeBase64Url(id)
                if (norm.isNotEmpty()) add(norm)
            }
        }
    }

    fun parseCreationRequest(requestJson: String, fallbackOrigin: String? = null): CreationRequest? {
        val obj = runCatching { JSONObject(requestJson) }.getOrNull() ?: return null
        val rpObj = obj.optJSONObject("rp")
        val userObj = obj.optJSONObject("user")
        val challenge = normalizeBase64Url(obj.optString("challenge"))
        if (challenge.isBlank()) return null

        val originHost = extractHostFromOrigin(fallbackOrigin)
        val rpId = rpObj?.optString("id")?.trim()?.trimEnd('.')?.lowercase()
            ?.takeIf { it.isNotBlank() }
            ?: originHost
        if (rpId.isBlank()) return null

        val rpName = rpObj?.optString("name")?.trim()?.takeIf { it.isNotBlank() } ?: rpId
        val userId = normalizeBase64Url(userObj?.optString("id"))
        val userName = userObj?.optString("name")?.trim().orEmpty()
        val userDisplayName = userObj?.optString("displayName")?.trim()?.takeIf { it.isNotBlank() } ?: userName

        val pubKeyParams = obj.optJSONArray("pubKeyCredParams")
        val supportsEs256 = if (pubKeyParams == null || pubKeyParams.length() == 0) {
            true
        } else {
            var found = false
            for (i in 0 until pubKeyParams.length()) {
                val param = pubKeyParams.optJSONObject(i) ?: continue
                val type = param.optString("type", "public-key")
                val alg = param.optInt("alg", 0)
                if (type == "public-key" && alg == -7) {
                    found = true
                    break
                }
            }
            found
        }

        val authSel = obj.optJSONObject("authenticatorSelection")
        val residentKey = authSel?.optString("residentKey")?.trim()?.lowercase().orEmpty().ifBlank {
            if (authSel?.optBoolean("requireResidentKey", false) == true) "required" else "preferred"
        }
        val userVerification = authSel?.optString("userVerification")?.trim()?.lowercase().orEmpty().ifBlank { "preferred" }
        val attachment = authSel?.optString("authenticatorAttachment")?.trim()?.lowercase()?.takeIf { it.isNotBlank() }

        return CreationRequest(
            rpId = rpId,
            rpName = rpName,
            userIdB64Url = userId,
            userName = userName,
            userDisplayName = userDisplayName,
            challengeB64Url = challenge,
            excludeCredentialIds = parseCredentialIdSet(obj.optJSONArray("excludeCredentials")),
            supportsEs256 = supportsEs256,
            residentKey = residentKey,
            userVerification = userVerification,
            authenticatorAttachment = attachment
        )
    }

    fun parseAssertionRequest(requestJson: String, fallbackOrigin: String? = null): AssertionRequest? {
        val obj = runCatching { JSONObject(requestJson) }.getOrNull() ?: return null
        val challenge = normalizeBase64Url(obj.optString("challenge"))
        if (challenge.isBlank()) return null

        val originHost = extractHostFromOrigin(fallbackOrigin)
        val rpId = obj.optString("rpId").trim().trimEnd('.').lowercase()
            .takeIf { it.isNotBlank() }
            ?: originHost
        if (rpId.isBlank()) return null

        return AssertionRequest(
            rpId = rpId,
            challengeB64Url = challenge,
            allowCredentialIds = parseCredentialIdSet(obj.optJSONArray("allowCredentials")),
            userVerification = obj.optString("userVerification", "preferred").trim().lowercase(),
            mediation = obj.optString("mediation").trim().lowercase().takeIf { it.isNotBlank() }
        )
    }

    fun buildClientDataJson(
        type: String,
        challengeB64Url: String,
        origin: String,
        crossOrigin: Boolean = false
    ): String = JSONObject().apply {
        put("type", type)
        put("challenge", normalizeBase64Url(challengeB64Url))
        put("origin", origin)
        put("crossOrigin", crossOrigin)
    }.toString()

    /** Placeholder required when a privileged caller supplies `clientDataHash` directly. */
    fun buildPlaceholderClientDataJson(type: String, challengeB64Url: String, origin: String): String =
        buildClientDataJson(type = type, challengeB64Url = challengeB64Url, origin = origin, crossOrigin = false)

    /**
     * Builds WebAuthn Level 2/3 registration response JSON compatible with Android Credential
     * Manager, GeckoView, and strict RP validators like GitHub (`@github/webauthn-json`).
     */
    fun buildRegistrationResponseJson(
        credentialIdB64Url: String,
        clientDataJsonBytes: ByteArray,
        attestationObjectBytes: ByteArray,
        authenticatorDataBytes: ByteArray,
        publicKeySpkiB64Url: String?,
        transports: List<String> = listOf("internal"),
        authenticatorAttachment: String = "platform"
    ): String = JSONObject().apply {
        val normId = normalizeBase64Url(credentialIdB64Url)
        put("id", normId)
        put("rawId", normId)
        put("type", "public-key")
        put("authenticatorAttachment", authenticatorAttachment)
        put("clientExtensionResults", JSONObject())
        put(
            "response",
            JSONObject().apply {
                put("clientDataJSON", PasskeyCrypto.toBase64Url(clientDataJsonBytes))
                put("attestationObject", PasskeyCrypto.toBase64Url(attestationObjectBytes))
                put("authenticatorData", PasskeyCrypto.toBase64Url(authenticatorDataBytes))
                put("publicKeyAlgorithm", -7) // ES256
                if (!publicKeySpkiB64Url.isNullOrBlank()) {
                    put("publicKey", normalizeBase64Url(publicKeySpkiB64Url))
                }
                put("transports", JSONArray(transports))
            }
        )
    }.toString()

    /**
     * Builds WebAuthn Level 2/3 assertion response JSON compatible with Android Credential Manager,
     * GeckoView, and strict RP validators like GitHub.
     */
    fun buildAssertionResponseJson(
        credentialIdB64Url: String,
        clientDataJsonBytes: ByteArray,
        authenticatorDataBytes: ByteArray,
        signatureBytes: ByteArray,
        userHandleB64Url: String?,
        authenticatorAttachment: String = "platform"
    ): String = JSONObject().apply {
        val normId = normalizeBase64Url(credentialIdB64Url)
        put("id", normId)
        put("rawId", normId)
        put("type", "public-key")
        put("authenticatorAttachment", authenticatorAttachment)
        put("clientExtensionResults", JSONObject())
        put(
            "response",
            JSONObject().apply {
                put("clientDataJSON", PasskeyCrypto.toBase64Url(clientDataJsonBytes))
                put("authenticatorData", PasskeyCrypto.toBase64Url(authenticatorDataBytes))
                put("signature", PasskeyCrypto.toBase64Url(signatureBytes))
                val normHandle = normalizeBase64Url(userHandleB64Url)
                if (normHandle.isNotEmpty()) {
                    put("userHandle", normHandle)
                }
            }
        )
    }.toString()

    /**
     * Derives the exact `ByteArray` whose signature is checked by relying parties:
     * - If a privileged caller (like GeckoView/Chrome) supplies [providedClientDataHash],
     *   return it directly (do NOT re-hash a fabricated `clientDataJSON`).
     * - Otherwise compute `SHA-256(clientDataJsonBytes)`.
     */
    fun resolveClientDataHash(
        providedClientDataHash: ByteArray?,
        clientDataJsonBytes: ByteArray
    ): ByteArray {
        return if (providedClientDataHash != null && providedClientDataHash.size == 32) {
            providedClientDataHash
        } else {
            PasskeyCrypto.sha256(clientDataJsonBytes)
        }
    }

    /** Formats a short human-readable fingerprint preview for the passkey details sheet. */
    fun shortCredentialPreview(credentialIdB64Url: String): String {
        val norm = normalizeBase64Url(credentialIdB64Url)
        return if (norm.length <= 16) norm else "${norm.take(8)}…${norm.takeLast(6)}"
    }
}
