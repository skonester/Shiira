package com.skonester.shiira.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.devices.PairDrop
import com.skonester.shiira.browser.ui.components.ExpressivePastelHeroHeader
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.drawAmbientSettingsCanvas
import com.skonester.shiira.browser.ui.components.expressiveCanvasColor
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Settings > Devices: opens PairDrop, which sends pages, text and files between
 * devices. Nothing connects until the user opens it.
 */
@Composable
fun ShiiraDevicesScreen(
    activeTabUrl: String,
    activeTabIsIncognito: Boolean,
    onBack: () -> Unit,
    onOpenPairDrop: (url: String?) -> Unit,
    onShowSnackbar: (String) -> Unit,
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var server by remember { mutableStateOf(PairDrop.server(context)) }
    var serverText by remember { mutableStateOf(server.takeIf { it != PairDrop.DEFAULT_SERVER }.orEmpty()) }
    val isDark = LocalIsDarkBrowserTheme.current
    val canvasBg = expressiveCanvasColor()
    val pastel = ShiiraPastelPalette.Cyan
    val sendableUrl = PairDrop.sendableUrl(activeTabUrl)
        ?.takeIf { !activeTabIsIncognito && !PairDrop.isPairDropUrl(it, server) }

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
                    subtitle = "Send pages and files to your computer or another phone",
                    icon = Icons.Outlined.Devices,
                    pastel = pastel,
                    onBack = onBack,
                    inScrollableList = true,
                )
            }
            item(key = "devices_open") {
                DevicesCard {
                    Text("Send and receive", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Open PairDrop on both devices. Devices on the same Wi-Fi find each other. " +
                            "PairDrop has to stay open on screen to receive. Private tabs are never sent.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { onOpenPairDrop(null) }, modifier = Modifier.testTag("devices_open_pairdrop")) { Text("Open PairDrop") }
                    if (sendableUrl != null) {
                        OutlinedButton(
                            onClick = { onOpenPairDrop(PairDrop.sendUrl(server, sendableUrl)) },
                            modifier = Modifier.testTag("devices_send_page"),
                        ) { Text("Send the page you're on") }
                    }
                }
            }
            item(key = "devices_pair") {
                DevicesCard {
                    Text("Pair a device", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Paired devices find each other on any network. PairDrop shows a six-digit code: " +
                            "on the other device, choose Pair in PairDrop and type it in.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { onOpenPairDrop(PairDrop.pairUrl(server)) },
                        modifier = Modifier.testTag("devices_pair"),
                    ) { Text("Pair a device") }
                }
            }
            item(key = "devices_server") {
                DevicesCard {
                    OutlinedTextField(
                        value = serverText,
                        onValueChange = { serverText = it },
                        label = { Text("PairDrop server") },
                        placeholder = { Text(PairDrop.DEFAULT_SERVER) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "The server only helps devices find each other, and relays encrypted data when they " +
                            "can't connect directly. Use the same one on every device. Leave empty for pairdrop.net.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = {
                        if (PairDrop.setServer(context, serverText)) {
                            server = PairDrop.server(context)
                            serverText = server.takeIf { it != PairDrop.DEFAULT_SERVER }.orEmpty()
                            onShowSnackbar("Saved")
                        } else {
                            onShowSnackbar("Enter a valid http or https address")
                        }
                    }) { Text("Save") }
                }
            }
        }
    }
}

@Composable
private fun DevicesCard(content: @Composable ColumnScope.() -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) { content() }
    }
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

