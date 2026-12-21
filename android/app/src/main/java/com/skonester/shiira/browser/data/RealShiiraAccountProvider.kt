package com.skonester.shiira.browser.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Real Shiira Accounts provider: OAuth 2.0 + PKCE against accounts.bansify.com,
 * scoped per [BrowserProfile] (just like Chrome desktop profiles).
 *
 * Each browser profile maintains its own independent encrypted OAuth tokens, account
 * identity, sync toggles, and sync passphrase. Two profiles can sign into completely
 * different Shiira accounts, sign into the same Shiira account independently, or
 * stay signed out as local profiles.
 *
 * Legacy un-prefixed DataStore keys map to [BrowserProfileStore.DEFAULT_PROFILE_ID]
 * so existing signed-in users upgrade with zero session loss.
 */
class RealShiiraAccountProvider(private val context: Context) : ShiiraAccountProvider {

    data class SignedInProfileResult(
        val profileId: String,
        val displayName: String,
        val email: String
    )

    sealed class TokenResult {
        data class Success(val accessToken: String) : TokenResult()
        data class AuthRequired(val reason: String) : TokenResult()
        data class ServerError(val statusCode: Int, val detail: String) : TokenResult()
        data class NetworkError(val cause: Throwable?) : TokenResult()
    }

    private companion object {
        /** How long a started sign-in stays valid before a new PKCE pair is generated. */
        const val PENDING_FLOW_TTL_MS = 10 * 60 * 1000L
    }

    private val refreshMutex = Mutex()
    private val _activeProfileId = MutableStateFlow(BrowserProfileStore.DEFAULT_PROFILE_ID)

    fun setActiveProfile(profileId: String) {
        _activeProfileId.value = profileId.ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
    }

    fun activeProfileId(): String = _activeProfileId.value

    private object FlowKeys {
        val PENDING_VERIFIER = stringPreferencesKey("pending_code_verifier")
        val PENDING_STATE = stringPreferencesKey("pending_oauth_state")
        val PENDING_AT = longPreferencesKey("pending_oauth_at")
        val PENDING_PROFILE_ID = stringPreferencesKey("pending_oauth_profile_id")
    }

    private class ScopedKeys(profileId: String) {
        private val prefix = if (profileId == BrowserProfileStore.DEFAULT_PROFILE_ID) {
            ""
        } else {
            "p_${profileId}_"
        }

        val IS_SIGNED_IN = booleanPreferencesKey("${prefix}is_signed_in")
        val USER_ID = stringPreferencesKey("${prefix}user_id")
        val DISPLAY_NAME = stringPreferencesKey("${prefix}display_name")
        val EMAIL = stringPreferencesKey("${prefix}email")
        val AVATAR_COLOR = longPreferencesKey("${prefix}avatar_color")
        val AVATAR_URL = stringPreferencesKey("${prefix}avatar_url")
        val AVATAR_UPDATED = stringPreferencesKey("${prefix}avatar_updated_at")
        val ACCESS_CIPHER = stringPreferencesKey("${prefix}access_token_cipher")
        val ACCESS_IV = stringPreferencesKey("${prefix}access_token_iv")
        val REFRESH_CIPHER = stringPreferencesKey("${prefix}refresh_token_cipher")
        val REFRESH_IV = stringPreferencesKey("${prefix}refresh_token_iv")
        val SYNC_EVERYTHING = booleanPreferencesKey("${prefix}sync_everything")
        val SYNC_SHORTCUTS = booleanPreferencesKey("${prefix}sync_shortcuts")
        val SYNC_BOOKMARKS = booleanPreferencesKey("${prefix}sync_bookmarks")
        val SYNC_SETTINGS = booleanPreferencesKey("${prefix}sync_settings")
        val SYNC_AUTOFILL = booleanPreferencesKey("${prefix}sync_autofill")
        val SYNC_PASSWORDS = booleanPreferencesKey("${prefix}sync_passwords")
        val AUTOCOMPLETE_SEARCHES = booleanPreferencesKey("${prefix}autocomplete_searches")
        val IMPROVE_SUGGESTIONS = booleanPreferencesKey("${prefix}improve_suggestions")
        val USAGE_REPORTS = booleanPreferencesKey("${prefix}usage_reports")
        val LAST_SYNCED_AT = longPreferencesKey("${prefix}last_synced_at")
        val LAST_SYNCED_SHORTCUTS_AT = longPreferencesKey("${prefix}last_synced_shortcuts_at")
        val LAST_SYNCED_BOOKMARKS_AT = longPreferencesKey("${prefix}last_synced_bookmarks_at")
        val LAST_SYNCED_SETTINGS_AT = longPreferencesKey("${prefix}last_synced_settings_at")
        val LAST_SYNCED_AUTOFILL_AT = longPreferencesKey("${prefix}last_synced_autofill_at")
        val LAST_SYNCED_PASSWORDS_AT = longPreferencesKey("${prefix}last_synced_passwords_at")
        val SYNC_PASSPHRASE_CIPHER = stringPreferencesKey("${prefix}sync_passphrase_cipher")
        val SYNC_PASSPHRASE_IV = stringPreferencesKey("${prefix}sync_passphrase_iv")
    }

    private fun readAccountState(prefs: Preferences, profileId: String): ShiiraAccountState {
        val keys = ScopedKeys(profileId)
        return runCatching {
            val shortcuts = prefs[keys.SYNC_SHORTCUTS] ?: true
            val bookmarks = prefs[keys.SYNC_BOOKMARKS] ?: true
            val settings = prefs[keys.SYNC_SETTINGS] ?: true
            val autofill = prefs[keys.SYNC_AUTOFILL] ?: false
            val passwords = prefs[keys.SYNC_PASSWORDS] ?: true
            // Master switch is ON strictly when all five individual categories are ON.
            val allOn = shortcuts && bookmarks && settings && autofill && passwords
            ShiiraAccountState(
                isSignedIn = prefs[keys.IS_SIGNED_IN] ?: false,
                userId = prefs[keys.USER_ID] ?: "",
                displayName = prefs[keys.DISPLAY_NAME] ?: "",
                email = prefs[keys.EMAIL] ?: "",
                avatarColorHex = prefs[keys.AVATAR_COLOR] ?: 0xFF1A73E8L,
                avatarUrl = prefs[keys.AVATAR_URL] ?: "",
                avatarUpdatedAt = prefs[keys.AVATAR_UPDATED] ?: "",
                syncEverything = allOn,
                syncShortcuts = shortcuts,
                syncBookmarks = bookmarks,
                syncSettings = settings,
                syncAutofill = autofill,
                syncPasswords = passwords,
                autocompleteSearches = prefs[keys.AUTOCOMPLETE_SEARCHES] ?: true,
                improveSearchSuggestions = prefs[keys.IMPROVE_SUGGESTIONS] ?: true,
                usageReportsEnabled = prefs[keys.USAGE_REPORTS] ?: false,
                lastSyncedAt = prefs[keys.LAST_SYNCED_AT] ?: 0L,
                lastSyncedShortcutsAt = prefs[keys.LAST_SYNCED_SHORTCUTS_AT] ?: 0L,
                lastSyncedBookmarksAt = prefs[keys.LAST_SYNCED_BOOKMARKS_AT] ?: 0L,
                lastSyncedSettingsAt = prefs[keys.LAST_SYNCED_SETTINGS_AT] ?: 0L,
                lastSyncedAutofillAt = prefs[keys.LAST_SYNCED_AUTOFILL_AT] ?: 0L,
                lastSyncedPasswordsAt = prefs[keys.LAST_SYNCED_PASSWORDS_AT] ?: 0L,
                isSyncing = false
            )
        }.getOrDefault(ShiiraAccountState())
    }

    val hasSyncPassphrase: Flow<Boolean> = combine(
        _activeProfileId,
        context.shiiraAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        val keys = ScopedKeys(profileId)
        !prefs[keys.SYNC_PASSPHRASE_CIPHER].isNullOrBlank() &&
            !prefs[keys.SYNC_PASSPHRASE_IV].isNullOrBlank()
    }

    suspend fun getSyncPassphrase(): String? {
        val keys = ScopedKeys(_activeProfileId.value)
        val prefs = context.shiiraAccountDataStore.data.first()
        val cipher = prefs[keys.SYNC_PASSPHRASE_CIPHER] ?: return null
        val iv = prefs[keys.SYNC_PASSPHRASE_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)?.takeIf { it.isNotBlank() }
    }

    suspend fun setSyncPassphrase(passphrase: String?) {
        val keys = ScopedKeys(_activeProfileId.value)
        val clean = passphrase?.trim().orEmpty()
        context.shiiraAccountDataStore.edit { prefs ->
            if (clean.isEmpty()) {
                prefs.remove(keys.SYNC_PASSPHRASE_CIPHER)
                prefs.remove(keys.SYNC_PASSPHRASE_IV)
            } else {
                val enc = PasswordCrypto.encrypt(clean)
                prefs[keys.SYNC_PASSPHRASE_CIPHER] = enc.cipherBase64
                prefs[keys.SYNC_PASSPHRASE_IV] = enc.ivBase64
            }
        }
    }

    override val accountState: Flow<ShiiraAccountState> = combine(
        _activeProfileId,
        context.shiiraAccountDataStore.data.catch { emit(emptyPreferences()) }
    ) { profileId, prefs ->
        readAccountState(prefs, profileId)
    }.catch { emit(ShiiraAccountState()) }

    /**
     * Emits a live map of `profileId -> ShiiraAccountState` across all browser profiles
     * so the unified Profile Sheet can display each profile's real Shiira photo, name, and email.
     */
    fun profileAccountsFlow(profiles: StateFlow<List<BrowserProfile>>): Flow<Map<String, ShiiraAccountState>> =
        combine(
            profiles,
            context.shiiraAccountDataStore.data.catch { emit(emptyPreferences()) }
        ) { profileList, prefs ->
            profileList.associate { profile ->
                profile.id to readAccountState(prefs, profile.id)
            }
        }.catch { emit(emptyMap()) }

    /**
     * Profile edits are not a thing in OAuth: the profile lives on Accounts.
     * Callers must use [beginSignIn] / [completeSignIn]; a no-op that reports success
     * would silently fake a signed-in state.
     */
    override suspend fun signIn(displayName: String, email: String, avatarColorHex: Long): Unit =
        error("Use beginSignIn/completeSignIn for the real OAuth flow")

    override suspend fun updateProfile(displayName: String, email: String, avatarColorHex: Long): Unit =
        error("Profile is edited on accounts.bansify.com, not in the browser")

    override suspend fun signOut() {
        clearProfileAccount(_activeProfileId.value, clearPendingFlow = true)
    }

    /**
     * Revokes tokens and wipes all Shiira Account keys for [profileId] without affecting
     * any other browser profile's account session.
     */
    suspend fun clearProfileAccount(profileId: String, clearPendingFlow: Boolean = false) {
        val keys = ScopedKeys(profileId)
        val prefsSnapshot = runCatching { context.shiiraAccountDataStore.data.first() }.getOrNull()
        val refreshToRevoke = prefsSnapshot?.let { p ->
            val c = p[keys.REFRESH_CIPHER]
            val iv = p[keys.REFRESH_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }
        val accessToRevoke = prefsSnapshot?.let { p ->
            val c = p[keys.ACCESS_CIPHER]
            val iv = p[keys.ACCESS_IV]
            if (c != null && iv != null) runCatching { PasswordCrypto.decrypt(c, iv) }.getOrNull() else null
        }

        // Always wipe local tokens first so sign-out cannot fail even when offline, then revoke server-side.
        context.shiiraAccountDataStore.edit { prefs ->
            prefs[keys.IS_SIGNED_IN] = false
            prefs[keys.USER_ID] = ""
            prefs[keys.DISPLAY_NAME] = ""
            prefs[keys.EMAIL] = ""
            prefs.remove(keys.AVATAR_URL)
            prefs.remove(keys.AVATAR_UPDATED)
            prefs.remove(keys.ACCESS_CIPHER)
            prefs.remove(keys.ACCESS_IV)
            prefs.remove(keys.REFRESH_CIPHER)
            prefs.remove(keys.REFRESH_IV)
            prefs.remove(keys.SYNC_PASSPHRASE_CIPHER)
            prefs.remove(keys.SYNC_PASSPHRASE_IV)
            prefs[keys.LAST_SYNCED_AT] = 0L
            prefs[keys.LAST_SYNCED_SHORTCUTS_AT] = 0L
            prefs[keys.LAST_SYNCED_BOOKMARKS_AT] = 0L
            prefs[keys.LAST_SYNCED_SETTINGS_AT] = 0L
            prefs[keys.LAST_SYNCED_AUTOFILL_AT] = 0L
            prefs[keys.LAST_SYNCED_PASSWORDS_AT] = 0L
            if (clearPendingFlow || prefs[FlowKeys.PENDING_PROFILE_ID] == profileId) {
                prefs.remove(FlowKeys.PENDING_VERIFIER)
                prefs.remove(FlowKeys.PENDING_STATE)
                prefs.remove(FlowKeys.PENDING_AT)
                prefs.remove(FlowKeys.PENDING_PROFILE_ID)
            }
        }

        if (!refreshToRevoke.isNullOrBlank()) {
            ShiiraOAuth.revoke(refreshToRevoke, tokenTypeHint = "refresh_token")
        }
        if (!accessToRevoke.isNullOrBlank()) {
            ShiiraOAuth.revoke(accessToRevoke, tokenTypeHint = "access_token")
        }
    }

    override suspend fun updateSyncPreferences(transform: (ShiiraAccountState) -> ShiiraAccountState) {
        val profileId = _activeProfileId.value
        val keys = ScopedKeys(profileId)
        val current = readAccountState(context.shiiraAccountDataStore.data.first(), profileId)
        val updated = transform(current)
        context.shiiraAccountDataStore.edit { prefs ->
            prefs[keys.SYNC_EVERYTHING] = updated.allCategoriesOn
            prefs[keys.SYNC_SHORTCUTS] = updated.syncShortcuts
            prefs[keys.SYNC_BOOKMARKS] = updated.syncBookmarks
            prefs[keys.SYNC_SETTINGS] = updated.syncSettings
            prefs[keys.SYNC_AUTOFILL] = updated.syncAutofill
            prefs[keys.SYNC_PASSWORDS] = updated.syncPasswords
            prefs[keys.AUTOCOMPLETE_SEARCHES] = updated.autocompleteSearches
            prefs[keys.IMPROVE_SUGGESTIONS] = updated.improveSearchSuggestions
            prefs[keys.USAGE_REPORTS] = updated.usageReportsEnabled
        }
    }

    /**
     * Records the timestamp after a successful SyncEngine.sync. The actual network
     * work lives in [com.skonester.shiira.browser.sync.SyncEngine]; this only stamps the UI.
     */
    override suspend fun performSync(): Long {
        val profileId = _activeProfileId.value
        val state = readAccountState(context.shiiraAccountDataStore.data.first(), profileId)
        if (!state.isSignedIn) return 0L
        val keys = ScopedKeys(profileId)
        val now = System.currentTimeMillis()
        context.shiiraAccountDataStore.edit { prefs -> prefs[keys.LAST_SYNCED_AT] = now }
        return now
    }

    /**
     * Records the overall timestamp plus individual timestamps strictly for categories
     * that actually succeeded during this sync run.
     */
    suspend fun recordCategorySyncTimestamps(
        shortcuts: Boolean,
        bookmarks: Boolean,
        settings: Boolean,
        autofill: Boolean,
        passwords: Boolean,
        timestamp: Long = System.currentTimeMillis()
    ): Long {
        val profileId = _activeProfileId.value
        val state = readAccountState(context.shiiraAccountDataStore.data.first(), profileId)
        if (!state.isSignedIn) return 0L
        val keys = ScopedKeys(profileId)
        context.shiiraAccountDataStore.edit { prefs ->
            prefs[keys.LAST_SYNCED_AT] = timestamp
            if (shortcuts) prefs[keys.LAST_SYNCED_SHORTCUTS_AT] = timestamp
            if (bookmarks) prefs[keys.LAST_SYNCED_BOOKMARKS_AT] = timestamp
            if (settings) prefs[keys.LAST_SYNCED_SETTINGS_AT] = timestamp
            if (autofill) prefs[keys.LAST_SYNCED_AUTOFILL_AT] = timestamp
            if (passwords) prefs[keys.LAST_SYNCED_PASSWORDS_AT] = timestamp
        }
        return timestamp
    }

    /**
     * Builds the authorize URL and remembers the PKCE verifier + target profile for the callback.
     *
     * If a flow is already in progress for the SAME profile (a second tap, or coming back to
     * the consent page), the existing verifier is reused so the first code won't fail PKCE.
     */
    suspend fun beginSignIn(profileId: String = _activeProfileId.value): String {
        val targetProfileId = profileId.ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        val prefs = context.shiiraAccountDataStore.data.first()
        val existingVerifier = prefs[FlowKeys.PENDING_VERIFIER]
        val existingState = prefs[FlowKeys.PENDING_STATE]
        val existingProfileId = prefs[FlowKeys.PENDING_PROFILE_ID] ?: BrowserProfileStore.DEFAULT_PROFILE_ID
        val startedAt = prefs[FlowKeys.PENDING_AT] ?: 0L
        val stillFresh = System.currentTimeMillis() - startedAt < PENDING_FLOW_TTL_MS

        if (
            !existingVerifier.isNullOrBlank() &&
            !existingState.isNullOrBlank() &&
            stillFresh &&
            existingProfileId == targetProfileId
        ) {
            return ShiiraOAuth.authorizeUrl(
                ShiiraOAuth.pkceFromVerifier(existingVerifier, existingState)
            )
        }

        val pkce = ShiiraOAuth.newPkce()
        context.shiiraAccountDataStore.edit { p ->
            p[FlowKeys.PENDING_VERIFIER] = pkce.verifier
            p[FlowKeys.PENDING_STATE] = pkce.state
            p[FlowKeys.PENDING_AT] = System.currentTimeMillis()
            p[FlowKeys.PENDING_PROFILE_ID] = targetProfileId
        }
        return ShiiraOAuth.authorizeUrl(pkce)
    }

    /** Handles the redirect from accounts.bansify.com and stores encrypted tokens for the profile that started sign-in. */
    suspend fun completeSignInWithProfile(callback: Uri): Result<SignedInProfileResult> = runCatching {
        val error = callback.getQueryParameter("error")
        if (!error.isNullOrBlank()) error("Sign-in was cancelled ($error)")

        val code = callback.getQueryParameter("code")
            ?: error("The redirect carried no code")
        val state = callback.getQueryParameter("state")

        val prefs = context.shiiraAccountDataStore.data.first()
        val expectedState = prefs[FlowKeys.PENDING_STATE]
        // CSRF: state is mandatory. A missing expected state means no in-flight flow —
        // skip verification only makes a crafted redirect acceptable, which is the bug.
        if (expectedState.isNullOrBlank()) {
            error("No sign-in was in progress (state missing)")
        }
        if (state.isNullOrBlank() || state != expectedState) {
            error("Sign-in state did not match")
        }
        val verifier = prefs[FlowKeys.PENDING_VERIFIER] ?: error("No sign-in was in progress")
        val targetProfileId = prefs[FlowKeys.PENDING_PROFILE_ID]?.takeIf { it.isNotBlank() }
            ?: _activeProfileId.value

        val tokens = ShiiraOAuth.exchangeCode(code, verifier).getOrThrow()
        val profile = ShiiraOAuth.userInfo(tokens.accessToken).getOrThrow()

        val access = PasswordCrypto.encrypt(tokens.accessToken)
        val refresh = tokens.refreshToken?.let { PasswordCrypto.encrypt(it) }
        val keys = ScopedKeys(targetProfileId)

        context.shiiraAccountDataStore.edit { p ->
            p[keys.IS_SIGNED_IN] = true
            p[keys.USER_ID] = profile.userId
            p[keys.DISPLAY_NAME] = profile.displayName
            p[keys.AVATAR_URL] = profile.avatarUrl
            p[keys.AVATAR_UPDATED] = profile.avatarUpdatedAt
            p[keys.EMAIL] = profile.email
            p[keys.ACCESS_CIPHER] = access.cipherBase64
            p[keys.ACCESS_IV] = access.ivBase64
            if (refresh != null) {
                p[keys.REFRESH_CIPHER] = refresh.cipherBase64
                p[keys.REFRESH_IV] = refresh.ivBase64
            }
            p.remove(FlowKeys.PENDING_VERIFIER)
            p.remove(FlowKeys.PENDING_STATE)
            p.remove(FlowKeys.PENDING_AT)
            p.remove(FlowKeys.PENDING_PROFILE_ID)
            p[keys.LAST_SYNCED_AT] = 0L
            p[keys.LAST_SYNCED_SHORTCUTS_AT] = 0L
            p[keys.LAST_SYNCED_BOOKMARKS_AT] = 0L
            p[keys.LAST_SYNCED_SETTINGS_AT] = 0L
            p[keys.LAST_SYNCED_AUTOFILL_AT] = 0L
            p[keys.LAST_SYNCED_PASSWORDS_AT] = 0L
        }

        SignedInProfileResult(
            profileId = targetProfileId,
            displayName = profile.displayName,
            email = profile.email
        )
    }

    /** Handles the redirect from accounts.bansify.com and stores encrypted tokens. */
    suspend fun completeSignIn(callback: Uri): Result<Unit> =
        completeSignInWithProfile(callback).map {}

    /** Decrypted access token for API calls for the active profile. Never log this value. */
    suspend fun accessToken(): String? {
        val keys = ScopedKeys(_activeProfileId.value)
        val prefs = context.shiiraAccountDataStore.data.first()
        val cipher = prefs[keys.ACCESS_CIPHER] ?: return null
        val iv = prefs[keys.ACCESS_IV] ?: return null
        return PasswordCrypto.decrypt(cipher, iv)
    }

    /**
     * Resolves a usable access token and classifies failure causes accurately so callers can
     * distinguish expired/revoked sessions from real network outages or server errors.
     */
    suspend fun resolveAccessToken(failedToken: String? = null): TokenResult {
        val profileId = _activeProfileId.value
        val keys = ScopedKeys(profileId)
        val initialPrefs = context.shiiraAccountDataStore.data.first()
        if (initialPrefs[keys.IS_SIGNED_IN] != true) {
            return TokenResult.AuthRequired("not_signed_in")
        }
        val initialCipher = initialPrefs[keys.ACCESS_CIPHER]
        val initialIv = initialPrefs[keys.ACCESS_IV]
        val initialCurrent = if (initialCipher != null && initialIv != null) {
            PasswordCrypto.decrypt(initialCipher, initialIv)
        } else null

        if (!initialCurrent.isNullOrBlank() && (failedToken == null || initialCurrent != failedToken)) {
            return TokenResult.Success(initialCurrent)
        }

        return refreshMutex.withLock {
            // Re-check under the lock in case a concurrent caller already rotated the token.
            val prefs = context.shiiraAccountDataStore.data.first()
            if (prefs[keys.IS_SIGNED_IN] != true) {
                return@withLock TokenResult.AuthRequired("not_signed_in")
            }

            val accessCipher = prefs[keys.ACCESS_CIPHER]
            val accessIv = prefs[keys.ACCESS_IV]
            val current = if (accessCipher != null && accessIv != null) {
                PasswordCrypto.decrypt(accessCipher, accessIv)
            } else null

            if (!current.isNullOrBlank() && (failedToken == null || current != failedToken)) {
                return@withLock TokenResult.Success(current)
            }

            val refreshCipher = prefs[keys.REFRESH_CIPHER]
            val refreshIv = prefs[keys.REFRESH_IV]
            if (refreshCipher == null || refreshIv == null) {
                return@withLock TokenResult.AuthRequired("missing_refresh_token")
            }
            val refreshToken = PasswordCrypto.decrypt(refreshCipher, refreshIv)
            if (refreshToken.isNullOrBlank()) {
                return@withLock TokenResult.AuthRequired("unreadable_refresh_token")
            }

            val refreshResult = ShiiraOAuth.refresh(refreshToken)
            val tokens = refreshResult.getOrElse { error ->
                return@withLock when (error) {
                    is OAuthHttpException -> {
                        if (error.statusCode in listOf(400, 401, 403) ||
                            error.errorCode == "invalid_grant" ||
                            error.errorCode == "invalid_token" ||
                            error.errorCode == "invalid_client"
                        ) {
                            TokenResult.AuthRequired(error.errorCode ?: "http_${error.statusCode}")
                        } else {
                            TokenResult.ServerError(error.statusCode, error.message)
                        }
                    }
                    is java.io.IOException -> TokenResult.NetworkError(error)
                    else -> TokenResult.ServerError(0, error::class.java.simpleName)
                }
            }
            val newAccess = runCatching { PasswordCrypto.encrypt(tokens.accessToken) }.getOrNull()
                ?: return@withLock TokenResult.AuthRequired("keystore_unavailable")
            val newRefresh = tokens.refreshToken?.let { token ->
                runCatching { PasswordCrypto.encrypt(token) }.getOrNull()
            }
            context.shiiraAccountDataStore.edit { p ->
                // Sign-out may have raced the refresh — never resurrect a cleared session.
                if (p[keys.IS_SIGNED_IN] != true) return@edit
                p[keys.ACCESS_CIPHER] = newAccess.cipherBase64
                p[keys.ACCESS_IV] = newAccess.ivBase64
                if (newRefresh != null) {
                    p[keys.REFRESH_CIPHER] = newRefresh.cipherBase64
                    p[keys.REFRESH_IV] = newRefresh.ivBase64
                }
            }
            val stillSignedIn = context.shiiraAccountDataStore.data.first()[keys.IS_SIGNED_IN] == true
            if (stillSignedIn) {
                TokenResult.Success(tokens.accessToken)
            } else {
                TokenResult.AuthRequired("signed_out")
            }
        }
    }

    /**
     * Returns a usable access token for the active profile, refreshing via the stored refresh
     * token when the current one is missing or the server has rejected it. Returns null when
     * neither token works — prefer [resolveAccessToken] when failure reason matters.
     */
    suspend fun usableAccessToken(failedToken: String? = null): String? =
        (resolveAccessToken(failedToken) as? TokenResult.Success)?.accessToken
}
