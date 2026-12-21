package com.skonester.shiira.browser

import com.skonester.shiira.browser.browser.UserAgentUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserAgentUtilsTest {

    private val embeddedUa =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7; wv) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Version/4.0 Chrome/120.0.6099.144 Mobile Safari/537.36"

    private val chromeUa =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/120.0.6099.144 Mobile Safari/537.36"

    @Test
    fun `embedded container markers are removed`() {
        val normalized = UserAgentUtils.normalize(embeddedUa)
        assertEquals(chromeUa, normalized)
        assertFalse(normalized.contains("; wv"))
        assertFalse(normalized.contains("Version/4.0"))
    }

    @Test
    fun `normalising twice changes nothing`() {
        val once = UserAgentUtils.normalize(embeddedUa)
        assertEquals(once, UserAgentUtils.normalize(once))
    }

    @Test
    fun `a normal chrome ua is left alone`() {
        assertEquals(chromeUa, UserAgentUtils.normalize(chromeUa))
    }

    @Test
    fun `desktop ua keeps the engine version and drops mobile`() {
        val desktop = UserAgentUtils.toDesktop(chromeUa)
        assertTrue(desktop.startsWith("Mozilla/5.0 (X11; Linux x86_64)"))
        assertTrue(desktop.contains("Chrome/120.0.6099.144"))
        assertFalse(desktop.contains("Mobile"))
    }

    @Test
    fun `desktop conversion falls back when the ua has no platform section`() {
        assertEquals("garbage", UserAgentUtils.toDesktop("garbage"))
    }
}
