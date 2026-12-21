package com.skonester.shiira.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

internal val Context.shiiraAccountDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shiira_account_store"
)

data class ShiiraAccountState(
    val isSignedIn: Boolean = false,
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val avatarColorHex: Long = 0xFF1A73E8L,
    /** Account picture URL; the letter avatar is the fallback while it is empty or loading. */
    val avatarUrl: String = "",
    val avatarUpdatedAt: String = "",
    val syncEverything: Boolean = false,
    val syncShortcuts: Boolean = true,
    val syncBookmarks: Boolean = true,
    val syncSettings: Boolean = true,
    /** E2E-encrypted autofill names, addresses, phones, and emails. Default off until enabled. */
    val syncAutofill: Boolean = false,
    /** Saved passwords encrypted on the device before leaving the phone. */
    val syncPasswords: Boolean = true,
    val autocompleteSearches: Boolean = true,
    val improveSearchSuggestions: Boolean = true,
    val usageReportsEnabled: Boolean = false,
    val lastSyncedAt: Long = 0L,
    val lastSyncedShortcutsAt: Long = 0L,
    val lastSyncedBookmarksAt: Long = 0L,
    val lastSyncedSettingsAt: Long = 0L,
    val lastSyncedAutofillAt: Long = 0L,
    val lastSyncedPasswordsAt: Long = 0L,
    val isSyncing: Boolean = false
) {
    val allCategoriesOn: Boolean
        get() = syncShortcuts && syncBookmarks && syncSettings && syncAutofill && syncPasswords

    /** Master switch shows ON only when all five individual categories are ON. */
    val effectiveSyncEverything: Boolean get() = allCategoriesOn

    val effectiveShortcutsSync: Boolean get() = isSignedIn && syncShortcuts
    val effectiveBookmarksSync: Boolean get() = isSignedIn && syncBookmarks
    val effectiveSettingsSync: Boolean get() = isSignedIn && syncSettings
    val effectiveAutofillSync: Boolean get() = isSignedIn && syncAutofill
    val effectivePasswordsSync: Boolean get() = isSignedIn && syncPasswords

    /** Turns all five categories ON when [enabled] is true, or all five OFF when false. */
    fun withMasterSync(enabled: Boolean): ShiiraAccountState = copy(
        syncEverything = enabled,
        syncShortcuts = enabled,
        syncBookmarks = enabled,
        syncSettings = enabled,
        syncAutofill = enabled,
        syncPasswords = enabled
    )

    /** Applies an individual category change and keeps [syncEverything] equal to all-five-on. */
    fun withCategorySync(
        shortcuts: Boolean = syncShortcuts,
        bookmarks: Boolean = syncBookmarks,
        settings: Boolean = syncSettings,
        autofill: Boolean = syncAutofill,
        passwords: Boolean = syncPasswords
    ): ShiiraAccountState = copy(
        syncShortcuts = shortcuts,
        syncBookmarks = bookmarks,
        syncSettings = settings,
        syncAutofill = autofill,
        syncPasswords = passwords,
        syncEverything = shortcuts && bookmarks && settings && autofill && passwords
    )

    val activeSyncCategoriesCount: Int
        get() = listOf(
            effectiveShortcutsSync,
            effectiveBookmarksSync,
            effectiveSettingsSync,
            effectiveAutofillSync,
            effectivePasswordsSync
        ).count { it }

    val initialLetter: String
        get() = displayName.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
            ?: email.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
            ?: "B"
}

/**
 * Clean contract for Shiira Account authentication & cloud sync,
 * implemented by [RealShiiraAccountProvider].
 */
interface ShiiraAccountProvider {
    val accountState: Flow<ShiiraAccountState>
    suspend fun signIn(displayName: String, email: String, avatarColorHex: Long = 0xFF1A73E8L)
    suspend fun updateProfile(displayName: String, email: String, avatarColorHex: Long)
    suspend fun signOut()
    suspend fun updateSyncPreferences(transform: (ShiiraAccountState) -> ShiiraAccountState)
    suspend fun performSync(): Long
}
