package com.skonester.shiira.connect

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinkShareHelpersTest {
    @Test
    fun `only plain http(s) URLs are shareable`() {
        assertEquals("https://example.com/a%20b", shareableUrl("https://example.com/a%20b"))
        assertEquals("http://example.com", shareableUrl("  http://example.com  "))
        // What Shiira desktop (WHATWG URL) sends must be accepted.
        assertEquals("https://example.com/a%7Cb?q=%5E", shareableUrl("https://example.com/a|b?q=^"))
        assertEquals("https://example.com/%C3%A4", shareableUrl("https://example.com/ä"))
        for (bad in listOf(
            "javascript:alert(1)", "file:///etc/passwd", "data:text/html,hi", "shiira://settings",
            "https://user:pass@example.com/", "not a url", "", "https://example.com/a b", "https:///path",
            "https://x.example/" + "a".repeat(9000),
        )) {
            assertNull(bad.take(40), shareableUrl(bad))
        }
        assertNull(shareableUrl(null))
    }

    @Test
    fun `titles are single-line and capped without splitting characters`() {
        assertEquals("A page title", cleanTitle("  A\n\tpage\u0000 title "))
        assertNull(cleanTitle("   "))
        assertNull(cleanTitle(null))
        val long = cleanTitle("😀".repeat(400))!!
        assertEquals(300, long.length)
        assertEquals("😀".repeat(150), long)
    }
}
