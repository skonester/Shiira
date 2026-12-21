package com.skonester.shiira.browser

import android.content.Context
import android.graphics.Bitmap
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import android.content.Intent
import android.net.Uri
import com.skonester.shiira.browser.browser.ExternalAppCandidate
import com.skonester.shiira.browser.browser.ExternalAppLinkKind
import com.skonester.shiira.browser.browser.FaviconCache
import com.skonester.shiira.browser.browser.MediaPlaybackForegroundService
import com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.data.BrowserPreferences
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.ExternalAppLinksMode
import com.skonester.shiira.browser.data.GeckoEtpLevel
import com.skonester.shiira.browser.data.SafeBrowsingLevel
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.sync.SyncEngine
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReliabilityFixesTest {

    @Test
    fun `fast boot settings cache preserves critical GeckoRuntime and browser preferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val browserPreferences = BrowserPreferences(context)
        val expected = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STRICT,
            geckoTotalCookieProtection = false,
            geckoHttpsOnlyMode = true,
            geckoResistFingerprinting = true,
            safeBrowsingLevel = SafeBrowsingLevel.ENHANCED,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL,
            openExternalLinksInNewTab = false,
            javascriptEnabled = false,
            textZoomPercent = 140,
            forceEnableZoom = true,
            backgroundMediaPlaybackEnabled = false,
            developerModeUnlocked = true,
            developerOptionsEnabled = true,
            remoteDebuggingEnabled = true
        )

        val prefs = mutablePreferencesOf()
        browserPreferences.writeSettings(prefs, expected)

        val fastBoot = browserPreferences.readFastBootSettings()
        assertEquals(expected.geckoEtpLevel, fastBoot.geckoEtpLevel)
        assertEquals(expected.geckoTotalCookieProtection, fastBoot.geckoTotalCookieProtection)
        assertEquals(expected.geckoHttpsOnlyMode, fastBoot.geckoHttpsOnlyMode)
        assertEquals(expected.geckoResistFingerprinting, fastBoot.geckoResistFingerprinting)
        assertEquals(expected.safeBrowsingLevel, fastBoot.safeBrowsingLevel)
        assertEquals(expected.thirdPartyCookiePolicy, fastBoot.thirdPartyCookiePolicy)
        assertEquals(expected.openExternalLinksInNewTab, fastBoot.openExternalLinksInNewTab)
        assertEquals(expected.javascriptEnabled, fastBoot.javascriptEnabled)
        assertEquals(expected.textZoomPercent, fastBoot.textZoomPercent)
        assertEquals(expected.forceEnableZoom, fastBoot.forceEnableZoom)
        assertEquals(expected.backgroundMediaPlaybackEnabled, fastBoot.backgroundMediaPlaybackEnabled)
        assertEquals(expected.developerModeUnlocked, fastBoot.developerModeUnlocked)
        assertEquals(expected.developerOptionsEnabled, fastBoot.developerOptionsEnabled)
        assertEquals(expected.remoteDebuggingEnabled, fastBoot.remoteDebuggingEnabled)
    }

    @Test
    fun `GeckoContextMenuBridge queues concurrent Android permission prompts sequentially and clears by tabId`() {
        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-a")
        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-b")

        val outcomes = mutableListOf<String>()
        GeckoContextMenuBridge.requestAndroidPermissions(
            tabId = "tab-a",
            permissions = listOf(android.Manifest.permission.CAMERA)
        ) { granted -> outcomes.add("a:$granted") }

        GeckoContextMenuBridge.requestAndroidPermissions(
            tabId = "tab-b",
            permissions = listOf(android.Manifest.permission.RECORD_AUDIO)
        ) { granted -> outcomes.add("b:$granted") }

        assertEquals("tab-a", GeckoContextMenuBridge.pendingAndroidPermission.value?.tabId)

        GeckoContextMenuBridge.resolveAndroidPermissions(true)
        assertEquals(listOf("a:true"), outcomes)
        assertEquals("tab-b", GeckoContextMenuBridge.pendingAndroidPermission.value?.tabId)

        GeckoContextMenuBridge.clearPendingPermissionsForTab("tab-b")
        assertEquals(listOf("a:true", "b:false"), outcomes)
        assertNull(GeckoContextMenuBridge.pendingAndroidPermission.value)
    }

    @Test
    fun `MediaPlaybackForegroundService stays warm when paused with active session`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = false
        )
        assertFalse(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = true,
            hasActiveSession = true
        )
        assertTrue(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = true
        )
        assertTrue(MediaPlaybackForegroundService.isServiceActive)

        MediaPlaybackForegroundService.syncPlaybackState(
            context = context,
            isPlaying = false,
            hasActiveSession = false
        )
        assertFalse(MediaPlaybackForegroundService.isServiceActive)
    }

    @Test
    fun `SyncEngine decodes legacy shortcut arrays and semantic JSON equality ignores key order`() {
        val legacyJson = """[{"title":"Shiira","url":"https://bansify.com","colorHex":1234}]"""
        val decodedLegacy = SyncEngine.decodeShortcutBackup(legacyJson)
        assertTrue(decodedLegacy.isLegacyFormat)
        assertEquals(1, decodedLegacy.items.size)
        assertEquals("https://bansify.com", decodedLegacy.items.single().url)
        assertTrue(decodedLegacy.tombstones.isEmpty())

        val encodedV2 = SyncEngine.encodeShortcutBackupV2(
            items = decodedLegacy.items,
            tombstones = mapOf("https://old.test" to 1_700_000_000_000L)
        )
        val decodedV2 = SyncEngine.decodeShortcutBackup(encodedV2)
        assertFalse(decodedV2.isLegacyFormat)
        assertEquals(1, decodedV2.items.size)
        assertEquals(1_700_000_000_000L, decodedV2.tombstones["https://old.test"])

        val objA = JSONObject().apply {
            put("alpha", 1)
            put("beta", true)
        }
        val objB = JSONObject().apply {
            put("beta", true)
            put("alpha", 1)
        }
        assertTrue(SyncEngine.jsonObjectsEqual(objA, objB))
    }

    @Test
    fun `GeckoSessionRegistry keeps two MRU detached tabs warm and spares active or playing tabs`() {
        val candidates = listOf(
            Triple("tab_active", 50L, false),
            Triple("tab_playing", 60L, true),
            Triple("tab_older", 100L, false),
            Triple("tab_recent_2", 200L, false),
            Triple("tab_recent_1", 300L, false)
        )

        val toDemote = GeckoSessionRegistry.selectDetachedTabIdsToDropPriority(
            detachedCandidates = candidates,
            activeTabId = "tab_active",
            maxWarmDetachedTabs = 2
        )

        assertEquals(listOf("tab_older"), toDemote)
        assertFalse(toDemote.contains("tab_active"))
        assertFalse(toDemote.contains("tab_playing"))
        assertFalse(toDemote.contains("tab_recent_1"))
        assertFalse(toDemote.contains("tab_recent_2"))
    }

    @Test
    fun `FaviconCache retains crisp high-res icons instead of overwriting with small ico`() {
        val url = "https://highres-icon-test.example/workspace"
        val crisp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        crisp.eraseColor(android.graphics.Color.BLUE)
        FaviconCache.put(url, crisp)
        assertEquals(96, FaviconCache.get(url)?.width)

        val blurry = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        blurry.eraseColor(android.graphics.Color.RED)
        FaviconCache.put(url, blurry)
        assertEquals(96, FaviconCache.get(url)?.width)

        val sharper = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        sharper.eraseColor(android.graphics.Color.GREEN)
        FaviconCache.put(url, sharper)
        assertEquals(128, FaviconCache.get(url)?.width)
    }

    @Test
    fun `GeckoSessionRegistry defers process recovery while paused or stopped and guards HTTP App Links`() {
        assertTrue(GeckoSessionRegistry.shouldDeferProcessRecovery(hasAttachedView = false, isActivityPaused = false, isActivityStopped = false))
        assertTrue(GeckoSessionRegistry.shouldDeferProcessRecovery(hasAttachedView = true, isActivityPaused = true, isActivityStopped = false))
        assertTrue(GeckoSessionRegistry.shouldDeferProcessRecovery(hasAttachedView = true, isActivityPaused = false, isActivityStopped = true))
        assertFalse(GeckoSessionRegistry.shouldDeferProcessRecovery(hasAttachedView = true, isActivityPaused = false, isActivityStopped = false))

        // Direct address bar entry or same-host non-redirect navigation stays in browser
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = "https://google.com",
                targetUri = Uri.parse("https://www.youtube.com/watch?v=123"),
                isDirectNavigation = true,
                hasUserGesture = true,
                isRedirect = false
            )
        )
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = "https://m.youtube.com/feed/subscriptions",
                targetUri = Uri.parse("https://www.youtube.com/watch?v=123"),
                isDirectNavigation = false,
                hasUserGesture = true,
                isRedirect = false
            )
        )
        // OAuth/SSO domains & paths stay inside browser
        assertFalse(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = "https://example.com/login",
                targetUri = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth"),
                isDirectNavigation = false,
                hasUserGesture = true,
                isRedirect = true
            )
        )
        // Cross-host user tap is eligible for App Link resolution
        assertTrue(
            GeckoSessionRegistry.shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = "https://google.com/search?q=yt",
                targetUri = Uri.parse("https://youtu.be/dQw4w9WgXcQ"),
                isDirectNavigation = false,
                hasUserGesture = true,
                isRedirect = false
            )
        )
    }

    @Test
    fun `GeckoSessionRegistry dispatchExternalCandidateForMode honors NEVER_OPEN for HTTP App Links and intent fallbacks`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appLinkCandidate = ExternalAppCandidate(
            uriString = "https://youtu.be/dQw4w9WgXcQ",
            kind = ExternalAppLinkKind.APP_LINK,
            displayTarget = "youtu.be",
            appLabel = "YouTube",
            packageName = "com.google.android.youtube",
            launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://youtu.be/dQw4w9WgXcQ")),
            fallbackUrl = "https://youtu.be/dQw4w9WgXcQ",
            marketFallbackPackage = null
        )
        var fallbackLoaded: String? = null
        val handledAppLink = GeckoSessionRegistry.dispatchExternalCandidateForMode(
            tabId = "t1",
            appContext = context,
            candidate = appLinkCandidate,
            isIncognito = false,
            mode = ExternalAppLinksMode.NEVER_OPEN,
            onStayInBrowser = {},
            onFallbackUrl = { fallbackLoaded = it },
            onError = {}
        )
        // NEVER_OPEN returns false so GeckoView loads the HTTPS App Link normally inside browser
        assertFalse(handledAppLink)
        assertNull(fallbackLoaded)

        val intentCandidate = ExternalAppCandidate(
            uriString = "intent://open#Intent;scheme=https;package=com.example.app;S.browser_fallback_url=https%3A%2F%2Fexample.com%2Fweb;end",
            kind = ExternalAppLinkKind.INTENT_URI,
            displayTarget = "https://example.com",
            appLabel = "Example",
            packageName = "com.example.app",
            launchIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com/web")),
            fallbackUrl = "https://example.com/web",
            marketFallbackPackage = "com.example.app"
        )
        val handledIntent = GeckoSessionRegistry.dispatchExternalCandidateForMode(
            tabId = "t1",
            appContext = context,
            candidate = intentCandidate,
            isIncognito = false,
            mode = ExternalAppLinksMode.NEVER_OPEN,
            onStayInBrowser = {},
            onFallbackUrl = { fallbackLoaded = it },
            onError = {}
        )
        assertTrue(handledIntent)
        assertEquals("https://example.com/web", fallbackLoaded)
    }
}
