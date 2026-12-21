package com.skonester.shiira.browser.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Wraps the user's 24-word recovery key using an Android Keystore AES-256-GCM key so the raw
 * words never sit in plaintext on disk. Device biometric/unlock gating is enforced at the UI
 * and trampoline layers before unwrapping.
 *
 * Also persists the local [VaultSnapshot] (state, salted PBKDF2 verifier, keep-device-only flag)
 * in private app SharedPreferences so the vault UI works offline and before sign-in.
 */
object RecoveryKeyDeviceStore {

    private const val PREFS_NAME = "shiira_recovery_vault_v1"
    private const val KEY_WRAPPED_CIPHER = "wrapped_rk_cipher"
    private const val KEY_WRAPPED_IV = "wrapped_rk_iv"
    private const val KEY_VAULT_STATE = "vault_state"
    private const val KEY_VERIFIER = "rk_verifier"
    private const val KEY_BIOMETRIC_ENABLED = "biometric_unlock_enabled"
    private const val KEY_KEEP_DEVICE_ONLY = "keep_device_only"

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "shiira_recovery_wrap_aes_gcm_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    private fun isAndroidKeystoreAvailable(): Boolean =
        java.security.Security.getProvider(ANDROID_KEYSTORE) != null

    @Synchronized
    private fun getOrCreateWrapKey(): SecretKey {
        if (!isAndroidKeystoreAvailable()) {
            return jvmFallbackKey ?: KeyGenerator.getInstance("AES").apply {
                init(256)
            }.generateKey().also { jvmFallbackKey = it }
        }
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = ks.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun wrapRecoveryWords(words: List<String>): Pair<String, String> {
        require(RecoveryKeyCrypto.validateWords(words)) { "Invalid recovery key words" }
        val key = getOrCreateWrapKey()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val enc = Base64.getEncoder().withoutPadding()
        val ct = cipher.doFinal(RecoveryKeyCrypto.formatWords(words).toByteArray(Charsets.UTF_8))
        return enc.encodeToString(ct) to enc.encodeToString(cipher.iv)
    }

    fun unwrapRecoveryWords(cipherB64: String, ivB64: String): List<String>? {
        if (cipherB64.isBlank() || ivB64.isBlank()) return null
        return runCatching {
            val key = getOrCreateWrapKey()
            val dec = Base64.getDecoder()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, dec.decode(ivB64)))
            val plain = String(cipher.doFinal(dec.decode(cipherB64)), Charsets.UTF_8)
            val words = RecoveryKeyCrypto.normalizeWords(plain)
            if (RecoveryKeyCrypto.validateWords(words)) words else null
        }.getOrNull()
    }

    fun saveSnapshot(context: Context, snapshot: VaultSnapshot, wordsToWrap: List<String>? = null) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
            .putString(KEY_VAULT_STATE, snapshot.state.name)
            .putBoolean(KEY_BIOMETRIC_ENABLED, snapshot.deviceBiometricUnlockEnabled)
            .putBoolean(KEY_KEEP_DEVICE_ONLY, snapshot.keepDeviceOnly)

        val serializedVerifier = snapshot.verifier?.serialize()
        if (serializedVerifier != null) {
            editor.putString(KEY_VERIFIER, serializedVerifier)
        } else {
            editor.remove(KEY_VERIFIER)
        }

        if (wordsToWrap != null && snapshot.hasDeviceWrappedKey) {
            val wrapped = runCatching { wrapRecoveryWords(wordsToWrap) }.getOrNull()
            if (wrapped != null) {
                editor.putString(KEY_WRAPPED_CIPHER, wrapped.first)
                editor.putString(KEY_WRAPPED_IV, wrapped.second)
            }
        } else if (!snapshot.hasDeviceWrappedKey) {
            editor.remove(KEY_WRAPPED_CIPHER).remove(KEY_WRAPPED_IV)
        }
        editor.apply()
    }

    fun loadSnapshot(context: Context): VaultSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val rawState = prefs.getString(KEY_VAULT_STATE, null)
        val state = rawState?.let { runCatching { VaultState.valueOf(it) }.getOrNull() }
            ?: VaultState.NOT_SET_UP
        val verifier = RecoveryKeyCrypto.RecoveryKeyVerifier.parse(prefs.getString(KEY_VERIFIER, null))
        val hasWrapped = !prefs.getString(KEY_WRAPPED_CIPHER, null).isNullOrBlank() &&
            !prefs.getString(KEY_WRAPPED_IV, null).isNullOrBlank()
        val bioEnabled = prefs.getBoolean(KEY_BIOMETRIC_ENABLED, true)
        val keepDeviceOnly = prefs.getBoolean(KEY_KEEP_DEVICE_ONLY, false)
        val resolvedState = if (state == VaultState.UNLOCKED && !hasWrapped && verifier != null) {
            VaultState.LOCKED
        } else {
            state
        }
        return VaultSnapshot(
            state = resolvedState,
            hasDeviceWrappedKey = hasWrapped,
            deviceBiometricUnlockEnabled = bioEnabled,
            verifier = verifier,
            keepDeviceOnly = keepDeviceOnly
        )
    }

    fun loadUnwrappedWords(context: Context): List<String>? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cipher = prefs.getString(KEY_WRAPPED_CIPHER, null) ?: return null
        val iv = prefs.getString(KEY_WRAPPED_IV, null) ?: return null
        return unwrapRecoveryWords(cipher, iv)
    }

    fun clearAll(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
