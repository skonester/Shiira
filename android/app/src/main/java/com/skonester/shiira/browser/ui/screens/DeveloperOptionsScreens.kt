package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.shiiraPastelPair
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeveloperOptionsScreenContent(
    subScreen: SettingsSubScreen,
    settings: BrowserSettings,
    activeTab: BrowserTab,
    deviceDefaultUserAgent: String,
    effectiveUserAgent: String,
    consoleEntries: List<DeveloperModeTools.ConsoleEntry>,
    devErrorEntries: List<DeveloperModeTools.DevErrorEntry>,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onSetMasterEnabled: (Boolean) -> Unit,
    onSetShowDevToolsInMenu: (Boolean) -> Unit = {},
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit,
    onResetDeveloperSettings: () -> Unit,
    onEvaluateConsoleSnippet: (String) -> Unit,
    onClearConsole: () -> Unit,
    onClearDevErrors: () -> Unit,
    onApplyUserAgent: (UserAgentPreset, String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    when (subScreen) {
        SettingsSubScreen.DEVELOPER_OPTIONS -> {
            DeveloperOptionsMainScreen(
                settings = settings,
                onBack = onBack,
                onNavigateSubScreen = onNavigateSubScreen,
                onSetMasterEnabled = onSetMasterEnabled,
                onSetShowDevToolsInMenu = onSetShowDevToolsInMenu,
                onResetDeveloperSettings = onResetDeveloperSettings
            )
        }
        SettingsSubScreen.DEV_REMOTE_DEBUGGING -> {
            DevRemoteDebuggingScreen(
                settings = settings,
                onBack = onBack,
                onSetRemoteDebuggingEnabled = onSetRemoteDebuggingEnabled
            )
        }
        SettingsSubScreen.DEV_JS_CONSOLE -> {
            DevJsConsoleScreen(
                activeTab = activeTab,
                consoleEntries = consoleEntries,
                onBack = onBack,
                onEvaluateSnippet = onEvaluateConsoleSnippet,
                onClearConsole = onClearConsole,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_PAGE_SOURCE -> {
            DevPageSourceScreen(
                activeTab = activeTab,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_DEVICE_INFO -> {
            DevDeviceInfoScreen(
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_USER_AGENT -> {
            DevUserAgentScreen(
                activeTab = activeTab,
                deviceDefaultUserAgent = deviceDefaultUserAgent,
                effectiveUserAgent = effectiveUserAgent,
                onBack = onBack,
                onApplyUserAgent = onApplyUserAgent,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_SITE_DATA -> {
            DevSiteDataScreen(
                activeTab = activeTab,
                onBack = onBack,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.DEV_ERROR_LOG -> {
            DevErrorLogScreen(
                entries = devErrorEntries,
                onBack = onBack,
                onClearErrors = onClearDevErrors,
                onShowSnackbar = onShowSnackbar
            )
        }
        SettingsSubScreen.APP_CRASH_LOGS -> {
            AppCrashLogScreen(
                onBack = onBack,
                onOpenDeviceInfo = { onNavigateSubScreen(SettingsSubScreen.DEV_DEVICE_INFO) },
                onShowSnackbar = onShowSnackbar
            )
        }
        else -> Unit
    }
}

private data class DevOptionMenuRow(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val target: SettingsSubScreen,
    val testTag: String
)

/**
 * Website Developer Options screen:
 * - Toggle 1: "Use developer options" (enable/disable website developer tools anytime)
 * - Toggle 2: "Show shortcut in browser menu" (off by default; adds "Developer tools" to 3-dot menu)
 * - Website-only tools: JavaScript console, View page source, Site data inspector, User-Agent override,
 *   Website network & SSL log, and Remote debugging (`about:debugging`).
 * - App-level crash logs & device diagnostics are separated into [AppCrashLogScreen].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeveloperOptionsMainScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onNavigateSubScreen: (SettingsSubScreen) -> Unit,
    onSetMasterEnabled: (Boolean) -> Unit,
    onSetShowDevToolsInMenu: (Boolean) -> Unit,
    onResetDeveloperSettings: () -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    var showResetConfirm by remember { mutableStateOf(false) }

    val rows = listOf(
        DevOptionMenuRow(
            icon = Icons.Outlined.Terminal,
            title = stringResource(R.string.dev_row_js_console_title),
            description = stringResource(R.string.dev_row_js_console_desc),
            target = SettingsSubScreen.DEV_JS_CONSOLE,
            testTag = "dev_row_js_console"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Code,
            title = stringResource(R.string.dev_row_page_source_title),
            description = stringResource(R.string.dev_row_page_source_desc),
            target = SettingsSubScreen.DEV_PAGE_SOURCE,
            testTag = "dev_row_page_source"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Cookie,
            title = stringResource(R.string.dev_row_site_data_title),
            description = stringResource(R.string.dev_row_site_data_desc),
            target = SettingsSubScreen.DEV_SITE_DATA,
            testTag = "dev_row_site_data"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.Public,
            title = stringResource(R.string.dev_row_user_agent_title),
            description = stringResource(R.string.dev_row_user_agent_desc),
            target = SettingsSubScreen.DEV_USER_AGENT,
            testTag = "dev_row_user_agent"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.ErrorOutline,
            title = "Website network & SSL log",
            description = "Inspect HTTP status errors, SSL certificate failures & blocked requests",
            target = SettingsSubScreen.DEV_ERROR_LOG,
            testTag = "dev_row_error_log"
        ),
        DevOptionMenuRow(
            icon = Icons.Outlined.BugReport,
            title = stringResource(R.string.dev_row_remote_debugging_title),
            description = stringResource(R.string.dev_row_remote_debugging_desc),
            target = SettingsSubScreen.DEV_REMOTE_DEBUGGING,
            testTag = "dev_row_remote_debugging"
        )
    )

    val isDarkDevMain = LocalIsDarkBrowserTheme.current
    val toolsEnabled = settings.developerOptionsEnabled
    // Kept for when the tools are turned on again, but it does nothing while they are off.
    val showInMenu = toolsEnabled && settings.showDeveloperToolsInMenu

    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDarkDevMain,
                        primaryPastel = ShiiraPastelPalette.Cyan,
                        includeTopGradientWash = true
                    )
                }
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "dev_header") {
                ExpressivePastelHeroHeader(
                    title = "Developer tools",
                    subtitle = "Website inspection, JS console, DOM source, cookies & remote debugging",
                    icon = Icons.Outlined.Code,
                    pastel = ShiiraPastelPalette.Cyan,
                    onBack = onBack,
                    backButtonTestTag = "dev_options_back",
                    inScrollableList = true
                )
            }
            // Warning while the tools are on
            if (toolsEnabled) item(key = "dev_warning_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.WarningAmber,
                            contentDescription = stringResource(R.string.dev_options_warning_banner),
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.dev_options_warning_banner),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            // Master switch + Browser menu shortcut toggle (off by default)
            item(key = "dev_master_switch") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ExpressiveGroupedCard(index = 0, totalCount = 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .toggleable(value = toolsEnabled, role = Role.Switch) { onSetMasterEnabled(it) }
                                .testTag("dev_master_switch")
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.dev_options_master_switch_title),
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Enable website developer tools (JS console, page source, cookies & UA)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            ShiiraPillSwitch(
                                checked = settings.developerOptionsEnabled,
                                onCheckedChange = { onSetMasterEnabled(it) }
                            )
                        }
                    }

                    ExpressiveGroupedCard(index = 1, totalCount = 2) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .alpha(if (toolsEnabled) 1f else 0.5f)
                                .toggleable(value = showInMenu, enabled = toolsEnabled, role = Role.Switch) { onSetShowDevToolsInMenu(it) }
                                .testTag("dev_menu_shortcut_switch")
                                .padding(horizontal = 20.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Show shortcut in browser menu",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Show Developer tools option inside the 3-dot browser menu (off by default)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            ShiiraPillSwitch(
                                checked = showInMenu,
                                enabled = toolsEnabled,
                                onCheckedChange = { onSetShowDevToolsInMenu(it) }
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Website Developer tool rows
            itemsIndexed(rows, key = { _, item -> item.testTag }) { index, row ->
                ExpressiveGroupedCard(
                    index = index,
                    totalCount = rows.size,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (toolsEnabled) 1f else 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = toolsEnabled) { onNavigateSubScreen(row.target) }
                            .testTag(row.testTag)
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = row.icon,
                            pastel = shiiraPastelPair(index)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.title,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = row.description,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = row.title,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // GeckoView Native Smoke Test Row
            item(key = "dev_gecko_smoke_test_row") {
                val context = androidx.compose.ui.platform.LocalContext.current
                Spacer(modifier = Modifier.height(14.dp))
                ExpressiveGroupedCard(
                    index = 0,
                    totalCount = 1,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (toolsEnabled) 1f else 0.45f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = toolsEnabled) {
                                runCatching {
                                    val intent = android.content.Intent(
                                        context,
                                        com.skonester.shiira.browser.ui.dev.GeckoSmokeTestActivity::class.java
                                    ).apply {
                                        if (context !is android.app.Activity) {
                                            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                    }
                                    context.startActivity(intent)
                                }
                            }
                            .testTag("dev_row_gecko_smoke_test")
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = Icons.Outlined.Public,
                            pastel = ShiiraPastelPalette.Peach
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "GeckoView Smoke Test",
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Launch isolated Mozilla GeckoRuntime & load example.com in real GeckoView",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "GeckoView Smoke Test",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Red "Reset developer settings" row at the bottom
            item(key = "dev_reset_row") {
                Spacer(modifier = Modifier.height(16.dp))
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showResetConfirm = true }
                            .testTag("dev_reset_settings_row")
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(ShiiraTokens.BadgeShape)
                                .background(MaterialTheme.colorScheme.errorContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.RestartAlt,
                                contentDescription = stringResource(R.string.dev_reset_title),
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_reset_title),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.dev_reset_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.dev_reset_confirm_title)) },
            text = { Text(stringResource(R.string.dev_reset_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResetConfirm = false
                        onResetDeveloperSettings()
                    },
                    modifier = Modifier.testTag("dev_reset_confirm_button")
                ) {
                    Text(
                        text = stringResource(R.string.dev_reset_action),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
