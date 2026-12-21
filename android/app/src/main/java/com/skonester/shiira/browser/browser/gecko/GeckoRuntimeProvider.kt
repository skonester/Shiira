package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.content.res.Configuration
import android.util.Log
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.GeckoEtpLevel
import com.skonester.shiira.browser.data.ThirdPartyCookiePolicy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.StorageController

/**
 * Isolated, thread-safe lazy singleton provider for Mozilla [GeckoRuntime].
 *
 * - Safe failure handling: logs any initialization error and returns `null` cleanly.
 */
object GeckoRuntimeProvider {

    private const val TAG = "GeckoRuntimeProvider"

    enum class RuntimeStatus {
        UNINITIALIZED,
        INITIALIZING,
        READY,
        FAILED
    }

    @Volatile
    private var instance: GeckoRuntime? = null
    private val lock = Any()

    @Volatile
    private var pendingClearFlags: Long = 0L

    @Volatile
    private var activeClearInFlight: Boolean = false

    private val clearGateLock = Any()
    private val pendingContextClears = mutableSetOf<String>()
    private val clearWaiters = mutableListOf<() -> Unit>()
    private val deferredClearCallbacks = mutableListOf<() -> Unit>()
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

    @Volatile
    private var isIncognitoModeActive: Boolean = false

    @Volatile
    private var lastKnownSystemDark: Boolean? = null

    @Volatile
    private var lastAppliedSettings: BrowserSettings? = null

    @Volatile
    private var lastRuntimeSyncKey: Pair<BrowserSettings, Boolean?>? = null

    @Volatile
    private var lastSyncCookieKey: String = ""

    private val _status = MutableStateFlow(RuntimeStatus.UNINITIALIZED)
    val status: StateFlow<RuntimeStatus> = _status.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    /** True if the shared [GeckoRuntime] is currently initialized in memory. */
    val isInitialized: Boolean
        get() = instance != null

    /** Returns the existing [GeckoRuntime] if already initialized, without triggering creation. */
    val currentOrNull: GeckoRuntime?
        get() = instance

    private const val CLEAR_GATE_FALLBACK_TIMEOUT_MS = 8_000L

    /**
     * Runs [action] immediately if no GeckoView storage clear is in flight; otherwise queues it
     * on the main looper to run as soon as the in-flight clear completes (bounded by an 8s guard).
     */
    fun whenClearComplete(action: () -> Unit) {
        val runNow = synchronized(clearGateLock) {
            if (!activeClearInFlight) {
                true
            } else {
                clearWaiters.add(action)
                false
            }
        }
        if (runNow) {
            action()
        }
    }

    private fun releaseClearGate() {
        val waiters: List<() -> Unit>
        synchronized(clearGateLock) {
            activeClearInFlight = false
            waiters = clearWaiters.toList()
            clearWaiters.clear()
        }
        if (waiters.isNotEmpty()) {
            mainHandler.post {
                waiters.forEach { w -> runCatching { w() } }
            }
        }
    }

    /**
     * Returns the shared [GeckoRuntime] singleton, creating it on first request.
     * Applies initial [BrowserSettings] if provided. Returns `null` if native initialization fails.
     */
    fun get(context: Context, settings: BrowserSettings? = null): GeckoRuntime? {
        val detectedDark = GeckoSessionSettingsMapper.isSystemInDarkMode(context)
        val systemDark = lastKnownSystemDark ?: detectedDark
        lastKnownSystemDark = systemDark
        instance?.let { existing ->
            if (settings != null) {
                lastAppliedSettings = settings
                applySettingsToRuntime(existing, settings, isSystemDark = systemDark)
            }
            return existing
        }
        synchronized(lock) {
            instance?.let { existing ->
                if (settings != null) {
                    lastAppliedSettings = settings
                    applySettingsToRuntime(existing, settings, isSystemDark = systemDark)
                }
                return existing
            }
            _status.value = RuntimeStatus.INITIALIZING
            return try {
                val appContext = context.applicationContext
                val effectiveSettings = settings
                    ?: lastAppliedSettings
                    ?: com.skonester.shiira.browser.data.BrowserPreferences(appContext).readFastBootSettings()
                lastAppliedSettings = effectiveSettings
                val initialZoomFactor = if (!effectiveSettings.javascriptEnabled) {
                    effectiveSettings.textZoomPercent.coerceIn(50, 200) / 100f
                } else {
                    1.0f
                }
                val runtimeSettingsBuilder = GeckoRuntimeSettings.Builder()
                    .aboutConfigEnabled(
                        effectiveSettings.developerModeUnlocked && effectiveSettings.developerOptionsEnabled
                    )
                    .consoleOutput(false)
                    .extensionsWebAPIEnabled(true)
                    .extensionsProcessEnabled(true)
                    .javaScriptEnabled(effectiveSettings.javascriptEnabled)
                    .webFontsEnabled(true)
                    .automaticFontSizeAdjustment(false)
                    .fontSizeFactor(initialZoomFactor)
                    .forceUserScalableEnabled(effectiveSettings.forceEnableZoom)
                val effectiveColorScheme = GeckoSessionSettingsMapper
                    .resolveEffectivePreferredColorScheme(effectiveSettings, systemDark)
                runtimeSettingsBuilder
                    .allowInsecureConnections(GeckoSessionSettingsMapper.resolveAllowInsecureConnections(effectiveSettings))
                    .preferredColorScheme(effectiveColorScheme)
                    .locales(GeckoSessionSettingsMapper.DEFAULT_LOCALES)
                    .globalPrivacyControlEnabled(GeckoSessionSettingsMapper.resolveGlobalPrivacyControl(effectiveSettings))

                // Seed the dark-mode bridge before GeckoRuntime/extension bind so first paint never
                // starts with stale light-mode defaults.
                EngineCookieSyncBridge.updateDarkModeState(
                    isDark = GeckoSessionSettingsMapper.isWebsiteDarkModeActive(effectiveSettings, systemDark),
                    forceDark = effectiveSettings.forceDarkWebsites
                )
                runCatching {
                    PasskeyVaultBridge.init(appContext, effectiveSettings.builtInPasskeysEnabled)
                }.onFailure { t ->
                    Log.w(TAG, "Failed to pre-seed PasskeyVaultBridge", t)
                }

                val runtime = GeckoRuntime.create(appContext, runtimeSettingsBuilder.build())
                runCatching {
                    val syncedConfig = Configuration(context.resources.configuration).apply {
                        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                            if (systemDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                    }
                    runtime.configurationChanged(syncedConfig)
                }
                val deferredFlags: Long
                val deferredCbs: List<() -> Unit>
                val deferredContextIds: List<String>
                synchronized(clearGateLock) {
                    deferredFlags = pendingClearFlags
                    pendingClearFlags = 0L
                    deferredCbs = deferredClearCallbacks.toList()
                    deferredClearCallbacks.clear()
                    deferredContextIds = pendingContextClears.toList()
                    pendingContextClears.clear()
                    if (deferredFlags != 0L) {
                        activeClearInFlight = true
                    }
                }
                deferredContextIds.forEach { ctxId ->
                    runCatching { runtime.storageController.clearDataForSessionContext(ctxId) }
                        .onFailure { t -> Log.w(TAG, "Deferred clearDataForSessionContext failed for $ctxId", t) }
                }
                applySettingsToRuntime(
                    runtime = runtime,
                    settings = effectiveSettings,
                    bindCookieSync = deferredFlags == 0L,
                    isSystemDark = systemDark
                )
                runCatching {
                    com.skonester.shiira.browser.browser.WebNotificationManager.init(appContext, effectiveSettings)
                    runtime.setWebNotificationDelegate(
                        com.skonester.shiira.browser.browser.WebNotificationManager.delegate
                    )
                }.onFailure { t ->
                    Log.w(TAG, "Failed to bind WebNotificationDelegate", t)
                }
                runCatching {
                    runtime.setActivityDelegate(GeckoActivityDelegateBridge)
                }.onFailure { t ->
                    Log.w(TAG, "Failed to bind GeckoActivityDelegateBridge", t)
                }
                runCatching {
                    PasskeyVaultBridge.init(appContext, effectiveSettings.builtInPasskeysEnabled)
                }.onFailure { t ->
                    Log.w(TAG, "Failed to init PasskeyVaultBridge", t)
                }
                instance = runtime
                _lastError.value = null
                _status.value = RuntimeStatus.READY
                runCatching { ExtensionManager.bind(runtime, appContext) }
                runCatching { UserscriptManager.ensureLoaded(appContext) }

                if (deferredFlags != 0L) {
                    val gateReleased = java.util.concurrent.atomic.AtomicBoolean(false)
                    val callbacksFired = java.util.concurrent.atomic.AtomicBoolean(false)
                    val finishDeferredClear = { confirmedApplied: Boolean ->
                        if (gateReleased.compareAndSet(false, true)) {
                            runCatching { EngineCookieSyncBridge.bind(runtime) }
                            releaseClearGate()
                        }
                        if (confirmedApplied && callbacksFired.compareAndSet(false, true)) {
                            deferredCbs.forEach { cb -> runCatching { cb() } }
                        }
                    }
                    mainHandler.postDelayed({ finishDeferredClear(false) }, CLEAR_GATE_FALLBACK_TIMEOUT_MS)
                    runCatching {
                        runtime.storageController.clearData(deferredFlags).accept(
                            { _ -> finishDeferredClear(true) },
                            { t ->
                                Log.w(TAG, "Deferred GeckoView clearData failed", t)
                                finishDeferredClear(false)
                            }
                        )
                    }.onFailure { t ->
                        Log.w(TAG, "Deferred GeckoView clearData invocation failed", t)
                        finishDeferredClear(false)
                    }
                } else {
                    runCatching { EngineCookieSyncBridge.bind(runtime) }
                }
                Log.i(TAG, "Real Mozilla GeckoRuntime initialized successfully")
                runtime
            } catch (t: Throwable) {
                Log.e(TAG, "GeckoRuntime initialization failed", t)
                _lastError.value = "${t.javaClass.simpleName}: ${t.message ?: "unknown error"}"
                _status.value = RuntimeStatus.FAILED
                releaseClearGate()
                null
            }
        }
    }

    /**
     * Pre-warms [GeckoRuntime] once after initial UI frame renders when onboarding is already
     * complete so the first URL load starts instantly without cold Gecko process startup delay.
     */
    fun prewarmIfNeeded(context: Context, settings: BrowserSettings) {
        if (instance != null || !settings.onboardingCompleted) return
        get(context.applicationContext, settings)
    }

    /**
     * Synchronizes Shiira [BrowserSettings] (ETP level, Total Cookie Protection,
     * JavaScript, remote debugging) with the active [GeckoRuntimeSettings] when initialized.
     */
    fun syncSettingsIfInitialized(settings: BrowserSettings) {
        lastAppliedSettings = settings
        val runtime = instance ?: return
        applySettingsToRuntime(runtime, settings, isSystemDark = lastKnownSystemDark)
    }

    /**
     * Synchronizes explicit website dark-mode preference (`COLOR_SCHEME_DARK` vs `COLOR_SCHEME_LIGHT`),
     * Gecko's system night-mode configuration, and [EngineCookieSyncBridge] state whenever the
     * user changes theme settings or Android toggles system Dark Mode.
     */
    fun syncDarkMode(context: Context, settings: BrowserSettings, isSystemDark: Boolean) {
        lastKnownSystemDark = isSystemDark
        lastAppliedSettings = settings
        val websiteDark = GeckoSessionSettingsMapper.isWebsiteDarkModeActive(settings, isSystemDark)
        EngineCookieSyncBridge.updateDarkModeState(
            isDark = websiteDark,
            forceDark = settings.forceDarkWebsites
        )
        val runtime = instance ?: return
        runCatching {
            val effectiveScheme = GeckoSessionSettingsMapper
                .resolveEffectivePreferredColorScheme(settings, isSystemDark)
            runtime.settings.setPreferredColorScheme(effectiveScheme)
            val syncedConfig = Configuration(context.resources.configuration).apply {
                uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                    if (isSystemDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
            }
            runtime.configurationChanged(syncedConfig)
        }.onFailure { t ->
            Log.w(TAG, "Failed to sync GeckoRuntime dark mode state", t)
        }
    }

    /**
     * Forwards Android configuration changes (including night-mode toggles) to [GeckoRuntime]
     * and re-evaluates effective website `prefers-color-scheme`.
     */
    fun onConfigurationChanged(newConfig: Configuration) {
        val isNight = (newConfig.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        lastKnownSystemDark = isNight
        val effectiveSettings = lastAppliedSettings
        if (effectiveSettings != null) {
            EngineCookieSyncBridge.updateDarkModeState(
                isDark = GeckoSessionSettingsMapper.isWebsiteDarkModeActive(effectiveSettings, isNight),
                forceDark = effectiveSettings.forceDarkWebsites
            )
        }
        val runtime = instance ?: return
        runCatching {
            runtime.configurationChanged(newConfig)
            if (effectiveSettings != null) {
                runtime.settings.setPreferredColorScheme(
                    GeckoSessionSettingsMapper.resolveEffectivePreferredColorScheme(effectiveSettings, isNight)
                )
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to forward configurationChanged to GeckoRuntime", t)
        }
    }

    /**
     * Synchronizes both normal and private-browsing [ContentBlocking.CookieBehavior] settings on the
     * active [GeckoRuntime] so normal tabs retain dFPI/Total Cookie Protection while Incognito tabs
     * enforce [ThirdPartyCookiePolicy.BLOCK_INCOGNITO] independently.
     */
    fun syncCookieBehaviorForActiveTab(settings: BrowserSettings, isIncognitoTab: Boolean) {
        isIncognitoModeActive = isIncognitoTab
        val runtime = instance ?: return
        val normalBehavior = GeckoSessionSettingsMapper.resolveCookieBehavior(settings, isIncognitoTab = false)
        val privateBehavior = GeckoSessionSettingsMapper.resolveCookieBehavior(settings, isIncognitoTab = true)
        val nextKey = "$normalBehavior|$privateBehavior"
        if (lastSyncCookieKey == nextKey) return
        lastSyncCookieKey = nextKey
        runCatching {
            runtime.settings.contentBlocking.setCookieBehavior(normalBehavior)
            runtime.settings.contentBlocking.setCookieBehaviorPrivateMode(privateBehavior)
        }.onFailure { t ->
            Log.w(TAG, "Failed to update GeckoView cookie behavior for incognito=$isIncognitoTab", t)
        }
    }

    /**
     * Clears cookies, caches, and/or site storage inside Mozilla GeckoView's [StorageController].
     * If GeckoRuntime is not yet initialized in this process, records the requested clear flags
     * so they are applied immediately before any page loads or cookie sync runs if Gecko starts later.
     *
     * When [deferCallbackUntilApplied] is true and GeckoRuntime is not yet initialized, [onComplete]
     * is held until `GeckoRuntime.create()` actually completes `storageController.clearData(...)`
     * rather than firing immediately.
     */
    fun clearBrowsingData(
        clearCookies: Boolean,
        clearCache: Boolean,
        clearSiteData: Boolean,
        deferCallbackUntilApplied: Boolean = false,
        onTimeoutWithoutConfirm: (() -> Unit)? = null,
        onComplete: (() -> Unit)? = null
    ) {
        var flags = 0L
        if (clearCookies) {
            flags = flags or StorageController.ClearFlags.COOKIES or StorageController.ClearFlags.AUTH_SESSIONS
        }
        if (clearCache) {
            flags = flags or StorageController.ClearFlags.ALL_CACHES
        }
        if (clearSiteData) {
            flags = flags or StorageController.ClearFlags.SITE_DATA
        }
        if (flags == 0L) {
            onComplete?.invoke()
            return
        }
        val runtime = instance
        if (runtime == null) {
            synchronized(clearGateLock) {
                pendingClearFlags = pendingClearFlags or flags
                if (deferCallbackUntilApplied && onComplete != null) {
                    deferredClearCallbacks.add(onComplete)
                }
            }
            if (!deferCallbackUntilApplied) {
                onComplete?.invoke()
            }
            return
        }
        synchronized(clearGateLock) {
            activeClearInFlight = true
        }
        val gateReleased = java.util.concurrent.atomic.AtomicBoolean(false)
        val callbackFired = java.util.concurrent.atomic.AtomicBoolean(false)
        val finishClear = { confirmedApplied: Boolean ->
            if (gateReleased.compareAndSet(false, true)) {
                releaseClearGate()
            }
            if (confirmedApplied) {
                if (callbackFired.compareAndSet(false, true)) {
                    onComplete?.invoke()
                }
            } else {
                onTimeoutWithoutConfirm?.invoke()
            }
        }
        mainHandler.postDelayed({ finishClear(false) }, CLEAR_GATE_FALLBACK_TIMEOUT_MS)
        runCatching {
            runtime.storageController.clearData(flags).accept(
                { _ -> finishClear(true) },
                { t ->
                    Log.w(TAG, "GeckoView clearData failed", t)
                    finishClear(false)
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "GeckoView clearBrowsingData invocation failed", t)
            finishClear(false)
        }
    }

    /**
     * Clears cookies, site storage, and cache for [host] and its parent registrable domain chain
     * up to eTLD+1 (preserving multi-label public suffixes such as `.co.uk`, `.com.au`, `.co.in`)
     * inside GeckoView so subdomain-scoped or parent-domain site logins do not persist.
     */
    fun clearSiteDataForHost(host: String) {
        val targets = resolveRegistrableDomainTargets(host)
        if (targets.isEmpty()) return
        val runtime = instance ?: return
        val flags = StorageController.ClearFlags.COOKIES or
            StorageController.ClearFlags.SITE_DATA or
            StorageController.ClearFlags.ALL_CACHES
        targets.forEach { targetHost ->
            runCatching {
                runtime.storageController.clearDataFromHost(targetHost, flags)
            }.onFailure { t ->
                Log.w(TAG, "GeckoView clearDataFromHost failed for $targetHost", t)
            }
        }
    }

    internal fun resolveRegistrableDomainTargets(host: String): Set<String> {
        val cleanHost = host.trim().trimEnd('.').lowercase()
        if (cleanHost.isBlank()) return emptySet()
        return buildSet {
            add(cleanHost)
            val withoutWww = cleanHost.removePrefix("www.")
            if (withoutWww.isNotBlank() && withoutWww != cleanHost) {
                add(withoutWww)
            }
            val isIpOrLocal = cleanHost == "localhost" ||
                cleanHost.contains(':') ||
                cleanHost.all { it.isDigit() || it == '.' }
            if (!isIpOrLocal) {
                val labels = cleanHost.split('.').filter { it.isNotBlank() }
                if (labels.size >= 3) {
                    val lastTwo = "${labels[labels.size - 2]}.${labels[labels.size - 1]}"
                    val minLabels = if (lastTwo in MULTI_PART_PUBLIC_SUFFIXES) 3 else 2
                    for (startIndex in 1..(labels.size - minLabels)) {
                        add(labels.subList(startIndex, labels.size).joinToString("."))
                    }
                }
            }
        }
    }

    private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "net.uk",
        "co.in", "net.in", "org.in", "gen.in", "firm.in", "ind.in", "ac.in", "gov.in",
        "com.au", "net.au", "org.au", "edu.au", "gov.au",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "ed.jp", "go.jp",
        "com.br", "net.br", "org.br", "gov.br",
        "co.nz", "org.nz", "net.nz", "ac.nz",
        "co.za", "org.za", "net.za",
        "com.mx", "org.mx", "net.mx",
        "com.cn", "net.cn", "org.cn", "gov.cn",
        "com.tw", "org.tw", "net.tw",
        "com.hk", "org.hk", "net.hk",
        "com.sg", "org.sg", "net.sg",
        "co.kr", "or.kr", "ne.kr",
        "com.tr", "org.tr", "net.tr",
        "com.ar", "org.ar",
        "co.id", "or.id", "web.id",
        "com.my", "net.my", "org.my",
        "com.ph", "net.ph", "org.ph",
        "com.vn", "net.vn", "org.vn",
        "co.th", "or.th", "in.th"
    )

    /**
     * Clears cookies and site storage isolated under [contextId] (used when deleting a
     * non-default browser profile so other profiles' logins remain untouched).
     */
    fun clearDataForSessionContext(contextId: String?) {
        val clean = GeckoSessionSettingsMapper.resolveSessionContextId(contextId, isIncognito = false) ?: return
        val runtime = instance
        if (runtime == null) {
            synchronized(clearGateLock) {
                pendingContextClears.add(clean)
            }
            return
        }
        runCatching {
            runtime.storageController.clearDataForSessionContext(clean)
        }.onFailure { t ->
            Log.w(TAG, "GeckoView clearDataForSessionContext failed for $clean", t)
        }
    }

    private fun applySettingsToRuntime(
        runtime: GeckoRuntime,
        settings: BrowserSettings,
        bindCookieSync: Boolean = true,
        isSystemDark: Boolean? = null
    ) {
        try {
            val resolvedDark = isSystemDark ?: lastKnownSystemDark
            val syncKey = settings to resolvedDark
            if (instance === runtime && lastRuntimeSyncKey == syncKey) {
                if (bindCookieSync && !EngineCookieSyncBridge.isPortConnected) {
                    EngineCookieSyncBridge.bind(runtime)
                }
                return
            }
            lastRuntimeSyncKey = syncKey
            if (resolvedDark != null) {
                EngineCookieSyncBridge.updateDarkModeState(
                    isDark = GeckoSessionSettingsMapper.isWebsiteDarkModeActive(settings, resolvedDark),
                    forceDark = settings.forceDarkWebsites
                )
            }
            PasskeyVaultBridge.setEnabled(settings.builtInPasskeysEnabled)
            GeckoSessionSettingsMapper.applyRuntimeSettings(
                runtime = runtime,
                settings = settings,
                isIncognitoActive = isIncognitoModeActive,
                isSystemDark = resolvedDark
            )
            if (bindCookieSync) {
                EngineCookieSyncBridge.bind(runtime)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to apply settings to GeckoRuntime", t)
        }
    }

    /**
     * Shuts down and clears the held [GeckoRuntime] reference.
     */
    fun shutdown() {
        synchronized(lock) {
            try {
                instance?.shutdown()
            } catch (_: Throwable) {
            }
            instance = null
            lastRuntimeSyncKey = null
            lastSyncCookieKey = ""
            _status.value = RuntimeStatus.UNINITIALIZED
        }
    }
}
