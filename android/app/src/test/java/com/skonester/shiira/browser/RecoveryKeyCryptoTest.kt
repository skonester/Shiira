package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.RecoveryKeyCrypto
import com.skonester.shiira.browser.data.SyncCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecoveryKeyCryptoTest {

    @Test
    fun generateValidateVerifyAndEncryptRoundTrip() {
        val words = RecoveryKeyCrypto.generateWords()
        assertEquals(24, words.size)
        assertEquals(256, RecoveryKeyCrypto.WORD_LIST.toSet().size)
        assertTrue(RecoveryKeyCrypto.validateWords(words))

        val formatted = words.mapIndexed { idx, w -> "${idx + 1}. $w" }.joinToString("\n")
        assertEquals(words, RecoveryKeyCrypto.normalizeWords(formatted))

        val verifier = RecoveryKeyCrypto.createVerifier(words)
        val parsed = RecoveryKeyCrypto.RecoveryKeyVerifier.parse(verifier.serialize())
        assertNotNull(parsed)
        assertTrue(RecoveryKeyCrypto.verifyWords(words, parsed!!))

        val wrong = RecoveryKeyCrypto.generateWords()
        assertFalse(RecoveryKeyCrypto.verifyWords(wrong, parsed))

        val blob = RecoveryKeyCrypto.encryptVaultBlob("{\"u\":\"alice\",\"p\":\"pw\"}", words)
        assertTrue(blob.startsWith(RecoveryKeyCrypto.VAULT_BLOB_PREFIX))
        assertNull(RecoveryKeyCrypto.decryptVaultBlob(blob, wrong))
        assertEquals("{\"u\":\"alice\",\"p\":\"pw\"}", RecoveryKeyCrypto.decryptVaultBlob(blob, words))
    }

    @Test
    fun passphraseMigrationPreservesUnreadableItemIds() {
        val newWords = RecoveryKeyCrypto.generateWords()
        val oldPass = "old-strong-passphrase"
        val goodCipher = SyncCrypto.encryptForSync(
            plaintext = "migrated-secret",
            accountId = "user-1",
            passphrase = oldPass
        )
        val badCipher = "corrupted-or-wrong-key-blob"

        val result = RecoveryKeyCrypto.migratePassphraseBlobs(
            blobsById = mapOf("good" to goodCipher.cipherField, "bad" to badCipher),
            accountId = "user-1",
            oldPassphrase = oldPass,
            newRecoveryWords = newWords
        )

        assertFalse(result.allSucceeded)
        assertEquals(listOf("bad"), result.failedIds)
        val migrated = result.migratedCiphertexts["good"]
        assertNotNull(migrated)
        assertEquals("migrated-secret", RecoveryKeyCrypto.decryptVaultBlob(migrated!!, newWords))
    }
}
