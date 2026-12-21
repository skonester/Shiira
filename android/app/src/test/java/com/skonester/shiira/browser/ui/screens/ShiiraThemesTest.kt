package com.skonester.shiira.browser.ui.screens

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.platform.testTag
import com.skonester.shiira.browser.data.AccentPalette
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.ThemeMode
import com.skonester.shiira.browser.ui.theme.ShiiraBrowserTheme
import com.skonester.shiira.browser.ui.theme.shiiraDarkScheme
import com.skonester.shiira.browser.ui.theme.shiiraThemeTokens
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The Android app offers the desktop themes, and only those. */
@RunWith(RobolectricTestRunner::class)
class ShiiraThemesTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun darkSchemesUseTheDesktopColours() {
        AccentPalette.entries.forEach { palette ->
            val tokens = shiiraThemeTokens(palette)
            val scheme = shiiraDarkScheme(palette)
            assertEquals(palette.name, tokens.accent, scheme.primary)
            assertEquals(palette.name, tokens.bgPrimary, scheme.background)
            assertEquals(palette.name, tokens.textPrimary, scheme.onSurface)
        }
    }

    @Test
    fun appearanceScreenRendersEveryThemeInLightAndDark() {
        var settings by mutableStateOf(BrowserSettings())
        compose.setContent {
            ShiiraBrowserTheme(themeMode = settings.themeMode, accentPalette = settings.accentPalette) {
                LazyColumn(modifier = androidx.compose.ui.Modifier.testTag("appearance_list")) {
                    settingsAppearanceItems(
                        settings = settings,
                        onNavigateSubScreen = {},
                        onUpdateSettings = { transform -> settings = transform(settings) }
                    )
                }
            }
        }
        compose.onNodeWithText("Shiira Expressive").assertDoesNotExist()
        compose.onAllNodesWithTag("expressive_color_dynamic").assertCountEquals(0)
        for (mode in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            settings = settings.copy(themeMode = mode)
            AccentPalette.entries.forEach { palette ->
                val tag = "shiira_theme_${palette.name.lowercase()}"
                compose.onNodeWithTag("appearance_list").performScrollToNode(hasTestTag(tag))
                compose.onNodeWithTag(tag).performClick()
                compose.waitForIdle()
                assertEquals(palette, settings.accentPalette)
            }
        }
    }
}
