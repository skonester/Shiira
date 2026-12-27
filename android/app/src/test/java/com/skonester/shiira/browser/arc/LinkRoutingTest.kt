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
class LinkRoutingTest {
    private val spaces = listOf("space-personal", "space-work")

    @Test
    fun webAddress_readsTheParts() {
        val address = parseWebAddress("HTTPS://Sub.Example.COM:8443/Some/./Path?q=1#top")
        assertEquals(WebAddress("https", "sub.example.com", "8443", "/Some/Path"), address)
        // An address that carries a sign-in can hide where it really goes.
        assertNull(parseWebAddress("https://example.com@evil.test/"))
        assertEquals("https://example.com", parseWebAddress("https://example.com:443/a")?.origin)
        assertEquals("http://localhost:8123", parseWebAddress("http://localhost:8123/index.html")?.origin)
        assertNull(parseWebAddress("about:blank"))
        assertNull(parseWebAddress("javascript:alert(1)"))
        assertNull(parseWebAddress("file:///sdcard/a.html"))
    }

    @Test
    fun routeText_tidiesASite() {
        assertEquals("example.com", routeText("https://www.example.com/"))
        assertEquals("example.com", routeText("  *.example.com "))
        assertEquals("github.com/MyOrg", routeText("GitHub.com/MyOrg/"))
        assertEquals("localhost:3000", routeText("localhost:3000"))
        for (wrong in listOf("", "a b.com", "ftp://example.com", "me@example.com", "example.com?q=1", "https://")) {
            assertNull(wrong, routeText(wrong))
        }
    }

    @Test
    fun aSite_includesItsSubdomainsAndNothingElse() {
        assertTrue(routeMatches("example.com", "https://example.com/x"))
        assertTrue(routeMatches("example.com", "https://docs.example.com/x"))
        assertFalse(routeMatches("example.com", "https://notexample.com/x"))
        assertFalse(routeMatches("example.com", "https://example.com.evil.test/x"))
    }

    @Test
    fun aPath_matchesWholeSegmentsAndItsCapitals() {
        assertTrue(routeMatches("github.com/MyOrg", "https://github.com/MyOrg"))
        assertTrue(routeMatches("github.com/MyOrg", "https://github.com/MyOrg/app?tab=1"))
        assertFalse(routeMatches("github.com/MyOrg", "https://github.com/MyOrganization"))
        assertFalse(routeMatches("github.com/MyOrg", "https://github.com/myorg"))
    }

    @Test
    fun aPort_mustMatch() {
        assertTrue(routeMatches("localhost:3000", "http://localhost:3000/a"))
        assertFalse(routeMatches("localhost:3000", "http://localhost:4000/a"))
        assertTrue(routeMatches("localhost", "http://localhost:4000/a"))
    }

    @Test
    fun theFirstMatchingRuleWins() {
        val routing = LinkRouting(
            LinkDestination.Little,
            listOf(
                RouteRule("github.com/MyOrg", LinkDestination.Space("space-work")),
                RouteRule("github.com", LinkDestination.Main)
            )
        )
        assertEquals(LinkDestination.Space("space-work"), routing.destinationFor("https://github.com/MyOrg/a", spaces))
        assertEquals(LinkDestination.Main, routing.destinationFor("https://github.com/other", spaces))
        assertEquals(LinkDestination.Little, routing.destinationFor("https://example.com", spaces))
    }

    @Test
    fun aDeletedSpace_opensANormalTab() {
        val routing = LinkRouting(rules = listOf(RouteRule("example.com", LinkDestination.Space("gone"))))
        assertEquals(LinkDestination.Main, routing.destinationFor("https://example.com", spaces))
    }

    @Test
    fun routing_isOffUntilTheUserSetsItUp() {
        assertFalse(LinkRouting().isInUse)
        assertTrue(LinkRouting(LinkDestination.Little).isInUse)
        assertTrue(LinkRouting(rules = listOf(RouteRule("example.com", LinkDestination.Main))).isInUse)
    }

    @Test
    fun json_keepsRoutingAndDropsWhatItCannotUse() {
        val routing = LinkRouting(
            LinkDestination.Space("space-work"),
            listOf(RouteRule("example.com", LinkDestination.Little), RouteRule("github.com/MyOrg", LinkDestination.Main))
        )
        assertEquals(routing, LinkRoutingJson.decode(LinkRoutingJson.encode(routing)))

        val messy = LinkRoutingJson.decode(
            """{"defaultDestination":"moon","rules":[{"match":"a b","to":"little"},{"match":"x.com","to":"space:"},{"match":"X.com","to":"little"},7]}"""
        )
        assertEquals(LinkRouting(rules = listOf(RouteRule("x.com", LinkDestination.Main))), messy)
    }
}
