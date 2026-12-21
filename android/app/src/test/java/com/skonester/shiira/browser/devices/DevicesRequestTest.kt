package com.skonester.shiira.browser.devices

import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DevicesRequestTest {
    @Test
    fun sharedTextWithTitleAndUrlBecomesASend() {
        assertEquals(
            DevicesRequest.Send("https://example.com/a?b=1", "Read this"),
            DevicesRequest.parse("Read this https://example.com/a?b=1", null),
        )
        assertEquals(
            DevicesRequest.Send("https://example.com/x", "Subject wins"),
            DevicesRequest.parse("look (https://example.com/x).", "Subject wins"),
        )
        assertEquals(DevicesRequest.Send("http://example.com/", null), DevicesRequest.parse("  http://example.com/ ", null))
    }

    @Test
    fun nonWebTextIsNotSent() {
        assertEquals(DevicesRequest.Unsupported, DevicesRequest.parse("just words", null))
        assertEquals(DevicesRequest.Unsupported, DevicesRequest.parse("file:///sdcard/secret.txt", null))
        assertEquals(DevicesRequest.Unsupported, DevicesRequest.parse(null, null))
    }

    @Test
    fun pairingLinksArePairRequestsFromViewOrShare() {
        val link = "peerpayload://pair#eyJ2IjoxfQ"
        assertEquals(DevicesRequest.Pair(link), DevicesRequest.from(Intent(Intent.ACTION_VIEW, Uri.parse(link))))
        assertEquals(
            DevicesRequest.Pair(link),
            DevicesRequest.from(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, " $link ")),
        )
        assertEquals(DevicesRequest.Unsupported, DevicesRequest.from(Intent(Intent.ACTION_MAIN)))
    }

    @Test
    fun brokenPairingLinksHaveNoName() {
        assertEquals(null, ShiiraDevices.pairingLinkName("peerpayload://pair#not-a-real-invite"))
    }
}
