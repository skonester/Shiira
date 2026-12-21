package com.skonester.shiira.browser.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.core.net.toUri
import com.skonester.shiira.browser.browser.gecko.EngineCookieSyncBridge
import com.skonester.shiira.browser.browser.gecko.GeckoContextMenuBridge
import com.skonester.shiira.browser.browser.gecko.GeckoDownloadHelper
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController
import com.skonester.shiira.browser.browser.gecko.GeckoPromptBridge
import com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.browser.gecko.GeckoSessionSettingsMapper
import com.skonester.shiira.browser.browser.resolveExternalAppCandidate
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.ui.gecko.PullRefreshGeckoLayout
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.WebRequestError
import org.mozilla.geckoview.WebResponse

private const val SERVICE_GECKO_TAG = "ServiceScreenGecko"
private val serviceMainHandler by lazy { Handler(Looper.getMainLooper()) }


internal class ServiceGeckoHolder(
    val initialUrl: String,
    initialSettings: BrowserSettings = BrowserSettings()
) {
    @Volatile var session: GeckoSession? = null
    @Volatile var serviceTabId: String? = null
    @Volatile var attachedViewRef: java.lang.ref.WeakReference<org.mozilla.geckoview.GeckoView>? = null
    @Volatile var scrollY: Int = 0
    @Volatile var canGoBack: Boolean = false
    @Volatile var currentUrl: String = initialUrl
    @Volatile var disposed: Boolean = false
    @Volatile var crashCount: Int = 0
    @Volatile var latestSettings: BrowserSettings = initialSettings
}

private inline fun runOnMainIfAlive(
    holder: ServiceGeckoHolder,
    crossinline block: () -> Unit
) {
    if (holder.disposed) return
    if (Looper.myLooper() == Looper.getMainLooper()) {
        if (!holder.disposed) block()
    } else {
        serviceMainHandler.post {
            if (!holder.disposed) block()
        }
    }
}

internal fun createServiceGeckoHolder(
    initialUrl: String,
    initialSettings: BrowserSettings = BrowserSettings()
): ServiceGeckoHolder =
    ServiceGeckoHolder(initialUrl = initialUrl, initialSettings = initialSettings)

internal fun applyServiceSessionSettings(
    holder: ServiceGeckoHolder,
    settings: BrowserSettings
) {
    holder.latestSettings = settings
    EngineCookieSyncBridge.updatePageZoomPercent(settings.textZoomPercent)
    val session = holder.session ?: return
    if (!session.isOpen) return
    runCatching {
        val s = session.settings
        s.allowJavascript = settings.javascriptEnabled
        s.useTrackingProtection = GeckoSessionSettingsMapper.shouldUseTrackingProtection(
            url = holder.currentUrl.ifBlank { holder.initialUrl },
            isIncognito = false,
            settings = settings
        )
        s.userAgentMode = if (settings.defaultDesktopSite) {
            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        }
        s.viewportMode = if (settings.defaultDesktopSite) {
            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
        } else {
            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        }
    }
}

internal fun openAndLoadServiceSession(
    context: Context,
    serviceKey: String,
    activeProfileId: String,
    holder: ServiceGeckoHolder,
    settings: BrowserSettings,
    onUrlChanged: (String) -> Unit,
    onLoadingStateChange: (isLoading: Boolean, progress: Int) -> Unit,
    onMainFrameError: () -> Unit,
    onOpenInRealTab: (String) -> Unit,
    onSitePermissionRequest: ((tabId: String, origin: String, permission: SitePermission, onResult: (Boolean) -> Unit) -> Unit)? = null
): Boolean {
    if (holder.disposed) return false
    holder.latestSettings = settings
    val existing = holder.session
    if (existing != null && existing.isOpen) {
        applyServiceSessionSettings(holder, settings)
        return true
    }

    val appContext = context.applicationContext
    val runtime = runCatching { GeckoRuntimeProvider.get(appContext, settings) }.getOrNull()
    if (runtime == null) {
        Log.w(SERVICE_GECKO_TAG, "GeckoRuntime unavailable while opening service=$serviceKey")
        runOnMainIfAlive(holder) { onMainFrameError() }
        return false
    }

    val serviceTabId = "service_${serviceKey}_$activeProfileId"

    return try {
        val contextId = GeckoSessionSettingsMapper.resolveSessionContextId(
            profileId = activeProfileId,
            isIncognito = false
        )
        val useTracking = GeckoSessionSettingsMapper.shouldUseTrackingProtection(
            url = holder.currentUrl.ifBlank { holder.initialUrl },
            isIncognito = false,
            settings = settings
        )
        val sessionSettings = GeckoSessionSettings.Builder()
            .usePrivateMode(false)
            .useTrackingProtection(useTracking)
            .allowJavascript(settings.javascriptEnabled)
            .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
            .userAgentMode(
                if (settings.defaultDesktopSite) {
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                }
            )
            .viewportMode(
                if (settings.defaultDesktopSite) {
                    GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                } else {
                    GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                }
            )
            .apply {
                if (contextId != null) contextId(contextId)
            }
            .build()

        val session = existing ?: GeckoSession(sessionSettings)
        holder.serviceTabId = serviceTabId
        holder.session = session

        EngineCookieSyncBridge.updatePageZoomPercent(settings.textZoomPercent)
        session.mediaSessionDelegate = GeckoMediaSessionController.createDelegate(appContext, serviceTabId)
        session.promptDelegate = GeckoPromptBridge.createDelegate()
        session.permissionDelegate = object : GeckoSession.PermissionDelegate {
            override fun onAndroidPermissionsRequest(
                session: GeckoSession,
                permissions: Array<out String>?,
                callback: GeckoSession.PermissionDelegate.Callback
            ) {
                val permList = permissions?.filter { it.isNotBlank() }.orEmpty()
                if (permList.isEmpty()) {
                    callback.grant()
                    return
                }
                GeckoContextMenuBridge.requestAndroidPermissions(serviceTabId, permList) { granted ->
                    if (granted) callback.grant() else callback.reject()
                }
            }

            override fun onMediaPermissionRequest(
                session: GeckoSession,
                uri: String,
                video: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                audio: Array<out GeckoSession.PermissionDelegate.MediaSource>?,
                callback: GeckoSession.PermissionDelegate.MediaCallback
            ) {
                val selectedVideo = video?.firstOrNull()
                val selectedAudio = audio?.firstOrNull()
                val permReq = onSitePermissionRequest
                if ((selectedVideo == null && selectedAudio == null) || permReq == null) {
                    callback.reject()
                    return
                }
                val host = runCatching { uri.toUri().host }.getOrNull().orEmpty().ifBlank { uri }
                when {
                    selectedVideo != null && selectedAudio != null -> {
                        permReq(serviceTabId, host, SitePermission.CAMERA) { camAllowed ->
                            permReq(serviceTabId, host, SitePermission.MICROPHONE) { micAllowed ->
                                val grantVideo = if (camAllowed) selectedVideo else null
                                val grantAudio = if (micAllowed) selectedAudio else null
                                if (grantVideo != null || grantAudio != null) {
                                    callback.grant(grantVideo, grantAudio)
                                } else {
                                    callback.reject()
                                }
                            }
                        }
                    }
                    selectedVideo != null -> {
                        permReq(serviceTabId, host, SitePermission.CAMERA) { camAllowed ->
                            if (camAllowed) callback.grant(selectedVideo, null) else callback.reject()
                        }
                    }
                    else -> {
                        permReq(serviceTabId, host, SitePermission.MICROPHONE) { micAllowed ->
                            if (micAllowed) callback.grant(null, selectedAudio) else callback.reject()
                        }
                    }
                }
            }

            override fun onContentPermissionRequest(
                session: GeckoSession,
                perm: GeckoSession.PermissionDelegate.ContentPermission
            ): GeckoResult<Int>? {
                val sitePerm = when (perm.permission) {
                    GeckoSession.PermissionDelegate.PERMISSION_GEOLOCATION -> SitePermission.LOCATION
                    GeckoSession.PermissionDelegate.PERMISSION_DESKTOP_NOTIFICATION -> SitePermission.NOTIFICATIONS
                    GeckoSession.PermissionDelegate.PERMISSION_STORAGE_ACCESS,
                    GeckoSession.PermissionDelegate.PERMISSION_TRACKING,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_AUDIBLE,
                    GeckoSession.PermissionDelegate.PERMISSION_AUTOPLAY_INAUDIBLE -> {
                        val decision = GeckoSessionSettingsMapper.resolveContentPermissionValue(
                            permission = perm.permission,
                            pageUri = perm.uri,
                            thirdPartyOrigin = perm.thirdPartyOrigin,
                            privateMode = false,
                            settings = holder.latestSettings
                        )
                        return GeckoResult.fromValue(decision)
                    }
                    else -> return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT)
                }
                val permReq = onSitePermissionRequest
                    ?: return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                val host = runCatching { perm.uri.toUri().host }.getOrNull().orEmpty().ifBlank { perm.uri }
                val res = GeckoResult<Int>()
                permReq(serviceTabId, host, sitePerm) { allowed ->
                    res.complete(
                        if (allowed) {
                            GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                        } else {
                            GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                        }
                    )
                }
                return res
            }
        }

        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                holder.scrollY = scrollY
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                if (holder.disposed) return GeckoResult.fromValue(AllowOrDeny.DENY)
                val targetUrl = request.uri.trim()
                if (targetUrl.isEmpty()) return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                return when (val action = classifyServiceNavigation(targetUrl)) {
                    ServiceNavAction.AllowInContainer -> GeckoResult.fromValue(AllowOrDeny.ALLOW)
                    is ServiceNavAction.OpenInBrowserTab -> {
                        val stripped = stripServiceEmbedParam(action.url)
                        runOnMainIfAlive(holder) { onOpenInRealTab(stripped) }
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                    is ServiceNavAction.OpenExternalScheme -> {
                        runOnMainIfAlive(holder) {
                            launchServiceExternalScheme(
                                appContext = appContext,
                                serviceTabId = serviceTabId,
                                holder = holder,
                                rawUri = action.uriString,
                                onFallbackUrl = { fallback -> onOpenInRealTab(fallback) }
                            )
                        }
                        GeckoResult.fromValue(AllowOrDeny.DENY)
                    }
                }
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                if (holder.disposed) return GeckoResult.fromValue(null)
                val trimmed = uri.trim()
                if (trimmed.isNotEmpty() && !trimmed.equals("about:blank", ignoreCase = true)) {
                    when (val action = classifyServiceNavigation(trimmed)) {
                        is ServiceNavAction.OpenExternalScheme -> {
                            runOnMainIfAlive(holder) {
                                launchServiceExternalScheme(
                                    appContext = appContext,
                                    serviceTabId = serviceTabId,
                                    holder = holder,
                                    rawUri = action.uriString,
                                    onFallbackUrl = { fallback -> onOpenInRealTab(fallback) }
                                )
                            }
                        }
                        else -> {
                            val stripped = stripServiceEmbedParam(trimmed)
                            runOnMainIfAlive(holder) { onOpenInRealTab(stripped) }
                        }
                    }
                }
                return GeckoResult.fromValue(null)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val actualUrl = url.orEmpty().trim()
                if (actualUrl.isNotEmpty() && !actualUrl.equals("about:blank", ignoreCase = true)) {
                    holder.currentUrl = actualUrl
                    runCatching {
                        session.settings.useTrackingProtection = GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                            url = actualUrl,
                            isIncognito = false,
                            settings = holder.latestSettings
                        )
                    }
                    runOnMainIfAlive(holder) { onUrlChanged(actualUrl) }
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                holder.canGoBack = canGoBack
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: WebRequestError
            ): GeckoResult<String>? {
                Log.w(
                    SERVICE_GECKO_TAG,
                    "onLoadError service=$serviceKey uri=$uri category=${error.category} code=${error.code}"
                )
                runOnMainIfAlive(holder) { onMainFrameError() }
                return GeckoResult.fromValue(null)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                val clean = url.trim()
                if (clean.isNotEmpty() && !clean.equals("about:blank", ignoreCase = true)) {
                    holder.currentUrl = clean
                    runOnMainIfAlive(holder) { onUrlChanged(clean) }
                }
                runOnMainIfAlive(holder) { onLoadingStateChange(true, 15) }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                runOnMainIfAlive(holder) { onLoadingStateChange(clamped < 100, clamped) }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                runOnMainIfAlive(holder) { onLoadingStateChange(false, 100) }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                if (holder.disposed) return
                val downloadUrl = response.uri
                if (!downloadUrl.startsWith("http://", ignoreCase = true) &&
                    !downloadUrl.startsWith("https://", ignoreCase = true)
                ) {
                    return
                }
                GeckoDownloadHelper.handleExternalResponse(
                    context = appContext,
                    response = response,
                    isIncognito = false,
                    isDesktopSite = false,
                    notificationsEnabled = settings.downloadNotificationsEnabled,
                    askBeforeSaving = false,
                    onRequestConfirm = { req -> req.onConfirm(req.suggestedFileName) },
                    onDownloadRecorded = { _, _, _, _, _, _ -> }
                )
            }

            override fun onCrash(session: GeckoSession) {
                if (holder.disposed) return
                holder.crashCount += 1
                if (holder.crashCount > 2) {
                    runOnMainIfAlive(holder) { onMainFrameError() }
                    return
                }
                runOnMainIfAlive(holder) {
                    val recovered = runCatching {
                        val rt = GeckoRuntimeProvider.currentOrNull
                        if (rt != null && !session.isOpen) {
                            session.open(rt)
                            applyServiceSessionSettings(holder, holder.latestSettings)
                            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                            session.setActive(true)
                            holder.attachedViewRef?.get()?.let { gv ->
                                if (gv.session === session) gv.releaseSession()
                                gv.setSession(session)
                            }
                            session.loadUri(holder.currentUrl.ifBlank { holder.initialUrl })
                            true
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                    if (!recovered) {
                        onMainFrameError()
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                if (holder.disposed) return
                runOnMainIfAlive(holder) {
                    runCatching {
                        val rt = GeckoRuntimeProvider.currentOrNull
                        if (rt != null && !session.isOpen) {
                            session.open(rt)
                            applyServiceSessionSettings(holder, holder.latestSettings)
                            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                            session.setActive(true)
                            holder.attachedViewRef?.get()?.let { gv ->
                                if (gv.session === session) gv.releaseSession()
                                gv.setSession(session)
                            }
                            session.loadUri(holder.currentUrl.ifBlank { holder.initialUrl })
                        }
                    }
                }
            }
        }

        if (!session.isOpen) {
            session.open(runtime)
        }
        session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        session.setActive(true)
        session.loadUri(holder.currentUrl.ifBlank { holder.initialUrl })
        true
    } catch (t: Throwable) {
        Log.e(SERVICE_GECKO_TAG, "Failed to open GeckoSession for service=$serviceKey", t)
        runOnMainIfAlive(holder) { onMainFrameError() }
        false
    }
}

internal fun attachServiceGeckoView(
    holder: ServiceGeckoHolder,
    layout: PullRefreshGeckoLayout
) {
    if (holder.disposed) return
    val session = holder.session ?: return
    val view = layout.geckoView
    // PullRefreshGeckoLayout extends FrameLayout; never overwrite its FrameLayout.LayoutParams
    // with a plain ViewGroup.LayoutParams or FrameLayout.onLayout() will throw ClassCastException.
    if (view.layoutParams !is FrameLayout.LayoutParams) {
        view.layoutParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
    }
    holder.attachedViewRef = java.lang.ref.WeakReference(view)
    if (!session.isOpen) {
        val rt = GeckoRuntimeProvider.currentOrNull ?: return
        val reopened = runCatching {
            session.open(rt)
            applyServiceSessionSettings(holder, holder.latestSettings)
            true
        }.getOrDefault(false)
        if (!reopened || !session.isOpen) return
        runCatching {
            session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            session.setActive(true)
            if (view.session === session) view.releaseSession()
            view.setSession(session)
            session.loadUri(holder.currentUrl.ifBlank { holder.initialUrl })
        }.onFailure { t ->
            Log.w(SERVICE_GECKO_TAG, "attachServiceGeckoView recovery failed", t)
        }
        return
    }
    runCatching {
        session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
        if (view.session !== session) {
            session.setActive(true)
            view.setSession(session)
        } else {
            session.setActive(true)
        }
    }.onFailure { t ->
        Log.w(SERVICE_GECKO_TAG, "attachServiceGeckoView failed", t)
    }
}

internal fun destroyServiceGeckoHolder(holder: ServiceGeckoHolder, layout: PullRefreshGeckoLayout?) {
    holder.disposed = true
    val tabId = holder.serviceTabId
    holder.serviceTabId = null
    val session = holder.session
    holder.session = null
    holder.attachedViewRef = null
    if (tabId != null) {
        GeckoMediaSessionController.clearIfMatches(tabId)
        GeckoContextMenuBridge.clearPendingPermissionsForTab(tabId)
    }
    runCatching {
        layout?.geckoView?.let { gv ->
            if (gv.session != null && gv.session === session) {
                gv.releaseSession()
            }
        }
    }
    runCatching {
        session?.setActive(false)
        if (session?.isOpen == true) {
            session.close()
        }
    }
}

private fun launchServiceExternalScheme(
    appContext: Context,
    serviceTabId: String,
    holder: ServiceGeckoHolder,
    rawUri: String,
    onFallbackUrl: (String) -> Unit
) {
    val parsedUri = runCatching { rawUri.toUri() }.getOrNull() ?: return
    val candidate = resolveExternalAppCandidate(
        context = appContext,
        uri = parsedUri,
        allowHttpAppLinks = false
    ) ?: return
    GeckoSessionRegistry.dispatchExternalCandidateForMode(
        tabId = serviceTabId,
        appContext = appContext,
        candidate = candidate,
        isIncognito = false,
        mode = holder.latestSettings.externalAppLinksMode,
        onStayInBrowser = onFallbackUrl,
        onFallbackUrl = onFallbackUrl,
        onError = { msg -> GeckoSessionRegistry.callbacks?.onExternalUrlError(msg) }
    )
}
