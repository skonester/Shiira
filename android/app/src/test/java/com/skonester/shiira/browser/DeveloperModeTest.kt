package com.skonester.shiira.browser

import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.UserAgentUtils
import com.skonester.shiira.browser.data.UserAgentPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeveloperModeTest {

    // 1. Unlock counter: 7 taps within 5 seconds unlocks; 7 taps spread across 6 seconds does not.
    @Test
    fun unlockCounter_sevenTapsWithinFiveSeconds_unlocksAndShowsCountdown() {
        val counter = DeveloperModeTools.UnlockCounter()
        val start = 10_000L

        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Silent,
            counter.recordTap(start + 0L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Silent,
            counter.recordTap(start + 500L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Countdown(4),
            counter.recordTap(start + 1_000L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Countdown(3),
            counter.recordTap(start + 1_500L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Countdown(2),
            counter.recordTap(start + 2_000L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Countdown(1),
            counter.recordTap(start + 2_500L, isAlreadyUnlocked = false)
        )
        assertEquals(
            DeveloperModeTools.UnlockCounter.TapResult.Unlocked,
            counter.recordTap(start + 3_000L, isAlreadyUnlocked = false)
        )
    }

    @Test
    fun unlockCounter_sevenTapsSpreadAcrossSixSeconds_doesNotUnlock() {
        val counter = DeveloperModeTools.UnlockCounter()
        val start = 50_000L
        // 7 taps spaced by 1,000 ms -> tap 1 at 0 ms, tap 7 at 6,000 ms (> 5,000 ms window)
        var unlocked = false
        for (i in 0 until 7) {
            val result = counter.recordTap(start + i * 1_000L, isAlreadyUnlocked = false)
            if (result == DeveloperModeTools.UnlockCounter.TapResult.Unlocked) {
                unlocked = true
            }
        }
        assertFalse("7 taps spread over 6 seconds must not unlock Developer Mode", unlocked)
    }

    // 2. User-agent presets: each preset produces a non-empty, distinct UA string, and "Default" restores the original.
    @Test
    fun userAgentPresets_produceDistinctNonEmptyStrings_andDefaultRestoresOriginal() {
        val deviceDefault =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8 Build/UQ1A.240205.004; wv) " +
                "AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/124.0.6367.82 Mobile Safari/537.36"
        val customUa = "Mozilla/5.0 (CustomShiiraTest/1.0)"

        val resolvedDefault = UserAgentUtils.resolvePreset(
            preset = UserAgentPreset.DEFAULT,
            deviceDefaultUa = deviceDefault,
            customUserAgent = ""
        )
        val resolvedChromeAndroid = UserAgentUtils.resolvePreset(
            preset = UserAgentPreset.CHROME_ANDROID,
            deviceDefaultUa = deviceDefault,
            customUserAgent = ""
        )
        val resolvedDesktopChrome = UserAgentUtils.resolvePreset(
            preset = UserAgentPreset.DESKTOP_CHROME,
            deviceDefaultUa = deviceDefault,
            customUserAgent = ""
        )
        val resolvedCustom = UserAgentUtils.resolvePreset(
            preset = UserAgentPreset.CUSTOM,
            deviceDefaultUa = deviceDefault,
            customUserAgent = customUa
        )

        assertTrue(resolvedDefault.isNotBlank())
        assertTrue(resolvedChromeAndroid.isNotBlank())
        assertTrue(resolvedDesktopChrome.isNotBlank())
        assertTrue(resolvedCustom.isNotBlank())

        // Default is the normalized UA: legacy embedded markers are stripped by
        // normalize(), keeping bot-verification checks consistent.
        assertEquals(UserAgentUtils.normalize(deviceDefault), resolvedDefault)
        assertFalse(resolvedDefault.contains("; wv"))
        assertFalse(resolvedDefault.contains("Version/4.0"))
        assertEquals(customUa, resolvedCustom)

        // Distinct presets
        val allPresets = setOf(resolvedDefault, resolvedChromeAndroid, resolvedDesktopChrome, resolvedCustom)
        assertEquals(4, allPresets.size)
        assertFalse(resolvedChromeAndroid.contains("; wv"))
        assertTrue(resolvedDesktopChrome.contains("X11; Linux x86_64"))
        assertNotEquals(resolvedChromeAndroid, resolvedDesktopChrome)
    }

    // 3. Console ring buffer: adding 600 messages keeps only the newest 500.
    @Test
    fun consoleRingBuffer_adding600Messages_keepsNewest500() {
        val buffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.ConsoleEntry>(
            DeveloperModeTools.CONSOLE_BUFFER_CAPACITY
        )
        for (i in 1..600) {
            buffer.add(
                DeveloperModeTools.ConsoleEntry(
                    id = i.toLong(),
                    tabId = "tab-1",
                    level = DeveloperModeTools.ConsoleLevel.LOG,
                    message = "Message #$i",
                    sourceId = "app.js",
                    lineNumber = i,
                    timestampMs = 1_000L + i
                )
            )
        }

        val snapshot = buffer.snapshot()
        assertEquals(500, snapshot.size)
        assertEquals("Message #101", snapshot.first().message)
        assertEquals("Message #600", snapshot.last().message)
    }

    // 4. Error log ring buffer: adding 250 errors keeps only the newest 200.
    @Test
    fun errorLogRingBuffer_adding250Errors_keepsNewest200() {
        val buffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.DevErrorEntry>(
            DeveloperModeTools.ERROR_LOG_BUFFER_CAPACITY
        )
        for (i in 1..250) {
            buffer.add(
                DeveloperModeTools.DevErrorEntry(
                    id = i.toLong(),
                    tabId = "tab-1",
                    type = DeveloperModeTools.DevErrorType.NETWORK,
                    url = "https://example.com/item/$i",
                    code = "ERR_TIMED_OUT",
                    description = "Timed out #$i",
                    isMainFrame = false,
                    timestampMs = 2_000L + i
                )
            )
        }

        val snapshot = buffer.snapshot()
        assertEquals(200, snapshot.size)
        assertEquals("https://example.com/item/51", snapshot.first().url)
        assertEquals("https://example.com/item/250", snapshot.last().url)
    }

    // 5. Page source truncation: a string larger than the cap is truncated cleanly and reports the original size.
    @Test
    fun pageSourceTruncation_largerThanCap_truncatesCleanlyAndReportsOriginalSize() {
        val maxChars = 200 * 1024
        val originalCharsSize = 260 * 1024
        val oversizedHtml = "a".repeat(originalCharsSize)

        val result = DeveloperModeTools.truncateSource(oversizedHtml, maxChars = maxChars)

        assertTrue(result.isTruncated)
        assertEquals(originalCharsSize, result.originalLengthChars)
        assertEquals(maxChars, result.displayedLengthChars)
        assertEquals(200, result.displayedSizeKb)
        assertEquals(260, result.originalSizeKb)
        assertEquals(maxChars, result.content.length)

        val smallHtml = "<html><body>Hello</body></html>"
        val smallResult = DeveloperModeTools.truncateSource(smallHtml, maxChars = maxChars)
        assertFalse(smallResult.isTruncated)
        assertEquals(smallHtml, smallResult.content)
        assertEquals(smallHtml.length, smallResult.originalLengthChars)
    }

    // 6. Cookie parsing: "a=1; b=2" parses into two name/value pairs; empty and malformed strings don't crash.
    @Test
    fun cookieParsing_parsesPairsAndHandlesEmptyOrMalformedStringsSafely() {
        val parsed = DeveloperModeTools.parseCookies("a=1; b=2")
        assertEquals(2, parsed.size)
        assertEquals(DeveloperModeTools.SiteCookieEntry("a", "1"), parsed[0])
        assertEquals(DeveloperModeTools.SiteCookieEntry("b", "2"), parsed[1])

        // Empty and null
        assertTrue(DeveloperModeTools.parseCookies(null).isEmpty())
        assertTrue(DeveloperModeTools.parseCookies("").isEmpty())
        assertTrue(DeveloperModeTools.parseCookies("   ;  ; ").isEmpty())

        // Malformed / edge cases (flag cookies without '=', values containing '=')
        val malformed = DeveloperModeTools.parseCookies("session=abc=123==; SecureFlag; =orphanValue; theme=dark")
        assertEquals(2, malformed.size)
        assertEquals(DeveloperModeTools.SiteCookieEntry("session", "abc=123=="), malformed[0])
        assertEquals(DeveloperModeTools.SiteCookieEntry("theme", "dark"), malformed[1])
    }
}
