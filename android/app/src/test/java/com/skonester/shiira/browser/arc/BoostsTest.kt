package com.skonester.shiira.browser.arc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BoostsTest {
    @Test
    fun aBoostBelongsToOneSite() {
        assertEquals("https://example.com", boostOrigin("https://example.com/page?x=1"))
        assertEquals("http://localhost:8123", boostOrigin("http://localhost:8123/index.html"))
        assertNull(boostOrigin("about:blank"))
        assertNull(boostOrigin("file:///a.html"))
        assertNull(boostOrigin(""))
    }

    @Test
    fun styleSheet_hidesZapsAndRespectsTheSwitch() {
        val boost = Boost(css = "body { color: red; }", zaps = listOf("#ad"))
        assertEquals("body { color: red; }\n#ad { display: none !important; }", boost.styleSheet())
        assertEquals("", boost.copy(enabled = false).styleSheet())
        assertEquals("", Boost().styleSheet())
    }

    @Test
    fun validSelectors() {
        for (selector in listOf("#ad", "div:nth-child(2) > span", "[data-x=\"a,b\"]", ":is(.a, .b)", "#a\\:b")) {
            assertTrue(selector, isValidSelector(selector))
        }
    }

    @Test
    fun aSelector_cannotLeaveItsRuleOrLoadAnything() {
        val bad = listOf(
            "", " #a", "a { } b", "#a; b", "#a /* x", "@import x", "a, b", "div:not(", "div)", "[a=\"x]", "#a\\",
            "a[b=url(http://x)]", "a[b=\\75rl(http://x)]", "<style>", "a\nb", "a".repeat(501)
        )
        for (selector in bad) assertFalse(selector, isValidSelector(selector))
    }

    @Test
    fun aSelector_cannotHideTheWholePage() {
        for (selector in listOf("html", "body", "*", "html > body", ":root", "BODY", "html:not(.x) body", ":is(html, .a)")) {
            assertTrue(selector, isTooBroad(selector))
        }
        for (selector in listOf("body > div:nth-child(1)", "#body", ".html", "main")) assertFalse(selector, isTooBroad(selector))
    }

    @Test
    fun withBoost_savesReplacesAndForgets() {
        val site = "https://example.com"
        val one = emptyMap<String, Boost>().withBoost(site, Boost(css = "a { color: red; }"))!!
        assertEquals(setOf(site), one.keys)
        // What cannot be used is dropped, and a Boost with nothing in it is not kept.
        assertEquals(emptyMap<String, Boost>(), one.withBoost(site, Boost(css = " ", zaps = listOf("body", "a, b"))))
    }

    @Test
    fun withBoost_saysWhenThereIsNoRoom() {
        val full = (1..MAX_BOOSTS).associate { "https://site$it.com" to Boost(css = "a{}") }
        assertNull(full.withBoost("https://new.com", Boost(css = "a{}")))
        // A site that already has one can still be changed or reset.
        assertEquals("b{}", full.withBoost("https://site1.com", Boost(css = "b{}"))?.get("https://site1.com")?.css)
        assertEquals(MAX_BOOSTS - 1, full.withBoost("https://site1.com", Boost())?.size)
    }

    @Test
    fun json_keepsBoostsAndDropsWhatItCannotUse() {
        val boosts = mapOf(
            "https://example.com" to Boost(css = "p { color: \"red\"; }\n"),
            "http://localhost:3000" to Boost(enabled = false, zaps = listOf("#ad", "div:nth-child(2) > span"))
        )
        assertEquals(boosts, BoostsJson.decode(BoostsJson.encode(boosts)))
        assertEquals(
            emptyMap<String, Boost>(),
            BoostsJson.decode("""{"https://a.com/path":{"css":"x"},"about:blank":{"css":"x"},"https://b.com":5,"https://c.com":{"zaps":["html"]}}""")
        )
    }
}
