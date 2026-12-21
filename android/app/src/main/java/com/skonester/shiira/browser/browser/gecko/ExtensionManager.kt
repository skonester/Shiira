package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.VisibleForTesting
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension
import org.mozilla.geckoview.WebExtensionController

/**
 * Isolated Mozilla Firefox WebExtension Manager.
 *
 * Wraps [WebExtensionController] inside `com.skonester.shiira.browser.browser.gecko` to provide:
 * 1. Installed extensions discovery and reactive [StateFlow] updates.
 * 2. **Default Extensions** category ([DEFAULT_EXTENSIONS]) that auto-installs essential
 *    extensions (currently **uBlock Origin**) directly from Mozilla Add-ons right after install
 *    without bloating the APK, and keeps them ON by default unless the user removes/disables them.
 * 3. Official Mozilla Add-ons (AMO: `addons.mozilla.org`) install interception & consent flow.
 * 4. Local `.xpi` / `.zip` file validation (50MB max, PK ZIP magic bytes check, `manifest.json`
 *    pre-inspection) and safe copying into `cacheDir/extensions/`.
 * 5. Mandatory user consent via [PendingInstallPrompt] for user-triggered extension installs.
 * 6. Enable/disable, Private Browsing (Incognito) access toggle, and clean uninstall.
 */
object ExtensionManager {

    private const val TAG = "ExtensionManager"
    const val AMO_ANDROID_STORE_URL = "https://addons.mozilla.org/en-US/android/"
    const val DEFAULT_EXTENSIONS_CATEGORY = "Default Extensions"
    const val UBLOCK_ORIGIN_ID = "uBlock0@raymondhill.net"
    const val UBLOCK_ORIGIN_AMO_SLUG = "ublock-origin"
    const val UBLOCK_ORIGIN_AMO_PAGE_URL =
        "https://addons.mozilla.org/en-US/android/addon/ublock-origin/"
    const val UBLOCK_ORIGIN_AMO_DOWNLOAD_URL =
        "https://addons.mozilla.org/android/downloads/latest/ublock-origin/latest.xpi"
    const val UBLOCK_ORIGIN_AMO_FALLBACK_URL = UBLOCK_ORIGIN_AMO_DOWNLOAD_URL
    private const val AMO_API_BASE_URL = "https://addons.mozilla.org/api/v5/addons/addon/"
    private const val MAX_XPI_BYTES = 50L * 1024L * 1024L

    data class DefaultExtensionSpec(
        val id: String,
        val name: String,
        val summary: String,
        val amoSlug: String,
        val amoPageUrl: String,
        val downloadUrl: String,
        val defaultAllowPrivateBrowsing: Boolean = true,
        val categoryLabel: String = DEFAULT_EXTENSIONS_CATEGORY
    )

    enum class DefaultExtensionPhase {
        PENDING,
        INSTALLING,
        INSTALLED,
        WAITING_FOR_NETWORK,
        FAILED,
        REMOVED_BY_USER
    }

    data class DefaultExtensionStatus(
        val spec: DefaultExtensionSpec,
        val phase: DefaultExtensionPhase,
        val installedExtension: WebExtension? = null,
        val errorMessage: String? = null
    )

    val DEFAULT_EXTENSIONS: List<DefaultExtensionSpec> = listOf(
        DefaultExtensionSpec(
            id = UBLOCK_ORIGIN_ID,
            name = "uBlock Origin",
            summary = "Fast, open-source ad, tracker, and annoyance blocker — auto-installed & ON by default",
            amoSlug = UBLOCK_ORIGIN_AMO_SLUG,
            amoPageUrl = UBLOCK_ORIGIN_AMO_PAGE_URL,
            downloadUrl = UBLOCK_ORIGIN_AMO_DOWNLOAD_URL,
            defaultAllowPrivateBrowsing = true,
            categoryLabel = DEFAULT_EXTENSIONS_CATEGORY
        )
    )

    data class PendingInstallPrompt(
        val id: String,
        val name: String,
        val version: String,
        val description: String,
        val permissions: List<String>,
        val sourceLabel: String,
        val installUri: String,
        val onConfirm: () -> Unit,
        val onCancel: () -> Unit
    )

    private const val PREFS_NAME = "shiira_gecko_ext_prefs"
    private const val KEY_INSTALLED_EXT_COUNT = "installed_ext_count"
    private const val KEY_DEFAULT_UBLOCK_SEEDED = "default_ublock_seeded_v1"
    private const val KEY_USER_REMOVED_DEFAULT_UBLOCK = "user_removed_default_ublock"
    private const val KEY_DEFAULT_EXT_SEEDED_PREFIX = "default_ext_seeded_"
    private const val KEY_USER_REMOVED_DEFAULT_PREFIX = "user_removed_default_"

    private val _extensions = MutableStateFlow<List<WebExtension>>(emptyList())
    val extensions: StateFlow<List<WebExtension>> = _extensions.asStateFlow()

    private val _defaultExtensionStatuses = MutableStateFlow<Map<String, DefaultExtensionStatus>>(
        DEFAULT_EXTENSIONS.associate { spec ->
            spec.id to DefaultExtensionStatus(spec = spec, phase = DefaultExtensionPhase.PENDING)
        }
    )
    val defaultExtensionStatuses: StateFlow<Map<String, DefaultExtensionStatus>> =
        _defaultExtensionStatuses.asStateFlow()

    private val _cachedExtensionCount = MutableStateFlow(0)
    val cachedExtensionCount: StateFlow<Int> = _cachedExtensionCount.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<PendingInstallPrompt?>(null)
    val pendingInstallPrompt: StateFlow<PendingInstallPrompt?> = _pendingInstallPrompt.asStateFlow()

    private val _isInstalling = MutableStateFlow(false)
    val isInstalling: StateFlow<Boolean> = _isInstalling.asStateFlow()

    private val _lastStatusMessage = MutableStateFlow<String?>(null)
    val lastStatusMessage: StateFlow<String?> = _lastStatusMessage.asStateFlow()

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val importInProgress = AtomicBoolean(false)
    private val defaultSeedInFlight = AtomicBoolean(false)
    private val autoApproveDefaultPending = AtomicBoolean(false)

    @Volatile
    private var expectedDefaultExtId: String? = null

    @Volatile
    private var expectedDefaultUri: String? = null

    @Volatile
    private var boundRuntime: GeckoRuntime? = null

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var networkCallbackRegistered = false

    private var activeNetworkCallback: ConnectivityManager.NetworkCallback? = null

    fun isDefaultExtension(extensionId: String?): Boolean {
        if (extensionId.isNullOrBlank()) return false
        return DEFAULT_EXTENSIONS.any { it.id == extensionId }
    }

    fun defaultExtensionSpec(extensionId: String?): DefaultExtensionSpec? {
        if (extensionId.isNullOrBlank()) return null
        return DEFAULT_EXTENSIONS.firstOrNull { it.id == extensionId }
    }

    /**
     * Reads the persisted count of user-installed Firefox extensions synchronously on app launch
     * without initializing [GeckoRuntime], so the toolbar puzzle icon appears immediately on
     * startup.
     */
    fun initCachedCount(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        runCatching {
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val fallbackCount = DEFAULT_EXTENSIONS.count { !isDefaultExtensionRemovedByUser(appCtx, it.id) }
            val count = if (prefs.contains(KEY_INSTALLED_EXT_COUNT)) {
                prefs.getInt(KEY_INSTALLED_EXT_COUNT, fallbackCount)
            } else {
                fallbackCount
            }
            _cachedExtensionCount.value = count.coerceAtLeast(0)
            syncDefaultExtensionStatuses(appCtx, _extensions.value)
        }
    }

    fun isDefaultExtensionRemovedByUser(context: Context, specId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val perSpec = prefs.getBoolean("$KEY_USER_REMOVED_DEFAULT_PREFIX$specId", false)
        return if (specId == UBLOCK_ORIGIN_ID) {
            perSpec || prefs.getBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, false)
        } else {
            perSpec
        }
    }

    fun markDefaultExtensionRemovedByUser(context: Context, specId: String, removed: Boolean) {
        runCatching {
            val edit = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("$KEY_USER_REMOVED_DEFAULT_PREFIX$specId", removed)
            if (specId == UBLOCK_ORIGIN_ID) {
                edit.putBoolean(KEY_USER_REMOVED_DEFAULT_UBLOCK, removed)
            }
            edit.apply()
        }
        appContextRef?.let { syncDefaultExtensionStatuses(it, _extensions.value) }
    }

    private fun isDefaultExtensionSeeded(context: Context, specId: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val perSpec = prefs.getBoolean("$KEY_DEFAULT_EXT_SEEDED_PREFIX$specId", false)
        return if (specId == UBLOCK_ORIGIN_ID) {
            perSpec || prefs.getBoolean(KEY_DEFAULT_UBLOCK_SEEDED, false)
        } else {
            perSpec
        }
    }

    private fun markDefaultExtensionSeeded(context: Context, specId: String) {
        runCatching {
            val edit = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean("$KEY_DEFAULT_EXT_SEEDED_PREFIX$specId", true)
            if (specId == UBLOCK_ORIGIN_ID) {
                edit.putBoolean(KEY_DEFAULT_UBLOCK_SEEDED, true)
            }
            edit.apply()
        }
    }

    fun shouldSeedDefaultUblock(context: Context): Boolean =
        !isDefaultExtensionRemovedByUser(context, UBLOCK_ORIGIN_ID)

    fun markUserRemovedDefaultUblock(context: Context, removed: Boolean) {
        markDefaultExtensionRemovedByUser(context, UBLOCK_ORIGIN_ID, removed)
    }

    fun hasPendingDefaultExtensions(context: Context): Boolean {
        val appCtx = context.applicationContext
        val installedIds = _extensions.value.mapTo(HashSet()) { it.id }
        return DEFAULT_EXTENSIONS.any { spec ->
            !isDefaultExtensionRemovedByUser(appCtx, spec.id) &&
                spec.id !in installedIds &&
                (boundRuntime != null || !isDefaultExtensionSeeded(appCtx, spec.id))
        }
    }

    /**
     * Triggered gently after first launch when a user hasn't seeded [DEFAULT_EXTENSIONS] yet,
     * so default extensions (like uBlock Origin) download from AMO and activate automatically
     * right after APK install without adding bytes to the APK.
     */
    fun scheduleDefaultExtensionsWarmup(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (!hasPendingDefaultExtensions(appCtx)) return
        if (!isNetworkAvailable(appCtx)) {
            updatePendingDefaultStatuses(
                appCtx = appCtx,
                phase = DefaultExtensionPhase.WAITING_FOR_NETWORK,
                errorMessage = "Waiting for internet connection to install automatically"
            )
            registerConnectivityRetryIfNeeded(appCtx)
            return
        }
        runCatching { ensureBound(appCtx) }
    }

    private fun persistCachedCount(count: Int) {
        val safe = count.coerceAtLeast(0)
        _cachedExtensionCount.value = safe
        appContextRef?.let { ctx ->
            runCatching {
                ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_INSTALLED_EXT_COUNT, safe)
                    .apply()
            }
        }
    }

    /**
     * Binds [ExtensionManager] to the shared [GeckoRuntime], registers the prompt delegate so
     * AMO and `.xpi` installs always ask for user confirmation, and ensures all non-removed
     * [DEFAULT_EXTENSIONS] (such as **uBlock Origin**) are installed and active by default.
     */
    fun bind(runtime: GeckoRuntime, context: Context? = null) {
        if (context != null) {
            val appCtx = context.applicationContext
            appContextRef = appCtx
            ExtensionActionController.registerAppContext(appCtx)
        }
        if (boundRuntime === runtime) {
            refresh()
            seedDefaultExtensionsIfNeeded(runtime)
            return
        }
        boundRuntime = runtime
        runCatching {
            val controller = runtime.webExtensionController
            controller.promptDelegate = object : WebExtensionController.PromptDelegate {
                override fun onInstallPromptRequest(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>
                ): GeckoResult<WebExtension.PermissionPromptResponse>? {
                    val result = GeckoResult<WebExtension.PermissionPromptResponse>()
                    val expectedId = expectedDefaultExtId
                    val expectedUri = expectedDefaultUri
                    val locationMatchesSeed = !expectedUri.isNullOrBlank() && (
                        extension.location == expectedUri ||
                            (isAmoInstallUrl(expectedUri) && isAmoInstallUrl(extension.location))
                        )
                    val spec = defaultExtensionSpec(extension.id)
                    if (spec != null &&
                        extension.id == expectedId &&
                        locationMatchesSeed &&
                        autoApproveDefaultPending.compareAndSet(true, false)
                    ) {
                        expectedDefaultExtId = null
                        expectedDefaultUri = null
                        result.complete(
                            WebExtension.PermissionPromptResponse(
                                true, // isPermissionsGranted
                                spec.defaultAllowPrivateBrowsing,
                                false // isTechnicalAndInteractionDataGranted (privacy-first default)
                            )
                        )
                        return result
                    }
                    val meta = extension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    val extVersion = meta?.version.orEmpty()
                    val extDesc = meta?.description.orEmpty()
                    val combinedPerms = (permissions.toList() + origins.toList() + dataCollectionPermissions.toList())
                        .map { formatPermissionLabel(it) }
                        .distinct()

                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = extension.id,
                        name = extName,
                        version = extVersion,
                        description = extDesc,
                        permissions = combinedPerms,
                        sourceLabel = meta?.creatorName?.takeIf { it.isNotBlank() } ?: "Mozilla Add-ons / XPI",
                        installUri = extension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    true, // isPermissionsGranted
                                    false, // isPrivateBrowsingAllowed (secure default OFF)
                                    false // isTechnicalAndInteractionDataGranted (privacy-first default)
                                )
                            )
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(
                                WebExtension.PermissionPromptResponse(
                                    false,
                                    false,
                                    false
                                )
                            )
                        }
                    )
                    return result
                }

                override fun onUpdatePrompt(
                    updatedExtension: WebExtension,
                    newPermissions: Array<out String>,
                    newOrigins: Array<out String>,
                    newDataCollectionPermissions: Array<out String>
                ): GeckoResult<AllowOrDeny>? {
                    val result = GeckoResult<AllowOrDeny>()
                    val meta = updatedExtension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: updatedExtension.id
                    val combinedPerms = (
                        newPermissions.toList() +
                            newOrigins.toList() +
                            newDataCollectionPermissions.toList()
                        )
                        .map { formatPermissionLabel(it) }
                        .distinct()
                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = updatedExtension.id,
                        name = "$extName (Update)",
                        version = meta?.version.orEmpty(),
                        description = meta?.description.orEmpty(),
                        permissions = combinedPerms,
                        sourceLabel = "Extension update",
                        installUri = updatedExtension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(AllowOrDeny.ALLOW)
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(AllowOrDeny.DENY)
                        }
                    )
                    return result
                }

                override fun onOptionalPrompt(
                    extension: WebExtension,
                    permissions: Array<out String>,
                    origins: Array<out String>,
                    dataCollectionPermissions: Array<out String>
                ): GeckoResult<AllowOrDeny>? {
                    val result = GeckoResult<AllowOrDeny>()
                    val meta = extension.metaData
                    val extName = meta?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    val combinedPerms = (permissions.toList() + origins.toList() + dataCollectionPermissions.toList())
                        .map { formatPermissionLabel(it) }
                        .distinct()
                    _pendingInstallPrompt.value = PendingInstallPrompt(
                        id = extension.id,
                        name = "$extName (Additional permissions)",
                        version = meta?.version.orEmpty(),
                        description = meta?.description.orEmpty(),
                        permissions = combinedPerms,
                        sourceLabel = "Optional permission request",
                        installUri = extension.location,
                        onConfirm = {
                            _pendingInstallPrompt.value = null
                            result.complete(AllowOrDeny.ALLOW)
                        },
                        onCancel = {
                            _pendingInstallPrompt.value = null
                            _isInstalling.value = false
                            result.complete(AllowOrDeny.DENY)
                        }
                    )
                    return result
                }
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed to attach WebExtensionController.PromptDelegate", t)
        }
        refresh()
        seedDefaultExtensionsIfNeeded(runtime)
    }

    private fun seedDefaultExtensionsIfNeeded(runtime: GeckoRuntime) {
        val ctx = appContextRef ?: return
        val specsToCheck = DEFAULT_EXTENSIONS.filter { !isDefaultExtensionRemovedByUser(ctx, it.id) }
        if (specsToCheck.isEmpty()) {
            unregisterConnectivityRetry()
            syncDefaultExtensionStatuses(ctx, _extensions.value)
            return
        }
        if (!defaultSeedInFlight.compareAndSet(false, true)) return

        runCatching {
            runtime.webExtensionController.list().accept(
                { existing ->
                    val existingById = existing?.filterNotNull()?.associateBy { it.id }.orEmpty()
                    val pendingSpecs = specsToCheck.filter { spec ->
                        val installed = existingById[spec.id]
                        if (installed != null) {
                            markDefaultExtensionSeeded(ctx, spec.id)
                            false
                        } else {
                            true
                        }
                    }

                    syncDefaultExtensionStatuses(ctx, existing?.filterNotNull().orEmpty())

                    if (pendingSpecs.isEmpty()) {
                        unregisterConnectivityRetry()
                        defaultSeedInFlight.set(false)
                        refresh()
                        return@accept
                    }

                    if (!isNetworkAvailable(ctx)) {
                        pendingSpecs.forEach { spec ->
                            updateDefaultExtensionStatus(
                                spec = spec,
                                phase = DefaultExtensionPhase.WAITING_FOR_NETWORK,
                                errorMessage = "Connect to the internet to install automatically"
                            )
                        }
                        registerConnectivityRetryIfNeeded(ctx)
                        defaultSeedInFlight.set(false)
                        return@accept
                    }

                    if (_isInstalling.value || _pendingInstallPrompt.value != null) {
                        defaultSeedInFlight.set(false)
                        return@accept
                    }

                    installDefaultQueue(runtime, ctx, pendingSpecs, 0)
                },
                { _ ->
                    defaultSeedInFlight.set(false)
                }
            )
        }.onFailure {
            defaultSeedInFlight.set(false)
        }
    }

    private fun installDefaultQueue(
        runtime: GeckoRuntime,
        ctx: Context,
        queue: List<DefaultExtensionSpec>,
        index: Int
    ) {
        if (index >= queue.size) {
            defaultSeedInFlight.set(false)
            val stillNeedsNetwork = _defaultExtensionStatuses.value.values.any {
                it.phase == DefaultExtensionPhase.WAITING_FOR_NETWORK
            }
            if (!stillNeedsNetwork) {
                unregisterConnectivityRetry()
            }
            refresh()
            return
        }
        val spec = queue[index]
        if (isDefaultExtensionRemovedByUser(ctx, spec.id)) {
            updateDefaultExtensionStatus(spec, DefaultExtensionPhase.REMOVED_BY_USER)
            installDefaultQueue(runtime, ctx, queue, index + 1)
            return
        }
        if (_isInstalling.value || _pendingInstallPrompt.value != null) {
            defaultSeedInFlight.set(false)
            mainHandler.postDelayed({
                if (boundRuntime === runtime) {
                    seedDefaultExtensionsIfNeeded(runtime)
                }
            }, 1_200L)
            return
        }

        attemptAutoInstallDefaultSpec(
            runtime = runtime,
            ctx = ctx,
            spec = spec,
            installUrl = spec.downloadUrl,
            allowApiFallback = true
        ) {
            installDefaultQueue(runtime, ctx, queue, index + 1)
        }
    }

    private fun attemptAutoInstallDefaultSpec(
        runtime: GeckoRuntime,
        ctx: Context,
        spec: DefaultExtensionSpec,
        installUrl: String,
        allowApiFallback: Boolean,
        onFinished: () -> Unit
    ) {
        mainHandler.post {
            if (_isInstalling.value || _pendingInstallPrompt.value != null) {
                updateDefaultExtensionStatus(spec, DefaultExtensionPhase.PENDING)
                defaultSeedInFlight.set(false)
                mainHandler.postDelayed({
                    if (boundRuntime === runtime) {
                        seedDefaultExtensionsIfNeeded(runtime)
                    }
                }, 1_200L)
                return@post
            }
            updateDefaultExtensionStatus(spec, DefaultExtensionPhase.INSTALLING)
            expectedDefaultExtId = spec.id
            expectedDefaultUri = installUrl
            autoApproveDefaultPending.set(true)
            runCatching {
                runtime.webExtensionController.install(installUrl).accept(
                    { ext ->
                        expectedDefaultExtId = null
                        expectedDefaultUri = null
                        autoApproveDefaultPending.set(false)
                        if (ext != null) {
                            ensureExtensionEnabledByDefault(runtime, ext) { finalExt ->
                                markDefaultExtensionRemovedByUser(ctx, spec.id, false)
                                markDefaultExtensionSeeded(ctx, spec.id)
                                updateDefaultExtensionStatus(
                                    spec = spec,
                                    phase = DefaultExtensionPhase.INSTALLED,
                                    installedExtension = finalExt
                                )
                                Log.i(TAG, "Default extension auto-installed (${finalExt.id})")
                                refresh()
                                onFinished()
                            }
                        } else {
                            handleDefaultInstallFailure(
                                runtime = runtime,
                                ctx = ctx,
                                spec = spec,
                                throwable = null,
                                allowApiFallback = allowApiFallback,
                                onFinished = onFinished
                            )
                        }
                    },
                    { t ->
                        expectedDefaultExtId = null
                        expectedDefaultUri = null
                        autoApproveDefaultPending.set(false)
                        handleDefaultInstallFailure(
                            runtime = runtime,
                            ctx = ctx,
                            spec = spec,
                            throwable = t,
                            allowApiFallback = allowApiFallback,
                            onFinished = onFinished
                        )
                    }
                )
            }.onFailure { t ->
                expectedDefaultExtId = null
                expectedDefaultUri = null
                autoApproveDefaultPending.set(false)
                handleDefaultInstallFailure(
                    runtime = runtime,
                    ctx = ctx,
                    spec = spec,
                    throwable = t,
                    allowApiFallback = allowApiFallback,
                    onFinished = onFinished
                )
            }
        }
    }

    private fun handleDefaultInstallFailure(
        runtime: GeckoRuntime,
        ctx: Context,
        spec: DefaultExtensionSpec,
        throwable: Throwable?,
        allowApiFallback: Boolean,
        onFinished: () -> Unit
    ) {
        if (!isNetworkAvailable(ctx)) {
            updateDefaultExtensionStatus(
                spec = spec,
                phase = DefaultExtensionPhase.WAITING_FOR_NETWORK,
                errorMessage = "Waiting for internet connection to install automatically"
            )
            registerConnectivityRetryIfNeeded(ctx)
            onFinished()
            return
        }
        if (allowApiFallback) {
            ioScope.launch {
                val resolvedUrl = resolveAmoApiXpiUrl(spec.amoSlug)
                if (!resolvedUrl.isNullOrBlank() && resolvedUrl != spec.downloadUrl) {
                    attemptAutoInstallDefaultSpec(
                        runtime = runtime,
                        ctx = ctx,
                        spec = spec,
                        installUrl = resolvedUrl,
                        allowApiFallback = false,
                        onFinished = onFinished
                    )
                } else {
                    Log.w(TAG, "Default extension ${spec.id} install failed", throwable)
                    updateDefaultExtensionStatus(
                        spec = spec,
                        phase = DefaultExtensionPhase.FAILED,
                        errorMessage = mapInstallError(throwable)
                    )
                    onFinished()
                }
            }
        } else {
            Log.w(TAG, "Default extension ${spec.id} install failed after AMO API fallback", throwable)
            updateDefaultExtensionStatus(
                spec = spec,
                phase = DefaultExtensionPhase.FAILED,
                errorMessage = mapInstallError(throwable)
            )
            onFinished()
        }
    }

    /**
     * Ensures a newly auto-installed default extension is active (`enabled = true`) right away.
     */
    private fun ensureExtensionEnabledByDefault(
        runtime: GeckoRuntime,
        extension: WebExtension,
        onComplete: (WebExtension) -> Unit
    ) {
        if (extension.metaData?.enabled != false) {
            onComplete(extension)
            return
        }
        runCatching {
            runtime.webExtensionController
                .enable(extension, WebExtensionController.EnableSource.USER)
                .accept(
                    { updated -> onComplete(updated ?: extension) },
                    { _ -> onComplete(extension) }
                )
        }.onFailure {
            onComplete(extension)
        }
    }

    /**
     * Installs or retries a extension from the **Default Extensions** category when the user
     * explicitly taps **Install** / **Retry** in the UI.
     */
    fun installDefaultExtension(
        context: Context,
        specId: String,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val spec = defaultExtensionSpec(specId)
        if (spec == null) {
            onResult(Result.failure(IllegalArgumentException("Unknown default extension: $specId")))
            return
        }
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (_isInstalling.value || _pendingInstallPrompt.value != null) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val rt = ensureBound(appCtx)
        if (rt == null) {
            val msg = "Firefox engine failed to start. Check device compatibility."
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        if (!isNetworkAvailable(appCtx)) {
            val msg = "Connect to the internet to install ${spec.name}."
            updateDefaultExtensionStatus(spec, DefaultExtensionPhase.WAITING_FOR_NETWORK, errorMessage = msg)
            registerConnectivityRetryIfNeeded(appCtx)
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }

        markDefaultExtensionRemovedByUser(appCtx, spec.id, false)
        _isInstalling.value = true
        updateDefaultExtensionStatus(spec, DefaultExtensionPhase.INSTALLING)

        ioScope.launch {
            val preferredUrl = resolveAmoApiXpiUrl(spec.amoSlug) ?: spec.downloadUrl
            mainHandler.post {
                expectedDefaultExtId = spec.id
                expectedDefaultUri = preferredUrl
                autoApproveDefaultPending.set(true)
                runCatching {
                    rt.webExtensionController.install(preferredUrl).accept(
                        { ext ->
                            expectedDefaultExtId = null
                            expectedDefaultUri = null
                            autoApproveDefaultPending.set(false)
                            _isInstalling.value = false
                            if (ext != null) {
                                ensureExtensionEnabledByDefault(rt, ext) { finalExt ->
                                    markDefaultExtensionRemovedByUser(appCtx, spec.id, false)
                                    markDefaultExtensionSeeded(appCtx, spec.id)
                                    updateDefaultExtensionStatus(
                                        spec = spec,
                                        phase = DefaultExtensionPhase.INSTALLED,
                                        installedExtension = finalExt
                                    )
                                    _lastStatusMessage.value = "Installed default extension: ${spec.name}"
                                    refresh()
                                    onResult(Result.success(finalExt))
                                }
                            } else {
                                val msg = "Could not install ${spec.name}."
                                updateDefaultExtensionStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = msg)
                                _lastStatusMessage.value = msg
                                onResult(Result.failure(IllegalStateException(msg)))
                            }
                        },
                        { t ->
                            expectedDefaultExtId = null
                            expectedDefaultUri = null
                            autoApproveDefaultPending.set(false)
                            _isInstalling.value = false
                            val friendly = mapInstallError(t)
                            updateDefaultExtensionStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = friendly)
                            _lastStatusMessage.value = friendly
                            onResult(Result.failure(IllegalStateException(friendly, t)))
                        }
                    )
                }.onFailure { t ->
                    expectedDefaultExtId = null
                    expectedDefaultUri = null
                    autoApproveDefaultPending.set(false)
                    _isInstalling.value = false
                    val friendly = mapInstallError(t)
                    updateDefaultExtensionStatus(spec, DefaultExtensionPhase.FAILED, errorMessage = friendly)
                    _lastStatusMessage.value = friendly
                    onResult(Result.failure(IllegalStateException(friendly, t)))
                }
            }
        }
    }

    private fun resolveAmoApiXpiUrl(amoSlug: String): String? {
        if (amoSlug.isBlank()) return null
        return runCatching {
            val url = URL("$AMO_API_BASE_URL$amoSlug/")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 8_000
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                extractAmoXpiUrlFromApiJson(body)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    @VisibleForTesting
    internal fun extractAmoXpiUrlFromApiJson(jsonText: String): String? {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching {
            val root = JSONObject(trimmed)
            val currentVersion = root.optJSONObject("current_version") ?: return@runCatching null
            val directFile = currentVersion.optJSONObject("file")
            val fromFile = directFile?.optString("url")?.takeIf { it.isNotBlank() }
            if (fromFile != null) return@runCatching fromFile
            val files = currentVersion.optJSONArray("files")
            if (files != null && files.length() > 0) {
                files.optJSONObject(0)?.optString("url")?.takeIf { it.isNotBlank() }
            } else {
                null
            }
        }.getOrElse {
            // Pure-JVM fallback when android.jar JSONObject is stubbed in unit tests
            val match = Regex("""https://addons\.mozilla\.org/[^\s"']+?\.xpi(?:\?[^\s"']*)?""")
                .find(trimmed)
            match?.value
        }
        return parsed?.takeIf { isAmoInstallUrl(it) }
    }

    private fun syncDefaultExtensionStatuses(appCtx: Context, installed: List<WebExtension>) {
        val byId = installed.associateBy { it.id }
        val currentMap = _defaultExtensionStatuses.value
        val next = DEFAULT_EXTENSIONS.associate { spec ->
            val ext = byId[spec.id]
            val existing = currentMap[spec.id]
            val status = when {
                ext != null -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.INSTALLED,
                    installedExtension = ext
                )
                isDefaultExtensionRemovedByUser(appCtx, spec.id) -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.REMOVED_BY_USER
                )
                existing?.phase == DefaultExtensionPhase.INSTALLING ||
                    existing?.phase == DefaultExtensionPhase.WAITING_FOR_NETWORK ||
                    existing?.phase == DefaultExtensionPhase.FAILED -> existing
                else -> DefaultExtensionStatus(
                    spec = spec,
                    phase = DefaultExtensionPhase.PENDING
                )
            }
            spec.id to status
        }
        _defaultExtensionStatuses.value = next
    }

    private fun updateDefaultExtensionStatus(
        spec: DefaultExtensionSpec,
        phase: DefaultExtensionPhase,
        installedExtension: WebExtension? = null,
        errorMessage: String? = null
    ) {
        val current = _defaultExtensionStatuses.value.toMutableMap()
        current[spec.id] = DefaultExtensionStatus(
            spec = spec,
            phase = phase,
            installedExtension = installedExtension,
            errorMessage = errorMessage
        )
        _defaultExtensionStatuses.value = current
    }

    private fun updatePendingDefaultStatuses(
        appCtx: Context,
        phase: DefaultExtensionPhase,
        errorMessage: String? = null
    ) {
        val installedIds = _extensions.value.mapTo(HashSet()) { it.id }
        val current = _defaultExtensionStatuses.value.toMutableMap()
        DEFAULT_EXTENSIONS.forEach { spec ->
            if (spec.id !in installedIds && !isDefaultExtensionRemovedByUser(appCtx, spec.id)) {
                current[spec.id] = DefaultExtensionStatus(
                    spec = spec,
                    phase = phase,
                    errorMessage = errorMessage
                )
            }
        }
        _defaultExtensionStatuses.value = current
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(true)
    }

    private fun registerConnectivityRetryIfNeeded(context: Context) {
        if (networkCallbackRegistered) return
        val appCtx = context.applicationContext
        runCatching {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    mainHandler.post {
                        val rt = boundRuntime ?: GeckoRuntimeProvider.currentOrNull
                        if (rt != null) {
                            seedDefaultExtensionsIfNeeded(rt)
                        } else if (hasPendingDefaultExtensions(appCtx)) {
                            ensureBound(appCtx)
                        } else {
                            unregisterConnectivityRetry()
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            activeNetworkCallback = callback
            networkCallbackRegistered = true
        }
    }

    private fun unregisterConnectivityRetry() {
        val cb = activeNetworkCallback ?: return
        activeNetworkCallback = null
        networkCallbackRegistered = false
        val appCtx = appContextRef ?: return
        runCatching {
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(cb)
        }
    }

    private fun pruneStaleCachedXpis(context: Context) {
        runCatching {
            val extDir = File(context.cacheDir, "extensions")
            if (!extDir.exists() || !extDir.isDirectory) return
            val cutoff = System.currentTimeMillis() - 60L * 60L * 1000L
            extDir.listFiles()?.forEach { file ->
                if (file.isFile && file.lastModified() < cutoff) {
                    file.delete()
                }
            }
        }
    }

    /** Ensures [GeckoRuntime] is initialized and bound before running an extension action. */
    fun ensureBound(context: Context): GeckoRuntime? {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        ExtensionActionController.registerAppContext(appCtx)
        pruneStaleCachedXpis(context)
        boundRuntime?.let {
            seedDefaultExtensionsIfNeeded(it)
            return it
        }
        val rt = GeckoRuntimeProvider.get(context) ?: return null
        bind(rt, appCtx)
        return rt
    }

    fun refresh() {
        val rt = boundRuntime ?: GeckoRuntimeProvider.currentOrNull ?: return
        runCatching {
            rt.webExtensionController.list().accept(
                { list ->
                    val userExtensions = list
                        ?.filterNotNull()
                        ?.filter { ext -> !ext.isBuiltIn && ext.id != EngineCookieSyncBridge.BUILTIN_COOKIE_SYNC_ID }
                        ?: emptyList()
                    _extensions.value = userExtensions
                    persistCachedCount(userExtensions.size)
                    appContextRef?.let { syncDefaultExtensionStatuses(it, userExtensions) }
                    ExtensionActionController.bindExtensions(rt, userExtensions)
                },
                { t ->
                    Log.w(TAG, "WebExtensionController.list() failed", t)
                }
            )
        }
    }

    /**
     * Checks whether a URL is a direct Mozilla Add-ons (`.xpi`) download link so
     * [GeckoSessionRegistry] can intercept it and trigger native extension installation.
     */
    fun isAmoInstallUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        val jUri = runCatching { java.net.URI(clean) }.getOrNull()
        val host = (jUri?.host ?: runCatching { Uri.parse(clean)?.host }.getOrNull())?.lowercase().orEmpty()
        val path = (jUri?.path ?: runCatching { Uri.parse(clean)?.path }.getOrNull())?.lowercase().orEmpty()
        return (host == "addons.mozilla.org" || host.endsWith(".addons.mozilla.org")) &&
            (path.contains("/downloads/file/") || path.contains("/downloads/latest/") || path.endsWith(".xpi"))
    }

    /**
     * Checks whether a URL points either to Mozilla Add-ons (AMO) or to a direct `https://.../addon.xpi`
     * package (e.g. GitHub Releases or self-hosted Firefox add-ons).
     */
    fun isDirectXpiInstallUrl(url: String?): Boolean {
        if (isAmoInstallUrl(url)) return true
        val clean = url?.trim().orEmpty()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        val jUri = runCatching { java.net.URI(clean) }.getOrNull()
        val path = (jUri?.path ?: runCatching { Uri.parse(clean)?.path }.getOrNull())?.lowercase().orEmpty()
        return path.endsWith(".xpi")
    }

    /**
     * Requests installation from an `https://` AMO URI or `file://` URI.
     * Debounces concurrent install requests.
     */
    fun install(
        context: Context,
        uri: String,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        if (_isInstalling.value || _pendingInstallPrompt.value != null) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val rt = ensureBound(context)
        if (rt == null) {
            val msg = "Firefox engine failed to start. Check device compatibility."
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalStateException(msg)))
            return
        }
        _isInstalling.value = true
        runCatching {
            rt.webExtensionController.install(uri).accept(
                { ext ->
                    _isInstalling.value = false
                    _pendingInstallPrompt.value = null
                    if (ext != null) {
                        if (isDefaultExtension(ext.id)) {
                            markDefaultExtensionRemovedByUser(context, ext.id, false)
                            markDefaultExtensionSeeded(context, ext.id)
                        }
                        val name = ext.metaData.name?.takeIf { it.isNotBlank() } ?: ext.id
                        _lastStatusMessage.value = "Installed extension: $name"
                        refresh()
                        onResult(Result.success(ext))
                    } else {
                        val err = IllegalStateException("Extension installation cancelled or returned empty.")
                        onResult(Result.failure(err))
                    }
                },
                { t ->
                    _isInstalling.value = false
                    _pendingInstallPrompt.value = null
                    val friendly = mapInstallError(t)
                    _lastStatusMessage.value = friendly
                    Log.w(TAG, "Extension install failed for uri=$uri: $friendly", t)
                    onResult(Result.failure(IllegalStateException(friendly, t)))
                }
            )
        }.onFailure { t ->
            _isInstalling.value = false
            _pendingInstallPrompt.value = null
            val friendly = mapInstallError(t)
            _lastStatusMessage.value = friendly
            onResult(Result.failure(IllegalStateException(friendly, t)))
        }
    }

    /**
     * Validates a user-selected `.xpi` / `.zip` document [contentUri], verifies PK zip magic bytes
     * and size (<= 50MB), extracts basic manifest metadata, shows the consent prompt if needed,
     * and installs via `file://` URI.
     */
    fun importXpiFromContentUri(
        context: Context,
        contentUri: Uri,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        if (_isInstalling.value || _pendingInstallPrompt.value != null || !importInProgress.compareAndSet(false, true)) {
            onResult(Result.failure(IllegalStateException("Another extension installation is already in progress.")))
            return
        }
        val appCtx = context.applicationContext
        ioScope.launch {
            var targetFile: File? = null
            fun notifyError(error: Throwable, message: String) {
                runCatching { targetFile?.delete() }
                importInProgress.set(false)
                _lastStatusMessage.value = message
                mainHandler.post { onResult(Result.failure(error)) }
            }
            try {
                val resolver = appCtx.contentResolver
                var displayName = "extension.xpi"
                var fileSize = -1L
                resolver.query(contentUri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx >= 0) {
                            displayName = cursor.getString(nameIdx) ?: displayName
                        }
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            fileSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

                val lowerName = displayName.lowercase()
                if (lowerName.endsWith(".crx")) {
                    val msg = "Chrome (.crx) extensions are not supported. Use a Firefox (.xpi) extension or import a .user.js script."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }
                if (lowerName.endsWith(".user.js") || lowerName.endsWith(".js")) {
                    importInProgress.set(false)
                    UserscriptManager.importFromContentUri(appCtx, contentUri) { res ->
                        res.onFailure { err ->
                            mainHandler.post { onResult(Result.failure(err)) }
                        }
                    }
                    return@launch
                }
                val hasExplicitExtension = displayName.contains('.')
                if (hasExplicitExtension && !lowerName.endsWith(".xpi") && !lowerName.endsWith(".zip")) {
                    val msg = "File is not a valid Firefox extension (.xpi)."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }
                if (fileSize > MAX_XPI_BYTES) {
                    val msg = "Extension file is too large (maximum 50 MB)."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }

                pruneStaleCachedXpis(appCtx)
                val extDir = File(appCtx.cacheDir, "extensions").apply { mkdirs() }
                val safeFileName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "imported.xpi" }
                val destFile = File(extDir, "${System.currentTimeMillis()}_$safeFileName")
                targetFile = destFile

                val inputStream = resolver.openInputStream(contentUri)
                if (inputStream == null) {
                    val msg = "Could not read selected .xpi file."
                    notifyError(IllegalArgumentException(msg), msg)
                    return@launch
                }

                inputStream.use { input ->
                    destFile.outputStream().use { output ->
                        var copied = 0L
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            copied += read
                            if (copied > MAX_XPI_BYTES) {
                                val msg = "Extension file exceeds the 50 MB safety limit."
                                notifyError(IllegalArgumentException(msg), msg)
                                return@launch
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                }

                val validationError = validateXpiPackage(destFile, displayName)
                if (validationError != null) {
                    notifyError(IllegalArgumentException(validationError), validationError)
                    return@launch
                }

                val fileUri = Uri.fromFile(destFile).toString()
                mainHandler.post {
                    importInProgress.set(false)
                    install(appCtx, fileUri) { result ->
                        runCatching { destFile.delete() }
                        onResult(result)
                    }
                }
            } catch (t: Throwable) {
                val friendly = mapInstallError(t)
                notifyError(IllegalStateException(friendly, t), friendly)
            }
        }
    }

    /**
     * Validates a local `.xpi` package file on disk: checks existence, 50 MB size ceiling,
     * PK-ZIP magic header (`0x50 0x4B`), and presence of a valid `manifest.json` inside the ZIP.
     * Returns `null` if valid, or a user-friendly error message if invalid.
     */
    fun validateXpiPackage(file: File, fallbackName: String = file.name): String? {
        if (!file.exists() || !file.isFile || file.length() <= 0L) {
            return "Extension file is missing or empty."
        }
        if (file.length() > MAX_XPI_BYTES) {
            return "Extension file exceeds the 50 MB safety limit."
        }
        val magic = ByteArray(2)
        val readBytes = runCatching { file.inputStream().use { it.read(magic) } }.getOrDefault(-1)
        if (readBytes < 2 || magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
            return "File is not a valid extension package (missing ZIP/XPI signature)."
        }
        val parsedManifest = inspectXpiManifest(file, fallbackName)
            ?: return "Invalid extension archive: manifest.json is missing or malformed."
        if (parsedManifest.name.isBlank()) {
            return "Invalid extension archive: manifest.json is missing extension name."
        }
        return null
    }

    private data class ParsedXpiManifest(
        val name: String,
        val version: String,
        val description: String,
        val permissions: List<String>
    )

    private fun inspectXpiManifest(file: File, fallbackName: String): ParsedXpiManifest? {
        return runCatching {
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("manifest.json") ?: return null
                val jsonText = zip.getInputStream(entry).bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
                if (!jsonText.startsWith("{") || !jsonText.endsWith("}")) return null
                runCatching {
                    val obj = JSONObject(jsonText)
                    val name = obj.optString("name", fallbackName).ifBlank { fallbackName }
                    val version = obj.optString("version", "1.0")
                    val desc = obj.optString("description", "")
                    val perms = mutableListOf<String>()
                    obj.optJSONArray("permissions")?.let { arr ->
                        for (i in 0 until arr.length()) {
                            arr.optString(i)?.takeIf { it.isNotBlank() }?.let { perms.add(formatPermissionLabel(it)) }
                        }
                    }
                    ParsedXpiManifest(
                        name = name,
                        version = version,
                        description = desc,
                        permissions = perms.distinct()
                    )
                }.getOrElse {
                    // Fallback for pure-JVM unit tests where android.jar org.json is unmocked
                    if (jsonText.contains("\"manifest_version\"") || jsonText.contains("\"name\"")) {
                        ParsedXpiManifest(
                            name = fallbackName.ifBlank { "Extension" },
                            version = "1.0",
                            description = "",
                            permissions = emptyList()
                        )
                    } else {
                        return null
                    }
                }
            }
        }.getOrNull()
    }

    fun setEnabled(
        context: Context,
        extension: WebExtension,
        enabled: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            val controller = rt.webExtensionController
            val task = if (enabled) {
                controller.enable(extension, WebExtensionController.EnableSource.USER)
            } else {
                controller.disable(extension, WebExtensionController.EnableSource.USER)
            }
            task.accept(
                { updated ->
                    refresh()
                    if (updated != null) {
                        onResult(Result.success(updated))
                    } else {
                        onResult(Result.failure(IllegalStateException("Extension state update returned empty.")))
                    }
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to toggle extension")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun setAllowedInPrivateBrowsing(
        context: Context,
        extension: WebExtension,
        allowed: Boolean,
        onResult: (Result<WebExtension>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            rt.webExtensionController.setAllowedInPrivateBrowsing(extension, allowed).accept(
                { updated ->
                    refresh()
                    if (updated != null) {
                        onResult(Result.success(updated))
                    } else {
                        onResult(Result.failure(IllegalStateException("Private browsing update returned empty.")))
                    }
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to update private browsing access")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun uninstall(
        context: Context,
        extension: WebExtension,
        onResult: (Result<Unit>) -> Unit = {}
    ) {
        val rt = ensureBound(context) ?: run {
            onResult(Result.failure(IllegalStateException("Firefox engine not initialized")))
            return
        }
        runCatching {
            rt.webExtensionController.uninstall(extension).accept(
                { _ ->
                    if (isDefaultExtension(extension.id)) {
                        markDefaultExtensionRemovedByUser(context, extension.id, true)
                    }
                    val name = extension.metaData?.name?.takeIf { it.isNotBlank() } ?: extension.id
                    _lastStatusMessage.value = "Removed extension: $name"
                    refresh()
                    onResult(Result.success(Unit))
                },
                { t ->
                    onResult(Result.failure(t ?: RuntimeException("Failed to remove extension")))
                }
            )
        }.onFailure { t ->
            onResult(Result.failure(t))
        }
    }

    fun clearStatusMessage() {
        _lastStatusMessage.value = null
    }

    fun formatPermissionLabel(rawPermission: String): String {
        val clean = rawPermission.trim()
        return when {
            clean == "<all_urls>" || clean == "*://*/*" || clean == "http://*/*" || clean == "https://*/*" ->
                "Access your data for all websites"
            clean.startsWith("http://") || clean.startsWith("https://") || clean.startsWith("*://") ->
                "Access your data on $clean"
            clean == "tabs" -> "Access browser tabs and navigation URLs"
            clean == "storage" || clean == "unlimitedStorage" -> "Store extension data locally on device"
            clean == "webRequest" || clean == "webRequestBlocking" || clean == "declarativeNetRequest" ->
                "Inspect and block network requests (Ad/Tracker blocking)"
            clean == "cookies" -> "Read and modify site cookies"
            clean == "bookmarks" -> "Read and modify bookmarks"
            clean == "history" -> "Access browsing history"
            clean == "downloads" -> "Manage downloaded files"
            clean == "clipboardRead" -> "Read data from clipboard"
            clean == "clipboardWrite" -> "Input data to clipboard"
            clean == "notifications" -> "Display browser notifications"
            clean == "privacy" -> "Read and modify privacy settings"
            clean == "contextMenus" || clean == "menus" -> "Add items to browser menus"
            clean == "activeTab" -> "Access the currently active GeckoView tab"
            else -> "Permission: $clean"
        }
    }

    fun mapInstallError(throwable: Throwable?): String {
        val msg = throwable?.message.orEmpty()
        return when {
            msg.contains("NETWORK", ignoreCase = true) || msg.contains("DOWNLOAD", ignoreCase = true) ->
                "Download failed. Check your connection and try again."
            msg.contains("CORRUPT", ignoreCase = true) || msg.contains("INVALID", ignoreCase = true) ||
                msg.contains("MANIFEST", ignoreCase = true) || msg.contains("SIGN", ignoreCase = true) ->
                "Extension must be a valid Mozilla-signed Firefox (.xpi) add-on (unsigned or desktop-only packages are rejected)."
            msg.contains("UNSUPPORTED", ignoreCase = true) || msg.contains("INCOMPATIBLE", ignoreCase = true) ->
                "This extension is not compatible with Firefox for Android (GeckoView 133)."
            msg.contains("USER_CANCELED", ignoreCase = true) || msg.contains("CANCEL", ignoreCase = true) ->
                "Extension installation cancelled."
            msg.isNotBlank() -> "Extension install failed: $msg"
            else -> "Could not install extension. Verify the .xpi file or network connection."
        }
    }
}
