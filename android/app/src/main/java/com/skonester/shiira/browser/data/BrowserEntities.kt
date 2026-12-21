package com.skonester.shiira.browser.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val folder: String = "Mobile bookmarks",
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val visitedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val url: String,
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val category: String = "Other", // Pages, Images, Documents, Other
    val status: String = "Completed", // Downloading, Completed, Failed
    val downloadedAt: Long = System.currentTimeMillis(),
    val localPath: String = "",
    /** DownloadManager id, so progress, cancel and retry can act on the real download. */
    val managerId: Long = -1L,
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)

@Entity(tableName = "shortcuts")
data class ShortcutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val accentColor: Long = 0xFF1A73E8,
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID,
    @ColumnInfo(defaultValue = "0")
    val updatedAt: Long = 0L
)

@Entity(tableName = "saved_tabs")
data class SavedTabEntity(
    @PrimaryKey val tabId: String,
    val url: String,
    val title: String,
    val isDesktopSite: Boolean = false,
    val lastAccessedAt: Long = System.currentTimeMillis(),
    val groupName: String? = null,
    val groupColor: Long? = null,
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID,
    val engineOverride: String? = null,
    val sessionStateJson: String? = null
)

@Entity(tableName = "credentials")
data class CredentialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val origin: String,
    val username: String,
    /** Base64-encoded AES-GCM ciphertext + authentication tag. Never stores plaintext. */
    val passwordCipher: String,
    /** Base64-encoded 12-byte GCM initialization vector. */
    val iv: String,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)

@Entity(tableName = "reading_list")
data class ReadingListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val url: String,
    val domain: String,
    /** Extracted offline article paragraphs separated by double newlines. */
    val articleText: String = "",
    /** Optional compact Base64 thumbnail captured when the page was added. */
    val thumbnailBase64: String = "",
    val isRead: Boolean = false,
    val savedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)

@Entity(tableName = "passkeys")
data class PasskeyEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val credentialId: String,
    val rpId: String,
    val rpName: String = "",
    val userId: String = "",
    val userName: String = "",
    val userDisplayName: String = "",
    val keystoreAlias: String,
    val publicKeyCoseB64: String,
    val signCount: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val lastUsedAt: Long = 0L,
    @ColumnInfo(defaultValue = "'profile_personal'")
    val profileId: String = BrowserProfileStore.DEFAULT_PROFILE_ID
)
