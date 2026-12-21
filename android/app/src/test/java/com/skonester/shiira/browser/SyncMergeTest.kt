package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.sync.SyncApi
import com.skonester.shiira.browser.sync.SyncEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure unit tests for two-way sync merge rules in [SyncEngine]:
 * pushing local state and then pulling back from the server must never duplicate existing
 * bookmarks/credentials and must never resurrect deleted bookmarks.
 */
class SyncMergeTest {

    @Test
    fun `push then pull does not duplicate bookmarks that already exist locally`() {
        val local = listOf(
            BookmarkEntity(id = 1L, title = "Shiira", url = "https://bansify.com", folder = "Mobile bookmarks"),
            BookmarkEntity(id = 2L, title = "Kotlin", url = "https://kotlinlang.org", folder = "Dev")
        )
        val pulled = listOf(
            SyncApi.RemoteBookmark(
                id = "bm_1",
                url = "https://bansify.com",
                title = "Shiira",
                folder = "Mobile bookmarks",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_2",
                url = "https://kotlinlang.org",
                title = "Kotlin",
                folder = "Dev",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_3",
                url = "https://android.com",
                title = "Android",
                folder = "Mobile bookmarks",
                deleted = false
            )
        )

        val plan = SyncEngine.planBookmarkMerge(localBookmarks = local, pulledBookmarks = pulled)
        assertEquals(1, plan.toInsert.size)
        assertEquals("https://android.com", plan.toInsert.single().url)
        assertTrue(plan.idsToDeleteLocally.isEmpty())
    }

    @Test
    fun `deleted bookmark is never resurrected on pull and removes local copy when tombstoned`() {
        val local = listOf(
            BookmarkEntity(id = 10L, title = "Old Site", url = "https://old.example.com", folder = "Mobile bookmarks")
        )
        val pulled = listOf(
            SyncApi.RemoteBookmark(
                id = "bm_10_create",
                url = "https://old.example.com",
                title = "Old Site",
                folder = "Mobile bookmarks",
                deleted = false
            ),
            SyncApi.RemoteBookmark(
                id = "bm_10_delete",
                url = "https://old.example.com",
                title = "Old Site",
                folder = "Mobile bookmarks",
                deleted = true
            ),
            SyncApi.RemoteBookmark(
                id = "bm_11_deleted_locally",
                url = "https://deleted-locally.example.com",
                title = "Deleted Locally",
                folder = "Mobile bookmarks",
                deleted = false
            )
        )

        val plan = SyncEngine.planBookmarkMerge(
            localBookmarks = local,
            pulledBookmarks = pulled,
            locallyDeletedUrls = setOf("https://deleted-locally.example.com")
        )

        assertTrue(plan.toInsert.isEmpty())
        assertEquals(listOf(10L), plan.idsToDeleteLocally)
    }

    @Test
    fun `credential merge deduplicates by origin and username and ignores tombstones`() {
        val local = listOf(
            CredentialEntity(
                id = 1L,
                origin = "https://accounts.bansify.com",
                username = "alice@bansify.com",
                passwordCipher = "cipher1",
                iv = "iv1"
            )
        )
        val pulled = listOf(
            SyncApi.RemoteCredential(
                id = "cr_1",
                origin = "https://accounts.bansify.com",
                username = "alice@bansify.com",
                passwordCipher = "cipher1",
                iv = "iv1",
                deleted = false
            ),
            SyncApi.RemoteCredential(
                id = "cr_2",
                origin = "https://removed.example.com",
                username = "bob",
                passwordCipher = "cipher2",
                iv = "iv2",
                deleted = true
            ),
            SyncApi.RemoteCredential(
                id = "cr_3",
                origin = "https://github.com",
                username = "alice",
                passwordCipher = "cipher3",
                iv = "iv3",
                deleted = false
            )
        )

        val merged = SyncEngine.planCredentialMerge(local, pulled)
        assertEquals(1, merged.toInsert.size)
        assertEquals("https://github.com", merged.toInsert.single().origin)
        assertEquals("alice", merged.toInsert.single().username)
        // Remote tombstone for a credential that exists locally deletes the local row.
        val localWithRemoved = local + CredentialEntity(
            id = 9L,
            origin = "https://removed.example.com",
            username = "bob",
            passwordCipher = "cipher2",
            iv = "iv2"
        )
        val plan2 = SyncEngine.planCredentialMerge(localWithRemoved, pulled)
        assertTrue(plan2.idsToDeleteLocally.contains(9L))
        assertEquals(1, plan2.toInsert.size)
    }

    @Test
    fun `credential merge never resurrects locally deleted keys`() {
        val local = emptyList<CredentialEntity>()
        val pulled = listOf(
            SyncApi.RemoteCredential(
                id = "cr_1",
                origin = "https://example.com",
                username = "alice",
                passwordCipher = "cipher1",
                iv = "iv1",
                deleted = false
            )
        )
        val plan = SyncEngine.planCredentialMerge(
            localCredentials = local,
            pulledCredentials = pulled,
            locallyDeletedKeys = setOf("https://example.com" to "alice")
        )
        assertTrue(plan.toInsert.isEmpty())
        assertTrue(plan.idsToDeleteLocally.isEmpty())
    }

    @Test
    fun `secondary profiles isolate bookmark, credential, and backup identifiers from personal profile`() {
        val workBmId = SyncApi.bookmarkSyncId("https://example.com", profileId = "profile_work")
        val personalBmId = SyncApi.bookmarkSyncId("https://example.com", profileId = "profile_personal")

        org.junit.Assert.assertNotEquals(personalBmId, workBmId)
        assertTrue(SyncApi.belongsToProfile("user123:$workBmId", "profile_work"))
        org.junit.Assert.assertFalse(SyncApi.belongsToProfile("user123:$workBmId", "profile_personal"))
        assertTrue(SyncApi.belongsToProfile("user123:$personalBmId", "profile_personal"))
        org.junit.Assert.assertFalse(SyncApi.belongsToProfile("user123:$personalBmId", "profile_work"))

        assertEquals("settings", SyncApi.backupKindForProfile("settings", "profile_personal"))
        assertEquals("settings__profile_work", SyncApi.backupKindForProfile("settings", "profile_work"))
        assertEquals("shortcuts__profile_work", SyncApi.backupKindForProfile("shortcuts", "profile_work"))
    }

    @Test
    fun `shortcut merge propagates deletions via tombstones without zombie resurrection`() {
        val now = 1_700_000_000_000L
        val local = listOf(
            ShortcutEntity(id = 1L, title = "Shiira", url = "https://bansify.com"),
            ShortcutEntity(id = 2L, title = "Old Site", url = "https://old.example.com")
        )
        val remoteBackup = SyncEngine.DecodedShortcutBackup(
            items = listOf(
                SyncEngine.ShortcutPayloadItem("Shiira", "https://bansify.com", 0xFF4285F4L),
                SyncEngine.ShortcutPayloadItem("Stale Deleted", "https://deleted-here.example.com", 0xFF4285F4L),
                SyncEngine.ShortcutPayloadItem("Remote New", "https://new.example.com", 0xFF00AAFFL)
            ),
            tombstones = mapOf("https://old.example.com" to now - 5_000L),
            isLegacyFormat = false
        )

        val plan = SyncEngine.planShortcutMerge(
            localShortcuts = local,
            remoteBackup = remoteBackup,
            prevSyncedUrls = setOf("https://bansify.com", "https://old.example.com"),
            locallyDeletedUrls = setOf("https://deleted-here.example.com"),
            nowMs = now
        )

        assertEquals(listOf(2L), plan.idsToDeleteLocally)
        assertEquals(listOf("https://new.example.com"), plan.toInsert.map { it.url })
        assertTrue(plan.nextRemoteItems.any { it.url == "https://bansify.com" })
        assertTrue(plan.nextRemoteItems.any { it.url == "https://new.example.com" })
        assertFalse(plan.nextRemoteItems.any { it.url == "https://old.example.com" })
        assertFalse(plan.nextRemoteItems.any { it.url == "https://deleted-here.example.com" })
        assertTrue("https://deleted-here.example.com" in plan.nextTombstones)
        assertTrue(plan.shouldPush)
    }

    @Test
    fun `shortcut merge allows explicit local re-creation to override older remote tombstone`() {
        val now = 1_700_000_000_000L
        val local = listOf(
            ShortcutEntity(id = 5L, title = "Readded", url = "https://readded.example.com")
        )
        val remoteBackup = SyncEngine.DecodedShortcutBackup(
            items = emptyList(),
            tombstones = mapOf("https://readded.example.com" to now - 60_000L),
            isLegacyFormat = false
        )

        val plan = SyncEngine.planShortcutMerge(
            localShortcuts = local,
            remoteBackup = remoteBackup,
            prevSyncedUrls = setOf("https://bansify.com"),
            locallyDeletedUrls = emptySet(),
            nowMs = now
        )

        assertTrue(plan.idsToDeleteLocally.isEmpty())
        assertTrue(plan.nextRemoteItems.any { it.url == "https://readded.example.com" })
        assertFalse("https://readded.example.com" in plan.nextTombstones)
        assertTrue(plan.shouldPush)
    }

    @Test
    fun `master switch is ON only when all five categories are ON and autofill defaults OFF`() {
        val initial = com.skonester.shiira.browser.data.ShiiraAccountState(isSignedIn = true)
        assertFalse(initial.syncAutofill)
        assertFalse(initial.effectiveSyncEverything)
        assertEquals(4, initial.activeSyncCategoriesCount)

        val allOn = initial.withMasterSync(true)
        assertTrue(allOn.syncShortcuts)
        assertTrue(allOn.syncBookmarks)
        assertTrue(allOn.syncSettings)
        assertTrue(allOn.syncAutofill)
        assertTrue(allOn.syncPasswords)
        assertTrue(allOn.effectiveSyncEverything)
        assertEquals(5, allOn.activeSyncCategoriesCount)

        val oneOff = allOn.withCategorySync(autofill = false)
        assertFalse(oneOff.syncAutofill)
        assertFalse(oneOff.syncEverything)
        assertFalse(oneOff.effectiveSyncEverything)
        assertEquals(4, oneOff.activeSyncCategoriesCount)

        val turnedBackOn = oneOff.withCategorySync(autofill = true)
        assertTrue(turnedBackOn.syncEverything)
        assertTrue(turnedBackOn.effectiveSyncEverything)
        assertEquals(5, turnedBackOn.activeSyncCategoriesCount)

        val allOff = allOn.withMasterSync(false)
        assertFalse(allOff.effectiveSyncEverything)
        assertEquals(0, allOff.activeSyncCategoriesCount)
    }

    @Test
    fun `shortcut entry merge resolves conflicts by updated_at and respects tombstones`() {
        val local = listOf(
            ShortcutEntity(id = 1L, title = "Old Title", url = "https://keep.example.com", sortOrder = 0, updatedAt = 100L),
            ShortcutEntity(id = 2L, title = "Delete Me", url = "https://gone.example.com", sortOrder = 1, updatedAt = 100L),
            ShortcutEntity(id = 3L, title = "Readded", url = "https://readded.example.com", sortOrder = 2, updatedAt = 500L)
        )
        val pulled = listOf(
            SyncApi.RemoteShortcut(
                id = "sc_1",
                url = "https://keep.example.com",
                title = "New Title",
                accentColor = 0xFF112233L,
                position = 0,
                updatedAt = 300L,
                deleted = false
            ),
            SyncApi.RemoteShortcut(
                id = "sc_2",
                url = "https://gone.example.com",
                title = "Delete Me",
                accentColor = 0L,
                position = 1,
                updatedAt = 250L,
                deleted = true
            ),
            SyncApi.RemoteShortcut(
                id = "sc_3",
                url = "https://readded.example.com",
                title = "Readded",
                accentColor = 0L,
                position = 2,
                updatedAt = 200L,
                deleted = true
            ),
            SyncApi.RemoteShortcut(
                id = "sc_4",
                url = "https://brandnew.example.com",
                title = "Brand New",
                accentColor = 0xFF445566L,
                position = 3,
                updatedAt = 350L,
                deleted = false
            )
        )

        val plan = SyncEngine.planShortcutEntryMerge(local, pulled)
        assertEquals(listOf("https://brandnew.example.com"), plan.toInsert.map { it.url })
        assertEquals(listOf(2L), plan.idsToDeleteLocally)
        assertEquals(1, plan.toUpdate.size)
        assertEquals("New Title", plan.toUpdate.single().second.title)
    }

    @Test
    fun `autofill entry merge uses updated_at, tombstones, and skips blank ciphertext`() {
        val local = listOf(
            com.skonester.shiira.browser.data.SavedAddress(
                id = "addr_1",
                fullName = "Alice Old",
                street = "1 Main St",
                city = "City",
                updatedAt = 100L
            ),
            com.skonester.shiira.browser.data.SavedAddress(
                id = "addr_2",
                fullName = "Bob Gone",
                street = "2 Main St",
                city = "City",
                updatedAt = 100L
            ),
            com.skonester.shiira.browser.data.SavedAddress(
                id = "addr_3",
                fullName = "Carol Reedit",
                street = "3 Main St",
                city = "City",
                updatedAt = 500L
            )
        )
        val pulled = listOf(
            SyncApi.RemoteAutofill(
                id = SyncApi.autofillSyncId("addr_1"),
                label = "Address",
                valueCipher = "e2e2:new",
                iv = "iv1",
                kind = "address",
                updatedAt = 300L,
                deleted = false
            ),
            SyncApi.RemoteAutofill(
                id = SyncApi.autofillSyncId("addr_2"),
                label = "Address",
                valueCipher = "",
                iv = "",
                kind = "address",
                updatedAt = 250L,
                deleted = true
            ),
            SyncApi.RemoteAutofill(
                id = SyncApi.autofillSyncId("addr_3"),
                label = "Address",
                valueCipher = "",
                iv = "",
                kind = "address",
                updatedAt = 200L,
                deleted = true
            ),
            SyncApi.RemoteAutofill(
                id = SyncApi.autofillSyncId("addr_4"),
                label = "Address",
                valueCipher = "e2e2:remote",
                iv = "iv4",
                kind = "address",
                updatedAt = 400L,
                deleted = false
            ),
            SyncApi.RemoteAutofill(
                id = SyncApi.autofillSyncId("addr_bad"),
                label = "Address",
                valueCipher = "",
                iv = "",
                kind = "address",
                updatedAt = 400L,
                deleted = false
            )
        )

        val plan = SyncEngine.planAutofillMerge(local, pulled)
        assertEquals(listOf(SyncApi.autofillSyncId("addr_4")), plan.toInsert.map { it.id })
        assertEquals(listOf("addr_2"), plan.idsToDeleteLocally)
        assertEquals(1, plan.toUpdate.size)
        assertEquals("addr_1", plan.toUpdate.single().first.id)
    }

    @Test
    fun `delta push filters send all rows on initial push and only newer rows afterward`() {
        val bms = listOf(
            BookmarkEntity(id = 1L, title = "Old", url = "https://old.example", createdAt = 100L),
            BookmarkEntity(id = 2L, title = "New", url = "https://new.example", createdAt = 300L)
        )
        assertEquals(2, SyncEngine.filterDeltaBookmarks(bms, lastPushAt = 0L).size)
        assertEquals(listOf(2L), SyncEngine.filterDeltaBookmarks(bms, lastPushAt = 200L).map { it.id })

        val scs = listOf(
            ShortcutEntity(id = 1L, title = "Old", url = "https://old.example", updatedAt = 100L),
            ShortcutEntity(id = 2L, title = "New", url = "https://new.example", updatedAt = 250L)
        )
        assertEquals(2, SyncEngine.filterDeltaShortcuts(scs, lastPushAt = 0L).size)
        assertEquals(listOf(2L), SyncEngine.filterDeltaShortcuts(scs, lastPushAt = 200L).map { it.id })

        val creds = listOf(
            CredentialEntity(id = 1L, origin = "https://a.example", username = "a", passwordCipher = "c", iv = "i", createdAt = 100L),
            CredentialEntity(id = 2L, origin = "https://b.example", username = "b", passwordCipher = "c", iv = "i", createdAt = 400L)
        )
        assertEquals(2, SyncEngine.filterDeltaCredentials(creds, lastPushAt = 0L).size)
        assertEquals(listOf(2L), SyncEngine.filterDeltaCredentials(creds, lastPushAt = 200L).map { it.id })

        val addrs = listOf(
            com.skonester.shiira.browser.data.SavedAddress(id = "a1", fullName = "A", street = "1", city = "C", updatedAt = 100L),
            com.skonester.shiira.browser.data.SavedAddress(id = "a2", fullName = "B", street = "2", city = "C", updatedAt = 500L)
        )
        assertEquals(2, SyncEngine.filterDeltaAutofill(addrs, lastPushAt = 0L).size)
        assertEquals(listOf("a2"), SyncEngine.filterDeltaAutofill(addrs, lastPushAt = 200L).map { it.id })
    }
}
