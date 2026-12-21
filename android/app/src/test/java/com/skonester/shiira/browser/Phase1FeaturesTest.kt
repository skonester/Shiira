package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.BrowserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Phase1FeaturesTest {

    @Test
    fun `new installs use the Shiira Night desktop theme, not wallpaper colours`() {
        val settings = BrowserSettings()
        assertFalse(settings.useDynamicColor)
        assertEquals(com.skonester.shiira.browser.data.AccentPalette.SHIIRA_NIGHT, settings.accentPalette)
        assertEquals(com.skonester.shiira.browser.data.BrowserThemeStyle.SIMPLE, settings.themeStyle)
    }
}
