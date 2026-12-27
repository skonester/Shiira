package com.skonester.shiira.browser

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserPreferences
import com.skonester.shiira.browser.data.BrowserRepository
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.ShortcutEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.UUID

/** What a new install starts with, and what an update must leave alone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreshInstallDefaultsTest {
    private lateinit var db: BrowserDatabase
    private lateinit var preferences: BrowserPreferences
    private lateinit var repository: BrowserRepository
    private val profile = "profile_${UUID.randomUUID()}"

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BrowserDatabase::class.java).allowMainThreadQueries().build()
        preferences = BrowserPreferences(context)
        repository = BrowserRepository(db.browserDao(), preferences)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun `sounds are off on a new install and website notification sounds stay on`() {
        assertFalse(BrowserSettings().soundEnabled)
        val fresh = preferences.readSettings(mutablePreferencesOf())
        assertFalse(fresh.soundEnabled)
        assertTrue(fresh.webNotificationSoundEnabled)
    }

    @Test
    fun `an update keeps sounds on for people who have them saved as on`() {
        val saved = mutablePreferencesOf(booleanPreferencesKey("sound_enabled") to true)
        assertTrue(preferences.readSettings(saved).soundEnabled)
    }

    @Test
    fun `a new profile gets one shortcut to the Shiira repo`() = runBlocking {
        repository.ensureDefaultShortcuts(profile)
        val shortcuts = repository.getShortcutsForProfile(profile)
        assertEquals(listOf("https://github.com/skonester/Shiira"), shortcuts.map { it.url })
    }

    @Test
    fun `a deleted default shortcut stays deleted`() = runBlocking {
        repository.ensureDefaultShortcuts(profile)
        db.browserDao().deleteShortcutsForProfile(profile)
        repository.ensureDefaultShortcuts(profile)
        assertEquals(0, repository.getShortcutsForProfile(profile).size)
    }

    @Test
    fun `an update keeps the shortcuts a profile already has`() = runBlocking {
        db.browserDao().insertShortcut(
            ShortcutEntity(title = "Reddit", url = "https://www.reddit.com", accentColor = 0xFFFF4500, sortOrder = 0, profileId = profile)
        )
        repository.ensureDefaultShortcuts(profile)
        assertEquals(listOf("Reddit"), repository.getShortcutsForProfile(profile).map { it.title })
    }
}
