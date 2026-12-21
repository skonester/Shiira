package com.skonester.shiira.browser.devices

import android.content.Context
import android.os.Build
import android.util.Log
import com.peerpayload.connect.protocol.parseInviteLink
import com.skonester.shiira.connect.LinkShareNode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File

/**
 * The app's single PeerPayload Connect device, used to send pages between paired
 * Shiira browsers (desktop and Android). Device sharing is opt-in: nothing
 * connects to the mailbox until the user turns it on in Settings > Devices,
 * which creates this device's identity under files/connect/.
 */
object ShiiraDevices {
    private const val PREFS = "shiira_devices"
    private const val KEY_ENABLED = "enabled"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var node: LinkShareNode? = null

    fun node(context: Context): LinkShareNode =
        node ?: synchronized(this) {
            node ?: LinkShareNode(
                dir = File(context.applicationContext.filesDir, "connect"),
                scope = scope,
                log = { Log.d("ShiiraDevices", it) },
            ).also { node = it }
        }

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

    /** Called at app start: reconnects only if the user turned sharing on before. */
    fun startIfEnabled(context: Context) {
        if (isEnabled(context)) node(context).start()
    }

    /** Creates this device's identity on first use, then connects. */
    suspend fun enable(context: Context, deviceName: String) {
        val n = node(context)
        if (!n.status.value.hasIdentity) {
            runCatching { n.setup(deviceName) }.onFailure {
                // An identity from an earlier session already exists: just start it.
                n.start()
                if (!n.status.value.hasIdentity) throw it
            }
        } else {
            n.start()
        }
        setEnabled(context, true)
    }

    /** Disconnects from the mailbox. Pairings are kept for when it is turned on again. */
    fun disable(context: Context) {
        setEnabled(context, false)
        node?.stop()
    }

    /** Turns sharing on if needed, then asks the device behind [link] to pair. Returns its name. */
    suspend fun pairWith(context: Context, link: String): String {
        if (!isEnabled(context) || !node(context).status.value.hasIdentity) enable(context, defaultDeviceName())
        return node(context).addContact(link.trim()).name
    }

    /** The name in a pairing link, or null if it isn't a valid, unexpired one. */
    fun pairingLinkName(link: String): String? = runCatching { parseInviteLink(link.trim()).card.name }.getOrNull()

    fun isPairingLink(text: String?): Boolean = text?.trim()?.startsWith(PAIRING_PREFIX) == true

    fun defaultDeviceName(): String {
        val model = listOfNotNull(Build.MANUFACTURER?.replaceFirstChar { it.uppercase() }, Build.MODEL)
            .joinToString(" ").trim()
        return "Shiira on ${model.ifEmpty { "Android" }}".take(64)
    }

    const val PAIRING_PREFIX = "peerpayload://pair#"

    fun reconnectNow(context: Context) {
        if (isEnabled(context)) node?.reconnectNow()
    }

    private fun setEnabled(context: Context, value: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, value).apply()
    }
}
