package com.skonester.shiira.browser

import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.ExternalAppLinkKind
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.browser.isBlockedExternalScheme
import com.skonester.shiira.browser.browser.resolveExternalAppCandidate
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Omnibox input resolution. Robolectric is required because [UrlUtils] uses
 * `android.util.Patterns` and `android.net.Uri`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UrlUtilsTest {

    private fun resolve(input: String, httpsFirst: Boolean = true) =
        UrlUtils.resolveInputToUrl(input, SearchEngine.GOOGLE, httpsFirst)

    @Test
    fun `blank input opens the new tab page`() {
        assertEquals(BrowserTab.NEW_TAB_URL, resolve(""))
        assertEquals(BrowserTab.NEW_TAB_URL, resolve("   "))
        assertEquals(BrowserTab.NEW_TAB_URL, resolve("shiira://newtab"))
    }

    @Test
    fun `explicit https is kept as typed`() {
        assertEquals("https://bansify.com/drive", resolve("https://bansify.com/drive"))
    }

    @Test
    fun `http is upgraded when https first is on`() {
        assertEquals("https://example.com/page", resolve("http://example.com/page", httpsFirst = true))
    }

    @Test
    fun `mixed case http scheme is upgraded without leaving the scheme in the host`() {
        assertEquals("https://example.com/x", resolve("Http://example.com/x", httpsFirst = true))
        assertEquals("https://example.com/x", resolve("HTTP://example.com/x", httpsFirst = true))
        assertEquals("https://example.com/x", resolve("hTtP://example.com/x", httpsFirst = true))
    }

    @Test
    fun `http is kept when https first is off`() {
        assertEquals("http://example.com/page", resolve("http://example.com/page", httpsFirst = false))
    }

    @Test
    fun `bare domain becomes https`() {
        assertEquals("https://bansify.com", resolve("bansify.com"))
    }

    @Test
    fun `localhost and ip addresses stay http`() {
        assertEquals("http://localhost:8080", resolve("localhost:8080"))
        assertTrue(resolve("192.168.1.10").startsWith("http://192.168.1.10"))
    }

    @Test
    fun `https first never upgrades loopback or lan hosts`() {
        // A router page, a NAS or a local dev server has no certificate: upgrading the scheme
        // only ever produced an error page for the address the user typed.
        assertEquals("http://localhost:3000", resolve("http://localhost:3000", httpsFirst = true))
        assertEquals("http://127.0.0.1:8080/app", resolve("http://127.0.0.1:8080/app", httpsFirst = true))
        assertEquals("http://192.168.1.1", resolve("http://192.168.1.1", httpsFirst = true))
        assertEquals("http://192.168.1.1/admin", resolve("http://192.168.1.1/admin", httpsFirst = true))
        assertEquals("http://10.0.0.5:9090", resolve("http://10.0.0.5:9090", httpsFirst = true))
        assertEquals("http://172.20.0.4", resolve("http://172.20.0.4", httpsFirst = true))
        assertEquals("http://169.254.1.1", resolve("http://169.254.1.1", httpsFirst = true))
        assertEquals("http://[::1]:3000", resolve("http://[::1]:3000", httpsFirst = true))
        assertEquals("http://router.local", resolve("http://router.local", httpsFirst = true))
        assertEquals("http://nas.lan/files", resolve("http://nas.lan/files", httpsFirst = true))
    }

    @Test
    fun `lan hosts typed without a scheme open over http`() {
        assertEquals("http://192.168.1.1", resolve("192.168.1.1"))
        assertEquals("http://10.0.0.5:8080", resolve("10.0.0.5:8080"))
        assertEquals("http://router.local", resolve("router.local"))
    }

    @Test
    fun `public hosts are still upgraded to https`() {
        assertEquals("https://example.com/page", resolve("http://example.com/page", httpsFirst = true))
        // 172.32 is outside the 172.16/12 private block, so it is a public address.
        assertEquals("https://172.32.0.1", resolve("http://172.32.0.1", httpsFirst = true))
        // A hostname that merely starts with "fc" is not an IPv6 unique-local address.
        assertEquals("https://fczone.com", resolve("http://fczone.com", httpsFirst = true))
    }

    @Test
    fun `host extraction drops userinfo port path and ipv6 brackets`() {
        assertEquals("example.com", UrlUtils.hostOfAuthority("user@example.com:8080/a?b=1"))
        assertEquals("::1", UrlUtils.hostOfAuthority("[::1]:3000"))
        assertEquals("192.168.1.1", UrlUtils.hostOfAuthority("192.168.1.1"))
    }

    @Test
    fun `invalid dotted quads become a search instead of an error page`() {
        assertEquals(
            "https://www.google.com/search?q=999.999.999.999",
            resolve("999.999.999.999")
        )
        assertEquals(
            "https://www.google.com/search?q=1.2.3.999",
            resolve("1.2.3.999")
        )
        assertTrue(UrlUtils.isValidIpv4Host("192.168.1.1"))
        assertFalse(UrlUtils.isValidIpv4Host("999.1.1.1"))
    }

    @Test
    fun `plain words become a search`() {
        assertEquals(
            "https://www.google.com/search?q=shiira+browser",
            resolve("shiira browser")
        )
    }

    @Test
    fun `javascript urls are never executed`() {
        val result = resolve("javascript:alert(1)")
        assertTrue(result.startsWith("https://www.google.com/search?q="))
    }

    @Test
    fun `search url is built from the engine template`() {
        assertEquals(
            "https://duckduckgo.com/?q=hello+world",
            UrlUtils.buildSearchUrl("hello world", SearchEngine.DUCKDUCKGO)
        )
    }

    @Test
    fun `file sizes are formatted`() {
        assertEquals("Unknown size", UrlUtils.formatFileSize(0))
        assertEquals("900 B", UrlUtils.formatFileSize(900))
        assertEquals("2 KB", UrlUtils.formatFileSize(2048))
        assertEquals("1.5 MB", UrlUtils.formatFileSize((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun `downloads are categorised by mime and extension`() {
        assertEquals("Images", UrlUtils.inferDownloadCategory("photo.png", "image/png"))
        assertEquals("Documents", UrlUtils.inferDownloadCategory("notes.txt", "text/plain"))
        assertEquals("Pages", UrlUtils.inferDownloadCategory("page.html", "text/html"))
        assertEquals("Other", UrlUtils.inferDownloadCategory("archive.zip", "application/zip"))
    }

    @Test
    fun `data and file schemes in omnibox are treated as searches rather than executed`() {
        val dataResult = resolve("data:text/html,<script>alert(1)</script>")
        assertTrue(dataResult.startsWith("https://www.google.com/search?q="))
        val vbResult = resolve("vbscript:msgbox(1)")
        assertTrue(vbResult.startsWith("https://www.google.com/search?q="))
    }

    @Test
    fun `internal gecko and extension urls are detected safely`() {
        assertTrue(UrlUtils.isExtensionUrl("moz-extension://abc-123/popup.html"))
        assertTrue(UrlUtils.isInternalBrowserUrl("moz-extension://abc-123/options.html"))
        assertTrue(UrlUtils.isInternalBrowserUrl("about:config"))
        assertTrue(UrlUtils.isInternalBrowserUrl("view-source:https://example.com"))
        assertTrue(UrlUtils.isInternalBrowserUrl("resource://gre-resources/neterror.html"))

        org.junit.Assert.assertFalse(UrlUtils.isInternalBrowserUrl("about:blank"))
        org.junit.Assert.assertFalse(UrlUtils.isInternalBrowserUrl("https://bansify.com"))
        org.junit.Assert.assertFalse(UrlUtils.isInternalBrowserUrl("http://example.com"))
        org.junit.Assert.assertFalse(UrlUtils.isInternalBrowserUrl("javascript:alert(1)"))
        org.junit.Assert.assertFalse(UrlUtils.isInternalBrowserUrl(""))
    }

    @Test
    fun `normalizeBookmarkUrl strips www trailing slash and tracking params`() {
        assertEquals(
            "https://example.com/docs/guide?lang=en",
            UrlUtils.normalizeBookmarkUrl("HTTPS://www.Example.com:443/docs/guide/?utm_source=newsletter&lang=en&fbclid=abc123")
        )
        assertEquals(
            "https://bansify.com",
            UrlUtils.normalizeBookmarkUrl("https://www.bansify.com/")
        )
    }

    @Test
    fun `backslash authority spoofing is normalized across display host, bookmarks, and credential origins`() {
        val spoofed = "https://evil.com\\@trusted.example.com/login"
        assertEquals("evil.com", UrlUtils.extractDisplayHost(spoofed))
        assertEquals(
            "https://evil.com",
            com.skonester.shiira.browser.data.PasswordCrypto.extractOrigin(spoofed)
        )
        assertEquals(
            "https://evil.com/@trusted.example.com/login",
            UrlUtils.normalizeBookmarkUrl(spoofed)
        )
    }

    @Test
    fun `resolveExternalAppCandidate blocks dangerous schemes and self-package loops while resolving intent and custom links`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        assertTrue(isBlockedExternalScheme("javascript"))
        assertTrue(isBlockedExternalScheme("file"))
        assertTrue(isBlockedExternalScheme("vbscript"))
        assertNull(resolveExternalAppCandidate(context, Uri.parse("javascript:alert(1)"), allowHttpAppLinks = false))
        assertNull(resolveExternalAppCandidate(context, Uri.parse("file:///etc/passwd"), allowHttpAppLinks = false))

        // Self-targeted intent:// must not loop back into Shiira
        val selfIntent = "intent://open#Intent;scheme=https;package=${context.packageName};end"
        assertNull(resolveExternalAppCandidate(context, Uri.parse(selfIntent), allowHttpAppLinks = false))

        // intent:// with external package & browser_fallback_url parses cleanly
        val intentUri = Uri.parse(
            "intent://watch?v=dQw4w9WgXcQ#Intent;scheme=https;package=com.google.android.youtube;S.browser_fallback_url=https%3A%2F%2Fm.youtube.com%2Fwatch%3Fv%3DdQw4w9WgXcQ;end"
        )
        val parsedIntent = resolveExternalAppCandidate(context, intentUri, allowHttpAppLinks = false)
        assertNotNull(parsedIntent)
        assertEquals(ExternalAppLinkKind.INTENT_URI, parsedIntent!!.kind)
        assertEquals("com.google.android.youtube", parsedIntent.packageName)
        assertEquals("com.google.android.youtube", parsedIntent.marketFallbackPackage)
        assertEquals("https://m.youtube.com/watch?v=dQw4w9WgXcQ", parsedIntent.fallbackUrl)

        // Custom external scheme still resolves to a handoff candidate even if PackageManager returns 0 in test sandbox
        val tgCandidate = resolveExternalAppCandidate(context, Uri.parse("tg://resolve?domain=shiira"), allowHttpAppLinks = false)
        assertNotNull(tgCandidate)
        assertEquals(ExternalAppLinkKind.CUSTOM_SCHEME, tgCandidate!!.kind)
        assertEquals("tg://resolve", tgCandidate.displayTarget)
    }
}

