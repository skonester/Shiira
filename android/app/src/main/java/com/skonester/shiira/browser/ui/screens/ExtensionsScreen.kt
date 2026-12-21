package com.skonester.shiira.browser.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Extension
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skonester.shiira.browser.browser.gecko.ExtensionActionController
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.browser.gecko.UserscriptManager
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.stepScrollSound
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.ShiiraPillSwitch
import com.skonester.shiira.browser.ui.components.DEFAULT_USERSCRIPT_TEMPLATE
import com.skonester.shiira.browser.ui.components.ExpressiveGroupedCard
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ExpressivePastelIconBadge
import com.skonester.shiira.browser.ui.components.InstalledUserscriptCard
import com.skonester.shiira.browser.ui.components.UserscriptEditorDialog
import com.skonester.shiira.browser.ui.components.shiiraPastelPair
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import org.mozilla.geckoview.WebExtension

/**
 * Firefox Extensions (Add-ons) Manager Screen (Phase 3.4).
 *
 * Allows users to:
 * 1. Browse & one-tap install extensions from the official Mozilla Add-ons store (`addons.mozilla.org`)
 *    inside a real GeckoView tab.
 * 2. Import local `.xpi` / `.zip` extension packages with PK-ZIP signature + manifest inspection.
 * 3. View installed extensions, open their Dashboard/Settings or Popup Panel, inspect permissions,
 *    toggle enable/disable, toggle Private Browsing (Incognito) access, or uninstall cleanly.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ExtensionsScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit,
    onBrowseAmoInGeckoTab: (String) -> Unit,
    onOpenExtensionPage: (url: String, title: String) -> Unit = { url, _ -> onBrowseAmoInGeckoTab(url) },
    onOpenExtensionPopup: (WebExtension) -> Unit = {},
    onShowSnackbar: (String) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()

    val extensions by ExtensionManager.extensions.collectAsState()
    val defaultStatuses by ExtensionManager.defaultExtensionStatuses.collectAsState()
    val extensionIcons by ExtensionActionController.extensionIcons.collectAsState()
    val actionSnapshots by ExtensionActionController.actionSnapshots.collectAsState()
    val isInstalling by ExtensionManager.isInstalling.collectAsState()
    val statusMessage by ExtensionManager.lastStatusMessage.collectAsState()
    val userscripts by UserscriptManager.scripts.collectAsState()
    val userscriptStatusMessage by UserscriptManager.lastStatusMessage.collectAsState()

    val installedById = remember(extensions) { extensions.associateBy { it.id } }
    val customExtensions = remember(extensions) {
        extensions.filter { !ExtensionManager.isDefaultExtension(it.id) }
    }

    var expandedExtensionId by remember { mutableStateOf<String?>(null) }
    var extensionToRemove by remember { mutableStateOf<WebExtension?>(null) }
    var expandedUserscriptId by remember { mutableStateOf<String?>(null) }
    var userscriptToRemove by remember { mutableStateOf<UserscriptManager.InstalledUserscript?>(null) }
    var editorTargetScript by remember { mutableStateOf<UserscriptManager.InstalledUserscript?>(null) }
    var editorInitialCode by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        ExtensionManager.ensureBound(context)
        ExtensionManager.refresh()
        UserscriptManager.ensureLoaded(context)
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage ?: return@LaunchedEffect
        onShowSnackbar(msg)
        ExtensionManager.clearStatusMessage()
    }

    LaunchedEffect(userscriptStatusMessage) {
        val msg = userscriptStatusMessage ?: return@LaunchedEffect
        onShowSnackbar(msg)
        UserscriptManager.clearStatusMessage()
    }

    val xpiPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            ExtensionManager.importXpiFromContentUri(context, uri) { result ->
                result.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .xpi extension")
                }
            }
        }
    }

    val scriptPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            UserscriptManager.importFromContentUri(context, uri) { result ->
                result.onFailure { err ->
                    onShowSnackbar(err.message ?: "Failed to import .user.js userscript")
                }
            }
        }
    }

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
                        isDark = isDark,
                        primaryPastel = ShiiraPastelPalette.Peach,
                        includeTopGradientWash = true
                    )
                }
                .stepScrollSound()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "extensions_header") {
                ExpressivePastelHeroHeader(
                    title = "Extensions",
                    subtitle = "Firefox WebExtensions (AMO store & .xpi packages) and .user.js Userscripts powered by Mozilla GeckoView",
                    icon = Icons.Outlined.Extension,
                    pastel = ShiiraPastelPalette.Peach,
                    onBack = onBack,
                    backButtonTestTag = "extensions_back_btn",
                    inScrollableList = true
                )
            }

            // Top Action Buttons: Row 1 (AMO + .xpi) & Row 2 (.user.js import + new script)
            item(key = "extensions_actions_row") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                ShiiraFeedback.click()
                                onBrowseAmoInGeckoTab(ExtensionManager.AMO_ANDROID_STORE_URL)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("extensions_browse_amo_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.TravelExplore,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Browse AMO Store",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                ShiiraFeedback.click()
                                xpiPickerLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("extensions_import_xpi_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Import .xpi File",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                ShiiraFeedback.click()
                                scriptPickerLauncher.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("extensions_import_userscript_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Code,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Import .user.js",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        FilledTonalButton(
                            onClick = {
                                ShiiraFeedback.click()
                                editorTargetScript = null
                                editorInitialCode = DEFAULT_USERSCRIPT_TEMPLATE
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("extensions_new_userscript_btn"),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "New / Paste Script",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (isInstalling) {
                item(key = "extensions_installing_banner") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Text(
                                text = "Verifying & installing Firefox WebExtension...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Category 1: Default Extensions (auto-installed & active by default, zero APK bloat)
            item(key = "extensions_default_section_title") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveSettingsSectionTitle(ExtensionManager.DEFAULT_EXTENSIONS_CATEGORY)
                    Text(
                        text = "Auto-installed & ON by default for every user after install — keeps your app download lightweight.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            itemsIndexed(
                items = ExtensionManager.DEFAULT_EXTENSIONS,
                key = { _, spec -> "default_${spec.id}" }
            ) { index, spec ->
                val status = defaultStatuses[spec.id]
                val installedExt = installedById[spec.id] ?: status?.installedExtension
                if (installedExt != null) {
                    val isExpanded = expandedExtensionId == installedExt.id
                    val snapshot = actionSnapshots[installedExt.id]
                    val iconBmp = snapshot?.iconBitmap ?: extensionIcons[installedExt.id]
                    InstalledExtensionCard(
                        extension = installedExt,
                        isDefaultExtension = true,
                        iconBitmap = iconBmp,
                        hasInteractiveAction = snapshot?.hasAction == true && snapshot.enabled,
                        index = index,
                        totalCount = ExtensionManager.DEFAULT_EXTENSIONS.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            ShiiraFeedback.click()
                            expandedExtensionId = if (isExpanded) null else installedExt.id
                        },
                        onOpenDashboard = { url, title ->
                            ShiiraFeedback.click()
                            onOpenExtensionPage(url, title)
                        },
                        onOpenPanel = {
                            ShiiraFeedback.click()
                            onOpenExtensionPopup(installedExt)
                        },
                        onToggleEnabled = { enabled ->
                            ShiiraFeedback.selection()
                            ExtensionManager.setEnabled(context, installedExt, enabled) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update extension state")
                                }
                            }
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            ShiiraFeedback.selection()
                            ExtensionManager.setAllowedInPrivateBrowsing(context, installedExt, allowed) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update private browsing permission")
                                }
                            }
                        },
                        onRequestRemove = {
                            ShiiraFeedback.click()
                            extensionToRemove = installedExt
                        }
                    )
                } else {
                    DefaultExtensionPendingCard(
                        spec = spec,
                        status = status,
                        index = index,
                        totalCount = ExtensionManager.DEFAULT_EXTENSIONS.size,
                        onInstall = {
                            ShiiraFeedback.click()
                            ExtensionManager.installDefaultExtension(context, spec.id) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to install ${spec.name}")
                                }
                            }
                        },
                        onOpenAmoPage = {
                            ShiiraFeedback.click()
                            onBrowseAmoInGeckoTab(spec.amoPageUrl)
                        }
                    )
                }
            }

            // Category 2: Additional User-Installed Extensions
            item(key = "extensions_installed_section_title") {
                ExpressiveSettingsSectionTitle("Installed Extensions (${customExtensions.size})")
            }

            if (customExtensions.isEmpty()) {
                item(key = "extensions_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("extensions_empty_state_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(ShiiraPastelPalette.Peach.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Extension,
                                    contentDescription = null,
                                    tint = ShiiraPastelPalette.Peach.onContainer,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "No additional extensions installed",
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Browse official add-ons from addons.mozilla.org or import a signed .xpi package from your device.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(customExtensions, key = { _, ext -> ext.id }) { index, ext ->
                    val isExpanded = expandedExtensionId == ext.id
                    val snapshot = actionSnapshots[ext.id]
                    val iconBmp = snapshot?.iconBitmap ?: extensionIcons[ext.id]
                    InstalledExtensionCard(
                        extension = ext,
                        isDefaultExtension = false,
                        iconBitmap = iconBmp,
                        hasInteractiveAction = snapshot?.hasAction == true && snapshot.enabled,
                        index = index,
                        totalCount = customExtensions.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            ShiiraFeedback.click()
                            expandedExtensionId = if (isExpanded) null else ext.id
                        },
                        onOpenDashboard = { url, title ->
                            ShiiraFeedback.click()
                            onOpenExtensionPage(url, title)
                        },
                        onOpenPanel = {
                            ShiiraFeedback.click()
                            onOpenExtensionPopup(ext)
                        },
                        onToggleEnabled = { enabled ->
                            ShiiraFeedback.selection()
                            ExtensionManager.setEnabled(context, ext, enabled) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update extension state")
                                }
                            }
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            ShiiraFeedback.selection()
                            ExtensionManager.setAllowedInPrivateBrowsing(context, ext, allowed) { res ->
                                res.onFailure { e ->
                                    onShowSnackbar(e.message ?: "Failed to update private browsing permission")
                                }
                            }
                        },
                        onRequestRemove = {
                            ShiiraFeedback.click()
                            extensionToRemove = ext
                        }
                    )
                }
            }

            // Category 3: Userscripts (.user.js)
            item(key = "userscripts_section_title") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveSettingsSectionTitle("Userscripts (.user.js) (${userscripts.size})")
                    Text(
                        text = "Upload a .user.js file, tap any .user.js link on the web, or paste custom JavaScript to run on matching sites.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            if (userscripts.isEmpty()) {
                item(key = "userscripts_empty_state") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isDark) ShiiraTokens.DarkContainer else ShiiraTokens.LightContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("userscripts_empty_state_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(ShiiraPastelPalette.Mint.container),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Code,
                                    contentDescription = null,
                                    tint = ShiiraPastelPalette.Mint.onContainer,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "No userscripts installed",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Supports ==UserScript== headers (@match, @include, @exclude, @run-at) and GM_* APIs.",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(userscripts, key = { _, script -> "us_${script.id}" }) { index, script ->
                    val isExpanded = expandedUserscriptId == script.id
                    InstalledUserscriptCard(
                        script = script,
                        index = index,
                        totalCount = userscripts.size,
                        expanded = isExpanded,
                        onToggleExpand = {
                            ShiiraFeedback.click()
                            expandedUserscriptId = if (isExpanded) null else script.id
                        },
                        onToggleEnabled = { enabled ->
                            ShiiraFeedback.selection()
                            UserscriptManager.setEnabled(context, script.id, enabled)
                        },
                        onTogglePrivateBrowsing = { allowed ->
                            ShiiraFeedback.selection()
                            UserscriptManager.setAllowedInPrivateBrowsing(context, script.id, allowed)
                        },
                        onEdit = {
                            ShiiraFeedback.click()
                            editorTargetScript = script
                            editorInitialCode = UserscriptManager.readScriptCode(context, script.id)
                                ?: DEFAULT_USERSCRIPT_TEMPLATE
                        },
                        onRequestRemove = {
                            ShiiraFeedback.click()
                            userscriptToRemove = script
                        }
                    )
                }
            }

            // Category 4: Quick Recommended AMO Extensions Strip
            item(key = "extensions_featured_amo") {
                ExpressiveSettingsSectionTitle("Popular on Mozilla Add-ons")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickAmoChip(
                        label = "Dark Reader",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/darkreader/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                    QuickAmoChip(
                        label = "Privacy Badger",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/privacy-badger17/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                    QuickAmoChip(
                        label = "Bitwarden",
                        slugUrl = "https://addons.mozilla.org/en-US/android/addon/bitwarden-password-manager/",
                        modifier = Modifier.weight(1f),
                        onClick = onBrowseAmoInGeckoTab
                    )
                }
            }
        }
    }

    extensionToRemove?.let { target ->
        val name = target.metaData?.name?.takeIf { it.isNotBlank() } ?: target.id
        AlertDialog(
            onDismissRequest = { extensionToRemove = null },
            title = { Text("Remove \"$name\"?") },
            text = {
                Text("This will uninstall the extension and remove its stored data from GeckoView.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val ext = target
                        extensionToRemove = null
                        ExtensionManager.uninstall(context, ext) { res ->
                            res.onFailure { e ->
                                onShowSnackbar(e.message ?: "Failed to remove extension")
                            }
                        }
                    },
                    modifier = Modifier.testTag("extension_remove_confirm_btn")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { extensionToRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    userscriptToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { userscriptToRemove = null },
            title = { Text("Remove \"${target.name}\"?") },
            text = {
                Text("This will delete the userscript from Shiira and stop running it on websites.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val scriptId = target.id
                        userscriptToRemove = null
                        UserscriptManager.removeScript(context, scriptId)
                    },
                    modifier = Modifier.testTag("userscript_remove_confirm_btn")
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { userscriptToRemove = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    editorInitialCode?.let { initialCode ->
        val target = editorTargetScript
        UserscriptEditorDialog(
            title = if (target != null) "Edit \"${target.name}\"" else "New / Paste Userscript",
            initialCode = initialCode,
            onDismiss = {
                editorTargetScript = null
                editorInitialCode = null
            },
            onSave = { updatedCode ->
                if (target != null) {
                    UserscriptManager.updateScriptCode(context, target.id, updatedCode)
                        .onSuccess {
                            editorTargetScript = null
                            editorInitialCode = null
                        }
                        .onFailure { err ->
                            onShowSnackbar(err.message ?: "Failed to update userscript")
                        }
                } else {
                    UserscriptManager.promptAndSaveScript(
                        context = context,
                        rawCode = updatedCode,
                        fileName = "custom.user.js",
                        requireConfirmation = false
                    ) { res ->
                        res.onSuccess {
                            editorTargetScript = null
                            editorInitialCode = null
                        }.onFailure { err ->
                            onShowSnackbar(err.message ?: "Failed to save userscript")
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun QuickAmoChip(
    label: String,
    slugUrl: String,
    modifier: Modifier = Modifier,
    onClick: (String) -> Unit
) {
    val isDark = LocalIsDarkBrowserTheme.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainerHigh,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable {
                ShiiraFeedback.click()
                onClick(slugUrl)
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DefaultExtensionPendingCard(
    spec: ExtensionManager.DefaultExtensionSpec,
    status: ExtensionManager.DefaultExtensionStatus?,
    index: Int,
    totalCount: Int,
    onInstall: () -> Unit,
    onOpenAmoPage: () -> Unit
) {
    val phase = status?.phase ?: ExtensionManager.DefaultExtensionPhase.PENDING
    val isInstalling = phase == ExtensionManager.DefaultExtensionPhase.INSTALLING

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("default_extension_card_${spec.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressivePastelIconBadge(
                    icon = Icons.Outlined.Shield,
                    pastel = shiiraPastelPair(index)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = spec.name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Default",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = when (phase) {
                            ExtensionManager.DefaultExtensionPhase.INSTALLING ->
                                "Downloading & installing automatically from Mozilla Add-ons…"
                            ExtensionManager.DefaultExtensionPhase.WAITING_FOR_NETWORK ->
                                "Waiting for internet connection to install & activate automatically"
                            ExtensionManager.DefaultExtensionPhase.FAILED ->
                                status?.errorMessage ?: "Automatic download failed — tap Retry Install"
                            ExtensionManager.DefaultExtensionPhase.REMOVED_BY_USER ->
                                "Removed by you • Tap Install to restore default protection"
                            ExtensionManager.DefaultExtensionPhase.PENDING ->
                                spec.summary
                            ExtensionManager.DefaultExtensionPhase.INSTALLED ->
                                spec.summary
                        },
                        fontSize = 13.sp,
                        color = if (phase == ExtensionManager.DefaultExtensionPhase.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            if (isInstalling) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Activating automatically once download completes…",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onInstall,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("default_ext_install_btn_${spec.id}"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (phase == ExtensionManager.DefaultExtensionPhase.FAILED) {
                                "Retry Install"
                            } else {
                                "Install & Enable"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onOpenAmoPage,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("default_ext_amo_btn_${spec.id}")
                    ) {
                        Text("Mozilla Add-ons")
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledExtensionCard(
    extension: WebExtension,
    isDefaultExtension: Boolean,
    iconBitmap: Bitmap?,
    hasInteractiveAction: Boolean,
    index: Int,
    totalCount: Int,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onOpenDashboard: (url: String, title: String) -> Unit,
    onOpenPanel: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePrivateBrowsing: (Boolean) -> Unit,
    onRequestRemove: () -> Unit
) {
    val meta = extension.metaData
    val name = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
    val version = meta?.version.orEmpty()
    val description = meta?.description?.takeIf { it.isNotBlank() } ?: "Firefox WebExtension (${extension.id})"
    val isEnabled = meta?.enabled ?: true
    val isAllowedInPrivate = meta?.allowedInPrivateBrowsing ?: false
    val optionsUrl = meta?.optionsPageUrl?.takeIf { it.isNotBlank() }
    val imageBitmap = remember(iconBitmap) { iconBitmap?.asImageBitmap() }
    val rawPermissions = remember(extension.id, meta) {
        val perms = meta?.requiredPermissions?.toList().orEmpty()
        val origins = meta?.requiredOrigins?.toList().orEmpty()
        val dataPerms = meta?.requiredDataCollectionPermissions?.toList().orEmpty()
        (perms + origins + dataPerms).map { ExtensionManager.formatPermissionLabel(it) }.distinct()
    }

    ExpressiveGroupedCard(
        index = index,
        totalCount = totalCount,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("extension_item_${extension.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onToggleExpand() }
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (imageBitmap != null) {
                    val pastel = shiiraPastelPair(index)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(pastel.container),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = imageBitmap,
                            contentDescription = name,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                } else {
                    ExpressivePastelIconBadge(
                        icon = Icons.Outlined.Extension,
                        pastel = shiiraPastelPair(index)
                    )
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = name,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (isDefaultExtension) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Default",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (version.isNotBlank()) {
                            Text(
                                text = "v$version",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = description,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (expanded) 4 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                ShiiraPillSwitch(
                    checked = isEnabled,
                    onCheckedChange = onToggleEnabled
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse details" else "Expand details",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isEnabled && (optionsUrl != null || hasInteractiveAction)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (optionsUrl != null) {
                                FilledTonalButton(
                                    onClick = { onOpenDashboard(optionsUrl, name) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_dashboard_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Tune,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Dashboard / Settings", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (hasInteractiveAction) {
                                FilledTonalButton(
                                    onClick = onOpenPanel,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("extension_open_panel_btn_${extension.id}"),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Extension,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Open Panel", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }

                    Text(
                        text = "ID: ${extension.id}",
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Allow in Private Browsing (Incognito) toggle — secure default OFF
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .clickable { onTogglePrivateBrowsing(!isAllowedInPrivate) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Run in Incognito (Private tabs)",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Allow this extension to access pages in private GeckoView tabs",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ShiiraPillSwitch(
                            checked = isAllowedInPrivate,
                            onCheckedChange = onTogglePrivateBrowsing
                        )
                    }

                    if (rawPermissions.isNotEmpty()) {
                        Text(
                            text = "Permissions (${rawPermissions.size})",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            rawPermissions.forEach { perm ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = perm,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRequestRemove,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier.testTag("extension_remove_btn_${extension.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Remove Extension")
                        }
                    }
                }
            }
        }
    }
}
