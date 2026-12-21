package com.skonester.shiira.browser.data

import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class EncryptedPassword(
    val cipherBase64: String,
    val ivBase64: String
)

/**
 * Encrypts and decrypts saved website passwords using a 256-bit AES-GCM key backed by the
 * Android Keystore (`AndroidKeyStore`). In local JVM/Robolectric test environments where the
 * hardware keystore provider is unavailable, falls back to an in-memory 256-bit AES key so
 * real AES-GCM encryption is always exercised.
 *
 * Plaintext passwords are never written to disk or logged.
 */
object PasswordCrypto {
    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "shiira_credentials_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    private fun isAndroidKeystoreAvailable(): Boolean =
        java.security.Security.getProvider(ANDROID_KEYSTORE) != null

    @Synchronized
    private fun getOrCreateSecretKey(): SecretKey {
        if (!isAndroidKeystoreAvailable()) {
            // Local JVM / Robolectric test environment without AndroidKeyStore provider.
            return jvmFallbackKey ?: KeyGenerator.getInstance("AES").apply {
                init(256)
            }.generateKey().also { jvmFallbackKey = it }
        }

        var lastError: Throwable? = null
        repeat(2) {
            val keystoreResult = runCatching {
                val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = ks.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
                if (existing != null) {
                    return@runCatching existing.secretKey
                }
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            }
            keystoreResult.getOrNull()?.let { return it }
            lastError = keystoreResult.exceptionOrNull()
        }

        // Fail closed on real Android devices: never silently encrypt with a volatile RAM key
        // that would permanently lose saved passwords/tokens on the next process restart.
        throw IllegalStateException("Android Keystore is temporarily unavailable", lastError)
    }

    fun encrypt(plainPassword: String): EncryptedPassword {
        val key = getOrCreateSecretKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ivBytes = cipher.iv
        val cipherBytes = cipher.doFinal(plainPassword.toByteArray(Charsets.UTF_8))
        return EncryptedPassword(
            cipherBase64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(ivBytes, Base64.NO_WRAP)
        )
    }

    fun decrypt(cipherBase64: String, ivBase64: String): String? {
        if (cipherBase64.isBlank() || ivBase64.isBlank()) return null
        return runCatching {
            val key = getOrCreateSecretKey()
            val ivBytes = Base64.decode(ivBase64, Base64.NO_WRAP)
            val cipherBytes = Base64.decode(cipherBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, ivBytes))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    /**
     * Normalizes a full URL into a canonical `scheme://host[:port]` origin for credential matching.
     * Returns empty string for non-http(s) URLs.
     */
    fun extractOrigin(url: String): String {
        val trimmed = com.skonester.shiira.browser.browser.UrlUtils.normalizeAuthoritySeparators(url)
        if (trimmed.isBlank()) return ""
        return runCatching {
            val uri = Uri.parse(trimmed)
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return ""
            if (scheme != "http" && scheme != "https") return ""
            val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return ""
            val port = uri.port
            if (port > 0 && port != 80 && port != 443) {
                "$scheme://$host:$port"
            } else {
                "$scheme://$host"
            }
        }.getOrDefault("")
    }

    /**
     * Builds JavaScript to fill a user-selected credential into the current page's login form.
     * Never invoked automatically — only executed after an explicit user tap.
     */
    fun buildFillCredentialJs(username: String, plainPassword: String): String {
        val payload = JSONObject().apply {
            put("username", username)
            put("password", plainPassword)
        }.toString()
        return """
            (function() {
                var data = $payload;
                function setNativeValue(el, val) {
                    var setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value');
                    if (setter && setter.set) {
                        setter.set.call(el, val);
                    } else {
                        el.value = val;
                    }
                    el.dispatchEvent(new Event('input', { bubbles: true }));
                    el.dispatchEvent(new Event('change', { bubbles: true }));
                }
                var pwdInputs = document.querySelectorAll('input[type="password"]');
                if (pwdInputs.length === 0) return false;
                var pwdEl = pwdInputs[0];
                var scope = pwdEl.form || document;
                var userInputs = scope.querySelectorAll(
                    'input[type="email"], input[type="text"], input[type="tel"], input:not([type])'
                );
                for (var i = 0; i < userInputs.length; i++) {
                    var u = userInputs[i];
                    if (u !== pwdEl && !u.readOnly && !u.disabled) {
                        setNativeValue(u, data.username);
                        break;
                    }
                }
                setNativeValue(pwdEl, data.password);
                return true;
            })();
        """.trimIndent()
    }
}
