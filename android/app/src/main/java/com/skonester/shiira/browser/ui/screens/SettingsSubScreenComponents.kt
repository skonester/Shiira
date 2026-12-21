package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.ViewDay
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.AddressBarPosition
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.DeviceFormFactor
import com.skonester.shiira.browser.data.SafeBrowsingLevel
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.ThemeMode
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import com.skonester.shiira.browser.data.ToolbarShortcut
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.shiiraPastelPair
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalCompactDensity
import com.skonester.shiira.browser.ui.theme.LocalExpressivePastelCards
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.roundToInt

internal data class SubScreenHeroSpec(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val pastel: ShiiraPastelPair
)

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun resolveSubScreenHeroSpec(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    resolvedFormFactor: DeviceFormFactor,
    siteSettingsAllowedCount: Int,
    siteSettingsBlockedCount: Int,
    etpBlockedCount: Long,
    credentialsCount: Int
): SubScreenHeroSpec? {
    val tokens = ShiiraTokens
    return when (subScreen) {
        SettingsSubScreen.ABOUT -> null
        SettingsSubScreen.DEVICE_DISPLAY -> SubScreenHeroSpec(
            title = "Device & display",
            subtitle = "Choose device type and manage display DPI scaling",
            icon = Icons.Outlined.Devices,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan)
        )
        SettingsSubScreen.TV_SETTINGS -> SubScreenHeroSpec(
            title = "Android TV",
            subtitle = "Virtual pointer, speed, appearance & TV screen overscan",
            icon = Icons.Outlined.Tv,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.SITE_SETTINGS -> SubScreenHeroSpec(
            title = "Site settings",
            subtitle = "Permissions, scripts, cookies & media",
            icon = Icons.Outlined.Tune,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.APPEARANCE -> SubScreenHeroSpec(
            title = "Appearance",
            subtitle = "Theme style, Expressive colors, font & toolbar",
            icon = Icons.Outlined.Palette,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.SOUND_VIBRATION -> SubScreenHeroSpec(
            title = "Sound & haptics",
            subtitle = "Tactile audio cues, scroll ticks & waveform haptics",
            icon = Icons.Outlined.VolumeUp,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.THEME -> SubScreenHeroSpec(
            title = "Theme",
            subtitle = "Choose light, dark, or system default appearance",
            icon = Icons.Outlined.Palette,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.TOOLBAR_SHORTCUT -> SubScreenHeroSpec(
            title = "Toolbar shortcut",
            subtitle = "Quick action button shown next to the address bar",
            icon = Icons.Outlined.ViewDay,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan)
        )
        SettingsSubScreen.SEARCH_ENGINE -> SubScreenHeroSpec(
            title = "Search engine",
            subtitle = "Choose your default address bar search provider",
            icon = Icons.Outlined.Search,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.ADDRESS_BAR -> SubScreenHeroSpec(
            title = "Address bar",
            subtitle = "Place the toolbar at the top or bottom of your screen",
            icon = Icons.Outlined.ViewDay,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)
        )
        SettingsSubScreen.PRIVACY_SECURITY -> SubScreenHeroSpec(
            title = "Privacy & safety",
            subtitle = "Cookies, HTTPS-First, and safe browsing protection",
            icon = Icons.Outlined.Shield,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue)
        )
        SettingsSubScreen.SAFE_BROWSING -> SubScreenHeroSpec(
            title = "Safe Browsing",
            subtitle = "Protection against dangerous sites and downloads",
            icon = Icons.Outlined.Shield,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue)
        )
        SettingsSubScreen.THIRD_PARTY_COOKIES -> SubScreenHeroSpec(
            title = "Site cookies",
            subtitle = "Control cross-site tracking cookies while browsing",
            icon = Icons.Outlined.Cookie,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.BLOCKING_PERMISSIONS -> SubScreenHeroSpec(
            title = "Tracker shield & permissions",
            subtitle = "Enhanced Tracking Protection, Extensions & site permissions",
            icon = Icons.Outlined.Shield,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.SAFETY_CHECK -> SubScreenHeroSpec(
            title = "Safety check",
            subtitle = "Verify your browser security and privacy configuration",
            icon = Icons.Outlined.CheckCircle,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)
        )
        SettingsSubScreen.DEFAULT_BROWSER -> SubScreenHeroSpec(
            title = "Default browser",
            subtitle = "Open web links from all your apps in Shiira",
            icon = Icons.Outlined.Home,
            pastel = ShiiraPastelPair(tokens.CardRose, tokens.OnCardRose)
        )
        SettingsSubScreen.AUTOFILL -> SubScreenHeroSpec(
            title = "Saved passwords",
            subtitle = "Encrypted password manager, forms, and addresses",
            icon = Icons.Outlined.Key,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple)
        )
        SettingsSubScreen.HOMEPAGE -> SubScreenHeroSpec(
            title = "Homepage",
            subtitle = "Configure your Home button and New Tab feed cards",
            icon = Icons.Outlined.Home,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.TABS -> SubScreenHeroSpec(
            title = "Tabs & groups",
            subtitle = "External link handling and inactive tab auto-close",
            icon = Icons.Outlined.Tab,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue)
        )
        SettingsSubScreen.NOTIFICATIONS -> SubScreenHeroSpec(
            title = "Notifications",
            subtitle = "Control site alerts and download completion banners",
            icon = Icons.Outlined.Notifications,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
        )
        SettingsSubScreen.ACCESSIBILITY -> SubScreenHeroSpec(
            title = "Accessibility",
            subtitle = "Text scaling, pinch-to-zoom, and simplified reader view",
            icon = Icons.Outlined.Accessibility,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)
        )
        SettingsSubScreen.DOWNLOADS_SETTINGS -> SubScreenHeroSpec(
            title = "Downloads",
            subtitle = "Download folder location and save prompts",
            icon = Icons.Outlined.Download,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan)
        )
        else -> null
    }
}

@Composable
internal fun safeBrowsingLevelLabel(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_label
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_label
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_label
        }
    )

@Composable
internal fun safeBrowsingLevelSummary(level: SafeBrowsingLevel): String =
    stringResource(
        when (level) {
            SafeBrowsingLevel.ENHANCED -> R.string.safe_browsing_enhanced_summary
            SafeBrowsingLevel.STANDARD -> R.string.safe_browsing_standard_summary
            SafeBrowsingLevel.NONE -> R.string.safe_browsing_none_summary
        }
    )

@Composable
internal fun thirdPartyCookiePolicyLabel(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_label
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_label
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_label
        }
    )

@Composable
internal fun thirdPartyCookiePolicySummary(policy: ThirdPartyCookiePolicy): String =
    stringResource(
        when (policy) {
            ThirdPartyCookiePolicy.ALLOW -> R.string.cookies_allow_third_party_summary
            ThirdPartyCookiePolicy.BLOCK_INCOGNITO -> R.string.cookies_block_incognito_summary
            ThirdPartyCookiePolicy.BLOCK_ALL -> R.string.cookies_block_all_third_party_summary
        }
    )

@Composable
internal fun themeModeLabel(mode: ThemeMode): String =
    stringResource(
        when (mode) {
            ThemeMode.SYSTEM -> R.string.theme_system_default
            ThemeMode.LIGHT -> R.string.theme_light
            ThemeMode.DARK -> R.string.theme_dark
        }
    )

@Composable
internal fun themeModeShortLabel(mode: ThemeMode): String =
    when (mode) {
        ThemeMode.SYSTEM -> "System"
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
    }

@Composable
internal fun toolbarShortcutLabel(shortcut: ToolbarShortcut): String =
    stringResource(
        when (shortcut) {
            ToolbarShortcut.NEW_TAB -> R.string.new_tab
            ToolbarShortcut.SHARE -> R.string.share
            ToolbarShortcut.BOOKMARK -> R.string.cd_bookmark
            ToolbarShortcut.NONE -> R.string.toolbar_shortcut_none_label
        }
    )

@Composable
internal fun AddressBarMiniPreview(isBottom: Boolean) {
    Box(
        modifier = Modifier
            .width(38.dp)
            .height(54.dp)
            .clip(RoundedCornerShape(8.dp))
            .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .align(if (isBottom) Alignment.BottomCenter else Alignment.TopCenter)
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

@Composable
internal fun SafetyCheckItemCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    isSafe: Boolean,
    safeColor: Color,
    onClick: () -> Unit
) {
    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isSafe) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = if (isSafe) safeColor else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
internal fun ExpressiveRadioCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String?,
    selected: Boolean,
    testTag: String? = null,
    onSelect: () -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant

    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .clickable {
                    ShiiraFeedback.selection()
                    onSelect()
                }
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(
                selected = selected,
                onClick = {
                    ShiiraFeedback.selection()
                    onSelect()
                }
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        fontSize = 13.sp,
                        color = onVariant
                    )
                }
            }
        }
    }
}

@Composable
internal fun ExpressiveSwitchCard(
    index: Int,
    totalCount: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    pastel: ShiiraPastelPair = shiiraPastelPair(index),
    testTag: String? = null,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val compact = LocalCompactDensity.current
    val expressivePastel = LocalExpressivePastelCards.current
    val onSurface = if (isDark) ShiiraTokens.DarkOnSurface else ShiiraTokens.LightOnSurface
    val onVariant = if (isDark) ShiiraTokens.DarkOnSurfaceVariant else ShiiraTokens.LightOnSurfaceVariant
    val effectivePastel = if (expressivePastel) {
        pastel
    } else {
        ShiiraPastelPair(
            container = if (isDark) ShiiraTokens.DarkContainerHighest else ShiiraTokens.LightContainerHighest,
            onContainer = MaterialTheme.colorScheme.primary
        )
    }

    ExpressiveGroupedCard(index = index, totalCount = totalCount) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = enabled) {
                    ShiiraFeedback.selection()
                    onCheckedChange(!checked)
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
                .padding(horizontal = 16.dp, vertical = if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                ExpressivePastelIconBadge(icon = icon, pastel = effectivePastel)
                Spacer(modifier = Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (enabled) onSurface else onSurface.copy(alpha = 0.55f)
                )
                if (subtitle.isNotBlank()) {
                    Text(text = subtitle, fontSize = 13.sp, color = onVariant)
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            ShiiraPillSwitch(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
        }
    }
}
