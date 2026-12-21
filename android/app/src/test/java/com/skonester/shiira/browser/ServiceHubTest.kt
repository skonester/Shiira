package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.BrowserOverlay
import com.skonester.shiira.browser.data.ServiceId
import com.skonester.shiira.browser.ui.screens.ServiceNavAction
import com.skonester.shiira.browser.ui.screens.classifyServiceNavigation
import com.skonester.shiira.browser.ui.screens.isShiiraServiceHost
import com.skonester.shiira.browser.ui.screens.stripServiceEmbedParam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceHubTest {

    @Test
    fun mailServiceIsOnlyInitialServiceWithEmbedUrl() {
        assertEquals(
            listOf(ServiceId.MAIL, ServiceId.ACCOUNTS, ServiceId.DRIVE, ServiceId.NOTES, ServiceId.PAY),
            ServiceId.entries
        )
        assertEquals("Mail", ServiceId.MAIL.title)
        assertEquals("https://mail.bansify.com/?embed=1", ServiceId.MAIL.url)
        assertEquals("Accounts", ServiceId.ACCOUNTS.title)
        assertEquals("https://accounts.bansify.com/?embed=1", ServiceId.ACCOUNTS.url)
        assertEquals("Drive", ServiceId.DRIVE.title)
        assertEquals("https://drive.bansify.com/?embed=1", ServiceId.DRIVE.url)
        assertEquals("Notes", ServiceId.NOTES.title)
        assertEquals("https://notes.bansify.com/?embed=1", ServiceId.NOTES.url)
        assertEquals("Pay", ServiceId.PAY.title)
        assertEquals("https://pay.bansify.com/?embed=1", ServiceId.PAY.url)
        assertEquals(ServiceId.MAIL, BrowserOverlay.Service(ServiceId.MAIL).id)
    }

    @Test
    fun shiiraHostsStayInsideContainer() {
        assertTrue(isShiiraServiceHost("bansify.com"))
        assertTrue(isShiiraServiceHost("mail.bansify.com"))
        assertTrue(isShiiraServiceHost("accounts.bansify.com"))
        assertTrue(isShiiraServiceHost("API.SUB.BANSIFY.COM"))

        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://mail.bansify.com/?embed=1")
        )
        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://accounts.bansify.com/oauth/authorize?client_id=browser")
        )
        assertEquals(
            ServiceNavAction.AllowInContainer,
            classifyServiceNavigation("https://bansify.com/privacy")
        )
    }

    @Test
    fun nonShiiraHostsOpenInRealBrowserTab() {
        assertFalse(isShiiraServiceHost("evilbansify.com"))
        assertFalse(isShiiraServiceHost("bansify.com.evil.org"))
        assertFalse(isShiiraServiceHost("google.com"))
        assertFalse(isShiiraServiceHost(""))
        assertFalse(isShiiraServiceHost(null))

        assertEquals(
            ServiceNavAction.OpenInBrowserTab("https://github.com/skonester/shiira/browser"),
            classifyServiceNavigation("https://github.com/skonester/shiira/browser")
        )
        assertEquals(
            ServiceNavAction.OpenInBrowserTab("https://evilbansify.com/phish"),
            classifyServiceNavigation("https://evilbansify.com/phish")
        )
    }

    @Test
    fun mailtoAndTelOpenExternalSystemHandler() {
        assertEquals(
            ServiceNavAction.OpenExternalScheme("mailto:support@bansify.com"),
            classifyServiceNavigation("mailto:support@bansify.com")
        )
        assertEquals(
            ServiceNavAction.OpenExternalScheme("tel:+911234567890"),
            classifyServiceNavigation("tel:+911234567890")
        )
    }

    @Test
    fun stripServiceEmbedParamRemovesEmbedFlagCleanly() {
        assertEquals(
            "https://mail.bansify.com/",
            stripServiceEmbedParam("https://mail.bansify.com/?embed=1")
        )
        assertEquals(
            "https://mail.bansify.com/?folder=inbox",
            stripServiceEmbedParam("https://mail.bansify.com/?embed=1&folder=inbox")
        )
        assertEquals(
            "https://mail.bansify.com/?folder=inbox",
            stripServiceEmbedParam("https://mail.bansify.com/?folder=inbox&embed=1")
        )
        assertEquals(
            "https://mail.bansify.com/inbox",
            stripServiceEmbedParam("https://mail.bansify.com/inbox")
        )
    }
}
