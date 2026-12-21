package com.skonester.shiira.browser.data

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64

/**
 * Shiira Accounts — OAuth 2.0 Authorization Code flow with PKCE (S256).
 *
 * The user never types a password into this app. Tapping "Continue with Shiira account"
 * opens accounts.bansify.com inside the browser itself; after sign-in the Accounts worker
 * redirects to [REDIRECT_URI], this app catches that intent and exchanges the one-time code
 * for tokens. Nothing secret is ever shipped in the APK.
 */
class OAuthHttpException(
    val statusCode: Int,
    val errorCode: String?,
    override val message: String
) : RuntimeException(message)

object ShiiraOAuth {

    /** Public first-party client id registered in `Shiira/accounts`. */
    const val CLIENT_ID = "browser"
    const val USER_AGENT = "ShiiraBrowser/Android"

    const val ACCOUNTS_BASE = "https://accounts.bansify.com"
    const val API_BASE = "$ACCOUNTS_BASE/api"

    /** Custom-scheme redirect; matches the intent filter in AndroidManifest.xml. */
    const val REDIRECT_URI = "com.skonester.shiira.browser:/oauth/callback"

    /** Verified App Link alternative once browser.bansify.com publishes assetlinks.json. */
    const val APP_LINK_REDIRECT_URI = "https://browser.bansify.com/oauth/callback"

    const val SCOPE = "profile email offline_access"

    val AUTHORIZE_URL: String get() = "$API_BASE/oauth/authorize"
    val TOKEN_URL: String get() = "$API_BASE/oauth/token"
    val USERINFO_URL: String get() = "$API_BASE/oauth/userinfo"
    val REVOKE_URL: String get() = "$API_BASE/oauth/revoke"

    data class Pkce(val verifier: String, val challenge: String, val state: String)

    /** RFC 7636 S256: verifier 43-128 chars, challenge = base64url(sha256(verifier)). */
    fun newPkce(random: SecureRandom = SecureRandom()): Pkce {
        val bytes = ByteArray(64).also { random.nextBytes(it) }
        val verifier = base64Url(bytes).take(96)
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val state = base64Url(ByteArray(24).also { random.nextBytes(it) })
        return Pkce(verifier, challenge, state)
    }

    /** Rebuilds a Pkce from a stored verifier, so a second tap cannot invalidate the first flow. */
    fun pkceFromVerifier(verifier: String, state: String): Pkce {
        val challenge = base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        return Pkce(verifier, challenge, state)
    }

    fun authorizeUrl(pkce: Pkce, redirectUri: String = REDIRECT_URI): String =
        Uri.parse(AUTHORIZE_URL).buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", SCOPE)
            .appendQueryParameter("code_challenge", pkce.challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("state", pkce.state)
            .build()
            .toString()

    /**
     * True when this intent is the OAuth redirect coming back from Accounts.
     * Matches the scheme+authority+path exactly (query is ignored) so a lookalike
     * `com.skonester.shiira.browser.evil:/oauth/callback` cannot pass.
     */
    fun isCallback(uri: Uri?): Boolean {
        if (uri == null) return false
        val target = uri.toString()
        val candidates = listOf(REDIRECT_URI, APP_LINK_REDIRECT_URI)
        return candidates.any { redirect ->
            target == redirect || target.startsWith("$redirect?")
        }
    }

    data class Tokens(
        val accessToken: String,
        val refreshToken: String?,
        val expiresInSeconds: Long
    )

    data class Profile(
        val userId: String,
        val displayName: String,
        val email: String,
        /** Absolute URL of the account picture, empty when the user has none. */
        val avatarUrl: String = "",
        /** Changes whenever the picture changes; used to bust the image cache. */
        val avatarUpdatedAt: String = ""
    )

    /** Exchanges the one-time code for tokens. Returns null on any failure. */
    suspend fun exchangeCode(
        code: String,
        verifier: String,
        redirectUri: String = REDIRECT_URI
    ): Result<Tokens> = runCatching {
        val body = listOf(
            "grant_type" to "authorization_code",
            "code" to code,
            "redirect_uri" to redirectUri,
            "client_id" to CLIENT_ID,
            "code_verifier" to verifier
        ).joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }

        val json = postForm(TOKEN_URL, body)
        val access = json.optString("access_token")
        if (access.isBlank()) error("No access token in the response")
        Tokens(
            accessToken = access,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() },
            expiresInSeconds = json.optLong("expires_in", 3600L)
        )
    }

    suspend fun refresh(refreshToken: String): Result<Tokens> = runCatching {
        val body = listOf(
            "grant_type" to "refresh_token",
            "refresh_token" to refreshToken,
            "client_id" to CLIENT_ID
        ).joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }

        val json = postForm(TOKEN_URL, body)
        val access = json.optString("access_token")
        if (access.isBlank()) error("No access token in the response")
        Tokens(
            accessToken = access,
            refreshToken = json.optString("refresh_token").takeIf { it.isNotBlank() } ?: refreshToken,
            expiresInSeconds = json.optLong("expires_in", 3600L)
        )
    }

    suspend fun userInfo(accessToken: String): Result<Profile> = runCatching {
        val json = getJson(USERINFO_URL, accessToken)
        Profile(
            userId = json.optString("sub").ifBlank { json.optString("id") },
            displayName = json.optString("name").ifBlank { json.optString("email").substringBefore('@') },
            email = json.optString("email"),
            avatarUrl = json.optString("picture"),
            avatarUpdatedAt = json.optString("updated_at")
        )
    }

    /**
     * Best-effort OAuth 2.0 RFC 7009 token revocation against [REVOKE_URL].
     * Never throws; returns `true` when the server accepts the revocation request.
     */
    suspend fun revoke(token: String, tokenTypeHint: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            if (token.isBlank()) return@withContext false
            runCatching {
                val params = buildList {
                    add("token" to token)
                    add("client_id" to CLIENT_ID)
                    if (!tokenTypeHint.isNullOrBlank()) {
                        add("token_type_hint" to tokenTypeHint)
                    }
                }
                val body = params.joinToString("&") { (k, v) -> "$k=${Uri.encode(v)}" }
                com.skonester.shiira.browser.data.UpstreamServices.requireAllowed(REVOKE_URL)
                val connection = (URL(REVOKE_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    connection.outputStream.use { it.write(body.toByteArray()) }
                    connection.responseCode in 200..299
                } finally {
                    connection.disconnect()
                }
            }.getOrDefault(false)
        }

    /** Bearer GET on the IO dispatcher: doing this on Main throws NetworkOnMainThreadException. */
    private suspend fun getJson(url: String, accessToken: String): JSONObject =
        withContext(Dispatchers.IO) {
            com.skonester.shiira.browser.data.UpstreamServices.requireAllowed(url)
            val connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 15_000
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = connection.responseCode
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code !in 200..299) {
                    val errorCode = runCatching {
                        JSONObject(text).optString("error").takeIf { it.isNotBlank() }
                    }.getOrNull()
                    throw OAuthHttpException(
                        statusCode = code,
                        errorCode = errorCode,
                        message = "Account request failed (HTTP $code)"
                    )
                }
                JSONObject(text)
            } finally {
                connection.disconnect()
            }
        }

    private suspend fun postForm(url: String, body: String): JSONObject = withContext(Dispatchers.IO) {
        com.skonester.shiira.browser.data.UpstreamServices.requireAllowed(url)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 20_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                // Surface what the server actually said: invalid_grant, redirect mismatch,
                // PKCE failure and unauthorised_client all look identical to the user otherwise.
                var errorCode: String? = null
                val detail = runCatching {
                    val json = JSONObject(text)
                    errorCode = json.optString("error").takeIf { it.isNotBlank() }
                    val description = json.optString("error_description")
                    listOfNotNull(errorCode, description.takeIf { it.isNotBlank() }).joinToString(": ")
                }.getOrNull().orEmpty()
                throw OAuthHttpException(
                    statusCode = code,
                    errorCode = errorCode,
                    message = if (detail.isBlank()) {
                        "Sign-in was rejected (HTTP $code)"
                    } else {
                        "Sign-in was rejected ($detail)"
                    }
                )
            }
            JSONObject(text)
        } finally {
            connection.disconnect()
        }
    }

    /** URL-safe, unpadded base64 via android.util (consistent across Android 8.0 / API 26+). */
    private fun base64Url(bytes: ByteArray): String =
        Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
}
