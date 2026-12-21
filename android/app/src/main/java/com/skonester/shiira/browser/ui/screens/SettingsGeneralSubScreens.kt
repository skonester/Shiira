package com.skonester.shiira.browser.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.WebNotificationManager
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SearchBarPosition
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.data.SitePermissionDecision
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import kotlin.math.roundToInt

internal fun LazyListScope.settingsHomepageItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = ShiiraTokens
    item {
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.state_on),
            subtitle = stringResource(R.string.homepage_show_button_subtitle),
            checked = settings.homepageEnabled,
            icon = Icons.Outlined.Home,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(homepageEnabled = enabled) }
            }
        )
        if (settings.homepageEnabled) {
            Spacer(modifier = Modifier.height(14.dp))
            ExpressiveSettingsSectionTitle(stringResource(R.string.homepage_open_this_page))
            ExpressiveRadioCard(
                index = 0,
                totalCount = 2,
                title = stringResource(R.string.homepage_shiira_title),
                subtitle = stringResource(R.string.homepage_shiira_subtitle),
                selected = !settings.useCustomHomepage,
                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = false) } }
            )
            Spacer(modifier = Modifier.height(2.dp))
            ExpressiveRadioCard(
                index = 1,
                totalCount = 2,
                title = stringResource(R.string.homepage_custom_address_title),
                subtitle = null,
                selected = settings.useCustomHomepage,
                onSelect = { onUpdateSettings { it.copy(useCustomHomepage = true) } }
            )
            if (settings.useCustomHomepage) {
                var urlDraft by remember(settings.customHomepageUrl) {
                    mutableStateOf(settings.customHomepageUrl)
                }
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = urlDraft,
                    onValueChange = { value ->
                        urlDraft = value
                        onUpdateSettings { it.copy(customHomepageUrl = value) }
                    },
                    label = { Text(stringResource(R.string.homepage_url_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Home search bar position")
        SearchBarPosition.entries.forEachIndexed { idx, pos ->
            ExpressiveRadioCard(
                index = idx,
                totalCount = SearchBarPosition.entries.size,
                title = pos.label,
                subtitle = pos.description,
                selected = settings.searchBarPosition == pos,
                onSelect = { onUpdateSettings { it.copy(searchBarPosition = pos) } }
            )
            if (idx < SearchBarPosition.entries.lastIndex) {
                Spacer(modifier = Modifier.height(2.dp))
            }
        }

        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Home action toolbar")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = "Home toolbar at bottom",
            subtitle = "Move Home, Profile, Tabs, and Menu bar to the bottom for one-handed use",
            checked = settings.homeToolbarPosition == com.skonester.shiira.browser.data.AddressBarPosition.BOTTOM,
            icon = Icons.Outlined.Home,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_homepage_toolbar_bottom_switch",
            onCheckedChange = { moveBottom ->
                onUpdateSettings {
                    it.copy(
                        homeToolbarPosition = if (moveBottom) {
                            com.skonester.shiira.browser.data.AddressBarPosition.BOTTOM
                        } else {
                            com.skonester.shiira.browser.data.AddressBarPosition.TOP
                        }
                    )
                }
            }
        )

        Spacer(modifier = Modifier.height(18.dp))
        ExpressiveSettingsSectionTitle("Home page cards")
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 4,
            title = stringResource(R.string.settings_ntp_shortcuts_title),
            subtitle = stringResource(R.string.settings_ntp_shortcuts_subtitle),
            checked = settings.showNtpShortcuts,
            icon = Icons.Outlined.Language,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_ntp_shortcuts_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpShortcuts = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 4,
            title = stringResource(R.string.settings_ntp_bookmarks_title),
            subtitle = stringResource(R.string.settings_ntp_bookmarks_subtitle),
            checked = settings.showNtpBookmarks,
            icon = Icons.Outlined.BookmarkBorder,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_ntp_bookmarks_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpBookmarks = v) }
            }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 4,
            title = stringResource(R.string.settings_ntp_discover_title),
            subtitle = stringResource(R.string.settings_ntp_discover_subtitle),
            checked = settings.showNtpDiscover,
            icon = Icons.Outlined.Newspaper,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_ntp_discover_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(showNtpDiscover = v) }
            }
        )
    }
}

internal fun isIgnoringBatteryOptimizationsSafe(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return runCatching { pm.isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)
}

internal fun openBatteryOptimizationSettings(context: Context) {
    val batteryIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val appDetailsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        if (batteryIntent.resolveActivity(context.packageManager) != null) {
            context.startActivity(batteryIntent)
        } else {
            context.startActivity(appDetailsIntent)
        }
    }.onFailure {
        runCatching { context.startActivity(appDetailsIntent) }
    }
}

internal fun LazyListScope.settingsTabsItems(
    context: Context,
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = ShiiraTokens
    item {
        val lifecycleOwner = LocalLifecycleOwner.current
        var isBatteryUnrestricted by remember(context) {
            mutableStateOf(isIgnoringBatteryOptimizationsSafe(context))
        }
        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    isBatteryUnrestricted = isIgnoringBatteryOptimizationsSafe(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_behavior_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.tabs_external_links_title),
            subtitle = stringResource(R.string.tabs_external_links_subtitle),
            checked = settings.openExternalLinksInNewTab,
            icon = Icons.Outlined.OpenInNew,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_tabs_external_new_tab_switch",
            onCheckedChange = { v ->
                onUpdateSettings { it.copy(openExternalLinksInNewTab = v) }
            }
        )
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_external_apps_section))
        val externalAppOptions = listOf(
            Triple(
                com.skonester.shiira.browser.data.ExternalAppLinksMode.ALWAYS_OPEN,
                R.string.tabs_external_apps_always_open_title to R.string.tabs_external_apps_always_open_subtitle,
                "settings_external_apps_always_open"
            ),
            Triple(
                com.skonester.shiira.browser.data.ExternalAppLinksMode.ALWAYS_ASK,
                R.string.tabs_external_apps_always_ask_title to R.string.tabs_external_apps_always_ask_subtitle,
                "settings_external_apps_always_ask"
            ),
            Triple(
                com.skonester.shiira.browser.data.ExternalAppLinksMode.NEVER_OPEN,
                R.string.tabs_external_apps_never_open_title to R.string.tabs_external_apps_never_open_subtitle,
                "settings_external_apps_never_open"
            )
        )
        externalAppOptions.forEachIndexed { idx, (mode, labelResPair, tag) ->
            ExpressiveRadioCard(
                index = idx,
                totalCount = externalAppOptions.size,
                title = stringResource(labelResPair.first),
                subtitle = stringResource(labelResPair.second),
                selected = settings.externalAppLinksMode == mode,
                testTag = tag,
                onSelect = { onUpdateSettings { it.copy(externalAppLinksMode = mode) } }
            )
            if (idx < externalAppOptions.lastIndex) Spacer(modifier = Modifier.height(2.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_auto_close_section))
        val options = listOf(
            0 to stringResource(R.string.tabs_auto_close_never),
            7 to stringResource(R.string.tabs_auto_close_days_fmt, 7),
            14 to stringResource(R.string.tabs_auto_close_days_fmt, 14),
            21 to stringResource(R.string.tabs_auto_close_days_fmt, 21)
        )
        options.forEachIndexed { idx, (days, label) ->
            ExpressiveRadioCard(
                index = idx,
                totalCount = options.size,
                title = label,
                subtitle = null,
                selected = settings.autoCloseTabsDays == days,
                onSelect = { onUpdateSettings { it.copy(autoCloseTabsDays = days) } }
            )
            if (idx < options.lastIndex) Spacer(modifier = Modifier.height(2.dp))
        }
        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.tabs_background_protection_section))
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 1,
            title = stringResource(R.string.tabs_battery_protection_title),
            subtitle = if (isBatteryUnrestricted) {
                stringResource(R.string.tabs_battery_unrestricted_subtitle)
            } else {
                stringResource(R.string.tabs_battery_optimized_subtitle)
            },
            icon = Icons.Outlined.BatteryChargingFull,
            pastel = if (isBatteryUnrestricted) {
                ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)
            } else {
                ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach)
            },
            testTag = "settings_tabs_battery_protection_row",
            onClick = { openBatteryOptimizationSettings(context) }
        )
    }
}

internal fun openAppNotificationSettings(context: Context) {
    val appNotifIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    } else {
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    runCatching { context.startActivity(appNotifIntent) }
}

internal fun LazyListScope.settingsNotificationsItems(
    context: Context,
    settings: BrowserSettings,
    sitePermissionDecisions: List<SitePermissionDecision>,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onToggleSiteNotification: (String, Boolean) -> Unit,
    onForgetSitePermission: (String, SitePermission) -> Unit,
    onRequestOsNotificationPermission: ((Boolean) -> Unit) -> Unit,
    onOpenUrl: (String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val tokens = ShiiraTokens
    val testSentMsg = context.getString(R.string.notifications_test_sent_snackbar)
    val testBlockedMsg = context.getString(R.string.notifications_test_blocked_snackbar)
    item(key = "notifications_full_panel") {
        val lifecycleOwner = LocalLifecycleOwner.current
        var osNotifAllowed by remember(context) {
            mutableStateOf(WebNotificationManager.canPostNotifications(context))
        }
        DisposableEffect(lifecycleOwner, context) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }

        val recentWebNotifications by WebNotificationManager.recentNotifications.collectAsStateWithLifecycle()
        val siteNotifRules = remember(sitePermissionDecisions) {
            sitePermissionDecisions.filter { it.permission == SitePermission.NOTIFICATIONS }
        }

        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_system_section))
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 1,
            title = stringResource(
                if (osNotifAllowed) R.string.notifications_system_allowed_title
                else R.string.notifications_system_blocked_title
            ),
            subtitle = stringResource(
                if (osNotifAllowed) R.string.notifications_system_allowed_subtitle
                else R.string.notifications_system_blocked_subtitle
            ),
            icon = if (osNotifAllowed) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
            pastel = if (osNotifAllowed) {
                ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint)
            } else {
                ShiiraPastelPair(tokens.CardRose, tokens.OnCardRose)
            },
            testTag = "settings_notifications_os_status",
            onClick = {
                val needRuntimeAsk = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) != PackageManager.PERMISSION_GRANTED
                if (needRuntimeAsk) {
                    onRequestOsNotificationPermission { granted ->
                        osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                        if (!granted) {
                            openAppNotificationSettings(context)
                        }
                    }
                } else {
                    openAppNotificationSettings(context)
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_privacy_section))
        NotificationPrivacyNoticeCard(
            title = stringResource(R.string.notifications_privacy_card_title),
            body = stringResource(R.string.notifications_privacy_card_body),
            footnote = stringResource(R.string.notifications_privacy_card_footnote),
            testTag = "settings_notifications_privacy_notice"
        )
        Spacer(modifier = Modifier.height(6.dp))
        BackgroundReportChecksSwitchCard(
            checked = settings.backgroundReportChecksEnabled,
            onCheckedChange = { enabled ->
                onUpdateSettings { it.copy(backgroundReportChecksEnabled = enabled) }
                com.skonester.shiira.browser.browser.ReportReplyCheckJobService.syncSchedule(context, enabled)
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_website_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 5,
            title = stringResource(R.string.notifications_show_title),
            subtitle = stringResource(R.string.notifications_show_sites_subtitle),
            checked = settings.notificationsEnabled,
            icon = Icons.Outlined.Notifications,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_notifications_master_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(notificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 5,
            title = stringResource(R.string.notifications_quiet_prompts_title),
            subtitle = stringResource(R.string.notifications_quiet_prompts_subtitle),
            checked = settings.quietNotificationPrompts,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.NotificationsOff,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_notifications_quiet_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(quietNotificationPrompts = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 5,
            title = stringResource(R.string.notifications_sound_title),
            subtitle = stringResource(R.string.notifications_sound_subtitle),
            checked = settings.webNotificationSoundEnabled,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.VolumeUp,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            testTag = "settings_notifications_sound_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(webNotificationSoundEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 3,
            totalCount = 5,
            title = stringResource(R.string.notifications_vibrate_title),
            subtitle = stringResource(R.string.notifications_vibrate_subtitle),
            checked = settings.webNotificationVibrateEnabled,
            enabled = settings.notificationsEnabled && settings.webNotificationSoundEnabled,
            icon = Icons.Outlined.Vibration,
            pastel = ShiiraPastelPair(tokens.CardPurple, tokens.OnCardPurple),
            testTag = "settings_notifications_vibrate_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(webNotificationVibrateEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 4,
            totalCount = 5,
            title = stringResource(R.string.notifications_incognito_redact_title),
            subtitle = stringResource(R.string.notifications_incognito_redact_subtitle),
            checked = settings.incognitoHideNotificationContent,
            enabled = settings.notificationsEnabled,
            icon = Icons.Outlined.VisibilityOff,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_notifications_incognito_redact_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(incognitoHideNotificationContent = v) } }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_browser_section))
        ExpressiveSwitchCard(
            index = 0,
            totalCount = 3,
            title = stringResource(R.string.notifications_downloads_title),
            subtitle = stringResource(R.string.notifications_downloads_subtitle),
            checked = settings.downloadNotificationsEnabled,
            icon = Icons.Outlined.Download,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            testTag = "settings_notifications_downloads_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(downloadNotificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 3,
            title = stringResource(R.string.notifications_updates_title),
            subtitle = stringResource(R.string.notifications_updates_subtitle),
            checked = settings.updateNotificationsEnabled,
            icon = Icons.Outlined.SystemUpdate,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            testTag = "settings_notifications_updates_switch",
            onCheckedChange = { v -> onUpdateSettings { it.copy(updateNotificationsEnabled = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSettingsCardRow(
            index = 2,
            totalCount = 3,
            title = stringResource(R.string.notifications_test_title),
            subtitle = stringResource(R.string.notifications_test_subtitle),
            icon = Icons.Outlined.Campaign,
            pastel = ShiiraPastelPair(tokens.CardPeach, tokens.OnCardPeach),
            testTag = "settings_notifications_test_button",
            onClick = {
                if (WebNotificationManager.postTestNotification(context, settings)) {
                    onShowSnackbar(testSentMsg)
                } else {
                    onRequestOsNotificationPermission { granted ->
                        osNotifAllowed = WebNotificationManager.canPostNotifications(context)
                        if (granted && WebNotificationManager.postTestNotification(context, settings)) {
                            onShowSnackbar(testSentMsg)
                        } else {
                            onShowSnackbar(testBlockedMsg)
                        }
                    }
                }
            }
        )

        Spacer(modifier = Modifier.height(14.dp))
        ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_sites_section))
        if (siteNotifRules.isEmpty()) {
            ExpressiveGroupedCard(index = 0, totalCount = 1, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.notifications_sites_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            siteNotifRules.forEachIndexed { idx, decision ->
                ExpressiveGroupedCard(
                    index = idx,
                    totalCount = siteNotifRules.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = decision.origin,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    if (decision.granted) R.string.site_permission_status_allowed
                                    else R.string.site_permission_status_blocked
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (decision.granted) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }
                        ShiiraPillSwitch(
                            checked = decision.granted,
                            onCheckedChange = { allow ->
                                ShiiraFeedback.selection()
                                onToggleSiteNotification(decision.origin, allow)
                            }
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                onForgetSitePermission(decision.origin, SitePermission.NOTIFICATIONS)
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = stringResource(R.string.remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                if (idx < siteNotifRules.lastIndex) Spacer(modifier = Modifier.height(2.dp))
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveSettingsSectionTitle(stringResource(R.string.notifications_recent_section))
            if (recentWebNotifications.isNotEmpty()) {
                TextButton(
                    onClick = {
                        ShiiraFeedback.click()
                        WebNotificationManager.clearRecentNotifications()
                    }
                ) {
                    Text(stringResource(R.string.clear_all))
                }
            }
        }
        if (recentWebNotifications.isEmpty()) {
            ExpressiveGroupedCard(index = 0, totalCount = 1, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.notifications_recent_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val previewList = recentWebNotifications.take(10)
            previewList.forEachIndexed { idx, notif ->
                ExpressiveGroupedCard(
                    index = idx,
                    totalCount = previewList.size,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = notif.sourceUrl.isNotBlank()) {
                                ShiiraFeedback.click()
                                onOpenUrl(notif.sourceUrl)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = notif.host,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (notif.wasSilent) {
                                Text(
                                    text = "Silent",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = notif.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (notif.text.isNotBlank()) {
                            Text(
                                text = notif.text,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (idx < previewList.lastIndex) Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

internal fun LazyListScope.settingsAccessibilityItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = ShiiraTokens
    item {
        ExpressiveGroupedCard(index = 0, totalCount = 3) {
            val safeZoom = settings.textZoomPercent.coerceIn(50, 200)
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.accessibility_text_scaling_title, safeZoom),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${safeZoom}%",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Slider(
                    value = safeZoom.toFloat(),
                    onValueChange = { v ->
                        val snapped = (v / 5f).roundToInt() * 5
                        onUpdateSettings { it.copy(textZoomPercent = snapped.coerceIn(50, 200)) }
                    },
                    valueRange = 50f..200f,
                    steps = 29
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.accessibility_text_scaling_preview),
                    fontSize = (14f * (safeZoom / 100f)).sp,
                    lineHeight = (20f * (safeZoom / 100f)).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 3,
            title = stringResource(R.string.accessibility_force_zoom_title),
            subtitle = stringResource(R.string.accessibility_force_zoom_subtitle),
            checked = settings.forceEnableZoom,
            icon = Icons.Outlined.FormatSize,
            pastel = ShiiraPastelPair(tokens.CardBlue, tokens.OnCardBlue),
            onCheckedChange = { v -> onUpdateSettings { it.copy(forceEnableZoom = v) } }
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 2,
            totalCount = 3,
            title = stringResource(R.string.accessibility_simplified_view_title),
            subtitle = stringResource(R.string.accessibility_simplified_view_subtitle),
            checked = settings.simplifiedViewEnabled,
            icon = Icons.Outlined.Accessibility,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(simplifiedViewEnabled = v) } }
        )
    }
}

internal fun LazyListScope.settingsDownloadsItems(
    settings: BrowserSettings,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit
) {
    val tokens = ShiiraTokens
    item {
        ExpressiveSettingsCardRow(
            index = 0,
            totalCount = 2,
            title = stringResource(R.string.downloads_location_title),
            subtitle = stringResource(R.string.downloads_location_path),
            icon = Icons.Outlined.Download,
            pastel = ShiiraPastelPair(tokens.CardCyan, tokens.OnCardCyan),
            onClick = {}
        )
        Spacer(modifier = Modifier.height(2.dp))
        ExpressiveSwitchCard(
            index = 1,
            totalCount = 2,
            title = stringResource(R.string.downloads_ask_where_title),
            subtitle = stringResource(R.string.downloads_ask_where_subtitle),
            checked = settings.askWhereToSaveDownloads,
            icon = Icons.Outlined.CheckCircle,
            pastel = ShiiraPastelPair(tokens.CardMint, tokens.OnCardMint),
            onCheckedChange = { v -> onUpdateSettings { it.copy(askWhereToSaveDownloads = v) } }
        )
    }
}
