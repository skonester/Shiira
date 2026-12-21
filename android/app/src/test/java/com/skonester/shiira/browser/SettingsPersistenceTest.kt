package com.skonester.shiira.browser

import android.content.Context
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.data.AccentPalette
import com.skonester.shiira.browser.data.AddressBarPosition
import com.skonester.shiira.browser.data.BrowserPreferences
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.data.ExternalAppLinksMode
import com.skonester.shiira.browser.data.GeckoEtpLevel
import com.skonester.shiira.browser.data.SafeBrowsingLevel
import com.skonester.shiira.browser.data.SearchBarPosition
import com.skonester.shiira.browser.data.SearchEngine
import com.skonester.shiira.browser.data.ThemeMode
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.data.ToolbarShortcut
import com.skonester.shiira.browser.ui.screens.BookmarkDropTarget
import com.skonester.shiira.browser.ui.screens.TabDropTarget
import com.skonester.shiira.browser.ui.screens.resolveBookmarkDropTarget
import com.skonester.shiira.browser.ui.screens.resolveTabDropTarget
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Verifies that every single field in [BrowserSettings] round-trips through [BrowserPreferences]
 * DataStore preferences without loss or silent fallback to defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsPersistenceTest {

    @Test
    fun `every field in BrowserSettings round-trips through DataStore preferences`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val browserPreferences = BrowserPreferences(context)

        assertEquals(SearchBarPosition.TOP, BrowserSettings().searchBarPosition)
        assertFalse(BrowserSettings().forceDarkWebsites)
        assertFalse(BrowserSettings().geckoHttpsOnlyMode)
        assertTrue(BrowserSettings().httpsFirstEnabled)
        assertFalse(BrowserSettings().clearDataOnExitEnabled)
        assertTrue(BrowserSettings().clearOnExitHistory)
        assertTrue(BrowserSettings().clearOnExitCookies)
        assertTrue(BrowserSettings().clearOnExitCache)
        assertFalse(BrowserSettings().clearOnExitTabs)
        assertTrue(BrowserSettings().webNotificationSoundEnabled)
        assertTrue(BrowserSettings().webNotificationVibrateEnabled)
        assertFalse(BrowserSettings().quietNotificationPrompts)
        assertTrue(BrowserSettings().updateNotificationsEnabled)
        assertTrue(BrowserSettings().incognitoHideNotificationContent)
        assertEquals(ExternalAppLinksMode.ALWAYS_ASK, BrowserSettings().externalAppLinksMode)

        val custom = BrowserSettings(
            geckoEtpLevel = GeckoEtpLevel.STRICT,
            geckoTotalCookieProtection = false,
            geckoHttpsOnlyMode = true,
            geckoResistFingerprinting = true,
            searchEngine = SearchEngine.DUCKDUCKGO,
            addressBarPosition = AddressBarPosition.BOTTOM,
            searchBarPosition = SearchBarPosition.BOTTOM,
            themeMode = ThemeMode.DARK,
            forceDarkWebsites = true,
            accentPalette = AccentPalette.RUSTVEIL,
            expressivePastelCards = false,
            compactDensity = true,
            deviceFormFactor = DeviceFormFactor.TABLET,
            followDeviceDpi = false,
            customDpi = 320,
            useDynamicColor = false,
            homepageEnabled = false,
            useCustomHomepage = true,
            customHomepageUrl = "https://bansify.com/start",
            toolbarShortcut = ToolbarShortcut.SHARE,
            openExternalLinksInNewTab = false,
            externalAppLinksMode = ExternalAppLinksMode.NEVER_OPEN,
            autoCloseTabsDays = 7,
            safeBrowsingLevel = SafeBrowsingLevel.ENHANCED,
            httpsFirstEnabled = false,
            doNotTrackEnabled = false,
            thirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_ALL,
            lockIncognitoOnLeave = true,
            saveBrowsingHistory = false,
            saveSearchHistory = false,
            clearDataOnExitEnabled = true,
            clearOnExitHistory = false,
            clearOnExitCookies = false,
            clearOnExitCache = false,
            clearOnExitTabs = true,
            saveFormDataEnabled = false,
            autofillAddressesEnabled = false,
            notificationsEnabled = false,
            downloadNotificationsEnabled = false,
            webNotificationSoundEnabled = false,
            webNotificationVibrateEnabled = false,
            quietNotificationPrompts = true,
            updateNotificationsEnabled = false,
            incognitoHideNotificationContent = false,
            javascriptEnabled = false,
            cookiesEnabled = false,
            popupsAllowed = true,
            defaultDesktopSite = true,
            mediaAutoplayEnabled = false,
            textZoomPercent = 135,
            forceEnableZoom = true,
            simplifiedViewEnabled = true,
            askWhereToSaveDownloads = true,
            sitePermissionPromptsEnabled = false,
            customSearchName = "Kagi",
            customSearchTemplate = "https://kagi.com/search?q=%s",
            developerModeUnlocked = false,
            developerOptionsEnabled = false,
            remoteDebuggingEnabled = true,
            soundEnabled = false,
            soundVolume = 0.65f,
            hapticEnabled = false,
            hapticIntensity = 0.45f,
            followSystemTouchSounds = true,
            soundInIncognito = true,
            soundClick = false,
            soundScroll = false,
            soundDialTick = false,
            soundTabEvents = false,
            soundBookmarkEvents = false,
            soundDownloadEvents = false,
            soundPullRefresh = false,
            soundPageLoaded = false,
            soundAccountUpdates = false,
            onboardingCompleted = true
        )

        val prefs = mutablePreferencesOf()
        browserPreferences.writeSettings(prefs, custom)
        val restored = browserPreferences.readSettings(prefs)

        assertEquals(custom, restored)
    }

    @Test
    fun `ExtensionManager defaults uBlock Origin on first install and respects manual removal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ExtensionManager.markUserRemovedDefaultUblock(context, false)
        ExtensionManager.initCachedCount(context)
        assertTrue(ExtensionManager.shouldSeedDefaultUblock(context))
        assertTrue(ExtensionManager.hasPendingDefaultExtensions(context))
        assertTrue(ExtensionManager.cachedExtensionCount.value >= 1)
        assertEquals(
            ExtensionManager.DefaultExtensionPhase.PENDING,
            ExtensionManager.defaultExtensionStatuses.value[ExtensionManager.UBLOCK_ORIGIN_ID]?.phase
        )

        ExtensionManager.markUserRemovedDefaultUblock(context, true)
        assertFalse(ExtensionManager.shouldSeedDefaultUblock(context))
        assertFalse(ExtensionManager.hasPendingDefaultExtensions(context))
        assertEquals(
            ExtensionManager.DefaultExtensionPhase.REMOVED_BY_USER,
            ExtensionManager.defaultExtensionStatuses.value[ExtensionManager.UBLOCK_ORIGIN_ID]?.phase
        )
    }

    @Test
    fun `resolveBookmarkDropTarget resolves folder header and bookmark drop zones accurately`() {
        val bookmarkBounds = mapOf(
            1L to Rect(0f, 100f, 300f, 180f),
            2L to Rect(0f, 200f, 300f, 280f)
        )
        val folderBounds = mapOf(
            "Work" to Rect(0f, 300f, 300f, 380f)
        )
        val rootDropBounds = Rect(0f, 0f, 300f, 80f)

        // Dropping bookmark 1 onto bookmark 2 creates a folder with bookmark 2
        assertEquals(
            BookmarkDropTarget.OntoBookmark(2L),
            resolveBookmarkDropTarget(
                draggedBookmarkId = 1L,
                draggedCurrentFolder = "Mobile bookmarks",
                pointerInRoot = Offset(150f, 240f),
                rootDropBounds = rootDropBounds,
                folderBounds = folderBounds,
                bookmarkBounds = bookmarkBounds
            )
        )

        // Dropping bookmark 1 onto itself returns null
        assertNull(
            resolveBookmarkDropTarget(
                draggedBookmarkId = 1L,
                draggedCurrentFolder = "Mobile bookmarks",
                pointerInRoot = Offset(150f, 140f),
                rootDropBounds = rootDropBounds,
                folderBounds = folderBounds,
                bookmarkBounds = bookmarkBounds
            )
        )

        // Dropping bookmark 1 onto "Work" folder moves into "Work"
        assertEquals(
            BookmarkDropTarget.ExistingFolder("Work"),
            resolveBookmarkDropTarget(
                draggedBookmarkId = 1L,
                draggedCurrentFolder = "Mobile bookmarks",
                pointerInRoot = Offset(150f, 340f),
                rootDropBounds = rootDropBounds,
                folderBounds = folderBounds,
                bookmarkBounds = bookmarkBounds
            )
        )

        // Dropping onto root header when inside a subfolder moves up to root
        assertEquals(
            BookmarkDropTarget.MoveToRoot,
            resolveBookmarkDropTarget(
                draggedBookmarkId = 1L,
                draggedCurrentFolder = "Work",
                pointerInRoot = Offset(150f, 40f),
                rootDropBounds = rootDropBounds,
                folderBounds = folderBounds,
                bookmarkBounds = bookmarkBounds
            )
        )
    }

    @Test
    fun `resolveTabDropTarget resolves group creation group assignment and ungroup drop zones`() {
        val tab1 = BrowserTab(id = "t1", title = "Tab 1", url = "https://one.test")
        val tab2 = BrowserTab(id = "t2", title = "Tab 2", url = "https://two.test")
        val tab3 = BrowserTab(
            id = "t3",
            title = "Tab 3",
            url = "https://three.test",
            groupName = "Research",
            groupColor = 0xFF4285F4
        )
        val tabsById = mapOf("t1" to tab1, "t2" to tab2, "t3" to tab3)
        val tabBounds = mapOf(
            "t1" to Rect(0f, 100f, 150f, 280f),
            "t2" to Rect(160f, 100f, 310f, 280f),
            "t3" to Rect(0f, 300f, 150f, 480f)
        )
        val groupHeaderBounds = mapOf(
            "Research" to Rect(0f, 250f, 310f, 295f)
        )
        val ungroupDropBounds = Rect(0f, 20f, 310f, 80f)

        // Dragging ungrouped tab1 onto ungrouped tab2 creates a group with tab2
        assertEquals(
            TabDropTarget.CreateGroupWithTab("t2"),
            resolveTabDropTarget(
                draggedTab = tab1,
                pointerInRoot = Offset(220f, 180f),
                ungroupDropBounds = ungroupDropBounds,
                groupHeaderBounds = groupHeaderBounds,
                tabBounds = tabBounds,
                tabsById = tabsById
            )
        )

        // Dragging tab1 onto grouped tab3 adds to "Research" group
        assertEquals(
            TabDropTarget.AddToExistingGroup("Research", 0xFF4285F4),
            resolveTabDropTarget(
                draggedTab = tab1,
                pointerInRoot = Offset(80f, 380f),
                ungroupDropBounds = ungroupDropBounds,
                groupHeaderBounds = groupHeaderBounds,
                tabBounds = tabBounds,
                tabsById = tabsById
            )
        )

        // Dragging grouped tab3 onto ungroup banner removes from group
        assertEquals(
            TabDropTarget.RemoveFromGroup,
            resolveTabDropTarget(
                draggedTab = tab3,
                pointerInRoot = Offset(150f, 50f),
                ungroupDropBounds = ungroupDropBounds,
                groupHeaderBounds = groupHeaderBounds,
                tabBounds = tabBounds,
                tabsById = tabsById
            )
        )
    }
}
