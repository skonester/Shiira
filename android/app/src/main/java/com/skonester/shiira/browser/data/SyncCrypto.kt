package com.skonester.shiira.browser.data

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Portable cross-device end-to-end encryption for Shiira Sync.
 *
 * Local passwords on disk remain encrypted with the hardware-backed Android Keystore key
 * ([PasswordCrypto]). Because Android Keystore keys are non-exportable and bound to a single
 * device, sending their raw ciphertext to the cloud makes synced passwords unreadable on every
 * other device.
 *
 * [SyncCrypto] solves this cleanly:
 * - On push: decrypt from local Keystore -> re-encrypt with a PBKDF2-HMAC-SHA256 + AES-256-GCM
 *   envelope (`e2e1:<saltB64>:<ivB64>:<cipherB64>`) derived from the user's Sync Passphrase (if
 *   configured) or a portable account-scoped key material.
 * - On pull: decrypt the portable envelope -> re-encrypt into the receiving device's local
 *   Android Keystore before writing to Room.
 *
 * The sync server only ever receives opaque ciphertext and never learns the passphrase or plaintext.
 */
object SyncCrypto {

    const val ENVELOPE_PREFIX = "e2e1:"
    const val ENVELOPE_V2_PREFIX = "e2e2:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS_V1 = 120_000
    private const val KDF_ITERATIONS_V2 = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val DEFAULT_KEY_DOMAIN_V1 = "shiira.sync.portable.v1"
    private const val DEFAULT_KEY_DOMAIN_V2 = "shiira.sync.portable.v2"

    private val secureRandom = SecureRandom()

    data class SyncEnvelope(
        val cipherField: String,
        val ivField: String
    )

    fun isPortableEnvelope(cipherField: String): Boolean =
        cipherField.startsWith(ENVELOPE_V2_PREFIX) || cipherField.startsWith(ENVELOPE_PREFIX)

    /**
     * Encrypts [plaintext] into a portable `e2e2:<salt>:<iv>:<cipher>` envelope using
     * PBKDF2-HMAC-SHA256 (210k iterations) + AES-256-GCM with account-bound AAD.
     * Both [SyncEnvelope.cipherField] and [SyncEnvelope.ivField] are populated so the
     * existing D1 `credentials(password_cipher, iv)` columns stay schema-compatible.
     */
    fun encryptForSync(
        plaintext: String,
        accountId: String,
        passphrase: String? = null,
        accountEmail: String = ""
    ): SyncEnvelope {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val secretKey = deriveKeyV2(accountId, accountEmail, passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildV2Aad(accountId))
        val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return SyncEnvelope(
            cipherField = "$ENVELOPE_V2_PREFIX$saltB64:$ivB64:$cipherB64",
            ivField = ivB64
        )
    }

    /**
     * Decrypts a portable `e2e2:` or legacy `e2e1:` envelope back to plaintext. Returns null
     * if the envelope is malformed or the passphrase/account binding does not match.
     */
    fun decryptFromSync(
        cipherField: String,
        accountId: String,
        passphrase: String? = null,
        accountEmail: String = ""
    ): String? {
        if (cipherField.startsWith(ENVELOPE_V2_PREFIX)) {
            val payload = cipherField.removePrefix(ENVELOPE_V2_PREFIX)
            val parts = payload.split(':')
            if (parts.size != 3) return null
            val primary = decryptV2Parts(parts, accountId, accountEmail, passphrase)
            if (primary != null) return primary
            if (accountEmail.isNotBlank() && passphrase.isNullOrBlank()) {
                return decryptV2Parts(parts, accountId, "", passphrase)
            }
            return null
        }
        if (cipherField.startsWith(ENVELOPE_PREFIX)) {
            val payload = cipherField.removePrefix(ENVELOPE_PREFIX)
            val parts = payload.split(':')
            if (parts.size != 3) return null
            return runCatching {
                val salt = Base64.decode(parts[0], Base64.NO_WRAP)
                val iv = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
                val secretKey = deriveKeyV1(accountId, passphrase, salt)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
                String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            }.getOrNull()
        }
        return null
    }

    private fun decryptV2Parts(
        parts: List<String>,
        accountId: String,
        accountEmail: String,
        passphrase: String?
    ): String? = runCatching {
        val salt = Base64.decode(parts[0], Base64.NO_WRAP)
        val iv = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipherBytes = Base64.decode(parts[2], Base64.NO_WRAP)
        val secretKey = deriveKeyV2(accountId, accountEmail, passphrase, salt)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(buildV2Aad(accountId))
        String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
    }.getOrNull()

    /**
     * Deterministic SHA-256 hex digest (first 24 hex chars = 96 bits) used for stable,
     * collision-resistant cross-device sync record IDs instead of local Room auto-increment IDs.
     */
    fun stableHashId(prefix: String, vararg parts: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        parts.forEachIndexed { idx, part ->
            if (idx > 0) digest.update(0)
            digest.update(part.trim().toByteArray(Charsets.UTF_8))
        }
        val bytes = digest.digest()
        val hex = StringBuilder(24)
        for (i in 0 until 12) {
            hex.append(String.format("%02x", bytes[i]))
        }
        return "${prefix}_$hex"
    }

    private fun buildV2Aad(accountId: String): ByteArray {
        val cleanAccount = accountId.trim().ifBlank { "default" }
        return "$ENVELOPE_V2_PREFIX$cleanAccount".toByteArray(Charsets.UTF_8)
    }

    private fun deriveKeyV2(
        accountId: String,
        accountEmail: String,
        passphrase: String?,
        salt: ByteArray
    ): SecretKeySpec {
        val cleanAccount = accountId.trim().ifBlank { "default" }
        val cleanEmail = accountEmail.trim().lowercase()
        val secretInput = if (!passphrase.isNullOrBlank()) {
            "passphrase.v2:$cleanAccount:${passphrase.trim()}"
        } else {
            "$DEFAULT_KEY_DOMAIN_V2:$cleanAccount:$cleanEmail"
        }
        val spec = PBEKeySpec(secretInput.toCharArray(), salt, KDF_ITERATIONS_V2, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun deriveKeyV1(accountId: String, passphrase: String?, salt: ByteArray): SecretKeySpec {
        val cleanAccount = accountId.trim().ifBlank { "default" }
        val secretInput = if (!passphrase.isNullOrBlank()) {
            "passphrase:$cleanAccount:${passphrase.trim()}"
        } else {
            "$DEFAULT_KEY_DOMAIN_V1:$cleanAccount"
        }
        val spec = PBEKeySpec(secretInput.toCharArray(), salt, KDF_ITERATIONS_V1, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(KDF_ALGORITHM)
            val keyBytes = factory.generateSecret(spec).encoded
            SecretKeySpec(keyBytes, "AES")
        } finally {
            spec.clearPassword()
        }
    }
}
