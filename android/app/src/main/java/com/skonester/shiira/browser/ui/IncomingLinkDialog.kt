package com.skonester.shiira.browser.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.skonester.shiira.browser.devices.ShiiraDevices
import com.skonester.shiira.connect.ReceivedLink

/**
 * Pages sent from a paired Shiira device. Each one is shown with its sender and
 * full address and opens only if the user chooses Open, in a new normal tab.
 */
@Composable
internal fun IncomingLinkDialogHost(onOpen: (url: String, title: String?) -> Unit) {
    val context = LocalContext.current
    val pending = remember { mutableStateListOf<ReceivedLink>() }

    LaunchedEffect(Unit) {
        ShiiraDevices.node(context).links.collect { link -> pending.add(link) }
    }
    // Come back from the background: pick up anything waiting in the mailbox now.
    LifecycleResumeEffect(Unit) {
        ShiiraDevices.reconnectNow(context)
        onPauseOrDispose { }
    }

    val link = pending.firstOrNull() ?: return
    AlertDialog(
        onDismissRequest = { pending.remove(link) },
        title = { Text("${link.from.name} sent a page") },
        text = {
            Column {
                link.title?.let { Text(it, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Text(link.url, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                pending.remove(link)
                onOpen(link.url, link.title)
            }) { Text("Open") }
        },
        dismissButton = { TextButton(onClick = { pending.remove(link) }) { Text("Dismiss") } },
    )
}
