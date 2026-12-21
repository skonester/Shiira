package com.skonester.shiira.connect

import com.peerpayload.connect.core.Contact
import com.peerpayload.connect.core.Contacts
import com.peerpayload.connect.core.DeviceFiles
import com.peerpayload.connect.core.PendingPairing
import com.peerpayload.connect.core.hashSecret
import com.peerpayload.connect.net.MailboxClient
import com.peerpayload.connect.net.MailboxException
import com.peerpayload.connect.net.postEnvelope
import com.peerpayload.connect.protocol.Identity
import com.peerpayload.connect.protocol.Message
import com.peerpayload.connect.protocol.Opened
import com.peerpayload.connect.protocol.VerifiedCard
import com.peerpayload.connect.protocol.contactCard
import com.peerpayload.connect.protocol.encodeInviteLink
import com.peerpayload.connect.protocol.parseInviteLink
import com.peerpayload.connect.protocol.parseMessage
import com.peerpayload.connect.protocol.seal
import com.peerpayload.connect.protocol.verifyCard
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.net.URI
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

// One Shiira device on PeerPayload Connect, for sharing page links between
// paired Shiira browsers: the Kotlin twin of Shiira desktop's
// src/main/connect/link-share-node.js. Adapted from PeerPayload's
// ConnectNode.kt (Apache-2.0) without file transfers or the native engine.
// Nothing here knows about Activities or Compose.

const val DEFAULT_MAILBOX_URL = "https://peerpayload-connect-mailbox.onrender.com"

private const val INVITE_TTL_MS = 24 * 60 * 60 * 1000L
private const val PAIR_RETRY_MS = 60_000L
private const val MAX_URL_LENGTH = 8192
private const val MAX_TITLE_LENGTH = 300
private const val SEEN_LINK_LIMIT = 500
private val SEND_RETRY_DELAYS_MS = listOf(1000L, 2000L, 4000L, 8000L)

data class LinkShareStatus(val hasIdentity: Boolean, val name: String?, val fingerprint: String?, val connected: Boolean)

data class PairingInvite(val link: String, val expiresAt: Long)

data class SharedDevice(val fp: String, val name: String)

/** A page a paired device sent. Never open it without the user's confirmation. */
data class ReceivedLink(val linkId: String, val url: String, val title: String?, val from: SharedDevice, val receivedAt: Long)

/** An absolute http(s) URL without credentials, normalized, or null. */
fun shareableUrl(value: String?): String? {
    if (value == null || value.length > MAX_URL_LENGTH) return null
    val trimmed = value.trim()
    if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return null
    val uri = try {
        URI(escapeForUri(trimmed))
    } catch (e: Exception) {
        return null
    }
    val scheme = uri.scheme?.lowercase() ?: return null
    if (scheme != "http" && scheme != "https") return null
    if (uri.rawUserInfo != null || uri.host.isNullOrEmpty()) return null
    val text = uri.toASCIIString()
    return if (text.length <= MAX_URL_LENGTH && text.none { it.isWhitespace() }) text else null
}

// WHATWG URL serialization (Shiira desktop, browsers) leaves characters such as
// | ^ [ ] unescaped in paths and queries where java.net.URI refuses them.
// Percent-encode anything outside RFC 3986's allowed set; leave "%" alone.
private const val URI_ALLOWED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~:/?#@!$&'()*+,;=%"

private fun escapeForUri(text: String): String {
    val schemeEnd = text.indexOf("://")
    val authorityEnd = if (schemeEnd < 0) 0 else text.indexOfAny(charArrayOf('/', '?', '#'), schemeEnd + 3).let { if (it < 0) text.length else it }
    val out = StringBuilder(text.substring(0, authorityEnd))
    for (byte in text.substring(authorityEnd).toByteArray(Charsets.UTF_8)) {
        val c = (byte.toInt() and 0xff).toChar()
        if (byte >= 0 && c in URI_ALLOWED) out.append(c) else out.append("%%%02X".format(byte.toInt() and 0xff))
    }
    return out.toString()
}

/** One line, no control characters, at most 300 UTF-16 units without splitting a character; null if empty. */
fun cleanTitle(value: String?): String? {
    if (value == null) return null
    val text = value.replace(Regex("[\\u0000-\\u001f\\u007f]+"), " ").replace(Regex("\\s+"), " ").trim()
    if (text.isEmpty()) return null
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val size = Character.charCount(text.codePointAt(i))
        if (out.length + size > MAX_TITLE_LENGTH) break
        out.append(text, i, i + size)
        i += size
    }
    return out.toString()
}

class LinkShareNode(
    dir: File,
    private val scope: CoroutineScope,
    private val mailboxUrl: String = DEFAULT_MAILBOX_URL,
    private val http: OkHttpClient = defaultHttpClient(),
    val log: (String) -> Unit = {},
) {
    private val device = DeviceFiles(dir)
    private var identity: Identity? = null
    private var contacts: Contacts? = null
    private var client: MailboxClient? = null
    private var pairJob: Job? = null
    private val seenLinks = LinkedHashSet<String>()

    private val _status = MutableStateFlow(LinkShareStatus(false, null, null, false))
    val status: StateFlow<LinkShareStatus> = _status.asStateFlow()

    private val _contacts = MutableStateFlow<List<Contact>>(emptyList())
    val contactList: StateFlow<List<Contact>> = _contacts.asStateFlow()

    /** Set when a pairing completes, for the UI to announce. */
    val paired = MutableStateFlow<Contact?>(null)

    private val _links = MutableSharedFlow<ReceivedLink>(extraBufferCapacity = 32)
    val links: SharedFlow<ReceivedLink> = _links.asSharedFlow()

    private fun requireStarted(): Identity = identity ?: throw IllegalStateException("this device has no identity yet")

    private fun contactsChanged() {
        _contacts.value = contacts?.list() ?: emptyList()
    }

    // Contacts may collect their messages at a different mailbox from ours.
    private suspend fun sendMessage(card: VerifiedCard, message: Message) {
        val url = contacts?.get(card.fp)?.mailbox ?: mailboxUrl
        val envelope = seal(requireStarted(), card, message.toJson())
        // Android may cut the network briefly while another app is in front;
        // retry network errors for a few seconds. The envelope keeps its id,
        // so a duplicate delivery is ignored.
        for (delayMs in SEND_RETRY_DELAYS_MS) {
            try {
                return postEnvelope(http, url, envelope)
            } catch (e: MailboxException) {
                throw e
            } catch (e: IOException) {
                log("sending ${message.type} failed (${e.message}); retrying")
                delay(delayMs)
            }
        }
        postEnvelope(http, url, envelope)
    }

    private fun pairRequest(secret: String) = Message.PairRequest(secret, verifyCard(contactCard(requireStarted())), mailboxUrl)

    private fun resendPairRequests() {
        val c = contacts ?: return
        for ((fp, pairing) in c.pendingPairings()) {
            val card = c.card(fp) ?: continue
            scope.launch {
                runCatching { sendMessage(card, pairRequest(pairing.secret)) }
                    .onFailure { log("pair request to ${fp.take(8)} not sent yet: ${it.message}") }
            }
        }
    }

    @Synchronized
    private fun rememberLink(linkId: String): Boolean {
        if (!seenLinks.add(linkId)) return false
        if (seenLinks.size > SEEN_LINK_LIMIT) seenLinks.remove(seenLinks.first())
        return true
    }

    private suspend fun onEnvelope(opened: Opened) {
        val message = parseMessage(opened.payload) ?: return
        val contacts = contacts ?: return
        val from = opened.from

        when (message) {
            is Message.PairRequest -> {
                if (message.card.fp != from) return
                // Already paired (e.g. our answer was lost): just answer again.
                if (contacts.get(from)?.status != "paired") {
                    if (!contacts.consumeInvite(message.secret, from)) {
                        return log("ignored a pair request from ${message.card.name}: invite unknown, used or expired")
                    }
                    contacts.upsert(message.card.card, "paired", message.mailbox)
                    contactsChanged()
                    paired.value = contacts.get(from)
                }
                sendMessage(contacts.card(from) ?: return, Message.PairAccept)
            }
            Message.PairAccept -> {
                // Only someone whose invite we answered can accept.
                if (contacts.get(from)?.status != "pending") return
                contacts.upsert(contacts.card(from)!!.card, "paired")
                contactsChanged()
                paired.value = contacts.get(from)
            }
            is Message.ShiiraLink -> {
                val contact = contacts.get(from)
                if (contact?.status != "paired") return log("ignored a link from unpaired device ${from.take(8)}")
                val url = shareableUrl(message.url) ?: return log("ignored a link from ${contact.name}: not an http(s) URL")
                if (!rememberLink(message.linkId)) return
                _links.emit(
                    ReceivedLink(message.linkId, url, cleanTitle(message.title), SharedDevice(contact.fp, contact.name), System.currentTimeMillis()),
                )
            }
            else -> {}
        }
    }

    @Synchronized
    fun start() {
        if (client != null) return
        val id = identity ?: run {
            if (!device.exists()) return
            device.load().also {
                identity = it
                contacts = Contacts(device.dir, it.fingerprint)
                contactsChanged()
            }
        }
        client = MailboxClient(
            http, mailboxUrl, id, scope,
            onEnvelope = ::onEnvelope,
            onConnected = { connected ->
                _status.value = _status.value.copy(connected = connected)
                if (connected) resendPairRequests()
            },
            log = log,
        ).also { it.start() }
        pairJob = scope.launch {
            while (true) {
                delay(PAIR_RETRY_MS)
                resendPairRequests()
            }
        }
        _status.value = LinkShareStatus(true, id.name, id.fingerprint, false)
    }

    @Synchronized
    fun stop() {
        pairJob?.cancel()
        pairJob = null
        client?.stop()
        client = null
        _status.value = _status.value.copy(connected = false)
    }

    /** The network came back or the app is in front again: reconnect now. */
    fun reconnectNow() = client?.reconnectNow()

    /** Creates this device's identity (once) and starts it. */
    suspend fun setup(name: String) {
        device.create(name)
        start()
    }

    /** A one-time link (24 h) for another device to pair with this one. */
    fun createInvite(): PairingInvite {
        val id = requireStarted()
        val secret = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        val expiresAt = System.currentTimeMillis() + INVITE_TTL_MS
        contacts!!.addInvite(hashSecret(secret), expiresAt)
        return PairingInvite(encodeInviteLink(id, secret, mailboxUrl, expiresAt), expiresAt)
    }

    /** Adds the device behind someone's pairing link and asks it to pair; "pending" until it accepts. */
    suspend fun addContact(link: String): Contact {
        val id = requireStarted()
        val invite = parseInviteLink(link)
        require(invite.card.fp != id.fingerprint) { "that's this device's own pairing link" }
        val contact = contacts!!.upsert(invite.card.card, "pending", invite.mailbox, PendingPairing(invite.secret, invite.expiresAt))
        contactsChanged()
        runCatching { sendMessage(invite.card, pairRequest(invite.secret)) }
            .onFailure { log("pair request not sent yet, will retry: ${it.message}") }
        return contact
    }

    fun removeContact(fp: String) {
        contacts?.remove(fp)
        contactsChanged()
    }

    /** Sends a page to a paired device; returns once the mailbox has it. */
    suspend fun sendLink(fp: String, url: String, title: String?): String {
        requireStarted()
        val contacts = contacts!!
        require(contacts.get(fp)?.status == "paired") { "that device is not paired" }
        val safeUrl = shareableUrl(url) ?: throw IllegalArgumentException("only http and https pages can be sent")
        val linkId = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(16).also(SecureRandom()::nextBytes))
        sendMessage(contacts.card(fp)!!, Message.ShiiraLink(linkId, safeUrl, cleanTitle(title)))
        return linkId
    }

    companion object {
        // No read timeout: the inbox socket sits idle for long stretches.
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(25, TimeUnit.SECONDS)
            .build()
    }
}
