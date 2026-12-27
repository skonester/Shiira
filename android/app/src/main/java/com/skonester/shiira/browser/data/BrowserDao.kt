package com.skonester.shiira.browser.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface BrowserDao {
    // --- Bookmarks (profile-scoped) ---
    @Query("SELECT * FROM bookmarks WHERE profileId = :profileId ORDER BY createdAt DESC")
    fun getAllBookmarks(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<BookmarkEntity>>

    @Query("SELECT * FROM bookmarks WHERE profileId = :profileId AND url = :url LIMIT 1")
    suspend fun getBookmarkByUrl(url: String, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): BookmarkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmark(bookmark: BookmarkEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBookmarks(bookmarks: List<BookmarkEntity>)

    @Update
    suspend fun updateBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteBookmarkById(id: Long)

    @Query("DELETE FROM bookmarks WHERE profileId = :profileId AND url = :url")
    suspend fun deleteBookmarkByUrl(url: String, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query("DELETE FROM bookmarks WHERE profileId = :profileId")
    suspend fun deleteBookmarksForProfile(profileId: String)

    // --- History (profile-scoped) ---
    @Query("SELECT * FROM history WHERE profileId = :profileId ORDER BY visitedAt DESC")
    fun getAllHistory(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<HistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(entry: HistoryEntity)

    @Query("DELETE FROM history WHERE profileId = :profileId AND url = :url")
    suspend fun deleteHistoryByUrl(url: String, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query("DELETE FROM history WHERE id = :id")
    suspend fun deleteHistoryById(id: Long)

    @Query("SELECT DISTINCT url FROM history WHERE profileId = :profileId AND visitedAt >= :sinceTimestamp")
    suspend fun getHistoryUrlsSince(sinceTimestamp: Long, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): List<String>

    @Query("DELETE FROM history WHERE profileId = :profileId AND visitedAt >= :sinceTimestamp")
    suspend fun deleteHistorySince(sinceTimestamp: Long, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query(
        "DELETE FROM history WHERE profileId = :profileId AND id NOT IN " +
            "(SELECT id FROM history WHERE profileId = :profileId ORDER BY visitedAt DESC LIMIT :keep)"
    )
    suspend fun pruneHistoryTo(keep: Int, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query("DELETE FROM history WHERE profileId = :profileId")
    suspend fun clearAllHistory(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query("DELETE FROM history")
    suspend fun clearAllHistoryEveryProfile()

    // --- Downloads (profile-scoped) ---
    @Query("SELECT * FROM downloads WHERE profileId = :profileId ORDER BY downloadedAt DESC")
    fun getAllDownloads(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(download: DownloadEntity): Long

    @Query("UPDATE downloads SET status = :status, sizeBytes = :sizeBytes, localPath = :localPath WHERE id = :id")
    suspend fun updateDownloadStatus(id: Long, status: String, sizeBytes: Long, localPath: String)

    @Query("UPDATE downloads SET fileName = :fileName, status = :status, sizeBytes = :sizeBytes, localPath = :localPath WHERE id = :id")
    suspend fun updateDownloadCompleted(id: Long, fileName: String, status: String, sizeBytes: Long, localPath: String)

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getDownloadById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status = 'Downloading' AND managerId >= 0")
    suspend fun getActiveDownloads(): List<DownloadEntity>

    @Query("SELECT * FROM downloads WHERE status = 'Downloading' AND managerId >= 0")
    fun getActiveDownloadsFlow(): Flow<List<DownloadEntity>>

    @Query("UPDATE downloads SET managerId = :managerId, status = :status WHERE id = :id")
    suspend fun updateDownloadManagerId(id: Long, managerId: Long, status: String)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownloadById(id: Long)

    @Query("DELETE FROM downloads WHERE profileId = :profileId")
    suspend fun deleteDownloadsForProfile(profileId: String)

    @Query("DELETE FROM downloads")
    suspend fun clearAllDownloads()

    // --- Quick Shortcuts (profile-scoped) ---
    @Query("SELECT * FROM shortcuts WHERE profileId = :profileId ORDER BY sortOrder ASC, id ASC")
    fun getAllShortcuts(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<ShortcutEntity>>

    @Query("SELECT COUNT(*) FROM shortcuts WHERE profileId = :profileId")
    suspend fun getShortcutCount(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcuts(shortcuts: List<ShortcutEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortcut(shortcut: ShortcutEntity)

    @Update
    suspend fun updateShortcut(shortcut: ShortcutEntity)

    @Update
    suspend fun updateShortcuts(shortcuts: List<ShortcutEntity>)

    @Transaction
    suspend fun reorderShortcuts(ordered: List<ShortcutEntity>) {
        if (ordered.isEmpty()) return
        val normalized = ordered.mapIndexed { index, entity -> entity.copy(sortOrder = index) }
        updateShortcuts(normalized)
    }

    @Query("DELETE FROM shortcuts WHERE id = :id")
    suspend fun deleteShortcutById(id: Long)

    @Query("DELETE FROM shortcuts WHERE profileId = :profileId")
    suspend fun deleteShortcutsForProfile(profileId: String)

    // --- Saved Tabs (profile-scoped) ---
    @Query("SELECT * FROM saved_tabs WHERE profileId = :profileId ORDER BY sortOrder ASC, lastAccessedAt ASC")
    suspend fun getSavedTabsOnce(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): List<SavedTabEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveTabs(tabs: List<SavedTabEntity>)

    @Query("DELETE FROM saved_tabs WHERE profileId = :profileId")
    suspend fun clearSavedTabs(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    @Query("DELETE FROM saved_tabs")
    suspend fun clearAllSavedTabsEveryProfile()

    @Transaction
    suspend fun replaceSavedTabs(
        tabs: List<SavedTabEntity>,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ) {
        clearSavedTabs(profileId)
        if (tabs.isNotEmpty()) saveTabs(tabs)
    }

    // --- Encrypted Credentials (profile-scoped) ---
    @Query("SELECT * FROM credentials WHERE profileId = :profileId ORDER BY origin ASC, username ASC")
    fun getAllCredentials(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<CredentialEntity>>

    @Query("SELECT * FROM credentials WHERE profileId = :profileId AND origin = :origin ORDER BY createdAt DESC")
    suspend fun getCredentialsForOrigin(
        origin: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<CredentialEntity>

    @Query("SELECT * FROM credentials WHERE profileId = :profileId AND origin = :origin AND username = :username LIMIT 1")
    suspend fun getCredentialByOriginAndUsername(
        origin: String,
        username: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): CredentialEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCredential(credential: CredentialEntity): Long

    @Update
    suspend fun updateCredential(credential: CredentialEntity)

    @Query("DELETE FROM credentials WHERE id = :id")
    suspend fun deleteCredentialById(id: Long)

    @Query("DELETE FROM credentials WHERE profileId = :profileId")
    suspend fun deleteAllCredentials(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID)

    // --- Reading List (profile-scoped) ---
    @Query("SELECT * FROM reading_list WHERE profileId = :profileId ORDER BY savedAt DESC")
    fun getAllReadingList(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<ReadingListEntity>>

    @Query("SELECT * FROM reading_list WHERE profileId = :profileId AND url = :url LIMIT 1")
    suspend fun getReadingListByUrl(url: String, profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): ReadingListEntity?

    @Query("SELECT * FROM reading_list WHERE id = :id LIMIT 1")
    suspend fun getReadingListById(id: Long): ReadingListEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadingListItem(item: ReadingListEntity): Long

    @Update
    suspend fun updateReadingListItem(item: ReadingListEntity)

    @Query("UPDATE reading_list SET isRead = :isRead WHERE id = :id")
    suspend fun setReadingListItemRead(id: Long, isRead: Boolean)

    @Query("DELETE FROM reading_list WHERE id = :id")
    suspend fun deleteReadingListById(id: Long)

    @Query("DELETE FROM reading_list WHERE profileId = :profileId")
    suspend fun deleteReadingListForProfile(profileId: String)

    // --- Passkeys (profile-scoped, API 34+ provider & synced vault) ---
    @Query("SELECT * FROM passkeys WHERE profileId = :profileId ORDER BY rpId ASC, userName ASC")
    fun getAllPasskeys(profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID): Flow<List<PasskeyEntity>>

    @Query("SELECT * FROM passkeys WHERE profileId = :profileId AND rpId = :rpId ORDER BY lastUsedAt DESC, createdAt DESC")
    suspend fun getPasskeysForRpId(
        rpId: String,
        profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
    ): List<PasskeyEntity>

    @Query("SELECT * FROM passkeys WHERE credentialId = :credentialId LIMIT 1")
    suspend fun getPasskeyByCredentialId(credentialId: String): PasskeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPasskey(passkey: PasskeyEntity): Long

    @Query("UPDATE passkeys SET signCount = :newSignCount, lastUsedAt = :usedAt WHERE credentialId = :credentialId AND signCount < :newSignCount")
    suspend fun updatePasskeySignCountMonotonic(
        credentialId: String,
        newSignCount: Long,
        usedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("DELETE FROM passkeys WHERE id = :id")
    suspend fun deletePasskeyById(id: Long)

    @Query("DELETE FROM passkeys WHERE profileId = :profileId")
    suspend fun deletePasskeysForProfile(profileId: String)

    @Transaction
    suspend fun deleteAllDataForProfile(profileId: String) {
        deleteBookmarksForProfile(profileId)
        clearAllHistory(profileId)
        deleteDownloadsForProfile(profileId)
        deleteShortcutsForProfile(profileId)
        clearSavedTabs(profileId)
        deleteAllCredentials(profileId)
        deleteReadingListForProfile(profileId)
        deletePasskeysForProfile(profileId)
    }
}
