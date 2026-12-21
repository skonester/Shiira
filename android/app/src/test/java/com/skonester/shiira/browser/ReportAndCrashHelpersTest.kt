package com.skonester.shiira.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import com.skonester.shiira.browser.data.ReportTrackingStore
import com.skonester.shiira.browser.ui.crash.CrashReportSubmitHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportAndCrashHelpersTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("shiira_report_tracking", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    private fun sampleCrash(
        exceptionClass: String = "java.lang.IllegalStateException",
        message: String = "Failed loading https://private.example.com/path?t=1 for user@example.com token=secret123",
        primaryLocation: String = "com/skonester/shiira/browser/browser/GeckoEngineController.kt:142",
        stackTrace: String = """
            java.lang.IllegalStateException: token=abc123456
                at android.os.Looper.loop(Looper.java:200)
                at com.skonester.shiira.browser.browser.GeckoEngineController.openTab(GeckoEngineController.kt:142)
            Caused by: java.io.IOException: user@example.com https://secret.invalid/foo
                at com.skonester.shiira.browser.data.SyncApi.push(SyncApi.kt:88)
        """.trimIndent()
    ) = ShiiraCrashGuardian.CrashReportEntry(
        id = 1L,
        timestampMs = 1_700_000_000_000L,
        isFatal = true,
        tag = "UNCAUGHT",
        exceptionClass = exceptionClass,
        message = message,
        primaryLocation = primaryLocation,
        threadName = "main",
        appVersion = "1.0.0",
        deviceInfo = "Android 14",
        stackTrace = stackTrace
    )

    @Test
    fun crashSanitizerStripsUrlsEmailsSecretsAndLongTokenBlobs() {
        val raw = "GET https://example.com/a?x=1 by dev@bansify.com bearer=mySecretValue password: pw123 ${"aB1_".repeat(10)}"
        val sanitized = CrashReportSubmitHelper.sanitizeLine(raw)

        assertFalse(sanitized.contains("https://example.com"))
        assertFalse(sanitized.contains("dev@bansify.com"))
        assertFalse(sanitized.contains("mySecretValue"))
        assertFalse(sanitized.contains("pw123"))
        assertFalse(sanitized.contains("aB1_".repeat(10)))
        assertTrue(sanitized.contains("[url-removed]"))
        assertTrue(sanitized.contains("[email-removed]"))
        assertTrue(sanitized.contains("bearer=[redacted]"))
        assertTrue(sanitized.contains("password=[redacted]"))
        assertTrue(sanitized.contains("[id-redacted]"))
    }

    @Test
    fun crashTitleUsesShortExceptionAndLocationAndCapsLength() {
        val title = CrashReportSubmitHelper.buildSanitizedTitle(sampleCrash())
        assertEquals("Crash: IllegalStateException (GeckoEngineController.kt:142)", title)

        val unknownLocTitle = CrashReportSubmitHelper.buildSanitizedTitle(
            sampleCrash(primaryLocation = "Unknown source location")
        )
        assertEquals("Crash: IllegalStateException", unknownLocTitle)

        val veryLong = CrashReportSubmitHelper.buildSanitizedTitle(
            sampleCrash(exceptionClass = "com.example.${"VeryLongException".repeat(10)}")
        )
        assertTrue(veryLong.length <= 115)
    }

    @Test
    fun crashDescriptionKeepsAppFramesDropsThirdPartyAndCapsLength() {
        val description = CrashReportSubmitHelper.buildSanitizedDescription(sampleCrash())

        assertTrue(description.contains("Exception: IllegalStateException"))
        assertTrue(description.contains("com.skonester.shiira.browser.browser.GeckoEngineController.openTab"))
        assertTrue(description.contains("Caused by: java.io.IOException"))
        assertTrue(description.contains("com.skonester.shiira.browser.data.SyncApi.push"))
        assertFalse(description.contains("android.os.Looper.loop"))
        assertFalse(description.contains("private.example.com"))
        assertFalse(description.contains("user@example.com"))
        assertFalse(description.contains("secret123"))

        val hugeStack = (1..200).joinToString("\n") {
            "    at com.skonester.shiira.browser.Example.method$it(Example.kt:$it)"
        }
        val capped = CrashReportSubmitHelper.buildSanitizedDescription(sampleCrash(stackTrace = hugeStack))
        assertTrue(capped.length <= 1950)
    }

    @Test
    fun reportTrackingStoreSavesDeduplicatesAndIgnoresInvalidEntries() {
        val token1 = ReportTrackingStore.generateFollowToken()
        val token2 = ReportTrackingStore.generateFollowToken()
        assertTrue(token1.length >= 32)

        ReportTrackingStore.saveTrackedReport(context, "rep_ignored", token1, "Ignored")
        ReportTrackingStore.saveTrackedReport(context, "submitted", token1, "Legacy")
        ReportTrackingStore.saveTrackedReport(context, "rep_short", "too_short", "Short")
        assertTrue(ReportTrackingStore.loadTrackedReports(context).isEmpty())

        ReportTrackingStore.saveTrackedReport(context, "rep_1", token1, "First title")
        ReportTrackingStore.saveTrackedReport(context, "rep_2", token2, "Second title")
        ReportTrackingStore.saveTrackedReport(context, "rep_1", token1, "Updated title")

        val entries = ReportTrackingStore.loadTrackedReports(context)
        assertEquals(2, entries.size)
        assertEquals("rep_1", entries[0].id)
        assertEquals("Updated title", entries[0].title)
        assertEquals(token1, ReportTrackingStore.getFollowTokenFor(context, "rep_1"))
        assertNull(ReportTrackingStore.getFollowTokenFor(context, "missing"))
        assertEquals(listOf(token1, token2), ReportTrackingStore.getFollowTokens(context))
    }

    @Test
    fun reportTrackingStoreCapsEntriesAndNotifiedIdsAndChecksPollInterval() {
        repeat(60) { i ->
            ReportTrackingStore.saveTrackedReport(
                context = context,
                reportId = "rep_$i",
                followToken = "token_${i.toString().padStart(20, '0')}",
                title = "Report $i"
            )
        }
        assertEquals(50, ReportTrackingStore.loadTrackedReports(context).size)
        assertEquals("rep_59", ReportTrackingStore.loadTrackedReports(context).first().id)

        val ids = (1..140).map { "notif_$it" }
        ReportTrackingStore.markNotifiedIds(context, ids)
        val storedIds = ReportTrackingStore.loadNotifiedIds(context)
        assertEquals(120, storedIds.size)
        assertFalse(storedIds.contains("notif_1"))
        assertTrue(storedIds.contains("notif_140"))

        val t0 = 1_000_000_000L
        assertTrue(ReportTrackingStore.shouldPollNow(context, nowMs = t0))
        ReportTrackingStore.recordPollTimestamp(context, nowMs = t0)
        assertFalse(ReportTrackingStore.shouldPollNow(context, nowMs = t0 + 1_000L))
        assertTrue(
            ReportTrackingStore.shouldPollNow(
                context,
                nowMs = t0 + ReportTrackingStore.MIN_POLL_INTERVAL_MS
            )
        )
    }
}
