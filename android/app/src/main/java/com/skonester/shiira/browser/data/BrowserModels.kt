package com.skonester.shiira.browser.data

import android.graphics.Bitmap
import java.util.UUID

enum class SearchEngine(
    val displayName: String,
    val domain: String,
    val queryUrlTemplate: String
) {
    GOOGLE("Google", "google.com", "https://www.google.com/search?q=%s"),
    DUCKDUCKGO("DuckDuckGo", "duckduckgo.com", "https://duckduckgo.com/?q=%s"),
    BING("Bing", "bing.com", "https://www.bing.com/search?q=%s"),
    YAHOO("Yahoo!", "search.yahoo.com", "https://search.yahoo.com/search?p=%s"),
    BRAVE("Brave Search", "search.brave.com", "https://search.brave.com/search?q=%s"),
    ECOSIA("Ecosia", "ecosia.org", "https://www.ecosia.org/search?q=%s"),
    SCIRA("Scira AI", "scira.ai", "https://scira.ai/?q=%s&group=web"),
    /** Searches with Brave until the user enters a working template. */
    CUSTOM("Custom", "", "https://search.brave.com/search?q=%s");

    companion object {
        /** The engines Shiira offers, in the desktop app's order. */
        val OFFERED: List<SearchEngine> = listOf(BRAVE, DUCKDUCKGO, SCIRA)

        /**
         * Reads a saved engine name. Engines Shiira no longer offers become Brave, like the
         * desktop's normalizeSearchEngine. A custom engine the user set up is kept.
         */
        fun fromSaved(name: String?): SearchEngine {
            val saved = entries.firstOrNull { it.name == name } ?: return BRAVE
            return if (saved in OFFERED || saved == CUSTOM) saved else BRAVE
        }
    }
}

/** Where Scira looks, matching the desktop's "Search in" list. */
enum class SciraScope(val label: String, val group: String) {
    WEB("Web", "web"),
    REDDIT("Reddit", "reddit"),
    X("X", "x"),
    PEOPLE("People", "people")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

/** Shiira has one browser style; older saved values (Bansify's EXPRESSIVE) load as SIMPLE. */
enum class BrowserThemeStyle(val displayName: String, val subtitle: String) {
    SIMPLE("Shiira Simple", "Refined modern minimal")
}

enum class AppFontStyle(
    val displayName: String,
    val realFontName: String,
    val subtitle: String,
    val tag: String? = null
) {
    SHIIRA_EXPRESSIVE(
        displayName = "Space Grotesk",
        realFontName = "Space Grotesk",
        subtitle = "Signature geometric default font",
        tag = "DEFAULT"
    ),
    SHIIRA_SIMPLE(
        displayName = "Shiira Simple",
        realFontName = "Inter & Plus Jakarta Sans",
        subtitle = "Clean crisp minimal UI font"
    ),
    OUTFIT(
        displayName = "Outfit",
        realFontName = "Outfit",
        subtitle = "Modern geometric rounded"
    ),
    DM_SANS(
        displayName = "DM Sans",
        realFontName = "DM Sans",
        subtitle = "Crisp minimalist editorial"
    ),
    MANROPE(
        displayName = "Manrope",
        realFontName = "Manrope",
        subtitle = "Balanced neo-grotesque"
    ),
    LORA(
        displayName = "Lora",
        realFontName = "Lora",
        subtitle = "Classic elegant serif"
    ),
    JETBRAINS_MONO(
        displayName = "JetBrains Mono",
        realFontName = "JetBrains Mono",
        subtitle = "Sharp developer monospace"
    )
}

/** The Shiira desktop themes. Colours live in ui/theme/ShiiraThemes.kt. */
enum class AccentPalette(val displayName: String, val subtitle: String) {
    SHIIRA_NIGHT("Shiira Night", "Cyan, violet & pink on midnight"),
    SHIIRA_PEARL("Shiira Pearl", "Black glass with warm amber"),
    SHIIRA_CLASSIC_DARK("Shiira Classic Dark", "Graphite with amber"),
    ABYSSAL_RED("Abyssal Red", "Near-black with deep red"),
    STEELHEART("Steelheart", "Black with blue steel"),
    RUSTVEIL("Rustveil", "Deep rust with muted copper"),
    SAKURA_SHADOW("Sakura Shadow", "Charcoal with cotton candy pink")
}

enum class DeviceFormFactor(val displayName: String, val subtitle: String) {
    AUTO("Auto", "Automatically detect Phone, Tablet, Desktop, or Android TV"),
    PHONE("Phone", "Compact single-column mobile layout"),
    TABLET("Tablet", "Wide layout with top tab strip"),
    DESKTOP("Desktop", "Desktop workspace with top tab strip and top toolbar"),
    ANDROID_TV("Android TV", "TV overscan-safe margins and remote-friendly targets")
}

enum class AddressBarPosition(val label: String, val description: String) {
    TOP("Top", "Show address bar at the top of the screen"),
    BOTTOM("Bottom", "Move address bar to the bottom for easier one-handed reach")
}

enum class SearchBarPosition(val label: String, val description: String) {
    TOP("Top", "Show search bar at the top of the New Tab page"),
    BOTTOM("Bottom", "Pin search bar at the bottom of the New Tab page")
}

enum class SafeBrowsingLevel(val label: String, val summary: String) {
    ENHANCED(
        "Enhanced protection",
        "Faster, proactive protection against dangerous websites, downloads, and extensions"
    ),
    STANDARD(
        "Standard protection",
        "Standard protection against websites, downloads, and extensions known to be dangerous"
    ),
    NONE(
        "No protection (not recommended)",
        "Does not protect you against dangerous websites, downloads, and extensions"
    )
}

enum class ThirdPartyCookiePolicy(val label: String, val summary: String) {
    ALLOW("Allow third-party cookies", "Sites can use cookies to improve your browsing experience"),
    BLOCK_INCOGNITO(
        "Block third-party cookies in Incognito",
        "Features on some sites may break in Incognito mode"
    ),
    BLOCK_ALL(
        "Block third-party cookies",
        "Sites can't use cookies that track you across the web"
    )
}

enum class ToolbarShortcut(val label: String) {
    NEW_TAB("New tab"),
    SHARE("Share"),
    BOOKMARK("Bookmark"),
    NONE("None")
}

enum class TimeRange(val label: String, val durationMillis: Long) {
    LAST_15_MIN("Last 15 minutes", 15L * 60L * 1000L),
    LAST_HOUR("Last hour", 60L * 60L * 1000L),
    LAST_24_HOURS("Last 24 hours", 24L * 60L * 60L * 1000L),
    LAST_7_DAYS("Last 7 days", 7L * 24L * 60L * 60L * 1000L),
    LAST_4_WEEKS("Last 4 weeks", 28L * 24L * 60L * 60L * 1000L),
    ALL_TIME("All time", Long.MAX_VALUE)
}

enum class UserAgentPreset {
    DEFAULT,
    CHROME_ANDROID,
    DESKTOP_CHROME,
    FIREFOX_ANDROID,
    DESKTOP_FIREFOX,
    CUSTOM
}

enum class GeckoEtpLevel(
    val label: String,
    val summary: String
) {
    STANDARD(
        "Standard (Balanced)",
        "Blocks social trackers, cross-site tracking cookies, cryptominers, and known fingerprinters"
    ),
    STRICT(
        "Strict (Maximum privacy)",
        "Aggressively blocks hidden trackers, fingerprinters, analytics beacons, and embedded third-party scripts"
    ),
    OFF(
        "Off",
        "Disables Gecko Enhanced Tracking Protection (use Firefox Extensions like uBlock Origin if desired)"
    )
}

enum class ExternalAppLinksMode(
    val label: String,
    val summary: String
) {
    ALWAYS_OPEN(
        "Always open links",
        "Automatically hand off external app links to installed apps"
    ),
    ALWAYS_ASK(
        "Always ask",
        "Ask before leaving Shiira to open another app"
    ),
    NEVER_OPEN(
        "Never open links",
        "Ignore external app prompts and keep links inside the browser"
    )
}

data class BrowserSettings(
    val geckoEtpLevel: GeckoEtpLevel = GeckoEtpLevel.STANDARD,
    val geckoTotalCookieProtection: Boolean = true,
    val geckoHttpsOnlyMode: Boolean = false,
    val geckoResistFingerprinting: Boolean = false,
    val searchEngine: SearchEngine = SearchEngine.BRAVE,
    val sciraScope: SciraScope = SciraScope.WEB,
    val searchSuggestionsEnabled: Boolean = true,
    val addressBarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val homeToolbarPosition: AddressBarPosition = AddressBarPosition.TOP,
    val searchBarPosition: SearchBarPosition = SearchBarPosition.TOP,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val forceDarkWebsites: Boolean = false,
    val themeStyle: BrowserThemeStyle = BrowserThemeStyle.SIMPLE,
    val appFontStyle: AppFontStyle = AppFontStyle.SHIIRA_EXPRESSIVE,
    val accentPalette: AccentPalette = AccentPalette.SHIIRA_NIGHT,
    val expressivePastelCards: Boolean = true,
    val compactDensity: Boolean = false,
    val deviceFormFactor: DeviceFormFactor = DeviceFormFactor.AUTO,
    val followDeviceDpi: Boolean = true,
    val customDpi: Int = 0,
    val useDynamicColor: Boolean = false, // Shiira: themes come from the desktop app, not the wallpaper
    val homepageEnabled: Boolean = true,
    val useCustomHomepage: Boolean = false,
    val customHomepageUrl: String = "https://www.google.com",
    val toolbarShortcut: ToolbarShortcut = ToolbarShortcut.NEW_TAB,
    val openExternalLinksInNewTab: Boolean = true,
    val externalAppLinksMode: ExternalAppLinksMode = ExternalAppLinksMode.ALWAYS_ASK,
    val autoCloseTabsDays: Int = 0,
    val safeBrowsingLevel: SafeBrowsingLevel = SafeBrowsingLevel.STANDARD,
    val httpsFirstEnabled: Boolean = true,
    val doNotTrackEnabled: Boolean = true,
    val thirdPartyCookiePolicy: ThirdPartyCookiePolicy = ThirdPartyCookiePolicy.BLOCK_INCOGNITO,
    val lockIncognitoOnLeave: Boolean = false,
    val saveBrowsingHistory: Boolean = true,
    val saveSearchHistory: Boolean = true,
    val clearDataOnExitEnabled: Boolean = false,
    val clearOnExitHistory: Boolean = true,
    val clearOnExitCookies: Boolean = true,
    val clearOnExitCache: Boolean = true,
    val clearOnExitTabs: Boolean = false,
    val saveFormDataEnabled: Boolean = true,
    /** Part C1: Silent auto-save without prompt. Default OFF everywhere, never prompted in onboarding. */
    val autoSavePasswords: Boolean = false,
    /** Part C2: Origins where the user explicitly chose "Never" when asked to save a login. */
    val neverSavePasswordOrigins: Set<String> = emptySet(),
    /** Built-in Shiira passkey vault bridge inside GeckoView tabs (works on Android 8–16+). */
    val builtInPasskeysEnabled: Boolean = true,
    val autofillAddressesEnabled: Boolean = true,
    val notificationsEnabled: Boolean = true,
    val downloadNotificationsEnabled: Boolean = true,
    val webNotificationSoundEnabled: Boolean = true,
    val webNotificationVibrateEnabled: Boolean = true,
    val quietNotificationPrompts: Boolean = false,
    val updateNotificationsEnabled: Boolean = true,
    val backgroundReportChecksEnabled: Boolean = false,
    val incognitoHideNotificationContent: Boolean = true,
    val javascriptEnabled: Boolean = true,
    val cookiesEnabled: Boolean = true,
    val popupsAllowed: Boolean = false,
    val defaultDesktopSite: Boolean = false,
    val mediaAutoplayEnabled: Boolean = true,
    val textZoomPercent: Int = 100,
    val forceEnableZoom: Boolean = false,
    val simplifiedViewEnabled: Boolean = false,
    val askWhereToSaveDownloads: Boolean = false,
    /** Home Page / New Tab Page section visibility switches. */
    val showNtpShortcuts: Boolean = true,
    val showNtpBookmarks: Boolean = false,
    val showNtpShiiraServices: Boolean = false, // Shiira: Bansify services dock removed
    val showNtpDiscover: Boolean = false,
    /** Background audio playback & Picture-in-Picture (PiP) media controls. */
    val backgroundMediaPlaybackEnabled: Boolean = true,
    val pipVideoEnabled: Boolean = true,
    /** Ask the user before a site gets camera, microphone or location. */
    val sitePermissionPromptsEnabled: Boolean = true,
    /** Name shown for a user-supplied search engine. */
    val customSearchName: String = "",
    /** Query template for the custom engine; %s is replaced with the query. */
    val customSearchTemplate: String = "",
    /** Developer Mode state persisted in DataStore. Off by default; unlocked via 7-tap About. */
    val developerModeUnlocked: Boolean = false,
    val developerOptionsEnabled: Boolean = false,
    val showDeveloperToolsInMenu: Boolean = false,
    val remoteDebuggingEnabled: Boolean = false,
    /** Sound & Haptics engine controls persisted in DataStore. */
    val soundEnabled: Boolean = false,
    val soundVolume: Float = 0.1f,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.8f,
    val followSystemTouchSounds: Boolean = false,
    val soundInIncognito: Boolean = false,
    val soundClick: Boolean = true,
    val soundScroll: Boolean = true,
    val soundDialTick: Boolean = true,
    val soundTabEvents: Boolean = true,
    val soundBookmarkEvents: Boolean = true,
    val soundDownloadEvents: Boolean = true,
    val soundPullRefresh: Boolean = true,
    val soundPageLoaded: Boolean = true,
    val soundAccountUpdates: Boolean = true,
    /** Android TV Mode & Virtual Pointer settings persisted in DataStore. */
    val tvPointerEnabled: Boolean = true,
    val tvAutoPausePointerOnKeyboard: Boolean = true,
    val tvPointerSpeed: Float = 1.0f,
    val tvPointerAcceleration: Boolean = true,
    val tvPointerSize: TvPointerSize = TvPointerSize.MEDIUM,
    val tvPointerStyle: TvPointerStyle = TvPointerStyle.ARROW,
    val tvPointerColor: TvPointerColor = TvPointerColor.INDIGO,
    val tvEdgeScrollSpeed: Float = 1.0f,
    val tvPointerAutoHideSec: Int = 8,
    val tvOverscanMarginDp: Int = 0,
    val tvShowQuickBar: Boolean = true,
    val tvForceDesktopSite: Boolean = true,
    val onboardingCompleted: Boolean = false
) {
    /** Template to use for searches: the custom one when selected and valid, else the engine's. */
    val effectiveSearchTemplate: String
        get() = if (searchEngine == SearchEngine.CUSTOM &&
            customSearchTemplate.contains("%s")
        ) {
            customSearchTemplate
        } else if (searchEngine == SearchEngine.SCIRA) {
            "https://scira.ai/?q=%s&group=${sciraScope.group}"
        } else {
            searchEngine.queryUrlTemplate
        }

    val isRemoteDebuggingActive: Boolean
        get() = developerModeUnlocked && developerOptionsEnabled && remoteDebuggingEnabled
}

data class BrowserTab(
    val id: String = UUID.randomUUID().toString(),
    val url: String = NEW_TAB_URL,
    val title: String = "New tab",
    val isIncognito: Boolean = false,
    val isDesktopSite: Boolean = false,
    val openerTabId: String? = null,
    val userAgentPreset: UserAgentPreset = UserAgentPreset.DEFAULT,
    val customUserAgent: String = "",
    val groupName: String? = null,
    val groupColor: Long? = null,
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isSecure: Boolean = false,
    val favicon: Bitmap? = null,
    val thumbnail: Bitmap? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val lastAccessedAt: Long = System.currentTimeMillis()
) {
    val isNewTab: Boolean
        get() = url.isBlank() || url == NEW_TAB_URL

    companion object {
        const val NEW_TAB_URL = "shiira://newtab"
    }
}

data class InAppDocumentItem(
    val title: String,
    val localPath: String,
    val mimeType: String,
    val sourceUrl: String = ""
) {
    val isPdf: Boolean
        get() = mimeType.equals("application/pdf", ignoreCase = true) ||
            localPath.endsWith(".pdf", ignoreCase = true) ||
            title.endsWith(".pdf", ignoreCase = true)
}

data class ClosedTab(
    val title: String,
    val url: String,
    val closedAt: Long = System.currentTimeMillis()
)

data class ReadingModeContent(
    val title: String,
    val domain: String,
    val url: String,
    val paragraphs: List<String>
)

/**
 * Ephemeral in-memory prompt state when a login form or fetch/XHR with a password field is detected.
 * Plaintext password is only kept while the bottom sheet is open and encrypted via AES-GCM on save.
 */
data class PendingPasswordCapture(
    val origin: String,
    val username: String,
    val plainPassword: String,
    val existingCredentialId: Long? = null,
    val isNewPasswordField: Boolean = false
) {
    val isUpdate: Boolean
        get() = existingCredentialId != null
}

/**
 * Parsed Web App Manifest + page metadata for the "Add to Home screen" (honest PWA-lite) flow.
 */
data class WebAppManifestInfo(
    val name: String,
    val shortName: String,
    val startUrl: String,
    val iconUrl: String? = null,
    val iconBitmap: Bitmap? = null,
    val themeColor: String? = null,
    val hasManifest: Boolean = false
)

enum class SettingsSubScreen(val title: String) {
    MAIN("Settings"),
    SHIIRA_ACCOUNT("Devices"),
    SHIIRA_SERVICES("Devices"),
    EXTENSIONS("Extensions"),
    DEVICE_DISPLAY("Device & display"),
    TV_SETTINGS("Android TV & remote"),
    SEARCH_ENGINE("Search engine"),
    ADDRESS_BAR("Address bar"),
    PRIVACY_SECURITY("Privacy and security"),
    SAFE_BROWSING("Safe Browsing"),
    BLOCKING_PERMISSIONS("Ad blocking and permissions"),
    THIRD_PARTY_COOKIES("Third-party cookies"),
    SAFETY_CHECK("Safety check"),
    DEFAULT_BROWSER("Default browser"),
    AUTOFILL("Autofill and passwords"),
    TABS("Tabs and tab groups"),
    SPACES("Spaces and sidebar"),
    LINK_ROUTING("Link Routing"),
    BOOSTS("Boosts"),
    HOMEPAGE("Homepage"),
    NOTIFICATIONS("Notifications"),
    APPEARANCE("Appearance"),
    SOUND_VIBRATION("Sound & vibration"),
    TOOLBAR_SHORTCUT("Toolbar shortcut"),
    THEME("Theme"),
    ACCESSIBILITY("Accessibility"),
    SITE_SETTINGS("Site settings"),
    DOWNLOADS_SETTINGS("Downloads"),
    HELP_SUPPORT("Help & support"),
    FEEDBACK("Send feedback"),
    BUG_REPORT("Report bug & contribute"),
    MY_REPORTS("My reports"),
    COMMUNITY_CREDITS("Creator & Community"),
    ABOUT("About Shiira"),
    LICENSES("Licenses"),
    DEVELOPER_OPTIONS("Developer options"),
    DEV_REMOTE_DEBUGGING("Remote debugging"),
    DEV_JS_CONSOLE("JavaScript console"),
    DEV_PAGE_SOURCE("Page source"),
    DEV_DEVICE_INFO("Device and engine info"),
    DEV_USER_AGENT("User agent"),
    DEV_SITE_DATA("Site data"),
    DEV_ERROR_LOG("Website error log"),
    APP_CRASH_LOGS("Crash logs & diagnostics")
}

enum class ServiceId(val title: String, val url: String) {
    MAIL("Mail", "https://mail.bansify.com/?embed=1"),
    ACCOUNTS("Accounts", "https://accounts.bansify.com/?embed=1"),
    DRIVE("Drive", "https://drive.bansify.com/?embed=1"),
    NOTES("Notes", "https://notes.bansify.com/?embed=1"),
    PAY("Pay", "https://pay.bansify.com/?embed=1")
}

sealed interface BrowserOverlay {
    data object None : BrowserOverlay
    data class TabSwitcher(val showIncognito: Boolean = false) : BrowserOverlay
    /** As a command bar it starts empty and opens pages in a new tab, like Ctrl+T on the desktop. */
    data class Omnibox(val initialQuery: String = "", val asCommandBar: Boolean = false) : BrowserOverlay
    data object Bookmarks : BrowserOverlay
    data object ReadingList : BrowserOverlay
    data object History : BrowserOverlay
    data object Downloads : BrowserOverlay
    data object RecentTabs : BrowserOverlay
    data object DeleteBrowsingData : BrowserOverlay
    data class Settings(
        val subScreen: SettingsSubScreen = SettingsSubScreen.MAIN,
        val closeOnBack: Boolean = false
    ) : BrowserOverlay
    data class Service(val id: ServiceId) : BrowserOverlay
    data class BrowserAlerts(val focusReleaseTag: String? = null) : BrowserOverlay
    /** Spaces, favorites, pinned tabs and Today tabs. Drawn by ArcSidebarHost over the page. */
    data object Sidebar : BrowserOverlay
    data object Archive : BrowserOverlay
    data object Notes : BrowserOverlay
}

data class FindInPageState(
    val isActive: Boolean = false,
    val query: String = "",
    val activeMatchOrdinal: Int = 0,
    val numberOfMatches: Int = 0
)

data class SnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val durationLong: Boolean = false,
    val onAction: (() -> Unit)? = null,
    val onDismiss: (() -> Unit)? = null
)
