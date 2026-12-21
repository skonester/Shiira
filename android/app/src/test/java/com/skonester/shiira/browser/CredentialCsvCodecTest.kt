package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.CredentialCsvCodec
import com.skonester.shiira.browser.data.RecoveryKeyCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CredentialCsvCodecTest {

    @Test
    fun importsChromeBitwardenAndLastPassColumnsAndDeduplicatesKeepingNewer() {
        val bitwardenCsv = """
            name,login_uri,login_username,login_password,notes
            GitHub,https://github.com/login,alice,oldpass,work
            GitHub Dup,https://github.com/settings,alice,newpass,latest
            Empty Pass,https://empty.example,bob,,skipme
            Bad App,android://com.example.app,carol,pass,unsupported
        """.trimIndent()

        val summary = CredentialCsvCodec.importCsv(bitwardenCsv, defaultTimestampMs = 1000L)
        assertEquals(1, summary.rows.size)
        assertEquals("https://github.com", summary.rows.first().origin)
        assertEquals("newpass", summary.rows.first().password)
        assertEquals(1, summary.importedCount)
        assertEquals(3, summary.skippedCount)
    }

    @Test
    fun plainCsvRoundTripProducesZeroDuplicatesAgainstExistingTimestamps() {
        val original = listOf(
            CredentialCsvCodec.PlainCredentialRow(
                name = "Example",
                origin = "https://example.com",
                username = "user@example.com",
                password = "p@ss,word\"with\nnewline",
                note = "notes",
                updatedAtMs = 5_000L
            )
        )
        val csv = CredentialCsvCodec.exportPlainCsv(original)
        val firstImport = CredentialCsvCodec.importCsv(csv, defaultTimestampMs = 1_000L)
        assertEquals(1, firstImport.rows.size)
        assertEquals("p@ss,word\"with\nnewline", firstImport.rows.first().password)

        // Existing rows strictly newer than import timestamps are skipped cleanly.
        val existingMap = mapOf(
            CredentialCsvCodec.dedupeKey("https://example.com", "user@example.com") to 9_999L
        )
        val secondImport = CredentialCsvCodec.importCsv(csv, existingKeysToTimestamp = existingMap, defaultTimestampMs = 1_000L)
        assertTrue(secondImport.rows.isEmpty())
        assertEquals(1, secondImport.skippedCount)
    }

    @Test
    fun encryptedCsvExportRoundTripsOnlyWithMatchingRecoveryKey() {
        val words = RecoveryKeyCrypto.generateWords()
        val wrongWords = RecoveryKeyCrypto.generateWords()
        val rows = listOf(
            CredentialCsvCodec.PlainCredentialRow(
                origin = "https://mail.example",
                username = "me@example.com",
                password = "top-secret-value"
            )
        )

        val encrypted = CredentialCsvCodec.exportEncryptedCsv(rows, words)
        assertTrue(encrypted.startsWith(RecoveryKeyCrypto.VAULT_BLOB_PREFIX))
        assertTrue(!encrypted.contains("top-secret-value"))

        assertNull(CredentialCsvCodec.importEncryptedCsv(encrypted, wrongWords))
        val decrypted = CredentialCsvCodec.importEncryptedCsv(encrypted, words)
        assertNotNull(decrypted)
        assertEquals(1, decrypted!!.rows.size)
        assertEquals("top-secret-value", decrypted.rows.first().password)
    }
}
