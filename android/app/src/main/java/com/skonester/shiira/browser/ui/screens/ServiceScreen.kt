package com.skonester.shiira.browser.ui.screens

import androidx.compose.material3.MaterialTheme
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.feedback.SoundEvent
import com.skonester.shiira.browser.ui.components.ShiiraPastelPair
import com.skonester.shiira.browser.ui.components.ShiiraPastelPalette
import com.skonester.shiira.browser.ui.components.LocalExpressiveSurfacePastel
import com.skonester.shiira.browser.ui.gecko.PullRefreshGeckoLayout
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import kotlin.math.roundToInt

/**
 * Dispatches back/escape actions into the currently active [ServiceScreen] so hardware keyboard
 * Escape, Android TV remote Back/B buttons, and system Back gestures navigate inside the service
 * GeckoSession history first and close the service container when at the root page.
 */
object ServiceBackDispatcher {
    @Volatile
    var activeBackHandler: (() -> Boolean)? = null
}

private class ServiceLayoutRef {
    var layout: PullRefreshGeckoLayout? = null
}

fun ServiceId.icon(): ImageVector = when (this) {
    ServiceId.MAIL -> Icons.Outlined.MailOutline
    ServiceId.ACCOUNTS -> Icons.Outlined.AccountCircle
    ServiceId.DRIVE -> Icons.Outlined.CloudQueue
    ServiceId.NOTES -> Icons.Outlined.Description
    ServiceId.PAY -> Icons.Outlined.AccountBalanceWallet
}

fun ServiceId.pastel(): ShiiraPastelPair = when (this) {
    ServiceId.MAIL -> ShiiraPastelPalette.Cyan
    ServiceId.ACCOUNTS -> ShiiraPastelPalette.Purple
    ServiceId.DRIVE -> ShiiraPastelPalette.Mint
    ServiceId.NOTES -> ShiiraPastelPalette.Peach
    ServiceId.PAY -> ShiiraPastelPalette.Blue
}

fun ServiceId.labelRes(): Int = when (this) {
    ServiceId.MAIL -> R.string.service_mail
    ServiceId.ACCOUNTS -> R.string.service_accounts
    ServiceId.DRIVE -> R.string.service_drive
    ServiceId.NOTES -> R.string.service_notes
    ServiceId.PAY -> R.string.service_pay
}

fun ServiceId.subtitleRes(): Int = when (this) {
    ServiceId.MAIL -> R.string.service_mail_subtitle
    ServiceId.ACCOUNTS -> R.string.service_accounts_subtitle
    ServiceId.DRIVE -> R.string.service_drive_subtitle
    ServiceId.NOTES -> R.string.service_notes_subtitle
    ServiceId.PAY -> R.string.service_pay_subtitle
}

/**
 * Chrome-less container that hosts first-party Shiira web services (Mail, Accounts, Drive, Notes, Pay)
 * powered by Mozilla GeckoView with zero native top header bar, address bar, or tab strip.
 * Navigation and exit are driven cleanly by Android system back, TV remote back, or keyboard Escape.
 */
@Composable
fun ServiceScreen(
    serviceId: ServiceId,
    activeProfileId: String,
    settings: BrowserSettings,
    onClose: () -> Unit,
    onOpenInRealTab: (String) -> Unit,
    onSitePermissionRequest: (tabId: String, origin: String, permission: com.skonester.shiira.browser.data.SitePermission, onResult: (Boolean) -> Unit) -> Unit = { _, _, _, cb -> cb(false) }
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = serviceId.pastel()
    val canvasBg = if (isDark) ShiiraTokens.DarkBackground else ShiiraTokens.LightBackground
    val accent = MaterialTheme.colorScheme.primary
    val serviceTitle = stringResource(serviceId.labelRes())
    val triggerPx = with(density) { 96.dp.toPx() }.coerceAtLeast(1f)
    val latestOnOpenInRealTab by rememberUpdatedState(onOpenInRealTab)
    val latestOnClose by rememberUpdatedState(onClose)
    val latestOnSitePermissionRequest by rememberUpdatedState(onSitePermissionRequest)

    var currentUrl by remember(serviceId, activeProfileId) { mutableStateOf(serviceId.url) }
    var isInitialLoading by remember(serviceId, activeProfileId) { mutableStateOf(true) }
    var isRefreshing by remember(serviceId, activeProfileId) { mutableStateOf(false) }
    var loadProgress by remember(serviceId, activeProfileId) { mutableIntStateOf(0) }
    var hasError by remember(serviceId, activeProfileId) { mutableStateOf(false) }
    var pullFraction by remember(serviceId, activeProfileId) { mutableFloatStateOf(0f) }
    var retryAttempt by remember(serviceId, activeProfileId) { mutableIntStateOf(0) }
    val layoutRef = remember(serviceId, activeProfileId) { ServiceLayoutRef() }
    val holder = remember(serviceId, activeProfileId) {
        createServiceGeckoHolder(serviceId.url, settings)
    }

    LaunchedEffect(holder, settings) {
        applyServiceSessionSettings(holder, settings)
    }

    LaunchedEffect(serviceId, activeProfileId, holder, retryAttempt) {
        val opened = openAndLoadServiceSession(
            context = context,
            serviceKey = serviceId.name.lowercase(),
            activeProfileId = activeProfileId,
            holder = holder,
            settings = settings,
            onUrlChanged = { url -> currentUrl = url },
            onLoadingStateChange = { loading, progress ->
                loadProgress = progress
                if (!loading || progress >= 85) {
                    isInitialLoading = false
                }
                if (!loading) {
                    isRefreshing = false
                }
            },
            onMainFrameError = {
                isInitialLoading = false
                isRefreshing = false
                hasError = true
            },
            onOpenInRealTab = { externalUrl ->
                latestOnOpenInRealTab(externalUrl)
            },
            onSitePermissionRequest = { tabId, origin, perm, cb ->
                latestOnSitePermissionRequest(tabId, origin, perm, cb)
            }
        )
        if (opened) {
            layoutRef.layout?.let { attachServiceGeckoView(holder, it) }
        }
    }

    fun triggerReload() {
        ShiiraFeedback.event(SoundEvent.PULL_REFRESH)
        val session = holder.session
        if (session == null || !session.isOpen) {
            hasError = false
            isInitialLoading = true
            isRefreshing = false
            retryAttempt += 1
            return
        }
        if (hasError) {
            hasError = false
            isInitialLoading = true
            isRefreshing = false
            runCatching { session.loadUri(currentUrl.ifBlank { serviceId.url }) }
                .onFailure {
                    isInitialLoading = false
                    hasError = true
                }
        } else {
            isRefreshing = true
            runCatching { session.reload() }
                .onFailure {
                    isRefreshing = false
                    hasError = true
                }
        }
    }

    fun handleBack(): Boolean {
        val session = holder.session
        if (!hasError && holder.canGoBack && session != null && session.isOpen) {
            runCatching { session.goBack() }
        } else {
            latestOnClose()
        }
        return true
    }

    SideEffect {
        ServiceBackDispatcher.activeBackHandler = { handleBack() }
    }

    DisposableEffect(holder) {
        onDispose {
            ServiceBackDispatcher.activeBackHandler = null
            destroyServiceGeckoHolder(holder, layoutRef.layout)
            layoutRef.layout = null
        }
    }

    BackHandler { handleBack() }

    CompositionLocalProvider(LocalExpressiveSurfacePastel provides pastel) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = canvasBg,
            modifier = Modifier
                .fillMaxSize()
                .testTag("service_screen_${serviceId.name.lowercase()}")
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(canvasBg)
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                AndroidView(
                    factory = { ctx ->
                        PullRefreshGeckoLayout(ctx, useTextureView = false).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            layoutRef.layout = this
                        }
                    },
                    update = { layout ->
                        layoutRef.layout = layout
                        layout.pullRefreshEnabled = !hasError && !isInitialLoading && !isRefreshing
                        layout.isAtTopProvider = { holder.scrollY <= 0 }
                        layout.onPullChanged = { pullPx, _ ->
                            pullFraction = (pullPx / triggerPx).coerceIn(0f, 1.35f)
                        }
                        layout.onRefreshTriggered = { triggerReload() }
                        attachServiceGeckoView(holder, layout)
                    },
                    onRelease = { layout ->
                        if (layoutRef.layout === layout) {
                            layoutRef.layout = null
                        }
                        runCatching {
                            val session = holder.session
                            if (session != null && layout.geckoView.session === session) {
                                layout.geckoView.releaseSession()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("service_gecko_container")
                )

                // Accent-colored pull-to-refresh indicator
                if (isRefreshing || pullFraction > 0.05f) {
                    val yOffsetPx = if (isRefreshing) {
                        52
                    } else {
                        (pullFraction.coerceIn(0f, 1.2f) * 86f).roundToInt()
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isDark) ShiiraTokens.DarkContainerHigh else ShiiraTokens.LightContainer,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset { IntOffset(0, yOffsetPx) }
                            .size(40.dp)
                            .border(
                                1.dp,
                                accent.copy(alpha = 0.28f),
                                CircleShape
                            )
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    color = accent,
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                CircularProgressIndicator(
                                    progress = { pullFraction.coerceIn(0f, 1f) },
                                    color = accent,
                                    trackColor = accent.copy(alpha = 0.18f),
                                    strokeWidth = 2.6.dp,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Native loading skeleton in our canvas colour — never a blank white flash
                AnimatedVisibility(
                    visible = isInitialLoading && !hasError,
                    enter = fadeIn(tween(120)),
                    exit = fadeOut(tween(220))
                ) {
                    ServiceLoadingSkeleton(
                        canvasBg = canvasBg,
                        isDark = isDark,
                        pastel = pastel
                    )
                }

                // Native error card — never shows a raw browser error page
                AnimatedVisibility(
                    visible = hasError,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(120))
                ) {
                    ServiceErrorCard(
                        serviceTitle = serviceTitle,
                        canvasBg = canvasBg,
                        isDark = isDark,
                        pastel = pastel,
                        onRetry = { triggerReload() }
                    )
                }
            }
        }
    }
}
