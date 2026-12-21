package com.skonester.shiira.browser.ui.onboarding

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.skonester.shiira.browser.data.BrowserSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Renders every onboarding step. The customize step used to crash with NoSuchMethodError
 * on FlowRow because the app was compiled against Compose 1.7 but GeckoView's dependencies
 * pulled Compose 1.11 onto the runtime classpath. Keep the Compose BOM in line with them.
 */
@RunWith(RobolectricTestRunner::class)
class OnboardingCustomizeStepTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun everyStepRenders() {
        var step by mutableStateOf(OnboardingStep.WELCOME)
        compose.setContent {
            MaterialTheme {
                OnboardingStepContent(
                    step = step,
                    defaultBrowserHeld = false,
                    settings = BrowserSettings(),
                    isDark = false,
                    onUpdateSettings = {}
                )
            }
        }
        OnboardingStep.entries.forEach {
            step = it
            compose.waitForIdle()
        }
        step = OnboardingStep.CUSTOMIZE
        compose.waitForIdle()
        compose.onNodeWithTag("onboarding_search_google").assertExists()
    }
}
