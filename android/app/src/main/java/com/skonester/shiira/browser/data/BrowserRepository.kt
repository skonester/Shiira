package com.skonester.shiira.browser.data

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserRepository(
    private val dao: BrowserDao,
    private val preferences: BrowserPreferences
) {
    private val _activeProfileId = MutableStateFlow(BrowserProfileStore.DEFAULT_PROFILE_ID)
    val activeProfileIdFlow: StateFlow<String> = _activeProfileId.asStateFlow()

    fun activeProfileId(): String = _activeProfileId.value

    fun setActiveProfile(profileId: String) {
        val clean = profileId.trim().ifBlank { BrowserProfileStore.DEFAULT_PROFILE_ID }
        if (_activeProfileId.value != clean) {
            _activeProfileId.value = clean
        }
    }

    val settings: Flow<BrowserSettings> = preferences.settingsFlow
    val bookmarks: Flow<List<BookmarkEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllBookmarks(pid)
    }
    val history: Flow<List<HistoryEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllHistory(pid)
    }
    val downloads: Flow<List<DownloadEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllDownloads(pid)
    }
    val activeDownloadsFlow: Flow<List<DownloadEntity>> = dao.getActiveDownloadsFlow()
    val shortcuts: Flow<List<ShortcutEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllShortcuts(pid)
    }
    val credentials: Flow<List<CredentialEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllCredentials(pid)
    }
    val passkeyStore: RoomPasskeyStore = RoomPasskeyStore(dao)
    val passkeys: Flow<List<PasskeyEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllPasskeys(pid)
    }
    val readingList: Flow<List<ReadingListEntity>> = _activeProfileId.flatMapLatest { pid ->
        dao.getAllReadingList(pid)
    }

    suspend fun ensureDefaultShortcuts(profileId: String = activeProfileId()) {
        preferences.ensureHomeDefaultsMigrated()
        val isDefaultProfile = profileId == BrowserProfileStore.DEFAULT_PROFILE_ID
        val alreadySeeded = if (isDefaultProfile) preferences.shortcutsSeededFlow.first() else false
        val current = dao.getAllShortcuts(profileId).first()
        val defaultShortcuts = listOf(
            ShortcutEntity(title = "Google", url = "https://www.google.com", accentColor = 0xFF4285F4, sortOrder = 0, profileId = profileId),
            ShortcutEntity(title = "GitHub", url = "https://github.com", accentColor = 0xFF24292F, sortOrder = 1, profileId = profileId),
            ShortcutEntity(title = "YouTube", url = "https://m.youtube.com", accentColor = 0xFFEA4335, sortOrder = 2, profileId = profileId),
            ShortcutEntity(title = "Shiira", url = SHIIRA_HOME_URL, accentColor = 0xFF6750A4, sortOrder = 3, profileId = profileId),
            ShortcutEntity(title = "ChatGPT", url = "https://chatgpt.com", accentColor = 0xFF10A37F, sortOrder = 4, profileId = profileId),
            ShortcutEntity(title = "Wikipedia", url = "https://www.wikipedia.org", accentColor = 0xFF3366CC, sortOrder = 5, profileId = profileId),
            ShortcutEntity(title = "Instagram", url = "https://www.instagram.com", accentColor = 0xFFE1306C, sortOrder = 6, profileId = profileId),
            ShortcutEntity(title = "WhatsApp", url = "https://web.whatsapp.com", accentColor = 0xFF25D366, sortOrder = 7, profileId = profileId),
            ShortcutEntity(title = "X", url = "https://x.com", accentColor = 0xFF1D9BF0, sortOrder = 8, profileId = profileId),
            ShortcutEntity(title = "Amazon", url = "https://www.amazon.in", accentColor = 0xFFFF9900, sortOrder = 9, profileId = profileId),
            ShortcutEntity(title = "Flipkart", url = "https://www.flipkart.com", accentColor = 0xFF2874F0, sortOrder = 10, profileId = profileId),
            ShortcutEntity(title = "Reddit", url = "https://www.reddit.com", accentColor = 0xFFFF4500, sortOrder = 11, profileId = profileId),
            ShortcutEntity(title = "LinkedIn", url = "https://www.linkedin.com", accentColor = 0xFF0A66C2, sortOrder = 12, profileId = profileId),
            ShortcutEntity(title = "Spotify", url = "https://open.spotify.com", accentColor = 0xFF1DB954, sortOrder = 13, profileId = profileId)
        )
        // Shiira: installs seeded before the rebrand had the Shiira tile pointing at bansify.com.
        current.filter { UpstreamServices.isBansifyHost(it.url) && it.title == "Shiira" }
            .forEach { dao.updateShortcut(it.copy(url = SHIIRA_HOME_URL)) }
        if (!alreadySeeded && current.isEmpty()) {
            dao.insertShortcuts(defaultShortcuts)
            if (isDefaultProfile) preferences.markShortcutsSeeded()
        } else if (isDefaultProfile && !alreadySeeded) {
            preferences.markShortcutsSeeded()
        }
    }

    suspend fun clearProfileData(profileId: String) {
        dao.deleteAllDataForProfile(profileId)
    }

    suspend fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        preferences.updateSettings(transform)
    }

    // Bookmarks
    suspend fun getBookmarkByUrl(url: String): BookmarkEntity? {
        val pid = activeProfileId()
        val normalized = com.skonester.shiira.browser.browser.UrlUtils.normalizeBookmarkUrl(url)
        dao.getBookmarkByUrl(normalized, pid)?.let { return it }
        dao.getBookmarkByUrl(url, pid)?.let { return it }
        return bookmarks.first().firstOrNull {
            com.skonester.shiira.browser.browser.UrlUtils.normalizeBookmarkUrl(it.url) == normalized
        }
    }

    suspend fun getBookmarksForProfile(profileId: String = activeProfileId()): List<BookmarkEntity> =
        dao.getAllBookmarks(profileId).first()

    suspend fun addBookmark(
        title: String,
        url: String,
        folder: String = "Mobile bookmarks",
        profileId: String = activeProfileId(),
        createdAt: Long = System.currentTimeMillis()
    ): Long {
        val pid = profileId.trim().ifBlank { activeProfileId() }
        val normalized = com.skonester.shiira.browser.browser.UrlUtils.normalizeBookmarkUrl(url).ifBlank { url.trim() }
        return dao.insertBookmark(
            BookmarkEntity(
                title = title.ifBlank { normalized },
                url = normalized,
                folder = folder,
                createdAt = createdAt,
                profileId = pid
            )
        )
    }

    suspend fun updateBookmark(bookmark: BookmarkEntity) = dao.updateBookmark(
        bookmark.copy(
            url = com.skonester.shiira.browser.browser.UrlUtils.normalizeBookmarkUrl(bookmark.url).ifBlank { bookmark.url.trim() },
            profileId = bookmark.profileId.ifBlank { activeProfileId() }
        )
    )

    suspend fun deleteBookmark(id: Long) = dao.deleteBookmarkById(id)

    suspend fun deleteBookmarkByUrl(url: String) {
        val pid = activeProfileId()
        val normalized = com.skonester.shiira.browser.browser.UrlUtils.normalizeBookmarkUrl(url)
        dao.deleteBookmarkByUrl(url, pid)
        if (normalized != url) {
            dao.deleteBookmarkByUrl(normalized, pid)
        }
    }

    suspend fun moveBookmarkToFolder(bookmarkId: Long, targetFolder: String) {
        val cleanFolder = targetFolder.trim().ifBlank { "Mobile bookmarks" }
        val target = bookmarks.first().firstOrNull { it.id == bookmarkId } ?: return
        if (target.folder == cleanFolder) return
        updateBookmark(target.copy(folder = cleanFolder))
    }

    suspend fun createFolderFromBookmarks(
        firstBookmarkId: Long,
        secondBookmarkId: Long,
        folderName: String
    ) {
        val cleanFolder = folderName.trim().ifBlank { "New folder" }
        val all = bookmarks.first()
        val first = all.firstOrNull { it.id == firstBookmarkId }
        val second = all.firstOrNull { it.id == secondBookmarkId }
        if (first != null) {
            updateBookmark(first.copy(folder = cleanFolder))
        }
        if (second != null && second.id != first?.id) {
            updateBookmark(second.copy(folder = cleanFolder))
        }
    }

    suspend fun renameBookmarkFolder(oldFolder: String, newFolder: String) {
        val cleanOld = oldFolder.trim().ifBlank { "Mobile bookmarks" }
        val cleanNew = newFolder.trim().ifBlank { "Mobile bookmarks" }
        if (cleanOld == cleanNew) return
        val matching = bookmarks.first().filter {
            it.folder.ifBlank { "Mobile bookmarks" } == cleanOld
        }
        matching.forEach { bm ->
            updateBookmark(bm.copy(folder = cleanNew))
        }
    }

    // History — one row per URL per profile (latest visit wins) and a hard cap.
    suspend fun recordHistory(title: String, url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank() ||
            trimmed == BrowserTab.NEW_TAB_URL ||
            trimmed.startsWith("about:", ignoreCase = true) ||
            trimmed.startsWith("shiira://", ignoreCase = true) ||
            trimmed.startsWith("data:", ignoreCase = true) ||
            trimmed.startsWith("blob:", ignoreCase = true) ||
            trimmed.startsWith("javascript:", ignoreCase = true)
        ) {
            return
        }
        val pid = activeProfileId()
        dao.deleteHistoryByUrl(trimmed, pid)
        dao.insertHistory(
            HistoryEntity(
                title = title.ifBlank { trimmed },
                url = trimmed,
                visitedAt = System.currentTimeMillis(),
                profileId = pid
            )
        )
    }

    suspend fun deleteHistoryItem(id: Long) = dao.deleteHistoryById(id)

    suspend fun getHistoryUrlsSince(sinceTimestamp: Long): List<String> =
        dao.getHistoryUrlsSince(sinceTimestamp, activeProfileId())

    suspend fun clearHistory(timeRange: TimeRange) {
        val pid = activeProfileId()
        if (timeRange == TimeRange.ALL_TIME) {
            dao.clearAllHistory(pid)
        } else {
            val cutoff = System.currentTimeMillis() - timeRange.durationMillis
            dao.deleteHistorySince(cutoff, pid)
        }
    }

    // Downloads (profile-scoped)
    suspend fun insertDownload(download: DownloadEntity): Long =
        dao.insertDownload(download.copy(profileId = download.profileId.ifBlank { activeProfileId() }))

    suspend fun updateDownloadStatus(id: Long, status: String, sizeBytes: Long, localPath: String) {
        dao.updateDownloadStatus(id, status, sizeBytes, localPath)
    }

    suspend fun updateDownloadCompleted(id: Long, fileName: String, status: String, sizeBytes: Long, localPath: String) {
        dao.updateDownloadCompleted(id, fileName, status, sizeBytes, localPath)
    }

    suspend fun getDownloadById(id: Long): DownloadEntity? = dao.getDownloadById(id)

    suspend fun getActiveDownloads(): List<DownloadEntity> = dao.getActiveDownloads()

    suspend fun updateDownloadManagerId(id: Long, managerId: Long, status: String) {
        dao.updateDownloadManagerId(id, managerId, status)
    }

    suspend fun deleteDownload(id: Long) = dao.deleteDownloadById(id)

    suspend fun clearAllDownloads() = dao.deleteDownloadsForProfile(activeProfileId())

    // Shortcuts
    suspend fun getShortcutsForProfile(profileId: String = activeProfileId()): List<ShortcutEntity> =
        dao.getAllShortcuts(profileId).first()

    suspend fun addShortcut(
        title: String,
        url: String,
        accentColor: Long,
        profileId: String = activeProfileId(),
        sortOrder: Int? = null,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val pid = profileId.trim().ifBlank { activeProfileId() }
        val nextOrder = sortOrder ?: dao.getShortcutCount(pid)
        dao.insertShortcut(
            ShortcutEntity(
                title = title,
                url = url,
                accentColor = accentColor,
                sortOrder = nextOrder,
                profileId = pid,
                updatedAt = updatedAt
            )
        )
    }

    suspend fun updateShortcut(
        shortcut: ShortcutEntity,
        preserveUpdatedAt: Boolean = false
    ) = dao.updateShortcut(
        shortcut.copy(
            profileId = shortcut.profileId.ifBlank { activeProfileId() },
            updatedAt = if (preserveUpdatedAt && shortcut.updatedAt > 0L) shortcut.updatedAt else System.currentTimeMillis()
        )
    )

    suspend fun deleteShortcut(id: Long) = dao.deleteShortcutById(id)

    suspend fun reorderShortcuts(ordered: List<ShortcutEntity>) {
        val now = System.currentTimeMillis()
        dao.reorderShortcuts(
            ordered.map {
                it.copy(
                    profileId = it.profileId.ifBlank { activeProfileId() },
                    updatedAt = now
                )
            }
        )
    }

    // Saved Tabs (including Tab Groups, sortOrder, profileId, and bounded SessionState snapshots)
    suspend fun loadSavedTabs(profileId: String = activeProfileId()): List<SavedTabEntity> =
        dao.getSavedTabsOnce(profileId)

    suspend fun persistOpenTabs(
        tabs: List<BrowserTab>,
        profileId: String = activeProfileId(),
        serializedSessionStates: Map<String, String> = emptyMap()
    ) {
        val eligibleNormalTabs = tabs.filter { !it.isIncognito }
        val stateKeepIds = eligibleNormalTabs
            .asSequence()
            .filter { !it.isNewTab && !serializedSessionStates[it.id].isNullOrBlank() }
            .sortedByDescending { it.lastAccessedAt }
            .take(MAX_DISK_SESSION_STATE_TABS)
            .map { it.id }
            .toSet()

        val normalTabs = eligibleNormalTabs.mapIndexed { index, it ->
            val rawState = if (it.id in stateKeepIds) serializedSessionStates[it.id] else null
            val boundedState = rawState?.takeIf { state ->
                state.isNotBlank() && state.length <= MAX_SERIALIZED_STATE_CHARS_PER_TAB
            }
            SavedTabEntity(
                tabId = it.id,
                url = it.url,
                title = it.title,
                isDesktopSite = it.isDesktopSite,
                lastAccessedAt = it.lastAccessedAt,
                groupName = it.groupName,
                groupColor = it.groupColor,
                sortOrder = index,
                profileId = profileId,
                engineOverride = null,
                sessionStateJson = boundedState
            )
        }
        dao.replaceSavedTabs(normalTabs, profileId)
    }

    companion object {
        const val MAX_DISK_SESSION_STATE_TABS = 20
        const val MAX_SERIALIZED_STATE_CHARS_PER_TAB = 180_000
        /** Where the "Shiira" home shortcut points. */
        const val SHIIRA_HOME_URL = "https://github.com/skonester/Shiira"
    }

    // Credentials (profile-scoped)
    suspend fun getCredentialsForProfile(profileId: String = activeProfileId()): List<CredentialEntity> =
        dao.getAllCredentials(profileId).first()

    suspend fun getCredentialsForOrigin(origin: String): List<CredentialEntity> =
        dao.getCredentialsForOrigin(origin, activeProfileId())

    suspend fun getCredentialByOriginAndUsername(origin: String, username: String): CredentialEntity? =
        dao.getCredentialByOriginAndUsername(origin, username, activeProfileId())

    suspend fun insertCredential(
        credential: CredentialEntity,
        profileId: String = activeProfileId()
    ): Long {
        val pid = profileId.trim().ifBlank { activeProfileId() }
        return dao.insertCredential(credential.copy(profileId = pid))
    }

    suspend fun updateCredential(credential: CredentialEntity) =
        dao.updateCredential(credential.copy(profileId = credential.profileId.ifBlank { activeProfileId() }))

    suspend fun deleteCredential(id: Long) =
        dao.deleteCredentialById(id)

    suspend fun deleteAllCredentials() =
        dao.deleteAllCredentials(activeProfileId())

    // Reading List (profile-scoped)
    suspend fun getReadingListByUrl(url: String): ReadingListEntity? =
        dao.getReadingListByUrl(url, activeProfileId())

    suspend fun getReadingListById(id: Long): ReadingListEntity? =
        dao.getReadingListById(id)

    suspend fun insertReadingListItem(item: ReadingListEntity): Long =
        dao.insertReadingListItem(item.copy(profileId = activeProfileId()))

    suspend fun updateReadingListItem(item: ReadingListEntity) =
        dao.updateReadingListItem(item.copy(profileId = item.profileId.ifBlank { activeProfileId() }))

    suspend fun setReadingListItemRead(id: Long, isRead: Boolean) =
        dao.setReadingListItemRead(id, isRead)

    suspend fun deleteReadingListItem(id: Long) =
        dao.deleteReadingListById(id)
}
