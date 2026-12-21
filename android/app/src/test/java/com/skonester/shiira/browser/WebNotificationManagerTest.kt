package com.skonester.shiira.browser

import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.WebNotificationManager
import com.skonester.shiira.browser.data.BrowserSettings
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebNotificationManagerTest {

    @Test
    fun `ensureChannels registers high, silent, and update channels`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WebNotificationManager.init(context, BrowserSettings())

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val high = nm.getNotificationChannel(WebNotificationManager.CHANNEL_WEB_HIGH)
        val silent = nm.getNotificationChannel(WebNotificationManager.CHANNEL_WEB_SILENT)
        val updates = nm.getNotificationChannel(WebNotificationManager.CHANNEL_APP_UPDATES)

        assertNotNull(high)
        assertNotNull(silent)
        assertNotNull(updates)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, high!!.importance)
        assertEquals(NotificationManager.IMPORTANCE_LOW, silent!!.importance)
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, updates!!.importance)
    }

    @Test
    fun `extractHost and normalizeHost clean origins and subdomains safely`() {
        assertEquals("news.ycombinator.com", WebNotificationManager.extractHost("https://News.YCombinator.com/item?id=1"))
        assertEquals("example.com", WebNotificationManager.normalizeHost("  WWW.Example.COM "))
        assertEquals("", WebNotificationManager.extractHost(""))
    }

    @Test
    fun `formatDirectionalText applies RTL and LTR marks`() {
        assertEquals("\u200Fمرحبا", WebNotificationManager.formatDirectionalText("مرحبا", "rtl"))
        assertEquals("\u200EHello", WebNotificationManager.formatDirectionalText("Hello", "LTR"))
        assertEquals("Plain", WebNotificationManager.formatDirectionalText("Plain", null))
    }

    @Test
    fun `buildSafeVibratePattern bounds pulse count and duration`() {
        val pattern = WebNotificationManager.buildSafeVibratePattern(
            intArrayOf(120, 9999, 50, -20, 100, 100, 100, 100, 100, 100)
        )
        assertEquals(9, pattern.size)
        assertArrayEquals(longArrayOf(0L, 120L, 600L, 50L, 0L, 100L, 100L, 100L, 100L), pattern)
        assertTrue(WebNotificationManager.buildSafeVibratePattern(intArrayOf()).isEmpty())
    }

    @Test
    fun `updateBlockedHosts and updateSettings handle clean state transitions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        WebNotificationManager.init(context, BrowserSettings())
        WebNotificationManager.updateBlockedHosts(setOf("www.spam.example", "ads.test"))
        WebNotificationManager.updateSettings(BrowserSettings(notificationsEnabled = false))
        WebNotificationManager.clearPrivateNotifications()
        WebNotificationManager.clearRecentNotifications()
        assertTrue(WebNotificationManager.recentNotifications.value.isEmpty())
    }
}
