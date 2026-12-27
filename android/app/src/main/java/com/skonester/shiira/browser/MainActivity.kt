package com.skonester.shiira.browser

import android.app.PendingIntent
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import android.view.KeyboardShortcutGroup
import android.view.Menu
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import com.skonester.shiira.browser.arc.ui.keyboardShortcutGroups
import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import com.skonester.shiira.browser.browser.gecko.GeckoActivityDelegateBridge
import com.skonester.shiira.browser.browser.gecko.PasskeyErrorKind
import com.skonester.shiira.browser.data.ShiiraOAuth
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.ShiiraSounds
import com.skonester.shiira.browser.ui.BrowserApp
import com.skonester.shiira.browser.ui.BrowserShortcutDispatcher
import com.skonester.shiira.browser.ui.tv.TvRemoteInputDispatcher
import com.skonester.shiira.browser.viewmodel.*
import java.util.ArrayDeque
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity(), GeckoActivityDelegateBridge.Host {

    private val viewModel: BrowserViewModel by viewModels()
    private val inFlightGeckoRequestIds = ArrayDeque<Int>()

    private val geckoPendingIntentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val requestId = synchronized(inFlightGeckoRequestIds) {
            inFlightGeckoRequestIds.pollFirst()
        } ?: return@registerForActivityResult
        GeckoActivityDelegateBridge.onPendingIntentResult(
            requestId = requestId,
            resultCode = result.resultCode,
            data = result.data
        )
    }

    override fun launchGeckoPendingIntent(requestId: Int, pendingIntent: PendingIntent) {
        runOnUiThread {
            synchronized(inFlightGeckoRequestIds) {
                inFlightGeckoRequestIds.addLast(requestId)
            }
            runCatching {
                geckoPendingIntentLauncher.launch(
                    IntentSenderRequest.Builder(pendingIntent).build()
                )
            }.onFailure { err ->
                synchronized(inFlightGeckoRequestIds) {
                    inFlightGeckoRequestIds.remove(requestId)
                }
                GeckoActivityDelegateBridge.onPendingIntentLaunchFailed(requestId, err)
            }
        }
    }

    override fun onPasskeyCeremonyError(kind: PasskeyErrorKind, message: String) {
        if (kind.isBenignCancel) return
        val localized = runCatching {
            GeckoActivityDelegateBridge.resolveMessage(this, kind)
        }.getOrDefault(message)
        runOnUiThread {
            viewModel.showSnackbar(message = localized, durationLong = true)
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val hasModifier = event.isCtrlPressed || event.isAltPressed || event.isMetaPressed
        if (hasModifier && BrowserShortcutDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        if (TvRemoteInputDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        if (BrowserShortcutDispatcher.activeHandler?.invoke(event) == true) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** What Android lists when the user presses Meta + / on a keyboard. */
    override fun onProvideKeyboardShortcuts(data: MutableList<KeyboardShortcutGroup>, menu: Menu?, deviceId: Int) {
        super.onProvideKeyboardShortcuts(data, menu, deviceId)
        data += keyboardShortcutGroups(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.decorView.isForceDarkAllowed = false
            }
        }
        runCatching { ShiiraCrashGuardian.install(applicationContext) }
        runCatching {
            val bootCache = applicationContext.getSharedPreferences("shiira_boot_cache", MODE_PRIVATE)
            val cachedTheme = runCatching { bootCache.getString("theme_mode", null) }.getOrNull()
                ?.let { runCatching { com.skonester.shiira.browser.data.ThemeMode.valueOf(it) }.getOrNull() }
                ?: com.skonester.shiira.browser.data.ThemeMode.SYSTEM
            val sysNight = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            val useDarkBoot = when (cachedTheme) {
                com.skonester.shiira.browser.data.ThemeMode.DARK -> true
                com.skonester.shiira.browser.data.ThemeMode.LIGHT -> false
                com.skonester.shiira.browser.data.ThemeMode.SYSTEM -> sysNight
            }
            window.setBackgroundDrawable(
                android.graphics.drawable.ColorDrawable(
                    if (useDarkBoot) 0xFF121118.toInt() else 0xFFF7F5FA.toInt()
                )
            )
        }
        runCatching { ShiiraFeedback.init(applicationContext) }
        runCatching {
            com.skonester.shiira.browser.browser.gecko.ExtensionManager.initCachedCount(applicationContext)
        }
        val exitRecovery = runCatching {
            com.skonester.shiira.browser.browser.ExitDataCleaner.runActivityLaunchCleanupIfNeeded(
                context = applicationContext,
                isFreshLaunch = savedInstanceState == null
            )
        }.getOrDefault(com.skonester.shiira.browser.browser.ExitDataCleaner.ExitCleanupResult())

        // Hand the saved GeckoView states before the first tab is composed, so a
        // rotation or a process restore keeps scroll position, form input and history.
        // Skip restoring stale page state if Clear Data on Exit wiped tabs during startup recovery.
        runCatching {
            if (!ShiiraCrashGuardian.isSafeRecoveryBoot && !exitRecovery.clearedTabs) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.restorePendingStatesFrom(
                    savedInstanceState?.getBundle("gecko_session_state")
                )
            }
        }
        runCatching { enableEdgeToEdge() }
        handleIncomingIntent(intent)

        lifecycleScope.launch {
            delay(250L)
            if (!ShiiraCrashGuardian.isSafeRecoveryBoot &&
                !ShiiraCrashGuardian.isCrashRecoveryProcess(applicationContext)
            ) {
                runCatching {
                    val fastSettings = viewModel.preferences.readFastBootSettings()
                    com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
                        .prewarmIfNeeded(applicationContext, fastSettings)
                }
            }
            delay(1_150L)
            if (!ShiiraCrashGuardian.isSafeRecoveryBoot) {
                runCatching {
                    com.skonester.shiira.browser.browser.gecko.ExtensionManager
                        .scheduleDefaultExtensionsWarmup(applicationContext)
                }
            }
            delay(2_100L)
            ShiiraCrashGuardian.onAppBootHealthy(applicationContext)
        }

        setContent {
            BrowserApp(viewModel = viewModel)
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching {
            GeckoActivityDelegateBridge.attach(this)
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.bindActivity(this)
            com.skonester.shiira.browser.browser.ExitDataCleaner.registerLiveInMemoryClear { clearHistory, clearTabs ->
                viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
            }
            com.skonester.shiira.browser.browser.ExitDataCleaner.markSessionActive(applicationContext)
        }
    }

    override fun onResume() {
        super.onResume()
        ShiiraSounds.isAppInForeground = true
        val activeId = viewModel.activeTabId.value
        runCatching {
            GeckoActivityDelegateBridge.attach(this)
            com.skonester.shiira.browser.browser.gecko.PasskeyVaultBridge.pushStateToBridge()
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.bindActivity(this)
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.onActivityResumed(activeId)
        }
        runCatching { viewModel.onActivityResumed() }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        runCatching {
            val currentSettings = viewModel.settings.value
            if (currentSettings.pipVideoEnabled &&
                viewModel.activeNativeVideoPlayer.value != null &&
                android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O
            ) {
                val params = android.app.PictureInPictureParams.Builder()
                    .setAspectRatio(android.util.Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onPause() {
        ShiiraSounds.isAppInForeground = false
        val currentTab = viewModel.activeTab.value
        val currentSettings = viewModel.settings.value
        // Keep the last visible page as the tab's preview, so the switcher still has a real
        // card after the process is killed in the background.
        runCatching {
            if (!currentTab.isNewTab && !com.skonester.shiira.browser.browser.ExitDataCleaner.isExiting) {
                com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.captureThumbnailAsync(currentTab.id) { bmp ->
                    viewModel.onThumbnailCaptured(currentTab.id, bmp)
                }
            }
        }
        val allowBgMedia = currentSettings.backgroundMediaPlaybackEnabled
        runCatching {
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.onActivityPaused(currentTab.id, allowBgMedia)
        }
        super.onPause()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            runCatching { com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.onActivityStopped() }
            runCatching { com.skonester.shiira.browser.browser.ExitDataCleaner.markSessionBackgrounded() }
            runCatching { viewModel.lockIncognitoTabsIfEnabled() }
            runCatching { viewModel.saveArcNow() }
        }
    }

    override fun onDestroy() {
        runCatching { GeckoActivityDelegateBridge.detach(this) }
        runCatching { com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.unbindActivity(this) }
        if (isFinishing && !isChangingConfigurations) {
            runCatching {
                if (com.skonester.shiira.browser.browser.ExitDataCleaner.isClearOnExitEnabled(applicationContext)) {
                    com.skonester.shiira.browser.browser.ExitDataCleaner.performExitCleanupBlocking(
                        context = applicationContext,
                        onInMemoryClear = { clearHistory, clearTabs ->
                            viewModel.onExitDataCleared(clearHistory = clearHistory, clearTabs = clearTabs)
                        }
                    )
                    applicationContext.stopService(
                        Intent(applicationContext, com.skonester.shiira.browser.browser.ExitCleanupService::class.java)
                    )
                }
            }
        }
        super.onDestroy()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        runCatching {
            val geckoState = Bundle()
            com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry.saveStateTo(
                outState = geckoState,
                activeTabId = viewModel.activeTabId.value
            )
            if (!geckoState.isEmpty) {
                outState.putBundle("gecko_session_state", geckoState)
            }
        }
        super.onSaveInstanceState(outState)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                window.decorView.isForceDarkAllowed = false
            }
        }
        runCatching {
            com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider.onConfigurationChanged(newConfig)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        runCatching {
            // The OAuth redirect can arrive on a cold start too (the system may have killed us
            // while the consent page was open), so it is checked here rather than only in
            // onNewIntent. Opening it as a tab would silently drop the code.
            if (ShiiraOAuth.isCallback(intent?.data)) {
                intent?.data?.let { viewModel.handleShiiraAuthCallback(it) }
                return
            }
            when (intent?.action) {
                com.skonester.shiira.browser.devices.DevicesActionActivity.ACTION_SEND_PAGE -> {
                    viewModel.sendPageToDevice(intent.getStringExtra(Intent.EXTRA_TEXT))
                    return
                }
                com.skonester.shiira.browser.browser.WebNotificationManager.ACTION_OPEN_WEB_NOTIFICATION -> {
                    val key = intent.getStringExtra(
                        com.skonester.shiira.browser.browser.WebNotificationManager.EXTRA_NOTIF_KEY
                    )
                    val sourceUrl = intent.getStringExtra(
                        com.skonester.shiira.browser.browser.WebNotificationManager.EXTRA_SOURCE_URL
                    )
                    com.skonester.shiira.browser.browser.WebNotificationManager.handleNotificationClicked(key)
                    viewModel.focusOrOpenUrlFromNotification(sourceUrl)
                    return
                }
                com.skonester.shiira.browser.browser.WebNotificationManager.ACTION_OPEN_NOTIFICATION_SETTINGS -> {
                    viewModel.openOverlay(
                        com.skonester.shiira.browser.data.BrowserOverlay.Settings(
                            com.skonester.shiira.browser.data.SettingsSubScreen.NOTIFICATIONS
                        )
                    )
                    return
                }
                com.skonester.shiira.browser.browser.WebNotificationManager.ACTION_OPEN_UPDATE_SHEET -> {
                    viewModel.openUpdateSheet()
                    return
                }
            }
            if (intent?.action == Intent.ACTION_VIEW) {
                val rawUrl = intent.dataString?.trim().orEmpty()
                val scheme = intent.data?.scheme?.lowercase().orEmpty()
                val isAllowedWebUrl = (scheme == "http" || scheme == "https") &&
                    rawUrl.isNotBlank() &&
                    rawUrl.length <= 8_192
                if (!isAllowedWebUrl) {
                    viewModel.setStandaloneWebAppMode(false)
                    return
                }
                val isStandaloneApp = runCatching {
                    com.skonester.shiira.browser.ui.isAuthorizedStandaloneWebAppIntent(
                        context = applicationContext,
                        intent = intent,
                        url = rawUrl
                    )
                }.getOrDefault(false)
                viewModel.setStandaloneWebAppMode(isStandaloneApp)
                if (!isStandaloneApp && viewModel.routeIncomingLink(rawUrl)) return
                if (viewModel.settings.value.openExternalLinksInNewTab) {
                    viewModel.createNewTab(url = rawUrl, isIncognito = false)
                } else {
                    viewModel.openUrlInActiveTab(rawUrl)
                }
            }
        }
    }
}
