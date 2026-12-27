package com.skonester.shiira.browser.arc

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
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
@Config(sdk = [36])
class SiteDataTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val work = Job()
    private val scope = CoroutineScope(work + Dispatchers.Default)
    private val site = "https://example.com"

    @Before
    fun clear() {
        ArcStore.directory(context).deleteRecursively()
    }

    private fun finishSaving() = runBlocking { work.children.toList().joinAll() }

    @Test
    fun nothingIsSavedBeforeAProfileIsOpen() {
        val data = SiteData(context, scope)
        assertFalse(data.setBoost(site, Boost(css = "a{}")))
        data.setRouting(LinkRouting(LinkDestination.Little))
        finishSaving()
        assertEquals(LinkRouting(), data.routing.value)
    }

    @Test
    fun eachProfileKeepsItsOwn() = runBlocking {
        val data = SiteData(context, scope)
        data.open("one")
        assertTrue(data.setBoost(site, Boost(css = "a{}")))
        data.setRouting(LinkRouting(LinkDestination.Little))
        finishSaving()

        data.open("two")
        assertEquals(emptyMap<String, Boost>(), data.boosts.value)
        assertEquals(LinkRouting(), data.routing.value)

        val again = SiteData(context, scope)
        again.open("one")
        assertEquals("a{}", again.boosts.value[site]?.css)
        assertEquals(LinkDestination.Little, SiteData.readRouting(context, "one").defaultDestination)
        assertFalse(SiteData.readRouting(context, "two").isInUse)
    }

    @Test
    fun theLastChangeIsTheOneThatStays() = runBlocking {
        val data = SiteData(context, scope)
        data.open("one")
        repeat(30) { data.setBoost(site, Boost(css = "a{order:$it}")) }
        finishSaving()
        val again = SiteData(context, scope)
        again.open("one")
        assertEquals("a{order:29}", again.boosts.value[site]?.css)
    }

    @Test
    fun aDamagedFileIsKeptAside() = runBlocking {
        val data = SiteData(context, scope)
        data.open("one")
        data.setBoost(site, Boost(css = "a{}"))
        finishSaving()
        val file = File(ArcStore.directory(context), "boosts").listFiles()!!.single()
        file.writeText("{ not json")

        val again = SiteData(context, scope)
        again.open("one")
        assertEquals(emptyMap<String, Boost>(), again.boosts.value)
        assertEquals("{ not json", File(file.parentFile, file.name + ".damaged").readText())
    }

    @Test
    fun deletingAProfileDeletesItsData() = runBlocking {
        val data = SiteData(context, scope)
        data.open("one")
        data.setBoost(site, Boost(css = "a{}"))
        data.setRouting(LinkRouting(LinkDestination.Little))
        finishSaving()
        SiteData.delete(context, "one")
        assertEquals(0, ArcStore.directory(context).walk().count { it.isFile })
    }
}
