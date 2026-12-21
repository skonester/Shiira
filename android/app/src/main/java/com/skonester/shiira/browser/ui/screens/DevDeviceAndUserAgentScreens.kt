package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.browser.UserAgentUtils
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.UserAgentPreset
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

private data class DiagnosticRowItem(
    val label: String,
    val value: String
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun DevDeviceInfoScreen(
    deviceDefaultUserAgent: String,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current

    val diagnostics = remember(context) {
        DeveloperModeTools.collectDiagnostics(context)
    }

    val supportedYes = stringResource(R.string.dev_feature_supported)
    val supportedNo = stringResource(R.string.dev_feature_not_supported)
    val copiedItemMsg = stringResource(R.string.dev_info_copied_item)
    val copiedAllMsg = stringResource(R.string.dev_info_copied_all)
    val orientationLabel = if (diagnostics.isLandscape) "Landscape" else "Portrait"

    val appRows = listOf(
        DiagnosticRowItem(
            stringResource(R.string.dev_info_app_version),
            "${diagnostics.versionName} (${diagnostics.versionCode})"
        ),
        DiagnosticRowItem(stringResource(R.string.dev_info_package_name), diagnostics.packageName),
        DiagnosticRowItem(stringResource(R.string.dev_info_install_source), diagnostics.installSource),
        DiagnosticRowItem(stringResource(R.string.dev_info_signature_sha256), diagnostics.signatureSha256Prefix),
        DiagnosticRowItem(stringResource(R.string.dev_info_abi_list), diagnostics.abiList)
    )

    val engineRows = listOf(
        DiagnosticRowItem(
            "Rendering Engine",
            "Mozilla GeckoView (${com.skonester.shiira.browser.browser.GeckoEngineController.GECKO_RELEASE_VERSION})"
        ),
        DiagnosticRowItem(
            "GeckoView Runtime",
            if (diagnostics.nativeGeckoRuntime) {
                "Native GeckoRuntime (${diagnostics.runtimeStatus})"
            } else {
                "GeckoView Runtime Unavailable"
            }
        ),
        DiagnosticRowItem("Installed WebExtensions", "${diagnostics.loadedExtensionsCount} active"),
        DiagnosticRowItem(
            "Live Sessions / RAM Pool",
            "${diagnostics.liveSessionsCount} live / ${diagnostics.liveSessionCapacity} max in RAM (${diagnostics.hibernatedStatesCount} hibernated states)"
        ),
        DiagnosticRowItem(
            "Session Lifecycle Telemetry",
            "hibernations=${diagnostics.totalHibernations}, restores=${diagnostics.restoreStateHits}, kills=${diagnostics.totalKills}, crashes=${diagnostics.totalCrashes}, watchdogs=${diagnostics.watchdogFallbacks}"
        ),
        DiagnosticRowItem(
            "Last Tab Switch to Paint",
            if (diagnostics.lastSwitchToPaintMs > 0L) "${diagnostics.lastSwitchToPaintMs} ms" else "N/A"
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_default_ua),
            deviceDefaultUserAgent.ifBlank { diagnostics.defaultUserAgent }
        )
    )

    val screenRows = listOf(
        DiagnosticRowItem(
            stringResource(R.string.dev_info_screen_dp),
            diagnostics.screenDp
        ),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_density),
            "${diagnostics.screenDensityDpi} (${diagnostics.screenDpr})"
        ),
        DiagnosticRowItem(stringResource(R.string.dev_info_refresh_rate), diagnostics.refreshRateHz),
        DiagnosticRowItem(stringResource(R.string.dev_info_orientation), orientationLabel)
    )

    val deviceRows = listOf(
        DiagnosticRowItem(stringResource(R.string.dev_info_manufacturer), diagnostics.manufacturer),
        DiagnosticRowItem(stringResource(R.string.dev_info_model), diagnostics.model),
        DiagnosticRowItem(
            stringResource(R.string.dev_info_android_version),
            "Android ${diagnostics.androidVersion} (SDK ${diagnostics.sdkLevel})"
        )
    )

    val featureRows = listOf(
        DiagnosticRowItem(
            "Preferred Color Scheme (Dark Mode)",
            if (diagnostics.darkModeSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            "Enhanced Tracking Protection (ETP)",
            if (diagnostics.trackingProtectionSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            "WebExtensions API (XPI)",
            if (diagnostics.webExtensionsSupported) supportedYes else supportedNo
        ),
        DiagnosticRowItem(
            "Native PDF Export (saveAsPdf)",
            if (diagnostics.saveAsPdfSupported) supportedYes else supportedNo
        )
    )

    val sections = listOf(
        stringResource(R.string.dev_info_section_app) to appRows,
        stringResource(R.string.dev_info_section_engine) to engineRows,
        stringResource(R.string.dev_info_section_screen) to screenRows,
        stringResource(R.string.dev_info_section_device) to deviceRows,
        stringResource(R.string.dev_info_section_features) to featureRows
    )

    fun copyAllAsText() {
        val sb = StringBuilder()
        sections.forEach { (sectionTitle, items) ->
            sb.appendLine("=== $sectionTitle ===")
            items.forEach { row ->
                sb.appendLine("${row.label}: ${row.value}")
            }
            sb.appendLine()
        }
        copyTextToClipboard(context, "device_info", sb.toString().trim())
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = "Device info",
                onBack = onBack,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.dev_info_copy_all_action),
                        onClick = { copyAllAsText() },
                        modifier = Modifier.testTag("dev_info_copy_all_button")
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            sections.forEach { (sectionTitle, items) ->
                item(key = "section_$sectionTitle") {
                    Spacer(modifier = Modifier.height(8.dp))
                    ExpressiveSettingsSectionTitle(sectionTitle)
                }
                itemsIndexed(items, key = { _, row -> "${sectionTitle}_${row.label}" }) { index, row ->
                    ExpressiveGroupedCard(index = index, totalCount = items.size) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        copyTextToClipboard(context, row.label, row.value)
                                        onShowSnackbar(copiedItemMsg)
                                    },
                                    onLongClick = {
                                        copyTextToClipboard(context, row.label, row.value)
                                        onShowSnackbar(copiedItemMsg)
                                    }
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = row.label,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = row.value,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = stringResource(R.string.dev_action_copy),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevUserAgentScreen(
    activeTab: BrowserTab,
    deviceDefaultUserAgent: String,
    effectiveUserAgent: String,
    onBack: () -> Unit,
    onApplyUserAgent: (UserAgentPreset, String) -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current

    var selectedPreset by remember(activeTab.id, activeTab.userAgentPreset) {
        mutableStateOf(activeTab.userAgentPreset)
    }
    var customDraft by remember(activeTab.id, activeTab.customUserAgent) {
        mutableStateOf(
            activeTab.customUserAgent.ifBlank { deviceDefaultUserAgent }
        )
    }

    val appliedMsg = stringResource(R.string.dev_ua_applied_snackbar)
    val copiedMsg = stringResource(R.string.dev_info_copied_item)

    val presets = listOf(
        UserAgentPreset.DEFAULT to stringResource(R.string.dev_ua_preset_default),
        UserAgentPreset.CHROME_ANDROID to stringResource(R.string.dev_ua_preset_chrome_android),
        UserAgentPreset.DESKTOP_CHROME to stringResource(R.string.dev_ua_preset_desktop_chrome),
        UserAgentPreset.FIREFOX_ANDROID to "Firefox Android (GeckoView ${GeckoEngineController.GECKO_RELEASE_VERSION})",
        UserAgentPreset.DESKTOP_FIREFOX to "Desktop Firefox (GeckoView ${GeckoEngineController.GECKO_RELEASE_VERSION})",
        UserAgentPreset.CUSTOM to stringResource(R.string.dev_ua_preset_custom)
    )

    val isDarkUa = LocalIsDarkBrowserTheme.current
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
                        isDark = isDarkUa,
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
            item(key = "ua_header") {
                ExpressivePastelHeroHeader(
                    title = "User agent",
                    subtitle = stringResource(R.string.dev_row_user_agent_desc),
                    icon = Icons.Outlined.Public,
                    pastel = ShiiraPastelPalette.Cyan,
                    onBack = onBack,
                    inScrollableList = true
                )
            }
            item(key = "ua_scope_notice") {
                Text(
                    text = stringResource(R.string.dev_ua_active_tab_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            }

            itemsIndexed(presets) { index, (preset, label) ->
                ExpressiveGroupedCard(index = index, totalCount = presets.size) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedPreset = preset
                                if (preset != UserAgentPreset.CUSTOM) {
                                    onApplyUserAgent(preset, "")
                                    onShowSnackbar(appliedMsg)
                                } else if (UserAgentUtils.isValidCustomUserAgent(customDraft)) {
                                    onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                    onShowSnackbar(appliedMsg)
                                }
                            }
                            .testTag("dev_ua_preset_${preset.name.lowercase()}")
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedPreset == preset,
                            onClick = {
                                selectedPreset = preset
                                if (preset != UserAgentPreset.CUSTOM) {
                                    onApplyUserAgent(preset, "")
                                    onShowSnackbar(appliedMsg)
                                } else if (UserAgentUtils.isValidCustomUserAgent(customDraft)) {
                                    onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                    onShowSnackbar(appliedMsg)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (selectedPreset == UserAgentPreset.CUSTOM) {
                item(key = "ua_custom_editor") {
                    val isValid = UserAgentUtils.isValidCustomUserAgent(customDraft)
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = customDraft,
                                onValueChange = { customDraft = it },
                                label = { Text(stringResource(R.string.dev_ua_custom_field_label)) },
                                isError = !isValid,
                                supportingText = {
                                    if (!isValid) {
                                        Text(stringResource(R.string.dev_ua_custom_invalid_error))
                                    }
                                },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dev_ua_custom_input")
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = {
                                        onApplyUserAgent(UserAgentPreset.CUSTOM, customDraft)
                                        onShowSnackbar(appliedMsg)
                                    },
                                    enabled = isValid,
                                    modifier = Modifier.testTag("dev_ua_apply_custom_button")
                                ) {
                                    Text(stringResource(R.string.dev_ua_apply_action))
                                }
                                OutlinedButton(
                                    onClick = {
                                        selectedPreset = UserAgentPreset.DEFAULT
                                        customDraft = deviceDefaultUserAgent
                                        onApplyUserAgent(UserAgentPreset.DEFAULT, "")
                                        onShowSnackbar(appliedMsg)
                                    },
                                    modifier = Modifier.testTag("dev_ua_reset_default_button")
                                ) {
                                    Text(stringResource(R.string.dev_ua_reset_default_action))
                                }
                            }
                        }
                    }
                }
            } else if (selectedPreset != UserAgentPreset.DEFAULT) {
                item(key = "ua_reset_quick") {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            selectedPreset = UserAgentPreset.DEFAULT
                            onApplyUserAgent(UserAgentPreset.DEFAULT, "")
                            onShowSnackbar(appliedMsg)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dev_ua_reset_default_button")
                    ) {
                        Text(stringResource(R.string.dev_ua_reset_default_action))
                    }
                }
            }

            item(key = "ua_effective_preview") {
                Spacer(modifier = Modifier.height(14.dp))
                ExpressiveSettingsSectionTitle(stringResource(R.string.dev_ua_effective_section))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            copyTextToClipboard(context, "user_agent", effectiveUserAgent)
                            onShowSnackbar(copiedMsg)
                        }
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        SelectionContainer {
                            Text(
                                text = effectiveUserAgent,
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    lineHeight = 18.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}
