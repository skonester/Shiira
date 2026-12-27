package com.skonester.shiira.browser.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.AltRoute
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import androidx.compose.material3.MaterialTheme
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.ui.theme.LocalIsSimpleTheme
import com.skonester.shiira.browser.ui.theme.resolveDeviceFormFactor

internal data class SettingsRow(
    val title: String,
    val subtitle: String,
    val target: SettingsSubScreen,
    val icon: ImageVector,
    val badge: Color,
    val onBadge: Color,
    val testTag: String = ""
)

internal data class SettingsSection(
    val label: String,
    val pastel: ShiiraPastelPair,
    val artSeed: Int,
    val rows: List<SettingsRow>
)

/**
 * Settings home, built to the Shiira design system: tonal charcoal/lavender canvas,
 * indigo-violet accents, pastel Bento badges, flower-shaped back/help buttons, enhanced
 * search bar, and unified multi-card spanning fluid & floral artwork across each section
 * in both light and dark themes.
 */
@Composable
fun ShiiraSettingsHome(
    settings: BrowserSettings,
    appVersion: String,
    preferenceCount: Int,
    onBack: () -> Unit,
    onNavigate: (SettingsSubScreen) -> Unit,
    onReplayOnboarding: () -> Unit = {}
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val isSimple = LocalIsSimpleTheme.current
    val canvas = if (isSimple) MaterialTheme.colorScheme.background else if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val container = if (isSimple) MaterialTheme.colorScheme.surfaceContainer else if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer
    val onSurface = if (isSimple) MaterialTheme.colorScheme.onSurface else if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isSimple) MaterialTheme.colorScheme.onSurfaceVariant else if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val accent = if (isSimple) MaterialTheme.colorScheme.primary else if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary

    var query by remember { mutableStateOf("") }

    val context = LocalContext.current
    val config = LocalConfiguration.current
    val resolvedDevice = resolveDeviceFormFactor(settings.deviceFormFactor, context, config)
    val deviceSummary = buildString {
        if (settings.deviceFormFactor == DeviceFormFactor.AUTO) {
            append("Auto (${resolvedDevice.displayName})")
        } else {
            append(settings.deviceFormFactor.displayName)
        }
        append(" • ")
        if (settings.followDeviceDpi) {
            append("Device DPI (${config.densityDpi})")
        } else {
            val activeDpi = if (settings.customDpi in 160..640) settings.customDpi else config.densityDpi
            append("Custom $activeDpi DPI")
        }
    }

    val addressBarSub = if (settings.addressBarPosition == com.skonester.shiira.browser.data.AddressBarPosition.BOTTOM) "Bottom" else "Top"
    val soundVibrationSub = buildString {
        if (settings.soundEnabled) {
            append("Sounds ${(settings.soundVolume * 100).toInt()}%")
        } else {
            append("Sounds Off")
        }
        append(" • ")
        if (settings.hapticEnabled) {
            append("Vibration ${(settings.hapticIntensity * 100).toInt()}%")
        } else {
            append("Vibration Off")
        }
    }

    val sections = remember(settings, addressBarSub, appVersion, deviceSummary, soundVibrationSub) {
        listOf(
            SettingsSection(
                label = "Devices",
                pastel = ShiiraPastelPalette.Blue,
                artSeed = 0,
                rows = listOf(
                    // Shiira: PeerPayload Connect device pairing replaces Bansify Account & Sync.
                    SettingsRow("Devices", "Send pages between Shiira on your phone and computer", SettingsSubScreen.SHIIRA_ACCOUNT, Icons.Outlined.Devices, ShiiraTokens.CardBlue, ShiiraTokens.OnCardBlue, "settings_shiira_devices")
                )
            ),
            SettingsSection(
                label = "Basics",
                pastel = ShiiraPastelPalette.Purple,
                artSeed = 1,
                rows = buildList {
                    add(SettingsRow("Extensions", "Firefox Add-ons (.xpi) & Mozilla store", SettingsSubScreen.EXTENSIONS, Icons.Outlined.Extension, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_extensions"))
                    add(SettingsRow("Device & display", deviceSummary, SettingsSubScreen.DEVICE_DISPLAY, Icons.Outlined.Devices, ShiiraTokens.CardCyan, ShiiraTokens.OnCardCyan, "settings_device_display"))
                    if (resolvedDevice == DeviceFormFactor.ANDROID_TV || settings.deviceFormFactor == DeviceFormFactor.ANDROID_TV) {
                        val tvSub = if (settings.tvPointerEnabled) {
                            "Pointer ON • ${settings.tvPointerStyle.label} • ${(settings.tvPointerSpeed * 100).toInt()}% speed"
                        } else {
                            "D-Pad focus mode • Overscan ${settings.tvOverscanMarginDp}dp"
                        }
                        add(SettingsRow("Android TV & remote", tvSub, SettingsSubScreen.TV_SETTINGS, Icons.Outlined.Tv, ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach, "settings_android_tv"))
                    }
                    add(SettingsRow("Search engine", settings.searchEngine.displayName, SettingsSubScreen.SEARCH_ENGINE, Icons.Outlined.Search, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_search_engine"))
                    add(SettingsRow("Address bar", addressBarSub, SettingsSubScreen.ADDRESS_BAR, Icons.Outlined.Link, ShiiraTokens.CardMint, ShiiraTokens.OnCardMint, "settings_address_bar"))
                    add(SettingsRow("Homepage", if (settings.homepageEnabled) "On" else "Off", SettingsSubScreen.HOMEPAGE, Icons.Outlined.Home, ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach, "settings_homepage"))
                    add(
                        SettingsRow(
                            "Tabs and groups",
                            "External apps (${settings.externalAppLinksMode.label}) • Inactive tabs",
                            SettingsSubScreen.TABS,
                            Icons.Outlined.Tune,
                            ShiiraTokens.CardBlue,
                            ShiiraTokens.OnCardBlue,
                            "settings_tabs"
                        )
                    )
                    add(SettingsRow("Spaces and sidebar", "Archive, sidebar button and Spaces", SettingsSubScreen.SPACES, Icons.Outlined.ViewSidebar, ShiiraTokens.CardMint, ShiiraTokens.OnCardMint, "settings_spaces"))
                    add(SettingsRow("Link Routing", "Where links from other apps open", SettingsSubScreen.LINK_ROUTING, Icons.Outlined.AltRoute, ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach, "settings_link_routing"))
                    add(SettingsRow("Boosts", "Your own look for sites", SettingsSubScreen.BOOSTS, Icons.Outlined.Bolt, ShiiraTokens.CardRose, ShiiraTokens.OnCardRose, "settings_boosts"))
                    add(SettingsRow("Autofill and passwords", "Saved passwords, forms & addresses", SettingsSubScreen.AUTOFILL, Icons.Outlined.Shield, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_autofill"))
                    add(SettingsRow("Default browser", "Set Shiira as your default", SettingsSubScreen.DEFAULT_BROWSER, Icons.Outlined.CheckCircle, ShiiraTokens.CardRose, ShiiraTokens.OnCardRose, "settings_default_browser"))
                }
            ),
            SettingsSection(
                label = "Privacy & security",
                pastel = ShiiraPastelPalette.Mint,
                artSeed = 2,
                rows = listOf(
                    SettingsRow("Privacy and security", "Cookies, data and safe browsing", SettingsSubScreen.PRIVACY_SECURITY, Icons.Outlined.Shield, ShiiraTokens.CardBlue, ShiiraTokens.OnCardBlue, "settings_privacy"),
                    SettingsRow("Safety check", "Review what needs attention", SettingsSubScreen.SAFETY_CHECK, Icons.Outlined.CheckCircle, ShiiraTokens.CardMint, ShiiraTokens.OnCardMint, "settings_safety_check"),
                    SettingsRow("Blocking & permissions", "Ads, trackers and site access", SettingsSubScreen.BLOCKING_PERMISSIONS, Icons.Outlined.Block, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_blocking_permissions"),
                    SettingsRow("Site settings", "Content and per-site rules", SettingsSubScreen.SITE_SETTINGS, Icons.Outlined.Tune, ShiiraTokens.CardCyan, ShiiraTokens.OnCardCyan, "settings_site_settings")
                )
            ),
            SettingsSection(
                label = "Appearance & content",
                pastel = ShiiraPastelPalette.Rose,
                artSeed = 3,
                rows = listOf(
                    SettingsRow("Appearance", "Theme, accent and layout", SettingsSubScreen.APPEARANCE, Icons.Outlined.Palette, ShiiraTokens.CardRose, ShiiraTokens.OnCardRose, "settings_appearance"),
                    SettingsRow("Sound & vibration", soundVibrationSub, SettingsSubScreen.SOUND_VIBRATION, Icons.Outlined.VolumeUp, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_sound_vibration"),
                    SettingsRow("Notifications", "Downloads and site alerts", SettingsSubScreen.NOTIFICATIONS, Icons.Outlined.Notifications, ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach, "settings_notifications"),
                    SettingsRow("Accessibility", "Text size and zoom", SettingsSubScreen.ACCESSIBILITY, Icons.Outlined.Accessibility, ShiiraTokens.CardMint, ShiiraTokens.OnCardMint, "settings_accessibility"),
                    SettingsRow("Downloads", "Where files are saved", SettingsSubScreen.DOWNLOADS_SETTINGS, Icons.Outlined.Download, ShiiraTokens.CardCyan, ShiiraTokens.OnCardCyan, "settings_downloads")
                )
            ),
            SettingsSection(
                label = "Support & feedback",
                pastel = ShiiraPastelPalette.Cyan,
                artSeed = 4,
                rows = listOf(
                    SettingsRow("Help & support", "Troubleshooting guides, FAQs & diagnostics", SettingsSubScreen.HELP_SUPPORT, Icons.Outlined.HelpOutline, ShiiraTokens.CardCyan, ShiiraTokens.OnCardCyan, "settings_help_support")
                )
            ),
            SettingsSection(
                label = "Advanced",
                pastel = ShiiraPastelPalette.Peach,
                artSeed = 5,
                rows = buildList {
                    val devSub = if (settings.developerOptionsEnabled) {
                        "On • Website console, inspect & remote debugging"
                    } else {
                        "Off • Website console, inspect & remote debugging"
                    }
                    add(
                        SettingsRow("Developer options", devSub, SettingsSubScreen.DEVELOPER_OPTIONS, Icons.Outlined.Code, ShiiraTokens.CardPurple, ShiiraTokens.OnCardPurple, "settings_developer_options")
                    )
                    add(
                        SettingsRow("Crash logs & diagnostics", "App crash reports, guardian status & device info", SettingsSubScreen.APP_CRASH_LOGS, Icons.Outlined.BugReport, ShiiraTokens.CardRose, ShiiraTokens.OnCardRose, "settings_app_crash_logs")
                    )
                    add(
                        SettingsRow("Show onboarding again", "Replay the 4-step welcome guide", SettingsSubScreen.MAIN, Icons.Outlined.CheckCircle, ShiiraTokens.CardMint, ShiiraTokens.OnCardMint, "settings_show_onboarding_again")
                    )
                    add(
                        SettingsRow("About Shiira", "Shiira $appVersion • GeckoView", SettingsSubScreen.ABOUT, Icons.Outlined.Info, ShiiraTokens.CardPeach, ShiiraTokens.OnCardPeach, "settings_about")
                    )
                }
            )
        )
    }

    val visibleSections = remember(query, sections) {
        if (query.isBlank()) {
            sections
        } else {
            sections.mapNotNull { section ->
                val hits = section.rows.filter {
                    it.title.contains(query, ignoreCase = true) ||
                        it.subtitle.contains(query, ignoreCase = true)
                }
                if (hits.isEmpty()) null else section.copy(rows = hits)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(canvas)
            .drawBehind {
                drawAmbientSettingsCanvas(
                    isDark = isDark,
                    primaryPastel = ShiiraPastelPalette.Purple,
                    includeTopGradientWash = true
                )
            }
            .stepScrollSound()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = ShiiraTokens.PageMargin,
            end = ShiiraTokens.PageMargin,
            top = 8.dp,
            bottom = 32.dp
        )
    ) {
        item(key = "header") {
            SettingsHomeHeaderRow(
                appVersion = appVersion,
                isDark = isDark,
                container = container,
                onSurface = onSurface,
                onVariant = onVariant,
                onBack = onBack,
                onHelpClick = { onNavigate(SettingsSubScreen.HELP_SUPPORT) }
            )
        }

        item(key = "search") {
            Spacer(modifier = Modifier.height(10.dp))
            SettingsHomeSearchBar(
                query = query,
                onQueryChange = { query = it },
                isDark = isDark,
                container = container,
                onSurface = onSurface,
                onVariant = onVariant,
                accent = accent
            )
        }

        if (visibleSections.isEmpty()) {
            item(key = "empty") {
                Text(
                    text = "No matching settings",
                    color = onVariant,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            }
        }

        visibleSections.forEach { section ->
            item(key = "label-${section.label}") {
                Spacer(modifier = Modifier.height(ShiiraTokens.SectionGap))
                Text(
                    text = section.label.uppercase(),
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
            itemsIndexed(section.rows, key = { _, item -> item.title }) { rowIndex, row ->
                SettingsRowCard(
                    row = row,
                    rowIndex = rowIndex,
                    totalRows = section.rows.size,
                    sectionPastel = section.pastel,
                    artSeed = section.artSeed,
                    container = container,
                    onSurface = onSurface,
                    onVariant = onVariant,
                    onClick = {
                        if (row.testTag == "settings_show_onboarding_again") {
                            onReplayOnboarding()
                        } else {
                            onNavigate(row.target)
                        }
                    }
                )
                Spacer(modifier = Modifier.height(ShiiraTokens.RowGap))
            }
        }

        item(key = "footer") {
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.home_tagline),
                color = onVariant,
                fontSize = 12.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                textAlign = TextAlign.Center
            )
        }
    }
}
