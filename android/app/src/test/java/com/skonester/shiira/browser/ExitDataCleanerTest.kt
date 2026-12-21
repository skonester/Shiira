package com.skonester.shiira.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.ExitDataCleaner
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserProfileStore
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.HistoryEntity
import com.skonester.shiira.browser.data.SavedTabEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExitDataCleanerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("shiira_boot_cache", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `clear data on exit remains strictly opt-in with expected category defaults`() {
        val defaults = BrowserSettings()
        assertFalse(defaults.clearDataOnExitEnabled)
        assertTrue(defaults.clearOnExitHistory)
        assertTrue(defaults.clearOnExitCookies)
        assertTrue(defaults.clearOnExitCache)
        assertFalse(defaults.clearOnExitTabs)
    }

    @Test
    fun `warm relaunch after Activity onStop clears history and preserves tabs when clearOnExitTabs is false`() {
        val db = BrowserDatabase.getInstance(context)
        val dao = db.browserDao()
        runBlocking<Unit> {
            dao.clearAllHistoryEveryProfile()
            dao.clearAllSavedTabsEveryProfile()
            dao.insertHistory(
                HistoryEntity(
                    title = "Example",
                    url = "https://example.com",
                    visitedAt = System.currentTimeMillis()
                )
            )
            dao.saveTabs(
                listOf(
                    SavedTabEntity(
                        tabId = "tab-1",
                        profileId = BrowserProfileStore.DEFAULT_PROFILE_ID,
                        title = "Example",
                        url = "https://example.com",
                        sortOrder = 0
                    )
                )
            )
        }

        ExitDataCleaner.syncWithSettings(
            context,
            BrowserSettings(
                clearDataOnExitEnabled = true,
                clearOnExitHistory = true,
                clearOnExitCookies = true,
                clearOnExitCache = true,
                clearOnExitTabs = false
            )
        )
        // Simulate Activity going to background (onStop) followed by background service/activity kill
        // without onTaskRemoved, then a fresh Activity launch in the same warm process.
        ExitDataCleaner.markSessionBackgrounded()

        val result = ExitDataCleaner.runActivityLaunchCleanupIfNeeded(
            context = context,
            isFreshLaunch = true
        )

        assertTrue(result.ran)
        assertTrue(result.clearedHistory)
        assertTrue(result.clearedCookies)
        assertTrue(result.clearedCache)
        assertFalse(result.clearedTabs)

        runBlocking<Unit> {
            assertEquals(0, dao.getAllHistory(BrowserProfileStore.DEFAULT_PROFILE_ID).first().size)
            assertEquals(1, dao.getSavedTabsOnce(BrowserProfileStore.DEFAULT_PROFILE_ID).size)
        }

        // Because GeckoRuntime was not initialized in unit tests, pending Gecko flags must remain
        // durable on disk until GeckoRuntime.create() confirms storageController.clearData().
        val prefs = context.getSharedPreferences("shiira_boot_cache", Context.MODE_PRIVATE)
        assertTrue(prefs.getBoolean("exit_pending_gecko_cookies", false))
        assertTrue(prefs.getBoolean("exit_pending_gecko_cache", false))
    }

    @Test
    fun `configuration change recreate never wipes active session data`() {
        val db = BrowserDatabase.getInstance(context)
        val dao = db.browserDao()
        runBlocking<Unit> {
            dao.clearAllHistoryEveryProfile()
            dao.insertHistory(
                HistoryEntity(
                    title = "Keep Me",
                    url = "https://bansify.com",
                    visitedAt = System.currentTimeMillis()
                )
            )
        }

        ExitDataCleaner.syncWithSettings(
            context,
            BrowserSettings(clearDataOnExitEnabled = true, clearOnExitHistory = true)
        )

        val result = ExitDataCleaner.runActivityLaunchCleanupIfNeeded(
            context = context,
            isFreshLaunch = false
        )

        assertFalse(result.ran)
        runBlocking<Unit> {
            assertEquals(1, dao.getAllHistory(BrowserProfileStore.DEFAULT_PROFILE_ID).first().size)
        }
    }

    @Test
    fun `disabled clearDataOnExitEnabled leaves history and tabs untouched on cold start`() {
        val db = BrowserDatabase.getInstance(context)
        val dao = db.browserDao()
        runBlocking<Unit> {
            dao.clearAllHistoryEveryProfile()
            dao.insertHistory(
                HistoryEntity(
                    title = "Retained",
                    url = "https://bansify.com/docs",
                    visitedAt = System.currentTimeMillis()
                )
            )
        }
        BrowserProfileStore(context).saveTabsForProfile(
            BrowserProfileStore.DEFAULT_PROFILE_ID,
            listOf(BrowserTab(id = "t1", url = "https://bansify.com/docs", title = "Docs"))
        )

        ExitDataCleaner.syncWithSettings(
            context,
            BrowserSettings(clearDataOnExitEnabled = false)
        )

        val result = ExitDataCleaner.runColdStartCleanupIfNeeded(context)
        assertFalse(result.ran)
        runBlocking<Unit> {
            assertEquals(1, dao.getAllHistory(BrowserProfileStore.DEFAULT_PROFILE_ID).first().size)
        }
    }
}
