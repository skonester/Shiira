package com.skonester.shiira.browser.sync

import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserProfileStore
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.SavedTabEntity
import com.skonester.shiira.browser.data.SyncCrypto
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class SyncApiException(
    val statusCode: Int,
    val errorCode: String?,
    override val message: String
) : RuntimeException(message)

enum class SyncErrorKind {
    NO_CATEGORIES,
    AUTH_EXPIRED,
    AUTH_UNAVAILABLE,
    FORBIDDEN,
    RATE_LIMITED,
    PAYLOAD_TOO_LARGE,
    SERVER_ERROR,
    NETWORK_ERROR,
    UNKNOWN
}

data class SyncErrorInfo(
    val kind: SyncErrorKind,
    val statusCode: Int? = null,
    val errorCode: String? = null,
    val detail: String = ""
)

/**
 * Shiira sync API — Cloudflare Worker `browser` (source: `server/`) on top of D1 `browser`.
 *
 * Syncs bookmarks, open tabs, end-to-end encrypted credentials, and encrypted backups of
 * shortcuts & settings. History is never sent, by design.
 */
object SyncApi {

    const val BASE_URL = "https://api.browser.bansify.com"
    const val USER_AGENT = "ShiiraBrowser/Android"
    const val MAX_BOOKMARKS_PER_PUSH = 500
    const val MAX_TABS_PER_PUSH = 200
    const val MAX_CREDENTIALS_PER_PUSH = 500
    const val MAX_SHORTCUTS_PER_PUSH = 500
    const val MAX_AUTOFILL_PER_PUSH = 500

    data class RemoteBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class RemoteTab(
        val id: String,
        val deviceId: String,
        val url: String,
        val title: String,
        val position: Int,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class RemoteDevice(
        val id: String,
        val name: String,
        val platform: String,
        val lastSeen: Long
    )

    data class RemoteCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class RemoteShortcut(
        val id: String,
        val url: String,
        val title: String,
        val accentColor: Long,
        val position: Int,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class RemoteAutofill(
        val id: String,
        val label: String,
        val valueCipher: String,
        val iv: String,
        val kind: String,
        val updatedAt: Long,
        val deleted: Boolean
    )

    data class Pulled(
        val bookmarks: List<RemoteBookmark>,
        val tabs: List<RemoteTab> = emptyList(),
        val credentials: List<RemoteCredential>,
        val shortcuts: List<RemoteShortcut> = emptyList(),
        val autofill: List<RemoteAutofill> = emptyList(),
        val devices: List<RemoteDevice> = emptyList(),
        val cursor: Long
    )

    data class RemoteBackup(
        val kind: String,
        val version: Int,
        val updatedAt: Long,
        val data: String
    )

    /**
     * One bookmark row on the wire. Uses a deterministic content-based SHA-256 ID derived
     * from the URL so different devices never collide on local Room auto-increment IDs and
     * tombstones cleanly overwrite the same server row.
     */
    data class PushBookmark(
        val id: String,
        val url: String,
        val title: String,
        val folder: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushCredential(
        val id: String,
        val origin: String,
        val username: String,
        val passwordCipher: String,
        val iv: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushTab(
        val id: String,
        val url: String,
        val title: String,
        val position: Int,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushShortcut(
        val id: String,
        val url: String,
        val title: String,
        val accentColor: Long,
        val position: Int,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    data class PushAutofill(
        val id: String,
        val label: String,
        val valueCipher: String,
        val iv: String,
        val kind: String,
        val deleted: Boolean,
        val updatedAt: Long = 0L
    )

    private const val PROFILE_ID_PREFIX = "p_"

    internal fun isDefaultProfile(profileId: String): Boolean {
        val clean = profileId.trim()
        return clean.isBlank() || clean == BrowserProfileStore.DEFAULT_PROFILE_ID
    }

    internal fun profileTag(profileId: String): String {
        val clean = profileId.trim()
        if (isDefaultProfile(clean)) return ""
        val digest = SyncCrypto.stableHashId("pf", clean).removePrefix("pf_")
        return "$PROFILE_ID_PREFIX${digest}_"
    }

    fun belongsToProfile(
        remoteId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): Boolean {
        val cleanId = remoteId.substringAfter(':', remoteId)
        val tag = profileTag(profileId)
        return if (tag.isEmpty()) {
            !cleanId.startsWith(PROFILE_ID_PREFIX)
        } else {
            cleanId.startsWith(tag)
        }
    }

    fun backupKindForProfile(
        baseKind: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String {
        val cleanBase = baseKind.trim().lowercase()
        val cleanProfile = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        if (isDefaultProfile(cleanProfile)) return cleanBase
        val suffix = cleanProfile
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(48)
            .ifBlank { "secondary" }
        return "${cleanBase}__$suffix"
    }

    fun bookmarkSyncId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("bm", url.trim())

    fun credentialSyncId(
        origin: String,
        username: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("cr", origin.trim().lowercase(), username.trim())

    fun shortcutSyncId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("sc", url.trim().lowercase().trimEnd('/'))

    fun autofillSyncId(
        addressId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = profileTag(profileId) + SyncCrypto.stableHashId("af", addressId.trim())

    fun pushBookmarksFromLocal(
        bookmarks: List<BookmarkEntity>,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<PushBookmark> =
        bookmarks.map {
            PushBookmark(
                id = bookmarkSyncId(it.url, profileId),
                url = it.url,
                title = it.title,
                folder = it.folder,
                deleted = false,
                updatedAt = it.createdAt
            )
        }

    fun pushCredentialsFromLocal(
        credentials: List<CredentialEntity>,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<PushCredential> =
        credentials.map {
            PushCredential(
                id = credentialSyncId(it.origin, it.username, profileId),
                origin = it.origin,
                username = it.username,
                passwordCipher = it.passwordCipher,
                iv = it.iv,
                deleted = false,
                updatedAt = it.createdAt
            )
        }

    /** Stable tombstone id matching [bookmarkSyncId] so deletion updates the exact server row. */
    fun bookmarkTombstoneId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = bookmarkSyncId(url, profileId)

    fun credentialTombstoneId(
        origin: String,
        username: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = credentialSyncId(origin, username, profileId)

    fun shortcutTombstoneId(
        url: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = shortcutSyncId(url, profileId)

    fun autofillTombstoneId(
        addressId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): String = autofillSyncId(addressId, profileId)

    /** Uploads the current local state (plus optional tombstones). Returns rows accepted. */
    fun push(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<SavedTabEntity>,
        credentials: List<PushCredential>
    ): Result<Int> = pushEntries(
        token = token,
        deviceId = deviceId,
        deviceName = deviceName,
        bookmarks = bookmarks,
        tabs = tabs.map {
            PushTab(
                id = it.tabId,
                url = it.url,
                title = it.title,
                position = it.sortOrder,
                deleted = false,
                updatedAt = it.lastAccessedAt
            )
        },
        credentials = credentials
    )

    data class PushChunk(
        val bookmarks: List<PushBookmark>,
        val tabs: List<PushTab>,
        val credentials: List<PushCredential>,
        val shortcuts: List<PushShortcut> = emptyList(),
        val autofill: List<PushAutofill> = emptyList()
    )

    internal fun chunkPushPayloads(
        bookmarks: List<PushBookmark>,
        tabs: List<PushTab>,
        credentials: List<PushCredential>,
        shortcuts: List<PushShortcut> = emptyList(),
        autofill: List<PushAutofill> = emptyList()
    ): List<PushChunk> {
        val bmChunks = bookmarks.chunked(MAX_BOOKMARKS_PER_PUSH)
        val tabChunks = tabs.chunked(MAX_TABS_PER_PUSH)
        val credChunks = credentials.chunked(MAX_CREDENTIALS_PER_PUSH)
        val shortcutChunks = shortcuts.chunked(MAX_SHORTCUTS_PER_PUSH)
        val autofillChunks = autofill.chunked(MAX_AUTOFILL_PER_PUSH)
        val total = maxOf(1, bmChunks.size, tabChunks.size, credChunks.size, shortcutChunks.size, autofillChunks.size)
        return List(total) { idx ->
            PushChunk(
                bookmarks = bmChunks.getOrNull(idx).orEmpty(),
                tabs = tabChunks.getOrNull(idx).orEmpty(),
                credentials = credChunks.getOrNull(idx).orEmpty(),
                shortcuts = shortcutChunks.getOrNull(idx).orEmpty(),
                autofill = autofillChunks.getOrNull(idx).orEmpty()
            )
        }
    }

    internal fun parseErrorPayload(code: Int, text: String, prefix: String): SyncApiException {
        val trimmed = text.trim()
        var errorCode: String? = null
        var serverMsg: String? = null
        if (trimmed.startsWith("{")) {
            runCatching {
                val json = JSONObject(trimmed)
                errorCode = json.optString("error").takeIf { it.isNotBlank() }
                serverMsg = json.optString("message")
                    .ifBlank { json.optString("error_description") }
                    .takeIf { it.isNotBlank() }
            }
        }
        val detail = listOfNotNull(errorCode, serverMsg).joinToString(": ").ifBlank { "HTTP $code" }
        return SyncApiException(
            statusCode = code,
            errorCode = errorCode,
            message = "$prefix returned $code ($detail)"
        )
    }

    fun classifySyncError(error: Throwable): SyncErrorInfo {
        if (error is SyncApiException) {
            val kind = when {
                error.statusCode == 401 -> SyncErrorKind.AUTH_EXPIRED
                error.statusCode == 403 -> SyncErrorKind.FORBIDDEN
                error.statusCode == 413 -> SyncErrorKind.PAYLOAD_TOO_LARGE
                error.statusCode == 429 -> SyncErrorKind.RATE_LIMITED
                error.statusCode == 503 && error.errorCode == "auth_service_unavailable" ->
                    SyncErrorKind.AUTH_UNAVAILABLE
                error.statusCode in 500..599 -> SyncErrorKind.SERVER_ERROR
                else -> SyncErrorKind.UNKNOWN
            }
            return SyncErrorInfo(
                kind = kind,
                statusCode = error.statusCode,
                errorCode = error.errorCode,
                detail = error.message
            )
        }
        if (error is IOException) {
            return SyncErrorInfo(
                kind = SyncErrorKind.NETWORK_ERROR,
                detail = error.message.orEmpty()
            )
        }
        if (error is IllegalArgumentException && error.message?.contains("No sync category", ignoreCase = true) == true) {
            return SyncErrorInfo(kind = SyncErrorKind.NO_CATEGORIES, detail = error.message.orEmpty())
        }
        return SyncErrorInfo(
            kind = SyncErrorKind.UNKNOWN,
            detail = error::class.java.simpleName
        )
    }

    /** Uploads delta bookmarks, tabs, credentials, shortcuts, and E2E-encrypted autofill rows. */
    fun pushEntries(
        token: String,
        deviceId: String,
        deviceName: String,
        bookmarks: List<PushBookmark>,
        tabs: List<PushTab>,
        credentials: List<PushCredential>,
        shortcuts: List<PushShortcut> = emptyList(),
        autofill: List<PushAutofill> = emptyList()
    ): Result<Int> = runCatching {
        val chunks = chunkPushPayloads(bookmarks, tabs, credentials, shortcuts, autofill)
        var totalPushed = 0
        for (chunk in chunks) {
            val body = JSONObject().apply {
                put(
                    "device",
                    JSONObject().apply {
                        put("id", deviceId)
                        put("name", deviceName)
                        put("platform", "android")
                    }
                )
                put("bookmarks", JSONArray().apply {
                    chunk.bookmarks.forEach { bookmark ->
                        put(
                            JSONObject().apply {
                                put("id", bookmark.id)
                                put("url", bookmark.url)
                                put("title", bookmark.title)
                                put("folder", bookmark.folder)
                                put("sortOrder", 0)
                                put("deleted", bookmark.deleted)
                                if (bookmark.updatedAt > 0L) {
                                    put("updatedAt", bookmark.updatedAt)
                                }
                            }
                        )
                    }
                })
                put("tabs", JSONArray().apply {
                    chunk.tabs.forEach { tab ->
                        put(
                            JSONObject().apply {
                                put("id", tab.id)
                                put("url", tab.url)
                                put("title", tab.title)
                                put("position", tab.position)
                                put("deleted", tab.deleted)
                                if (tab.updatedAt > 0L) {
                                    put("updatedAt", tab.updatedAt)
                                }
                            }
                        )
                    }
                })
                put("credentials", JSONArray().apply {
                    chunk.credentials.forEach { credential ->
                        put(
                            JSONObject().apply {
                                put("id", credential.id)
                                put("origin", credential.origin)
                                put("username", credential.username)
                                // Portable E2E ciphertext: the server never sees a password.
                                put("passwordCipher", credential.passwordCipher)
                                put("iv", credential.iv)
                                put("deleted", credential.deleted)
                                if (credential.updatedAt > 0L) {
                                    put("updatedAt", credential.updatedAt)
                                }
                            }
                        )
                    }
                })
                put("shortcuts", JSONArray().apply {
                    chunk.shortcuts.forEach { shortcut ->
                        put(
                            JSONObject().apply {
                                put("id", shortcut.id)
                                put("url", shortcut.url)
                                put("title", shortcut.title)
                                put("accentColor", shortcut.accentColor)
                                put("position", shortcut.position)
                                put("deleted", shortcut.deleted)
                                if (shortcut.updatedAt > 0L) {
                                    put("updatedAt", shortcut.updatedAt)
                                }
                            }
                        )
                    }
                })
                put("autofill", JSONArray().apply {
                    chunk.autofill.forEach { entry ->
                        put(
                            JSONObject().apply {
                                put("id", entry.id)
                                // Generic non-PII label only; real name/address live inside valueCipher.
                                put("label", entry.label)
                                put("valueCipher", entry.valueCipher)
                                put("iv", entry.iv)
                                put("kind", entry.kind)
                                put("deleted", entry.deleted)
                                if (entry.updatedAt > 0L) {
                                    put("updatedAt", entry.updatedAt)
                                }
                            }
                        )
                    }
                })
            }
            val json = request("$BASE_URL/v1/sync/push", "POST", token, body.toString())
            totalPushed += json.optInt("pushed", 0)
        }
        totalPushed
    }

    fun pull(token: String, since: Long): Result<Pulled> = runCatching {
        val json = request("$BASE_URL/v1/sync/pull?since=$since", "GET", token, null)
        val bookmarks = mutableListOf<RemoteBookmark>()
        json.optJSONArray("bookmarks")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                bookmarks.add(
                    RemoteBookmark(
                        id = row.optString("id"),
                        url = row.optString("url"),
                        title = row.optString("title"),
                        folder = row.optString("folder"),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1,
                        updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L))
                    )
                )
            }
        }
        val tabs = mutableListOf<RemoteTab>()
        json.optJSONArray("tabs")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                tabs.add(
                    RemoteTab(
                        id = row.optString("id"),
                        deviceId = row.optString("device_id").ifBlank { row.optString("deviceId") },
                        url = row.optString("url"),
                        title = row.optString("title"),
                        position = row.optInt("position", 0),
                        updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                    )
                )
            }
        }
        val credentials = mutableListOf<RemoteCredential>()
        json.optJSONArray("credentials")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                credentials.add(
                    RemoteCredential(
                        id = row.optString("id"),
                        origin = row.optString("origin"),
                        username = row.optString("username"),
                        passwordCipher = row.optString("password_cipher").ifBlank {
                            row.optString("passwordCipher")
                        },
                        iv = row.optString("iv"),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1,
                        updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L))
                    )
                )
            }
        }
        val shortcuts = mutableListOf<RemoteShortcut>()
        json.optJSONArray("shortcuts")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                shortcuts.add(
                    RemoteShortcut(
                        id = row.optString("id"),
                        url = row.optString("url"),
                        title = row.optString("title"),
                        accentColor = row.optLong("accent_color", row.optLong("accentColor", 0L)),
                        position = row.optInt("position", 0),
                        updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                    )
                )
            }
        }
        val autofill = mutableListOf<RemoteAutofill>()
        json.optJSONArray("autofill")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                autofill.add(
                    RemoteAutofill(
                        id = row.optString("id"),
                        label = row.optString("label"),
                        valueCipher = row.optString("value_cipher").ifBlank {
                            row.optString("valueCipher")
                        },
                        iv = row.optString("iv"),
                        kind = row.optString("kind", "address"),
                        updatedAt = row.optLong("updated_at", row.optLong("updatedAt", 0L)),
                        deleted = row.optBoolean("deleted") || row.optInt("deleted", 0) == 1
                    )
                )
            }
        }
        val devices = mutableListOf<RemoteDevice>()
        json.optJSONArray("devices")?.let { array ->
            for (i in 0 until array.length()) {
                val row = array.optJSONObject(i) ?: continue
                devices.add(
                    RemoteDevice(
                        id = row.optString("id"),
                        name = row.optString("name"),
                        platform = row.optString("platform"),
                        lastSeen = row.optLong("last_seen", 0L)
                    )
                )
            }
        }
        val cursor = when {
            json.has("cursor") -> json.optLong("cursor", 0L)
            else -> System.currentTimeMillis()
        }
        Pulled(
            bookmarks = bookmarks,
            tabs = tabs,
            credentials = credentials,
            shortcuts = shortcuts,
            autofill = autofill,
            devices = devices,
            cursor = cursor
        )
    }

    /** Uploads an encrypted snapshot for `kind` (`shortcuts` or `settings`) to `/v1/backup/<kind>`. */
    fun putBackup(
        token: String,
        kind: String,
        encryptedPayload: String,
        version: Int = 1
    ): Result<Long> = runCatching {
        val body = JSONObject().apply {
            put("data", encryptedPayload)
            put("version", version)
        }
        val json = request("$BASE_URL/v1/backup/$kind", "PUT", token, body.toString())
        json.optLong("at", System.currentTimeMillis())
    }

    /** Downloads an encrypted snapshot for `kind`. Returns `null` when none exists yet (404). */
    fun getBackup(token: String, kind: String): Result<RemoteBackup?> = runCatching {
        val (code, text) = rawRequest("$BASE_URL/v1/backup/$kind", "GET", token, null)
        if (code == 404) return@runCatching null
        if (code !in 200..299) throw parseErrorPayload(code, text, "Backup API")
        val json = JSONObject(text)
        RemoteBackup(
            kind = json.optString("kind", kind),
            version = json.optInt("version", 1),
            updatedAt = json.optLong("updated_at", 0L),
            data = json.optString("data")
        )
    }

    private fun request(url: String, method: String, token: String, body: String?): JSONObject {
        val (code, text) = rawRequest(url, method, token, body)
        if (code !in 200..299) throw parseErrorPayload(code, text, "Sync API")
        return JSONObject(text)
    }

    private fun rawRequest(
        url: String,
        method: String,
        token: String,
        body: String?
    ): Pair<Int, String> {
        com.skonester.shiira.browser.data.UpstreamServices.requireAllowed(url)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 20_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
            }
        }
        try {
            if (body != null) connection.outputStream.use { it.write(body.toByteArray()) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to text
        } finally {
            connection.disconnect()
        }
    }
}
