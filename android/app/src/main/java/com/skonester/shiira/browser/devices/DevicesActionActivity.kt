package com.skonester.shiira.browser.devices

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.skonester.shiira.browser.ui.theme.ShiiraBrowserTheme
import com.skonester.shiira.connect.shareableUrl
import kotlinx.coroutines.launch

/**
 * Entry point for two things from outside the app, each confirmed by the user:
 * - a `peerpayload://pair#…` link (opened from a QR scan, chat or browser): pair with that device;
 * - the system share sheet ("Send to device"): send the shared web page to a paired device.
 */
class DevicesActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = DevicesRequest.from(intent)
        setContent {
            ShiiraBrowserTheme {
                when (request) {
                    is DevicesRequest.Pair -> PairDialog(request.link)
                    is DevicesRequest.Send -> SendDialog(request.url, request.title)
                    DevicesRequest.Unsupported -> Message("Nothing to send", "Shiira can send web pages (http and https links) to your other devices.")
                }
            }
        }
    }

    private fun done(message: String? = null) {
        if (message != null) Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        finish()
    }

    @Composable
    private fun Message(title: String, text: String) {
        AlertDialog(
            onDismissRequest = { done() },
            title = { Text(title) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { done() }) { Text("OK") } },
        )
    }

    @Composable
    private fun PairDialog(link: String) {
        val name = remember(link) { ShiiraDevices.pairingLinkName(link) }
        var busy by remember { mutableStateOf(false) }
        if (name == null) {
            Message("Can't use this pairing link", "It is damaged or has expired. Ask the other device for a new one.")
            return
        }
        AlertDialog(
            onDismissRequest = { if (!busy) done() },
            title = { Text("Pair with $name?") },
            text = {
                Text(
                    "You and $name will be able to send pages to each other. Only pair devices you own. " +
                        "Afterwards, check that both devices show the same safety code in Settings > Devices."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    modifier = Modifier.testTag("devices_pair_confirm"),
                    onClick = {
                        busy = true
                        lifecycleScope.launch {
                            val result = runCatching { ShiiraDevices.pairWith(this@DevicesActionActivity, link) }
                            done(result.fold({ "Asked $it to pair" }, { "Couldn't pair: ${it.message}" }))
                        }
                    },
                ) { Text("Pair") }
            },
            dismissButton = { TextButton(onClick = { done() }, enabled = !busy) { Text("Cancel") } },
        )
    }

    @Composable
    private fun SendDialog(url: String, title: String?) {
        val enabled = remember { ShiiraDevices.isEnabled(this) }
        val node = remember { ShiiraDevices.node(this) }
        val contacts by node.contactList.collectAsState()
        val paired = contacts.filter { it.status == "paired" }
        var busy by remember { mutableStateOf(false) }
        if (!enabled || paired.isEmpty()) {
            Message("No paired devices", "Pair your computer first: in Shiira, open Settings > Devices.")
            return
        }
        AlertDialog(
            onDismissRequest = { if (!busy) done() },
            title = { Text("Send to device") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(title ?: url, maxLines = 2)
                    paired.forEach { contact ->
                        OutlinedButton(
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth().testTag("devices_send_${contact.fp.take(8)}"),
                            onClick = {
                                busy = true
                                lifecycleScope.launch {
                                    val result = runCatching { node.sendLink(contact.fp, url, title) }
                                    done(result.fold({ "Sent to ${contact.name}" }, { "Couldn't send: ${it.message}" }))
                                }
                            },
                        ) { Text(contact.name) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { done() }, enabled = !busy) { Text("Cancel") } },
        )
    }
}

/** What an incoming intent asks for. Pure, so it can be unit tested. */
sealed class DevicesRequest {
    data class Pair(val link: String) : DevicesRequest()
    data class Send(val url: String, val title: String?) : DevicesRequest()
    data object Unsupported : DevicesRequest()

    companion object {
        private val URL_IN_TEXT = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)

        fun from(intent: Intent?): DevicesRequest = when (intent?.action) {
            Intent.ACTION_VIEW -> parse(intent.dataString, null)
            Intent.ACTION_SEND -> parse(intent.getStringExtra(Intent.EXTRA_TEXT), intent.getStringExtra(Intent.EXTRA_SUBJECT))
            else -> Unsupported
        }

        fun parse(text: String?, subject: String?): DevicesRequest {
            val trimmed = text?.trim().orEmpty()
            if (ShiiraDevices.isPairingLink(trimmed)) return Pair(trimmed)
            val match = URL_IN_TEXT.find(trimmed) ?: return Unsupported
            val url = shareableUrl(match.value.trimEnd('.', ',', ')', ']', '"', '\'')) ?: return Unsupported
            // Apps often share "Title https://…": use the words around the link as the title.
            val title = subject?.takeIf { it.isNotBlank() }
                ?: trimmed.replace(match.value, " ").trim().takeIf { it.isNotEmpty() }
            return Send(url, title)
        }
    }
}
