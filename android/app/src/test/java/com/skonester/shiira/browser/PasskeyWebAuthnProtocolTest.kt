package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.PasskeyWebAuthnProtocol
import com.skonester.shiira.browser.data.PasswordVaultHelpers
import com.skonester.shiira.browser.data.PasswordVaultHelpers.PasswordStrength
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PasskeyWebAuthnProtocolTest {

    @Test
    fun rpIdValidationMatchesExactAndParentButRejectsPublicSuffixesAndSpoofs() {
        assertTrue(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("github.com", "https://github.com"))
        assertTrue(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("github.com", "https://gist.github.com"))
        assertTrue(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("localhost", "http://localhost:3000"))

        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("com", "https://github.com"))
        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("co.uk", "https://example.co.uk"))
        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("github.io", "https://user.github.io"))
        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("evil.com", "https://github.com"))
        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("github.com", "http://github.com"))
        assertFalse(PasskeyWebAuthnProtocol.isValidRpIdForOrigin("127.0.0.1", "https://evil.com"))
    }

    @Test
    fun base64UrlNormalizationHandlesPaddingAndStandardAlphabet() {
        assertEquals("ab-c_d", PasskeyWebAuthnProtocol.normalizeBase64Url(" ab+c/d== "))
        assertNotNull(PasskeyWebAuthnProtocol.decodeBase64UrlSafe("ab-c_d"))
    }

    @Test
    fun parseCreationAndBuildFullWebAuthnL3RegistrationJson() {
        val raw = """
            {
              "rp": {"id": "github.com", "name": "GitHub"},
              "user": {"id": "dXNlcjE==", "name": "octocat", "displayName": "The Octocat"},
              "challenge": "Y2hhbGxlbmdl",
              "pubKeyCredParams": [{"type": "public-key", "alg": -7}],
              "excludeCredentials": [{"type": "public-key", "id": "ZXhpc3Rpbmc="}]
            }
        """.trimIndent()
        val parsed = PasskeyWebAuthnProtocol.parseCreationRequest(raw, fallbackOrigin = "https://github.com")
        assertNotNull(parsed)
        assertEquals("github.com", parsed!!.rpId)
        assertEquals("GitHub", parsed.rpName)
        assertEquals("dXNlcjE", parsed.userIdB64Url)
        assertTrue(parsed.supportsEs256)
        assertTrue(parsed.excludeCredentialIds.contains("ZXhpc3Rpbmc"))

        val jsonStr = PasskeyWebAuthnProtocol.buildRegistrationResponseJson(
            credentialIdB64Url = "Y3JlZDE=",
            clientDataJsonBytes = """{"type":"webauthn.create"}""".toByteArray(),
            attestationObjectBytes = byteArrayOf(1, 2, 3),
            authenticatorDataBytes = byteArrayOf(4, 5, 6),
            publicKeySpkiB64Url = "c3BraQ==",
            transports = listOf("internal")
        )
        val obj = JSONObject(jsonStr)
        assertEquals("Y3JlZDE", obj.getString("id"))
        assertEquals("public-key", obj.getString("type"))
        assertEquals("platform", obj.getString("authenticatorAttachment"))
        assertTrue(obj.has("clientExtensionResults"))
        val resp = obj.getJSONObject("response")
        assertEquals(-7, resp.getInt("publicKeyAlgorithm"))
        assertEquals("c3BraQ", resp.getString("publicKey"))
        assertTrue(resp.has("authenticatorData"))
        assertTrue(resp.has("attestationObject"))
        assertEquals("internal", resp.getJSONArray("transports").getString(0))
    }

    @Test
    fun parseAssertionFallsBackToOriginHostAndUsesProvidedClientDataHash() {
        val raw = """
            {
              "challenge": "Y2hhbGxlbmdl",
              "allowCredentials": [{"type": "public-key", "id": "Y3JlZDE="}]
            }
        """.trimIndent()
        val parsed = PasskeyWebAuthnProtocol.parseAssertionRequest(raw, fallbackOrigin = "https://github.com")
        assertNotNull(parsed)
        assertEquals("github.com", parsed!!.rpId)
        assertTrue(parsed.allowCredentialIds.contains("Y3JlZDE"))

        val providedHash = ByteArray(32) { it.toByte() }
        val resolved = PasskeyWebAuthnProtocol.resolveClientDataHash(
            providedClientDataHash = providedHash,
            clientDataJsonBytes = "ignored-placeholder".toByteArray()
        )
        assertArrayEquals(providedHash, resolved)
    }

    @Test
    fun passwordStrengthReuseAndGeneratorWork() {
        assertEquals(PasswordStrength.WEAK, PasswordVaultHelpers.evaluateStrength("123456"))
        assertEquals(PasswordStrength.WEAK, PasswordVaultHelpers.evaluateStrength("aaaaaaaaaaaa"))
        val generated = PasswordVaultHelpers.generateStrongPassword(length = 24, includeDigits = true, includeSymbols = true)
        assertEquals(24, generated.length)
        assertEquals(PasswordStrength.STRONG, PasswordVaultHelpers.evaluateStrength(generated))

        val reused = PasswordVaultHelpers.findReusedCredentialIds(
            mapOf(1L to "SharedPass!9", 2L to "UniqueOne!23", 3L to "SharedPass!9")
        )
        assertEquals(setOf(1L, 3L), reused)
    }
}
