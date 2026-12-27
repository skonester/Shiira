package com.skonester.shiira.browser.arc

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ArcStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val folder = File(context.noBackupFilesDir, "arc")

    private val sample = ArcState()
        .addSpace("Work \"quoted\" 💼", "💼", SPACE_COLORS[3], "work")
        .reconcile(listOf(OpenTab("a", "https://a.example/?q=1", "Página"), OpenTab("b", "https://b.example/", "B")), "a")
        .pinTab(OpenTab("a", "https://a.example/?q=1", "Página"), id = "p")
        .renamePin("p", "Mine")
        .addFolder("Folder", id = "f")
        .placePin("p", PinSection.PINNED, DEFAULT_SPACE_ID, "f")
        .archiveTabs(listOf(OpenTab("z", "https://z.example/", "Z")), 42L)
        .copy(options = ArcOptions(archiveHours = 24, sidebarButtonOnPages = false, peekLinks = false, pageBrightness = 45))

    @Before
    fun clean() {
        folder.deleteRecursively()
    }

    @Test
    fun everythingSurvivesSavingAndLoading() {
        ArcStore(context).save("default", sample)
        assertEquals(sample, ArcStore(context).load("default"))
    }

    @Test
    fun profilesAreKeptApart() {
        ArcStore(context).save("one", sample)
        assertEquals(ArcState(), ArcStore(context).load("two"))
        ArcStore(context).delete("one")
        assertEquals(ArcState(), ArcStore(context).load("one"))
    }

    @Test
    fun anUnreadableFileIsKeptAsideInsteadOfLost() {
        folder.mkdirs()
        File(folder, "default.json").writeText("{ not json")
        assertEquals(ArcState(), ArcStore(context).load("default"))
        assertEquals("{ not json", File(folder, "default.json.damaged").readText())
    }

    @Test
    fun oneBadEntryDoesNotLoseTheRest() {
        val text = ArcJson.encode(sample).replace("\"section\":\"PINNED\"", "\"section\":\"FROM_THE_FUTURE\"")
        val loaded = ArcJson.decode(text)
        assertTrue(loaded.pins.isEmpty())
        assertEquals(sample.spaces, loaded.spaces)
        assertEquals(sample.archive, loaded.archive)
    }

    @Test
    fun profileIdsCannotLeaveTheFolder() {
        assertFalse(ArcStore.fileName("../../databases/browser").contains("/"))
        assertFalse(ArcStore.fileName("../x").startsWith(".."))
    }

    @Test
    fun clearingHistoryOnExitClearsEveryProfilesArchiveOnly() {
        ArcStore(context).save("one", sample)
        ArcStore(context).save("two", sample)
        ArcStore.clearArchiveInEveryProfile(context)
        for (profile in listOf("one", "two")) {
            val loaded = ArcStore(context).load(profile)
            assertTrue(loaded.archive.isEmpty())
            assertEquals(sample.pins, loaded.pins)
        }
    }
}
