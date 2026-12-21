package com.skonester.shiira.browser.ui.components

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.browser.UrlUtils
import com.skonester.shiira.browser.browser.gecko.ExtensionActionController
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.browser.gecko.UserscriptManager
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import org.mozilla.geckoview.WebExtension

/**
 * Toolbar Quick Extensions Sheet:
 * Lets the user view installed Firefox WebExtensions on the current tab with live icons & badge
 * counters, open an extension's interactive popup panel or full Dashboard/Options page, toggle
 * extensions on/off, or open the Extensions Manager.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionToolbarBottomSheet(
    activeTab: BrowserTab,
    onDismiss: () -> Unit,
    onReloadActiveTab: () -> Unit,
    onOpenExtensionPopup: (WebExtension) -> Unit,
    onOpenExtensionOptions: (url: String, title: String) -> Unit,
    onOpenExtensionsManager: () -> Unit,
    onBrowseAmoStore: () -> Unit,
    onShowSnackbar: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val extensions by ExtensionManager.extensions.collectAsState()
    val defaultStatuses by ExtensionManager.defaultExtensionStatuses.collectAsState()
    val actionSnapshots by ExtensionActionController.actionSnapshots.collectAsState()
    val extensionIcons by ExtensionActionController.extensionIcons.collectAsState()
    val host = UrlUtils.extractDisplayHost(activeTab.url).ifBlank { activeTab.title }
    val installingDefaultSpecs = remember(defaultStatuses) {
        defaultStatuses.values.filter { it.phase == ExtensionManager.DefaultExtensionPhase.INSTALLING }
    }
    val pendingDefaultSpecs = remember(defaultStatuses) {
        defaultStatuses.values.filter {
            it.phase != ExtensionManager.DefaultExtensionPhase.INSTALLED &&
                it.phase != ExtensionManager.DefaultExtensionPhase.INSTALLING
        }
    }

    val userscripts by UserscriptManager.scripts.collectAsState()
    val xpiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ExtensionManager.importXpiFromContentUri(context, uri) { res ->
                res.onSuccess {
                    onShowSnackbar("Extension installed")
                }.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .xpi extension")
                }
            }
            onDismiss()
        }
    }
    val scriptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            UserscriptManager.importFromContentUri(context, uri) { res ->
                res.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .user.js script")
                }
            }
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        ExtensionManager.ensureBound(context)
        ExtensionManager.refresh()
        UserscriptManager.ensureLoaded(context)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(ShiiraPastelPalette.Purple.container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Extension,
                        contentDescription = null,
                        tint = ShiiraPastelPalette.Purple.onContainer,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Firefox Extensions",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = buildString {
                            val activeExtCount = extensions.count { it.metaData?.enabled != false }
                            val activeScriptCount = userscripts.count { it.enabled }
                            append(if (host.isNotBlank()) "$activeExtCount active on $host" else "$activeExtCount active extensions")
                            if (activeScriptCount > 0) {
                                append(" • $activeScriptCount scripts")
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = {
                        ShiiraFeedback.click()
                        onDismiss()
                        onOpenExtensionsManager()
                    },
                    modifier = Modifier.testTag("toolbar_ext_sheet_manage_btn")
                ) {
                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Manage")
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            if (installingDefaultSpecs.isNotEmpty()) {
                installingDefaultSpecs.forEach { st ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            androidx.compose.material3.CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = "Installing Default Extension (${st.spec.name})…",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            if (extensions.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (installingDefaultSpecs.isNotEmpty()) {
                            "Setting up Default Extensions…"
                        } else {
                            "No Firefox extensions active yet"
                        },
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Install uBlock Origin (Default Extensions), Dark Reader, Bitwarden, or custom .xpi add-ons.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    val firstPending = pendingDefaultSpecs.firstOrNull()
                    if (firstPending != null) {
                        Button(
                            onClick = {
                                ShiiraFeedback.click()
                                ExtensionManager.installDefaultExtension(context, firstPending.spec.id) { res ->
                                    res.onFailure { err ->
                                        onShowSnackbar(err.message ?: "Failed to install ${firstPending.spec.name}")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Install Default: ${firstPending.spec.name}")
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                ShiiraFeedback.click()
                                onDismiss()
                                onBrowseAmoStore()
                            }
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browse AMO")
                        }
                        OutlinedButton(
                            onClick = {
                                ShiiraFeedback.click()
                                xpiPickerLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier.testTag("toolbar_ext_sheet_import_xpi_btn")
                        ) {
                            Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("Import .xpi")
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            ShiiraFeedback.click()
                            scriptPickerLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.testTag("toolbar_ext_sheet_import_script_btn")
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Import .user.js Script")
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(extensions, key = { it.id }) { ext ->
                        val snapshot = actionSnapshots[ext.id]
                        val iconBmp = snapshot?.iconBitmap ?: extensionIcons[ext.id]
                        ExtensionQuickActionRow(
                            extension = ext,
                            isDefaultExtension = ExtensionManager.isDefaultExtension(ext.id),
                            snapshot = snapshot,
                            iconBitmap = iconBmp,
                            isDark = isDark,
                            onToggleEnabled = { enabled ->
                                ExtensionManager.setEnabled(context, ext, enabled) { result ->
                                    result
                                        .onSuccess { onReloadActiveTab() }
                                        .onFailure { err ->
                                            onShowSnackbar(err.message ?: "Failed to update extension")
                                        }
                                }
                            },
                            onOpenPopup = {
                                onDismiss()
                                onOpenExtensionPopup(ext)
                            },
                            onOpenOptions = { optionsUrl, title ->
                                onDismiss()
                                onOpenExtensionOptions(optionsUrl, title)
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            ShiiraFeedback.click()
                            onDismiss()
                            onBrowseAmoStore()
                        }
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("AMO Store")
                    }

                    TextButton(
                        onClick = {
                            ShiiraFeedback.click()
                            xpiPickerLauncher.launch(arrayOf("*/*"))
                        },
                        modifier = Modifier.testTag("toolbar_ext_sheet_import_xpi_footer_btn")
                    ) {
                        Icon(Icons.Outlined.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Import .xpi")
                    }

                    TextButton(
                        onClick = {
                            ShiiraFeedback.click()
                            onReloadActiveTab()
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reload")
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionQuickActionRow(
    extension: WebExtension,
    isDefaultExtension: Boolean,
    snapshot: ExtensionActionController.ExtensionActionSnapshot?,
    iconBitmap: Bitmap?,
    isDark: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onOpenPopup: () -> Unit,
    onOpenOptions: (url: String, title: String) -> Unit
) {
    val meta = extension.metaData
    val name = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
    val version = meta?.version?.takeIf { it.isNotBlank() } ?: "1.0"
    val isEnabled = meta?.enabled ?: true
    val optionsUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() }
    val hasAction = snapshot?.hasAction == true && snapshot.enabled
    val badgeText = snapshot?.badgeText?.takeIf { it.isNotBlank() }
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }

    val cardBg = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainer
    val borderColor = if (isEnabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(18.dp))
            .clip(RoundedCornerShape(18.dp))
            .clickable(enabled = isEnabled && (hasAction || optionsUrl != null)) {
                ShiiraFeedback.click()
                if (hasAction) {
                    onOpenPopup()
                } else if (optionsUrl != null) {
                    onOpenOptions(optionsUrl, name)
                }
            }
            .testTag("toolbar_ext_row_${extension.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(
                            if (isEnabled) {
                                ShiiraPastelPalette.Purple.container
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (imageBitmap != null) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = name,
                            modifier = Modifier.size(24.dp)
                        )
                    } else {
                        Text(
                            text = name.take(1).uppercase(),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isEnabled) {
                                ShiiraPastelPalette.Purple.onContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isDefaultExtension) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Default",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (badgeText != null && isEnabled) {
                            val badgeBg = snapshot?.badgeBackgroundColor?.let { Color(it) }
                                ?: MaterialTheme.colorScheme.primary
                            val badgeFg = snapshot?.badgeTextColor?.let { Color(it) }
                                ?: MaterialTheme.colorScheme.onPrimary
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = badgeBg
                            ) {
                                Text(
                                    text = badgeText,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeFg,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                )
                            }
                        }
                        Text(
                            text = "v$version",
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text(
                        text = when {
                            !isEnabled -> "Disabled"
                            hasAction -> "Tap to open interactive panel"
                            optionsUrl != null -> "Tap to open dashboard / settings"
                            else -> "Active on GeckoView tabs"
                        },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = isEnabled,
                    onCheckedChange = { checked ->
                        ShiiraFeedback.selection()
                        onToggleEnabled(checked)
                    }
                )
            }

            if (isEnabled && (hasAction || optionsUrl != null)) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (hasAction) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    ShiiraFeedback.click()
                                    onOpenPopup()
                                }
                                .testTag("toolbar_ext_open_panel_${extension.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Extension,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Open Panel",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    if (optionsUrl != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    ShiiraFeedback.click()
                                    onOpenOptions(optionsUrl, name)
                                }
                                .testTag("toolbar_ext_open_dashboard_${extension.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Dashboard / Options",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
