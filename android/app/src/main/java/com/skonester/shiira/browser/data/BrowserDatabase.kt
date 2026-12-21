package com.skonester.shiira.browser.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        BookmarkEntity::class,
        HistoryEntity::class,
        DownloadEntity::class,
        ShortcutEntity::class,
        SavedTabEntity::class,
        CredentialEntity::class,
        ReadingListEntity::class,
        PasskeyEntity::class
    ],
    version = 9,
    // Schema export needs a dedicated KSP/Room schemaLocation setup that currently
    // crashes this project's KSP runtime (ApplicationManager null). Keep false until
    // the toolchain is upgraded; migrations remain explicit in code (AGENTS.md rule 5).
    exportSchema = false
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun browserDao(): BrowserDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        internal fun hasColumn(db: SupportSQLiteDatabase, table: String, column: String): Boolean {
            return runCatching {
                db.query("PRAGMA table_info(`$table`)").use { cursor ->
                    val nameIdx = cursor.getColumnIndex("name")
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0 && cursor.getString(nameIdx).equals(column, ignoreCase = true)) {
                            return@use true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
        }

        internal fun ensureAllTablesAndColumns(db: SupportSQLiteDatabase) {
            db.execSQL(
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
            if (!hasColumn(db, "bookmarks", "profileId")) {
                db.execSQL("ALTER TABLE bookmarks ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }

            db.execSQL(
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
            if (!hasColumn(db, "history", "profileId")) {
                db.execSQL("ALTER TABLE history ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }

            db.execSQL(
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
            if (!hasColumn(db, "downloads", "managerId")) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN managerId INTEGER NOT NULL DEFAULT -1")
            }
            if (!hasColumn(db, "downloads", "profileId")) {
                db.execSQL("ALTER TABLE downloads ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `shortcuts` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `title` TEXT NOT NULL,
                    `url` TEXT NOT NULL,
                    `accentColor` INTEGER NOT NULL,
                    `sortOrder` INTEGER NOT NULL,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal',
                    `updatedAt` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
            )
            if (!hasColumn(db, "shortcuts", "profileId")) {
                db.execSQL("ALTER TABLE shortcuts ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }
            if (!hasColumn(db, "shortcuts", "updatedAt")) {
                db.execSQL("ALTER TABLE shortcuts ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
            }

            db.execSQL(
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
                    `sessionStateJson` TEXT DEFAULT NULL,
                    PRIMARY KEY(`tabId`)
                )
                """.trimIndent()
            )
            if (!hasColumn(db, "saved_tabs", "groupName")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupName TEXT DEFAULT NULL")
            }
            if (!hasColumn(db, "saved_tabs", "groupColor")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN groupColor INTEGER DEFAULT NULL")
            }
            if (!hasColumn(db, "saved_tabs", "sortOrder")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN sortOrder INTEGER NOT NULL DEFAULT 0")
            }
            if (!hasColumn(db, "saved_tabs", "profileId")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }
            if (!hasColumn(db, "saved_tabs", "engineOverride")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN engineOverride TEXT DEFAULT NULL")
            }
            if (!hasColumn(db, "saved_tabs", "sessionStateJson")) {
                db.execSQL("ALTER TABLE saved_tabs ADD COLUMN sessionStateJson TEXT DEFAULT NULL")
            }

            db.execSQL(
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
            if (!hasColumn(db, "credentials", "profileId")) {
                db.execSQL("ALTER TABLE credentials ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }

            db.execSQL(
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
            if (!hasColumn(db, "reading_list", "profileId")) {
                db.execSQL("ALTER TABLE reading_list ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }

            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `passkeys` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `credentialId` TEXT NOT NULL,
                    `rpId` TEXT NOT NULL,
                    `rpName` TEXT NOT NULL DEFAULT '',
                    `userId` TEXT NOT NULL DEFAULT '',
                    `userName` TEXT NOT NULL DEFAULT '',
                    `userDisplayName` TEXT NOT NULL DEFAULT '',
                    `keystoreAlias` TEXT NOT NULL,
                    `publicKeyCoseB64` TEXT NOT NULL,
                    `signCount` INTEGER NOT NULL DEFAULT 0,
                    `createdAt` INTEGER NOT NULL,
                    `lastUsedAt` INTEGER NOT NULL DEFAULT 0,
                    `profileId` TEXT NOT NULL DEFAULT 'profile_personal'
                )
                """.trimIndent()
            )
            if (!hasColumn(db, "passkeys", "profileId")) {
                db.execSQL("ALTER TABLE passkeys ADD COLUMN profileId TEXT NOT NULL DEFAULT 'profile_personal'")
            }
        }

        /** Adds the DownloadManager id to existing download rows without dropping user data. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                if (!hasColumn(db, "downloads", "managerId")) {
                    db.execSQL("ALTER TABLE downloads ADD COLUMN managerId INTEGER NOT NULL DEFAULT -1")
                }
            }
        }

        /**
         * Phase 2 schema migration:
         * - Persists tab group metadata (`groupName`, `groupColor`, `sortOrder`) on `saved_tabs`
         * - Creates `credentials` table for Android Keystore AES-GCM encrypted passwords
         * - Creates `reading_list` table for offline-capable reading list articles
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 3 -> 4 schema reconciliation migration.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        val MIGRATION_4_3 = object : Migration(4, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 4 -> 5 real schema migration (AGENTS.md Rule 5):
         * - Adds `profileId` column (defaulting existing user records to `profile_personal`) to
         *   bookmarks, history, shortcuts, saved_tabs, credentials, and reading_list so browser
         *   profiles are genuinely isolated.
         * - Adds `engineOverride` column to `saved_tabs` so per-tab engine overrides survive restarts.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 5 -> 6 real schema migration (AGENTS.md Rule 5):
         * - Adds `profileId` column (defaulting existing records to `profile_personal`) to
         *   `downloads` so download history is isolated per browser profile.
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 6 -> 7 real schema migration (AGENTS.md Rule 5):
         * - Adds `sessionStateJson` column to `saved_tabs` so serialized GeckoSession back/forward
         *   history & scroll state persists across cold kills and background hibernation.
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 7 -> 8 real schema migration (AGENTS.md Rule 5):
         * - Adds `updatedAt` column (default 0) to `shortcuts` so delta push and per-item
         *   `updated_at` conflict resolution work cleanly against D1 `shortcut_entries`.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        /**
         * Version 8 -> 9 real schema migration (AGENTS.md Rule 5):
         * - Creates `passkeys` table for Part B/D passkey metadata & monotonic `signCount`.
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureAllTablesAndColumns(db)
            }
        }

        fun getInstance(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "shiira_browser.db"
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_3,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9
                )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
