package com.skonester.shiira.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.ui.screens.LicenseFiles
import com.skonester.shiira.browser.ui.screens.LicensesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class LicensesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val assets = ApplicationProvider.getApplicationContext<android.content.Context>().assets

    // Fails when a notice is added or renamed without a name for it on the screen.
    @Test
    fun everyLicenseIsPackedAndNamed() {
        assertEquals(LicenseFiles.known.map { it.file }.sorted(), assets.list("licenses")!!.sorted())
        assertEquals(LicenseFiles.known, LicenseFiles.list(assets))
        LicenseFiles.known.forEach { assertTrue(it.file, LicenseFiles.paragraphs(assets, it.file).isNotEmpty()) }
    }

    @Test
    fun onlyLineBreaksChangeOnTheScreen() {
        fun words(text: String) = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        LicenseFiles.known.forEach {
            val source = assets.open("licenses/${it.file}").bufferedReader().use { reader -> reader.readText() }
            assertEquals(it.file, words(source), words(LicenseFiles.paragraphs(assets, it.file).joinToString("\n")))
        }
        assertEquals(
            listOf("A heading\nshort line", "${"x".repeat(70)} joined"),
            LicenseFiles.paragraphs("  A heading\nshort line\n\n${"x".repeat(70)}\n  joined\n")
        )
    }

    // After a GeckoView update, change the version and the source link (the POM's scm url) in the notice.
    @Test
    fun geckoViewNoticeMatchesTheEngine() {
        val notice = LicenseFiles.paragraphs(assets, "geckoview-MPL-2.0.txt").joinToString("\n")
        val buildId = org.mozilla.geckoview.BuildConfig.MOZ_APP_BUILDID
        assertTrue(buildId, Regex("Version: [\\d.]+\\.$buildId\\b").containsMatchIn(notice))
    }

    @Test
    fun aLicenseOpensAndBackReturnsToTheList() {
        var left = 0
        compose.setContent { MaterialTheme { LicensesScreen(onBack = { left++ }) } }

        compose.onNodeWithTag("licenses_list").performScrollToNode(hasTestTag("license_trove-LGPL-2.1.txt"))
        compose.onNodeWithTag("license_trove-LGPL-2.1.txt", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("license_text").performScrollToNode(hasText("GNU LESSER GENERAL PUBLIC LICENSE", substring = true))
        compose.onNodeWithText("Preamble", substring = true).assertExists()

        compose.onNodeWithTag("licenses_back").performClick()
        compose.onNodeWithTag("licenses_list").assertIsDisplayed()
        assertEquals(0, left)
        compose.onNodeWithTag("licenses_back").performClick()
        assertEquals(1, left)
    }
}
