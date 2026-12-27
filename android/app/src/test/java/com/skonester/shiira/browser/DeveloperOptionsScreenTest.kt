package com.skonester.shiira.browser

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.BrowserTab
import com.skonester.shiira.browser.data.SettingsSubScreen
import com.skonester.shiira.browser.ui.screens.DeveloperOptionsScreenContent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What the screen says must match the switches: it used to say "on" while everything was off. */
@RunWith(RobolectricTestRunner::class)
class DeveloperOptionsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val banner get() = compose.onNodeWithText("Developer options are on", substring = true)
    private val master get() = compose.onNodeWithTag("dev_master_switch")
    private val shortcut get() = compose.onNodeWithTag("dev_menu_shortcut_switch")

    @Test
    fun theScreenFollowsTheSwitch() {
        var settings by mutableStateOf(BrowserSettings(developerOptionsEnabled = false, showDeveloperToolsInMenu = true))
        compose.setContent {
            MaterialTheme {
                DeveloperOptionsScreenContent(
                    subScreen = SettingsSubScreen.DEVELOPER_OPTIONS,
                    settings = settings,
                    activeTab = BrowserTab(),
                    deviceDefaultUserAgent = "",
                    effectiveUserAgent = "",
                    consoleEntries = emptyList(),
                    devErrorEntries = emptyList(),
                    onBack = {},
                    onNavigateSubScreen = {},
                    onSetMasterEnabled = { settings = settings.copy(developerOptionsEnabled = it) },
                    onSetRemoteDebuggingEnabled = {},
                    onResetDeveloperSettings = {},
                    onEvaluateConsoleSnippet = {},
                    onClearConsole = {},
                    onClearDevErrors = {},
                    onApplyUserAgent = { _, _ -> },
                    onShowSnackbar = {},
                )
            }
        }
        banner.assertDoesNotExist()
        master.assertIsOff()
        shortcut.assertIsOff()

        master.performClick()
        banner.assertExists()
        master.assertIsOn()
        shortcut.assertIsOn()

        master.performClick()
        banner.assertDoesNotExist()
        master.assertIsOff()
        shortcut.assertIsOff()
    }
}
