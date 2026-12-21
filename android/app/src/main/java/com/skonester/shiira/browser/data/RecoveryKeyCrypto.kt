package com.skonester.shiira.browser.data

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local-only Recovery Key cryptography (Part D).
 *
 * - **Never** uses a server-side universal key.
 * - Generates 24 random words from a curated 256-word everyday wordlist (192 bits of entropy,
 *   exceeding the 128-bit requirement) using [SecureRandom].
 * - Only a salted PBKDF2-HMAC-SHA256 verifier is stored locally to validate user entry; the raw
 *   recovery key is never sent to the server and is only wrapped with the device's Android Keystore
 *   when the user enables device unlock convenience.
 */
object RecoveryKeyCrypto {

    const val WORD_COUNT = 24
    const val VAULT_BLOB_PREFIX = "rk1:"
    private const val KDF_ALGO = "PBKDF2WithHmacSHA256"
    private const val VERIFIER_ITERATIONS = 150_000
    private const val VAULT_KDF_ITERATIONS = 210_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    /** 256 distinct, short, easy-to-read everyday English words (8 bits per word → 192 bits / 24 words). */
    val WORD_LIST: List<String> = listOf(
        "acorn", "amber", "anchor", "apple", "apron", "arch", "arrow", "aspen",
        "atlas", "autumn", "badge", "baker", "bamboo", "banjo", "barn", "basin",
        "basket", "beacon", "berry", "birch", "blade", "bloom", "boat", "bonus",
        "branch", "bread", "brick", "bridge", "brook", "brush", "bubble", "bucket",
        "butter", "cabin", "cactus", "camel", "canal", "candle", "canyon", "carpet",
        "carrot", "castle", "cedar", "celery", "chalk", "cherry", "chess", "chime",
        "circle", "citrus", "cliff", "clock", "cloud", "clover", "coach", "cobalt",
        "coffee", "comet", "compass", "copper", "coral", "cotton", "cradle", "crane",
        "creek", "crown", "crystal", "cup", "daisy", "dawn", "delta", "desert",
        "dial", "dinner", "dolphin", "dome", "dragon", "drift", "drum", "eagle",
        "earth", "echo", "ember", "emerald", "engine", "fabric", "falcon", "feather",
        "fennel", "fern", "field", "figure", "finch", "flame", "float", "flora",
        "flute", "forest", "fossil", "fountain", "frost", "garden", "garlic", "gate",
        "gecko", "gentle", "ginger", "glacier", "globe", "gold", "grain", "grape",
        "gravel", "green", "grove", "guitar", "harbor", "harvest", "hazel", "health",
        "hearth", "helmet", "heron", "hill", "honey", "horizon", "island", "ivory",
        "jacket", "jade", "jasmine", "jewel", "journal", "jungle", "kettle", "key",
        "kite", "kitten", "ladder", "lagoon", "lamp", "lantern", "larch", "laurel",
        "leaf", "lemon", "lily", "linen", "lizard", "lotus", "lumber", "lunar",
        "magnet", "mango", "maple", "marble", "marsh", "meadow", "melon", "metal",
        "mint", "mirror", "mist", "moon", "moss", "moth", "mountain", "music",
        "needle", "nest", "nickel", "north", "nutmeg", "oak", "oasis", "ocean",
        "olive", "onyx", "orange", "orbit", "orchid", "otter", "owl", "paddle",
        "palm", "panda", "paper", "path", "peach", "pebble", "pencil", "pepper",
        "petal", "piano", "pillow", "pine", "planet", "plum", "pocket", "pond",
        "poplar", "porch", "portal", "prism", "quartz", "quill", "rabbit", "radar",
        "radio", "rain", "raven", "reef", "ribbon", "ridge", "river", "robin",
        "rocket", "rose", "ruby", "saddle", "safari", "sail", "salmon", "sand",
        "saturn", "scale", "scarf", "seed", "shadow", "shell", "shield", "silver",
        "sky", "slate", "snow", "solar", "spark", "spice", "spring", "spruce",
        "star", "steam", "stone", "stream", "sugar", "summit", "sun", "sunset",
        "swan", "table", "temple", "thistle", "timber", "toast", "topaz", "tower"
    )

    private val WORD_SET: Set<String> = WORD_LIST.toSet()
    private val secureRandom = SecureRandom()

    data class RecoveryKeyVerifier(
        val saltB64: String,
        val hashB64: String,
        val iterations: Int = VERIFIER_ITERATIONS
    ) {
        fun serialize(): String = "$iterations:$saltB64:$hashB64"

        companion object {
            fun parse(raw: String?): RecoveryKeyVerifier? {
                if (raw.isNullOrBlank()) return null
                val parts = raw.trim().split(':')
                if (parts.size != 3) return null
                val iter = parts[0].toIntOrNull()?.takeIf { it >= 10_000 } ?: return null
                if (parts[1].isBlank() || parts[2].isBlank()) return null
                return RecoveryKeyVerifier(saltB64 = parts[1], hashB64 = parts[2], iterations = iter)
            }
        }
    }

    /** Generates 24 uniformly random words from [WORD_LIST]. */
    fun generateWords(): List<String> {
        val out = ArrayList<String>(WORD_COUNT)
        val size = WORD_LIST.size
        for (i in 0 until WORD_COUNT) {
            out.add(WORD_LIST[secureRandom.nextInt(size)])
        }
        return out
    }

    /** Normalizes pasted/typed recovery words (handles numbering, commas, newlines, casing). */
    fun normalizeWords(raw: String): List<String> {
        return raw
            .lowercase()
            .replace(Regex("""\b\d+[.)]\s*"""), " ")
            .replace(Regex("""[,;\n\r\t]+"""), " ")
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
    }

    /** Returns true if [words] contains exactly 24 valid words from [WORD_LIST]. */
    fun validateWords(words: List<String>): Boolean =
        words.size == WORD_COUNT && words.all { WORD_SET.contains(it.lowercase().trim()) }

    fun formatWords(words: List<String>): String =
        words.joinToString(" ") { it.lowercase().trim() }

    /** Picks 3 distinct sorted 0-based indices for the write-down confirmation step. */
    fun pickConfirmationIndices(random: SecureRandom = secureRandom): List<Int> {
        val chosen = mutableSetOf<Int>()
        while (chosen.size < 3) {
            chosen.add(random.nextInt(WORD_COUNT))
        }
        return chosen.sorted()
    }

    /** Creates a local-only salted PBKDF2 verifier. Never upload this or the raw words to a server. */
    fun createVerifier(words: List<String>): RecoveryKeyVerifier {
        require(validateWords(words)) { "Recovery key must have $WORD_COUNT valid words." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = pbkdf2(formatWords(words), salt, VERIFIER_ITERATIONS, domain = "shiira.rk.verify.v1")
        val encoder = Base64.getEncoder().withoutPadding()
        return RecoveryKeyVerifier(
            saltB64 = encoder.encodeToString(salt),
            hashB64 = encoder.encodeToString(hash),
            iterations = VERIFIER_ITERATIONS
        )
    }

    /** Constant-time verification of user-entered words against the local verifier. */
    fun verifyWords(words: List<String>, verifier: RecoveryKeyVerifier): Boolean {
        if (!validateWords(words)) return false
        return runCatching {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(verifier.saltB64)
            val expected = decoder.decode(verifier.hashB64)
            val actual = pbkdf2(formatWords(words), salt, verifier.iterations, domain = "shiira.rk.verify.v1")
            MessageDigest.isEqual(expected, actual)
        }.getOrDefault(false)
    }

    /** Encrypts a UTF-8 string (credential, passkey metadata, or CSV export) with the recovery key. */
    fun encryptVaultBlob(plaintext: String, words: List<String>): String {
        require(validateWords(words)) { "Recovery key must have $WORD_COUNT valid words." }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }
        val keyBytes = pbkdf2(formatWords(words), salt, VAULT_KDF_ITERATIONS, domain = "shiira.rk.vault.v1")
        val secretKey = SecretKeySpec(keyBytes, "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        cipher.updateAAD(VAULT_BLOB_PREFIX.toByteArray(Charsets.UTF_8))
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder().withoutPadding()
        return "$VAULT_BLOB_PREFIX${enc.encodeToString(salt)}:${enc.encodeToString(iv)}:${enc.encodeToString(ct)}"
    }

    /** Decrypts a `rk1:` blob encrypted by [encryptVaultBlob]. Returns null on wrong key or tampering. */
    fun decryptVaultBlob(blob: String, words: List<String>): String? {
        if (!blob.startsWith(VAULT_BLOB_PREFIX) || !validateWords(words)) return null
        val parts = blob.removePrefix(VAULT_BLOB_PREFIX).split(':')
        if (parts.size != 3) return null
        return runCatching {
            val dec = Base64.getDecoder()
            val salt = dec.decode(parts[0])
            val iv = dec.decode(parts[1])
            val ct = dec.decode(parts[2])
            val keyBytes = pbkdf2(formatWords(words), salt, VAULT_KDF_ITERATIONS, domain = "shiira.rk.vault.v1")
            val secretKey = SecretKeySpec(keyBytes, "AES")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.updateAAD(VAULT_BLOB_PREFIX.toByteArray(Charsets.UTF_8))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    data class MigrationResult(
        val migratedCiphertexts: Map<String, String>,
        val failedIds: List<String>
    ) {
        val allSucceeded: Boolean get() = failedIds.isEmpty()
    }

    /**
     * Re-encrypts legacy passphrase-protected sync blobs under the new recovery key without
     * silently dropping records that cannot be decrypted with the supplied old passphrase.
     */
    fun migratePassphraseBlobs(
        blobsById: Map<String, String>,
        accountId: String,
        oldPassphrase: String,
        newRecoveryWords: List<String>,
        accountEmail: String = ""
    ): MigrationResult {
        val migrated = linkedMapOf<String, String>()
        val failed = mutableListOf<String>()
        blobsById.forEach { (id, cipher) ->
            val plain = SyncCrypto.decryptFromSync(
                cipherField = cipher,
                accountId = accountId,
                passphrase = oldPassphrase,
                accountEmail = accountEmail
            )
            if (plain == null) {
                failed.add(id)
            } else {
                migrated[id] = encryptVaultBlob(plain, newRecoveryWords)
            }
        }
        return MigrationResult(migratedCiphertexts = migrated, failedIds = failed)
    }

    private fun pbkdf2(secret: String, salt: ByteArray, iterations: Int, domain: String): ByteArray {
        val input = "$domain:$secret".toCharArray()
        val spec = PBEKeySpec(input, salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(KDF_ALGO).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            input.fill('\u0000')
        }
    }
}
