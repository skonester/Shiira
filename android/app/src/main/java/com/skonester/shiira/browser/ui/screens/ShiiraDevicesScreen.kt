package com.skonester.shiira.browser.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.asImageBitmap
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.devices.PairingCodeScanner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.peerpayload.connect.core.Contact
import com.skonester.shiira.browser.devices.ShiiraDevices
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import com.skonester.shiira.connect.shareableUrl
import kotlinx.coroutines.launch

/**
 * Settings > Devices: pair this phone with Shiira on other devices (desktop or
 * Android) through PeerPayload Connect, and send the current page to them.
 * Pages arrive end-to-end encrypted through a mailbox server that cannot read
 * them; nothing is sent without the user pressing Send.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiiraDevicesScreen(
    activeTabUrl: String,
    activeTabTitle: String,
    activeTabIsIncognito: Boolean,
    onBack: () -> Unit,
    onShowSnackbar: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val node = remember { ShiiraDevices.node(context) }
    val status by node.status.collectAsState()
    val contacts by node.contactList.collectAsState()
    var enabled by remember { mutableStateOf(ShiiraDevices.isEnabled(context)) }
    var deviceName by remember { mutableStateOf(status.name ?: ShiiraDevices.defaultDeviceName()) }
    var inviteLink by remember { mutableStateOf<String?>(null) }
    var pastedLink by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<Contact?>(null) }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    val pastel = ShiiraPastelPalette.Cyan
    val sendableUrl = if (activeTabIsIncognito) null else shareableUrl(activeTabUrl)

    fun launchAction(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (e: Exception) {
                onShowSnackbar(e.message ?: "Something went wrong")
            } finally {
                busy = false
            }
        }
    }

    fun pair(link: String) = launchAction {
        val name = ShiiraDevices.pairWith(context, link)
        pastedLink = ""
        onShowSnackbar("Asked $name to pair")
    }

    var scanning by remember { mutableStateOf(false) }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) scanning = true
        else onShowSnackbar("Camera access is needed to scan. You can paste a pairing link instead.")
    }
    fun startScan() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            scanning = true
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }
    if (scanning) {
        PairingCodeScanner(
            onCode = { link ->
                scanning = false
                pair(link)
            },
            onDismiss = { scanning = false },
        )
    }

    Scaffold(containerColor = canvasBg, contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind { drawAmbientSettingsCanvas(isDark = isDark, primaryPastel = pastel, includeTopGradientWash = true) }
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("settings_devices_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "devices_header") {
                ExpressivePastelHeroHeader(
                    title = "Devices",
                    subtitle = "Send pages between Shiira on your phone and computer",
                    icon = Icons.Outlined.Devices,
                    pastel = pastel,
                    onBack = onBack,
                    inScrollableList = true,
                )
            }

            item(key = "devices_toggle") {
                DevicesCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Device sharing", fontWeight = FontWeight.SemiBold)
                            Text(
                                when {
                                    !enabled -> "Off. Shiira connects to no one."
                                    status.connected -> "On • connected as ${status.name}"
                                    else -> "On • connecting…"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Switch(
                            checked = enabled,
                            enabled = !busy,
                            onCheckedChange = { on ->
                                if (on) {
                                    launchAction {
                                        ShiiraDevices.enable(context, deviceName.ifBlank { ShiiraDevices.defaultDeviceName() })
                                        enabled = true
                                    }
                                } else {
                                    ShiiraDevices.disable(context)
                                    enabled = false
                                    inviteLink = null
                                }
                            },
                            modifier = Modifier.testTag("devices_enable_switch"),
                        )
                    }
                    if (!status.hasIdentity) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = deviceName,
                            onValueChange = { deviceName = it.take(64) },
                            label = { Text("This device's name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Uses PeerPayload Connect. Pages are end-to-end encrypted and pass through " +
                            "PeerPayload's mailbox server, which cannot read them. History, passwords " +
                            "and private tabs are never shared.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            if (enabled && status.hasIdentity) {
                item(key = "devices_pair") {
                    DevicesCard {
                        Text("Pair a device", fontWeight = FontWeight.SemiBold)
                        Text(
                            "On your computer, open Shiira > Settings > Devices > Show pairing code, then scan it here. " +
                                "Or create a link here for another phone. Each code works once, for 24 hours.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { startScan() },
                            enabled = !busy,
                            modifier = Modifier.testTag("devices_scan_qr"),
                        ) { Text("Scan pairing code") }
                        Spacer(Modifier.height(8.dp))
                        val link = inviteLink
                        if (link == null) {
                            OutlinedButton(onClick = { launchAction { inviteLink = node.createInvite().link } }, enabled = !busy) {
                                Text("Create pairing link")
                            }
                        } else {
                            val qr = remember(link) {
                                runCatching { com.skonester.shiira.browser.devices.pairingQrBitmap(link, 640).asImageBitmap() }.getOrNull()
                            }
                            if (qr != null) {
                                Image(
                                    bitmap = qr,
                                    contentDescription = "Pairing QR code",
                                    modifier = Modifier.size(220.dp).align(Alignment.CenterHorizontally).testTag("devices_invite_qr"),
                                )
                            }
                            Text(link, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    copyToClipboard(context, link)
                                    onShowSnackbar("Pairing link copied")
                                }) { Text("Copy") }
                                OutlinedButton(onClick = { shareText(context, link) }) { Text("Share") }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = pastedLink,
                            onValueChange = { pastedLink = it },
                            label = { Text("Paste a pairing link") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("devices_paste_link"),
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                pair(pastedLink)
                            },
                            enabled = !busy && pastedLink.isNotBlank(),
                        ) { Text("Pair") }
                    }
                }

                item(key = "devices_list_header") {
                    Text(
                        if (contacts.isEmpty()) "No paired devices yet" else "Paired devices",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                items(contacts, key = { it.fp }) { contact ->
                    DevicesCard {
                        Text(contact.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (contact.status == "paired") "Paired" else "Waiting for the other device to accept…",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            "Safety code: ${contact.safetyCode}",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (contact.status == "paired") {
                                Button(
                                    onClick = {
                                        val url = sendableUrl ?: return@Button
                                        launchAction {
                                            node.sendLink(contact.fp, url, activeTabTitle)
                                            onShowSnackbar("Sent to ${contact.name}")
                                        }
                                    },
                                    enabled = !busy && sendableUrl != null,
                                ) { Text("Send current page") }
                            }
                            TextButton(onClick = { removing = contact }) { Text("Remove") }
                        }
                        if (contact.status == "paired" && sendableUrl == null) {
                            Text(
                                if (activeTabIsIncognito) "Private tabs are never sent." else "Open a web page to send it.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                item(key = "devices_safety_note") {
                    Text(
                        "Compare the safety code with the one on the other device. If they match, you paired the right device.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
    }

    removing?.let { contact ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Remove ${contact.name}?") },
            text = { Text("It will no longer be able to send pages to this device. Pair again to reconnect.") },
            confirmButton = {
                TextButton(onClick = {
                    node.removeContact(contact.fp)
                    removing = null
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun DevicesCard(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText("Shiira pairing link", text))
}

private fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, "Share pairing link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Replaces Bansify's feedback and bug-report forms: Shiira takes reports on GitHub. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiiraIssuesScreen(onBack: () -> Unit, onOpenUrl: (String) -> Unit) {
    BackHandler { onBack() }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    val pastel = ShiiraPastelPalette.Peach
    Scaffold(containerColor = canvasBg, contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0)) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(canvasBg)
                .drawBehind { drawAmbientSettingsCanvas(isDark = isDark, primaryPastel = pastel, includeTopGradientWash = true) }
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                ExpressivePastelHeroHeader(
                    title = "Feedback & bug reports",
                    subtitle = "Shiira takes reports and ideas on GitHub",
                    icon = Icons.Outlined.Devices,
                    pastel = pastel,
                    onBack = onBack,
                    inScrollableList = true,
                )
            }
            item {
                DevicesCard {
                    Text(
                        "Open an issue to report a broken site, a bug or an idea. Include your Android version and what you expected to happen.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onOpenUrl("https://github.com/skonester/Shiira/issues") }) { Text("Open GitHub issues") }
                }
            }
        }
    }
}

