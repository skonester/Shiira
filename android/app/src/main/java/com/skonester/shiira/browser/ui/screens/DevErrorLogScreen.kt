package com.skonester.shiira.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.ExpressiveTopHeader
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Website Network, HTTP & SSL Error Log screen inside Website Developer Options.
 * Strictly displays website loading errors (no app crash logs or crash recovery preview).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevErrorLogScreen(
    entries: List<DeveloperModeTools.DevErrorEntry>,
    onBack: () -> Unit,
    onClearErrors: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    val expandedIds = remember { mutableStateListOf<Long>() }

    val copiedAllMsg = stringResource(R.string.dev_error_log_copied_all)
    val clearedMsg = stringResource(R.string.dev_error_log_cleared)
    val hasAnyLogs = entries.isNotEmpty()

    fun copyAll() {
        val webErrorsText = entries.joinToString("\n") { e ->
            val ts = DeveloperModeTools.formatTimestamp(e.timestampMs)
            "[$ts] [${e.type.badgeLabel}] ${e.code} (${e.description}) - ${e.url}"
        }
        copyTextToClipboard(context, "dev_error_log", webErrorsText)
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = "Network log",
                onBack = onBack,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.dev_action_copy_all),
                        onClick = { copyAll() },
                        enabled = hasAnyLogs,
                        modifier = Modifier.testTag("dev_error_log_copy_all")
                    )
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.dev_action_clear),
                        onClick = {
                            onClearErrors()
                            onShowSnackbar(clearedMsg)
                        },
                        enabled = hasAnyLogs,
                        modifier = Modifier.testTag("dev_error_log_clear"),
                        pastel = ShiiraPastelPalette.Rose
                    )
                }
            )
        }
    ) { innerPadding ->
        if (!hasAnyLogs) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No website network or SSL errors recorded",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "web_errors_section_title") {
                    Text(
                        text = "WEBSITE NETWORK / SSL / HTTP LOGS (${entries.size})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }

                items(entries, key = { it.id }) { entry ->
                    val isExpanded = expandedIds.contains(entry.id)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (isExpanded) expandedIds.remove(entry.id) else expandedIds.add(entry.id)
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.errorContainer
                                ) {
                                    Text(
                                        text = entry.type.badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = entry.code,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = DeveloperModeTools.formatTimestamp(entry.timestampMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (entry.description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (entry.url.isNotBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.url,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = if (isExpanded) Int.MAX_VALUE else 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Separated App Crash Logs & Runtime Diagnostics screen (completely independent from Website
 * Developer Options). Displays Shiira Crash Guardian status, captured app crash stack traces,
 * Crash Recovery Screen preview, and a link to Device & Engine runtime diagnostics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppCrashLogScreen(
    onBack: () -> Unit,
    onOpenDeviceInfo: () -> Unit,
    onShowSnackbar: (String) -> Unit
) {
    val canvasBg = expressiveCanvasColor()
    val context = LocalContext.current
    val expandedCrashIds = remember { mutableStateListOf<Long>() }
    val crashReports by ShiiraCrashGuardian.reportsFlow.collectAsState()

    val copiedAllMsg = stringResource(R.string.dev_error_log_copied_all)
    val clearedMsg = stringResource(R.string.dev_error_log_cleared)
    val hasAnyLogs = crashReports.isNotEmpty()

    fun copyAll() {
        val crashText = crashReports.joinToString("\n\n") { it.formatFullReport() }
        copyTextToClipboard(context, "app_crash_log", crashText)
        onShowSnackbar(copiedAllMsg)
    }

    Scaffold(
        containerColor = canvasBg,
        topBar = {
            ExpressiveTopHeader(
                title = "Crash logs",
                onBack = onBack,
                actions = {
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.Visibility,
                        contentDescription = "Preview Crash Recovery Screen",
                        onClick = { ShiiraCrashGuardian.launchPreviewCrashScreen(context) },
                        enabled = true,
                        modifier = Modifier.testTag("dev_error_log_preview_crash_screen")
                    )
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.dev_action_copy_all),
                        onClick = { copyAll() },
                        enabled = hasAnyLogs,
                        modifier = Modifier.testTag("app_crash_log_copy_all")
                    )
                    com.skonester.shiira.browser.ui.components.ExpressiveHeaderScallopAction(
                        icon = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.dev_action_clear),
                        onClick = {
                            ShiiraCrashGuardian.clearAllReports(context)
                            onShowSnackbar(clearedMsg)
                        },
                        enabled = hasAnyLogs,
                        modifier = Modifier.testTag("app_crash_log_clear"),
                        pastel = ShiiraPastelPalette.Rose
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
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "crash_guardian_status_card") {
                CrashGuardianStatusCard(
                    crashCount = crashReports.size,
                    onPreviewCrashScreen = {
                        ShiiraCrashGuardian.launchPreviewCrashScreen(context)
                    }
                )
            }

            item(key = "device_runtime_info_card") {
                ExpressiveGroupedCard(index = 0, totalCount = 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenDeviceInfo() }
                            .testTag("app_crash_open_device_info")
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressivePastelIconBadge(
                            icon = Icons.Outlined.Devices,
                            pastel = ShiiraPastelPalette.Cyan
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dev_row_device_info_title),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.dev_row_device_info_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (crashReports.isEmpty()) {
                item(key = "no_crashes_empty") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No uncaught app crashes recorded on this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                item(key = "crash_reports_section_title") {
                    Text(
                        text = "APP CRASH & RUNTIME GUARDIAN REPORTS (${crashReports.size})",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                    )
                }
                items(crashReports, key = { "crash_${it.id}" }) { report ->
                    val isExpanded = expandedCrashIds.contains(report.id)
                    CrashReportItemCard(
                        report = report,
                        isExpanded = isExpanded,
                        onToggleExpand = {
                            if (isExpanded) {
                                expandedCrashIds.remove(report.id)
                            } else {
                                expandedCrashIds.add(report.id)
                            }
                        },
                        onCopyReport = {
                            copyTextToClipboard(
                                context,
                                "shiira_crash_report",
                                report.formatFullReport()
                            )
                            onShowSnackbar("Crash report copied to clipboard")
                        },
                        onReportGitHub = {
                            val url = ShiiraCrashGuardian.buildGitHubIssueUrl(report)
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CrashGuardianStatusCard(
    crashCount: Int,
    onPreviewCrashScreen: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.HealthAndSafety,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Shiira Crash Guardian Active",
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (crashCount == 0) {
                        "Intercepts runtime crashes & shows exact file/line recovery screen"
                    } else {
                        "$crashCount runtime diagnostic report(s) captured on disk"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onPreviewCrashScreen,
                modifier = Modifier.testTag("crash_guardian_preview_button")
            ) {
                Text("Preview Screen")
            }
        }
    }
}

@Composable
private fun CrashReportItemCard(
    report: ShiiraCrashGuardian.CrashReportEntry,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    onCopyReport: () -> Unit,
    onReportGitHub: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggleExpand() }
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (report.isFatal) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                ) {
                    Text(
                        text = if (report.isFatal) "FATAL" else report.tag,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (report.isFatal) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        },
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = report.exceptionClass.substringAfterLast('.'),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = ShiiraCrashGuardian.formatFullTimestamp(report.timestampMs),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = report.primaryLocation,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (report.message.isNotBlank()) {
                Text(
                    text = report.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = if (isExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (isExpanded) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = report.stackTrace,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onCopyReport) {
                        Icon(
                            imageVector = Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy Log")
                    }
                    TextButton(onClick = onReportGitHub) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("GitHub Issue")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevRemoteDebuggingScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onSetRemoteDebuggingEnabled: (Boolean) -> Unit
) {
    val isDarkRemoteDebug = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    Scaffold(
        containerColor = canvasBg,
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind {
                    drawAmbientSettingsCanvas(
                        isDark = isDarkRemoteDebug,
                        primaryPastel = ShiiraPastelPalette.Purple,
                        includeTopGradientWash = true
                    )
                }
                .verticalScroll(rememberScrollState())
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressivePastelHeroHeader(
                title = "Remote debug",
                subtitle = stringResource(R.string.dev_row_remote_debugging_desc),
                icon = Icons.Outlined.BugReport,
                pastel = ShiiraPastelPalette.Purple,
                onBack = onBack,
                inScrollableList = true
            )
            ExpressiveGroupedCard(index = 0, totalCount = 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSetRemoteDebuggingEnabled(!settings.remoteDebuggingEnabled) }
                        .testTag("dev_remote_debugging_switch")
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dev_remote_debugging_switch_label),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    ShiiraPillSwitch(
                        checked = settings.remoteDebuggingEnabled,
                        onCheckedChange = { onSetRemoteDebuggingEnabled(it) }
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.dev_remote_debugging_explanation),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(18.dp)
                )
            }
        }
    }
}

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
}
