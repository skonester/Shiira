package com.peerpayload.connect.core

import com.peerpayload.connect.protocol.Identity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.bouncycastle.asn1.edec.EdECObjectIdentifiers
import org.bouncycastle.asn1.x500.X500NameBuilder
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.cert.X509v3CertificateBuilder
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import org.bouncycastle.crypto.util.PrivateKeyInfoFactory
import org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory
import org.bouncycastle.operator.ContentSigner
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.security.SecureRandom
import java.util.Base64
import java.util.Date

// This device's identity on disk (the Android side of
// connect/core/identity.js), in the app's private storage:
//
//   device.crt / device.key  Ed25519 identity (modified for Shiira: made here
//                            with BouncyCastle instead of the engine's keygen)
//   box.key                  raw 32-byte X25519 private key for envelopes
//   profile.json             the display name
//
// Nothing here leaves the device except the public halves, in the card.

internal val store = Json { ignoreUnknownKeys = true; explicitNulls = false; prettyPrint = true }

@Serializable
private data class Profile(val name: String, val createdAt: Long)

class DeviceFiles(val dir: File) {
    val cert = File(dir, "device.crt")
    val key = File(dir, "device.key")
    private val box = File(dir, "box.key")
    private val profile = File(dir, "profile.json")

    fun exists() = listOf(cert, key, box, profile).all { it.isFile }

    fun load(): Identity =
        Identity.fromPem(
            store.decodeFromString<Profile>(profile.readText()).name,
            cert.readText(),
            key.readText(),
            box.readBytes(),
        )

    /** Creates the identity (refuses if one exists). */
    suspend fun create(name: String): Identity {
        val trimmed = name.trim()

        require(!exists()) { "this device already has an identity" }
        require(trimmed.isNotEmpty() && trimmed.toByteArray().size <= 64) { "name must be 1-64 bytes" }

        dir.mkdirs()

        val (certPem, keyPem) = createDeviceCertificate(trimmed)

        writeAtomically(key, keyPem.toByteArray())
        writeAtomically(cert, certPem.toByteArray())
        writeAtomically(box, Identity.newBoxKey().encoded)
        writeAtomically(profile, store.encodeToString(Profile(trimmed, System.currentTimeMillis())).toByteArray())

        return load()
    }
}

/**
 * A new Ed25519 key and self-signed X.509 v3 certificate with [commonName] as
 * its CN, as PEM (certificate, PKCS#8 key). Modified for Shiira: replaces the
 * engine's ppkeygen. Connect peers check only that the certificate parses,
 * holds an Ed25519 key, and that its SHA-256 is the device ID.
 */
fun createDeviceCertificate(commonName: String, now: Long = System.currentTimeMillis()): Pair<String, String> {
    val random = SecureRandom()
    val keys = Ed25519KeyPairGenerator().apply { init(Ed25519KeyGenerationParameters(random)) }.generateKeyPair()
    val private = keys.private as Ed25519PrivateKeyParameters
    val public = keys.public as Ed25519PublicKeyParameters
    val name = X500NameBuilder(BCStyle.INSTANCE).addRDN(BCStyle.CN, commonName).build()
    val serial = BigInteger(1, ByteArray(16).also(random::nextBytes).also { it[0] = (it[0].toInt() and 0x7f).toByte() })
    // RFC 5280 4.1.2.5: 9999-12-31T23:59:59Z means "no expiry".
    val noExpiry = Date(253402300799000L)
    val signer = object : ContentSigner {
        private val buffer = ByteArrayOutputStream()
        override fun getAlgorithmIdentifier() = AlgorithmIdentifier(EdECObjectIdentifiers.id_Ed25519)
        override fun getOutputStream() = buffer
        override fun getSignature(): ByteArray = Ed25519Signer().run {
            init(true, private)
            val tbs = buffer.toByteArray()
            update(tbs, 0, tbs.size)
            generateSignature()
        }
    }
    val certDer = X509v3CertificateBuilder(
        name, serial, Date(now - 60_000), noExpiry, name, SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(public),
    ).build(signer).encoded
    val keyDer = PrivateKeyInfoFactory.createPrivateKeyInfo(private).encoded

    return pem("CERTIFICATE", certDer) to pem("PRIVATE KEY", keyDer)
}

private fun pem(label: String, der: ByteArray): String =
    "-----BEGIN $label-----\n" + Base64.getEncoder().encodeToString(der).chunked(64).joinToString("\n") + "\n-----END $label-----\n"

/** Write to a temp file then rename, so a crash never leaves half a file. */
internal fun writeAtomically(file: File, bytes: ByteArray) {
    val tmp = File(file.parentFile, "${file.name}.tmp")

    tmp.writeBytes(bytes)

    if (!tmp.renameTo(file)) {
        file.delete()
        check(tmp.renameTo(file)) { "couldn't write ${file.name}" }
    }
}
