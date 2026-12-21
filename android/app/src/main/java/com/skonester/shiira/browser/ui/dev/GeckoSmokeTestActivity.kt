package com.skonester.shiira.browser.ui.dev

import android.os.Bundle
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
import com.skonester.shiira.browser.ui.theme.ShiiraBrowserTheme
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/**
 * Phase 1.4 Real Mozilla GeckoView Smoke Test Activity.
 *
 * Verifies that the native Mozilla GeckoRuntime (`libmozglue.so` / `libxul.so`) initializes
 * cleanly, opens a real [GeckoSession], attaches to an Android [GeckoView], and renders
 * a live webpage using Quantum/SpiderMonkey.
 */
class GeckoSmokeTestActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val initialUrl = intent?.getStringExtra(EXTRA_TEST_URL) ?: DEFAULT_SMOKE_TEST_URL
        setContent {
            ShiiraBrowserTheme {
                GeckoSmokeTestScreen(
                    initialUrl = initialUrl,
                    onBack = { finish() }
                )
            }
        }
    }

    companion object {
        const val EXTRA_TEST_URL = "extra_test_url"
        const val DEFAULT_SMOKE_TEST_URL = "https://example.com"
    }
}

@Composable
private fun GeckoSmokeTestScreen(
    initialUrl: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var statusText by remember { mutableStateOf("Initializing GeckoRuntime...") }
    var pageTitle by remember { mutableStateOf("") }
    var currentUrl by remember { mutableStateOf(initialUrl) }
    var progress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isPass by remember { mutableStateOf(false) }
    var isFailed by remember { mutableStateOf(false) }
    var isSecure by remember { mutableStateOf(false) }

    val runtime = remember {
        GeckoRuntimeProvider.get(context)
    }

    val geckoSession = remember(runtime) {
        if (runtime == null) {
            isFailed = true
            isLoading = false
            statusText = "INIT FAILED: ${GeckoRuntimeProvider.lastError.value ?: "GeckoRuntime unavailable"}"
            null
        } else {
            runCatching {
                GeckoSession().apply {
                    contentDelegate = object : GeckoSession.ContentDelegate {
                        override fun onTitleChange(session: GeckoSession, title: String?) {
                            pageTitle = title.orEmpty()
                            if (pageTitle.isNotBlank() && !isFailed) {
                                isPass = true
                                statusText = "PASS: $pageTitle"
                            }
                        }
                    }
                    navigationDelegate = object : GeckoSession.NavigationDelegate {
                        override fun onLocationChange(
                            session: GeckoSession,
                            url: String?,
                            perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>,
                            hasUserGesture: Boolean
                        ) {
                            if (!url.isNullOrBlank()) {
                                currentUrl = url
                            }
                        }
                    }
                    progressDelegate = object : GeckoSession.ProgressDelegate {
                        override fun onPageStart(session: GeckoSession, url: String) {
                            isLoading = true
                            progress = 10
                            statusText = "Loading $url..."
                        }

                        override fun onProgressChange(session: GeckoSession, progressVal: Int) {
                            progress = progressVal.coerceIn(0, 100)
                        }

                        override fun onSecurityChange(
                            session: GeckoSession,
                            securityInfo: GeckoSession.ProgressDelegate.SecurityInformation
                        ) {
                            isSecure = securityInfo.isSecure
                        }

                        override fun onPageStop(session: GeckoSession, success: Boolean) {
                            isLoading = false
                            progress = 100
                            if (success) {
                                isPass = true
                                val resolvedTitle = pageTitle.ifBlank { currentUrl }
                                statusText = "PASS: $resolvedTitle"
                            } else if (!isPass) {
                                isFailed = true
                                statusText = "LOAD FAILED: $currentUrl"
                            }
                        }
                    }
                    open(runtime)
                    loadUri(initialUrl)
                }
            }.onFailure { t ->
                isFailed = true
                isLoading = false
                statusText = "INIT FAILED: ${t.javaClass.simpleName}: ${t.message}"
            }.getOrNull()
        }
    }

    DisposableEffect(geckoSession) {
        onDispose {
            runCatching { geckoSession?.close() }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gecko_smoke_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = Color(0xFFFF8A65).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = "GECKO ${GeckoEngineController.GECKO_RELEASE_VERSION}",
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFFF7043),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Text(
                                text = "GeckoView Smoke Test",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isFailed) {
                                    Icons.Outlined.ErrorOutline
                                } else if (isPass) {
                                    Icons.Outlined.CheckCircle
                                } else {
                                    Icons.Outlined.Security
                                },
                                contentDescription = null,
                                tint = when {
                                    isFailed -> MaterialTheme.colorScheme.error
                                    isPass -> Color(0xFF4ADE80)
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = when {
                                    isFailed -> MaterialTheme.colorScheme.error
                                    isPass -> Color(0xFF22C55E)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("gecko_smoke_status_text")
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            if (geckoSession != null) {
                                isFailed = false
                                isLoading = true
                                statusText = "Reloading $currentUrl..."
                                runCatching { geckoSession.reload() }
                            }
                        },
                        enabled = geckoSession != null,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("gecko_smoke_reload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = "Reload GeckoSession"
                        )
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(
                        progress = { (progress / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (geckoSession != null) {
                AndroidView(
                    factory = { ctx ->
                        GeckoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            setSession(geckoSession)
                        }
                    },
                    onRelease = { view ->
                        runCatching { view.releaseSession() }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gecko_smoke_geckoview")
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Native GeckoRuntime failed to initialize on this device/ABI. Please check ABI compatibility or restart Shiira.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
