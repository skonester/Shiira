package com.skonester.shiira.browser.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.browserDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "shiira_browser_settings"
)

class BrowserPreferences(private val context: Context) {

    private val bootCache by lazy {
        context.getSharedPreferences("shiira_boot_cache", Context.MODE_PRIVATE)
    }

    fun isOnboardingCompletedFast(): Boolean? = runCatching {
        if (bootCache.contains("onboarding_completed")) {
            bootCache.getBoolean("onboarding_completed", false)
        } else {
            null
        }
    }.getOrNull()

    fun cacheOnboardingCompleted(completed: Boolean) {
        runCatching {
            bootCache.edit().putBoolean("onboarding_completed", completed).apply()
        }
    }

    fun getPendingAuthTabId(): String? = runCatching {
        bootCache.getString("pending_auth_tab_id", null)?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun setPendingAuthTabId(tabId: String?) {
        runCatching {
            val editor = bootCache.edit()
            if (tabId.isNullOrBlank()) {
                editor.remove("pending_auth_tab_id")
            } else {
                editor.putString("pending_auth_tab_id", tabId)
            }
            editor.apply()
        }
    }

    fun cacheFastBootSettings(settings: BrowserSettings) {
        runCatching {
            bootCache.edit()
                .putBoolean("fast_boot_v2_complete", true)
                .putBoolean("onboarding_completed", settings.onboardingCompleted)
                .putString("gecko_etp_level", settings.geckoEtpLevel.name)
                .putBoolean("gecko_total_cookie_protection", settings.geckoTotalCookieProtection)
                .putBoolean("gecko_https_only_mode", settings.geckoHttpsOnlyMode)
                .putBoolean("gecko_resist_fingerprinting", settings.geckoResistFingerprinting)
                .putString("theme_mode", settings.themeMode.name)
                .putBoolean("force_dark_websites", settings.forceDarkWebsites)
                .putString("theme_style", settings.themeStyle.name)
                .putString("app_font_style", settings.appFontStyle.name)
                .putString("accent_palette", settings.accentPalette.name)
                .putString("device_form_factor", settings.deviceFormFactor.name)
                .putBoolean("follow_device_dpi", settings.followDeviceDpi)
                .putInt("custom_dpi", settings.customDpi)
                .putBoolean("use_dynamic_color", settings.useDynamicColor)
                .putString("address_bar_position", settings.addressBarPosition.name)
                .putString("home_toolbar_position", settings.homeToolbarPosition.name)
                .putString("search_bar_position", settings.searchBarPosition.name)
                .putBoolean("homepage_enabled", settings.homepageEnabled)
                .putBoolean("use_custom_homepage", settings.useCustomHomepage)
                .putString("custom_homepage_url", settings.customHomepageUrl)
                .putString("toolbar_shortcut", settings.toolbarShortcut.name)
                .putBoolean("open_external_new_tab", settings.openExternalLinksInNewTab)
                .putString("external_app_links_mode", settings.externalAppLinksMode.name)
                .putInt("auto_close_tabs_days", settings.autoCloseTabsDays)
                .putBoolean("expressive_pastel_cards", settings.expressivePastelCards)
                .putBoolean("compact_density", settings.compactDensity)
                .putBoolean("show_ntp_shortcuts", settings.showNtpShortcuts)
                .putBoolean("show_ntp_bookmarks", settings.showNtpBookmarks)
                .putBoolean("show_ntp_shiira_services", settings.showNtpShiiraServices)
                .putBoolean("show_ntp_discover", settings.showNtpDiscover)
                .putBoolean("ntp_defaults_v2_migrated", true)
                .putString("search_engine", settings.searchEngine.name)
                .putString("scira_scope", settings.sciraScope.name)
                .putBoolean("search_suggestions_enabled", settings.searchSuggestionsEnabled)
                .putString("custom_search_name", settings.customSearchName)
                .putString("custom_search_template", settings.customSearchTemplate)
                .putString("safe_browsing", settings.safeBrowsingLevel.name)
                .putBoolean("https_first", settings.httpsFirstEnabled)
                .putBoolean("do_not_track", settings.doNotTrackEnabled)
                .putString("third_party_cookies", settings.thirdPartyCookiePolicy.name)
                .putBoolean("lock_incognito_on_leave", settings.lockIncognitoOnLeave)
                .putBoolean("save_browsing_history", settings.saveBrowsingHistory)
                .putBoolean("save_search_history", settings.saveSearchHistory)
                .putBoolean("clear_data_on_exit_enabled", settings.clearDataOnExitEnabled)
                .putBoolean("clear_on_exit_history", settings.clearOnExitHistory)
                .putBoolean("clear_on_exit_cookies", settings.clearOnExitCookies)
                .putBoolean("clear_on_exit_cache", settings.clearOnExitCache)
                .putBoolean("clear_on_exit_tabs", settings.clearOnExitTabs)
                .putBoolean("save_form_data", settings.saveFormDataEnabled)
                .putBoolean("auto_save_passwords", settings.autoSavePasswords)
                .putString("never_save_origins", settings.neverSavePasswordOrigins.joinToString("\n"))
                .putBoolean("built_in_passkeys_enabled", settings.builtInPasskeysEnabled)
                .putBoolean("autofill_addresses", settings.autofillAddressesEnabled)
                .putBoolean("notifications_enabled", settings.notificationsEnabled)
                .putBoolean("download_notifications", settings.downloadNotificationsEnabled)
                .putBoolean("web_notification_sound", settings.webNotificationSoundEnabled)
                .putBoolean("web_notification_vibrate", settings.webNotificationVibrateEnabled)
                .putBoolean("quiet_notification_prompts", settings.quietNotificationPrompts)
                .putBoolean("update_notifications_enabled", settings.updateNotificationsEnabled)
                .putBoolean("background_report_checks_enabled", settings.backgroundReportChecksEnabled)
                .putBoolean("incognito_hide_notif_content", settings.incognitoHideNotificationContent)
                .putBoolean("javascript_enabled", settings.javascriptEnabled)
                .putBoolean("cookies_enabled", settings.cookiesEnabled)
                .putBoolean("popups_allowed", settings.popupsAllowed)
                .putBoolean("site_permission_prompts", settings.sitePermissionPromptsEnabled)
                .putBoolean("default_desktop_site", settings.defaultDesktopSite)
                .putBoolean("media_autoplay", settings.mediaAutoplayEnabled)
                .putInt("text_zoom_percent", settings.textZoomPercent)
                .putBoolean("force_enable_zoom", settings.forceEnableZoom)
                .putBoolean("simplified_view", settings.simplifiedViewEnabled)
                .putBoolean("ask_where_to_save", settings.askWhereToSaveDownloads)
                .putBoolean("background_media_playback", settings.backgroundMediaPlaybackEnabled)
                .putBoolean("pip_video_enabled", settings.pipVideoEnabled)
                .putBoolean("developer_mode_unlocked", settings.developerModeUnlocked)
                .putBoolean("developer_options_enabled", settings.developerOptionsEnabled)
                .putBoolean("show_dev_tools_in_menu", settings.showDeveloperToolsInMenu)
                .putBoolean("remote_debugging_enabled", settings.remoteDebuggingEnabled)
                .apply()
        }
    }

    fun readFastBootSettings(): BrowserSettings = runCatching {
        val onboarding = runCatching { bootCache.getBoolean("onboarding_completed", false) }.getOrDefault(false)
        val geckoEtpLevel = runCatching { bootCache.getString("gecko_etp_level", null) }.getOrNull()
            ?.let { runCatching { GeckoEtpLevel.valueOf(it) }.getOrNull() }
            ?: GeckoEtpLevel.STANDARD
        val geckoTotalCookieProtection = runCatching { bootCache.getBoolean("gecko_total_cookie_protection", true) }.getOrDefault(true)
        val geckoHttpsOnlyMode = runCatching { bootCache.getBoolean("gecko_https_only_mode", false) }.getOrDefault(false)
        val geckoResistFingerprinting = runCatching { bootCache.getBoolean("gecko_resist_fingerprinting", false) }.getOrDefault(false)
        val themeMode = runCatching { bootCache.getString("theme_mode", null) }.getOrNull()
            ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.SYSTEM
        val forceDarkWebsites = runCatching { bootCache.getBoolean("force_dark_websites", false) }.getOrDefault(false)
        val rawAccentPalette = runCatching { bootCache.getString("accent_palette", null) }.getOrNull()
        val themeStyle = BrowserThemeStyle.SIMPLE // the only style Shiira ships
        val appFontStyle = runCatching { bootCache.getString("app_font_style", null) }.getOrNull()
            ?.let { runCatching { AppFontStyle.valueOf(it) }.getOrNull() }
            ?: AppFontStyle.SHIIRA_EXPRESSIVE
        val accentPalette = rawAccentPalette
            ?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() }
            ?: AccentPalette.SHIIRA_NIGHT
        val deviceFormFactor = runCatching { bootCache.getString("device_form_factor", null) }.getOrNull()
            ?.let { runCatching { DeviceFormFactor.valueOf(it) }.getOrNull() }
            ?: DeviceFormFactor.AUTO
        val followDeviceDpi = runCatching { bootCache.getBoolean("follow_device_dpi", true) }.getOrDefault(true)
        val customDpi = runCatching { bootCache.getInt("custom_dpi", 0) }.getOrDefault(0)
        val useDynamicColor = runCatching { bootCache.getBoolean("use_dynamic_color", false) }.getOrDefault(false)
        val addressBarPos = runCatching { bootCache.getString("address_bar_position", null) }.getOrNull()
            ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
            ?: AddressBarPosition.TOP
        val homeToolbarPos = runCatching { bootCache.getString("home_toolbar_position", null) }.getOrNull()
            ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
            ?: AddressBarPosition.TOP
        val searchBarPos = runCatching { bootCache.getString("search_bar_position", null) }.getOrNull()
            ?.let { runCatching { SearchBarPosition.valueOf(it) }.getOrNull() }
            ?: SearchBarPosition.TOP
        val homepageEnabled = runCatching { bootCache.getBoolean("homepage_enabled", true) }.getOrDefault(true)
        val useCustomHomepage = runCatching { bootCache.getBoolean("use_custom_homepage", false) }.getOrDefault(false)
        val customHomepageUrl = runCatching { bootCache.getString("custom_homepage_url", null) }.getOrNull()
            ?: "https://www.google.com"
        val toolbarShortcut = runCatching { bootCache.getString("toolbar_shortcut", null) }.getOrNull()
            ?.let { runCatching { ToolbarShortcut.valueOf(it) }.getOrNull() }
            ?: ToolbarShortcut.NEW_TAB
        val openExternalLinksInNewTab = runCatching { bootCache.getBoolean("open_external_new_tab", true) }.getOrDefault(true)
        val externalAppLinksMode = runCatching { bootCache.getString("external_app_links_mode", null) }.getOrNull()
            ?.let { runCatching { ExternalAppLinksMode.valueOf(it) }.getOrNull() }
            ?: ExternalAppLinksMode.ALWAYS_ASK
        val autoCloseTabsDays = runCatching { bootCache.getInt("auto_close_tabs_days", 0) }.getOrDefault(0)
        val expressivePastel = runCatching { bootCache.getBoolean("expressive_pastel_cards", true) }.getOrDefault(true)
        val compact = runCatching { bootCache.getBoolean("compact_density", false) }.getOrDefault(false)
        val searchEngine = SearchEngine.fromSaved(
            runCatching { bootCache.getString("search_engine", null) }.getOrNull()
        )
        val sciraScope = runCatching { bootCache.getString("scira_scope", null) }.getOrNull()
            ?.let { runCatching { SciraScope.valueOf(it) }.getOrNull() }
            ?: SciraScope.WEB
        val searchSuggestionsEnabled = runCatching { bootCache.getBoolean("search_suggestions_enabled", true) }.getOrDefault(true)
        val customSearchName = runCatching { bootCache.getString("custom_search_name", null) }.getOrNull() ?: ""
        val customSearchTemplate = runCatching { bootCache.getString("custom_search_template", null) }.getOrNull() ?: ""
        val safeBrowsingLevel = runCatching { bootCache.getString("safe_browsing", null) }.getOrNull()
            ?.let { runCatching { SafeBrowsingLevel.valueOf(it) }.getOrNull() }
            ?: SafeBrowsingLevel.STANDARD
        val httpsFirstEnabled = runCatching { bootCache.getBoolean("https_first", true) }.getOrDefault(true)
        val doNotTrackEnabled = runCatching { bootCache.getBoolean("do_not_track", true) }.getOrDefault(true)
        val thirdPartyCookiePolicy = runCatching { bootCache.getString("third_party_cookies", null) }.getOrNull()
            ?.let { runCatching { ThirdPartyCookiePolicy.valueOf(it) }.getOrNull() }
            ?: ThirdPartyCookiePolicy.BLOCK_INCOGNITO
        val lockIncognitoOnLeave = runCatching { bootCache.getBoolean("lock_incognito_on_leave", false) }.getOrDefault(false)
        val saveBrowsingHistory = runCatching { bootCache.getBoolean("save_browsing_history", true) }.getOrDefault(true)
        val saveSearchHistory = runCatching { bootCache.getBoolean("save_search_history", true) }.getOrDefault(true)
        val ntpDefaultsV2Migrated = runCatching { bootCache.getBoolean("ntp_defaults_v2_migrated", false) }.getOrDefault(false)
        val showNtpShortcuts = runCatching { bootCache.getBoolean("show_ntp_shortcuts", true) }.getOrDefault(true)
        val showNtpBookmarks = if (ntpDefaultsV2Migrated) {
            runCatching { bootCache.getBoolean("show_ntp_bookmarks", false) }.getOrDefault(false)
        } else {
            false
        }
        val showNtpShiiraServices = runCatching { bootCache.getBoolean("show_ntp_shiira_services", true) }.getOrDefault(true)
        val showNtpDiscover = if (ntpDefaultsV2Migrated) {
            runCatching { bootCache.getBoolean("show_ntp_discover", false) }.getOrDefault(false)
        } else {
            false
        }
        val clearDataOnExitEnabled = runCatching { bootCache.getBoolean("clear_data_on_exit_enabled", false) }.getOrDefault(false)
        val clearOnExitHistory = runCatching { bootCache.getBoolean("clear_on_exit_history", true) }.getOrDefault(true)
        val clearOnExitCookies = runCatching { bootCache.getBoolean("clear_on_exit_cookies", true) }.getOrDefault(true)
        val clearOnExitCache = runCatching { bootCache.getBoolean("clear_on_exit_cache", true) }.getOrDefault(true)
        val clearOnExitTabs = runCatching { bootCache.getBoolean("clear_on_exit_tabs", false) }.getOrDefault(false)
        val saveFormDataEnabled = runCatching { bootCache.getBoolean("save_form_data", true) }.getOrDefault(true)
        val autoSavePasswords = runCatching { bootCache.getBoolean("auto_save_passwords", false) }.getOrDefault(false)
        val neverSavePasswordOrigins = runCatching { bootCache.getString("never_save_origins", null) }
            .getOrNull()
            ?.lineSequence()
            ?.map { it.trim().lowercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()
        val builtInPasskeysEnabled = runCatching { bootCache.getBoolean("built_in_passkeys_enabled", true) }.getOrDefault(true)
        val autofillAddressesEnabled = runCatching { bootCache.getBoolean("autofill_addresses", true) }.getOrDefault(true)
        val notificationsEnabled = runCatching { bootCache.getBoolean("notifications_enabled", true) }.getOrDefault(true)
        val downloadNotificationsEnabled = runCatching { bootCache.getBoolean("download_notifications", true) }.getOrDefault(true)
        val webNotificationSoundEnabled = runCatching { bootCache.getBoolean("web_notification_sound", true) }.getOrDefault(true)
        val webNotificationVibrateEnabled = runCatching { bootCache.getBoolean("web_notification_vibrate", true) }.getOrDefault(true)
        val quietNotificationPrompts = runCatching { bootCache.getBoolean("quiet_notification_prompts", false) }.getOrDefault(false)
        val updateNotificationsEnabled = runCatching { bootCache.getBoolean("update_notifications_enabled", true) }.getOrDefault(true)
        val backgroundReportChecksEnabled = runCatching { bootCache.getBoolean("background_report_checks_enabled", false) }.getOrDefault(false)
        val incognitoHideNotificationContent = runCatching { bootCache.getBoolean("incognito_hide_notif_content", true) }.getOrDefault(true)
        val javascriptEnabled = runCatching { bootCache.getBoolean("javascript_enabled", true) }.getOrDefault(true)
        val cookiesEnabled = runCatching { bootCache.getBoolean("cookies_enabled", true) }.getOrDefault(true)
        val popupsAllowed = runCatching { bootCache.getBoolean("popups_allowed", false) }.getOrDefault(false)
        val sitePermissionPromptsEnabled = runCatching { bootCache.getBoolean("site_permission_prompts", true) }.getOrDefault(true)
        val defaultDesktopSite = runCatching { bootCache.getBoolean("default_desktop_site", false) }.getOrDefault(false)
        val mediaAutoplayEnabled = runCatching { bootCache.getBoolean("media_autoplay", true) }.getOrDefault(true)
        val textZoomPercent = runCatching { bootCache.getInt("text_zoom_percent", 100) }.getOrDefault(100).coerceIn(50, 200)
        val forceEnableZoom = runCatching { bootCache.getBoolean("force_enable_zoom", false) }.getOrDefault(false)
        val simplifiedViewEnabled = runCatching { bootCache.getBoolean("simplified_view", false) }.getOrDefault(false)
        val askWhereToSaveDownloads = runCatching { bootCache.getBoolean("ask_where_to_save", false) }.getOrDefault(false)
        val backgroundMediaPlaybackEnabled = runCatching { bootCache.getBoolean("background_media_playback", true) }.getOrDefault(true)
        val pipVideoEnabled = runCatching { bootCache.getBoolean("pip_video_enabled", true) }.getOrDefault(true)
        val developerModeUnlocked = runCatching { bootCache.getBoolean("developer_mode_unlocked", false) }.getOrDefault(false)
        val developerOptionsEnabled = runCatching { bootCache.getBoolean("developer_options_enabled", false) }.getOrDefault(false)
        val showDeveloperToolsInMenu = runCatching { bootCache.getBoolean("show_dev_tools_in_menu", false) }.getOrDefault(false)
        val remoteDebuggingEnabled = runCatching { bootCache.getBoolean("remote_debugging_enabled", false) }.getOrDefault(false)

        BrowserSettings(
            geckoEtpLevel = geckoEtpLevel,
            geckoTotalCookieProtection = geckoTotalCookieProtection,
            geckoHttpsOnlyMode = geckoHttpsOnlyMode,
            geckoResistFingerprinting = geckoResistFingerprinting,
            onboardingCompleted = onboarding,
            themeMode = themeMode,
            forceDarkWebsites = forceDarkWebsites,
            themeStyle = themeStyle,
            appFontStyle = appFontStyle,
            accentPalette = accentPalette,
            deviceFormFactor = deviceFormFactor,
            followDeviceDpi = followDeviceDpi,
            customDpi = customDpi,
            useDynamicColor = useDynamicColor,
            addressBarPosition = addressBarPos,
            homeToolbarPosition = homeToolbarPos,
            searchBarPosition = searchBarPos,
            homepageEnabled = homepageEnabled,
            useCustomHomepage = useCustomHomepage,
            customHomepageUrl = customHomepageUrl,
            toolbarShortcut = toolbarShortcut,
            openExternalLinksInNewTab = openExternalLinksInNewTab,
            externalAppLinksMode = externalAppLinksMode,
            autoCloseTabsDays = autoCloseTabsDays,
            expressivePastelCards = expressivePastel,
            compactDensity = compact,
            searchEngine = searchEngine,
            sciraScope = sciraScope,
            searchSuggestionsEnabled = searchSuggestionsEnabled,
            customSearchName = customSearchName,
            customSearchTemplate = customSearchTemplate,
            safeBrowsingLevel = safeBrowsingLevel,
            httpsFirstEnabled = httpsFirstEnabled,
            doNotTrackEnabled = doNotTrackEnabled,
            thirdPartyCookiePolicy = thirdPartyCookiePolicy,
            lockIncognitoOnLeave = lockIncognitoOnLeave,
            showNtpShortcuts = showNtpShortcuts,
            showNtpBookmarks = showNtpBookmarks,
            showNtpShiiraServices = showNtpShiiraServices,
            showNtpDiscover = showNtpDiscover,
            saveBrowsingHistory = saveBrowsingHistory,
            saveSearchHistory = saveSearchHistory,
            clearDataOnExitEnabled = clearDataOnExitEnabled,
            clearOnExitHistory = clearOnExitHistory,
            clearOnExitCookies = clearOnExitCookies,
            clearOnExitCache = clearOnExitCache,
            clearOnExitTabs = clearOnExitTabs,
            saveFormDataEnabled = saveFormDataEnabled,
            autoSavePasswords = autoSavePasswords,
            neverSavePasswordOrigins = neverSavePasswordOrigins,
            builtInPasskeysEnabled = builtInPasskeysEnabled,
            autofillAddressesEnabled = autofillAddressesEnabled,
            notificationsEnabled = notificationsEnabled,
            downloadNotificationsEnabled = downloadNotificationsEnabled,
            webNotificationSoundEnabled = webNotificationSoundEnabled,
            webNotificationVibrateEnabled = webNotificationVibrateEnabled,
            quietNotificationPrompts = quietNotificationPrompts,
            updateNotificationsEnabled = updateNotificationsEnabled,
            backgroundReportChecksEnabled = backgroundReportChecksEnabled,
            incognitoHideNotificationContent = incognitoHideNotificationContent,
            javascriptEnabled = javascriptEnabled,
            cookiesEnabled = cookiesEnabled,
            popupsAllowed = popupsAllowed,
            sitePermissionPromptsEnabled = sitePermissionPromptsEnabled,
            defaultDesktopSite = defaultDesktopSite,
            mediaAutoplayEnabled = mediaAutoplayEnabled,
            textZoomPercent = textZoomPercent,
            forceEnableZoom = forceEnableZoom,
            simplifiedViewEnabled = simplifiedViewEnabled,
            askWhereToSaveDownloads = askWhereToSaveDownloads,
            backgroundMediaPlaybackEnabled = backgroundMediaPlaybackEnabled,
            pipVideoEnabled = pipVideoEnabled,
            developerModeUnlocked = developerModeUnlocked,
            developerOptionsEnabled = developerOptionsEnabled,
            showDeveloperToolsInMenu = showDeveloperToolsInMenu,
            remoteDebuggingEnabled = remoteDebuggingEnabled
        )
    }.getOrDefault(BrowserSettings())

    private object Keys {
        val GECKO_ETP_LEVEL = stringPreferencesKey("gecko_etp_level")
        val GECKO_TOTAL_COOKIE_PROTECTION = booleanPreferencesKey("gecko_total_cookie_protection")
        val GECKO_HTTPS_ONLY_MODE = booleanPreferencesKey("gecko_https_only_mode")
        val GECKO_RESIST_FINGERPRINTING = booleanPreferencesKey("gecko_resist_fingerprinting")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val SCIRA_SCOPE = stringPreferencesKey("scira_scope")
        val SEARCH_SUGGESTIONS_ENABLED = booleanPreferencesKey("search_suggestions_enabled")
        val ADDRESS_BAR_POSITION = stringPreferencesKey("address_bar_position")
        val HOME_TOOLBAR_POSITION = stringPreferencesKey("home_toolbar_position")
        val SEARCH_BAR_POSITION = stringPreferencesKey("search_bar_position")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val FORCE_DARK_WEBSITES = booleanPreferencesKey("force_dark_websites")
        val THEME_STYLE = stringPreferencesKey("theme_style")
        val APP_FONT_STYLE = stringPreferencesKey("app_font_style")
        val ACCENT_PALETTE = stringPreferencesKey("accent_palette")
        val EXPRESSIVE_PASTEL_CARDS = booleanPreferencesKey("expressive_pastel_cards")
        val COMPACT_DENSITY = booleanPreferencesKey("compact_density")
        val DEVICE_FORM_FACTOR = stringPreferencesKey("device_form_factor")
        val FOLLOW_DEVICE_DPI = booleanPreferencesKey("follow_device_dpi")
        val CUSTOM_DPI = intPreferencesKey("custom_dpi")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val HOMEPAGE_ENABLED = booleanPreferencesKey("homepage_enabled")
        val USE_CUSTOM_HOMEPAGE = booleanPreferencesKey("use_custom_homepage")
        val CUSTOM_HOMEPAGE_URL = stringPreferencesKey("custom_homepage_url")
        val TOOLBAR_SHORTCUT = stringPreferencesKey("toolbar_shortcut")
        val OPEN_EXTERNAL_NEW_TAB = booleanPreferencesKey("open_external_new_tab")
        val EXTERNAL_APP_LINKS_MODE = stringPreferencesKey("external_app_links_mode")
        val AUTO_CLOSE_TABS_DAYS = intPreferencesKey("auto_close_tabs_days")
        val SAFE_BROWSING = stringPreferencesKey("safe_browsing")
        val HTTPS_FIRST = booleanPreferencesKey("https_first")
        val DO_NOT_TRACK = booleanPreferencesKey("do_not_track")
        val THIRD_PARTY_COOKIES = stringPreferencesKey("third_party_cookies")
        val LOCK_INCOGNITO_ON_LEAVE = booleanPreferencesKey("lock_incognito_on_leave")
        val SAVE_BROWSING_HISTORY = booleanPreferencesKey("save_browsing_history")
        val SAVE_SEARCH_HISTORY = booleanPreferencesKey("save_search_history")
        val CLEAR_DATA_ON_EXIT_ENABLED = booleanPreferencesKey("clear_data_on_exit_enabled")
        val CLEAR_ON_EXIT_HISTORY = booleanPreferencesKey("clear_on_exit_history")
        val CLEAR_ON_EXIT_COOKIES = booleanPreferencesKey("clear_on_exit_cookies")
        val CLEAR_ON_EXIT_CACHE = booleanPreferencesKey("clear_on_exit_cache")
        val CLEAR_ON_EXIT_TABS = booleanPreferencesKey("clear_on_exit_tabs")
        val SAVE_FORM_DATA = booleanPreferencesKey("save_form_data")
        val AUTO_SAVE_PASSWORDS = booleanPreferencesKey("auto_save_passwords")
        val BUILT_IN_PASSKEYS_ENABLED = booleanPreferencesKey("built_in_passkeys_enabled")
        val NEVER_SAVE_ORIGINS = stringPreferencesKey("never_save_origins")
        val AUTOFILL_ADDRESSES = booleanPreferencesKey("autofill_addresses")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val DOWNLOAD_NOTIFICATIONS = booleanPreferencesKey("download_notifications")
        val WEB_NOTIFICATION_SOUND = booleanPreferencesKey("web_notification_sound")
        val WEB_NOTIFICATION_VIBRATE = booleanPreferencesKey("web_notification_vibrate")
        val QUIET_NOTIFICATION_PROMPTS = booleanPreferencesKey("quiet_notification_prompts")
        val UPDATE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("update_notifications_enabled")
        val BACKGROUND_REPORT_CHECKS_ENABLED = booleanPreferencesKey("background_report_checks_enabled")
        val INCOGNITO_HIDE_NOTIF_CONTENT = booleanPreferencesKey("incognito_hide_notif_content")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val COOKIES_ENABLED = booleanPreferencesKey("cookies_enabled")
        val POPUPS_ALLOWED = booleanPreferencesKey("popups_allowed")
        val SITE_PERMISSION_PROMPTS = booleanPreferencesKey("site_permission_prompts")
        val CUSTOM_SEARCH_NAME = stringPreferencesKey("custom_search_name")
        val CUSTOM_SEARCH_TEMPLATE = stringPreferencesKey("custom_search_template")
        val DEFAULT_DESKTOP_SITE = booleanPreferencesKey("default_desktop_site")
        val MEDIA_AUTOPLAY = booleanPreferencesKey("media_autoplay")
        val TEXT_ZOOM_PERCENT = intPreferencesKey("text_zoom_percent")
        val FORCE_ENABLE_ZOOM = booleanPreferencesKey("force_enable_zoom")
        val SIMPLIFIED_VIEW = booleanPreferencesKey("simplified_view")
        val ASK_WHERE_TO_SAVE = booleanPreferencesKey("ask_where_to_save")
        val SHOW_NTP_SHORTCUTS = booleanPreferencesKey("show_ntp_shortcuts")
        val SHOW_NTP_BOOKMARKS = booleanPreferencesKey("show_ntp_bookmarks")
        val SHOW_NTP_SHIIRA_SERVICES = booleanPreferencesKey("show_ntp_shiira_services")
        val SHOW_NTP_DISCOVER = booleanPreferencesKey("show_ntp_discover")
        val NTP_DEFAULTS_V2_MIGRATED = booleanPreferencesKey("ntp_defaults_v2_migrated")
        val BACKGROUND_MEDIA_PLAYBACK = booleanPreferencesKey("background_media_playback")
        val PIP_VIDEO_ENABLED = booleanPreferencesKey("pip_video_enabled")
        val DEVELOPER_MODE_UNLOCKED = booleanPreferencesKey("developer_mode_unlocked")
        val DEVELOPER_OPTIONS_ENABLED = booleanPreferencesKey("developer_options_enabled")
        val SHOW_DEV_TOOLS_IN_MENU = booleanPreferencesKey("show_dev_tools_in_menu")
        val REMOTE_DEBUGGING_ENABLED = booleanPreferencesKey("remote_debugging_enabled")
        val SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        val SOUND_VOLUME = floatPreferencesKey("sound_volume")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")
        val HAPTIC_INTENSITY = floatPreferencesKey("haptic_intensity")
        val FOLLOW_SYSTEM_TOUCH_SOUNDS = booleanPreferencesKey("follow_system_touch_sounds")
        val SOUND_IN_INCOGNITO = booleanPreferencesKey("sound_in_incognito")
        val SOUND_CLICK = booleanPreferencesKey("sound_click")
        val SOUND_SCROLL = booleanPreferencesKey("sound_scroll")
        val SOUND_DIAL_TICK = booleanPreferencesKey("sound_dial_tick")
        val SOUND_TAB_EVENTS = booleanPreferencesKey("sound_tab_events")
        val SOUND_BOOKMARK_EVENTS = booleanPreferencesKey("sound_bookmark_events")
        val SOUND_DOWNLOAD_EVENTS = booleanPreferencesKey("sound_download_events")
        val SOUND_PULL_REFRESH = booleanPreferencesKey("sound_pull_refresh")
        val SOUND_PAGE_LOADED = booleanPreferencesKey("sound_page_loaded")
        val SOUND_ACCOUNT_UPDATES = booleanPreferencesKey("sound_account_updates")
        val TV_POINTER_ENABLED = booleanPreferencesKey("tv_pointer_enabled")
        val TV_AUTO_PAUSE_POINTER_KB = booleanPreferencesKey("tv_auto_pause_pointer_kb")
        val TV_POINTER_SPEED = floatPreferencesKey("tv_pointer_speed")
        val TV_POINTER_ACCELERATION = booleanPreferencesKey("tv_pointer_acceleration")
        val TV_POINTER_SIZE = stringPreferencesKey("tv_pointer_size")
        val TV_POINTER_STYLE = stringPreferencesKey("tv_pointer_style")
        val TV_POINTER_COLOR = stringPreferencesKey("tv_pointer_color")
        val TV_EDGE_SCROLL_SPEED = floatPreferencesKey("tv_edge_scroll_speed")
        val TV_POINTER_AUTO_HIDE_SEC = intPreferencesKey("tv_pointer_auto_hide_sec")
        val TV_OVERSCAN_MARGIN_DP = intPreferencesKey("tv_overscan_margin_dp")
        val TV_SHOW_QUICK_BAR = booleanPreferencesKey("tv_show_quick_bar")
        val TV_FORCE_DESKTOP_SITE = booleanPreferencesKey("tv_force_desktop_site")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val SHORTCUTS_SEEDED = booleanPreferencesKey("shortcuts_seeded")
        val SHORTCUTS_SEEDED_PROFILES = stringSetPreferencesKey("shortcuts_seeded_profiles")
    }

    internal fun readSettings(prefs: Preferences): BrowserSettings = runCatching {
        BrowserSettings(
            geckoEtpLevel = prefs[Keys.GECKO_ETP_LEVEL]
                ?.let { runCatching { GeckoEtpLevel.valueOf(it) }.getOrNull() }
                ?: GeckoEtpLevel.STANDARD,
            geckoTotalCookieProtection = prefs[Keys.GECKO_TOTAL_COOKIE_PROTECTION] ?: true,
            geckoHttpsOnlyMode = prefs[Keys.GECKO_HTTPS_ONLY_MODE] ?: false,
            geckoResistFingerprinting = prefs[Keys.GECKO_RESIST_FINGERPRINTING] ?: false,
            searchEngine = SearchEngine.fromSaved(prefs[Keys.SEARCH_ENGINE]),
            sciraScope = prefs[Keys.SCIRA_SCOPE]
                ?.let { runCatching { SciraScope.valueOf(it) }.getOrNull() }
                ?: SciraScope.WEB,
            searchSuggestionsEnabled = prefs[Keys.SEARCH_SUGGESTIONS_ENABLED] ?: true,
            addressBarPosition = prefs[Keys.ADDRESS_BAR_POSITION]
                ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
                ?: AddressBarPosition.TOP,
            homeToolbarPosition = prefs[Keys.HOME_TOOLBAR_POSITION]
                ?.let { runCatching { AddressBarPosition.valueOf(it) }.getOrNull() }
                ?: AddressBarPosition.TOP,
            searchBarPosition = prefs[Keys.SEARCH_BAR_POSITION]
                ?.let { runCatching { SearchBarPosition.valueOf(it) }.getOrNull() }
                ?: SearchBarPosition.TOP,
            themeMode = prefs[Keys.THEME_MODE]
                ?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            forceDarkWebsites = prefs[Keys.FORCE_DARK_WEBSITES] ?: false,
            themeStyle = BrowserThemeStyle.SIMPLE, // the only style Shiira ships
            appFontStyle = prefs[Keys.APP_FONT_STYLE]
                ?.let { runCatching { AppFontStyle.valueOf(it) }.getOrNull() }
                ?: AppFontStyle.SHIIRA_EXPRESSIVE,
            accentPalette = prefs[Keys.ACCENT_PALETTE]
                ?.let { runCatching { AccentPalette.valueOf(it) }.getOrNull() }
                ?: AccentPalette.SHIIRA_NIGHT,
            expressivePastelCards = prefs[Keys.EXPRESSIVE_PASTEL_CARDS] ?: true,
            compactDensity = prefs[Keys.COMPACT_DENSITY] ?: false,
            deviceFormFactor = prefs[Keys.DEVICE_FORM_FACTOR]
                ?.let { runCatching { DeviceFormFactor.valueOf(it) }.getOrNull() }
                ?: DeviceFormFactor.AUTO,
            followDeviceDpi = prefs[Keys.FOLLOW_DEVICE_DPI] ?: true,
            customDpi = prefs[Keys.CUSTOM_DPI] ?: 0,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            homepageEnabled = prefs[Keys.HOMEPAGE_ENABLED] ?: true,
            useCustomHomepage = prefs[Keys.USE_CUSTOM_HOMEPAGE] ?: false,
            customHomepageUrl = prefs[Keys.CUSTOM_HOMEPAGE_URL] ?: "https://www.google.com",
            toolbarShortcut = prefs[Keys.TOOLBAR_SHORTCUT]
                ?.let { runCatching { ToolbarShortcut.valueOf(it) }.getOrNull() }
                ?: ToolbarShortcut.NEW_TAB,
            openExternalLinksInNewTab = prefs[Keys.OPEN_EXTERNAL_NEW_TAB] ?: true,
            externalAppLinksMode = prefs[Keys.EXTERNAL_APP_LINKS_MODE]
                ?.let { runCatching { ExternalAppLinksMode.valueOf(it) }.getOrNull() }
                ?: ExternalAppLinksMode.ALWAYS_ASK,
            autoCloseTabsDays = prefs[Keys.AUTO_CLOSE_TABS_DAYS] ?: 0,
            safeBrowsingLevel = prefs[Keys.SAFE_BROWSING]
                ?.let { runCatching { SafeBrowsingLevel.valueOf(it) }.getOrNull() }
                ?: SafeBrowsingLevel.STANDARD,
            httpsFirstEnabled = prefs[Keys.HTTPS_FIRST] ?: true,
            doNotTrackEnabled = prefs[Keys.DO_NOT_TRACK] ?: true,
            thirdPartyCookiePolicy = prefs[Keys.THIRD_PARTY_COOKIES]
                ?.let { runCatching { ThirdPartyCookiePolicy.valueOf(it) }.getOrNull() }
                ?: ThirdPartyCookiePolicy.BLOCK_INCOGNITO,
            lockIncognitoOnLeave = prefs[Keys.LOCK_INCOGNITO_ON_LEAVE] ?: false,
            saveBrowsingHistory = prefs[Keys.SAVE_BROWSING_HISTORY] ?: true,
            saveSearchHistory = prefs[Keys.SAVE_SEARCH_HISTORY] ?: true,
            clearDataOnExitEnabled = prefs[Keys.CLEAR_DATA_ON_EXIT_ENABLED] ?: false,
            clearOnExitHistory = prefs[Keys.CLEAR_ON_EXIT_HISTORY] ?: true,
            clearOnExitCookies = prefs[Keys.CLEAR_ON_EXIT_COOKIES] ?: true,
            clearOnExitCache = prefs[Keys.CLEAR_ON_EXIT_CACHE] ?: true,
            clearOnExitTabs = prefs[Keys.CLEAR_ON_EXIT_TABS] ?: false,
            saveFormDataEnabled = prefs[Keys.SAVE_FORM_DATA] ?: true,
            autoSavePasswords = prefs[Keys.AUTO_SAVE_PASSWORDS] ?: false,
            neverSavePasswordOrigins = prefs[Keys.NEVER_SAVE_ORIGINS]
                ?.lineSequence()
                ?.map { it.trim().lowercase() }
                ?.filter { it.isNotBlank() }
                ?.toSet()
                .orEmpty(),
            builtInPasskeysEnabled = prefs[Keys.BUILT_IN_PASSKEYS_ENABLED] ?: true,
            autofillAddressesEnabled = prefs[Keys.AUTOFILL_ADDRESSES] ?: true,
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            downloadNotificationsEnabled = prefs[Keys.DOWNLOAD_NOTIFICATIONS] ?: true,
            webNotificationSoundEnabled = prefs[Keys.WEB_NOTIFICATION_SOUND] ?: true,
            webNotificationVibrateEnabled = prefs[Keys.WEB_NOTIFICATION_VIBRATE] ?: true,
            quietNotificationPrompts = prefs[Keys.QUIET_NOTIFICATION_PROMPTS] ?: false,
            updateNotificationsEnabled = prefs[Keys.UPDATE_NOTIFICATIONS_ENABLED] ?: true,
            backgroundReportChecksEnabled = prefs[Keys.BACKGROUND_REPORT_CHECKS_ENABLED] ?: false,
            incognitoHideNotificationContent = prefs[Keys.INCOGNITO_HIDE_NOTIF_CONTENT] ?: true,
            javascriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            cookiesEnabled = prefs[Keys.COOKIES_ENABLED] ?: true,
            popupsAllowed = prefs[Keys.POPUPS_ALLOWED] ?: false,
            sitePermissionPromptsEnabled = prefs[Keys.SITE_PERMISSION_PROMPTS] ?: true,
            customSearchName = prefs[Keys.CUSTOM_SEARCH_NAME] ?: "",
            customSearchTemplate = prefs[Keys.CUSTOM_SEARCH_TEMPLATE] ?: "",
            defaultDesktopSite = prefs[Keys.DEFAULT_DESKTOP_SITE] ?: false,
            mediaAutoplayEnabled = prefs[Keys.MEDIA_AUTOPLAY] ?: true,
            textZoomPercent = prefs[Keys.TEXT_ZOOM_PERCENT] ?: 100,
            forceEnableZoom = prefs[Keys.FORCE_ENABLE_ZOOM] ?: false,
            simplifiedViewEnabled = prefs[Keys.SIMPLIFIED_VIEW] ?: false,
            askWhereToSaveDownloads = prefs[Keys.ASK_WHERE_TO_SAVE] ?: false,
            showNtpShortcuts = prefs[Keys.SHOW_NTP_SHORTCUTS] ?: true,
            showNtpBookmarks = if (prefs[Keys.NTP_DEFAULTS_V2_MIGRATED] == true) {
                prefs[Keys.SHOW_NTP_BOOKMARKS] ?: false
            } else {
                false
            },
            showNtpShiiraServices = prefs[Keys.SHOW_NTP_SHIIRA_SERVICES] ?: true,
            showNtpDiscover = if (prefs[Keys.NTP_DEFAULTS_V2_MIGRATED] == true) {
                prefs[Keys.SHOW_NTP_DISCOVER] ?: false
            } else {
                false
            },
            backgroundMediaPlaybackEnabled = prefs[Keys.BACKGROUND_MEDIA_PLAYBACK] ?: true,
            pipVideoEnabled = prefs[Keys.PIP_VIDEO_ENABLED] ?: true,
            developerModeUnlocked = prefs[Keys.DEVELOPER_MODE_UNLOCKED] ?: false,
            developerOptionsEnabled = prefs[Keys.DEVELOPER_OPTIONS_ENABLED] ?: false,
            showDeveloperToolsInMenu = prefs[Keys.SHOW_DEV_TOOLS_IN_MENU] ?: false,
            remoteDebuggingEnabled = prefs[Keys.REMOTE_DEBUGGING_ENABLED] ?: false,
            soundEnabled = prefs[Keys.SOUND_ENABLED] ?: false,
            soundVolume = (prefs[Keys.SOUND_VOLUME] ?: 0.1f).coerceIn(0f, 1f),
            hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
            hapticIntensity = (prefs[Keys.HAPTIC_INTENSITY] ?: 0.8f).coerceIn(0.15f, 1f),
            followSystemTouchSounds = prefs[Keys.FOLLOW_SYSTEM_TOUCH_SOUNDS] ?: false,
            soundInIncognito = prefs[Keys.SOUND_IN_INCOGNITO] ?: false,
            soundClick = prefs[Keys.SOUND_CLICK] ?: true,
            soundScroll = prefs[Keys.SOUND_SCROLL] ?: true,
            soundDialTick = prefs[Keys.SOUND_DIAL_TICK] ?: true,
            soundTabEvents = prefs[Keys.SOUND_TAB_EVENTS] ?: true,
            soundBookmarkEvents = prefs[Keys.SOUND_BOOKMARK_EVENTS] ?: true,
            soundDownloadEvents = prefs[Keys.SOUND_DOWNLOAD_EVENTS] ?: true,
            soundPullRefresh = prefs[Keys.SOUND_PULL_REFRESH] ?: true,
            soundPageLoaded = prefs[Keys.SOUND_PAGE_LOADED] ?: true,
            soundAccountUpdates = prefs[Keys.SOUND_ACCOUNT_UPDATES] ?: true,
            tvPointerEnabled = prefs[Keys.TV_POINTER_ENABLED] ?: true,
            tvAutoPausePointerOnKeyboard = prefs[Keys.TV_AUTO_PAUSE_POINTER_KB] ?: true,
            tvPointerSpeed = (prefs[Keys.TV_POINTER_SPEED] ?: 1.0f).coerceIn(0.4f, 2.5f),
            tvPointerAcceleration = prefs[Keys.TV_POINTER_ACCELERATION] ?: true,
            tvPointerSize = prefs[Keys.TV_POINTER_SIZE]
                ?.let { runCatching { TvPointerSize.valueOf(it) }.getOrNull() }
                ?: TvPointerSize.MEDIUM,
            tvPointerStyle = prefs[Keys.TV_POINTER_STYLE]
                ?.let { runCatching { TvPointerStyle.valueOf(it) }.getOrNull() }
                ?: TvPointerStyle.ARROW,
            tvPointerColor = prefs[Keys.TV_POINTER_COLOR]
                ?.let { runCatching { TvPointerColor.valueOf(it) }.getOrNull() }
                ?: TvPointerColor.INDIGO,
            tvEdgeScrollSpeed = (prefs[Keys.TV_EDGE_SCROLL_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            tvPointerAutoHideSec = (prefs[Keys.TV_POINTER_AUTO_HIDE_SEC] ?: 8).coerceIn(0, 30),
            tvOverscanMarginDp = (prefs[Keys.TV_OVERSCAN_MARGIN_DP] ?: 0).coerceIn(0, 32),
            tvShowQuickBar = prefs[Keys.TV_SHOW_QUICK_BAR] ?: true,
            tvForceDesktopSite = prefs[Keys.TV_FORCE_DESKTOP_SITE] ?: true,
            onboardingCompleted = (prefs[Keys.ONBOARDING_COMPLETED] ?: false).also { completed ->
                if (prefs.contains(Keys.ONBOARDING_COMPLETED)) {
                    cacheOnboardingCompleted(completed)
                }
            }
        ).also { loaded ->
            if (prefs.asMap().isNotEmpty()) {
                cacheFastBootSettings(loaded)
            }
        }
    }.getOrElse { readFastBootSettings() }

    val settingsFlow: Flow<BrowserSettings> = context.browserDataStore.data
        .catch { emit(emptyPreferences()) }
        .map(::readSettings)
        .catch { emit(readFastBootSettings()) }

    /** Whether [profileId] already got its default home shortcuts, so deleted ones stay deleted. */
    suspend fun areShortcutsSeeded(profileId: String): Boolean = context.browserDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs ->
            // The default profile has its own older key, which existing installs already have set.
            if (profileId == BrowserProfileStore.DEFAULT_PROFILE_ID) {
                prefs[Keys.SHORTCUTS_SEEDED] ?: false
            } else {
                profileId in prefs[Keys.SHORTCUTS_SEEDED_PROFILES].orEmpty()
            }
        }
        .first()

    suspend fun markShortcutsSeeded(profileId: String) {
        runCatching {
            context.browserDataStore.edit { prefs ->
                if (profileId == BrowserProfileStore.DEFAULT_PROFILE_ID) {
                    prefs[Keys.SHORTCUTS_SEEDED] = true
                } else {
                    prefs[Keys.SHORTCUTS_SEEDED_PROFILES] =
                        prefs[Keys.SHORTCUTS_SEEDED_PROFILES].orEmpty() + profileId
                }
            }
        }
    }

    suspend fun ensureHomeDefaultsMigrated() {
        runCatching {
            context.browserDataStore.edit { prefs ->
                if (prefs[Keys.NTP_DEFAULTS_V2_MIGRATED] != true) {
                    prefs[Keys.SHOW_NTP_BOOKMARKS] = false
                    prefs[Keys.SHOW_NTP_DISCOVER] = false
                    prefs[Keys.NTP_DEFAULTS_V2_MIGRATED] = true
                    bootCache.edit()
                        .putBoolean("show_ntp_bookmarks", false)
                        .putBoolean("show_ntp_discover", false)
                        .putBoolean("ntp_defaults_v2_migrated", true)
                        .apply()
                }
            }
        }
    }

    internal fun writeSettings(prefs: MutablePreferences, updated: BrowserSettings) {
        prefs[Keys.GECKO_ETP_LEVEL] = updated.geckoEtpLevel.name
        prefs[Keys.GECKO_TOTAL_COOKIE_PROTECTION] = updated.geckoTotalCookieProtection
        prefs[Keys.GECKO_HTTPS_ONLY_MODE] = updated.geckoHttpsOnlyMode
        prefs[Keys.GECKO_RESIST_FINGERPRINTING] = updated.geckoResistFingerprinting
        prefs[Keys.SEARCH_ENGINE] = updated.searchEngine.name
        prefs[Keys.SCIRA_SCOPE] = updated.sciraScope.name
        prefs[Keys.SEARCH_SUGGESTIONS_ENABLED] = updated.searchSuggestionsEnabled
        prefs[Keys.ADDRESS_BAR_POSITION] = updated.addressBarPosition.name
        prefs[Keys.HOME_TOOLBAR_POSITION] = updated.homeToolbarPosition.name
        prefs[Keys.SEARCH_BAR_POSITION] = updated.searchBarPosition.name
        prefs[Keys.THEME_MODE] = updated.themeMode.name
        prefs[Keys.FORCE_DARK_WEBSITES] = updated.forceDarkWebsites
        prefs[Keys.THEME_STYLE] = updated.themeStyle.name
        prefs[Keys.APP_FONT_STYLE] = updated.appFontStyle.name
        prefs[Keys.ACCENT_PALETTE] = updated.accentPalette.name
        prefs[Keys.EXPRESSIVE_PASTEL_CARDS] = updated.expressivePastelCards
        prefs[Keys.COMPACT_DENSITY] = updated.compactDensity
        prefs[Keys.DEVICE_FORM_FACTOR] = updated.deviceFormFactor.name
        prefs[Keys.FOLLOW_DEVICE_DPI] = updated.followDeviceDpi
        prefs[Keys.CUSTOM_DPI] = updated.customDpi
        prefs[Keys.USE_DYNAMIC_COLOR] = updated.useDynamicColor
        prefs[Keys.HOMEPAGE_ENABLED] = updated.homepageEnabled
        prefs[Keys.USE_CUSTOM_HOMEPAGE] = updated.useCustomHomepage
        prefs[Keys.CUSTOM_HOMEPAGE_URL] = updated.customHomepageUrl
        prefs[Keys.TOOLBAR_SHORTCUT] = updated.toolbarShortcut.name
        prefs[Keys.OPEN_EXTERNAL_NEW_TAB] = updated.openExternalLinksInNewTab
        prefs[Keys.EXTERNAL_APP_LINKS_MODE] = updated.externalAppLinksMode.name
        prefs[Keys.AUTO_CLOSE_TABS_DAYS] = updated.autoCloseTabsDays
        prefs[Keys.SAFE_BROWSING] = updated.safeBrowsingLevel.name
        prefs[Keys.HTTPS_FIRST] = updated.httpsFirstEnabled
        prefs[Keys.DO_NOT_TRACK] = updated.doNotTrackEnabled
        prefs[Keys.THIRD_PARTY_COOKIES] = updated.thirdPartyCookiePolicy.name
        prefs[Keys.LOCK_INCOGNITO_ON_LEAVE] = updated.lockIncognitoOnLeave
        prefs[Keys.SAVE_BROWSING_HISTORY] = updated.saveBrowsingHistory
        prefs[Keys.SAVE_SEARCH_HISTORY] = updated.saveSearchHistory
        prefs[Keys.CLEAR_DATA_ON_EXIT_ENABLED] = updated.clearDataOnExitEnabled
        prefs[Keys.CLEAR_ON_EXIT_HISTORY] = updated.clearOnExitHistory
        prefs[Keys.CLEAR_ON_EXIT_COOKIES] = updated.clearOnExitCookies
        prefs[Keys.CLEAR_ON_EXIT_CACHE] = updated.clearOnExitCache
        prefs[Keys.CLEAR_ON_EXIT_TABS] = updated.clearOnExitTabs
        prefs[Keys.SAVE_FORM_DATA] = updated.saveFormDataEnabled
        prefs[Keys.AUTO_SAVE_PASSWORDS] = updated.autoSavePasswords
        prefs[Keys.NEVER_SAVE_ORIGINS] = updated.neverSavePasswordOrigins.joinToString("\n")
        prefs[Keys.BUILT_IN_PASSKEYS_ENABLED] = updated.builtInPasskeysEnabled
        prefs[Keys.AUTOFILL_ADDRESSES] = updated.autofillAddressesEnabled
        prefs[Keys.NOTIFICATIONS_ENABLED] = updated.notificationsEnabled
        prefs[Keys.DOWNLOAD_NOTIFICATIONS] = updated.downloadNotificationsEnabled
        prefs[Keys.WEB_NOTIFICATION_SOUND] = updated.webNotificationSoundEnabled
        prefs[Keys.WEB_NOTIFICATION_VIBRATE] = updated.webNotificationVibrateEnabled
        prefs[Keys.QUIET_NOTIFICATION_PROMPTS] = updated.quietNotificationPrompts
        prefs[Keys.UPDATE_NOTIFICATIONS_ENABLED] = updated.updateNotificationsEnabled
        prefs[Keys.BACKGROUND_REPORT_CHECKS_ENABLED] = updated.backgroundReportChecksEnabled
        prefs[Keys.INCOGNITO_HIDE_NOTIF_CONTENT] = updated.incognitoHideNotificationContent
        prefs[Keys.JAVASCRIPT_ENABLED] = updated.javascriptEnabled
        prefs[Keys.COOKIES_ENABLED] = updated.cookiesEnabled
        prefs[Keys.POPUPS_ALLOWED] = updated.popupsAllowed
        prefs[Keys.SITE_PERMISSION_PROMPTS] = updated.sitePermissionPromptsEnabled
        prefs[Keys.CUSTOM_SEARCH_NAME] = updated.customSearchName
        prefs[Keys.CUSTOM_SEARCH_TEMPLATE] = updated.customSearchTemplate
        prefs[Keys.DEFAULT_DESKTOP_SITE] = updated.defaultDesktopSite
        prefs[Keys.MEDIA_AUTOPLAY] = updated.mediaAutoplayEnabled
        prefs[Keys.TEXT_ZOOM_PERCENT] = updated.textZoomPercent
        prefs[Keys.FORCE_ENABLE_ZOOM] = updated.forceEnableZoom
        prefs[Keys.SIMPLIFIED_VIEW] = updated.simplifiedViewEnabled
        prefs[Keys.ASK_WHERE_TO_SAVE] = updated.askWhereToSaveDownloads
        prefs[Keys.SHOW_NTP_SHORTCUTS] = updated.showNtpShortcuts
        prefs[Keys.SHOW_NTP_BOOKMARKS] = updated.showNtpBookmarks
        prefs[Keys.SHOW_NTP_SHIIRA_SERVICES] = updated.showNtpShiiraServices
        prefs[Keys.SHOW_NTP_DISCOVER] = updated.showNtpDiscover
        prefs[Keys.NTP_DEFAULTS_V2_MIGRATED] = true
        prefs[Keys.BACKGROUND_MEDIA_PLAYBACK] = updated.backgroundMediaPlaybackEnabled
        prefs[Keys.PIP_VIDEO_ENABLED] = updated.pipVideoEnabled
        prefs[Keys.DEVELOPER_MODE_UNLOCKED] = updated.developerModeUnlocked
        prefs[Keys.DEVELOPER_OPTIONS_ENABLED] = updated.developerOptionsEnabled
        prefs[Keys.SHOW_DEV_TOOLS_IN_MENU] = updated.showDeveloperToolsInMenu
        prefs[Keys.REMOTE_DEBUGGING_ENABLED] = updated.remoteDebuggingEnabled
        prefs[Keys.SOUND_ENABLED] = updated.soundEnabled
        prefs[Keys.SOUND_VOLUME] = updated.soundVolume.coerceIn(0f, 1f)
        prefs[Keys.HAPTIC_ENABLED] = updated.hapticEnabled
        prefs[Keys.HAPTIC_INTENSITY] = updated.hapticIntensity.coerceIn(0.15f, 1f)
        prefs[Keys.FOLLOW_SYSTEM_TOUCH_SOUNDS] = updated.followSystemTouchSounds
        prefs[Keys.SOUND_IN_INCOGNITO] = updated.soundInIncognito
        prefs[Keys.SOUND_CLICK] = updated.soundClick
        prefs[Keys.SOUND_SCROLL] = updated.soundScroll
        prefs[Keys.SOUND_DIAL_TICK] = updated.soundDialTick
        prefs[Keys.SOUND_TAB_EVENTS] = updated.soundTabEvents
        prefs[Keys.SOUND_BOOKMARK_EVENTS] = updated.soundBookmarkEvents
        prefs[Keys.SOUND_DOWNLOAD_EVENTS] = updated.soundDownloadEvents
        prefs[Keys.SOUND_PULL_REFRESH] = updated.soundPullRefresh
        prefs[Keys.SOUND_PAGE_LOADED] = updated.soundPageLoaded
        prefs[Keys.SOUND_ACCOUNT_UPDATES] = updated.soundAccountUpdates
        prefs[Keys.TV_POINTER_ENABLED] = updated.tvPointerEnabled
        prefs[Keys.TV_AUTO_PAUSE_POINTER_KB] = updated.tvAutoPausePointerOnKeyboard
        prefs[Keys.TV_POINTER_SPEED] = updated.tvPointerSpeed.coerceIn(0.4f, 2.5f)
        prefs[Keys.TV_POINTER_ACCELERATION] = updated.tvPointerAcceleration
        prefs[Keys.TV_POINTER_SIZE] = updated.tvPointerSize.name
        prefs[Keys.TV_POINTER_STYLE] = updated.tvPointerStyle.name
        prefs[Keys.TV_POINTER_COLOR] = updated.tvPointerColor.name
        prefs[Keys.TV_EDGE_SCROLL_SPEED] = updated.tvEdgeScrollSpeed.coerceIn(0.5f, 2.0f)
        prefs[Keys.TV_POINTER_AUTO_HIDE_SEC] = updated.tvPointerAutoHideSec.coerceIn(0, 30)
        prefs[Keys.TV_OVERSCAN_MARGIN_DP] = updated.tvOverscanMarginDp.coerceIn(0, 32)
        prefs[Keys.TV_SHOW_QUICK_BAR] = updated.tvShowQuickBar
        prefs[Keys.TV_FORCE_DESKTOP_SITE] = updated.tvForceDesktopSite
        prefs[Keys.ONBOARDING_COMPLETED] = updated.onboardingCompleted
        cacheFastBootSettings(updated)
    }

    suspend fun updateSettings(transform: (BrowserSettings) -> BrowserSettings) {
        runCatching {
            context.browserDataStore.edit { prefs ->
                val updated = transform(readSettings(prefs))
                writeSettings(prefs, updated)
            }
        }
    }
}
