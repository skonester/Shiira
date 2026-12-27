package com.skonester.shiira.browser.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.skonester.shiira.browser.browser.DeveloperModeTools
import com.skonester.shiira.browser.browser.ThumbnailStore
import com.skonester.shiira.browser.data.ShiiraAccountProvider
import com.skonester.shiira.browser.data.ShiiraAccountState
import com.skonester.shiira.browser.data.BookmarkEntity
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.BrowserPreferences
import com.skonester.shiira.browser.data.BrowserProfile
import com.skonester.shiira.browser.data.BrowserProfileStore
import com.skonester.shiira.browser.data.BrowserRepository
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.ClosedTab
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.DownloadEntity
import com.skonester.shiira.browser.data.FindInPageState
import com.skonester.shiira.browser.data.HistoryEntity
import com.skonester.shiira.browser.data.PendingPasswordCapture
import com.skonester.shiira.browser.data.ReadingListEntity
import com.skonester.shiira.browser.data.ReadingModeContent
import com.skonester.shiira.browser.data.RealShiiraAccountProvider
import com.skonester.shiira.browser.data.ShortcutEntity
import com.skonester.shiira.browser.data.SitePermission
import com.skonester.shiira.browser.data.SitePermissionDecision
import com.skonester.shiira.browser.data.SitePermissionStore
import com.skonester.shiira.browser.data.SnackbarEvent
import com.skonester.shiira.browser.data.WebAppManifestInfo
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.sync.SyncEngine
import com.skonester.shiira.browser.updater.UpdatePreferences
import com.skonester.shiira.browser.updater.UpdateState
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    internal val database = BrowserDatabase.getInstance(application)
    internal val preferences = BrowserPreferences(application)
    internal val repository = BrowserRepository(database.browserDao(), preferences)
    internal val accountProvider: ShiiraAccountProvider = RealShiiraAccountProvider(application)
    internal val syncEngine: SyncEngine by lazy { SyncEngine(getApplication(), repository) }
    internal val updatePrefs by lazy { UpdatePreferences(getApplication()) }

    internal val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    internal val _showUpdateSheet = MutableStateFlow(false)
    val showUpdateSheet: StateFlow<Boolean> = _showUpdateSheet.asStateFlow()

    internal val updateCheckMutex = kotlinx.coroutines.sync.Mutex()
    internal var updateDownloadJob: Job? = null
    internal var connectivityCallbackRegistered: Boolean = false
    internal var connectivityNetworkCallback: android.net.ConnectivityManager.NetworkCallback? = null

    @Volatile
    internal var pendingInstallAfterPermissionGrant: Boolean = false

    @Volatile
    internal var lastForegroundUpdateCheckMs: Long = 0L

    val autoCheckUpdates: StateFlow<Boolean> =
        updatePrefs.autoCheck
            .catch { emit(true) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val showUpdatePopup: StateFlow<Boolean> =
        updatePrefs.showPopup
            .catch { emit(true) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    val includeBetaUpdates: StateFlow<Boolean> =
        updatePrefs.includeBetaUpdates
            .catch { emit(false) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    internal val _browserAnnouncements = MutableStateFlow<List<com.skonester.shiira.browser.updater.ReleaseAnnouncement>>(emptyList())
    val browserAnnouncements: StateFlow<List<com.skonester.shiira.browser.updater.ReleaseAnnouncement>> =
        _browserAnnouncements.asStateFlow()

    internal val _isLoadingAnnouncements = MutableStateFlow(false)
    val isLoadingAnnouncements: StateFlow<Boolean> = _isLoadingAnnouncements.asStateFlow()

    internal val _announcementsError = MutableStateFlow<String?>(null)
    val announcementsError: StateFlow<String?> = _announcementsError.asStateFlow()

    internal val _isLoadingMoreAnnouncements = MutableStateFlow(false)
    val isLoadingMoreAnnouncements: StateFlow<Boolean> = _isLoadingMoreAnnouncements.asStateFlow()

    internal val _hasMoreAnnouncements = MutableStateFlow(false)
    val hasMoreAnnouncements: StateFlow<Boolean> = _hasMoreAnnouncements.asStateFlow()

    internal var announcementsCurrentPage: Int = 0

    val lastSeenReleaseTag: StateFlow<String> =
        updatePrefs.lastSeenReleaseTag
            .catch { emit("") }
            .stateIn(viewModelScope, SharingStarted.Eagerly, "")

    val hasUnreadBrowserAlerts: StateFlow<Boolean> = combine(
        _updateState,
        _browserAnnouncements,
        lastSeenReleaseTag,
        includeBetaUpdates
    ) { updState, releases, seenTag, betaEnabled ->
        when (updState) {
            is UpdateState.Available -> !updState.release.versionName.removePrefix("v").equals(seenTag, ignoreCase = true)
            is UpdateState.ReadyToInstall -> !updState.version.removePrefix("v").equals(seenTag, ignoreCase = true)
            else -> {
                val topTag = releases
                    .filter { betaEnabled || !it.isPrerelease }
                    .firstOrNull()
                    ?.cleanTag
                    .orEmpty()
                topTag.isNotBlank() &&
                    !topTag.equals(com.skonester.shiira.browser.BuildConfig.VERSION_NAME.removePrefix("v"), ignoreCase = true) &&
                    !topTag.equals(seenTag, ignoreCase = true)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** Last preview of each tab, on disk, so the switcher survives a cold start. */
    internal val thumbnails by lazy { ThumbnailStore(getApplication()) }

    internal val discoverRepository by lazy {
        com.skonester.shiira.browser.data.DiscoverFeedRepository(getApplication())
    }
    internal val _discoverState = MutableStateFlow(com.skonester.shiira.browser.data.DiscoverFeedState())
    val discoverState: StateFlow<com.skonester.shiira.browser.data.DiscoverFeedState> = _discoverState.asStateFlow()
    internal var discoverJob: Job? = null

    internal val _signInError = MutableStateFlow<String?>(null)

    /** Non-null while a sign-in failure should be shown; a snackbar was too easy to miss. */
    val signInError: StateFlow<String?> = _signInError.asStateFlow()

    /**
     * Tab that opened the Accounts consent page, persisted across activity/process death so
     * returning from the OAuth deep-link always closes the temporary consent tab.
     */
    internal var pendingAuthTabId: String?
        get() = preferences.getPendingAuthTabId()
        set(value) = preferences.setPendingAuthTabId(value)

    internal val _isSyncing = MutableStateFlow(false)
    internal var autoSyncJob: Job? = null

    @Volatile
    internal var lastAutoSyncAttemptMs: Long = 0L

    @Volatile
    internal var lastAuthExpiredNoticeMs: Long = 0L

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val remoteTabs: StateFlow<List<com.skonester.shiira.browser.sync.SyncedRemoteTab>> =
        repository.activeProfileIdFlow
            .flatMapLatest { pid -> syncEngine.remoteTabsForProfile(pid) }
            .catch { emit(emptyList()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyList()
            )

    val hasSyncPassphrase: StateFlow<Boolean> =
        ((accountProvider as? RealShiiraAccountProvider)?.hasSyncPassphrase
            ?: kotlinx.coroutines.flow.flowOf(false))
            .catch { emit(false) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = false
            )

    internal val _isIncognitoLocked = MutableStateFlow(false)
    val isIncognitoLocked: StateFlow<Boolean> = _isIncognitoLocked.asStateFlow()

    val accountState: StateFlow<ShiiraAccountState> = combine(
        accountProvider.accountState.catch { emit(ShiiraAccountState()) },
        _isSyncing
    ) { state, syncing ->
        state.copy(isSyncing = syncing)
    }.catch { emit(ShiiraAccountState()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = ShiiraAccountState()
        )

    internal val _onboardingOverride = MutableStateFlow<Boolean?>(null)
    internal val _isSettingsLoaded = MutableStateFlow(preferences.isOnboardingCompletedFast() != null)
    val isSettingsLoaded: StateFlow<Boolean> = _isSettingsLoaded.asStateFlow()

    val settings: StateFlow<BrowserSettings> = combine(
        repository.settings.catch { emit(preferences.readFastBootSettings()) },
        _onboardingOverride
    ) { stored, overrideCompleted ->
        _isSettingsLoaded.value = true
        if (overrideCompleted != null) {
            stored.copy(onboardingCompleted = overrideCompleted)
        } else {
            stored
        }
    }.catch {
        _isSettingsLoaded.value = true
        emit(preferences.readFastBootSettings())
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = preferences.readFastBootSettings()
    )

    val bookmarks: StateFlow<List<BookmarkEntity>> = repository.bookmarks
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val history: StateFlow<List<HistoryEntity>> = repository.history
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val downloads: StateFlow<List<DownloadEntity>> = repository.downloads
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val shortcuts: StateFlow<List<ShortcutEntity>> = repository.shortcuts
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val credentials: StateFlow<List<CredentialEntity>> = repository.credentials
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList()
        )

    val readingList: StateFlow<List<ReadingListEntity>> = repository.readingList
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val initialTab = BrowserTab()
    internal val _tabs = MutableStateFlow(listOf(initialTab))
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    internal val _activeTabId = MutableStateFlow(initialTab.id)
    val activeTabId: StateFlow<String> = _activeTabId.asStateFlow()

    val activeTab: StateFlow<BrowserTab> = combine(_tabs, _activeTabId) { list, id ->
        list.firstOrNull { it.id == id } ?: list.firstOrNull() ?: BrowserTab()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = initialTab
    )

    internal val _recentlyClosedTabs = MutableStateFlow<List<ClosedTab>>(emptyList())
    val recentlyClosedTabs: StateFlow<List<ClosedTab>> = _recentlyClosedTabs.asStateFlow()

    internal val _recentSearches = MutableStateFlow<List<String>>(emptyList())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    /**
     * Volatile in-memory log of non-incognito URLs visited during this process session so partial
     * time-range "Clear browsing data" still knows which hosts to clear even when
     * `saveBrowsingHistory` is disabled. Never persisted to disk or synced.
     */
    internal val sessionVisitedUrls = java.util.concurrent.ConcurrentHashMap<String, Long>()
    internal val tabSerializedStates = java.util.concurrent.ConcurrentHashMap<String, String>()
    internal var persistTabsJob: Job? = null
    internal var profileSwitchJob: Job? = null

    internal val _overlay = MutableStateFlow<BrowserOverlay>(BrowserOverlay.None)
    val overlay: StateFlow<BrowserOverlay> = _overlay.asStateFlow()

    internal val _findInPage = MutableStateFlow(FindInPageState())
    val findInPage: StateFlow<FindInPageState> = _findInPage.asStateFlow()

    internal val _showPageInfoSheet = MutableStateFlow(false)
    val showPageInfoSheet: StateFlow<Boolean> = _showPageInfoSheet.asStateFlow()

    internal val profileStore = BrowserProfileStore(application)
    val profiles: StateFlow<List<BrowserProfile>> = profileStore.profiles
    val activeProfile: StateFlow<BrowserProfile> = profileStore.activeProfile

    val profileAccounts: StateFlow<Map<String, ShiiraAccountState>> =
        ((accountProvider as? RealShiiraAccountProvider)?.profileAccountsFlow(profiles)
            ?: kotlinx.coroutines.flow.flowOf(emptyMap()))
            .catch { emit(emptyMap()) }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = emptyMap()
            )

    internal val addressStore = com.skonester.shiira.browser.data.SavedAddressStore(application)
    val savedAddresses: StateFlow<List<com.skonester.shiira.browser.data.SavedAddress>> = addressStore.addresses

    fun saveAddress(address: com.skonester.shiira.browser.data.SavedAddress) {
        addressStore.saveAddress(address)
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        viewModelScope.launch {
            syncEngine.clearPendingAutofillDeletion(address.id, accountId, profileId)
            scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
        }
        showSnackbar("Saved address")
    }

    fun deleteAddress(id: String) {
        addressStore.deleteAddress(id)
        val accountId = accountState.value.userId
        val profileId = activeProfile.value.id
        viewModelScope.launch {
            syncEngine.recordAutofillDeleted(id, accountId, profileId)
            scheduleAutoSync(debounceMs = 4_000L, minIntervalMs = 20_000L)
        }
        showSnackbar("Address removed")
    }

    internal val _pendingDownloadConfirm = MutableStateFlow<PendingDownloadConfirmRequest?>(null)
    val pendingDownloadConfirm: StateFlow<PendingDownloadConfirmRequest?> = _pendingDownloadConfirm.asStateFlow()

    fun requestDownloadConfirmation(request: PendingDownloadConfirmRequest) {
        _pendingDownloadConfirm.value?.let { prev -> runCatching { prev.onCancel() } }
        _pendingDownloadConfirm.value = request
    }

    fun confirmPendingDownload(finalFileName: String) {
        val pending = _pendingDownloadConfirm.value ?: return
        _pendingDownloadConfirm.value = null
        runCatching { pending.onConfirm(finalFileName) }
    }

    fun cancelPendingDownload() {
        val pending = _pendingDownloadConfirm.value ?: return
        _pendingDownloadConfirm.value = null
        runCatching { pending.onCancel() }
    }

    internal val _showProfileSwitcherSheet = MutableStateFlow(false)
    val showProfileSwitcherSheet: StateFlow<Boolean> = _showProfileSwitcherSheet.asStateFlow()

    internal val _showExtensionsToolbarSheet = MutableStateFlow(false)
    val showExtensionsToolbarSheet: StateFlow<Boolean> = _showExtensionsToolbarSheet.asStateFlow()

    fun setExtensionsToolbarSheetVisible(visible: Boolean) {
        _showExtensionsToolbarSheet.value = visible
    }

    internal val _activeInAppDocument = MutableStateFlow<com.skonester.shiira.browser.data.InAppDocumentItem?>(null)
    val activeInAppDocument: StateFlow<com.skonester.shiira.browser.data.InAppDocumentItem?> = _activeInAppDocument.asStateFlow()

    fun openInAppDocument(doc: com.skonester.shiira.browser.data.InAppDocumentItem) {
        _activeInAppDocument.value = doc
    }

    fun closeInAppDocument() {
        _activeInAppDocument.value = null
    }

    internal val _isStandaloneWebAppMode = MutableStateFlow(false)
    val isStandaloneWebAppMode: StateFlow<Boolean> = _isStandaloneWebAppMode.asStateFlow()

    fun setStandaloneWebAppMode(enabled: Boolean) {
        _isStandaloneWebAppMode.value = enabled
    }

    internal val _readingModeContent = MutableStateFlow<ReadingModeContent?>(null)
    val readingModeContent: StateFlow<ReadingModeContent?> = _readingModeContent.asStateFlow()

    internal val _detectedVideos = MutableStateFlow<Map<String, com.skonester.shiira.browser.ui.components.DetectedWebVideo>>(emptyMap())
    val activeTabDetectedVideo: StateFlow<com.skonester.shiira.browser.ui.components.DetectedWebVideo?> = combine(
        _detectedVideos,
        _activeTabId
    ) { map, tabId ->
        map[tabId]
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = null
    )

    internal val _activeNativeVideoPlayer = MutableStateFlow<com.skonester.shiira.browser.ui.components.DetectedWebVideo?>(null)
    val activeNativeVideoPlayer: StateFlow<com.skonester.shiira.browser.ui.components.DetectedWebVideo?> = _activeNativeVideoPlayer.asStateFlow()

    fun onWebVideoDetected(tabId: String, videoUrl: String, title: String) {
        val cleanUrl = videoUrl.trim()
        if (cleanUrl.isBlank()) return
        val tabTitle = title.ifBlank { _tabs.value.firstOrNull { it.id == tabId }?.title.orEmpty() }
        _detectedVideos.update { current ->
            current + (tabId to com.skonester.shiira.browser.ui.components.DetectedWebVideo(tabId, cleanUrl, tabTitle))
        }
    }

    fun dismissDetectedVideoForTab(tabId: String) {
        _detectedVideos.update { it - tabId }
    }

    fun openNativeVideoPlayer(video: com.skonester.shiira.browser.ui.components.DetectedWebVideo) {
        _activeNativeVideoPlayer.value = video
    }

    fun closeNativeVideoPlayer() {
        _activeNativeVideoPlayer.value = null
    }

    internal val _editingBookmark = MutableStateFlow<BookmarkEntity?>(null)
    val editingBookmark: StateFlow<BookmarkEntity?> = _editingBookmark.asStateFlow()

    internal val _pendingPasswordCapture = MutableStateFlow<PendingPasswordCapture?>(null)
    val pendingPasswordCapture: StateFlow<PendingPasswordCapture?> = _pendingPasswordCapture.asStateFlow()

    internal val loginCaptureStateMachine = com.skonester.shiira.browser.data.LoginCaptureStateMachine()
    /** Ephemeral in-memory draft awaiting login-success outcome before prompting/auto-saving. */
    internal val awaitingPasswordDrafts = mutableMapOf<String, PendingPasswordCapture>()

    internal val _vaultSnapshot = MutableStateFlow(
        com.skonester.shiira.browser.data.RecoveryKeyDeviceStore.loadSnapshot(getApplication())
    )
    val vaultSnapshot: StateFlow<com.skonester.shiira.browser.data.VaultSnapshot> = _vaultSnapshot.asStateFlow()

    val passkeys: StateFlow<List<com.skonester.shiira.browser.data.PasskeyEntity>> = repository.passkeys
        .catch { emit(emptyList()) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    internal val _passwordFieldOrigins = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Saved credentials matching the active tab's current origin when a password input is present. */
    val activeTabFillableCredentials: StateFlow<List<CredentialEntity>> = combine(
        _passwordFieldOrigins,
        _activeTabId,
        credentials
    ) { originMap, tabId, allCreds ->
        val origin = originMap[tabId].orEmpty()
        if (origin.isBlank()) {
            emptyList()
        } else {
            allCreds.filter { it.origin.equals(origin, ignoreCase = true) }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = emptyList()
    )

    internal val _pendingHomeScreenShortcut = MutableStateFlow<WebAppManifestInfo?>(null)
    val pendingHomeScreenShortcut: StateFlow<WebAppManifestInfo?> = _pendingHomeScreenShortcut.asStateFlow()

    internal val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    internal val _destroyedTabIds = Channel<String>(Channel.UNLIMITED)
    val destroyedTabIds = _destroyedTabIds.receiveAsFlow()

    internal val _loadUrlCommands = Channel<Pair<String, String>>(Channel.UNLIMITED)
    val loadUrlCommands = _loadUrlCommands.receiveAsFlow()

    internal val _osNotificationPermissionRequests = Channel<(Boolean) -> Unit>(Channel.UNLIMITED)
    val osNotificationPermissionRequests = _osNotificationPermissionRequests.receiveAsFlow()

    fun requestOsNotificationPermission(onResult: (Boolean) -> Unit) {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
            onResult(true)
            return
        }
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            getApplication(),
            android.Manifest.permission.POST_NOTIFICATIONS
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (granted) {
            onResult(true)
        } else {
            _osNotificationPermissionRequests.trySend(onResult)
        }
    }

    internal fun emitDestroyedTab(tabId: String) {
        _destroyedTabIds.trySend(tabId)
    }

    internal fun emitLoadUrl(tabId: String, url: String) {
        _loadUrlCommands.trySend(tabId to url)
    }

    internal val _pageError = MutableStateFlow<PageError?>(null)
    val pageError: StateFlow<PageError?> = _pageError.asStateFlow()

    // --- Developer Mode State (In-Memory Ring Buffers & Unlock Counter) ---
    internal val unlockCounter = DeveloperModeTools.UnlockCounter()
    internal val consoleBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.ConsoleEntry>(
        DeveloperModeTools.CONSOLE_BUFFER_CAPACITY
    )
    internal val errorBuffer = DeveloperModeTools.RingBuffer<DeveloperModeTools.DevErrorEntry>(
        DeveloperModeTools.ERROR_LOG_BUFFER_CAPACITY
    )
    internal val consoleIdSeq = AtomicLong(1L)
    internal val errorIdSeq = AtomicLong(1L)

    internal val _consoleEntries = MutableStateFlow<List<DeveloperModeTools.ConsoleEntry>>(emptyList())
    val consoleEntries: StateFlow<List<DeveloperModeTools.ConsoleEntry>> = _consoleEntries.asStateFlow()

    internal val _devErrorEntries = MutableStateFlow<List<DeveloperModeTools.DevErrorEntry>>(emptyList())
    val devErrorEntries: StateFlow<List<DeveloperModeTools.DevErrorEntry>> = _devErrorEntries.asStateFlow()

    internal val sitePermissionStore = SitePermissionStore(getApplication())

    /** Remembered per-site decisions, newest first. */
    val sitePermissionDecisions: StateFlow<List<SitePermissionDecision>> =
        sitePermissionStore.decisions
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    internal val pendingPermissionQueue = ArrayDeque<PendingSitePermission>()
    internal val _pendingPermission = MutableStateFlow<PendingSitePermission?>(null)
    val pendingPermission: StateFlow<PendingSitePermission?> = _pendingPermission.asStateFlow()

    internal val pendingExternalAppQueue =
        ArrayDeque<com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.PendingExternalAppRequest>()
    internal val _pendingExternalAppPrompt =
        MutableStateFlow<com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.PendingExternalAppRequest?>(null)
    val pendingExternalAppPrompt: StateFlow<com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.PendingExternalAppRequest?> =
        _pendingExternalAppPrompt.asStateFlow()

    internal var groupCounter = 1
    val groupColors = listOf(
        0xFF8AB4F8L,
        0xFFF28B82L,
        0xFFFDD663L,
        0xFF81C995L,
        0xFFC58AF9L,
        0xFF78D9ECL
    )

    internal val _downloadProgress = MutableStateFlow<Map<Long, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<Long, Float>> = _downloadProgress.asStateFlow()

    internal val _downloadChipSavedVisible = MutableStateFlow(false)
    val downloadChipSavedVisible: StateFlow<Boolean> = _downloadChipSavedVisible.asStateFlow()
    internal var savedChipDismissJob: Job? = null

    /** Spaces, pinned tabs, favorites, folders and the archive for the active profile. */
    internal val arc = com.skonester.shiira.browser.arc.ArcController(application, viewModelScope)
    /** The Arc menu or dialog on screen, if any. */
    internal val _arcMenu = MutableStateFlow<com.skonester.shiira.browser.arc.SidebarMenu?>(null)
    val arcMenu: StateFlow<com.skonester.shiira.browser.arc.SidebarMenu?> = _arcMenu.asStateFlow()

    /** A bookmarks file that was read and waits for the user to say where it goes. */
    internal val _bookmarkFile = MutableStateFlow<com.skonester.shiira.browser.arc.BookmarkFile?>(null)
    val bookmarkFile: StateFlow<com.skonester.shiira.browser.arc.BookmarkFile?> = _bookmarkFile.asStateFlow()

    val arcState: StateFlow<com.skonester.shiira.browser.arc.ArcState> = arc.state

    /** Boosts and link routing for the active profile. */
    internal val siteData = com.skonester.shiira.browser.arc.SiteData(application, viewModelScope)
    val boosts: StateFlow<Map<String, com.skonester.shiira.browser.arc.Boost>> = siteData.boosts
    val linkRouting: StateFlow<com.skonester.shiira.browser.arc.LinkRouting> = siteData.routing

    /** The page shown over the browser by Peek or Little Shiira, if any. */
    internal val _peek = MutableStateFlow<com.skonester.shiira.browser.arc.PeekPage?>(null)
    val peek: StateFlow<com.skonester.shiira.browser.arc.PeekPage?> = _peek.asStateFlow()

    /** The site whose Boost is being edited. */
    internal val _boostEditor = MutableStateFlow<String?>(null)
    val boostEditor: StateFlow<String?> = _boostEditor.asStateFlow()

    /** The two tabs that share the screen while one of them is active. */
    internal val _split = MutableStateFlow<com.skonester.shiira.browser.arc.SplitView?>(null)
    val split: StateFlow<com.skonester.shiira.browser.arc.SplitView?> = _split.asStateFlow()

    /** Mini players the user closed: the tab, and which start of playback it was. */
    internal val _dismissedMedia = MutableStateFlow<Map<String, Long>>(emptyMap())
    val dismissedMedia: StateFlow<Map<String, Long>> = _dismissedMedia.asStateFlow()

    /** The picture of a page being cropped. */
    internal val _capture = MutableStateFlow<com.skonester.shiira.browser.arc.PageCapture?>(null)
    val capture: StateFlow<com.skonester.shiira.browser.arc.PageCapture?> = _capture.asStateFlow()

    internal val notes = com.skonester.shiira.browser.arc.Notes(application, viewModelScope)

    internal val _zap = MutableStateFlow<com.skonester.shiira.browser.arc.ZapState?>(null)
    val zap: StateFlow<com.skonester.shiira.browser.arc.ZapState?> = _zap.asStateFlow()

    @Volatile
    internal var isInitialTabsRestored: Boolean = false
        set(value) {
            field = value
            if (value) reconcileArc()
        }

    @Volatile
    internal var lastOomSnackbarMs: Long = 0L

    init {
        runCatching { com.skonester.shiira.browser.browser.ShiiraCrashGuardian.install(application) }
        runCatching { ShiiraFeedback.init(application) }
        runCatching {
            com.skonester.shiira.browser.browser.WebNotificationManager.init(application, settings.value)
        }
        repository.setActiveProfile(activeProfile.value.id)
        com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.activeProfileId = activeProfile.value.id
        (accountProvider as? RealShiiraAccountProvider)?.setActiveProfile(activeProfile.value.id)
        viewModelScope.launch {
            settings.collect { currentSettings ->
                com.skonester.shiira.browser.browser.WebNotificationManager.updateSettings(currentSettings)
            }
        }
        viewModelScope.launch {
            sitePermissionDecisions.collect { decisions ->
                val blocked = decisions
                    .filter { it.permission == SitePermission.NOTIFICATIONS && !it.granted }
                    .map { it.origin }
                    .toSet()
                com.skonester.shiira.browser.browser.WebNotificationManager.updateBlockedHosts(blocked)
            }
        }
        viewModelScope.launch {
            profileAccounts.collect { accountMap ->
                accountMap.forEach { (profileId, acc) ->
                    if (acc.isSignedIn && acc.displayName.isNotBlank()) {
                        profileStore.syncAccountNameToProfile(profileId, acc.displayName)
                    }
                }
            }
        }
        watchArc()
        watchDownloads()
        viewModelScope.launch(com.skonester.shiira.browser.browser.ShiiraCrashGuardian.coroutineExceptionHandler("VM_INIT")) {
            runCatching { repository.ensureDefaultShortcuts(activeProfile.value.id) }
                .onFailure { com.skonester.shiira.browser.browser.ShiiraCrashGuardian.recordNonFatal("SEED_SHORTCUTS", it, application) }

            val safeBootActive = com.skonester.shiira.browser.browser.ShiiraCrashGuardian.consumeSafeRecoveryBootFlag()
            val wipeSavedTabsAfterCrash = com.skonester.shiira.browser.browser.ShiiraCrashGuardian.consumeSafeModeWipeTabsFlag(application)
            if (safeBootActive || wipeSavedTabsAfterCrash) {
                com.skonester.shiira.browser.data.BrowserProfileStore.clearAllSavedTabsSync(application)
                runCatching { database.browserDao().clearAllSavedTabsEveryProfile() }
                    .onFailure { com.skonester.shiira.browser.browser.ShiiraCrashGuardian.recordNonFatal("SAFE_MODE_WIPE_TABS", it, application) }
            }
            if (safeBootActive) {
                isInitialTabsRestored = true
                showSnackbar("Safe Recovery Mode: started with a clean tab after previous crash")
                return@launch
            }

            // Ensure any pending Clear Data on Exit cleanup finishes before restoring saved tabs.
            runCatching {
                com.skonester.shiira.browser.browser.ExitDataCleaner.runStartupRecoveryCleanupIfNeeded(application)
            }

            val saved = runCatching { repository.loadSavedTabs(activeProfile.value.id) }
                .onFailure { com.skonester.shiira.browser.browser.ShiiraCrashGuardian.recordNonFatal("LOAD_SAVED_TABS", it, application) }
                .getOrDefault(emptyList())

            val restoredStateMap = saved.mapNotNull { entity ->
                entity.sessionStateJson?.takeIf { it.isNotBlank() }?.let { entity.tabId to it }
            }.toMap()
            if (restoredStateMap.isNotEmpty()) {
                tabSerializedStates.putAll(restoredStateMap)
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.restoreSerializedStates(restoredStateMap)
            }

            val restoredFromRoom = saved.map {
                BrowserTab(
                    id = it.tabId,
                    url = it.url,
                    title = it.title,
                    isIncognito = false,
                    isDesktopSite = it.isDesktopSite,
                    groupName = it.groupName,
                    groupColor = it.groupColor,
                    isSecure = it.url.startsWith("https://", ignoreCase = true),
                    lastAccessedAt = it.lastAccessedAt
                )
            }

            val restored = if (restoredFromRoom.isNotEmpty()) {
                restoredFromRoom
            } else {
                runCatching {
                    profileStore.loadTabsForProfile(activeProfile.value.id)
                        .filter { !it.isIncognito }
                }.getOrDefault(emptyList())
            }

            if (restored.isNotEmpty()) {
                val restoredIds = restored.map { it.id }.toSet()
                val startupExtraTabs = _tabs.value.filter { tab ->
                    tab.id !in restoredIds && (!tab.isNewTab || tab.isIncognito)
                }
                val merged = restored + startupExtraTabs
                _tabs.value = merged
                _activeTabId.value = startupExtraTabs.lastOrNull()?.id
                    ?: restored.maxByOrNull { it.lastAccessedAt }?.id
                    ?: restored.last().id
                isInitialTabsRestored = true
                pruneInactiveTabsIfEnabled()
                persistNormalTabs()
                launch(Dispatchers.IO) {
                    val activeId = _activeTabId.value
                    val recentTabs = merged
                        .filter { !it.isNewTab && !it.isIncognito }
                        .sortedByDescending { if (it.id == activeId) Long.MAX_VALUE else it.lastAccessedAt }
                        .take(24)
                    val thumbMap = recentTabs.mapNotNull { tab ->
                        val bmp = runCatching { thumbnails.loadWithFallback(tab.id, tab.url) }.getOrNull()
                        if (bmp != null) tab.id to bmp else null
                    }.toMap()
                    if (thumbMap.isNotEmpty()) {
                        _tabs.update { current ->
                            current.map { tab ->
                                val bmp = thumbMap[tab.id]
                                if (bmp != null && tab.thumbnail == null) tab.copy(thumbnail = bmp) else tab
                            }
                        }
                    }
                    runCatching { thumbnails.prune(merged.map { it.id }.toSet()) }
                }
            } else {
                isInitialTabsRestored = true
            }
        }
    }

    internal fun getString(resId: Int, vararg formatArgs: Any): String {
        val app = getApplication<Application>()
        return if (formatArgs.isEmpty()) app.getString(resId) else app.getString(resId, *formatArgs)
    }

    internal fun updateTab(tabId: String, transform: (BrowserTab) -> BrowserTab) {
        _tabs.update { list ->
            list.map { if (it.id == tabId) transform(it) else it }
        }
    }

    fun lockIncognitoTabsIfEnabled() {
        if (settings.value.lockIncognitoOnLeave && _tabs.value.any { it.isIncognito }) {
            _isIncognitoLocked.value = true
        }
    }

    fun unlockIncognitoTabs() {
        _isIncognitoLocked.value = false
    }

    fun switchToNormalTabFromIncognitoLock() {
        val normalTab = _tabs.value.lastOrNull { !it.isIncognito }
        if (normalTab != null) {
            _activeTabId.value = normalTab.id
            _overlay.value = BrowserOverlay.None
        } else {
            val fresh = BrowserTab(isIncognito = false)
            _tabs.update { it + fresh }
            _activeTabId.value = fresh.id
            _overlay.value = BrowserOverlay.None
            persistNormalTabs()
        }
    }

    internal fun onSessionStatePersisted(tabId: String, serializedState: String) {
        val tab = _tabs.value.firstOrNull { it.id == tabId }
        if (tab != null && tab.isIncognito) return
        if (serializedState.isBlank()) return
        tabSerializedStates[tabId] = serializedState
        persistNormalTabs()
    }

    internal fun persistNormalTabs() {
        if (!isInitialTabsRestored || com.skonester.shiira.browser.browser.ExitDataCleaner.isExiting) return
        persistTabsJob?.cancel()
        persistTabsJob = viewModelScope.launch(Dispatchers.IO) {
            if (com.skonester.shiira.browser.browser.ExitDataCleaner.isExiting) return@launch
            val current = _tabs.value
            val profileId = activeProfile.value.id
            val validIds = current.filter { !it.isIncognito }.map { it.id }.toSet()
            tabSerializedStates.keys.retainAll(validIds)
            val liveExported = com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
                .exportSerializedSessionStates(validIds)
            val combinedStates = HashMap<String, String>(tabSerializedStates.size + liveExported.size).apply {
                putAll(tabSerializedStates)
                putAll(liveExported)
            }
            tabSerializedStates.putAll(combinedStates)
            runCatching { profileStore.saveTabsForProfile(profileId, current) }
            runCatching { repository.persistOpenTabs(current, profileId, combinedStates) }
        }
    }

    override fun onCleared() {
        val cb = connectivityNetworkCallback
        if (cb != null) {
            connectivityNetworkCallback = null
            connectivityCallbackRegistered = false
            runCatching {
                val cm = getApplication<Application>()
                    .getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
                cm?.unregisterNetworkCallback(cb)
            }
        }
        _pendingPermission.value?.let { pending ->
            _pendingPermission.value = null
            runCatching { pending.onResult(false) }
        }
        while (pendingPermissionQueue.isNotEmpty()) {
            val queued = pendingPermissionQueue.removeFirst()
            runCatching { queued.onResult(false) }
        }
        _pendingExternalAppPrompt.value = null
        pendingExternalAppQueue.clear()
        autoSyncJob?.cancel()
        persistTabsJob?.cancel()
        profileSwitchJob?.cancel()
        arc.flush()
        super.onCleared()
    }
}

/** A main-frame load failure shown over the page instead of a blank screen. */
data class PageError(
    val tabId: String,
    val url: String,
    val message: String,
    val isSslError: Boolean
)

/** A permission request waiting for the user's answer. */
data class PendingSitePermission(
    val tabId: String,
    val origin: String,
    val permission: SitePermission,
    val onResult: (Boolean) -> Unit
)

/** A download awaiting user filename confirmation when "Ask where to save" is enabled. */
data class PendingDownloadConfirmRequest(
    val suggestedFileName: String,
    val url: String,
    val mimeType: String,
    val sizeBytes: Long,
    val onConfirm: (String) -> Unit,
    val onCancel: () -> Unit
)
