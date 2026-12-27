package com.skonester.shiira.browser.browser

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserProfileStore
import com.skonester.shiira.browser.data.BrowserSettings
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Automatic "Clear Data on Exit" engine (Chromium/Firefox-style, zero manual Quit button).
 *
 * Uses a multi-layer durable guarantee so selected browsing data is always cleared across every
 * Android exit path (Android 8 through Android 16) on pure Mozilla GeckoView:
 * 1. Root Back-press exit on Android 12+ (`BrowserApp` BackHandler -> [performExitCleanupAndThen]
 *    -> `finishAndRemoveTask()`), because Android 12+ otherwise moves the root task to back without
 *    calling `onDestroy()`.
 * 2. Recents swipe-away (`ExitCleanupService.onTaskRemoved` -> [performExitCleanupFromTaskRemoved]).
 * 3. Normal Activity finish (`MainActivity.onDestroy` when `isFinishing && !isChangingConfigurations`).
 * 4. Cold-start & warm-relaunch durable recovery (`ShiiraApplication.onCreate` ->
 *    [runColdStartCleanupIfNeeded] and `MainActivity.onCreate` -> [runActivityLaunchCleanupIfNeeded]):
 *    uses synchronously `.commit()`-ed per-category pending flags so even if Android SIGKILLs the
 *    process mid-exit or in background, every selected store (Room history/tabs, ProfileStore tabs &
 *    cookies, tab thumbnails, and GeckoView cookies/site data/cache) is wiped BEFORE saved tabs
 *    restore or any page loads.
 */
object ExitDataCleaner {

    private const val TAG = "ExitDataCleaner"
    private const val PREFS_NAME = "shiira_boot_cache"

    private const val KEY_ENABLED = "clear_data_on_exit_enabled"
    private const val KEY_HISTORY = "clear_on_exit_history"
    private const val KEY_COOKIES = "clear_on_exit_cookies"
    private const val KEY_CACHE = "clear_on_exit_cache"
    private const val KEY_TABS = "clear_on_exit_tabs"

    private const val KEY_SESSION_DIRTY = "exit_session_dirty"
    private const val KEY_PENDING_HISTORY = "exit_pending_history"
    private const val KEY_PENDING_TABS = "exit_pending_tabs"
    private const val KEY_PENDING_GECKO_COOKIES = "exit_pending_gecko_cookies"
    private const val KEY_PENDING_GECKO_CACHE = "exit_pending_gecko_cache"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val cleanupInFlight = AtomicBoolean(false)
    private val exiting = AtomicBoolean(false)
    private val hasActiveForegroundSession = AtomicBoolean(false)

    @Volatile
    private var liveInMemoryClearRef: WeakReference<(Boolean, Boolean) -> Unit>? = null

    @Volatile
    private var lastColdStartResult: ExitCleanupResult? = null

    /** True while exit teardown is in progress so in-flight coroutines cannot write stale data back. */
    val isExiting: Boolean
        get() = exiting.get()

    data class ExitCleanupResult(
        val ran: Boolean = false,
        val clearedHistory: Boolean = false,
        val clearedCookies: Boolean = false,
        val clearedCache: Boolean = false,
        val clearedTabs: Boolean = false
    )

    private data class ExitPolicy(
        val enabled: Boolean,
        val history: Boolean,
        val cookies: Boolean,
        val cache: Boolean,
        val tabs: Boolean
    ) {
        val hasAnyTarget: Boolean get() = history || cookies || cache || tabs
    }

    private fun readPolicy(context: Context): ExitPolicy {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return ExitPolicy(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            history = prefs.getBoolean(KEY_HISTORY, true),
            cookies = prefs.getBoolean(KEY_COOKIES, true),
            cache = prefs.getBoolean(KEY_CACHE, true),
            tabs = prefs.getBoolean(KEY_TABS, false)
        )
    }

    fun isClearOnExitEnabled(context: Context): Boolean = readPolicy(context).enabled

    /** Registers the live ViewModel's in-memory reset callback so `onTaskRemoved` also clears RAM state. */
    fun registerLiveInMemoryClear(callback: (clearHistory: Boolean, clearTabs: Boolean) -> Unit) {
        liveInMemoryClearRef = WeakReference(callback)
    }

    /**
     * Synchronously mirrors [BrowserSettings] into the boot cache and arms or disarms
     * [ExitCleanupService] immediately when the user toggles settings.
     */
    fun syncWithSettings(context: Context, settings: BrowserSettings) {
        val appCtx = context.applicationContext
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, settings.clearDataOnExitEnabled)
                .putBoolean(KEY_HISTORY, settings.clearOnExitHistory)
                .putBoolean(KEY_COOKIES, settings.clearOnExitCookies)
                .putBoolean(KEY_CACHE, settings.clearOnExitCache)
                .putBoolean(KEY_TABS, settings.clearOnExitTabs)
                .commit()
        }
        if (settings.clearDataOnExitEnabled) {
            markSessionActive(appCtx)
        } else {
            exiting.set(false)
            runCatching {
                appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SESSION_DIRTY, false)
                    .putBoolean(KEY_PENDING_HISTORY, false)
                    .putBoolean(KEY_PENDING_TABS, false)
                    .putBoolean(KEY_PENDING_GECKO_COOKIES, false)
                    .putBoolean(KEY_PENDING_GECKO_CACHE, false)
                    .commit()
                appCtx.stopService(Intent(appCtx, ExitCleanupService::class.java))
            }
        }
    }

    /**
     * Marks the foreground browsing session as active and arms [ExitCleanupService] so swiping
     * the app away from Recents triggers immediate cleanup.
     */
    fun markSessionActive(context: Context) {
        val appCtx = context.applicationContext
        exiting.set(false)
        hasActiveForegroundSession.set(true)
        if (!isClearOnExitEnabled(appCtx)) return
        runCatching {
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_SESSION_DIRTY, true)
                .commit()
            appCtx.startService(Intent(appCtx, ExitCleanupService::class.java))
        }.onFailure { err ->
            Log.w(TAG, "Unable to arm ExitCleanupService (startup recovery guard remains active)", err)
        }
    }

    /**
     * Clears the live foreground-activity marker when `MainActivity` stops (not for configuration
     * changes). Returning directly to the existing activity via Recents keeps RAM state intact,
     * whereas if the OS kills the background service/activity and the user later launches a fresh
     * activity (`isFreshLaunch == true`) in a warm process, startup cleanup will run reliably.
     */
    fun markSessionBackgrounded() {
        hasActiveForegroundSession.set(false)
    }

    /**
     * Runs once at the very start of `ShiiraApplication.onCreate()` BEFORE `MainActivity`,
     * `BrowserViewModel`, or `GeckoRuntime` exist.
     */
    fun runColdStartCleanupIfNeeded(context: Context): ExitCleanupResult {
        val appCtx = context.applicationContext
        val result = executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
        lastColdStartResult = result
        return result
    }

    /**
     * Runs in `MainActivity.onCreate()` BEFORE saved tabs or GeckoView states are restored.
     * - On cold process launch, returns (and supplements if needed) the result from
     *   [runColdStartCleanupIfNeeded].
     * - On warm-process fresh task launch (`isFreshLaunch == true`, i.e., `savedInstanceState == null`
     *   after `onTaskRemoved` or Back-exit), completes any remaining pending cleanup without ever
     *   triggering during screen rotation (`savedInstanceState != null`).
     */
    fun runActivityLaunchCleanupIfNeeded(
        context: Context,
        isFreshLaunch: Boolean
    ): ExitCleanupResult {
        val appCtx = context.applicationContext
        val cold = lastColdStartResult
        if (cold != null) {
            lastColdStartResult = null
            if (cold.ran) {
                return cold
            }
        }
        val shouldTreatDirtyAsExit = isFreshLaunch && !hasActiveForegroundSession.get()
        return executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = shouldTreatDirtyAsExit,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
    }

    /**
     * Entry point used by `BrowserViewModel.init` to ensure no pending history/tab clear remains
     * before restoring tabs.
     */
    fun runStartupRecoveryCleanupIfNeeded(context: Context): ExitCleanupResult {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!hasAnyPendingFlags(prefs)) {
            return ExitCleanupResult()
        }
        return executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = false,
            isStartupRecovery = true,
            onInMemoryClear = null,
            onAsyncDone = null
        )
    }

    /**
     * Runs full exit cleanup when the user presses Back from the root screen to exit (especially
     * on Android 12+ where system root Back otherwise only moves the task to background).
     * Awaits GeckoView async clears non-blockingly up to 650ms, then invokes [onComplete]
     * so the caller can `finishAndRemoveTask()`.
     */
    fun performExitCleanupAndThen(
        context: Context,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)? = null,
        onComplete: () -> Unit
    ) {
        val appCtx = context.applicationContext
        exiting.set(true)
        hasActiveForegroundSession.set(false)
        val doneOnce = AtomicBoolean(false)
        val finishNow = {
            if (doneOnce.compareAndSet(false, true)) {
                runCatching {
                    appCtx.stopService(Intent(appCtx, ExitCleanupService::class.java))
                }
                mainHandler.post { onComplete() }
            }
        }
        mainHandler.postDelayed(finishNow, 1_500L)
        executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = false,
            onInMemoryClear = onInMemoryClear,
            onAsyncDone = finishNow
        )
    }

    /**
     * Runs full exit cleanup from [ExitCleanupService.onTaskRemoved] when the user swipes
     * Shiira away from Android Recents. Synchronous stores are wiped immediately and
     * async stores hold durable pending flags until their callbacks confirm completion.
     */
    fun performExitCleanupFromTaskRemoved(
        context: Context,
        onFinished: () -> Unit
    ) {
        val appCtx = context.applicationContext
        exiting.set(true)
        hasActiveForegroundSession.set(false)
        val doneOnce = AtomicBoolean(false)
        val finishNow = {
            if (doneOnce.compareAndSet(false, true)) {
                mainHandler.post { onFinished() }
            }
        }
        mainHandler.postDelayed(finishNow, 1_500L)
        executePendingOrDirtyCleanup(
            context = appCtx,
            treatDirtyAsExit = true,
            isStartupRecovery = false,
            onInMemoryClear = liveInMemoryClearRef?.get(),
            onAsyncDone = finishNow
        )
    }

    /**
     * Synchronous exit cleanup entry point for `MainActivity.onDestroy()` when finishing normally.
     */
    fun performExitCleanupBlocking(
        context: Context,
        isStartupRecovery: Boolean = false,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)? = null
    ): ExitCleanupResult {
        if (!isStartupRecovery) {
            exiting.set(true)
            hasActiveForegroundSession.set(false)
        }
        return executePendingOrDirtyCleanup(
            context = context.applicationContext,
            treatDirtyAsExit = true,
            isStartupRecovery = isStartupRecovery,
            onInMemoryClear = onInMemoryClear ?: liveInMemoryClearRef?.get(),
            onAsyncDone = null
        )
    }

    private fun hasAnyPendingFlags(prefs: android.content.SharedPreferences): Boolean {
        return prefs.getBoolean(KEY_PENDING_HISTORY, false) ||
            prefs.getBoolean(KEY_PENDING_TABS, false) ||
            prefs.getBoolean(KEY_PENDING_GECKO_COOKIES, false) ||
            prefs.getBoolean(KEY_PENDING_GECKO_CACHE, false)
    }

    private fun executePendingOrDirtyCleanup(
        context: Context,
        treatDirtyAsExit: Boolean,
        isStartupRecovery: Boolean,
        onInMemoryClear: ((clearHistory: Boolean, clearTabs: Boolean) -> Unit)?,
        onAsyncDone: (() -> Unit)?
    ): ExitCleanupResult {
        val appCtx = context.applicationContext
        val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val policy = readPolicy(appCtx)

        val wasDirty = prefs.getBoolean(KEY_SESSION_DIRTY, false)
        val includeSessionTargets = treatDirtyAsExit && policy.enabled && wasDirty && policy.hasAnyTarget

        val doHistory = (includeSessionTargets && policy.history) || prefs.getBoolean(KEY_PENDING_HISTORY, false)
        val doTabs = (includeSessionTargets && policy.tabs) || prefs.getBoolean(KEY_PENDING_TABS, false)
        val doGeckoCookies = (includeSessionTargets && policy.cookies) || prefs.getBoolean(KEY_PENDING_GECKO_COOKIES, false)
        val doGeckoCache = (includeSessionTargets && policy.cache) || prefs.getBoolean(KEY_PENDING_GECKO_CACHE, false)

        val anythingToDo = doHistory || doTabs || doGeckoCookies || doGeckoCache
        if (!anythingToDo) {
            if (includeSessionTargets || (!policy.enabled && wasDirty)) {
                prefs.edit().putBoolean(KEY_SESSION_DIRTY, false).commit()
            }
            onAsyncDone?.invoke()
            return ExitCleanupResult()
        }

        if (!cleanupInFlight.compareAndSet(false, true)) {
            onAsyncDone?.invoke()
            return ExitCleanupResult()
        }

        try {
            // Persist exact per-category pending flags FIRST and clear session_dirty atomically so
            // even an immediate OS SIGKILL mid-cleanup leaves durable instructions for next boot.
            prefs.edit()
                .putBoolean(KEY_PENDING_HISTORY, doHistory)
                .putBoolean(KEY_PENDING_TABS, doTabs)
                .putBoolean(KEY_PENDING_GECKO_COOKIES, doGeckoCookies)
                .putBoolean(KEY_PENDING_GECKO_CACHE, doGeckoCache)
                .putBoolean(KEY_SESSION_DIRTY, false)
                .commit()

            // 1. Synchronous Room + ProfileStore + ThumbnailStore wipes (History & Open Tabs).
            if (doHistory || doTabs) {
                if (doTabs) {
                    BrowserProfileStore.clearAllSavedTabsSync(appCtx)
                    ThumbnailStore.clearAllSync(appCtx)
                }
                if (doHistory) {
                    runCatching { com.skonester.shiira.browser.arc.ArcStore.clearArchiveInEveryProfile(appCtx) }
                }
                val roomOk = runCatching {
                    runBlocking(Dispatchers.IO) {
                        withTimeoutOrNull(2_500L) {
                            val dao = BrowserDatabase.getInstance(appCtx).browserDao()
                            if (doHistory) {
                                dao.clearAllHistoryEveryProfile()
                            }
                            if (doTabs) {
                                dao.clearAllSavedTabsEveryProfile()
                            }
                            true
                        } ?: false
                    }
                }.getOrDefault(false)
                if (roomOk) {
                    prefs.edit()
                        .putBoolean(KEY_PENDING_HISTORY, false)
                        .putBoolean(KEY_PENDING_TABS, false)
                        .commit()
                }
            }

            // 2. Synchronous encrypted per-profile cookie snapshots wipe.
            if (doGeckoCookies) {
                BrowserProfileStore.clearAllSavedCookiesSync(appCtx)
            }

            // 3. Live in-memory ViewModel & GeckoSessionRegistry teardown.
            // Close live GeckoSessions when clearing tabs, cookies, or cache so open content
            // processes cannot flush stale cookies/storage back to disk (saved tab URLs stay
            // intact in Room/ProfileStore whenever doTabs == false).
            if (!isStartupRecovery) {
                val liveClear = onInMemoryClear ?: liveInMemoryClearRef?.get()
                runOnMainSyncOrPost {
                    runCatching { liveClear?.invoke(doHistory, doTabs) }
                    if (doTabs || doGeckoCookies || doGeckoCache) {
                        runCatching {
                            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.destroyAll()
                        }
                    }
                }
            }

            // 4. Clean up temporary print/render cache artifacts when cache clear is enabled.
            if (doGeckoCache) {
                runCatching {
                    val tempPrintCache = File(appCtx.cacheDir, "gecko_print")
                    if (tempPrintCache.exists()) {
                        tempPrintCache.deleteRecursively()
                    }
                }
            }

            // 5. Async GeckoView cookies/site data/cache clears.
            val pendingAsyncCount = AtomicInteger(0)
            val notifyOneAsyncFinished = {
                if (pendingAsyncCount.decrementAndGet() <= 0) {
                    onAsyncDone?.invoke()
                }
            }

            val geckoInitialized = if (doGeckoCookies || doGeckoCache) {
                runCatching {
                    com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.isInitialized
                }.getOrDefault(false)
            } else {
                false
            }
            val needGeckoRuntimeAsyncNow = (doGeckoCookies || doGeckoCache) && geckoInitialized

            var totalAsync = 0
            if (needGeckoRuntimeAsyncNow) totalAsync++
            pendingAsyncCount.set(totalAsync)

            if (doGeckoCookies || doGeckoCache) {
                val clearGeckoPendingFlags = {
                    prefs.edit()
                        .putBoolean(KEY_PENDING_GECKO_COOKIES, false)
                        .putBoolean(KEY_PENDING_GECKO_CACHE, false)
                        .commit()
                }
                if (geckoInitialized) {
                    runCatching {
                        com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = doGeckoCookies,
                            clearCache = doGeckoCache,
                            clearSiteData = doGeckoCookies,
                            deferCallbackUntilApplied = false,
                            onTimeoutWithoutConfirm = { notifyOneAsyncFinished() }
                        ) {
                            clearGeckoPendingFlags()
                            notifyOneAsyncFinished()
                        }
                    }.onFailure { err ->
                        Log.w(TAG, "GeckoView clearBrowsingData failed on exit", err)
                        notifyOneAsyncFinished()
                    }
                } else {
                    // GeckoRuntime is not running yet; keep KEY_PENDING_GECKO_* = true on disk and
                    // register a deferred clear on GeckoRuntimeProvider that clears the durable
                    // flags ONLY once GeckoRuntime.create() actually completes storageController.clearData().
                    runCatching {
                        com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.clearBrowsingData(
                            clearCookies = doGeckoCookies,
                            clearCache = doGeckoCache,
                            clearSiteData = doGeckoCookies,
                            deferCallbackUntilApplied = true
                        ) {
                            clearGeckoPendingFlags()
                        }
                    }
                }
            }

            if (totalAsync == 0) {
                onAsyncDone?.invoke()
            }

            return ExitCleanupResult(
                ran = true,
                clearedHistory = doHistory,
                clearedCookies = doGeckoCookies,
                clearedCache = doGeckoCache,
                clearedTabs = doTabs
            )
        } finally {
            cleanupInFlight.set(false)
        }
    }

    private fun runOnMainSyncOrPost(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }
}
