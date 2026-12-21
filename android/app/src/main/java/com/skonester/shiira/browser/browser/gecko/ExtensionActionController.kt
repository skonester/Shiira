package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebExtension

/**
 * Full Mozilla GeckoView WebExtension Action, Popup, and Tab Delegation Controller.
 *
 * Bridges:
 * 1. `WebExtension.ActionDelegate` (global + per-session) for browser/page actions, live badge
 *    counters (e.g. uBlock Origin blocked count), real extension icons, and interactive popups.
 * 2. `WebExtension.TabDelegate` (`onNewTab`) & `WebExtension.SessionTabDelegate` (`onCloseTab`,
 *    `onUpdateTab`) so `browser.tabs.create/update/remove` from extensions opens real Gecko tabs.
 * 3. `WebExtensionController.setTabActive(session, true/false)` so extensions always know which
 *    GeckoView tab is currently active (required for uBlock Origin panel, Element Picker, Dark
 *    Reader per-site toggle, Bitwarden autofill, etc.).
 */
object ExtensionActionController {

    private const val TAG = "ExtensionActionCtrl"

    data class ExtensionActionSnapshot(
        val extensionId: String,
        val title: String? = null,
        val badgeText: String? = null,
        val badgeBackgroundColor: Int? = null,
        val badgeTextColor: Int? = null,
        val enabled: Boolean = true,
        val hasAction: Boolean = false,
        val iconBitmap: Bitmap? = null
    )

    data class ActiveExtensionPopup(
        val extensionId: String,
        val extensionName: String,
        val optionsPageUrl: String?,
        val session: GeckoSession,
        val isLoading: Boolean = true,
        val progress: Int = 15,
        val currentUrl: String = "",
        val loadError: String? = null
    )

    interface TabBridge {
        fun onOpenExtensionTab(
            url: String,
            title: String?,
            selectTab: Boolean,
            isIncognito: Boolean,
            openerTabId: String?
        ): GeckoSession?

        fun onOpenOptionsPage(url: String, title: String?, isIncognito: Boolean = false)
        fun onSelectTab(tabId: String)
        fun onCloseTab(tabId: String)
        fun isActiveTabIncognito(): Boolean
        fun activeTabId(): String?
    }

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val defaultBrowserActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val defaultPageActions = ConcurrentHashMap<String, WebExtension.Action>()
    private val sessionBrowserActions = ConcurrentHashMap<String, ConcurrentHashMap<String, WebExtension.Action>>()
    private val sessionPageActions = ConcurrentHashMap<String, ConcurrentHashMap<String, WebExtension.Action>>()
    private val iconCache = ConcurrentHashMap<String, Bitmap>()

    private val _actionSnapshots = MutableStateFlow<Map<String, ExtensionActionSnapshot>>(emptyMap())
    val actionSnapshots: StateFlow<Map<String, ExtensionActionSnapshot>> = _actionSnapshots.asStateFlow()

    private val _extensionIcons = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val extensionIcons: StateFlow<Map<String, Bitmap>> = _extensionIcons.asStateFlow()

    private val _activePopup = MutableStateFlow<ActiveExtensionPopup?>(null)
    val activePopup: StateFlow<ActiveExtensionPopup?> = _activePopup.asStateFlow()

    @Volatile
    var tabBridge: TabBridge? = null

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var attachedPopupViewRef: java.lang.ref.WeakReference<org.mozilla.geckoview.GeckoView>? = null

    @Volatile
    private var activeGeckoTabId: String? = null

    private val popupLock = Any()

    @Volatile
    private var activeGeckoSession: GeckoSession? = null

    private fun runOnMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    fun registerAppContext(context: Context) {
        appContextRef = context.applicationContext
    }

    fun attachPopupView(
        session: GeckoSession,
        view: org.mozilla.geckoview.GeckoView
    ) {
        runCatching {
            val activeSession = synchronized(popupLock) { _activePopup.value?.session }
            if (activeSession !== session) return
            val previous = view.session
            if (previous != null && previous !== session) {
                if (previous.isOpen) {
                    runCatching { previous.setActive(false) }
                }
                runCatching { view.releaseSession() }
            }
            if (!session.isOpen) {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextRef?.let { GeckoRuntimeProvider.get(it) }
                if (rt != null) {
                    runCatching { session.open(rt) }
                    val url = synchronized(popupLock) {
                        _activePopup.value?.takeIf { it.session === session }?.currentUrl
                    }
                    if (!url.isNullOrBlank()) {
                        runCatching { session.loadUri(url) }
                    }
                }
            }
            if (view.session !== session && session.isOpen) {
                view.setSession(session)
            }
            if (session.isOpen) {
                runCatching { session.setActive(true) }
            }
            attachedPopupViewRef = java.lang.ref.WeakReference(view)
        }.onFailure { t ->
            Log.w(TAG, "attachPopupView failed", t)
        }
    }

    fun detachPopupView(
        view: org.mozilla.geckoview.GeckoView,
        expectedSession: GeckoSession? = null
    ) {
        runCatching {
            val current = view.session
            if (current != null && (expectedSession == null || current === expectedSession)) {
                if (current.isOpen) {
                    runCatching { current.setActive(false) }
                }
                runCatching { view.releaseSession() }
            }
            if (attachedPopupViewRef?.get() === view) {
                attachedPopupViewRef = null
            }
        }
    }

    private val globalActionDelegate = object : WebExtension.ActionDelegate {
        override fun onBrowserAction(
            extension: WebExtension,
            session: GeckoSession?,
            action: WebExtension.Action
        ) {
            if (session == null) {
                defaultBrowserActions[extension.id] = action
            } else {
                val tabId = GeckoSessionRegistry.findTabIdForSession(session)
                if (tabId != null) {
                    sessionBrowserActions
                        .computeIfAbsent(tabId) { ConcurrentHashMap() }[extension.id] = action
                } else {
                    defaultBrowserActions[extension.id] = action
                }
            }
            loadActionIconIfPresent(extension.id, action)
            recomputeSnapshots()
        }

        override fun onPageAction(
            extension: WebExtension,
            session: GeckoSession?,
            action: WebExtension.Action
        ) {
            if (session == null) {
                defaultPageActions[extension.id] = action
            } else {
                val tabId = GeckoSessionRegistry.findTabIdForSession(session)
                if (tabId != null) {
                    sessionPageActions
                        .computeIfAbsent(tabId) { ConcurrentHashMap() }[extension.id] = action
                } else {
                    defaultPageActions[extension.id] = action
                }
            }
            loadActionIconIfPresent(extension.id, action)
            recomputeSnapshots()
        }

        override fun onTogglePopup(
            extension: WebExtension,
            action: WebExtension.Action
        ): GeckoResult<GeckoSession> {
            if (_activePopup.value?.extensionId == extension.id) {
                dismissPopup()
                return GeckoResult.fromValue(null)
            }
            return openPopupSessionResult(extension)
        }

        override fun onOpenPopup(
            extension: WebExtension,
            action: WebExtension.Action
        ): GeckoResult<GeckoSession> {
            return openPopupSessionResult(extension)
        }
    }

    private val globalTabDelegate = object : WebExtension.TabDelegate {
        override fun onNewTab(
            source: WebExtension,
            createDetails: WebExtension.CreateTabDetails
        ): GeckoResult<GeckoSession> {
            val selectTab = createDetails.active ?: true
            val targetUrl = createDetails.url?.trim().orEmpty().ifBlank { "about:blank" }
            val extName = source.metaData?.name?.takeIf { it.isNotBlank() }
            val isExtensionInternal = targetUrl.startsWith("moz-extension://", ignoreCase = true)
            val allowPrivateExt = source.metaData?.allowedInPrivateBrowsing == true
            val isIncognito = (tabBridge?.isActiveTabIncognito() == true) &&
                (!isExtensionInternal || allowPrivateExt)
            val openerId = activeGeckoTabId ?: tabBridge?.activeTabId()

            if (selectTab) {
                dismissPopup()
            }
            val result = GeckoResult<GeckoSession>()
            runOnMain {
                val bridge = tabBridge
                if (bridge == null) {
                    Log.w(TAG, "onNewTab ignored: tabBridge is null (ext=${source.id}, url=$targetUrl)")
                    result.complete(null)
                    return@runOnMain
                }
                val session = runCatching {
                    bridge.onOpenExtensionTab(
                        url = targetUrl,
                        title = if (targetUrl.startsWith("moz-extension://", ignoreCase = true)) extName else null,
                        selectTab = selectTab,
                        isIncognito = isIncognito,
                        openerTabId = openerId
                    )
                }.onFailure { t ->
                    Log.w(TAG, "onNewTab failed for ext=${source.id} url=$targetUrl", t)
                }.getOrNull()
                result.complete(session)
            }
            return result
        }

        override fun onOpenOptionsPage(source: WebExtension) {
            runOnMain {
                openExtensionOptions(source)
            }
        }
    }

    /**
     * Binds Action + Tab delegates onto every installed user [WebExtension] and attaches
     * per-session delegates to all currently open [GeckoSession]s.
     */
    fun bindExtensions(runtime: GeckoRuntime, extensions: List<WebExtension>) {
        val validIds = extensions.map { it.id }.toSet()
        defaultBrowserActions.keys.retainAll(validIds)
        defaultPageActions.keys.retainAll(validIds)
        sessionBrowserActions.values.forEach { it.keys.retainAll(validIds) }
        sessionPageActions.values.forEach { it.keys.retainAll(validIds) }

        val activePopupId = _activePopup.value?.extensionId
        if (activePopupId != null) {
            val activeExt = extensions.firstOrNull { it.id == activePopupId }
            if (activeExt == null || activeExt.metaData?.enabled == false) {
                dismissPopup()
            }
        }

        val openSessions = GeckoSessionRegistry.getAllManaged()
        runOnMain {
            extensions.forEach { ext ->
                runCatching { ext.setActionDelegate(globalActionDelegate) }
                    .onFailure { Log.w(TAG, "setActionDelegate failed for ${ext.id}", it) }
                runCatching { ext.setTabDelegate(globalTabDelegate) }
                    .onFailure { Log.w(TAG, "setTabDelegate failed for ${ext.id}", it) }
                loadMetadataIconIfNeeded(ext)
                openSessions.forEach { managed ->
                    attachExtensionToSession(ext, managed)
                }
            }
            recomputeSnapshots()
        }
    }

    /**
     * Wires per-session WebExtension action and tab delegates when a new [GeckoSession] is created.
     */
    fun attachSessionDelegates(managed: GeckoSessionRegistry.ManagedGeckoSession) {
        val installed = ExtensionManager.extensions.value
        if (installed.isEmpty()) return
        runOnMain {
            installed.forEach { ext ->
                attachExtensionToSession(ext, managed)
            }
        }
    }

    private fun attachExtensionToSession(
        ext: WebExtension,
        managed: GeckoSessionRegistry.ManagedGeckoSession
    ) {
        val tabId = managed.tabId
        val session = managed.session
        runCatching {
            session.webExtensionController.setActionDelegate(
                ext,
                object : WebExtension.ActionDelegate {
                    override fun onBrowserAction(
                        extension: WebExtension,
                        targetSession: GeckoSession?,
                        action: WebExtension.Action
                    ) {
                        sessionBrowserActions
                            .computeIfAbsent(tabId) { ConcurrentHashMap() }[extension.id] = action
                        loadActionIconIfPresent(extension.id, action)
                        if (activeGeckoTabId == tabId) {
                            recomputeSnapshots()
                        }
                    }

                    override fun onPageAction(
                        extension: WebExtension,
                        targetSession: GeckoSession?,
                        action: WebExtension.Action
                    ) {
                        sessionPageActions
                            .computeIfAbsent(tabId) { ConcurrentHashMap() }[extension.id] = action
                        loadActionIconIfPresent(extension.id, action)
                        if (activeGeckoTabId == tabId) {
                            recomputeSnapshots()
                        }
                    }

                    override fun onTogglePopup(
                        extension: WebExtension,
                        action: WebExtension.Action
                    ): GeckoResult<GeckoSession> {
                        return globalActionDelegate.onTogglePopup(extension, action)
                    }

                    override fun onOpenPopup(
                        extension: WebExtension,
                        action: WebExtension.Action
                    ): GeckoResult<GeckoSession> {
                        return globalActionDelegate.onOpenPopup(extension, action)
                    }
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "session.setActionDelegate failed for ext=${ext.id} tab=$tabId", t)
        }

        runCatching {
            session.webExtensionController.setTabDelegate(
                ext,
                object : WebExtension.SessionTabDelegate {
                    override fun onCloseTab(
                        source: WebExtension?,
                        targetSession: GeckoSession
                    ): GeckoResult<AllowOrDeny> {
                        runOnMain { tabBridge?.onCloseTab(tabId) }
                        return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    }

                    override fun onUpdateTab(
                        source: WebExtension,
                        targetSession: GeckoSession,
                        details: WebExtension.UpdateTabDetails
                    ): GeckoResult<AllowOrDeny> {
                        if (details.active == true) {
                            runOnMain { tabBridge?.onSelectTab(tabId) }
                        }
                        return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    }
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "session.setTabDelegate failed for ext=${ext.id} tab=$tabId", t)
        }
    }

    /**
     * Cleans up per-session action maps and active state when a Gecko tab is closed.
     */
    fun detachSessionDelegates(tabId: String, session: GeckoSession) {
        sessionBrowserActions.remove(tabId)
        sessionPageActions.remove(tabId)
        if (activeGeckoSession === session) {
            setTabActive(tabId, session, false)
        }
    }

    /**
     * Notifies GeckoView's [org.mozilla.geckoview.WebExtensionController] which tab is currently
     * active so WebExtensions (`browser.tabs.query({ active: true })`, uBlock popup, Element
     * Picker, Dark Reader per-site toggle) target the right tab.
     */
    fun setTabActive(tabId: String, session: GeckoSession, active: Boolean) {
        val controller = GeckoRuntimeProvider.currentOrNull?.webExtensionController
        if (active) {
            val previous = activeGeckoSession
            if (previous != null && previous !== session) {
                runCatching { controller?.setTabActive(previous, false) }
            }
            activeGeckoTabId = tabId
            activeGeckoSession = session
            runCatching { controller?.setTabActive(session, true) }
            recomputeSnapshots()
        } else {
            runCatching { controller?.setTabActive(session, false) }
            if (activeGeckoSession === session) {
                activeGeckoSession = null
                activeGeckoTabId = null
                recomputeSnapshots()
            }
        }
    }

    /**
     * Opens an extension's interactive popup panel (browserAction / pageAction) on the active tab,
     * falling back to its options/dashboard page if the extension has no toolbar action.
     * Returns `true` if an action or options page was launched.
     */
    fun openExtensionPopupOrOptions(
        context: Context,
        extension: WebExtension,
        activeTabId: String?
    ): Boolean {
        registerAppContext(context)
        ExtensionManager.ensureBound(context) ?: return false
        if (activeTabId != null) {
            GeckoSessionRegistry.getManaged(activeTabId)?.let { managed ->
                setTabActive(activeTabId, managed.session, true)
            }
        }
        if (_activePopup.value?.extensionId == extension.id) {
            dismissPopup()
        }
        val action = resolveMergedAction(extension.id, activeTabId ?: activeGeckoTabId)
        if (action != null && action.enabled != false) {
            runCatching {
                action.click()
            }.onSuccess {
                return true
            }.onFailure { t ->
                Log.w(TAG, "action.click() failed for ext=${extension.id}; falling back to options", t)
            }
        }
        return openExtensionOptions(extension)
    }

    /**
     * Opens the extension's full Dashboard / Options page (`optionsPageUrl`) in a real GeckoView tab.
     * Never falls back to raw `baseUrl` (which renders a blank directory or error page).
     */
    fun openExtensionOptions(extension: WebExtension): Boolean {
        val optionsUrl = extension.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() } ?: return false
        val name = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
        val usePrivate = (tabBridge?.isActiveTabIncognito() == true) &&
            (extension.metaData?.allowedInPrivateBrowsing == true)
        dismissPopup()
        val bridge = tabBridge ?: return false
        runOnMain {
            bridge.onOpenOptionsPage(optionsUrl, name, usePrivate)
        }
        return true
    }

    fun hasInteractiveAction(extensionId: String, tabId: String? = activeGeckoTabId): Boolean {
        return resolveMergedAction(extensionId, tabId) != null
    }

    fun resolveDisplayNameForUrl(url: String): String? {
        if (!url.startsWith("moz-extension://", ignoreCase = true)) return null
        val match = ExtensionManager.extensions.value.firstOrNull { ext ->
            val base = ext.metaData?.baseUrl?.takeIf { it.isNotBlank() } ?: return@firstOrNull false
            url.startsWith(base, ignoreCase = true)
        } ?: return null
        return match.metaData?.name?.takeIf { it.isNotBlank() }
    }

    fun reloadActivePopup() {
        val current = synchronized(popupLock) { _activePopup.value } ?: return
        runOnMain {
            synchronized(popupLock) {
                if (_activePopup.value?.session === current.session) {
                    _activePopup.value = current.copy(isLoading = true, progress = 15, loadError = null)
                } else {
                    return@runOnMain
                }
            }
            runCatching {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextRef?.let { GeckoRuntimeProvider.get(it) }
                if (!current.session.isOpen && rt != null) {
                    current.session.open(rt)
                    if (current.currentUrl.isNotBlank()) {
                        current.session.loadUri(current.currentUrl)
                        return@runCatching
                    }
                }
                if (current.session.isOpen) {
                    current.session.reload()
                }
            }
        }
    }

    fun dismissPopup() {
        val current = synchronized(popupLock) {
            val prev = _activePopup.value ?: return
            _activePopup.value = null
            prev
        }
        GeckoPromptBridge.dismissPromptsForSession(current.session)
        runOnMain {
            runCatching {
                val attachedView = attachedPopupViewRef?.get()
                if (attachedView != null && attachedView.session === current.session) {
                    attachedView.releaseSession()
                    attachedPopupViewRef = null
                }
            }
            if (current.session.isOpen) {
                runCatching { current.session.setActive(false) }
            }
            runCatching { current.session.close() }
        }
    }

    private fun openPopupSessionResult(extension: WebExtension): GeckoResult<GeckoSession> {
        val result = GeckoResult<GeckoSession>()
        runOnMain {
            dismissPopup()
            val runtime = GeckoRuntimeProvider.currentOrNull
                ?: appContextRef?.let { GeckoRuntimeProvider.get(it) }
            if (runtime == null) {
                Log.w(TAG, "Cannot open extension popup for ${extension.id}: GeckoRuntime unavailable")
                result.complete(null)
                return@runOnMain
            }

            val extName = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
            val optionsUrl = extension.metaData?.optionsPageUrl?.takeIf { it.isNotBlank() }
            val usePrivate = (tabBridge?.isActiveTabIncognito() == true) &&
                (extension.metaData?.allowedInPrivateBrowsing == true)
            val contextId = GeckoSessionSettingsMapper.resolveSessionContextId(
                profileId = GeckoSessionRegistry.activeProfileId,
                isIncognito = usePrivate
            )

            val popupSettings = GeckoSessionSettings.Builder()
                .usePrivateMode(usePrivate)
                .useTrackingProtection(false)
                .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                .viewportMode(GeckoSessionSettings.VIEWPORT_MODE_MOBILE)
                .userAgentMode(GeckoSessionSettings.USER_AGENT_MODE_MOBILE)
                .apply {
                    if (contextId != null) contextId(contextId)
                }
                .build()
            val popupSession = GeckoSession(popupSettings)
            wirePopupSessionDelegates(popupSession, extName, usePrivate)

            val opened = runCatching {
                // GeckoView WebExtension.Action.openPopup() calls setIsExtensionPopup(true) and
                // loadUri(popupUrl) directly WITHOUT calling session.open(runtime); opening here
                // ensures mWindow and the GeckoRuntime IPC channel exist so the popup renders.
                popupSession.open(runtime)
                popupSession.setActive(true)
                true
            }.onFailure { t ->
                Log.e(TAG, "Failed to open popup GeckoSession for ${extension.id}", t)
                runCatching { popupSession.close() }
            }.getOrDefault(false)

            if (!opened) {
                result.complete(null)
                return@runOnMain
            }

            synchronized(popupLock) {
                _activePopup.value = ActiveExtensionPopup(
                    extensionId = extension.id,
                    extensionName = extName,
                    optionsPageUrl = optionsUrl,
                    session = popupSession,
                    isLoading = true,
                    progress = 15
                )
            }
            result.complete(popupSession)
        }
        return result
    }

    private inline fun updateActivePopupIfMatches(
        session: GeckoSession,
        crossinline transform: (ActiveExtensionPopup) -> ActiveExtensionPopup
    ) {
        synchronized(popupLock) {
            val current = _activePopup.value ?: return
            if (current.session === session) {
                _activePopup.value = transform(current)
            }
        }
    }

    private fun wirePopupSessionDelegates(
        popupSession: GeckoSession,
        extName: String,
        isIncognito: Boolean
    ) {
        popupSession.promptDelegate = GeckoPromptBridge.createDelegate()
        popupSession.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                val clean = url.trim()
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            isLoading = true,
                            progress = 20,
                            currentUrl = clean.ifBlank { it.currentUrl },
                            loadError = null
                        )
                    }
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            progress = clamped,
                            isLoading = clamped in 1..99
                        )
                    }
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            isLoading = false,
                            progress = 100
                        )
                    }
                }
            }
        }
        popupSession.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onCloseRequest(session: GeckoSession) {
                dismissPopup()
            }

            override fun onCrash(session: GeckoSession) {
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Extension panel process stopped unexpectedly."
                        )
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Extension panel was closed by system memory manager."
                        )
                    }
                }
            }

            override fun onExternalResponse(
                session: GeckoSession,
                response: org.mozilla.geckoview.WebResponse
            ) {
                val url = response.uri
                if (url.isNotBlank()) {
                    dismissPopup()
                    runOnMain { tabBridge?.onOpenOptionsPage(url, extName, isIncognito) }
                }
            }
        }
        popupSession.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession> {
                val targetUrl = uri.trim().ifBlank { "about:blank" }
                dismissPopup()
                val res = GeckoResult<GeckoSession>()
                runOnMain {
                    val created = tabBridge?.onOpenExtensionTab(
                        url = targetUrl,
                        title = if (targetUrl.startsWith("moz-extension://", ignoreCase = true)) extName else null,
                        selectTab = true,
                        isIncognito = isIncognito,
                        openerTabId = activeGeckoTabId
                    )
                    res.complete(created)
                }
                return res
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: org.mozilla.geckoview.WebRequestError
            ): GeckoResult<String>? {
                runOnMain {
                    updateActivePopupIfMatches(session) {
                        it.copy(
                            isLoading = false,
                            loadError = "Could not load extension panel (error ${error.code})."
                        )
                    }
                }
                return GeckoResult.fromValue(null)
            }

            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny> {
                val targetUri = request.uri.trim()
                val isExtensionInternal = targetUri.startsWith("moz-extension://", ignoreCase = true) ||
                    targetUri.startsWith("about:", ignoreCase = true) ||
                    targetUri.startsWith("data:", ignoreCase = true) ||
                    targetUri.startsWith("blob:", ignoreCase = true) ||
                    targetUri.startsWith("javascript:", ignoreCase = true)
                if (isExtensionInternal) {
                    if (targetUri.startsWith("moz-extension://", ignoreCase = true)) {
                        runOnMain {
                            updateActivePopupIfMatches(session) {
                                if (it.currentUrl.isBlank()) it.copy(currentUrl = targetUri) else it
                            }
                        }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                // Never navigate inside the privileged popup session for http(s) or external schemes.
                if (targetUri.startsWith("http://", ignoreCase = true) ||
                    targetUri.startsWith("https://", ignoreCase = true)
                ) {
                    val triggeredByPopup = _activePopup.value?.session === session &&
                        (request.hasUserGesture ||
                            request.triggerUri?.startsWith("moz-extension://", ignoreCase = true) == true)
                    if (triggeredByPopup) {
                        dismissPopup()
                        runOnMain {
                            tabBridge?.onOpenOptionsPage(targetUri, null, isIncognito)
                        }
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val parsed = runCatching { Uri.parse(targetUri) }.getOrNull()
                val scheme = parsed?.scheme?.lowercase().orEmpty()
                if (scheme == "file" || scheme == "content" || scheme.isBlank()) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (request.hasUserGesture && parsed != null) {
                    val ctx = appContextRef
                    if (ctx != null) {
                        dismissPopup()
                        runOnMain {
                            com.skonester.shiira.browser.browser.handleExternalBrowserScheme(
                                context = ctx,
                                uri = parsed,
                                onFallbackUrl = { fallback ->
                                    tabBridge?.onOpenOptionsPage(fallback, null, isIncognito)
                                },
                                onError = {}
                            )
                        }
                    }
                }
                return GeckoResult.fromValue(AllowOrDeny.DENY)
            }
        }
    }

    private fun resolveMergedAction(extensionId: String, tabId: String?): WebExtension.Action? {
        val defaultBrowser = defaultBrowserActions[extensionId]
        val sessionBrowser = tabId?.let { sessionBrowserActions[it]?.get(extensionId) }
        val mergedBrowser = when {
            sessionBrowser != null && defaultBrowser != null -> sessionBrowser.withDefault(defaultBrowser)
            sessionBrowser != null -> sessionBrowser
            else -> defaultBrowser
        }
        if (mergedBrowser != null) return mergedBrowser

        val defaultPage = defaultPageActions[extensionId]
        val sessionPage = tabId?.let { sessionPageActions[it]?.get(extensionId) }
        return when {
            sessionPage != null && defaultPage != null -> sessionPage.withDefault(defaultPage)
            sessionPage != null -> sessionPage
            else -> defaultPage
        }
    }

    private fun recomputeSnapshots() {
        val tabId = activeGeckoTabId
        val installed = ExtensionManager.extensions.value
        val result = LinkedHashMap<String, ExtensionActionSnapshot>(installed.size)
        installed.forEach { ext ->
            val merged = resolveMergedAction(ext.id, tabId)
            val extEnabled = ext.metaData?.enabled != false
            result[ext.id] = ExtensionActionSnapshot(
                extensionId = ext.id,
                title = merged?.title?.takeIf { it.isNotBlank() } ?: ext.metaData?.name,
                badgeText = merged?.badgeText?.takeIf { it.isNotBlank() },
                badgeBackgroundColor = merged?.badgeBackgroundColor,
                badgeTextColor = merged?.badgeTextColor,
                enabled = extEnabled && (merged?.enabled ?: true),
                hasAction = merged != null,
                iconBitmap = iconCache[ext.id]
            )
        }
        _actionSnapshots.value = result
    }

    private fun loadActionIconIfPresent(extensionId: String, action: WebExtension.Action) {
        val img = action.icon ?: return
        runCatching {
            img.getBitmap(96).accept(
                { bmp ->
                    if (bmp != null) {
                        iconCache[extensionId] = bmp
                        _extensionIcons.value = iconCache.toMap()
                        recomputeSnapshots()
                    }
                },
                { _ -> }
            )
        }
    }

    private fun loadMetadataIconIfNeeded(extension: WebExtension) {
        if (iconCache.containsKey(extension.id)) return
        val img = extension.metaData?.icon ?: return
        runCatching {
            img.getBitmap(96).accept(
                { bmp ->
                    if (bmp != null && !iconCache.containsKey(extension.id)) {
                        iconCache[extension.id] = bmp
                        _extensionIcons.value = iconCache.toMap()
                        recomputeSnapshots()
                    }
                },
                { _ -> }
            )
        }
    }
}
