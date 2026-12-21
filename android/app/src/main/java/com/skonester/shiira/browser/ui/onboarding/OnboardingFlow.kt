package com.skonester.shiira.browser.ui.onboarding

import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme

/**
 * Checks whether Shiira currently holds the system default browser role.
 */
fun isAlreadyDefaultBrowser(context: Context): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
            if (roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                return true
            }
        }
    }
    val probe = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
    val resolved = runCatching {
        context.packageManager.resolveActivity(probe, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrNull()
    return resolved?.activityInfo?.packageName == context.packageName
}

/**
 * Clean, calm, customizable first-run onboarding flow (up to 5 steps: Welcome,
 * Search & Appearance, Privacy Shields, Default Browser, Ready/Account).
 *
 * Pure Compose.
 */
@Composable
fun OnboardingFlow(
    onFinish: () -> Unit,
    onSignIn: () -> Unit,
    onSetDefaultBrowser: () -> Unit,
    settings: BrowserSettings = BrowserSettings(),
    onUpdateSettings: ((BrowserSettings) -> BrowserSettings) -> Unit = {}
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkBrowserTheme.current
    val initiallyDefaultBrowser = remember { isAlreadyDefaultBrowser(context) }
    var defaultBrowserHeld by remember { mutableStateOf(initiallyDefaultBrowser) }

    val visibleSteps = remember(initiallyDefaultBrowser) {
        buildList {
            add(OnboardingStep.WELCOME)
            add(OnboardingStep.CUSTOMIZE)
            add(OnboardingStep.PRIVACY)
            if (!initiallyDefaultBrowser) {
                add(OnboardingStep.DEFAULT_BROWSER)
            }
            add(OnboardingStep.ACCOUNT)
        }
    }

    var currentStep by rememberSaveable { mutableStateOf(OnboardingStep.WELCOME) }
    val currentIndex = visibleSteps.indexOf(currentStep).coerceAtLeast(0)

    fun goNext() {
        val nextIndex = currentIndex + 1
        if (nextIndex < visibleSteps.size) {
            currentStep = visibleSteps[nextIndex]
        } else {
            onFinish()
        }
    }

    fun goBack() {
        val prevIndex = currentIndex - 1
        if (prevIndex >= 0) {
            currentStep = visibleSteps[prevIndex]
        }
    }

    val roleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        defaultBrowserHeld = isAlreadyDefaultBrowser(context)
        currentStep = OnboardingStep.ACCOUNT
    }

    BackHandler(enabled = currentIndex > 0) {
        goBack()
    }

    fun launchDefaultBrowserRequest() {
        onSetDefaultBrowser()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_BROWSER)) {
                if (roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)) {
                    defaultBrowserHeld = true
                    currentStep = OnboardingStep.ACCOUNT
                    return
                }
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
                runCatching { roleLauncher.launch(intent) }.onFailure {
                    currentStep = OnboardingStep.ACCOUNT
                }
                return
            }
        }
        val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
        currentStep = OnboardingStep.ACCOUNT
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("onboarding_flow_root"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingTopBar(
            currentIndex = currentIndex,
            totalSteps = visibleSteps.size,
            showBack = currentIndex > 0,
            showSkip = currentStep != OnboardingStep.WELCOME && currentStep != OnboardingStep.ACCOUNT,
            onBack = ::goBack,
            onSkip = onFinish
        )

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = currentStep,
                transitionSpec = {
                    fadeIn(tween(220)) togetherWith fadeOut(tween(150))
                },
                label = "onboarding_step_transition",
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
            ) { targetStep ->
                OnboardingStepContent(
                    step = targetStep,
                    defaultBrowserHeld = defaultBrowserHeld,
                    settings = settings,
                    isDark = isDark,
                    onUpdateSettings = onUpdateSettings
                )
            }
        }

        val primaryLabel = when (currentStep) {
            OnboardingStep.WELCOME -> stringResource(R.string.onboarding_get_started)
            OnboardingStep.CUSTOMIZE,
            OnboardingStep.PRIVACY -> stringResource(R.string.onboarding_continue)
            OnboardingStep.DEFAULT_BROWSER -> stringResource(R.string.onboarding_set_default)
            OnboardingStep.ACCOUNT -> stringResource(R.string.account_continue_with_shiira)
        }

        val secondaryLabel = when (currentStep) {
            OnboardingStep.WELCOME -> stringResource(R.string.onboarding_skip_setup)
            OnboardingStep.DEFAULT_BROWSER -> stringResource(R.string.onboarding_not_now)
            OnboardingStep.ACCOUNT -> stringResource(R.string.onboarding_start_offline)
            else -> null
        }

        val secondaryTestTag = when (currentStep) {
            OnboardingStep.DEFAULT_BROWSER -> "onboarding_not_now_button"
            else -> "onboarding_skip_button"
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom
        ) {
            OnboardingBottomActions(
                primaryLabel = primaryLabel,
                secondaryLabel = secondaryLabel,
                secondaryTestTag = secondaryTestTag,
                onPrimaryClick = {
                    when (currentStep) {
                        OnboardingStep.DEFAULT_BROWSER -> launchDefaultBrowserRequest()
                        OnboardingStep.ACCOUNT -> {
                            onSignIn()
                            onFinish()
                        }
                        else -> goNext()
                    }
                },
                onSecondaryClick = {
                    when (currentStep) {
                        OnboardingStep.DEFAULT_BROWSER -> currentStep = OnboardingStep.ACCOUNT
                        else -> onFinish()
                    }
                }
            )
        }
    }
}
