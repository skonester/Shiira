package com.skonester.shiira.browser.data

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64

/**
 * Hardware-backed WebAuthn / passkey cryptography (Part B).
 *
 * - Keys are generated inside `AndroidKeyStore` (EC P-256 / ES256), never exported.
 * - Requires user authentication (`setUserAuthenticationRequired(true)`) and invalidates the key
 *   if new biometrics are enrolled (`setInvalidatedByBiometricEnrollment(true)`).
 * - Prefers StrongBox (`setIsStrongBoxBacked(true)`) on supported devices (API 28+), falling back
 *   transparently to TEE when StrongBox is unavailable.
 */
object PasskeyCrypto {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_PREFIX = "shiira_passkey_"
    private const val EC_CURVE = "secp256r1"
    private const val SIGN_ALGO = "SHA256withECDSA"

    // Fixed 16-byte AAGUID identifying Shiira passkeys (software/platform authenticator).
    private val SHIIRA_AAGUID = byteArrayOf(
        0x42, 0x41, 0x4E, 0x53, 0x49, 0x46, 0x59, 0x00,
        0x50, 0x41, 0x53, 0x53, 0x4B, 0x45, 0x59, 0x01
    )

    private val secureRandom = SecureRandom()

    data class GeneratedPasskey(
        val credentialIdBytes: ByteArray,
        val credentialIdB64Url: String,
        val keystoreAlias: String,
        val publicKeyCoseBytes: ByteArray,
        val publicKeyCoseB64Url: String,
        val publicKeySpkiB64Url: String
    )

    fun isAndroidKeystoreAvailable(): Boolean =
        java.security.Security.getProvider(ANDROID_KEYSTORE) != null

    fun generateCredentialId(): ByteArray = ByteArray(32).also { secureRandom.nextBytes(it) }

    fun toBase64Url(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun fromBase64Url(value: String): ByteArray =
        Base64.getUrlDecoder().decode(value)

    fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    fun rpIdHashHex(rpId: String): String {
        val digest = sha256(rpId.trim().lowercase().toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Generates an auth-bound EC P-256 passkey keypair in Android Keystore.
     * Preferring StrongBox on API 28+ with graceful fallback to TEE.
     */
    fun generatePasskeyKey(
        requireUserAuth: Boolean = true,
        authTimeoutSeconds: Int = 0
    ): GeneratedPasskey {
        val credIdBytes = generateCredentialId()
        val credIdB64Url = toBase64Url(credIdBytes)
        val alias = "$KEY_PREFIX${credIdB64Url.take(24)}"

        val publicKey: ECPublicKey = if (isAndroidKeystoreAvailable()) {
            try {
                generateInKeystore(alias, useStrongBox = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P, requireUserAuth, authTimeoutSeconds)
            } catch (_: StrongBoxUnavailableException) {
                generateInKeystore(alias, useStrongBox = false, requireUserAuth, authTimeoutSeconds)
            } catch (t: Throwable) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                    t.javaClass.simpleName.contains("StrongBox", ignoreCase = true)
                ) {
                    generateInKeystore(alias, useStrongBox = false, requireUserAuth, authTimeoutSeconds)
                } else {
                    throw t
                }
            }
        } else {
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec(EC_CURVE), secureRandom)
            kpg.generateKeyPair().public as ECPublicKey
        }

        val cose = encodeCoseEc2PublicKey(publicKey)
        val spkiB64 = runCatching { toBase64Url(publicKey.encoded) }.getOrDefault("")
        return GeneratedPasskey(
            credentialIdBytes = credIdBytes,
            credentialIdB64Url = credIdB64Url,
            keystoreAlias = alias,
            publicKeyCoseBytes = cose,
            publicKeyCoseB64Url = toBase64Url(cose),
            publicKeySpkiB64Url = spkiB64
        )
    }

    private fun generateInKeystore(
        alias: String,
        useStrongBox: Boolean,
        requireUserAuth: Boolean,
        authTimeoutSeconds: Int
    ): ECPublicKey {
        val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
        val builder = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
        )
            .setAlgorithmParameterSpec(ECGenParameterSpec(EC_CURVE))
            .setDigests(KeyProperties.DIGEST_SHA256)
            .setInvalidatedByBiometricEnrollment(true)

        if (requireUserAuth) {
            builder.setUserAuthenticationRequired(true)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                builder.setUserAuthenticationParameters(
                    authTimeoutSeconds,
                    KeyProperties.AUTH_BIOMETRIC_STRONG or KeyProperties.AUTH_DEVICE_CREDENTIAL
                )
            } else {
                @Suppress("DEPRECATION")
                builder.setUserAuthenticationValidityDurationSeconds(authTimeoutSeconds.coerceAtLeast(15))
            }
        }
        if (useStrongBox && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            builder.setIsStrongBoxBacked(true)
        }
        kpg.initialize(builder.build())
        return kpg.generateKeyPair().public as ECPublicKey
    }

    fun isKeyAvailable(keystoreAlias: String): Boolean {
        if (!isAndroidKeystoreAvailable() || keystoreAlias.isBlank()) return false
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            ks.containsAlias(keystoreAlias)
        }.getOrDefault(false)
    }

    fun deleteKey(keystoreAlias: String) {
        if (!isAndroidKeystoreAvailable() || keystoreAlias.isBlank()) return
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (ks.containsAlias(keystoreAlias)) {
                ks.deleteEntry(keystoreAlias)
            }
        }
    }

    fun initSignature(keystoreAlias: String): Signature {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val entry = ks.getEntry(keystoreAlias, null) as? KeyStore.PrivateKeyEntry
            ?: throw IllegalStateException("Passkey private key not found on this device.")
        return Signature.getInstance(SIGN_ALGO).apply { initSign(entry.privateKey) }
    }

    fun signAssertion(
        signature: Signature,
        authenticatorData: ByteArray,
        clientDataHash: ByteArray
    ): ByteArray {
        signature.update(authenticatorData)
        signature.update(clientDataHash)
        return signature.sign()
    }

    /** Builds WebAuthn `authenticatorData` for registration (AT + UP + UV flags). */
    fun buildRegistrationAuthData(
        rpId: String,
        signCount: Long,
        credentialIdBytes: ByteArray,
        cosePublicKeyBytes: ByteArray,
        userVerified: Boolean = true
    ): ByteArray {
        val rpHash = sha256(rpId.trim().lowercase().toByteArray(Charsets.UTF_8))
        var flags = 0x01 or 0x40 // UP (0x01) + AT (0x40)
        if (userVerified) flags = flags or 0x04 // UV
        flags = flags or 0x08 // BE (backup eligible) - false? leave off for device-bound unless synced

        val out = ByteArrayOutputStream()
        out.write(rpHash)
        out.write(flags and 0xF7) // strictly device-bound: clear BE bit
        writeUInt32BE(out, signCount)
        out.write(SHIIRA_AAGUID)
        writeUInt16BE(out, credentialIdBytes.size)
        out.write(credentialIdBytes)
        out.write(cosePublicKeyBytes)
        return out.toByteArray()
    }

    /** Builds WebAuthn `authenticatorData` for assertion (UP + UV flags). */
    fun buildAssertionAuthData(
        rpId: String,
        signCount: Long,
        userVerified: Boolean = true
    ): ByteArray {
        val rpHash = sha256(rpId.trim().lowercase().toByteArray(Charsets.UTF_8))
        var flags = 0x01 // UP
        if (userVerified) flags = flags or 0x04 // UV

        val out = ByteArrayOutputStream()
        out.write(rpHash)
        out.write(flags)
        writeUInt32BE(out, signCount)
        return out.toByteArray()
    }

    /** Deterministic CBOR `"none"` attestation object wrapping [authData]. */
    fun buildNoneAttestationObject(authData: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        // map(3)
        out.write(0xA3)
        // "fmt": "none"
        writeCborText(out, "fmt")
        writeCborText(out, "none")
        // "attStmt": {}
        writeCborText(out, "attStmt")
        out.write(0xA0)
        // "authData": bstr
        writeCborText(out, "authData")
        writeCborBytes(out, authData)
        return out.toByteArray()
    }

    /** Encodes an EC P-256 public key as a COSE_Key EC2 map `{1: 2, 3: -7, -1: 1, -2: x32, -3: y32}`. */
    fun encodeCoseEc2PublicKey(pubKey: ECPublicKey): ByteArray {
        val point = pubKey.w
        val x = bigIntToFixed32(point.affineX)
        val y = bigIntToFixed32(point.affineY)
        val out = ByteArrayOutputStream()
        out.write(0xA5) // map(5)
        writeCborInt(out, 1) // kty
        writeCborInt(out, 2) // EC2
        writeCborInt(out, 3) // alg
        writeCborInt(out, -7) // ES256
        writeCborInt(out, -1) // crv
        writeCborInt(out, 1) // P-256
        writeCborInt(out, -2) // x
        writeCborBytes(out, x)
        writeCborInt(out, -3) // y
        writeCborBytes(out, y)
        return out.toByteArray()
    }

    private fun bigIntToFixed32(value: BigInteger): ByteArray {
        val raw = value.toByteArray()
        val out = ByteArray(32)
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> {
                System.arraycopy(raw, 0, out, 32 - raw.size, raw.size)
                out
            }
        }
    }

    private fun writeUInt32BE(out: ByteArrayOutputStream, value: Long) {
        out.write(((value ushr 24) and 0xFF).toInt())
        out.write(((value ushr 16) and 0xFF).toInt())
        out.write(((value ushr 8) and 0xFF).toInt())
        out.write((value and 0xFF).toInt())
    }

    private fun writeUInt16BE(out: ByteArrayOutputStream, value: Int) {
        out.write((value ushr 8) and 0xFF)
        out.write(value and 0xFF)
    }

    private fun writeCborHeader(out: ByteArrayOutputStream, majorType: Int, length: Int) {
        val prefix = majorType shl 5
        when {
            length < 24 -> out.write(prefix or length)
            length < 256 -> {
                out.write(prefix or 24)
                out.write(length)
            }
            length < 65536 -> {
                out.write(prefix or 25)
                writeUInt16BE(out, length)
            }
            else -> {
                out.write(prefix or 26)
                writeUInt32BE(out, length.toLong())
            }
        }
    }

    private fun writeCborInt(out: ByteArrayOutputStream, value: Int) {
        if (value >= 0) {
            writeCborHeader(out, 0, value)
        } else {
            writeCborHeader(out, 1, -1 - value)
        }
    }

    private fun writeCborText(out: ByteArrayOutputStream, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        writeCborHeader(out, 3, bytes.size)
        out.write(bytes)
    }

    private fun writeCborBytes(out: ByteArrayOutputStream, bytes: ByteArray) {
        writeCborHeader(out, 2, bytes.size)
        out.write(bytes)
    }
}
