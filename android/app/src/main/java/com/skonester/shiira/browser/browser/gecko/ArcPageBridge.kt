package com.skonester.shiira.browser.browser.gecko

import android.util.Log
import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/**
 * Connects the app to `arc_page.js` in each open page, for Boosts, Zap and links that open in
 * Peek, and for the JavaScript console in Developer options. Every page has its own port, and GeckoView says which session it belongs to, so a page
 * can only ever speak for its own tab. Used on the main thread, where GeckoView calls back.
 */
object ArcPageBridge {
    private const val TAG = "ArcPageBridge"
    private const val NATIVE_APP = "shiiraArc"

    /** What a page needs to know. */
    data class PageOptions(
        val peekEnabled: Boolean = false,
        /** Whether the tab is a pinned tab or favorite. */
        val pinned: Boolean = false,
        /** The Boost's style sheet, or empty. */
        val css: String = "",
        /** Whether to pass on what the page writes to its console. */
        val console: Boolean = false
    )

    /** Something a page wrote to its console. */
    data class ConsoleLine(val level: String, val text: String, val source: String, val line: Int)

    /** What Zap would hide now. */
    data class ZapMark(val marked: Boolean, val label: String, val canWiden: Boolean, val canNarrow: Boolean)

    interface Host {
        fun optionsFor(tabId: String, isPrivate: Boolean, url: String): PageOptions
        fun onPeekLink(tabId: String, url: String)
        fun onZapMarked(tabId: String, mark: ZapMark)
        fun onZapTaken(tabId: String, url: String, selector: String)
        fun onConsole(tabId: String, lines: List<ConsoleLine>)
        /** The page is gone, and Zap with it. */
        fun onPageLeft(tabId: String)
    }

    private class Page(val port: WebExtension.Port, val url: String, val isPrivate: Boolean, var sent: PageOptions? = null)

    var host: Host? = null
        set(value) {
            field = value
            refresh()
        }

    private var extension: WebExtension? = null
    private val pages = HashMap<String, Page>()

    internal fun bind(extension: WebExtension) {
        this.extension = extension
        GeckoSessionRegistry.getAllManaged().forEach { attach(it) }
    }

    internal fun attach(managed: GeckoSessionRegistry.ManagedGeckoSession) {
        val bound = extension ?: return
        runCatching {
            managed.session.webExtensionController
                .setMessageDelegate(bound, connectionsFor(managed.tabId, managed.isIncognito), NATIVE_APP)
        }.onFailure { Log.w(TAG, "Could not listen to a page", it) }
    }

    /** Sends pages what has changed: a Boost, a pin or a setting. */
    fun refresh() {
        val current = host ?: return
        pages.forEach { (tabId, page) -> sendOptions(current, tabId, page) }
    }

    /** The tab is gone. */
    internal fun forget(tabId: String) {
        if (pages.remove(tabId) != null) host?.onPageLeft(tabId)
    }

    /** Returns false when the page cannot be reached, for example on the home page. */
    fun startZap(tabId: String): Boolean = send(tabId, "zap_start")
    fun stopZap(tabId: String) = send(tabId, "zap_stop")
    fun widenZap(tabId: String) = send(tabId, "zap_widen")
    fun narrowZap(tabId: String) = send(tabId, "zap_narrow")
    fun takeZap(tabId: String) = send(tabId, "zap_take")

    /** Runs what the user typed in the console. The answer comes back as a console line. */
    fun runInConsole(tabId: String, code: String): Boolean = send(tabId, "console_run") { put("code", code) }

    private fun send(tabId: String, type: String, fill: JSONObject.() -> Unit = {}): Boolean {
        val page = pages[tabId] ?: return false
        return runCatching { page.port.postMessage(JSONObject().put("type", type).apply(fill)) }.isSuccess
    }

    private fun sendOptions(host: Host, tabId: String, page: Page) {
        val options = host.optionsFor(tabId, page.isPrivate, page.url)
        if (options == page.sent) return
        page.sent = options
        runCatching {
            page.port.postMessage(
                JSONObject()
                    .put("type", "options")
                    .put("peekEnabled", options.peekEnabled)
                    .put("pinned", options.pinned)
                    .put("css", options.css)
                    .put("console", options.console)
            )
        }
    }

    private fun connectionsFor(tabId: String, isPrivate: Boolean) = object : WebExtension.MessageDelegate {
        override fun onConnect(port: WebExtension.Port) {
            val sender = port.sender
            if (!sender.isTopLevel || sender.environmentType != WebExtension.MessageSender.ENV_TYPE_CONTENT_SCRIPT) {
                port.disconnect()
                return
            }
            val page = Page(port, sender.url, isPrivate)
            port.setDelegate(object : WebExtension.PortDelegate {
                override fun onPortMessage(message: Any, port: WebExtension.Port) {
                    // Only the page on screen counts, not one that is being left.
                    if (pages[tabId] === page) (message as? JSONObject)?.let { receive(tabId, page, it) }
                }

                override fun onDisconnect(port: WebExtension.Port) {
                    if (pages[tabId] !== page) return
                    pages.remove(tabId)
                    host?.onPageLeft(tabId)
                }
            })
            if (pages.put(tabId, page) != null) host?.onPageLeft(tabId)
            host?.let { sendOptions(it, tabId, page) }
        }
    }

    /** Pages can send anything, so the size is limited here too. */
    internal fun consoleLines(message: JSONObject): List<ConsoleLine> {
        val entries = message.optJSONArray("entries") ?: return emptyList()
        return (0 until minOf(entries.length(), 250)).mapNotNull { entries.optJSONObject(it) }.map {
            ConsoleLine(
                level = it.optString("level"),
                text = it.optString("text").take(4_100),
                source = it.optString("source").take(500),
                line = it.optInt("line")
            )
        }
    }

    private fun receive(tabId: String, page: Page, message: JSONObject) {
        val current = host ?: return
        when (message.optString("type")) {
            "peek_link" -> current.onPeekLink(tabId, message.optString("url"))
            "zap_marked" -> current.onZapMarked(
                tabId,
                ZapMark(
                    marked = message.optBoolean("marked"),
                    label = message.optString("label").take(60),
                    canWiden = message.optBoolean("canWiden"),
                    canNarrow = message.optBoolean("canNarrow")
                )
            )
            "console" -> current.onConsole(tabId, consoleLines(message))
            "zap_taken" -> current.onZapTaken(tabId, page.url, message.optString("selector"))
        }
    }
}
