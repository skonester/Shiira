package com.skonester.shiira.browser.browser.gecko

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.skonester.shiira.browser.browser.ExternalAppCandidate
import com.skonester.shiira.browser.browser.ExternalAppLinkKind
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.browser.isHttpOrHttpsUrl
import com.skonester.shiira.browser.browser.launchResolvedExternalApp
import com.skonester.shiira.browser.browser.resolveExternalAppCandidate
import com.skonester.shiira.browser.data.ShiiraOAuth
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ExternalAppLinksMode
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.SitePermission
import java.lang.ref.WeakReference
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.WebResponse

/**
 * Isolated Mozilla [GeckoSession] lifecycle registry per tab ID.
 *
 * - Owns active [GeckoSession] instances across normal, Incognito, and service tabs.
 * - Every `getOrCreate()` has a paired `destroy(tabId)` called on tab close or profile switch.
 * - Wires `NavigationDelegate`, `ContentDelegate`, `ProgressDelegate`, `ContentBlocking.Delegate`,
 *   `PermissionDelegate`, and `SessionFinder` to reactive [StateFlow]s and [SessionCallbacks].
 */
object GeckoSessionRegistry {

    private const val TAG = "GeckoSessionRegistry"
    const val MAX_CONCURRENT_SESSIONS = 12
    internal const val MIN_CONCURRENT_SESSIONS = 4
    internal const val DEFAULT_IDLE_HIBERNATION_MS = 300_000L
    internal const val BACKGROUND_PAUSE_GRACE_MS = 75_000L
    internal const val TAB_DETACH_PRIORITY_GRACE_MS = 45_000L
    internal const val MAX_WARM_DETACHED_PRIORITY_TABS = 2
    private const val RESTORE_WATCHDOG_DELAY_MS = 2_200L
    private const val STATE_PERSIST_DEBOUNCE_MS = 2_500L

    // Android ComponentCallbacks2 numeric trim levels preserved here without deprecated field warnings.
    internal const val TRIM_THRESHOLD_RUNNING_MODERATE = 5
    internal const val TRIM_THRESHOLD_RUNNING_LOW = 10
    internal const val TRIM_THRESHOLD_RUNNING_CRITICAL = 15
    internal const val TRIM_THRESHOLD_UI_HIDDEN = 20
    internal const val TRIM_THRESHOLD_BACKGROUND = 40
    internal const val TRIM_THRESHOLD_MODERATE = 60
    internal const val TRIM_THRESHOLD_COMPLETE = 80

    private val INTERNAL_GECKO_SCHEMES = setOf(
        "http",
        "https",
        "about",
        "data",
        "blob",
        "moz-extension",
        "javascript",
        "resource",
        "chrome",
        "view-source"
    )

    data class GeckoTelemetrySnapshot(
        val liveSessionsCount: Int,
        val liveSessionCapacity: Int,
        val hibernatedStatesCount: Int,
        val totalHibernations: Long,
        val totalKills: Long,
        val totalCrashes: Long,
        val restoreStateHits: Long,
        val watchdogFallbacks: Long,
        val lastSwitchToPaintMs: Long
    )

    data class PendingExternalAppRequest(
        val tabId: String,
        val candidate: ExternalAppCandidate,
        val isIncognito: Boolean,
        val stayInBrowserUrl: String?,
        val onStayInBrowser: ((String) -> Unit)? = null
    )

    interface SessionCallbacks {
        fun onPageStarted(tabId: String, url: String)
        fun onPageFinished(tabId: String, url: String, title: String, canGoBack: Boolean, canGoForward: Boolean, isSecure: Boolean)
        fun onLocationChanged(tabId: String, url: String, canGoBack: Boolean, canGoForward: Boolean, isSecure: Boolean = false)
        fun onTitleChanged(tabId: String, title: String)
        fun onProgressChanged(tabId: String, progress: Int)
        fun onSecurityChanged(tabId: String, isSecure: Boolean)
        fun onFaviconReceived(tabId: String, icon: Bitmap?) {}
        fun onOpenNewTabRequest(url: String, isIncognito: Boolean)
        /** A site called window.open() in GeckoView: a linked GeckoSession is already registered under [tabId]. */
        fun onPopupTabCreated(tabId: String, url: String, isIncognito: Boolean, openerTabId: String) {}
        /** A popup or script called window.close() inside GeckoView. */
        fun onCloseTabRequest(tabId: String) {}
        fun onPageError(tabId: String, url: String, message: String, isSslError: Boolean)
        fun onExternalUrlError(message: String) {}
        fun onExternalAppRequest(request: PendingExternalAppRequest) {}
        fun onFindResults(activeMatchOrdinal: Int, numberOfMatches: Int) {}
        fun onRequestSessionRecoveryLoad(tabId: String, url: String) {}
        fun onSessionStatePersisted(tabId: String, serializedState: String) {}
        fun onDevError(
            tabId: String,
            isSslError: Boolean,
            isCrash: Boolean,
            url: String,
            code: String,
            description: String,
            isMainFrame: Boolean
        ) {}
        fun onDownloadStarted(fileName: String, url: String, mimeType: String, sizeBytes: Long, localPath: String, managerId: Long, isIncognito: Boolean = false) {}
        fun onDownloadFailed(fileName: String, url: String, mimeType: String, sizeBytes: Long, isIncognito: Boolean = false) {}
        suspend fun onStreamDownloadStarted(fileName: String, url: String, mimeType: String, totalBytes: Long, isIncognito: Boolean = false): Long = -1L
        fun onStreamDownloadProgress(downloadId: Long, progress: Float) {}
        fun onStreamDownloadFinished(downloadId: Long, fileName: String, success: Boolean, cancelled: Boolean, sizeBytes: Long, localPath: String, isIncognito: Boolean = false) {}
        fun onRequestDownloadConfirmation(request: PendingGeckoDownload) {
            request.onConfirm(request.suggestedFileName)
        }
        fun onSitePermissionRequest(tabId: String, origin: String, permission: SitePermission, onResult: (Boolean) -> Unit) {
            onResult(false)
        }
        fun onPasswordFieldDetected(tabId: String, origin: String, hasPasswordField: Boolean) {}
        fun onPasswordCaptureSubmitted(
            tabId: String,
            origin: String,
            username: String,
            plainPassword: String,
            tabUrl: String = "",
            isNewPasswordField: Boolean = false
        ) {}
        fun onPasswordOutcome(
            tabId: String,
            origin: String,
            tabUrl: String,
            hasPasswordField: Boolean,
            hasErrorMarker: Boolean
        ) {}
    }

    class ManagedGeckoSession(
        val tabId: String,
        val isIncognito: Boolean,
        val session: GeckoSession
    ) {
        internal val _canGoBack = MutableStateFlow(false)
        val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()
        internal val _canGoForward = MutableStateFlow(false)
        val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()
        internal val _isLoading = MutableStateFlow(false)
        val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()
        internal val _url = MutableStateFlow("")
        val url: StateFlow<String> = _url.asStateFlow()
        internal val _title = MutableStateFlow("")
        val title: StateFlow<String> = _title.asStateFlow()
        internal val _progress = MutableStateFlow(0)
        val progress: StateFlow<Int> = _progress.asStateFlow()
        internal val _isSecure = MutableStateFlow(false)
        val isSecure: StateFlow<Boolean> = _isSecure.asStateFlow()
        internal val _hasRenderedFirstComposite = MutableStateFlow(false)
        val hasRenderedFirstComposite: StateFlow<Boolean> = _hasRenderedFirstComposite.asStateFlow()
        @Volatile var attachedView: GeckoView? = null
        @Volatile var lastAccessedAt: Long = System.currentTimeMillis()
        @Volatile var lastLoadRequestUrl: String = ""
        @Volatile var lastLoadRequestTimeMs: Long = 0L
        @Volatile var scrollY: Int = 0
        @Volatile var awaitingExternalOpen: Boolean = false
        @Volatile var isDestroyed: Boolean = false
        @Volatile var lastSavedSessionState: GeckoSession.SessionState? = null
        @Volatile var lastPersistedStateTimeMs: Long = 0L
        @Volatile var lastSecurityOrigin: String = ""
        @Volatile var verifiedSecurityOrigin: String = ""
        @Volatile var verifiedSecurityIsSecure: Boolean? = null
        @Volatile var committedLocationUrl: String = ""
        @Volatile var hasCommittedDocument: Boolean = false
        @Volatile var needsRecovery: Boolean = false
        @Volatile var isUserStopped: Boolean = false
        @Volatile var restoreAttemptToken: Long = 0L
        @Volatile var receivedRealLoadForToken: Long = 0L
        @Volatile var viewAttachStartMs: Long = 0L
        @Volatile var lastFirstCompositeAtMs: Long = 0L
        @Volatile var lastSurfaceRefreshAtMs: Long = 0L
        @Volatile var lastAppliedSettingsSignature: String = ""
        internal val crashTimestamps = ArrayDeque<Long>()
    }

    private const val MAX_SAVED_STATE_BYTES = 180 * 1024
    private const val MAX_SAVED_STATE_TABS = 3
    private const val MAX_PENDING_SESSION_STATES = 24
    private const val MAX_PENDING_SERIALIZED_STATES = 48
    private const val MAX_SERIALIZED_STATE_CHARS = 180_000
    private const val STATE_KEY_PREFIX = "gecko_state_"

    private val managedSessions = ConcurrentHashMap<String, ManagedGeckoSession>()
    private val pendingSessionStates = ConcurrentHashMap<String, GeckoSession.SessionState>()
    private val pendingSerializedStates = ConcurrentHashMap<String, String>()
    private val lock = Any()
    private val popupCounter = java.util.concurrent.atomic.AtomicInteger(0)
    private val restoreTokenSeq = java.util.concurrent.atomic.AtomicLong(0L)

    private val hibernatedTotalCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val killCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val crashCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val restoreStateHitCounter = java.util.concurrent.atomic.AtomicLong(0L)
    private val watchdogFallbackCounter = java.util.concurrent.atomic.AtomicLong(0L)

    @Volatile
    private var lastSwitchToPaintMs: Long = 0L

    @Volatile
    private var cachedLiveCapacity: Int? = null

    @Volatile
    private var lastDarkSyncSignature: String = ""

    @Volatile
    var activeProfileId: String = com.skonester.shiira.browser.data.BrowserProfileStore.DEFAULT_PROFILE_ID

    @Volatile
    var callbacks: SessionCallbacks? = null

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var foregroundActivityRef: WeakReference<Activity>? = null

    @Volatile
    private var latestSettings: BrowserSettings = BrowserSettings()

    @Volatile
    private var lastSyncedZoomPercent: Int = 100

    @Volatile
    private var isActivityPaused: Boolean = false

    @Volatile
    private var isActivityStopped: Boolean = false

    @Volatile
    private var pendingPauseRunnable: Runnable? = null

    private val pendingPriorityDropRunnables = ConcurrentHashMap<String, Runnable>()
    private val bypassExternalAppPrompts = ConcurrentHashMap<String, Pair<String, Long>>()
    private val bypassUserscriptPrompts = ConcurrentHashMap<String, Pair<String, Long>>()

    fun bindActivity(activity: Activity) {
        appContextRef = activity.applicationContext
        foregroundActivityRef = WeakReference(activity)
    }

    fun unbindActivity(activity: Activity) {
        if (foregroundActivityRef?.get() === activity) {
            foregroundActivityRef = null
        }
    }

    fun currentActivityOrNull(): Activity? {
        return foregroundActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
    }

    private fun mainHandlerOrNull(): android.os.Handler? {
        val mainLooper = runCatching { android.os.Looper.getMainLooper() }.getOrNull() ?: return null
        return runCatching { android.os.Handler(mainLooper) }.getOrNull()
    }

    private fun runOnMainThread(action: () -> Unit) {
        val mainLooper = runCatching { android.os.Looper.getMainLooper() }.getOrNull()
        if (mainLooper == null || android.os.Looper.myLooper() === mainLooper) {
            action()
        } else {
            android.os.Handler(mainLooper).post { action() }
        }
    }

    private fun postDelayedMain(delayMs: Long, action: () -> Unit) {
        val handler = mainHandlerOrNull() ?: return
        handler.postDelayed({ action() }, delayMs)
    }

    private fun cancelPendingPauseGrace() {
        val existing = pendingPauseRunnable ?: return
        pendingPauseRunnable = null
        mainHandlerOrNull()?.removeCallbacks(existing)
    }

    private fun cancelPendingPriorityDrop(tabId: String) {
        val existing = pendingPriorityDropRunnables.remove(tabId) ?: return
        mainHandlerOrNull()?.removeCallbacks(existing)
    }

    @androidx.annotation.VisibleForTesting
    internal fun selectDetachedTabIdsToDropPriority(
        detachedCandidates: List<Triple<String, Long, Boolean>>,
        activeTabId: String?,
        maxWarmDetachedTabs: Int = MAX_WARM_DETACHED_PRIORITY_TABS
    ): List<String> {
        if (detachedCandidates.isEmpty()) return emptyList()
        val eligible = detachedCandidates.filter { (tabId, _, isPlayingMedia) ->
            tabId != activeTabId && !isPlayingMedia
        }
        return eligible
            .sortedByDescending { it.second }
            .drop(maxWarmDetachedTabs.coerceAtLeast(0))
            .map { it.first }
    }

    private fun trimWarmDetachedTabPriorities(activeTabId: String?) {
        val candidates = managedSessions.values
            .filter { !it.isDestroyed && it.session.isOpen && it.attachedView == null }
            .map { Triple(it.tabId, it.lastAccessedAt, GeckoMediaSessionController.isTabPlaying(it.tabId)) }
        val toDemote = selectDetachedTabIdsToDropPriority(
            detachedCandidates = candidates,
            activeTabId = activeTabId,
            maxWarmDetachedTabs = MAX_WARM_DETACHED_PRIORITY_TABS
        )
        toDemote.forEach { tabId ->
            cancelPendingPriorityDrop(tabId)
            managedSessions[tabId]?.let { managed ->
                if (!managed.isDestroyed && managed.session.isOpen && managed.attachedView == null) {
                    runCatching {
                        managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        managed.session.setActive(false)
                    }
                }
            }
        }
    }

    private fun scheduleDetachedPriorityDrop(
        managed: ManagedGeckoSession,
        activeTabId: String?
    ) {
        if (managed.isDestroyed || !managed.session.isOpen) return
        val tabId = managed.tabId
        if (GeckoMediaSessionController.isTabPlaying(tabId)) return
        runCatching {
            // Keep process importance elevated during the brief grace window so rapid A <-> B tab
            // switches do not get killed immediately by Android/OEM LMK while stopping offscreen rendering.
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(false)
        }
        trimWarmDetachedTabPriorities(activeTabId = activeTabId)
        cancelPendingPriorityDrop(tabId)
        val handler = mainHandlerOrNull() ?: return
        val runnable = Runnable {
            pendingPriorityDropRunnables.remove(tabId)
            val current = managedSessions[tabId] ?: return@Runnable
            if (current.isDestroyed || !current.session.isOpen) return@Runnable
            if (current.attachedView != null || GeckoMediaSessionController.isTabPlaying(tabId)) return@Runnable
            runCatching {
                current.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                current.session.setActive(false)
            }
        }
        pendingPriorityDropRunnables[tabId] = runnable
        handler.postDelayed(runnable, TAB_DETACH_PRIORITY_GRACE_MS)
    }

    private fun persistRestorableSessionStatesNow(activeTabId: String?) {
        val cb = callbacks ?: return
        val now = System.currentTimeMillis()
        managedSessions.values
            .filter { !it.isDestroyed && !it.isIncognito && it.lastSavedSessionState != null }
            .sortedByDescending { if (it.tabId == activeTabId) Long.MAX_VALUE else it.lastAccessedAt }
            .take(6)
            .forEach { managed ->
                val state = managed.lastSavedSessionState ?: return@forEach
                serializeSessionState(state)?.let { serialized ->
                    managed.lastPersistedStateTimeMs = now
                    cb.onSessionStatePersisted(managed.tabId, serialized)
                }
            }
    }

    @androidx.annotation.VisibleForTesting
    internal fun isExpectedSecureUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("moz-extension://", ignoreCase = true) ||
            clean.startsWith("about:", ignoreCase = true) ||
            GeckoEngineController.isGeckoDiagnosticUrl(clean)
    }

    @androidx.annotation.VisibleForTesting
    internal fun isTransientBlankUrl(url: String): Boolean {
        val clean = url.trim()
        return clean.isBlank() ||
            clean.equals("about:blank", ignoreCase = true) ||
            clean == BrowserTab.NEW_TAB_URL ||
            clean.startsWith("data:text/html", ignoreCase = true)
    }

    @androidx.annotation.VisibleForTesting
    internal fun isRestorableSessionState(state: GeckoSession.SessionState?): Boolean {
        if (state == null || state.isEmpty()) return false
        val idx = state.currentIndex
        if (idx in 0 until state.size) {
            val currentUri = state[idx].uri.orEmpty().trim()
            if (!isTransientBlankUrl(currentUri)) return true
        }
        return state.any { item -> !isTransientBlankUrl(item.uri.orEmpty()) }
    }

    private fun resolveRestorableUrlFromState(state: GeckoSession.SessionState?): String {
        if (state == null || state.isEmpty()) return ""
        val idx = state.currentIndex
        if (idx in 0 until state.size) {
            val currentUri = state[idx].uri.orEmpty().trim()
            if (!isTransientBlankUrl(currentUri)) return currentUri
        }
        return state.lastOrNull { !isTransientBlankUrl(it.uri.orEmpty()) }?.uri.orEmpty().trim()
    }

    @androidx.annotation.VisibleForTesting
    internal fun resolveSecurityChangeUpdate(
        currentUrl: String,
        committedUrl: String,
        hasCommittedDocument: Boolean,
        secIsSecure: Boolean,
        secIsException: Boolean,
        secSecurityMode: Int,
        secHost: String?,
        secOrigin: String?
    ): Boolean? {
        val effectiveUrl = committedUrl.ifBlank { currentUrl }.trim()
        if (effectiveUrl.isBlank() ||
            effectiveUrl.equals("about:blank", ignoreCase = true) ||
            effectiveUrl == BrowserTab.NEW_TAB_URL ||
            effectiveUrl.startsWith("about:", ignoreCase = true) ||
            effectiveUrl.startsWith("moz-extension://", ignoreCase = true) ||
            effectiveUrl.startsWith("data:", ignoreCase = true) ||
            GeckoEngineController.isGeckoDiagnosticUrl(effectiveUrl)
        ) {
            return null
        }

        val cleanSecOrigin = secOrigin.orEmpty().trim()
        val cleanSecHost = secHost.orEmpty().trim()
        if (cleanSecOrigin.equals("null", ignoreCase = true) ||
            cleanSecOrigin.startsWith("about:", ignoreCase = true) ||
            cleanSecOrigin.startsWith("data:", ignoreCase = true)
        ) {
            return null
        }

        if (effectiveUrl.startsWith("https://", ignoreCase = true) && !secIsSecure && !secIsException) {
            // Ignore transient pre-commit or process-teardown SECURITY_MODE_UNKNOWN resets that
            // happen before the HTTPS document commits (which otherwise permanently latch WarningAmber).
            if (!hasCommittedDocument &&
                secSecurityMode == GeckoSession.ProgressDelegate.SecurityInformation.SECURITY_MODE_UNKNOWN &&
                cleanSecHost.isBlank()
            ) {
                return null
            }
        }
        return secIsSecure
    }

    @androidx.annotation.VisibleForTesting
    internal fun resolveLocationSecurityState(
        url: String,
        verifiedOrigin: String,
        verifiedIsSecure: Boolean?
    ): Boolean {
        val cleanUrl = url.trim()
        return when {
            cleanUrl.startsWith("moz-extension://", ignoreCase = true) ||
                cleanUrl.startsWith("about:", ignoreCase = true) ||
                GeckoEngineController.isGeckoDiagnosticUrl(cleanUrl) -> true
            cleanUrl.startsWith("https://", ignoreCase = true) -> {
                val newOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                if (newOrigin.isNotEmpty() && verifiedOrigin == newOrigin && verifiedIsSecure != null) {
                    verifiedIsSecure
                } else {
                    true
                }
            }
            else -> false
        }
    }

    private fun clearVerifiedSecurity(managed: ManagedGeckoSession, nextUrl: String? = null) {
        managed.lastSecurityOrigin = ""
        managed.verifiedSecurityOrigin = ""
        managed.verifiedSecurityIsSecure = null
        if (!nextUrl.isNullOrBlank()) {
            managed._isSecure.value = isExpectedSecureUrl(nextUrl)
        }
    }

    val count: Int
        get() = managedSessions.size

    @androidx.annotation.VisibleForTesting
    internal fun resolveLiveSessionCapacity(
        totalRamBytes: Long,
        memoryClassMb: Int,
        isLowRamDevice: Boolean
    ): Int {
        return when {
            isLowRamDevice ||
                (totalRamBytes in 1L..2_147_483_648L) ||
                (memoryClassMb in 1..128) -> MIN_CONCURRENT_SESSIONS
            (totalRamBytes in 1L..4_294_967_296L) ||
                (memoryClassMb in 1..256) -> 6
            totalRamBytes in 1L..6_442_450_944L -> 8
            totalRamBytes > 6_442_450_944L -> MAX_CONCURRENT_SESSIONS
            else -> 8
        }
    }

    fun currentLiveSessionCapacity(context: Context? = appContextRef): Int {
        cachedLiveCapacity?.let { return it }
        if (context == null) return 8
        val resolved = runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
            val memInfo = android.app.ActivityManager.MemoryInfo()
            am?.getMemoryInfo(memInfo)
            resolveLiveSessionCapacity(
                totalRamBytes = memInfo.totalMem,
                memoryClassMb = am?.memoryClass ?: 0,
                isLowRamDevice = am?.isLowRamDevice == true
            )
        }.getOrDefault(8)
        cachedLiveCapacity = resolved
        return resolved
    }

    fun getTelemetrySnapshot(): GeckoTelemetrySnapshot {
        val uniqueHibernated = (pendingSessionStates.keys + pendingSerializedStates.keys).size
        return GeckoTelemetrySnapshot(
            liveSessionsCount = managedSessions.size,
            liveSessionCapacity = currentLiveSessionCapacity(),
            hibernatedStatesCount = uniqueHibernated,
            totalHibernations = hibernatedTotalCounter.get(),
            totalKills = killCounter.get(),
            totalCrashes = crashCounter.get(),
            restoreStateHits = restoreStateHitCounter.get(),
            watchdogFallbacks = watchdogFallbackCounter.get(),
            lastSwitchToPaintMs = lastSwitchToPaintMs
        )
    }

    @androidx.annotation.VisibleForTesting
    internal fun serializeSessionState(
        state: GeckoSession.SessionState?,
        maxChars: Int = MAX_SERIALIZED_STATE_CHARS
    ): String? {
        if (!isRestorableSessionState(state)) return null
        val raw = runCatching { state?.toString() }.getOrNull()?.trim().orEmpty()
        if (raw.isEmpty() || raw.length > maxChars) return null
        return raw
    }

    @androidx.annotation.VisibleForTesting
    internal fun deserializeSessionState(raw: String?): GeckoSession.SessionState? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.length > MAX_SERIALIZED_STATE_CHARS) return null
        val parsed = runCatching { GeckoSession.SessionState.fromString(clean) }.getOrNull()
        return parsed?.takeIf { isRestorableSessionState(it) }
    }

    /**
     * Populates lightweight serialized [GeckoSession.SessionState] strings (loaded from Room DB)
     * into memory without allocating heavyweight Gecko objects until a hibernated tab is selected.
     */
    fun restoreSerializedStates(states: Map<String, String>, replaceExisting: Boolean = false) {
        if (replaceExisting) {
            pendingSerializedStates.clear()
            pendingSessionStates.clear()
        }
        states.entries
            .take(MAX_PENDING_SERIALIZED_STATES)
            .forEach { (tabId, raw) ->
                if (tabId.isNotBlank() && raw.isNotBlank() && raw.length <= MAX_SERIALIZED_STATE_CHARS) {
                    if (replaceExisting || (!pendingSerializedStates.containsKey(tabId) && !pendingSessionStates.containsKey(tabId))) {
                        pendingSerializedStates[tabId] = raw
                    }
                }
            }
    }

    fun exportSerializedSessionStates(onlyTabIds: Set<String>? = null): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        pendingSerializedStates.forEach { (tabId, raw) ->
            if ((onlyTabIds == null || tabId in onlyTabIds) && raw.length <= MAX_SERIALIZED_STATE_CHARS) {
                result[tabId] = raw
            }
        }
        pendingSessionStates.forEach { (tabId, state) ->
            if (onlyTabIds == null || tabId in onlyTabIds) {
                serializeSessionState(state)?.let { result[tabId] = it }
            }
        }
        managedSessions.values.forEach { managed ->
            if (!managed.isIncognito && (onlyTabIds == null || managed.tabId in onlyTabIds)) {
                serializeSessionState(managed.lastSavedSessionState)?.let { result[managed.tabId] = it }
            }
        }
        return result
    }

    fun clearAllSerializedStates() {
        pendingSerializedStates.clear()
        pendingSessionStates.clear()
    }

    /**
     * Saves up to [MAX_SAVED_STATE_TABS] non-incognito [GeckoSession.SessionState] snapshots
     * (strictly size-bounded below [MAX_SAVED_STATE_BYTES]) so rotation or OS process recreation
     * preserves scroll position, form inputs, and back/forward history in GeckoView tabs.
     */
    fun saveStateTo(outState: android.os.Bundle, activeTabId: String? = null) {
        val candidates = managedSessions.values
            .filter { !it.isIncognito && it.lastSavedSessionState != null }
            .sortedByDescending { managed ->
                if (managed.tabId == activeTabId) Long.MAX_VALUE else managed.lastAccessedAt
            }
            .take(MAX_SAVED_STATE_TABS)

        var totalBytes = 0
        for (managed in candidates) {
            val state = managed.lastSavedSessionState ?: continue
            runCatching {
                val parcel = android.os.Parcel.obtain()
                val sizeBytes = try {
                    parcel.writeParcelable(state, 0)
                    parcel.dataSize()
                } finally {
                    parcel.recycle()
                }
                if (totalBytes + sizeBytes <= MAX_SAVED_STATE_BYTES) {
                    outState.putParcelable("$STATE_KEY_PREFIX${managed.tabId}", state)
                    totalBytes += sizeBytes
                }
            }
        }
    }

    /**
     * Loads previously saved [GeckoSession.SessionState] parcelables from [savedState] so
     * [getOrCreate] restores them cleanly when the tab's session is opened.
     */
    fun restorePendingStatesFrom(savedState: android.os.Bundle?) {
        if (savedState == null || savedState.isEmpty) return
        runCatching {
            savedState.classLoader = GeckoSession.SessionState::class.java.classLoader
            for (key in savedState.keySet()) {
                if (!key.startsWith(STATE_KEY_PREFIX)) continue
                val tabId = key.removePrefix(STATE_KEY_PREFIX)
                if (tabId.isBlank()) continue
                val state = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    savedState.getParcelable(key, GeckoSession.SessionState::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    savedState.getParcelable(key) as? GeckoSession.SessionState
                }
                if (state != null) {
                    pendingSessionStates[tabId] = state
                }
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to restore pending GeckoSession states", t)
        }
    }

    /**
     * Persists restorable [GeckoSession.SessionState] snapshots right away and applies a
     * Play-compliant grace window before demoting the foreground tab so quick app switches
     * (OTPs, file pickers, UPI, messaging) keep the active page alive without a fake FGS.
     */
    fun onActivityPaused(activeTabId: String?, allowBackgroundMedia: Boolean) {
        isActivityPaused = true
        persistRestorableSessionStatesNow(activeTabId)
        if (!allowBackgroundMedia) {
            GeckoMediaSessionController.pausePlayingSessionsOnBackground()
        }
        cancelPendingPauseGrace()
        managedSessions.values.forEach { managed ->
            val keepGraceHot = managed.tabId == activeTabId ||
                managed.attachedView != null ||
                (allowBackgroundMedia && GeckoMediaSessionController.isTabPlaying(managed.tabId))
            if (!keepGraceHot && !managed.isDestroyed && managed.session.isOpen) {
                runCatching {
                    managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                    managed.session.setActive(false)
                }
            }
        }
        val handler = mainHandlerOrNull()
        if (handler == null) {
            hibernateIdleBackgroundTabs(activeTabId = activeTabId)
            return
        }
        val pauseRunnable = Runnable {
            pendingPauseRunnable = null
            if (!isActivityPaused) return@Runnable
            managedSessions.values.forEach { managed ->
                val keepPlaying = allowBackgroundMedia && GeckoMediaSessionController.isTabPlaying(managed.tabId)
                if (!keepPlaying && !managed.isDestroyed && managed.session.isOpen) {
                    runCatching {
                        managed.session.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        managed.session.setActive(false)
                    }
                }
            }
            hibernateIdleBackgroundTabs(activeTabId = activeTabId)
        }
        pendingPauseRunnable = pauseRunnable
        handler.postDelayed(pauseRunnable, BACKGROUND_PAUSE_GRACE_MS)
    }

    fun onActivityStopped() {
        isActivityPaused = true
        isActivityStopped = true
        persistRestorableSessionStatesNow(activeTabId = null)
    }

    /**
     * Re-activates the currently attached foreground GeckoSession on activity resume and forces
     * a fresh compositor surface when returning from background/another app so OEM GPUs
     * (e.g. ColorOS 13) never get stuck presenting a black hole-punch frame.
     */
    fun onActivityResumed(activeTabId: String?) {
        val wasStopped = isActivityStopped
        isActivityPaused = false
        isActivityStopped = false
        cancelPendingPauseGrace()
        val active = activeTabId?.let { managedSessions[it] }
            ?: managedSessions.values.firstOrNull { !it.isDestroyed && it.attachedView != null }
            ?: return
        cancelPendingPriorityDrop(active.tabId)
        if (active.isDestroyed) return
        val attached = active.attachedView ?: return
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
                ?: appContextRef?.let { GeckoRuntimeProvider.get(it, latestSettings) }
            var didReopen = false
            if (rt != null) {
                didReopen = reopenManagedSessionIfNeeded(
                    managed = active,
                    runtime = rt,
                    fallbackUrl = active._url.value,
                    autoRecoverContent = true
                )
                if ((didReopen || attached.session !== active.session) &&
                    !active.isDestroyed &&
                    active.session.isOpen
                ) {
                    rebindSessionToView(attached, active, coverColor = null)
                }
            } else if (active.session.isOpen) {
                active.awaitingExternalOpen = false
            }
            if (!active.isDestroyed && active.session.isOpen) {
                active.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                active.session.setActive(true)
                if (attached.isFocused) {
                    runCatching { active.session.setFocused(true) }
                }
                ExtensionActionController.setTabActive(active.tabId, active.session, true)
                if (wasStopped && !didReopen) {
                    val resumeTimestamp = System.currentTimeMillis()
                    requestSurfaceRefreshLocked(active, attached, resumeTimestamp)
                    postDelayedMain(240L) {
                        if (!isActivityPaused &&
                            !isActivityStopped &&
                            !active.isDestroyed &&
                            active.session.isOpen &&
                            active.attachedView === attached &&
                            active.hasCommittedDocument &&
                            active.lastFirstCompositeAtMs < resumeTimestamp
                        ) {
                            rebindSessionToView(attached, active, coverColor = null)
                        }
                    }
                }
            }
        }
    }

    fun refreshSurfaceOnResume(managed: ManagedGeckoSession, view: GeckoView) {
        if (managed.isDestroyed || managedSessions[managed.tabId] !== managed) return
        cancelPendingPriorityDrop(managed.tabId)
        runCatching {
            if (!managed.session.isOpen || managed.needsRecovery) {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextRef?.let { GeckoRuntimeProvider.get(it, latestSettings) }
                if (rt != null) {
                    reopenManagedSessionIfNeeded(
                        managed = managed,
                        runtime = rt,
                        fallbackUrl = managed._url.value,
                        autoRecoverContent = true
                    )
                }
                if (managed.session.isOpen) {
                    rebindSessionToView(view, managed, coverColor = null)
                }
                return
            }
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(true)
            if (view.session !== managed.session) {
                rebindSessionToView(view, managed, coverColor = null)
            } else {
                requestSurfaceRefreshLocked(managed, view, System.currentTimeMillis())
            }
        }.onFailure { t ->
            Log.w(TAG, "refreshSurfaceOnResume failed for tab=${managed.tabId}", t)
        }
    }

    private fun requestSurfaceRefreshLocked(
        managed: ManagedGeckoSession,
        view: GeckoView,
        nowMs: Long
    ) {
        if (nowMs - managed.lastSurfaceRefreshAtMs < 200L) return
        managed.lastSurfaceRefreshAtMs = nowMs
        runCatching {
            view.requestNewSurface()
            view.invalidate()
            view.requestLayout()
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun shouldDeferProcessRecovery(
        hasAttachedView: Boolean,
        isActivityPaused: Boolean,
        isActivityStopped: Boolean
    ): Boolean = !hasAttachedView || isActivityPaused || isActivityStopped

    private val OAUTH_AND_SSO_HOSTS = setOf(
        "accounts.google.com",
        "appleid.apple.com",
        "login.microsoftonline.com",
        "login.live.com",
        "github.com",
        "oauth.googleusercontent.com"
    )

    @androidx.annotation.VisibleForTesting
    internal fun shouldCheckHttpAppLinksForNavigation(
        currentPageUrl: String,
        targetUri: Uri,
        isDirectNavigation: Boolean,
        hasUserGesture: Boolean,
        isRedirect: Boolean
    ): Boolean {
        if (isDirectNavigation) return false
        if (!hasUserGesture && !isRedirect) return false
        val scheme = targetUri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") return false
        val targetHost = targetUri.host?.lowercase(Locale.US)?.trim().orEmpty()
        if (targetHost.isBlank()) return false
        if (targetHost in OAUTH_AND_SSO_HOSTS ||
            targetHost.endsWith(".auth0.com") ||
            targetHost.endsWith(".okta.com")
        ) {
            return false
        }
        val pathLower = targetUri.encodedPath?.lowercase(Locale.US).orEmpty()
        if (pathLower.contains("/oauth") ||
            pathLower.contains("/authorize") ||
            pathLower.contains("/sso")
        ) {
            return false
        }
        val currentHost = runCatching { Uri.parse(currentPageUrl).host }.getOrNull()
            ?.lowercase(Locale.US)
            ?.removePrefix("www.")
            ?.removePrefix("m.")
            .orEmpty()
        val normalizedTargetHost = targetHost.removePrefix("www.").removePrefix("m.")
        if (currentHost.isNotBlank() && currentHost == normalizedTargetHost && !isRedirect) {
            return false
        }
        return true
    }

    fun loadUrlBypassingExternalApps(tabId: String, url: String) {
        if (url.isBlank()) return
        bypassExternalAppPrompts[tabId] = url to (System.currentTimeMillis() + 10_000L)
        loadUrl(tabId, url, latestSettings)
    }

    fun loadUrlBypassingUserscripts(tabId: String, url: String) {
        if (url.isBlank()) return
        bypassUserscriptPrompts[tabId] = url to (System.currentTimeMillis() + 10_000L)
        loadUrl(tabId, url, latestSettings)
    }

    fun launchExternalCandidateNow(
        context: Context,
        candidate: ExternalAppCandidate,
        onFallbackUrl: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val launchContext = currentActivityOrNull() ?: context.applicationContext
        launchResolvedExternalApp(
            context = launchContext,
            candidate = candidate,
            onFallbackUrl = onFallbackUrl,
            onError = onError
        )
    }

    internal fun dispatchExternalCandidateForMode(
        tabId: String,
        appContext: Context,
        candidate: ExternalAppCandidate,
        isIncognito: Boolean,
        mode: ExternalAppLinksMode,
        onStayInBrowser: (String) -> Unit,
        onFallbackUrl: (String) -> Unit,
        onError: (String) -> Unit
    ): Boolean {
        return when (mode) {
            ExternalAppLinksMode.NEVER_OPEN -> {
                if (candidate.kind == ExternalAppLinkKind.APP_LINK) {
                    false
                } else {
                    if (candidate.kind == ExternalAppLinkKind.INTENT_URI && !candidate.fallbackUrl.isNullOrBlank()) {
                        onFallbackUrl(candidate.fallbackUrl)
                    }
                    true
                }
            }
            ExternalAppLinksMode.ALWAYS_OPEN -> {
                launchExternalCandidateNow(
                    context = appContext,
                    candidate = candidate,
                    onFallbackUrl = onFallbackUrl,
                    onError = onError
                )
                true
            }
            ExternalAppLinksMode.ALWAYS_ASK -> {
                val cb = callbacks
                if (cb != null) {
                    cb.onExternalAppRequest(
                        PendingExternalAppRequest(
                            tabId = tabId,
                            candidate = candidate,
                            isIncognito = isIncognito,
                            stayInBrowserUrl = candidate.fallbackUrl,
                            onStayInBrowser = onStayInBrowser
                        )
                    )
                    true
                } else {
                    launchExternalCandidateNow(
                        context = appContext,
                        candidate = candidate,
                        onFallbackUrl = onFallbackUrl,
                        onError = onError
                    )
                    true
                }
            }
        }
    }

    private fun handleExternalNavigationRequest(
        appContext: Context,
        tabId: String,
        managed: ManagedGeckoSession,
        targetUriString: String,
        parsedUri: Uri?,
        isDirectNavigation: Boolean,
        hasUserGesture: Boolean,
        isRedirect: Boolean
    ): Boolean {
        if (parsedUri == null || targetUriString.isBlank()) return false
        val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme.isBlank()) return false
        val mode = latestSettings.externalAppLinksMode

        val isWebScheme = scheme in INTERNAL_GECKO_SCHEMES
        if (!isWebScheme) {
            val candidate = resolveExternalAppCandidate(
                context = appContext,
                uri = parsedUri,
                allowHttpAppLinks = false
            ) ?: return false
            return dispatchExternalCandidateForMode(
                tabId = tabId,
                appContext = appContext,
                candidate = candidate,
                isIncognito = managed.isIncognito,
                mode = mode,
                onStayInBrowser = { stayUrl ->
                    if (isHttpOrHttpsUrl(stayUrl)) loadUrlBypassingExternalApps(tabId, stayUrl)
                },
                onFallbackUrl = { fb -> loadUrlBypassingExternalApps(tabId, fb) },
                onError = { msg -> callbacks?.onExternalUrlError(msg) }
            )
        }

        if (scheme != "http" && scheme != "https") return false

        val bypassEntry = bypassExternalAppPrompts[tabId]
        if (bypassEntry != null) {
            val (bypassUrl, expiresAt) = bypassEntry
            if (System.currentTimeMillis() > expiresAt) {
                bypassExternalAppPrompts.remove(tabId)
            } else if (bypassUrl == targetUriString) {
                bypassExternalAppPrompts.remove(tabId)
                return false
            }
        }

        if (mode == ExternalAppLinksMode.NEVER_OPEN) return false
        if (!shouldCheckHttpAppLinksForNavigation(
                currentPageUrl = managed._url.value,
                targetUri = parsedUri,
                isDirectNavigation = isDirectNavigation,
                hasUserGesture = hasUserGesture,
                isRedirect = isRedirect
            )
        ) {
            return false
        }

        val candidate = resolveExternalAppCandidate(
            context = appContext,
            uri = parsedUri,
            allowHttpAppLinks = true
        ) ?: return false

        return dispatchExternalCandidateForMode(
            tabId = tabId,
            appContext = appContext,
            candidate = candidate,
            isIncognito = managed.isIncognito,
            mode = mode,
            onStayInBrowser = { stayUrl ->
                if (isHttpOrHttpsUrl(stayUrl)) loadUrlBypassingExternalApps(tabId, stayUrl)
            },
            onFallbackUrl = { fb -> loadUrlBypassingExternalApps(tabId, fb) },
            onError = { msg -> callbacks?.onExternalUrlError(msg) }
        )
    }

    private fun rebindSessionToView(
        view: GeckoView,
        managed: ManagedGeckoSession,
        coverColor: Int? = null
    ) {
        if (managed.isDestroyed || !managed.session.isOpen) return
        managed._hasRenderedFirstComposite.value = false
        managed.viewAttachStartMs = System.currentTimeMillis()
        if (view.session === managed.session) {
            runCatching { view.releaseSession() }
        }
        if (coverColor != null) {
            runCatching { view.coverUntilFirstPaint(coverColor) }
        }
        runCatching {
            managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
            managed.session.setActive(true)
            view.setSession(managed.session)
        }
    }

    private fun consumeRestorablePendingState(tabId: String): GeckoSession.SessionState? {
        val inMemory = pendingSessionStates.remove(tabId)
        val rawSerialized = pendingSerializedStates.remove(tabId)
        if (isRestorableSessionState(inMemory)) return inMemory
        return deserializeSessionState(rawSerialized)
    }

    private fun restoreOrReloadSessionContent(
        managed: ManagedGeckoSession,
        fallbackUrl: String
    ) {
        if (managed.isDestroyed) return
        val pending = if (!managed.isIncognito) {
            val existingSaved = managed.lastSavedSessionState
            val pendingSaved = consumeRestorablePendingState(managed.tabId)
            when {
                isRestorableSessionState(existingSaved) -> existingSaved
                isRestorableSessionState(pendingSaved) -> pendingSaved
                else -> null
            }
        } else {
            pendingSessionStates.remove(managed.tabId)
            pendingSerializedStates.remove(managed.tabId)
            null
        }
        val stateUrl = resolveRestorableUrlFromState(pending)
        val targetUrl = listOf(fallbackUrl, managed._url.value, stateUrl)
            .firstOrNull { !isTransientBlankUrl(it) }
            .orEmpty()

        managed.needsRecovery = false
        managed.isUserStopped = false
        managed.lastLoadRequestTimeMs = 0L
        managed.lastLoadRequestUrl = ""
        clearVerifiedSecurity(managed, targetUrl.ifBlank { null })

        if (targetUrl.isNotBlank()) {
            managed._url.value = targetUrl
            managed._isLoading.value = true
            managed._progress.value = 15
            callbacks?.onPageStarted(managed.tabId, targetUrl)
        }

        if (pending != null && !GeckoEngineController.isGeckoDiagnosticUrl(targetUrl)) {
            restoreStateHitCounter.incrementAndGet()
            managed.lastSavedSessionState = pending
            val token = restoreTokenSeq.incrementAndGet()
            managed.restoreAttemptToken = token
            GeckoRuntimeProvider.whenClearComplete {
                runOnMainThread {
                    if (managed.isDestroyed || !managed.session.isOpen) return@runOnMainThread
                    runCatching {
                        managed.session.restoreState(pending)
                    }.onFailure {
                        if (targetUrl.isNotBlank()) {
                            loadUrl(managed.tabId, targetUrl, latestSettings)
                        }
                    }
                    if (targetUrl.isNotBlank()) {
                        postDelayedMain(RESTORE_WATCHDOG_DELAY_MS) {
                            if (!managed.isDestroyed &&
                                managed.session.isOpen &&
                                managed.restoreAttemptToken == token &&
                                managed.receivedRealLoadForToken != token &&
                                !managed.hasCommittedDocument &&
                                !managed.isUserStopped &&
                                managed.attachedView != null
                            ) {
                                watchdogFallbackCounter.incrementAndGet()
                                Log.i(TAG, "restoreState watchdog fallback loadUrl for tab=${managed.tabId} url=$targetUrl")
                                managed.lastLoadRequestTimeMs = 0L
                                managed.lastLoadRequestUrl = ""
                                loadUrl(managed.tabId, targetUrl, latestSettings)
                            }
                        }
                    }
                }
            }
        } else if (targetUrl.isNotBlank()) {
            loadUrl(managed.tabId, targetUrl, latestSettings)
        }
    }

    /**
     * Reopens a closed [ManagedGeckoSession] (e.g. after background `onKill`/`onCrash`) or recovers
     * an uncommitted blank session. Returns `true` if `session.open(runtime)` was performed.
     */
    private fun reopenManagedSessionIfNeeded(
        managed: ManagedGeckoSession,
        runtime: org.mozilla.geckoview.GeckoRuntime,
        fallbackUrl: String = managed._url.value,
        autoRecoverContent: Boolean = true
    ): Boolean {
        if (managed.isDestroyed) return false
        var openedNow = false
        if (!managed.session.isOpen) {
            if (managed.awaitingExternalOpen) return false
            openedNow = runCatching {
                managed.session.open(runtime)
                true
            }.getOrDefault(false)
            if (!openedNow || !managed.session.isOpen) {
                return false
            }
            managed.awaitingExternalOpen = false
            managed.needsRecovery = true
        } else {
            managed.awaitingExternalOpen = false
        }

        if (!autoRecoverContent) {
            managed.needsRecovery = false
            return openedNow
        }

        val targetUrl = listOf(fallbackUrl, managed._url.value)
            .firstOrNull { !isTransientBlankUrl(it) }
            .orEmpty()
        val stalledBlank = !managed.hasCommittedDocument &&
            !managed._isLoading.value &&
            !managed.isUserStopped &&
            targetUrl.isNotBlank() &&
            managed.attachedView != null

        if (openedNow || managed.needsRecovery || stalledBlank) {
            restoreOrReloadSessionContent(managed, targetUrl)
        }
        return openedNow
    }

    fun getAllManaged(): List<ManagedGeckoSession> = managedSessions.values.toList()

    fun findTabIdForSession(session: GeckoSession): String? =
        managedSessions.values.firstOrNull { it.session === session }?.tabId

    /** Non-mutating lookup safe to invoke during Compose recomposition. */
    fun peekManaged(tabId: String): ManagedGeckoSession? = managedSessions[tabId]

    fun getManaged(tabId: String): ManagedGeckoSession? = managedSessions[tabId]?.also {
        it.lastAccessedAt = System.currentTimeMillis()
    }

    fun getSession(tabId: String): GeckoSession? = getManaged(tabId)?.session

    /**
     * Safely attaches [managed] to [view], clearing any previous session's `attachedView`
     * reference first so a later `DisposableEffect.onDispose` for the previous tab can never
     * accidentally release [managed]'s active session and freeze the tab.
     */
    fun attachView(
        managed: ManagedGeckoSession,
        view: GeckoView,
        fallbackUrl: String = managed._url.value,
        coverColor: Int? = null
    ) {
        if (managed.isDestroyed || managedSessions[managed.tabId] !== managed) return
        cancelPendingPriorityDrop(managed.tabId)
        runCatching {
            val previousSession = view.session
            if (previousSession != null && previousSession !== managed.session) {
                val prevManaged = managedSessions.values.firstOrNull { it.session === previousSession }
                if (prevManaged != null) {
                    if (prevManaged.attachedView === view) {
                        prevManaged.attachedView = null
                    }
                    ExtensionActionController.setTabActive(prevManaged.tabId, previousSession, false)
                    scheduleDetachedPriorityDrop(prevManaged, activeTabId = managed.tabId)
                } else if (previousSession.isOpen) {
                    runCatching {
                        previousSession.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        previousSession.setActive(false)
                    }
                }
                runCatching { view.releaseSession() }
            }
            if (managed.isDestroyed) return

            managed.attachedView = view
            managed.lastAccessedAt = System.currentTimeMillis()

            val rt = GeckoRuntimeProvider.currentOrNull
            val reopenedNow = if (rt != null) {
                reopenManagedSessionIfNeeded(
                    managed = managed,
                    runtime = rt,
                    fallbackUrl = fallbackUrl,
                    autoRecoverContent = true
                )
            } else {
                if (managed.session.isOpen) managed.awaitingExternalOpen = false
                false
            }
            if (managed.isDestroyed) return

            if (view.session !== managed.session) {
                managed._hasRenderedFirstComposite.value = false
                managed.viewAttachStartMs = System.currentTimeMillis()
                if (coverColor != null) {
                    runCatching { view.coverUntilFirstPaint(coverColor) }
                }
                if (managed.session.isOpen) {
                    runCatching {
                        managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                        managed.session.setActive(true)
                    }
                }
                view.setSession(managed.session)
            } else if (reopenedNow) {
                rebindSessionToView(view, managed, coverColor = coverColor)
            } else if (managed.session.isOpen) {
                managed.awaitingExternalOpen = false
                runCatching {
                    managed.session.setPriorityHint(GeckoSession.PRIORITY_HIGH)
                    managed.session.setActive(true)
                }
            }
            if (!managed.isDestroyed) {
                if (managed.session.isOpen && view.isFocused) {
                    runCatching { managed.session.setFocused(true) }
                }
                ExtensionActionController.setTabActive(managed.tabId, managed.session, true)
            }
        }.onFailure { t ->
            Log.w(TAG, "attachView failed for tab=${managed.tabId}", t)
        }
    }

    /**
     * Detaches [managed] from its `GeckoView` ONLY if that view is still displaying [managed]'s
     * own [GeckoSession]. Prevents a disposed previous tab from releasing the newly active tab.
     */
    fun detachViewIfAttached(managed: ManagedGeckoSession) {
        runCatching {
            val view = managed.attachedView
            managed.attachedView = null
            if (view != null && view.session === managed.session) {
                view.releaseSession()
            }
            val currentAttachedId = managedSessions.values.firstOrNull {
                !it.isDestroyed && it.attachedView != null
            }?.tabId
            if (!managed.isDestroyed && managed.session.isOpen) {
                scheduleDetachedPriorityDrop(managed, activeTabId = currentAttachedId)
            }
            ExtensionActionController.setTabActive(managed.tabId, managed.session, false)
        }
    }

    /**
     * Releases whichever [GeckoSession] is currently attached to [view] when the view itself
     * leaves the Compose hierarchy (e.g. switching to Home or opening an overlay).
     */
    fun detachAnyView(view: GeckoView) {
        runCatching {
            val currentSession = view.session
            if (currentSession != null) {
                val owner = managedSessions.values.firstOrNull { it.session === currentSession }
                if (owner != null) {
                    if (owner.attachedView === view) {
                        owner.attachedView = null
                    }
                    ExtensionActionController.setTabActive(owner.tabId, currentSession, false)
                    scheduleDetachedPriorityDrop(owner, activeTabId = null)
                } else if (currentSession.isOpen) {
                    runCatching {
                        currentSession.setPriorityHint(GeckoSession.PRIORITY_DEFAULT)
                        currentSession.setActive(false)
                    }
                }
                view.releaseSession()
            }
        }
    }

    /**
     * Creates and registers an UNOPENED [GeckoSession] for `WebExtension.TabDelegate.onNewTab`
     * (e.g. uBlock Origin opening Dashboard or Logger via `browser.tabs.create`). GeckoView
     * opens and navigates the returned session itself.
     */
    fun createSessionForExtensionTab(
        context: Context,
        initialUrl: String,
        isIncognito: Boolean,
        settings: BrowserSettings,
        profileId: String = activeProfileId
    ): Pair<String, GeckoSession>? {
        val appContext = context.applicationContext
        appContextRef = appContext
        latestSettings = settings
        GeckoRuntimeProvider.get(appContext, settings) ?: return null
        return try {
            val tabId = "gecko_ext_${System.currentTimeMillis()}_${popupCounter.incrementAndGet()}"
            val cleanUrl = initialUrl.trim().ifBlank { "about:blank" }
            val expectedContextId = GeckoSessionSettingsMapper.resolveSessionContextId(profileId, isIncognito)
            val sessionSettings = GeckoSessionSettings.Builder()
                .usePrivateMode(isIncognito)
                .allowJavascript(settings.javascriptEnabled)
                .useTrackingProtection(
                    settings.geckoEtpLevel != com.skonester.shiira.browser.data.GeckoEtpLevel.OFF
                )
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
                    if (!expectedContextId.isNullOrBlank()) {
                        contextId(expectedContextId)
                    }
                }
                .build()
            val session = GeckoSession(sessionSettings)
            val managed = ManagedGeckoSession(
                tabId = tabId,
                isIncognito = isIncognito,
                session = session
            ).apply {
                awaitingExternalOpen = true
                _url.value = cleanUrl
                _isLoading.value = true
                _isSecure.value = cleanUrl.startsWith("https://", ignoreCase = true) ||
                    cleanUrl.startsWith("moz-extension://", ignoreCase = true) ||
                    cleanUrl.startsWith("about:", ignoreCase = true)
            }
            synchronized(lock) {
                hibernateIdleBackgroundTabs(activeTabId = tabId)
                evictLruBackgroundSessionIfNeeded(keepTabId = tabId)
                wireDelegates(appContext, managed)
                managedSessions[tabId] = managed
            }
            ExtensionActionController.attachSessionDelegates(managed)
            tabId to session
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to create GeckoSession for extension tab url=$initialUrl", t)
            null
        }
    }

    /**
     * Resolves the best matching non-incognito tab ID currently displaying [origin] (preferring
     * the foreground attached view, then the most recently accessed session).
     */
    fun findNonIncognitoTabIdForOrigin(origin: String, preferredUrl: String = ""): String? {
        if (origin.isBlank()) return null
        val matches = managedSessions.values.filter { managed ->
            !managed.isIncognito && PasswordCrypto.extractOrigin(managed._url.value) == origin
        }
        if (matches.isEmpty()) return null
        val cleanPreferred = preferredUrl.trim()
        if (cleanPreferred.isNotBlank()) {
            matches.firstOrNull { it.attachedView != null && it._url.value.trim() == cleanPreferred }?.let { return it.tabId }
            matches.firstOrNull { it._url.value.trim() == cleanPreferred }?.let { return it.tabId }
        }
        return matches.firstOrNull { it.attachedView != null }?.tabId
            ?: matches.maxByOrNull { it.lastAccessedAt }?.tabId
    }

    /**
     * Gets an existing [ManagedGeckoSession] for [tab] or creates and opens a new one
     * on the shared [GeckoRuntimeProvider]. Returns `null` if the runtime cannot be initialized.
     */
    fun getOrCreate(
        context: Context,
        tab: BrowserTab,
        settings: BrowserSettings,
        autoLoadInitialUrl: Boolean = true,
        profileId: String = activeProfileId
    ): ManagedGeckoSession? {
        appContextRef = context.applicationContext
        latestSettings = settings
        GeckoPromptBridge.popupsAllowed = settings.popupsAllowed
        GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(settings, tab.isIncognito)
        val expectedContextId = GeckoSessionSettingsMapper.resolveSessionContextId(profileId, tab.isIncognito)
        managedSessions[tab.id]?.let { existing ->
            val contextMismatch = !tab.isIncognito && existing.session.settings.contextId != expectedContextId
            if (contextMismatch) {
                destroy(tab.id, preserveState = false)
            } else {
                if (existing.session.isOpen) {
                    existing.awaitingExternalOpen = false
                    existing.lastAccessedAt = System.currentTimeMillis()
                    applyTabAndSettings(existing, tab, settings)
                    if (autoLoadInitialUrl && existing.needsRecovery && !tab.isNewTab) {
                        restoreOrReloadSessionContent(existing, tab.url)
                    }
                    return existing
                }
                if (existing.awaitingExternalOpen) {
                    existing.lastAccessedAt = System.currentTimeMillis()
                    return existing
                }
            }
        }
        val runtime = GeckoRuntimeProvider.get(context, settings) ?: return null
        GeckoRuntimeProvider.syncCookieBehaviorForActiveTab(settings, tab.isIncognito)
        synchronized(lock) {
            managedSessions[tab.id]?.let { existing ->
                val contextMismatch = !tab.isIncognito && existing.session.settings.contextId != expectedContextId
                if (contextMismatch) {
                    destroy(tab.id, preserveState = false)
                } else {
                    if (existing.awaitingExternalOpen && !existing.session.isOpen) {
                        existing.lastAccessedAt = System.currentTimeMillis()
                        return existing
                    }
                    if (!existing.session.isOpen) {
                        val reopened = reopenManagedSessionIfNeeded(
                            managed = existing,
                            runtime = runtime,
                            fallbackUrl = tab.url,
                            autoRecoverContent = autoLoadInitialUrl
                        )
                        if (!reopened && !existing.session.isOpen) {
                            managedSessions.remove(tab.id)
                        }
                    } else if (autoLoadInitialUrl && existing.needsRecovery && !tab.isNewTab) {
                        restoreOrReloadSessionContent(existing, tab.url)
                    }
                    if (existing.session.isOpen && managedSessions[tab.id] === existing) {
                        existing.awaitingExternalOpen = false
                        existing.lastAccessedAt = System.currentTimeMillis()
                        applyTabAndSettings(existing, tab, settings)
                        return existing
                    }
                }
            }
            hibernateIdleBackgroundTabs(activeTabId = tab.id)
            evictLruBackgroundSessionIfNeeded(keepTabId = tab.id)
            return try {
                val useEtp = GeckoSessionSettingsMapper.shouldUseTrackingProtectionForTab(tab, settings)
                val wantDesktop = tab.isDesktopSite ||
                    tab.userAgentPreset == com.skonester.shiira.browser.data.UserAgentPreset.DESKTOP_CHROME ||
                    tab.userAgentPreset == com.skonester.shiira.browser.data.UserAgentPreset.DESKTOP_FIREFOX
                val uaOverride = GeckoSessionSettingsMapper.resolveUserAgentOverride(tab)
                val sessionSettings = GeckoSessionSettings.Builder()
                    .usePrivateMode(tab.isIncognito)
                    .allowJavascript(settings.javascriptEnabled)
                    .useTrackingProtection(useEtp)
                    .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                    .userAgentMode(
                        if (wantDesktop) {
                            GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                        } else {
                            GeckoSessionSettings.USER_AGENT_MODE_MOBILE
                        }
                    )
                    .viewportMode(
                        if (wantDesktop) {
                            GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                        } else {
                            GeckoSessionSettings.VIEWPORT_MODE_MOBILE
                        }
                    )
                    .apply {
                        if (!expectedContextId.isNullOrBlank()) {
                            contextId(expectedContextId)
                        }
                        if (!uaOverride.isNullOrBlank()) {
                            userAgentOverride(uaOverride)
                        }
                    }
                    .build()

                val geckoSession = GeckoSession(sessionSettings)
                val managed = ManagedGeckoSession(
                    tabId = tab.id,
                    isIncognito = tab.isIncognito,
                    session = geckoSession
                )
                wireDelegates(context.applicationContext, managed)
                geckoSession.open(runtime)
                managedSessions[tab.id] = managed
                ExtensionActionController.attachSessionDelegates(managed)

                val savedState = if (!tab.isIncognito) consumeRestorablePendingState(tab.id) else {
                    pendingSessionStates.remove(tab.id)
                    pendingSerializedStates.remove(tab.id)
                    null
                }
                if (autoLoadInitialUrl && isRestorableSessionState(savedState)) {
                    managed.lastSavedSessionState = savedState
                    restoreOrReloadSessionContent(managed, tab.url)
                } else if (autoLoadInitialUrl && !tab.isNewTab) {
                    loadUrl(tab.id, tab.url, settings)
                }
                Log.i(TAG, "Created real GeckoSession for tab=${tab.id} (incognito=${tab.isIncognito}, live=${managedSessions.size}/${currentLiveSessionCapacity()})")
                managed
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to create GeckoSession for tab=${tab.id}", t)
                null
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun selectIdleTabsToHibernate(
        candidates: List<Triple<String, Long, Boolean>>,
        activeTabId: String?,
        nowMs: Long,
        idleAfterMs: Long = DEFAULT_IDLE_HIBERNATION_MS,
        minWarmBackgroundTabs: Int = 2
    ): List<String> {
        if (candidates.isEmpty()) return emptyList()
        val eligible = candidates.filter { (tabId, _, keepHot) ->
            tabId != activeTabId && !keepHot
        }
        return eligible
            .sortedByDescending { it.second }
            .drop(minWarmBackgroundTabs.coerceAtLeast(0))
            .filter { (_, lastAccessedAt, _) ->
                lastAccessedAt > 0L && (nowMs - lastAccessedAt) >= idleAfterMs
            }
            .map { it.first }
    }

    /**
     * Hibernates idle background [GeckoSession] child processes while preserving their serialized
     * [GeckoSession.SessionState] in memory & Room DB. Never deletes or limits user tabs.
     */
    fun hibernateIdleBackgroundTabs(
        activeTabId: String? = null,
        idleAfterMs: Long = DEFAULT_IDLE_HIBERNATION_MS,
        nowMs: Long = System.currentTimeMillis()
    ) {
        if (managedSessions.size <= 3) return
        val snapshot = managedSessions.values.map { managed ->
            val keepHot = managed.attachedView != null || GeckoMediaSessionController.isTabPlaying(managed.tabId)
            Triple(managed.tabId, managed.lastAccessedAt, keepHot)
        }
        val toHibernate = selectIdleTabsToHibernate(
            candidates = snapshot,
            activeTabId = activeTabId,
            nowMs = nowMs,
            idleAfterMs = idleAfterMs,
            minWarmBackgroundTabs = 2
        )
        toHibernate.forEach { tabId ->
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "Auto-hibernating idle background GeckoSession tab=$tabId")
            destroy(tabId, preserveState = true)
        }
    }

    private fun evictLruBackgroundSessionIfNeeded(keepTabId: String) {
        val liveCapacity = currentLiveSessionCapacity()
        while (managedSessions.size >= liveCapacity) {
            val candidate = managedSessions.values
                .filter { it.tabId != keepTabId && it.attachedView == null && !GeckoMediaSessionController.isTabPlaying(it.tabId) }
                .minByOrNull { it.lastAccessedAt }
                ?: managedSessions.values
                    .filter { it.tabId != keepTabId && it.attachedView == null }
                    .minByOrNull { it.lastAccessedAt }
                ?: managedSessions.values
                    .filter { it.tabId != keepTabId }
                    .minByOrNull { it.lastAccessedAt }
                ?: break
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "LRU hibernating background GeckoSession for tab=${candidate.tabId} (live=${managedSessions.size}, cap=$liveCapacity)")
            destroy(candidate.tabId, preserveState = true)
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun shouldEvictBackgroundSessionsForTrimLevel(level: Int): Boolean {
        // ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN (20) is numerically greater than
        // TRIM_MEMORY_RUNNING_LOW (10) and fires on every normal Home/app switch;
        // only evict on critical running pressure or genuine background LRU trim.
        return level == TRIM_THRESHOLD_RUNNING_CRITICAL ||
            level >= TRIM_THRESHOLD_BACKGROUND
    }

    @androidx.annotation.VisibleForTesting
    internal fun selectBackgroundTabIdsToEvict(
        level: Int,
        candidates: List<Pair<String, Long>>
    ): List<String> {
        if (!shouldEvictBackgroundSessionsForTrimLevel(level) || candidates.isEmpty()) {
            return emptyList()
        }
        // Keep the most recently used background tabs warm during transient memory pressure so
        // rapid A <-> B tab switching stays instant like Firefox, evicting older tabs first.
        val keepWarmCount = when {
            level >= TRIM_THRESHOLD_COMPLETE -> 0
            level >= TRIM_THRESHOLD_MODERATE -> 1
            else -> 2
        }
        return candidates
            .sortedByDescending { it.second }
            .drop(keepWarmCount)
            .map { it.first }
    }

    /**
     * Releases unattached background [GeckoSession]s when the OS signals real memory pressure.
     */
    fun onTrimMemory(level: Int) {
        if (managedSessions.isEmpty()) return
        if (!shouldEvictBackgroundSessionsForTrimLevel(level)) return
        val candidates = managedSessions.values
            .filter { managed ->
                managed.attachedView == null &&
                    (level >= TRIM_THRESHOLD_COMPLETE ||
                        !GeckoMediaSessionController.isTabPlaying(managed.tabId))
            }
            .map { it.tabId to it.lastAccessedAt }
        val backgroundTabIds = selectBackgroundTabIdsToEvict(level, candidates)
        backgroundTabIds.forEach { tabId ->
            hibernatedTotalCounter.incrementAndGet()
            Log.i(TAG, "onTrimMemory($level): hibernating background GeckoSession tab=$tabId")
            destroy(tabId, preserveState = true)
        }
    }

    /**
     * Re-applies [BrowserSettings] across all open [ManagedGeckoSession]s when settings or
     * per-domain ETP bypasses change.
     */
    fun updateSettingsForAll(tabs: List<BrowserTab>, settings: BrowserSettings) {
        latestSettings = settings
        GeckoRuntimeProvider.syncSettingsIfInitialized(settings)
        val normalizedZoom = settings.textZoomPercent.coerceIn(50, 200)
        if (normalizedZoom != lastSyncedZoomPercent) {
            lastSyncedZoomPercent = normalizedZoom
            setPageZoomPercent(normalizedZoom, settings)
        } else {
            EngineCookieSyncBridge.updatePageZoomPercent(normalizedZoom)
        }
        val tabMap = tabs.associateBy { it.id }
        managedSessions.forEach { (tabId, managed) ->
            val tab = tabMap[tabId] ?: return@forEach
            applyTabAndSettings(managed, tab, settings)
        }
    }

    private fun applyTabAndSettings(
        managed: ManagedGeckoSession,
        tab: BrowserTab,
        settings: BrowserSettings
    ) {
        val currentUrl = managed._url.value.ifBlank { tab.url }
        val bypassed = GeckoEngineController.isHostEtpBypassed(currentUrl)
        val sig = buildString {
            append(currentUrl).append('|')
            append(tab.isDesktopSite).append('|')
            append(tab.userAgentPreset.name).append('|')
            append(tab.customUserAgent).append('|')
            append(settings.javascriptEnabled).append('|')
            append(settings.geckoEtpLevel.name).append('|')
            append(settings.thirdPartyCookiePolicy.name).append('|')
            append(bypassed)
        }
        if (managed.lastAppliedSettingsSignature == sig) return
        managed.lastAppliedSettingsSignature = sig
        GeckoSessionSettingsMapper.applySessionSettings(managed.session, tab, settings, currentUrl)
    }

    private fun wireDelegates(appContext: Context, managed: ManagedGeckoSession) {
        val tabId = managed.tabId
        val session = managed.session

        ArcPageBridge.attach(managed)
        session.promptDelegate = GeckoPromptBridge.createDelegate()
        session.mediaSessionDelegate = GeckoMediaSessionController.createDelegate(appContext, tabId)
        session.scrollDelegate = object : GeckoSession.ScrollDelegate {
            override fun onScrollChanged(session: GeckoSession, scrollX: Int, scrollY: Int) {
                managed.scrollY = scrollY
            }
        }

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                val targetUri = request.uri.trim()
                if (ExtensionManager.isDirectXpiInstallUrl(targetUri)) {
                    ExtensionManager.install(appContext, targetUri)
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val usBypass = bypassUserscriptPrompts[tabId]
                val userscriptBypassed = if (usBypass != null && System.currentTimeMillis() <= usBypass.second && usBypass.first == targetUri) {
                    bypassUserscriptPrompts.remove(tabId)
                    true
                } else {
                    if (usBypass != null && System.currentTimeMillis() > usBypass.second) {
                        bypassUserscriptPrompts.remove(tabId)
                    }
                    false
                }
                if (!userscriptBypassed &&
                    request.hasUserGesture &&
                    !request.isDirectNavigation &&
                    UserscriptManager.isUserscriptUrl(targetUri)
                ) {
                    UserscriptManager.installFromUrl(
                        context = appContext,
                        url = targetUri,
                        onOpenSourceInTab = { loadUrlBypassingUserscripts(tabId, targetUri) }
                    )
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                val parsedUri = runCatching { Uri.parse(targetUri) }.getOrNull()
                if (parsedUri != null && ShiiraOAuth.isCallback(parsedUri)) {
                    val launchContext = currentActivityOrNull() ?: appContext
                    runCatching {
                        val callbackIntent = Intent(Intent.ACTION_VIEW, parsedUri).apply {
                            setPackage(appContext.packageName)
                            if (launchContext !is Activity) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        launchContext.startActivity(callbackIntent)
                    }.onFailure { t ->
                        Log.w(TAG, "Failed dispatching Shiira OAuth callback from GeckoView", t)
                    }
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                if (handleExternalNavigationRequest(
                        appContext = appContext,
                        tabId = tabId,
                        managed = managed,
                        targetUriString = targetUri,
                        parsedUri = parsedUri,
                        isDirectNavigation = request.isDirectNavigation,
                        hasUserGesture = request.hasUserGesture,
                        isRedirect = request.isRedirect
                    )
                ) {
                    return GeckoResult.fromValue(AllowOrDeny.DENY)
                }
                return GeckoResult.fromValue(AllowOrDeny.ALLOW)
            }

            override fun onSubframeLoadRequest(
                session: GeckoSession,
                request: GeckoSession.NavigationDelegate.LoadRequest
            ): GeckoResult<AllowOrDeny>? {
                if (!request.hasUserGesture && !request.isRedirect) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                val targetUri = request.uri.trim()
                val parsedUri = runCatching { Uri.parse(targetUri) }.getOrNull()
                    ?: return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                val scheme = parsedUri.scheme?.lowercase(Locale.US).orEmpty()
                if (scheme.isBlank() || scheme in INTERNAL_GECKO_SCHEMES) {
                    return GeckoResult.fromValue(AllowOrDeny.ALLOW)
                }
                val handled = handleExternalNavigationRequest(
                    appContext = appContext,
                    tabId = tabId,
                    managed = managed,
                    targetUriString = targetUri,
                    parsedUri = parsedUri,
                    isDirectNavigation = false,
                    hasUserGesture = request.hasUserGesture,
                    isRedirect = request.isRedirect
                )
                return GeckoResult.fromValue(if (handled) AllowOrDeny.DENY else AllowOrDeny.ALLOW)
            }

            override fun onLoadError(
                session: GeckoSession,
                uri: String?,
                error: org.mozilla.geckoview.WebRequestError
            ): GeckoResult<String>? {
                val failedUrl = uri.orEmpty().ifBlank { managed._url.value }
                val isSsl = error.category == org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SECURITY
                val message = when (error.category) {
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_SECURITY ->
                        "Secure connection failed — SSL/TLS certificate is invalid or untrusted"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_NETWORK ->
                        "Unable to connect — check your internet connection and try again"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_URI ->
                        "Invalid or unreachable web address"
                    org.mozilla.geckoview.WebRequestError.ERROR_CATEGORY_PROXY ->
                        "Proxy server refused the connection"
                    else -> "This page could not be loaded (error ${error.code})"
                }
                callbacks?.onPageError(tabId, failedUrl, message, isSsl)
                callbacks?.onDevError(
                    tabId = tabId,
                    isSslError = isSsl,
                    isCrash = false,
                    url = failedUrl,
                    code = "WEB_ERR_${error.code}",
                    description = message,
                    isMainFrame = failedUrl == managed._url.value || uri.isNullOrBlank()
                )
                return GeckoResult.fromValue(null)
            }

            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                val cleanUrl = url.orEmpty().trim()
                val isAboutBlank = cleanUrl.equals("about:blank", ignoreCase = true)
                val isTransientBlank = cleanUrl.isBlank() ||
                    cleanUrl.startsWith("data:text/html", ignoreCase = true) ||
                    (isAboutBlank &&
                        managed._url.value.isNotBlank() &&
                        !managed._url.value.equals("about:blank", ignoreCase = true))
                if (!isTransientBlank) {
                    val prevOrigin = PasswordCrypto.extractOrigin(managed._url.value)
                    val newOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                    if (prevOrigin != newOrigin) {
                        managed.verifiedSecurityOrigin = ""
                        managed.verifiedSecurityIsSecure = null
                        managed.lastSecurityOrigin = ""
                    }
                    managed.needsRecovery = false
                    managed.isUserStopped = false
                    managed.hasCommittedDocument = !isAboutBlank && cleanUrl != BrowserTab.NEW_TAB_URL
                    managed.committedLocationUrl = if (managed.hasCommittedDocument) cleanUrl else ""
                    if (managed.hasCommittedDocument && managed.restoreAttemptToken != 0L) {
                        managed.receivedRealLoadForToken = managed.restoreAttemptToken
                    }
                    managed._url.value = cleanUrl
                    val nextIsSecure = resolveLocationSecurityState(
                        url = cleanUrl,
                        verifiedOrigin = managed.verifiedSecurityOrigin,
                        verifiedIsSecure = managed.verifiedSecurityIsSecure
                    )
                    managed._isSecure.value = nextIsSecure
                    // Dynamically update ETP from user settings & per-site ETP bypasses
                    runCatching {
                        session.settings.useTrackingProtection =
                            GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                                url = cleanUrl,
                                isIncognito = managed.isIncognito,
                                settings = latestSettings
                            )
                    }
                    callbacks?.onLocationChanged(
                        tabId = tabId,
                        url = cleanUrl,
                        canGoBack = managed._canGoBack.value,
                        canGoForward = managed._canGoForward.value,
                        isSecure = nextIsSecure
                    )
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                managed._canGoBack.value = canGoBack
                callbacks?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = canGoBack,
                    canGoForward = managed._canGoForward.value,
                    isSecure = managed._isSecure.value
                )
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                managed._canGoForward.value = canGoForward
                callbacks?.onLocationChanged(
                    tabId = tabId,
                    url = managed._url.value,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = canGoForward,
                    isSecure = managed._isSecure.value
                )
            }

            override fun onNewSession(
                session: GeckoSession,
                uri: String
            ): GeckoResult<GeckoSession>? {
                val trimmedUri = uri.trim()
                if (trimmedUri.isNotBlank() && ExtensionManager.isDirectXpiInstallUrl(trimmedUri)) {
                    ExtensionManager.install(appContext, trimmedUri)
                    return GeckoResult.fromValue(null)
                }
                val parsedUri = trimmedUri.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                if (trimmedUri.isNotBlank() &&
                    handleExternalNavigationRequest(
                        appContext = appContext,
                        tabId = tabId,
                        managed = managed,
                        targetUriString = trimmedUri,
                        parsedUri = parsedUri,
                        isDirectNavigation = false,
                        hasUserGesture = true,
                        isRedirect = false
                    )
                ) {
                    return GeckoResult.fromValue(null)
                }
                return try {
                    val popupTabId = "gecko_popup_${System.currentTimeMillis()}_${popupCounter.incrementAndGet()}"
                    val currentSettings = latestSettings
                    val initialUrl = uri.ifBlank { "about:blank" }
                    val useEtp = GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                        url = initialUrl,
                        isIncognito = managed.isIncognito,
                        settings = currentSettings
                    )
                    val parentContextId = if (!managed.isIncognito) {
                        managed.session.settings.contextId
                    } else {
                        null
                    }
                    val popupSessionSettings = GeckoSessionSettings.Builder()
                        .usePrivateMode(managed.isIncognito)
                        .allowJavascript(currentSettings.javascriptEnabled)
                        .useTrackingProtection(useEtp)
                        .displayMode(GeckoSessionSettings.DISPLAY_MODE_BROWSER)
                        .userAgentMode(managed.session.settings.userAgentMode)
                        .viewportMode(managed.session.settings.viewportMode)
                        .apply {
                            if (!parentContextId.isNullOrBlank()) {
                                contextId(parentContextId)
                            }
                        }
                        .build()
                    // Return an UNOPENED GeckoSession so GeckoView opens and links it to the
                    // opener (preserving window.opener, OAuth postMessage, and dFPI login heuristics).
                    val popupSession = GeckoSession(popupSessionSettings)
                    val popupManaged = ManagedGeckoSession(
                        tabId = popupTabId,
                        isIncognito = managed.isIncognito,
                        session = popupSession
                    ).apply {
                        awaitingExternalOpen = true
                        _url.value = initialUrl
                        _isLoading.value = true
                        if (initialUrl != "about:blank") {
                            _isSecure.value = initialUrl.startsWith("https://", ignoreCase = true) ||
                                initialUrl.startsWith("moz-extension://", ignoreCase = true)
                        }
                    }
                    synchronized(lock) {
                        evictLruBackgroundSessionIfNeeded(keepTabId = popupTabId)
                        wireDelegates(appContext, popupManaged)
                        managedSessions[popupTabId] = popupManaged
                    }
                    ExtensionActionController.attachSessionDelegates(popupManaged)
                    callbacks?.onPopupTabCreated(
                        tabId = popupTabId,
                        url = initialUrl,
                        isIncognito = managed.isIncognito,
                        openerTabId = tabId
                    )
                    GeckoResult.fromValue(popupSession)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to create linked popup GeckoSession for uri=$uri", t)
                    if (uri.isNotBlank()) {
                        callbacks?.onOpenNewTabRequest(uri, managed.isIncognito)
                    }
                    GeckoResult.fromValue(null)
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onFirstComposite(session: GeckoSession) {
                managed._hasRenderedFirstComposite.value = true
                managed.lastFirstCompositeAtMs = System.currentTimeMillis()
                val startedAt = managed.viewAttachStartMs
                if (startedAt > 0L) {
                    lastSwitchToPaintMs = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
                    managed.viewAttachStartMs = 0L
                }
            }

            override fun onPaintStatusReset(session: GeckoSession) {
                managed._hasRenderedFirstComposite.value = false
            }

            override fun onCloseRequest(session: GeckoSession) {
                callbacks?.onCloseTabRequest(tabId)
            }

            override fun onTitleChange(session: GeckoSession, title: String?) {
                val cleanTitle = title.orEmpty()
                if (cleanTitle.isNotBlank()) {
                    managed._title.value = cleanTitle
                    callbacks?.onTitleChanged(tabId, cleanTitle)
                }
            }

            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                GeckoContextMenuBridge.setFullscreen(tabId, fullScreen)
            }

            override fun onContextMenu(
                session: GeckoSession,
                screenX: Int,
                screenY: Int,
                element: GeckoSession.ContentDelegate.ContextElement
            ) {
                GeckoContextMenuBridge.showContextMenu(
                    GeckoContextMenuRequest(
                        tabId = tabId,
                        linkUrl = element.linkUri,
                        srcUrl = element.srcUri,
                        title = element.title,
                        altText = element.altText,
                        isImage = element.type == GeckoSession.ContentDelegate.ContextElement.TYPE_IMAGE,
                        isIncognito = managed.isIncognito
                    )
                )
            }

            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                val downloadUrl = response.uri
                if (ExtensionManager.isDirectXpiInstallUrl(downloadUrl)) {
                    ExtensionManager.install(appContext, downloadUrl)
                    return
                }
                if (UserscriptManager.isUserscriptUrl(downloadUrl)) {
                    UserscriptManager.installFromUrl(
                        context = appContext,
                        url = downloadUrl,
                        onOpenSourceInTab = { loadUrlBypassingUserscripts(tabId, downloadUrl) }
                    )
                    return
                }
                val currentSettings = latestSettings
                val isDesktopMode = managed.session.settings.userAgentMode ==
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                val uaOverride = managed.session.settings.userAgentOverride
                GeckoDownloadHelper.handleExternalResponse(
                    context = appContext,
                    response = response,
                    isIncognito = managed.isIncognito,
                    isDesktopSite = isDesktopMode,
                    userAgentOverride = uaOverride,
                    httpsOnly = currentSettings.geckoHttpsOnlyMode,
                    notificationsEnabled = currentSettings.downloadNotificationsEnabled,
                    askBeforeSaving = currentSettings.askWhereToSaveDownloads,
                    onRequestConfirm = { req ->
                        val cb = callbacks
                        if (cb != null) {
                            cb.onRequestDownloadConfirmation(req)
                        } else {
                            req.onConfirm(req.suggestedFileName)
                        }
                    },
                    onDownloadRecorded = { fileName, url, mimeType, sizeBytes, localPath, managerId ->
                        callbacks?.onDownloadStarted(fileName, url, mimeType, sizeBytes, localPath, managerId, managed.isIncognito)
                    },
                    onDownloadFailed = { fileName, url, mimeType, sizeBytes ->
                        callbacks?.onDownloadFailed(fileName, url, mimeType, sizeBytes, managed.isIncognito)
                    },
                    onStreamStarted = { fileName, url, mimeType, totalBytes ->
                        callbacks?.onStreamDownloadStarted(fileName, url, mimeType, totalBytes, managed.isIncognito) ?: -1L
                    },
                    onStreamProgress = { downloadId, progress ->
                        callbacks?.onStreamDownloadProgress(downloadId, progress)
                    },
                    onStreamFinished = { downloadId, fileName, success, cancelled, sizeBytes, localPath ->
                        callbacks?.onStreamDownloadFinished(downloadId, fileName, success, cancelled, sizeBytes, localPath, managed.isIncognito)
                    }
                )
            }

            override fun onCrash(session: GeckoSession) {
                crashCounter.incrementAndGet()
                val now = System.currentTimeMillis()
                val recentCrashes = synchronized(managed.crashTimestamps) {
                    while (managed.crashTimestamps.isNotEmpty() && now - managed.crashTimestamps.first() > 60_000L) {
                        managed.crashTimestamps.removeFirst()
                    }
                    managed.crashTimestamps.addLast(now)
                    managed.crashTimestamps.size
                }
                val lastUrl = managed._url.value
                managed.hasCommittedDocument = false
                managed._hasRenderedFirstComposite.value = false
                managed.committedLocationUrl = ""
                managed.needsRecovery = true
                managed.lastLoadRequestTimeMs = 0L
                managed.lastLoadRequestUrl = ""
                clearVerifiedSecurity(managed, lastUrl.ifBlank { null })
                if (!lastUrl.isBlank() && lastUrl != BrowserTab.NEW_TAB_URL) {
                    callbacks?.onSecurityChanged(tabId, managed._isSecure.value)
                }
                callbacks?.onDevError(
                    tabId = tabId,
                    isSslError = false,
                    isCrash = true,
                    url = lastUrl,
                    code = "GECKO_CRASH",
                    description = "Gecko content process crashed (recent60s=$recentCrashes)",
                    isMainFrame = true
                )

                val attached = managed.attachedView
                if (shouldDeferProcessRecovery(attached != null, isActivityPaused, isActivityStopped)) {
                    managed._isLoading.value = false
                    managed._progress.value = 0
                    Log.w(TAG, "Background/paused Gecko content process crashed for tab=$tabId; deferring reopen")
                    return
                }
                if (recentCrashes > 2) {
                    managed._isLoading.value = false
                    managed._progress.value = 100
                    Log.e(TAG, "Gecko tab=$tabId crashed $recentCrashes times in 60s; halting auto-reload")
                    callbacks?.onPageError(
                        tabId = tabId,
                        url = lastUrl,
                        message = "This tab crashed repeatedly. Tap Try again to reload.",
                        isSslError = false
                    )
                    return
                }
                Log.w(TAG, "Gecko content process crashed for tab=$tabId (attempt $recentCrashes); reopening")
                runOnMainThread {
                    if (managed.isDestroyed) return@runOnMainThread
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null) {
                        val reopened = reopenManagedSessionIfNeeded(
                            managed = managed,
                            runtime = rt,
                            fallbackUrl = lastUrl,
                            autoRecoverContent = true
                        )
                        val currentAttached = managed.attachedView
                        if ((reopened || managed.session.isOpen) && currentAttached != null) {
                            rebindSessionToView(currentAttached, managed)
                        }
                    }
                }
            }

            override fun onKill(session: GeckoSession) {
                killCounter.incrementAndGet()
                val lastUrl = managed._url.value
                managed.hasCommittedDocument = false
                managed._hasRenderedFirstComposite.value = false
                managed.committedLocationUrl = ""
                managed.needsRecovery = true
                managed.lastLoadRequestTimeMs = 0L
                managed.lastLoadRequestUrl = ""
                clearVerifiedSecurity(managed, lastUrl.ifBlank { null })
                if (!lastUrl.isBlank() && lastUrl != BrowserTab.NEW_TAB_URL) {
                    callbacks?.onSecurityChanged(tabId, managed._isSecure.value)
                }

                val attached = managed.attachedView
                val deferBackground = shouldDeferProcessRecovery(attached != null, isActivityPaused, isActivityStopped)
                callbacks?.onDevError(
                    tabId = tabId,
                    isSslError = false,
                    isCrash = true,
                    url = lastUrl,
                    code = "OS_PROCESS_KILL",
                    description = "Gecko content process killed by Android OS while ${if (!deferBackground) "foreground" else "background"}",
                    isMainFrame = true
                )
                if (deferBackground) {
                    managed._isLoading.value = false
                    managed._progress.value = 0
                    Log.i(TAG, "Background/paused Gecko content process killed by OS for tab=$tabId; will reopen lazily on resume")
                    return
                }
                Log.i(TAG, "Foreground Gecko content process killed by OS for tab=$tabId; reopening")
                runOnMainThread {
                    if (managed.isDestroyed) return@runOnMainThread
                    val rt = GeckoRuntimeProvider.currentOrNull
                    if (rt != null) {
                        val reopened = reopenManagedSessionIfNeeded(
                            managed = managed,
                            runtime = rt,
                            fallbackUrl = lastUrl,
                            autoRecoverContent = true
                        )
                        val currentAttached = managed.attachedView
                        if ((reopened || managed.session.isOpen) && currentAttached != null) {
                            rebindSessionToView(currentAttached, managed)
                        }
                    }
                }
            }
        }

        session.contentBlockingDelegate = object : ContentBlocking.Delegate {
            override fun onContentBlocked(
                session: GeckoSession,
                event: ContentBlocking.BlockEvent
            ) {
                GeckoEngineController.recordNativeGeckoContentBlock(event.antiTrackingCategory)
            }
        }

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
                GeckoContextMenuBridge.requestAndroidPermissions(tabId, permList) { granted ->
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
                val cb = callbacks
                if ((selectedVideo == null && selectedAudio == null) || cb == null) {
                    callback.reject()
                    return
                }
                val host = runCatching { Uri.parse(uri).host }.getOrNull().orEmpty().ifBlank { uri }
                when {
                    selectedVideo != null && selectedAudio != null -> {
                        cb.onSitePermissionRequest(tabId, host, SitePermission.CAMERA) { camAllowed ->
                            cb.onSitePermissionRequest(tabId, host, SitePermission.MICROPHONE) { micAllowed ->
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
                        cb.onSitePermissionRequest(tabId, host, SitePermission.CAMERA) { camAllowed ->
                            if (camAllowed) callback.grant(selectedVideo, null) else callback.reject()
                        }
                    }
                    else -> {
                        cb.onSitePermissionRequest(tabId, host, SitePermission.MICROPHONE) { micAllowed ->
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
                            privateMode = perm.privateMode || managed.isIncognito,
                            settings = latestSettings
                        )
                        return GeckoResult.fromValue(decision)
                    }
                    else -> return GeckoResult.fromValue(GeckoSession.PermissionDelegate.ContentPermission.VALUE_PROMPT)
                }
                val host = runCatching { Uri.parse(perm.uri).host }.getOrNull().orEmpty().ifBlank { perm.uri }
                val res = GeckoResult<Int>()
                val cb = callbacks
                if (cb == null) {
                    res.complete(GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY)
                } else {
                    cb.onSitePermissionRequest(tabId, host, sitePerm) { allowed ->
                        res.complete(
                            if (allowed) {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_ALLOW
                            } else {
                                GeckoSession.PermissionDelegate.ContentPermission.VALUE_DENY
                            }
                        )
                    }
                }
                return res
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                managed.awaitingExternalOpen = false
                managed.needsRecovery = false
                managed.isUserStopped = false
                managed.scrollY = 0
                managed._isLoading.value = true
                managed._progress.value = 15
                val cleanUrl = url.trim()
                val isTransientBlank = cleanUrl.isBlank() ||
                    cleanUrl.equals("about:blank", ignoreCase = true) ||
                    cleanUrl.startsWith("data:text/html", ignoreCase = true)
                if (!isTransientBlank) {
                    if (managed.restoreAttemptToken != 0L) {
                        managed.receivedRealLoadForToken = managed.restoreAttemptToken
                    }
                    val prevOrigin = PasswordCrypto.extractOrigin(managed._url.value)
                    val nextOrigin = PasswordCrypto.extractOrigin(cleanUrl)
                    if (prevOrigin != nextOrigin || !managed.hasCommittedDocument) {
                        clearVerifiedSecurity(managed, cleanUrl)
                    }
                    managed._url.value = cleanUrl
                    if (!managed.isIncognito) {
                        callbacks?.onPasswordFieldDetected(tabId, PasswordCrypto.extractOrigin(cleanUrl), false)
                    }
                    callbacks?.onPageStarted(tabId, cleanUrl)
                } else {
                    // Preserve the existing tab URL during transient about:blank redirects so
                    // the active tab never flips to isNewTab and flashes the Home screen.
                    callbacks?.onProgressChanged(tabId, 15)
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                val clamped = progress.coerceIn(0, 100)
                managed._progress.value = clamped
                managed._isLoading.value = clamped in 1..99
                callbacks?.onProgressChanged(tabId, clamped)
            }

            override fun onSecurityChange(
                session: GeckoSession,
                securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
            ) {
                val resolvedSecure = resolveSecurityChangeUpdate(
                    currentUrl = managed._url.value,
                    committedUrl = managed.committedLocationUrl,
                    hasCommittedDocument = managed.hasCommittedDocument,
                    secIsSecure = securityInfo.isSecure,
                    secIsException = securityInfo.isException,
                    secSecurityMode = securityInfo.securityMode,
                    secHost = securityInfo.host,
                    secOrigin = securityInfo.origin
                ) ?: return
                val origin = PasswordCrypto.extractOrigin(
                    managed.committedLocationUrl.ifBlank { managed._url.value }
                )
                managed.verifiedSecurityOrigin = origin
                managed.verifiedSecurityIsSecure = resolvedSecure
                managed.lastSecurityOrigin = origin
                managed._isSecure.value = resolvedSecure
                callbacks?.onSecurityChanged(tabId, resolvedSecure)
            }

            override fun onSessionStateChange(
                session: GeckoSession,
                sessionState: GeckoSession.SessionState
            ) {
                if (!managed.isIncognito && isRestorableSessionState(sessionState)) {
                    managed.lastSavedSessionState = sessionState
                    val now = System.currentTimeMillis()
                    if (now - managed.lastPersistedStateTimeMs >= STATE_PERSIST_DEBOUNCE_MS) {
                        serializeSessionState(sessionState)?.let { serialized ->
                            managed.lastPersistedStateTimeMs = now
                            callbacks?.onSessionStatePersisted(tabId, serialized)
                        }
                    }
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                managed._isLoading.value = false
                managed._progress.value = 100
                val currentUrl = managed._url.value.trim()
                if (currentUrl.isBlank() || currentUrl.equals("about:blank", ignoreCase = true)) {
                    // Initial about:blank popup/redirect document finished before the target URL arrived;
                    // never overwrite the tab's URL with blank (which would flash the Home page).
                    return
                }
                if (success && !isTransientBlankUrl(currentUrl)) {
                    managed.hasCommittedDocument = true
                    if (managed.committedLocationUrl.isBlank()) {
                        managed.committedLocationUrl = currentUrl
                    }
                }
                val currentTitle = managed._title.value
                callbacks?.onPageFinished(
                    tabId = tabId,
                    url = currentUrl,
                    title = currentTitle,
                    canGoBack = managed._canGoBack.value,
                    canGoForward = managed._canGoForward.value,
                    isSecure = managed._isSecure.value
                )
                GeckoFaviconFetcher.fetchForPage(
                    url = currentUrl,
                    isIncognito = managed.isIncognito,
                    tabId = tabId
                ) { iconBmp ->
                    callbacks?.onFaviconReceived(tabId, iconBmp)
                }
                val isDesktopMode = session.settings.userAgentMode ==
                    GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                GeckoJsBridge.injectPrivacyDomHardeningIfEnabled(
                    tabId = tabId,
                    isDesktop = isDesktopMode,
                    settings = latestSettings
                )
            }
        }
    }

    fun loadUrl(tabId: String, url: String, settings: BrowserSettings? = null) {
        if (settings != null) latestSettings = settings
        val managed = managedSessions[tabId] ?: return
        if (managed.isDestroyed) return
        if (url.isBlank() || url == BrowserTab.NEW_TAB_URL) {
            if (managed.session.isOpen) {
                runCatching { managed.session.stop() }
            }
            return
        }
        runCatching {
            val rt = GeckoRuntimeProvider.currentOrNull
            if (!managed.session.isOpen && rt != null) {
                managed.session.open(rt)
                managed.attachedView?.let { rebindSessionToView(it, managed) }
            }
            managed.needsRecovery = false
            managed.isUserStopped = false
            if (GeckoEngineController.isGeckoDiagnosticUrl(url)) {
                managed._url.value = GeckoEngineController.ABOUT_GECKO_URL
                managed._title.value = "about:gecko"
                managed.committedLocationUrl = GeckoEngineController.ABOUT_GECKO_URL
                managed.hasCommittedDocument = true
                clearVerifiedSecurity(managed, GeckoEngineController.ABOUT_GECKO_URL)
                val html = GeckoEngineController.buildAboutGeckoHtml(
                    settings = settings ?: BrowserSettings()
                )
                val encoded = android.util.Base64.encodeToString(
                    html.toByteArray(Charsets.UTF_8),
                    android.util.Base64.NO_WRAP
                )
                managed.session.loadUri("data:text/html;charset=utf-8;base64,$encoded")
                return
            }
            if (settings != null) {
                managed.session.settings.useTrackingProtection =
                    GeckoSessionSettingsMapper.shouldUseTrackingProtection(
                        url = url,
                        isIncognito = managed.isIncognito,
                        settings = settings
                    )
            }
            val now = System.currentTimeMillis()
            if (managed.lastLoadRequestUrl == url &&
                (now - managed.lastLoadRequestTimeMs) < 900L &&
                managed._isLoading.value &&
                managed.session.isOpen
            ) {
                return
            }
            managed.lastLoadRequestUrl = url
            managed.lastLoadRequestTimeMs = now
            managed._url.value = url
            managed._isLoading.value = true
            clearVerifiedSecurity(managed, url)
            GeckoRuntimeProvider.whenClearComplete {
                runOnMainThread {
                    if (!managed.isDestroyed && managed.session.isOpen) {
                        runCatching { managed.session.loadUri(url) }
                    }
                }
            }
        }.onFailure { t ->
            Log.e(TAG, "loadUrl failed for tab=$tabId url=$url", t)
        }
    }

    fun reloadOpenNonIncognitoSessions() {
        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            if (!managed.isIncognito &&
                currentUrl.isNotBlank() &&
                currentUrl != BrowserTab.NEW_TAB_URL &&
                !GeckoEngineController.isGeckoDiagnosticUrl(currentUrl)
            ) {
                runCatching { managed.session.reload() }
            }
        }
    }

    fun findInPage(tabId: String, query: String) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            if (query.isBlank()) {
                session.finder.clear()
                callbacks?.onFindResults(0, 0)
            } else {
                session.finder.find(query, 0).accept(
                    { res -> callbacks?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
                    { _ -> }
                )
            }
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            val flag = if (forward) 0 else GeckoSession.FINDER_FIND_BACKWARDS
            session.finder.find(null, flag).accept(
                { res -> callbacks?.onFindResults(res?.current ?: 0, res?.total ?: 0) },
                { _ -> }
            )
        }
    }

    fun clearFindMatches(tabId: String) {
        val session = managedSessions[tabId]?.session ?: return
        runCatching {
            session.finder.clear()
            callbacks?.onFindResults(0, 0)
        }
    }

    fun goBack(tabId: String): Boolean {
        val managed = managedSessions[tabId] ?: return false
        if (!managed._canGoBack.value) return false
        runCatching { managed.session.goBack() }
        return true
    }

    fun goForward(tabId: String): Boolean {
        val managed = managedSessions[tabId] ?: return false
        if (!managed._canGoForward.value) return false
        runCatching { managed.session.goForward() }
        return true
    }

    @androidx.annotation.VisibleForTesting
    internal fun shouldLoadUrlInsteadOfSessionReload(
        isSessionOpen: Boolean,
        hasCommittedDocument: Boolean,
        needsRecovery: Boolean,
        committedLocationUrl: String,
        targetUrl: String
    ): Boolean {
        if (!isSessionOpen || !hasCommittedDocument || needsRecovery) return true
        val cleanCommitted = committedLocationUrl.trim()
        if (cleanCommitted.isBlank() ||
            cleanCommitted.equals("about:blank", ignoreCase = true) ||
            cleanCommitted.startsWith("about:neterror", ignoreCase = true) ||
            cleanCommitted.startsWith("about:certerror", ignoreCase = true)
        ) {
            return true
        }
        return GeckoEngineController.isGeckoDiagnosticUrl(targetUrl)
    }

    fun reload(tabId: String, fallbackUrl: String? = null, bypassCache: Boolean = false) {
        val managed = managedSessions[tabId]
        val stateUrl = resolveRestorableUrlFromState(managed?.lastSavedSessionState)
        val candidateUrl = listOf(managed?._url?.value, fallbackUrl, stateUrl)
            .firstOrNull { !isTransientBlankUrl(it.orEmpty()) }
            .orEmpty()

        if (managed == null || managed.isDestroyed) {
            if (candidateUrl.isNotBlank()) {
                callbacks?.onRequestSessionRecoveryLoad(tabId, candidateUrl)
            }
            return
        }

        managed.lastLoadRequestTimeMs = 0L
        managed.lastLoadRequestUrl = ""
        managed.isUserStopped = false
        clearVerifiedSecurity(managed, candidateUrl.ifBlank { null })
        if (candidateUrl.isNotBlank()) {
            callbacks?.onSecurityChanged(tabId, managed._isSecure.value)
        }

        runOnMainThread {
            if (managed.isDestroyed) return@runOnMainThread
            if (!managed.session.isOpen) {
                val rt = GeckoRuntimeProvider.currentOrNull
                    ?: appContextRef?.let { GeckoRuntimeProvider.get(it, latestSettings) }
                if (rt != null) {
                    val reopened = runCatching {
                        managed.session.open(rt)
                        true
                    }.getOrDefault(false)
                    if (reopened && managed.session.isOpen) {
                        managed.awaitingExternalOpen = false
                        managed.attachedView?.let { rebindSessionToView(it, managed) }
                    }
                }
            }
            if (!managed.session.isOpen) {
                if (candidateUrl.isNotBlank()) {
                    callbacks?.onRequestSessionRecoveryLoad(tabId, candidateUrl)
                }
                return@runOnMainThread
            }

            val useLoadUrl = shouldLoadUrlInsteadOfSessionReload(
                isSessionOpen = managed.session.isOpen,
                hasCommittedDocument = managed.hasCommittedDocument,
                needsRecovery = managed.needsRecovery,
                committedLocationUrl = managed.committedLocationUrl,
                targetUrl = candidateUrl
            )
            if (useLoadUrl && candidateUrl.isNotBlank()) {
                managed._isLoading.value = true
                managed._progress.value = 15
                callbacks?.onPageStarted(tabId, candidateUrl)
                loadUrl(tabId, candidateUrl, latestSettings)
            } else {
                val displayUrl = candidateUrl.ifBlank { managed._url.value }
                if (displayUrl.isNotBlank() && !isTransientBlankUrl(displayUrl)) {
                    managed._isLoading.value = true
                    managed._progress.value = 15
                    callbacks?.onPageStarted(tabId, displayUrl)
                }
                runCatching {
                    if (bypassCache) {
                        managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
                    } else {
                        managed.session.reload()
                    }
                }.onFailure {
                    if (candidateUrl.isNotBlank()) {
                        loadUrl(tabId, candidateUrl, latestSettings)
                    }
                }
            }
        }
    }

    fun stopLoading(tabId: String) {
        managedSessions[tabId]?.let {
            it.isUserStopped = true
            it._isLoading.value = false
            runCatching { it.session.stop() }
        }
    }

    fun setDesktopSite(tabId: String, enabled: Boolean) {
        val managed = managedSessions[tabId] ?: return
        runCatching {
            managed.session.settings.userAgentOverride = null
            managed.session.settings.userAgentMode = if (enabled) {
                GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            }
            managed.session.settings.viewportMode = if (enabled) {
                GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            } else {
                GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            }
            val currentUrl = managed._url.value
            val targetUrl = if (enabled && currentUrl.isNotBlank() && currentUrl != BrowserTab.NEW_TAB_URL) {
                com.skonester.shiira.browser.browser.rewriteMobileHostToDesktop(currentUrl)
            } else {
                currentUrl
            }
            if (targetUrl.isNotBlank() && targetUrl != currentUrl) {
                managed.session.loadUri(targetUrl)
            } else {
                managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE)
            }
        }
    }

    /**
     * Applies [tab]'s User-Agent preset / custom string to its live [GeckoSession] and reloads if open.
     */
    fun applyUserAgentForTab(
        tab: BrowserTab,
        settings: BrowserSettings = latestSettings,
        reloadIfOpen: Boolean = true
    ) {
        val managed = managedSessions[tab.id] ?: return
        applyTabAndSettings(managed, tab, settings)
        if (reloadIfOpen && managed.session.isOpen) {
            val currentUrl = managed._url.value
            if (currentUrl.isNotBlank() && currentUrl != BrowserTab.NEW_TAB_URL) {
                runCatching { managed.session.reload(GeckoSession.LOAD_FLAGS_BYPASS_CACHE) }
            }
        }
    }

    /**
     * Applies live page zoom ([zoomPercent] in 50..200) across GeckoView sessions.
     * Uses the built-in extension's CSS `:root { zoom }` for smooth full-page scaling when JS is
     * enabled, with an immediate inline fallback for `about:gecko` or before the extension port
     * connects, and native `GeckoRuntimeSettings.fontSizeFactor` when JS is disabled.
     */
    fun setPageZoomPercent(
        zoomPercent: Int,
        settings: BrowserSettings = latestSettings
    ) {
        val clamped = zoomPercent.coerceIn(50, 200)
        lastSyncedZoomPercent = clamped
        latestSettings = settings.copy(textZoomPercent = clamped)
        EngineCookieSyncBridge.updatePageZoomPercent(clamped)
        GeckoRuntimeProvider.currentOrNull?.let { rt ->
            runCatching {
                val rs = rt.settings
                if (rs.automaticFontSizeAdjustment) {
                    rs.automaticFontSizeAdjustment = false
                }
                rs.fontSizeFactor = if (settings.javascriptEnabled) 1.0f else (clamped / 100f)
            }
        }
        if (!settings.javascriptEnabled) return
        val portReady = EngineCookieSyncBridge.isPortConnected
        val factorStr = String.format(java.util.Locale.US, "%.2f", clamped / 100f)
        val jsUri = if (clamped == 100) {
            "javascript:(function(){try{var el=document.getElementById('__shiira_page_zoom__');if(el&&el.parentNode)el.parentNode.removeChild(el);}catch(_){}})();"
        } else {
            "javascript:(function(){try{var id='__shiira_page_zoom__';var css=':root{zoom:$factorStr!important;}';var el=document.getElementById(id);if(el){el.textContent=css;}else{el=document.createElement('style');el.id=id;el.textContent=css;(document.head||document.documentElement).appendChild(el);}}catch(_){}})();"
        }
        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            val isDiagnostic = GeckoEngineController.isGeckoDiagnosticUrl(currentUrl)
            if (managed.session.isOpen && (isDiagnostic || !portReady)) {
                runCatching { managed.session.loadUri(jsUri) }
            }
        }
    }

    /**
     * Synchronizes website dark mode and optional force-dark CSS darkening across open tabs.
     * Native `prefers-color-scheme: dark` is handled by GeckoRuntimeSettings.preferredColorScheme
     * plus the built-in extension's `browserSettings.overrideContentColorScheme`;
     * force-dark only activates when BOTH [isDark] and [forceDark] are enabled.
     */
    fun setDarkModeState(
        isDark: Boolean,
        forceDark: Boolean,
        settings: BrowserSettings = latestSettings
    ) {
        val nextSig = "$isDark|$forceDark|${settings.javascriptEnabled}|${EngineCookieSyncBridge.isPortConnected}"
        if (lastDarkSyncSignature == nextSig && EngineCookieSyncBridge.isPortConnected) {
            return
        }
        lastDarkSyncSignature = nextSig
        latestSettings = settings.copy(forceDarkWebsites = forceDark)
        EngineCookieSyncBridge.updateDarkModeState(isDark, forceDark)
        if (!settings.javascriptEnabled) return
        val portReady = EngineCookieSyncBridge.isPortConnected
        if (portReady) return

        val jsUri = if (!isDark || !forceDark) {
            "javascript:(function(){try{document.documentElement&&document.documentElement.removeAttribute('data-shiira-fd');var s=document.getElementById('__shiira_force_dark__');if(s&&s.parentNode)s.parentNode.removeChild(s);}catch(_){}})();"
        } else {
            "javascript:(function(){try{var id='__shiira_force_dark__';var parse=function(c){var m=String(c||'').match(/rgba?\\(\\s*([\\d.]+)\\s*,\\s*([\\d.]+)\\s*,\\s*([\\d.]+)(?:\\s*,\\s*([\\d.]+))?\\s*\\)/i);if(!m)return null;var a=m[4]!==undefined?Number(m[4]):1;if(!isFinite(a)||a<=0.08)return null;return(0.2126*Number(m[1])+0.7152*Number(m[2])+0.0722*Number(m[3]))/255;};var bg=(document.body&&parse(getComputedStyle(document.body).backgroundColor))??parse(getComputedStyle(document.documentElement).backgroundColor);if(bg!==null&&bg<0.44){document.documentElement&&document.documentElement.removeAttribute('data-shiira-fd');var ex=document.getElementById(id);if(ex&&ex.parentNode)ex.parentNode.removeChild(ex);return;}document.documentElement&&document.documentElement.setAttribute('data-shiira-fd','dynamic');var css='html[data-shiira-fd=\"dynamic\"],html[data-shiira-fd=\"dynamic\"] body{background-color:#131318!important;color:#e6e6ee!important;color-scheme:dark!important;min-height:100vh!important;}html[data-shiira-fd=\"dynamic\"] a{color:#8ab4f8!important;}html[data-shiira-fd=\"dynamic\"] input,html[data-shiira-fd=\"dynamic\"] textarea,html[data-shiira-fd=\"dynamic\"] select{background-color:#202028!important;color:#f1f1f6!important;border-color:#444452!important;}';var el=document.getElementById(id);if(el){el.textContent=css;}else{el=document.createElement('style');el.id=id;el.textContent=css;(document.head||document.documentElement).appendChild(el);}}catch(_){}})();"
        }

        managedSessions.values.forEach { managed ->
            val currentUrl = managed._url.value
            val isWebUrl = currentUrl.startsWith("http://", ignoreCase = true) ||
                currentUrl.startsWith("https://", ignoreCase = true)
            if (managed.session.isOpen && isWebUrl) {
                runCatching { managed.session.loadUri(jsUri) }
            }
        }
    }

    /**
     * Captures a real GPU-rendered snapshot from [GeckoView.capturePixels] asynchronously,
     * scaling it down to thumbnail dimensions so the Tab Switcher displays real previews instead
     * of blank hardware SurfaceView frames.
     */
    fun captureThumbnailAsync(tabId: String, onCaptured: (Bitmap) -> Unit) {
        val managed = managedSessions[tabId] ?: return
        if (managed.isDestroyed || !managed.session.isOpen) return
        val view = managed.attachedView ?: return
        if (view.width <= 0 || view.height <= 0) return
        runCatching {
            view.capturePixels().accept(
                { rawBitmap ->
                    if (managed.isDestroyed || managedSessions[tabId] !== managed) return@accept
                    if (rawBitmap == null || rawBitmap.isRecycled || rawBitmap.width <= 0 || rawBitmap.height <= 0) return@accept
                    runCatching {
                        val scale = (440f / rawBitmap.width.toFloat()).coerceIn(0.24f, 0.65f)
                        val targetW = (rawBitmap.width * scale).toInt().coerceAtLeast(1)
                        val targetH = (rawBitmap.height * scale).toInt()
                            .coerceAtLeast(1)
                            .coerceAtMost((targetW * 1.5f).toInt().coerceAtLeast(1))
                        val scaled = Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
                        if (scaled !== rawBitmap) rawBitmap.recycle()
                        if (!scaled.isRecycled &&
                            !managed.isDestroyed &&
                            managedSessions[tabId] === managed &&
                            com.skonester.shiira.browser.browser.ThumbnailStore.hasMeaningfulContent(scaled)
                        ) {
                            onCaptured(scaled)
                        }
                    }
                },
                { _ -> }
            )
        }
    }

    /** The visible part of a tab's page at full size, or null if it is not on screen. */
    fun capturePage(tabId: String, onCaptured: (Bitmap?) -> Unit) {
        val managed = managedSessions[tabId]?.takeIf { !it.isDestroyed && it.session.isOpen }
        val view = managed?.attachedView?.takeIf { it.width > 0 && it.height > 0 }
        if (view == null) {
            onCaptured(null)
            return
        }
        runCatching {
            view.capturePixels().accept(
                { bitmap -> onCaptured(bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 && managedSessions[tabId] === managed }) },
                { _ -> onCaptured(null) }
            )
        }.onFailure { onCaptured(null) }
    }

    fun destroy(tabId: String, preserveState: Boolean = false) {
        cancelPendingPriorityDrop(tabId)
        bypassExternalAppPrompts.remove(tabId)
        bypassUserscriptPrompts.remove(tabId)
        if (GeckoContextMenuBridge.fullscreenTabId.value == tabId) {
            GeckoContextMenuBridge.setFullscreen(tabId, false)
        }
        GeckoContextMenuBridge.clearPendingPermissionsForTab(tabId)
        EngineCookieSyncBridge.clearTabMapping(tabId)
        ArcPageBridge.forget(tabId)
        GeckoMediaSessionController.clearIfMatches(tabId)
        GeckoMediaSessionController.forgetMute(tabId)
        var serializedToPersist: String? = null
        synchronized(lock) {
            val managed = managedSessions.remove(tabId)
            if (preserveState && managed != null && !managed.isIncognito) {
                val saved = managed.lastSavedSessionState
                if (saved != null) {
                    if (pendingSessionStates.size >= MAX_PENDING_SESSION_STATES &&
                        !pendingSessionStates.containsKey(tabId)
                    ) {
                        val oldestKey = pendingSessionStates.keys.firstOrNull { it != tabId }
                        if (oldestKey != null) pendingSessionStates.remove(oldestKey)
                    }
                    pendingSessionStates[tabId] = saved
                    val serializedState = serializeSessionState(saved)
                    serializedToPersist = serializedState
                    if (serializedState != null) {
                        if (pendingSerializedStates.size >= MAX_PENDING_SERIALIZED_STATES &&
                            !pendingSerializedStates.containsKey(tabId)
                        ) {
                            val oldestSerializedKey = pendingSerializedStates.keys.firstOrNull { it != tabId }
                            if (oldestSerializedKey != null) pendingSerializedStates.remove(oldestSerializedKey)
                        }
                        pendingSerializedStates[tabId] = serializedState
                    }
                }
            } else {
                pendingSessionStates.remove(tabId)
                pendingSerializedStates.remove(tabId)
            }
            managed?.let { target ->
                target.isDestroyed = true
                GeckoPromptBridge.dismissPromptsForSession(target.session)
                ExtensionActionController.detachSessionDelegates(tabId, target.session)
                val view = target.attachedView
                target.attachedView = null
                if (view != null && view.session === target.session) {
                    runCatching { view.releaseSession() }
                }
                if (target.session.isOpen) {
                    runCatching { target.session.setActive(false) }
                }
                runCatching { target.session.close() }
                    .onFailure { Log.w(TAG, "Error closing GeckoSession for tab=$tabId", it) }
                Log.i(TAG, "Destroyed GeckoSession for tab=$tabId (preserveState=$preserveState)")
            }
        }
        serializedToPersist?.let { raw ->
            callbacks?.onSessionStatePersisted(tabId, raw)
        }
    }

    fun destroyIncognitoSessions() {
        val incognitoIds = managedSessions.values.filter { it.isIncognito }.map { it.tabId }
        incognitoIds.forEach { destroy(it) }
        runCatching { com.skonester.shiira.browser.browser.WebNotificationManager.clearPrivateNotifications() }
    }

    fun destroyAll() {
        cancelPendingPauseGrace()
        pendingPriorityDropRunnables.keys.toList().forEach { cancelPendingPriorityDrop(it) }
        bypassExternalAppPrompts.clear()
        bypassUserscriptPrompts.clear()
        GeckoMediaSessionController.clearAll()
        runCatching { com.skonester.shiira.browser.browser.WebNotificationManager.clearPrivateNotifications() }
        pendingSessionStates.clear()
        pendingSerializedStates.clear()
        synchronized(lock) {
            val allIds = managedSessions.keys.toList()
            allIds.forEach { destroy(it) }
        }
    }
}
