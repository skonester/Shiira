package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.clip
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.screens.settings.ShiiraUpdateCard
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.browser.updater.UpdateState

internal fun LazyListScope.settingsAboutItems(
    geckoEngineVersion: String,
    geckoEngineDisplay: String,
    updateState: UpdateState,
    autoCheckUpdates: Boolean,
    showUpdatePopup: Boolean,
    includeBetaUpdates: Boolean = false,
    onCheckForUpdates: () -> Unit,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onOpenPlayListing: () -> Unit,
    onSetAutoCheckUpdates: (Boolean) -> Unit,
    onSetShowUpdatePopup: (Boolean) -> Unit,
    onSetIncludeBetaUpdates: (Boolean) -> Unit = {},
    onApplicationVersionClick: () -> Unit,
    onNavigateSubScreen: (com.skonester.shiira.browser.data.SettingsSubScreen) -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onOpenUpdateSheet: () -> Unit = {},
    onOpenUrl: (String) -> Unit = {}
) {
    val tokens = ShiiraTokens
    // 1. Orion-style Hero Identity Card (CardBlue to CardPurple gradient)
    item(key = "about_hero_identity_card") {
        AboutShiiraHeroIdentityCard()
        Spacer(modifier = Modifier.height(10.dp))
    }

    // 2. 2x2 Pastel Bento Stat Grid
    item(key = "about_bento_stats_grid") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AboutPastelStatCard(
                    icon = Icons.Outlined.Verified,
                    badge = "BUILD ${BuildConfig.VERSION_CODE}",
                    value = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                    label = "App version",
                    pastel = ShiiraPastelPair(tokens.CardRose, tokens.OnCardRose),
                    modifier = Modifier.weight(1f)
                )
                AboutPastelStatCard(
                    icon = Icons.Outlined.Language,
                    badge = "ENGINE",
                    value = "Gecko $geckoEngineVersion",
                    label = "Mozilla GeckoView",
                    pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AboutPastelStatCard(
                    icon = Icons.Outlined.Smartphone,
                    badge = "DEVICE",
                    value = "Android ${Build.VERSION.RELEASE}",
                    label = Build.MODEL,
                    pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
                    modifier = Modifier.weight(1f)
                )
                AboutPastelStatCard(
                    icon = Icons.Outlined.Lock,
                    badge = "ON DEVICE",
                    value = "Local storage",
                    label = "Encrypted SQLite",
                    pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
    }

    // 3. Shiira Update Card
    item(key = "about_update_card") {
        ShiiraUpdateCard(
            state = updateState,
            autoCheck = autoCheckUpdates,
            showPopup = showUpdatePopup,
            includeBetaUpdates = includeBetaUpdates,
            onCheck = onCheckForUpdates,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onOpenPlay = onOpenPlayListing,
            onSetAutoCheck = onSetAutoCheckUpdates,
            onSetShowPopup = onSetShowUpdatePopup,
            onSetIncludeBetaUpdates = onSetIncludeBetaUpdates,
            onCancelDownload = onCancelUpdateDownload,
            onOpenUpdateSheet = onOpenUpdateSheet,
            onOpenRepository = { onOpenUrl(com.skonester.shiira.browser.data.GitHubCommunityRepository.REPO_URL) }
        )
        Spacer(modifier = Modifier.height(14.dp))
    }

    // 4. Build & environment grouped list (Row 0 unlocks Developer Mode on 7 taps)
    item(key = "about_build_env_list") {
        ExpressiveSettingsSectionTitle("Build & environment")
        val realVersionValue = remember {
            "Shiira ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        }
        val aboutItems = listOf(
            Triple(
                stringResource(R.string.about_app_version_label),
                realVersionValue,
                false
            ),
            Triple(
                stringResource(R.string.about_package_name_label),
                BuildConfig.APPLICATION_ID,
                true
            ),
            Triple(
                "Browser engine",
                geckoEngineDisplay,
                true
            ),
            Triple(
                stringResource(R.string.about_os_label),
                "Android ${Build.VERSION.RELEASE}; ${Build.MODEL}",
                false
            ),
            Triple(
                stringResource(R.string.about_account_storage_label),
                stringResource(R.string.about_account_storage_value),
                false
            )
        )
        aboutItems.forEachIndexed { idx, (label, value, isMono) ->
            ExpressiveGroupedCard(
                index = idx,
                totalCount = aboutItems.size,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (idx == 0) {
                                onApplicationVersionClick()
                            }
                        }
                        .testTag(if (idx == 0) "about_application_version_row" else "about_row_$idx")
                        .padding(horizontal = 20.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = label,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = value,
                            fontSize = if (isMono) 12.5.sp else 13.sp,
                            fontFamily = if (isMono) FontFamily.Monospace else FontFamily.Default,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (idx == 0) {
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            if (idx < aboutItems.lastIndex) Spacer(modifier = Modifier.height(2.dp))
        }

        Spacer(modifier = Modifier.height(10.dp))
        val supportItems = listOf(
            Triple("Based on Bansify Browser", "Original authors: BansifyOfficial & Pawan Kumar Meena (GPL-3.0)", com.skonester.shiira.browser.data.SettingsSubScreen.COMMUNITY_CREDITS),
            Triple("Help & support", "Guides, troubleshooting FAQs & diagnostics", com.skonester.shiira.browser.data.SettingsSubScreen.HELP_SUPPORT),
            Triple(stringResource(R.string.licenses_title), stringResource(R.string.licenses_about_sub), com.skonester.shiira.browser.data.SettingsSubScreen.LICENSES)
        )
        supportItems.forEachIndexed { idx, (title, sub, target) ->
            ExpressiveGroupedCard(
                index = idx,
                totalCount = supportItems.size + 1,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateSubScreen(target) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(text = title, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(text = sub, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(2.dp))
        }

        ExpressiveGroupedCard(
            index = supportItems.size,
            totalCount = supportItems.size + 1,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onReplayOnboarding)
                    .testTag("about_show_onboarding_again_row")
                    .padding(horizontal = 20.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_show_onboarding_again),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.settings_show_onboarding_again_sub),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Made with Expressive Material 3 • Shiira",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
internal fun AboutShiiraHeroIdentityCard() {
    val tokens = ShiiraTokens
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) tokens.DarkContainer else tokens.LightContainer
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary

    Surface(
        shape = tokens.CardShape,
        color = container,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SHIIRA BROWSER",
                    color = accent,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp
                )
                Surface(
                    shape = tokens.FullShape,
                    color = if (isDark) tokens.DarkContainerHigh else tokens.LightContainerHigh
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME}",
                        color = accent,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Shiira logo: the launcher foreground on the launcher background (#15131C).
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(tokens.BadgeShape)
                        .background(androidx.compose.ui.graphics.Color(0xFF15131C)),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = "Shiira",
                        modifier = Modifier.requiredSize(72.dp)
                    )
                }
                Column {
                    Text(
                        text = "Shiira Mobile",
                        color = onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.3).sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "${BuildConfig.APPLICATION_ID} • Fast & Private",
                        color = onVariant,
                        fontSize = 12.5.sp
                    )
                }
            }
        }
    }
}

@Composable
internal fun AboutPastelStatCard(
    icon: ImageVector,
    badge: String,
    value: String,
    label: String,
    pastel: ShiiraPastelPair,
    modifier: Modifier = Modifier
) {
    val tokens = ShiiraTokens
    val isDark = LocalIsDarkBrowserTheme.current
    val container = if (isDark) tokens.DarkContainer else tokens.LightContainer
    val onSurface = if (isDark) tokens.DarkOnSurface else tokens.LightOnSurface
    val onVariant = if (isDark) tokens.DarkOnSurfaceVariant else tokens.LightOnSurfaceVariant

    Surface(
        shape = tokens.CardShape,
        color = container,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(114.dp)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .background(pastel.container, tokens.BadgeShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = pastel.onContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Text(
                    text = badge,
                    color = onVariant,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Column {
                Text(
                    text = value,
                    color = onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.2).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = label,
                    color = onVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
