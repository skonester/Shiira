package com.skonester.shiira.browser

import com.skonester.shiira.browser.sync.SyncApi
import com.skonester.shiira.browser.sync.SyncApiException
import com.skonester.shiira.browser.sync.SyncErrorKind
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SyncErrorHandlingTest {

    @Test
    fun parseErrorPayload_extractsJsonErrorAndMessage() {
        val ex = SyncApi.parseErrorPayload(
            code = 503,
            text = """{"error":"auth_service_unavailable","message":"Shiira Accounts is temporarily unavailable."}""",
            prefix = "Sync API"
        )
        assertEquals(503, ex.statusCode)
        assertEquals("auth_service_unavailable", ex.errorCode)
        assertTrue(ex.message.contains("auth_service_unavailable"))
        assertTrue(ex.message.contains("503"))
    }

    @Test
    fun parseErrorPayload_handlesHtmlOrPlainTextWithoutLeakingBody() {
        val ex = SyncApi.parseErrorPayload(
            code = 403,
            text = "<html><body>Just a moment...</body></html>",
            prefix = "Sync API"
        )
        assertEquals(403, ex.statusCode)
        assertEquals(null, ex.errorCode)
        assertTrue(ex.message.contains("HTTP 403"))
    }

    @Test
    fun classifySyncError_distinguishesAllFailureKinds() {
        assertEquals(
            SyncErrorKind.AUTH_EXPIRED,
            SyncApi.classifySyncError(SyncApiException(401, "unauthorized", "401")).kind
        )
        assertEquals(
            SyncErrorKind.AUTH_UNAVAILABLE,
            SyncApi.classifySyncError(SyncApiException(503, "auth_service_unavailable", "503")).kind
        )
        assertEquals(
            SyncErrorKind.FORBIDDEN,
            SyncApi.classifySyncError(SyncApiException(403, "forbidden", "403")).kind
        )
        assertEquals(
            SyncErrorKind.RATE_LIMITED,
            SyncApi.classifySyncError(SyncApiException(429, "rate_limited", "429")).kind
        )
        assertEquals(
            SyncErrorKind.PAYLOAD_TOO_LARGE,
            SyncApi.classifySyncError(SyncApiException(413, "payload_too_large", "413")).kind
        )
        assertEquals(
            SyncErrorKind.SERVER_ERROR,
            SyncApi.classifySyncError(SyncApiException(500, "server_error", "500")).kind
        )
        assertEquals(
            SyncErrorKind.NETWORK_ERROR,
            SyncApi.classifySyncError(IOException("Unable to resolve host")).kind
        )
        assertEquals(
            SyncErrorKind.NO_CATEGORIES,
            SyncApi.classifySyncError(IllegalArgumentException("No sync category enabled")).kind
        )
    }

    @Test
    fun chunkPushPayloads_splitsLargeCollectionsWithinServerLimits() {
        val bookmarks = List(1205) { i ->
            SyncApi.PushBookmark("bm_$i", "https://example.com/$i", "Title $i", "", false, i.toLong())
        }
        val tabs = List(450) { i ->
            SyncApi.PushTab("tab_$i", "https://example.com/t/$i", "Tab $i", i, false, i.toLong())
        }
        val creds = List(10) { i ->
            SyncApi.PushCredential("cr_$i", "https://example.com", "user$i", "e2e2:x", "iv", false, i.toLong())
        }

        val chunks = SyncApi.chunkPushPayloads(bookmarks, tabs, creds)
        assertEquals(3, chunks.size)
        assertEquals(500, chunks[0].bookmarks.size)
        assertEquals(500, chunks[1].bookmarks.size)
        assertEquals(205, chunks[2].bookmarks.size)
        assertEquals(200, chunks[0].tabs.size)
        assertEquals(200, chunks[1].tabs.size)
        assertEquals(50, chunks[2].tabs.size)
        assertEquals(10, chunks[0].credentials.size)
        assertTrue(chunks[1].credentials.isEmpty())
    }

    @Test
    fun chunkPushPayloads_returnsSingleEmptyChunkWhenAllEmpty() {
        val chunks = SyncApi.chunkPushPayloads(emptyList(), emptyList(), emptyList())
        assertEquals(1, chunks.size)
        assertTrue(chunks[0].bookmarks.isEmpty())
        assertTrue(chunks[0].tabs.isEmpty())
        assertTrue(chunks[0].credentials.isEmpty())
        assertTrue(chunks[0].shortcuts.isEmpty())
        assertTrue(chunks[0].autofill.isEmpty())
    }

    @Test
    fun chunkPushPayloads_chunksShortcutsAndAutofillAtServerCap() {
        val shortcuts = List(620) { i ->
            SyncApi.PushShortcut("sc_$i", "https://example.com/s/$i", "Site $i", 0L, i, false, i.toLong())
        }
        val autofill = List(1100) { i ->
            SyncApi.PushAutofill("af_$i", "Address", "e2e2:cipher_$i", "iv_$i", "address", false, i.toLong())
        }

        val chunks = SyncApi.chunkPushPayloads(
            bookmarks = emptyList(),
            tabs = emptyList(),
            credentials = emptyList(),
            shortcuts = shortcuts,
            autofill = autofill
        )
        assertEquals(3, chunks.size)
        assertEquals(500, chunks[0].shortcuts.size)
        assertEquals(120, chunks[1].shortcuts.size)
        assertTrue(chunks[2].shortcuts.isEmpty())
        assertEquals(500, chunks[0].autofill.size)
        assertEquals(500, chunks[1].autofill.size)
        assertEquals(100, chunks[2].autofill.size)
    }

    @Test
    fun autofillE2eEncryptDecryptRoundTrip_neverExposesPlaintext() {
        val original = com.skonester.shiira.browser.data.SavedAddress(
            id = "addr_secret_1",
            fullName = "Priya Sharma",
            street = "42 MG Road Apartment 9B",
            city = "Jaipur",
            state = "Rajasthan",
            postalCode = "302001",
            phone = "+919876543210",
            email = "priya.sharma@example.com",
            updatedAt = 1_750_000_000_000L
        )
        val encoded = com.skonester.shiira.browser.data.SavedAddressStore.encodeForSync(original)
        val env = com.skonester.shiira.browser.data.SyncCrypto.encryptForSync(
            plaintext = encoded,
            accountId = "user_42",
            passphrase = "correct-horse-battery-staple",
            accountEmail = "priya.sharma@example.com"
        )

        assertTrue(env.cipherField.startsWith(com.skonester.shiira.browser.data.SyncCrypto.ENVELOPE_V2_PREFIX))
        assertTrue(env.ivField.isNotBlank())
        assertTrue(!env.cipherField.contains("Priya"))
        assertTrue(!env.cipherField.contains("MG Road"))
        assertTrue(!env.cipherField.contains("9876543210"))
        assertTrue(!env.cipherField.contains("priya.sharma@example.com"))

        // Wrong passphrase must fail cleanly.
        val wrong = com.skonester.shiira.browser.data.SyncCrypto.decryptFromSync(
            cipherField = env.cipherField,
            accountId = "user_42",
            passphrase = "wrong-passphrase",
            accountEmail = "priya.sharma@example.com"
        )
        assertEquals(null, wrong)

        // Matching passphrase round-trips every field accurately.
        val decrypted = com.skonester.shiira.browser.data.SyncCrypto.decryptFromSync(
            cipherField = env.cipherField,
            accountId = "user_42",
            passphrase = "correct-horse-battery-staple",
            accountEmail = "priya.sharma@example.com"
        )
        val restored = com.skonester.shiira.browser.data.SavedAddressStore.decodeFromSync(
            json = requireNotNull(decrypted),
            fallbackId = "fallback",
            updatedAt = original.updatedAt
        )
        assertEquals(original, restored)
    }
}
