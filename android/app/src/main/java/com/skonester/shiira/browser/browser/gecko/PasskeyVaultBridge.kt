package com.skonester.shiira.browser.browser.gecko

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.UserNotAuthenticatedException
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.PasskeyCrypto
import com.skonester.shiira.browser.data.PasskeyEntity
import com.skonester.shiira.browser.data.PasskeyWebAuthnProtocol
import com.skonester.shiira.browser.data.RoomPasskeyStore
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Coordinates in-browser WebAuthn passkey ceremonies between GeckoView's built-in
 * `passkey_bridge.js` content script, Shiira's Room + Android Keystore vault, and the
 * Chrome/Bitwarden-style [com.skonester.shiira.browser.ui.components.PasskeyPromptSheet].
 *
 * Works across Android 8.0–16+ even when Shiira isn't chosen in OS Credential Provider settings
 * and even when Google Password Manager rejects third-party browser `setOrigin()` requests.
 */
object PasskeyVaultBridge {

    sealed interface PendingPasskeyPrompt {
        val requestId: String
        val origin: String
        val rpId: String

        data class Create(
            override val requestId: String,
            override val origin: String,
            override val rpId: String,
            val rpName: String,
            val userName: String,
            val userDisplayName: String,
            val parsed: PasskeyWebAuthnProtocol.CreationRequest
        ) : PendingPasskeyPrompt

        data class Get(
            override val requestId: String,
            override val origin: String,
            override val rpId: String,
            val parsed: PasskeyWebAuthnProtocol.AssertionRequest,
            val candidates: List<PasskeyEntity>
        ) : PendingPasskeyPrompt
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val responseCallbacks = ConcurrentHashMap<String, (JSONObject) -> Unit>()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var builtInEnabled: Boolean = true

    private val _pendingPrompt = MutableStateFlow<PendingPasskeyPrompt?>(null)
    val pendingPrompt: StateFlow<PendingPasskeyPrompt?> = _pendingPrompt.asStateFlow()

    fun init(context: Context, enabled: Boolean) {
        appContext = context.applicationContext
        builtInEnabled = enabled
        pushStateToBridge()
    }

    fun setEnabled(enabled: Boolean) {
        builtInEnabled = enabled
        pushStateToBridge()
    }

    fun isDeviceSecure(context: Context? = appContext): Boolean {
        val ctx = context ?: return false
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        return km?.isDeviceSecure == true
    }

    fun currentStateJson(): JSONObject = JSONObject().apply {
        put("enabled", builtInEnabled)
        put("deviceSecure", isDeviceSecure())
    }

    fun pushStateToBridge() {
        EngineCookieSyncBridge.updatePasskeyState(
            enabled = builtInEnabled,
            deviceSecure = isDeviceSecure()
        )
    }

    fun handleCreateRequest(
        requestId: String,
        origin: String,
        requestJson: String,
        reply: (JSONObject) -> Unit
    ) {
        val ctx = appContext
        if (ctx == null || !builtInEnabled || !isDeviceSecure(ctx)) {
            reply(fallbackJson())
            return
        }
        val parsed = PasskeyWebAuthnProtocol.parseCreationRequest(requestJson, fallbackOrigin = origin)
        if (parsed == null) {
            reply(errorJson("SyntaxError", "Invalid passkey creation options."))
            return
        }
        if (!PasskeyWebAuthnProtocol.isValidRpIdForOrigin(parsed.rpId, origin)) {
            reply(errorJson("SecurityError", "This website's RP ID does not match its origin."))
            return
        }
        if (!parsed.supportsEs256) {
            // Site only wants an unsupported algorithm (e.g. RS256); let native/security key handle it.
            reply(fallbackJson())
            return
        }

        scope.launch {
            val db = BrowserDatabase.getInstance(ctx)
            val store = RoomPasskeyStore(db.browserDao())
            if (parsed.excludeCredentialIds.isNotEmpty()) {
                val existing = store.findByRpId(parsed.rpId)
                val alreadyExists = existing.any {
                    parsed.excludeCredentialIds.contains(
                        PasskeyWebAuthnProtocol.normalizeBase64Url(it.credentialId)
                    )
                }
                if (alreadyExists) {
                    reply(
                        errorJson(
                            "InvalidStateError",
                            "A passkey for this account already exists on this device."
                        )
                    )
                    return@launch
                }
            }

            // Cancel any superseded prompt cleanly before presenting the new one.
            _pendingPrompt.value?.let { old ->
                responseCallbacks.remove(old.requestId)?.invoke(
                    errorJson("AbortError", "Superseded by a newer passkey request.")
                )
            }
            responseCallbacks[requestId] = reply
            _pendingPrompt.value = PendingPasskeyPrompt.Create(
                requestId = requestId,
                origin = origin,
                rpId = parsed.rpId,
                rpName = parsed.rpName,
                userName = parsed.userName,
                userDisplayName = parsed.userDisplayName,
                parsed = parsed
            )
        }
    }

    fun handleGetRequest(
        requestId: String,
        origin: String,
        requestJson: String,
        reply: (JSONObject) -> Unit
    ) {
        val ctx = appContext
        if (ctx == null || !builtInEnabled || !isDeviceSecure(ctx)) {
            reply(fallbackJson())
            return
        }
        val parsed = PasskeyWebAuthnProtocol.parseAssertionRequest(requestJson, fallbackOrigin = origin)
        if (parsed == null) {
            reply(errorJson("SyntaxError", "Invalid passkey sign-in options."))
            return
        }
        if (!PasskeyWebAuthnProtocol.isValidRpIdForOrigin(parsed.rpId, origin)) {
            reply(errorJson("SecurityError", "This website's RP ID does not match its origin."))
            return
        }

        scope.launch {
            val db = BrowserDatabase.getInstance(ctx)
            val store = RoomPasskeyStore(db.browserDao())
            val allowNorm = parsed.allowCredentialIds
            val matches = store.findByRpId(parsed.rpId).filter { entity ->
                allowNorm.isEmpty() || allowNorm.contains(
                    PasskeyWebAuthnProtocol.normalizeBase64Url(entity.credentialId)
                )
            }
            if (matches.isEmpty()) {
                // No Shiira passkey for this site — transparently fall back to native/Bitwarden/security key.
                reply(fallbackJson())
                return@launch
            }

            _pendingPrompt.value?.let { old ->
                responseCallbacks.remove(old.requestId)?.invoke(
                    errorJson("AbortError", "Superseded by a newer passkey request.")
                )
            }
            responseCallbacks[requestId] = reply
            _pendingPrompt.value = PendingPasskeyPrompt.Get(
                requestId = requestId,
                origin = origin,
                rpId = parsed.rpId,
                parsed = parsed,
                candidates = matches
            )
        }
    }

    /** Called AFTER the user confirms device unlock / biometric authentication. */
    fun approveCreate(request: PendingPasskeyPrompt.Create) {
        val ctx = appContext ?: return
        val reply = responseCallbacks.remove(request.requestId) ?: return
        _pendingPrompt.value = null
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val generated = PasskeyCrypto.generatePasskeyKey(
                        requireUserAuth = true,
                        authTimeoutSeconds = 30
                    )
                    val authData = PasskeyCrypto.buildRegistrationAuthData(
                        rpId = request.rpId,
                        signCount = 0L,
                        credentialIdBytes = generated.credentialIdBytes,
                        cosePublicKeyBytes = generated.publicKeyCoseBytes,
                        userVerified = true
                    )
                    val attestationObject = PasskeyCrypto.buildNoneAttestationObject(authData)
                    val clientDataJson = PasskeyWebAuthnProtocol.buildClientDataJson(
                        type = "webauthn.create",
                        challengeB64Url = request.parsed.challengeB64Url,
                        origin = request.origin,
                        crossOrigin = false
                    )
                    val db = BrowserDatabase.getInstance(ctx)
                    RoomPasskeyStore(db.browserDao()).save(
                        PasskeyEntity(
                            credentialId = generated.credentialIdB64Url,
                            rpId = request.rpId,
                            rpName = request.rpName,
                            userId = request.parsed.userIdB64Url,
                            userName = request.userName,
                            userDisplayName = request.userDisplayName,
                            keystoreAlias = generated.keystoreAlias,
                            publicKeyCoseB64 = generated.publicKeyCoseB64Url,
                            signCount = 0L
                        )
                    )
                    PasskeyWebAuthnProtocol.buildRegistrationResponseJson(
                        credentialIdB64Url = generated.credentialIdB64Url,
                        clientDataJsonBytes = clientDataJson.toByteArray(Charsets.UTF_8),
                        attestationObjectBytes = attestationObject,
                        authenticatorDataBytes = authData,
                        publicKeySpkiB64Url = generated.publicKeySpkiB64Url,
                        transports = listOf("internal"),
                        authenticatorAttachment = "platform"
                    )
                }
            }
            outcome.onSuccess { credStr ->
                reply(okJson(JSONObject(credStr)))
            }.onFailure { err ->
                reply(
                    errorJson(
                        "NotAllowedError",
                        err.message ?: "Could not create passkey on this device."
                    )
                )
            }
        }
    }

    /** Called AFTER the user confirms device unlock / biometric authentication. */
    fun approveGet(request: PendingPasskeyPrompt.Get, passkey: PasskeyEntity) {
        val ctx = appContext ?: return
        val reply = responseCallbacks.remove(request.requestId) ?: return
        _pendingPrompt.value = null
        scope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val db = BrowserDatabase.getInstance(ctx)
                    val store = RoomPasskeyStore(db.browserDao())
                    val clientDataJson = PasskeyWebAuthnProtocol.buildClientDataJson(
                        type = "webauthn.get",
                        challengeB64Url = request.parsed.challengeB64Url,
                        origin = request.origin,
                        crossOrigin = false
                    )
                    val clientDataBytes = clientDataJson.toByteArray(Charsets.UTF_8)
                    val clientDataHash = PasskeyCrypto.sha256(clientDataBytes)
                    val nextSignCount = store.advanceSignCount(passkey.credentialId)
                        ?: throw IllegalStateException("Could not update passkey counter.")
                    val authData = PasskeyCrypto.buildAssertionAuthData(
                        rpId = passkey.rpId,
                        signCount = nextSignCount,
                        userVerified = true
                    )
                    val signature = PasskeyCrypto.initSignature(passkey.keystoreAlias)
                    val sigBytes = PasskeyCrypto.signAssertion(signature, authData, clientDataHash)
                    PasskeyWebAuthnProtocol.buildAssertionResponseJson(
                        credentialIdB64Url = passkey.credentialId,
                        clientDataJsonBytes = clientDataBytes,
                        authenticatorDataBytes = authData,
                        signatureBytes = sigBytes,
                        userHandleB64Url = passkey.userId,
                        authenticatorAttachment = "platform"
                    )
                }
            }
            outcome.onSuccess { credStr ->
                reply(okJson(JSONObject(credStr)))
            }.onFailure { err ->
                val msg = when (err) {
                    is KeyPermanentlyInvalidatedException ->
                        "This passkey was invalidated after a screen lock or fingerprint change. Delete it and create a new one."
                    is UserNotAuthenticatedException ->
                        "Unlock your device again to use this passkey."
                    else -> err.message ?: "Could not sign in with this passkey."
                }
                reply(errorJson("NotAllowedError", msg))
            }
        }
    }

    fun fallbackToOtherProvider(requestId: String) {
        if (_pendingPrompt.value?.requestId == requestId) {
            _pendingPrompt.value = null
        }
        responseCallbacks.remove(requestId)?.invoke(fallbackJson())
    }

    fun cancel(requestId: String) {
        if (_pendingPrompt.value?.requestId == requestId) {
            _pendingPrompt.value = null
        }
        responseCallbacks.remove(requestId)?.invoke(
            errorJson("NotAllowedError", "Passkey request cancelled.")
        )
    }

    private fun okJson(credential: JSONObject) = JSONObject().apply {
        put("status", "ok")
        put("credential", credential)
    }

    private fun fallbackJson() = JSONObject().apply {
        put("status", "fallback")
    }

    private fun errorJson(name: String, message: String) = JSONObject().apply {
        put("status", "error")
        put("errorName", name)
        put("errorMessage", message)
    }

    @Suppress("unused")
    fun newInternalId(): String = UUID.randomUUID().toString()
}
