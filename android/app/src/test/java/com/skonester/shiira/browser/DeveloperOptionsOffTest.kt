package com.skonester.shiira.browser

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.gecko.ArcPageBridge
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.viewmodel.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Turning developer options off must turn off everything they did.
 *
 * This starts the whole view model, which keeps the app's settings storage open for the rest of the
 * run. The extra package gives this class a sandbox of its own, so later tests do not wait on it, and
 * everything is in one test because the storage can only be opened once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(instrumentedPackages = ["com.skonester.shiira.sandbox.devoptions"])
class DeveloperOptionsOffTest {
    private val viewModel by lazy { BrowserViewModel(ApplicationProvider.getApplicationContext<Application>()) }

    private fun setOptions(on: Boolean, onReset: (List<BrowserTab>) -> Unit = {}) {
        viewModel.setDeveloperOptionsMasterEnabled(on, onReset)
        val deadline = System.currentTimeMillis() + 10_000
        while (viewModel.settings.value.developerOptionsEnabled != on && System.currentTimeMillis() < deadline) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        assertEquals(on, viewModel.settings.value.developerOptionsEnabled)
    }

    private fun write(text: String, tabId: String = viewModel.activeTab.value.id) =
        viewModel.onConsoleMessages(tabId, listOf(ArcPageBridge.ConsoleLine("warn", text, "https://a.test/x.js", 7)))

    private fun logError() = viewModel.onDevErrorLogged(
        viewModel.activeTab.value.id, DeveloperModeTools.DevErrorType.NETWORK, "https://a.test/", "1", "failed", true
    )

    @Test
    fun everythingStopsWhenTheyAreTurnedOff() {
        setOptions(true)

        write("hello")
        write("closed", tabId = "gone")
        viewModel.forgetConsoleOfClosedTabs(setOf(viewModel.activeTab.value.id))
        val entry = viewModel.consoleEntries.value.single()
        assertEquals("hello", entry.message)
        assertEquals(DeveloperModeTools.ConsoleLevel.WARN, entry.level)
        assertEquals("x.js:7", entry.formattedSource)

        viewModel.clearConsole()
        viewModel.evaluateConsoleSnippet("1 + 1")
        assertEquals(
            "With no page open, typed code must say so",
            listOf(DeveloperModeTools.ConsoleLevel.LOG, DeveloperModeTools.ConsoleLevel.ERROR),
            viewModel.consoleEntries.value.map { it.level }
        )

        logError()
        assertEquals(1, viewModel.devErrorEntries.value.size)

        viewModel.applyUserAgentToActiveTab(UserAgentPreset.CUSTOM, "Mozilla/5.0 (Test) Custom/1.0") {}
        assertEquals(UserAgentPreset.CUSTOM, viewModel.activeTab.value.userAgentPreset)

        var reloaded = emptyList<BrowserTab>()
        setOptions(false) { reloaded = it }

        assertTrue(viewModel.tabs.value.all { it.userAgentPreset == UserAgentPreset.DEFAULT && it.customUserAgent.isEmpty() })
        assertEquals(listOf(viewModel.activeTab.value.id), reloaded.map { it.id })
        assertTrue(reloaded.all { it.userAgentPreset == UserAgentPreset.DEFAULT })

        write("too late")
        logError()
        assertTrue(viewModel.consoleEntries.value.isEmpty())
        assertTrue(viewModel.devErrorEntries.value.isEmpty())
    }

    @Test
    fun aPageCannotSendTooMuch() {
        val entry = JSONObject().put("level", "log").put("text", "x".repeat(9_000)).put("source", "").put("line", 0)
        val entries = JSONArray().apply { repeat(1_000) { put(entry) } }
        val lines = ArcPageBridge.consoleLines(JSONObject().put("entries", entries))
        assertEquals(250, lines.size)
        assertEquals(4_100, lines.first().text.length)
    }
}
