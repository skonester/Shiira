package com.skonester.shiira.browser.autofill

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.UserNotAuthenticatedException
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CreatePasswordResponse
import androidx.credentials.CreatePublicKeyCredentialRequest
import androidx.credentials.CreatePublicKeyCredentialResponse
import androidx.credentials.GetCredentialResponse
import androidx.credentials.GetPasswordOption
import androidx.credentials.GetPublicKeyCredentialOption
import androidx.credentials.PasswordCredential
import androidx.credentials.PublicKeyCredential
import androidx.credentials.exceptions.CreateCredentialCancellationException
import androidx.credentials.exceptions.CreateCredentialUnknownException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialUnknownException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.exceptions.domerrors.InvalidStateError
import androidx.credentials.exceptions.domerrors.SecurityError
import androidx.credentials.exceptions.publickeycredential.CreatePublicKeyCredentialDomException
import androidx.credentials.exceptions.publickeycredential.GetPublicKeyCredentialDomException
import androidx.credentials.provider.PendingIntentHandler
import androidx.lifecycle.lifecycleScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasskeyCrypto
import com.skonester.shiira.browser.data.PasskeyEntity
import com.skonester.shiira.browser.data.PasskeyWebAuthnProtocol
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.RoomPasskeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Trampoline activity invoked by Android 14+ Credential Manager when the user selects Shiira to
 * create or assert a **passkey** or **password**.
 *
 * Key fixes for real sites like GitHub:
 * - Resolves Shiira's own signing cert via [PrivilegedOriginHelper] so privileged browser calls
 *   preserve the real website `origin` (`https://github.com`) instead of `android:apk-key-hash:...`.
 * - Signs over `clientDataHash` directly when provided by privileged browsers (never hashes a
 *   fabricated placeholder `clientDataJSON`).
 * - Returns full WebAuthn Level 2/3 registration JSON (`authenticatorData`, `publicKey`,
 *   `publicKeyAlgorithm`, `transports`, `clientExtensionResults`).
 * - Enforces `excludeCredentials` (`InvalidStateError`) and RP-ID scope validation.
 */
@RequiresApi(34)
class CredentialProviderTrampolineActivity : ComponentActivity() {

    private var pendingMode: String? = null

    private val unlockLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            finishWithCancel()
            return@registerForActivityResult
        }
        when (pendingMode) {
            ACTION_CREATE_PASSKEY -> executeCreatePasskey()
            ACTION_GET_PASSKEY -> executeGetPasskey()
            ACTION_CREATE_PASSWORD -> executeCreatePassword()
            ACTION_GET_PASSWORD -> executeGetPassword()
            else -> finishWithCancel()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent?.action
        pendingMode = mode
        if (mode !in SUPPORTED_ACTIONS) {
            finishWithCancel()
            return
        }
        if (mode == ACTION_CREATE_PASSWORD) {
            // Saving a password into the vault does not need unlock gating first if device unlocked.
            executeCreatePassword()
            return
        }
        requireDeviceUnlockAndProceed(mode!!)
    }

    private fun requireDeviceUnlockAndProceed(mode: String) {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure != true) {
            if (mode == ACTION_GET_PASSWORD) {
                executeGetPassword()
            } else {
                failCreateOrGet(getString(R.string.passkey_provider_requires_screen_lock))
            }
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = km.createConfirmDeviceCredentialIntent(
            getString(R.string.passkey_provider_auth_title),
            getString(R.string.passkey_provider_auth_subtitle)
        )
        if (confirmIntent == null) {
            failCreateOrGet(getString(R.string.passkey_provider_requires_screen_lock))
            return
        }
        runCatching {
            unlockLauncher.launch(confirmIntent)
        }.onFailure {
            pendingMode = null
            failCreateOrGet(getString(R.string.passkey_provider_auth_failed))
        }
        pendingMode = mode
    }

    private fun executeCreatePasskey() {
        val providerRequest = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
        val createReq = providerRequest?.callingRequest as? CreatePublicKeyCredentialRequest
        if (createReq == null) {
            failCreateOrGet("Invalid passkey creation request.")
            return
        }
        val resolved = PrivilegedOriginHelper.resolveCallerOrigin(
            context = applicationContext,
            callingAppInfo = providerRequest.callingAppInfo
        )
        val parsed = PasskeyWebAuthnProtocol.parseCreationRequest(
            requestJson = createReq.requestJson,
            fallbackOrigin = resolved.origin
        )
        if (parsed == null) {
            failCreateOrGet("Invalid passkey registration options.")
            return
        }
        if (resolved.isPrivilegedBrowser &&
            !PasskeyWebAuthnProtocol.isValidRpIdForOrigin(parsed.rpId, resolved.origin)
        ) {
            returnCreateException(
                CreatePublicKeyCredentialDomException(
                    SecurityError(),
                    "RP ID does not match website origin."
                )
            )
            return
        }

        val providedHash = createReq.clientDataHash
        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val db = BrowserDatabase.getInstance(applicationContext)
                    val store = RoomPasskeyStore(db.browserDao())

                    if (parsed.excludeCredentialIds.isNotEmpty()) {
                        val existing = store.findByRpId(parsed.rpId)
                        val excluded = existing.any {
                            parsed.excludeCredentialIds.contains(
                                PasskeyWebAuthnProtocol.normalizeBase64Url(it.credentialId)
                            )
                        }
                        if (excluded) {
                            throw CreatePublicKeyCredentialDomException(
                                InvalidStateError(),
                                "A passkey for this account already exists on this device."
                            )
                        }
                    }

                    val generated = PasskeyCrypto.generatePasskeyKey(
                        requireUserAuth = true,
                        authTimeoutSeconds = 30
                    )
                    val authData = PasskeyCrypto.buildRegistrationAuthData(
                        rpId = parsed.rpId,
                        signCount = 0L,
                        credentialIdBytes = generated.credentialIdBytes,
                        cosePublicKeyBytes = generated.publicKeyCoseBytes,
                        userVerified = true
                    )
                    val attestationObject = PasskeyCrypto.buildNoneAttestationObject(authData)
                    val clientDataJson = if (providedHash != null && providedHash.size == 32) {
                        PasskeyWebAuthnProtocol.buildPlaceholderClientDataJson(
                            type = "webauthn.create",
                            challengeB64Url = parsed.challengeB64Url,
                            origin = resolved.origin
                        )
                    } else {
                        PasskeyWebAuthnProtocol.buildClientDataJson(
                            type = "webauthn.create",
                            challengeB64Url = parsed.challengeB64Url,
                            origin = resolved.origin,
                            crossOrigin = false
                        )
                    }

                    store.save(
                        PasskeyEntity(
                            credentialId = generated.credentialIdB64Url,
                            rpId = parsed.rpId,
                            rpName = parsed.rpName,
                            userId = parsed.userIdB64Url,
                            userName = parsed.userName,
                            userDisplayName = parsed.userDisplayName,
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

            outcome.onSuccess { responseJson ->
                val resultIntent = Intent()
                PendingIntentHandler.setCreateCredentialResponse(
                    resultIntent,
                    CreatePublicKeyCredentialResponse(responseJson)
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }.onFailure { err ->
                val ex = when (err) {
                    is CreatePublicKeyCredentialDomException -> err
                    else -> CreateCredentialUnknownException(err.message ?: "Could not save passkey.")
                }
                returnCreateException(ex)
            }
        }
    }

    private fun executeGetPasskey() {
        val providerRequest = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
        val option = providerRequest?.credentialOptions
            ?.filterIsInstance<GetPublicKeyCredentialOption>()
            ?.firstOrNull()
        val credentialId = intent?.getStringExtra(EXTRA_CREDENTIAL_ID).orEmpty()
        if (option == null || credentialId.isBlank()) {
            failCreateOrGet("Invalid passkey sign-in request.")
            return
        }
        val resolved = PrivilegedOriginHelper.resolveCallerOrigin(
            context = applicationContext,
            callingAppInfo = providerRequest.callingAppInfo
        )
        val parsed = PasskeyWebAuthnProtocol.parseAssertionRequest(
            requestJson = option.requestJson,
            fallbackOrigin = resolved.origin
        )
        if (parsed == null) {
            failCreateOrGet("Invalid passkey sign-in options.")
            return
        }
        if (resolved.isPrivilegedBrowser &&
            !PasskeyWebAuthnProtocol.isValidRpIdForOrigin(parsed.rpId, resolved.origin)
        ) {
            returnGetException(
                GetPublicKeyCredentialDomException(
                    SecurityError(),
                    "RP ID does not match website origin."
                )
            )
            return
        }

        val providedHash = option.clientDataHash
        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val db = BrowserDatabase.getInstance(applicationContext)
                    val store = RoomPasskeyStore(db.browserDao())
                    val passkey = store.findByCredentialId(credentialId)
                        ?: throw NoCredentialException("Passkey not found.")

                    val clientDataJson = if (providedHash != null && providedHash.size == 32) {
                        PasskeyWebAuthnProtocol.buildPlaceholderClientDataJson(
                            type = "webauthn.get",
                            challengeB64Url = parsed.challengeB64Url,
                            origin = resolved.origin
                        )
                    } else {
                        PasskeyWebAuthnProtocol.buildClientDataJson(
                            type = "webauthn.get",
                            challengeB64Url = parsed.challengeB64Url,
                            origin = resolved.origin,
                            crossOrigin = false
                        )
                    }
                    val clientDataBytes = clientDataJson.toByteArray(Charsets.UTF_8)
                    val clientDataHash = PasskeyWebAuthnProtocol.resolveClientDataHash(
                        providedClientDataHash = providedHash,
                        clientDataJsonBytes = clientDataBytes
                    )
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

            outcome.onSuccess { responseJson ->
                val resultIntent = Intent()
                PendingIntentHandler.setGetCredentialResponse(
                    resultIntent,
                    GetCredentialResponse(PublicKeyCredential(responseJson))
                )
                setResult(RESULT_OK, resultIntent)
                finish()
            }.onFailure { err ->
                val ex = when (err) {
                    is NoCredentialException -> err
                    is GetPublicKeyCredentialDomException -> err
                    is KeyPermanentlyInvalidatedException -> GetCredentialUnknownException(
                        "This passkey was invalidated after a screen lock or fingerprint change. Delete it and create a new one."
                    )
                    is UserNotAuthenticatedException -> GetCredentialUnknownException(
                        "Please unlock your device again to use this passkey."
                    )
                    else -> GetCredentialUnknownException(err.message ?: "Could not use passkey.")
                }
                returnGetException(ex)
            }
        }
    }

    private fun executeCreatePassword() {
        val providerRequest = PendingIntentHandler.retrieveProviderCreateCredentialRequest(intent)
        val createReq = providerRequest?.callingRequest as? CreatePasswordRequest
        if (createReq == null) {
            failCreateOrGet("Invalid password save request.")
            return
        }
        val resolved = PrivilegedOriginHelper.resolveCallerOrigin(
            context = applicationContext,
            callingAppInfo = providerRequest.callingAppInfo
        )
        val origin = PasswordCrypto.extractOrigin(resolved.origin)
        if (origin.isBlank() || createReq.password.isBlank()) {
            failCreateOrGet("Missing website or password.")
            return
        }
        lifecycleScope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    val encrypted = PasswordCrypto.encrypt(createReq.password)
                    val dao = BrowserDatabase.getInstance(applicationContext).browserDao()
                    val existing = dao.getCredentialByOriginAndUsername(origin, createReq.id.trim())
                    if (existing != null) {
                        dao.updateCredential(
                            existing.copy(
                                passwordCipher = encrypted.cipherBase64,
                                iv = encrypted.ivBase64,
                                createdAt = System.currentTimeMillis()
                            )
                        )
                    } else {
                        dao.insertCredential(
                            CredentialEntity(
                                origin = origin,
                                username = createReq.id.trim(),
                                passwordCipher = encrypted.cipherBase64,
                                iv = encrypted.ivBase64
                            )
                        )
                    }
                }
            }.isSuccess

            if (ok) {
                val resultIntent = Intent()
                PendingIntentHandler.setCreateCredentialResponse(resultIntent, CreatePasswordResponse())
                setResult(RESULT_OK, resultIntent)
                finish()
            } else {
                returnCreateException(CreateCredentialUnknownException("Could not save password."))
            }
        }
    }

    private fun executeGetPassword() {
        val providerRequest = PendingIntentHandler.retrieveProviderGetCredentialRequest(intent)
        val hasPasswordOption = providerRequest?.credentialOptions?.any { it is GetPasswordOption } == true
        val rowId = intent?.getLongExtra(EXTRA_PASSWORD_ROW_ID, -1L) ?: -1L
        if (!hasPasswordOption || rowId <= 0L) {
            failCreateOrGet("Invalid password request.")
            return
        }
        lifecycleScope.launch {
            val outcome = runCatching {
                withContext(Dispatchers.IO) {
                    val dao = BrowserDatabase.getInstance(applicationContext).browserDao()
                    val cred = dao.getAllCredentials().first().firstOrNull { it.id == rowId }
                        ?: throw NoCredentialException("Saved login not found.")
                    val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                        ?: throw GetCredentialUnknownException("Could not decrypt saved password.")
                    PasswordCredential(cred.username, plain)
                }
            }
            outcome.onSuccess { pwCred ->
                val resultIntent = Intent()
                PendingIntentHandler.setGetCredentialResponse(resultIntent, GetCredentialResponse(pwCred))
                setResult(RESULT_OK, resultIntent)
                finish()
            }.onFailure { err ->
                returnGetException(
                    if (err is NoCredentialException) err
                    else GetCredentialUnknownException(err.message ?: "Could not load password.")
                )
            }
        }
    }

    private fun returnCreateException(ex: androidx.credentials.exceptions.CreateCredentialException) {
        val resultIntent = Intent()
        PendingIntentHandler.setCreateCredentialException(resultIntent, ex)
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    private fun returnGetException(ex: androidx.credentials.exceptions.GetCredentialException) {
        val resultIntent = Intent()
        PendingIntentHandler.setGetCredentialException(resultIntent, ex)
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    private fun finishWithCancel() {
        val action = pendingMode ?: intent?.action
        if (action == ACTION_CREATE_PASSKEY || action == ACTION_CREATE_PASSWORD) {
            returnCreateException(CreateCredentialCancellationException("Canceled."))
        } else {
            returnGetException(GetCredentialCancellationException("Canceled."))
        }
    }

    private fun failCreateOrGet(message: String) {
        val action = pendingMode ?: intent?.action
        if (action == ACTION_CREATE_PASSKEY || action == ACTION_CREATE_PASSWORD) {
            returnCreateException(CreateCredentialUnknownException(message))
        } else {
            returnGetException(GetCredentialUnknownException(message))
        }
    }

    companion object {
        const val ACTION_CREATE_PASSKEY = "com.skonester.shiira.browser.action.CREATE_PASSKEY"
        const val ACTION_GET_PASSKEY = "com.skonester.shiira.browser.action.GET_PASSKEY"
        const val ACTION_CREATE_PASSWORD = "com.skonester.shiira.browser.action.CREATE_PASSWORD"
        const val ACTION_GET_PASSWORD = "com.skonester.shiira.browser.action.GET_PASSWORD"
        const val EXTRA_CREDENTIAL_ID = "extra_credential_id"
        const val EXTRA_PASSWORD_ROW_ID = "extra_password_row_id"
        private val SUPPORTED_ACTIONS = setOf(
            ACTION_CREATE_PASSKEY,
            ACTION_GET_PASSKEY,
            ACTION_CREATE_PASSWORD,
            ACTION_GET_PASSWORD
        )
    }
}
