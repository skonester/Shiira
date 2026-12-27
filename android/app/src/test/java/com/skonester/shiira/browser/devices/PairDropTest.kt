package com.skonester.shiira.browser.devices

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PairDropTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    // The same addresses are expected in tests/pairdrop.test.js.
    @Test
    fun aPageToSendTravelsOnlyAfterTheHash() {
        assertEquals(
            "https://pairdrop.net/?base64text=hash#aHR0cHM6Ly9leGFtcGxlLmNvbS9hP2I9MQ==",
            PairDrop.sendUrl(PairDrop.DEFAULT_SERVER, "https://example.com/a?b=1"),
        )
        assertEquals("https://pairdrop.net/?init=pair", PairDrop.pairUrl(PairDrop.DEFAULT_SERVER))
    }

    @Test
    fun serverAddressesAreCleanedUpAndBadOnesRefused() {
        assertEquals("https://pairdrop.net/", PairDrop.parseServer("pairdrop.net"))
        assertEquals("https://my.host/drop/", PairDrop.parseServer(" https://my.host/drop?x=1#y "))
        assertEquals("http://192.168.1.5:3000/", PairDrop.parseServer("http://192.168.1.5:3000"))
        for (bad in listOf("", null, "javascript:alert(1)", "file:///sdcard/x", "https://user:pass@host/", "not a host")) {
            assertNull(bad, PairDrop.parseServer(bad))
        }
    }

    @Test
    fun theServerSettingIsKeptAndBlankGoesBackToTheDefault() {
        assertEquals(PairDrop.DEFAULT_SERVER, PairDrop.server(context))
        assertTrue(PairDrop.setServer(context, "drop.example.com"))
        assertEquals("https://drop.example.com/", PairDrop.server(context))
        assertFalse(PairDrop.setServer(context, "not a host"))
        assertEquals("https://drop.example.com/", PairDrop.server(context))
        assertTrue(PairDrop.setServer(context, " "))
        assertEquals(PairDrop.DEFAULT_SERVER, PairDrop.server(context))
    }

    @Test
    fun onlyPagesOnTheChosenServerCountAsPairDrop() {
        assertTrue(PairDrop.isPairDropUrl("https://pairdrop.net", PairDrop.DEFAULT_SERVER))
        assertTrue(PairDrop.isPairDropUrl("https://pairdrop.net/?init=pair", PairDrop.DEFAULT_SERVER))
        assertFalse(PairDrop.isPairDropUrl("https://pairdrop.net.evil.com/", PairDrop.DEFAULT_SERVER))
    }

    @Test
    fun webAddressesAreFoundInSharedText() {
        assertEquals("https://example.com/a?b=1", PairDrop.urlInSharedText("Read this https://example.com/a?b=1"))
        assertEquals("https://example.com/x", PairDrop.urlInSharedText("look (https://example.com/x)."))
        assertEquals("https://example.com/a|b[1]", PairDrop.sendableUrl("https://example.com/a|b[1]"))
        for (bad in listOf("just words", "file:///sdcard/secret.txt", null)) assertNull(bad, PairDrop.urlInSharedText(bad))
        assertNull(PairDrop.sendableUrl("https://user:pass@example.com/"))
        assertNull(PairDrop.sendableUrl("shiira://newtab"))
    }

    @Test
    fun oldPeerPayloadKeysAreRemoved() {
        val old = File(context.filesDir, "connect").apply { mkdirs() }
        File(old, "key.pem").writeText("old")
        PairDrop.removeOldDeviceSharing(context)
        assertFalse(old.exists())
    }
}
