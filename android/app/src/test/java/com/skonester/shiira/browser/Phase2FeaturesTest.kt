package com.skonester.shiira.browser

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.WebManifestParser
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserPreferences
import com.skonester.shiira.browser.data.BrowserRepository
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.ReadingListEntity
import com.skonester.shiira.browser.data.SavedTabEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class Phase2FeaturesTest {

    @Test
    fun passwordCrypto_encryptAndDecryptRoundTrip_andNoPlaintextInCipher() {
        val secretPassword = "MyUltraSecretPassword!2026#Shiira"
        val (cipherBase64, ivBase64) = PasswordCrypto.encrypt(secretPassword)

        assertTrue(cipherBase64.isNotBlank())
        assertTrue(ivBase64.isNotBlank())
        assertFalse(cipherBase64.contains(secretPassword))
        assertFalse(cipherBase64.contains("UltraSecret", ignoreCase = true))

        val decrypted = PasswordCrypto.decrypt(cipherBase64, ivBase64)
        assertEquals(secretPassword, decrypted)
    }

    @Test
    fun passwordCrypto_usesDistinctIvForEachEncryption() {
        val plain = "SamePasswordAcrossTwoCalls"
        val (cipher1, iv1) = PasswordCrypto.encrypt(plain)
        val (cipher2, iv2) = PasswordCrypto.encrypt(plain)

        assertNotEquals(iv1, iv2)
        assertNotEquals(cipher1, cipher2)
        assertEquals(plain, PasswordCrypto.decrypt(cipher1, iv1))
        assertEquals(plain, PasswordCrypto.decrypt(cipher2, iv2))
    }

    @Test
    fun passwordCrypto_extractOriginAndBuildFillScript() {
        assertEquals(
            "https://accounts.example.com",
            PasswordCrypto.extractOrigin("https://accounts.example.com/login?next=/dashboard")
        )
        assertEquals(
            "http://localhost:8080",
            PasswordCrypto.extractOrigin("http://localhost:8080/auth")
        )

        // The payload is JSON-encoded, so a double quote becomes \" and a single quote is left
        // alone (it needs no escaping inside a double-quoted JS string).
        val script = PasswordCrypto.buildFillCredentialJs("alice@example.com", "p@ss\"word'123")
        assertTrue(script.contains("alice@example.com"))
        assertTrue(script.contains("p@ss\\\"word'123"))
    }

    @Test
    fun webManifestParser_parsesManifestJsonAndSelectsHighestResIcon() {
        // parseManifestJson takes the manifest document itself, resolved against the URL it
        // was served from.
        val manifestJson = """
            {
              "name": "Example Progressive App",
              "short_name": "ExApp",
              "start_url": "/launch?pwa=1",
              "theme_color": "#1A73E8",
              "icons": [
                { "src": "icons/icon-48.png", "sizes": "48x48" },
                { "src": "/icons/icon-512.png", "sizes": "512x512" },
                { "src": "icons/icon-192.png", "sizes": "192x192" }
              ]
            }
        """.trimIndent()

        val info = WebManifestParser.parseManifestJson(
            manifestJson = manifestJson,
            manifestBaseUrl = "https://app.example.com/manifest.webmanifest",
            fallbackTitle = "Fallback Title",
            fallbackUrl = "https://app.example.com/index.html"
        )

        assertTrue(info.hasManifest)
        assertEquals("Example Progressive App", info.name)
        assertEquals("ExApp", info.shortName)
        assertEquals("https://app.example.com/launch?pwa=1", info.startUrl)
        assertEquals("https://app.example.com/icons/icon-512.png", info.iconUrl)
        assertEquals("#1A73E8", info.themeColor)
    }

    @Test
    fun webManifestParser_fallsBackToPageTitleAndUrlWhenNoManifest() {
        val info = WebManifestParser.parseManifestJson(
            manifestJson = null,
            manifestBaseUrl = "https://news.example.org/",
            fallbackTitle = "Breaking News",
            fallbackUrl = "https://news.example.org/article"
        )

        assertFalse(info.hasManifest)
        assertEquals("Breaking News", info.name)
        assertEquals("https://news.example.org/article", info.startUrl)
        assertNull(info.iconUrl)
    }

    @Test
    fun roomDatabase_persistsTabGroups_readingList_andEncryptedCredentialsWithoutPlaintextOnDisk() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("test_phase2_shiira.db")
        dbFile.delete()

        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, dbFile.name)
            .addMigrations(
                BrowserDatabase.MIGRATION_1_2,
                BrowserDatabase.MIGRATION_2_3,
                BrowserDatabase.MIGRATION_3_4,
                BrowserDatabase.MIGRATION_4_3,
                BrowserDatabase.MIGRATION_4_5,
                BrowserDatabase.MIGRATION_5_6,
                BrowserDatabase.MIGRATION_6_7
            )
            .allowMainThreadQueries()
            .build()

        try {
            val dao = db.browserDao()

            // 1. Tab Groups persistence with sortOrder
            dao.replaceSavedTabs(
                listOf(
                    SavedTabEntity(
                        tabId = "tab-1",
                        title = "Kotlin Docs",
                        url = "https://kotlinlang.org",
                        groupName = "Dev",
                        groupColor = 0xFF1A73E8,
                        sortOrder = 0
                    ),
                    SavedTabEntity(
                        tabId = "tab-2",
                        title = "Android Developers",
                        url = "https://developer.android.com",
                        groupName = "Dev",
                        groupColor = 0xFF1A73E8,
                        sortOrder = 1
                    )
                )
            )
            val savedTabs = dao.getSavedTabsOnce()
            assertEquals(2, savedTabs.size)
            assertEquals("Dev", savedTabs[0].groupName)
            assertEquals(0xFF1A73E8L, savedTabs[0].groupColor)
            assertEquals(0, savedTabs[0].sortOrder)
            assertEquals(1, savedTabs[1].sortOrder)

            // 2. Reading List offline article persistence
            dao.insertReadingListItem(
                ReadingListEntity(
                    title = "Offline Architecture Guide",
                    url = "https://example.com/offline-guide",
                    domain = "example.com",
                    articleText = "Paragraph one.\n\nParagraph two.",
                    isRead = false
                )
            )
            val readingItem = dao.getReadingListByUrl("https://example.com/offline-guide")
            assertNotNull(readingItem)
            assertEquals("Offline Architecture Guide", readingItem?.title)
            assertTrue(readingItem!!.articleText.contains("Paragraph two."))

            // 3. Encrypted Credential persistence (verify no plaintext in DB file)
            val rawPlainPassword = "PlaintextCanaryPassword_998877!"
            val (cipher, iv) = PasswordCrypto.encrypt(rawPlainPassword)
            dao.insertCredential(
                CredentialEntity(
                    origin = "https://vault.example.com",
                    username = "security_tester",
                    passwordCipher = cipher,
                    iv = iv
                )
            )

            val savedCred = dao.getCredentialByOriginAndUsername(
                "https://vault.example.com",
                "security_tester"
            )
            assertNotNull(savedCred)
            assertEquals(rawPlainPassword, PasswordCrypto.decrypt(savedCred!!.passwordCipher, savedCred.iv))
        } finally {
            db.close()
        }

        // Inspect raw SQLite database file bytes on disk to guarantee plaintext password never touches disk
        if (dbFile.exists()) {
            val rawBytesString = dbFile.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(
                "SQLite file on disk must never contain plaintext password",
                rawBytesString.contains("PlaintextCanaryPassword_998877!")
            )
            dbFile.delete()
        }
    }

    @Test
    fun roomDatabase_migration6To7_preservesExistingTabs_andPersistsUnlimitedTabsWithBoundedSessionState() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbFile = context.getDatabasePath("m6to7.db") // short: Robolectric temp paths approach Windows MAX_PATH
        dbFile.parentFile?.mkdirs()
        dbFile.delete()

        val rawDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(dbFile, null)
        try {
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `bookmarks` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `folder` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `history` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `visitedAt` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `downloads` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `fileName` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `mimeType` TEXT NOT NULL,
                    `sizeBytes` INTEGER NOT NULL,
                    `category` TEXT NOT NULL,
                    `status` TEXT NOT NULL,
                    `downloadedAt` INTEGER NOT NULL,
                    `localPath` TEXT NOT NULL,
                    `managerId` INTEGER NOT NULL DEFAULT -1,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `shortcuts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `accentColor` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `saved_tabs` (
                    `tabId` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `isDesktopSite` INTEGER NOT NULL,
                    `lastAccessedAt` INTEGER NOT NULL,
                    `groupName` TEXT DEFAULT NULL,
                    `groupColor` INTEGER DEFAULT NULL,
                    `sortOrder` INTEGER NOT NULL DEFAULT 0,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal',
                    `engineOverride` TEXT DEFAULT NULL,
                    PRIMARY KEY(`tabId`)
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `credentials` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `origin` TEXT NOT NULL,
                    `username` TEXT NOT NULL,
                    `passwordCipher` TEXT NOT NULL,
                    `iv` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reading_list` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `domain` TEXT NOT NULL,
                    `articleText` TEXT NOT NULL,
                    `thumbnailBase64` TEXT NOT NULL,
                    `isRead` INTEGER NOT NULL DEFAULT 0,
                    `savedAt` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                """
                INSERT INTO `saved_tabs` (`tabId`, `url`, `title`, `isDesktopSite`, `lastAccessedAt`, `sortOrder`, `profileId`)
                VALUES ('legacy-tab-v6', 'https://bansify.com', 'Shiira Legacy', 0, 123456, 0, 'profile_personal')
                """.trimIndent()
            )
            rawDb.version = 6
        } finally {
            rawDb.close()
        }

        val db = Room.databaseBuilder(context, BrowserDatabase::class.java, dbFile.name)
            .addMigrations(
                BrowserDatabase.MIGRATION_1_2,
                BrowserDatabase.MIGRATION_2_3,
                BrowserDatabase.MIGRATION_3_4,
                BrowserDatabase.MIGRATION_4_3,
                BrowserDatabase.MIGRATION_4_5,
                BrowserDatabase.MIGRATION_5_6,
                BrowserDatabase.MIGRATION_6_7,
                BrowserDatabase.MIGRATION_7_8,
                BrowserDatabase.MIGRATION_8_9
            )
            .allowMainThreadQueries()
            .build()

        try {
            val repo = BrowserRepository(db.browserDao(), BrowserPreferences(context))
            val migrated = repo.loadSavedTabs("profile_personal")
            assertEquals(1, migrated.size)
            assertEquals("legacy-tab-v6", migrated.first().tabId)
            assertEquals("https://bansify.com", migrated.first().url)
            assertNull(migrated.first().sessionStateJson)

            // Persist 25 open tabs: ALL 25 tabs must persist (zero hard tab cap), while heavy
            // serialized session states stay bounded to top MAX_DISK_SESSION_STATE_TABS (20) MRU tabs.
            val manyTabs = (1..25).map { idx ->
                BrowserTab(
                    id = "tab-$idx",
                    url = "https://example.org/page/$idx",
                    title = "Page $idx",
                    lastAccessedAt = idx.toLong() * 1_000L
                )
            }
            val states = manyTabs.associate { it.id to "{\"history\":[{\"uri\":\"${it.url}\"}]}" }
            repo.persistOpenTabs(
                tabs = manyTabs,
                profileId = "profile_personal",
                serializedSessionStates = states
            )

            val savedAll = repo.loadSavedTabs("profile_personal")
            assertEquals(25, savedAll.size)
            val withState = savedAll.filter { !it.sessionStateJson.isNullOrBlank() }
            val withoutState = savedAll.filter { it.sessionStateJson.isNullOrBlank() }
            assertEquals(BrowserRepository.MAX_DISK_SESSION_STATE_TABS, withState.size)
            assertEquals(5, withoutState.size)
            assertTrue(withoutState.all { it.tabId in setOf("tab-1", "tab-2", "tab-3", "tab-4", "tab-5") })
        } finally {
            db.close()
            dbFile.delete()
        }
    }
}
