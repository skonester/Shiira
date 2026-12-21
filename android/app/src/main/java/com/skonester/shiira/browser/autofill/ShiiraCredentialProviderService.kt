package com.skonester.shiira.browser.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.os.OutcomeReceiver
import androidx.annotation.RequiresApi
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.CreateCredentialException
import androidx.credentials.exceptions.CreateCredentialUnsupportedException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.credentials.provider.BeginCreateCredentialRequest
import androidx.credentials.provider.BeginCreateCredentialResponse
import androidx.credentials.provider.BeginCreatePasswordCredentialRequest
import androidx.credentials.provider.BeginCreatePublicKeyCredentialRequest
import androidx.credentials.provider.BeginGetCredentialRequest
import androidx.credentials.provider.BeginGetCredentialResponse
import androidx.credentials.provider.BeginGetPasswordOption
import androidx.credentials.provider.BeginGetPublicKeyCredentialOption
import androidx.credentials.provider.CreateEntry
import androidx.credentials.provider.CredentialEntry
import androidx.credentials.provider.CredentialProviderService
import androidx.credentials.provider.PasswordCredentialEntry
import androidx.credentials.provider.ProviderClearCredentialStateRequest
import androidx.credentials.provider.PublicKeyCredentialEntry
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.PasskeyWebAuthnProtocol
import com.skonester.shiira.browser.data.PasswordCrypto
import com.skonester.shiira.browser.data.RoomPasskeyStore
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Android 14+ (API 34+) CredentialProviderService exposing both Shiira's Keystore-backed
 * **passkeys** and **saved passwords** system-wide (Chrome/Bitwarden parity).
 */
@RequiresApi(34)
class ShiiraCredentialProviderService : CredentialProviderService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBeginCreateCredentialRequest(
        request: BeginCreateCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginCreateCredentialResponse, CreateCredentialException>
    ) {
        when (request) {
            is BeginCreatePublicKeyCredentialRequest -> {
                val resolvedOrigin = PrivilegedOriginHelper.resolveCallerOrigin(
                    context = applicationContext,
                    callingAppInfo = request.callingAppInfo
                ).origin
                val parsed = PasskeyWebAuthnProtocol.parseCreationRequest(
                    requestJson = request.requestJson,
                    fallbackOrigin = resolvedOrigin
                )
                val accountLabel = parsed?.userName?.takeIf { it.isNotBlank() }
                    ?: parsed?.userDisplayName?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.app_name)
                val subtitle = if (parsed != null && parsed.rpId.isNotBlank()) {
                    "Save passkey for ${parsed.rpId}"
                } else {
                    getString(R.string.passkey_provider_create_subtitle)
                }

                val intent = Intent(this, CredentialProviderTrampolineActivity::class.java).apply {
                    `package` = packageName
                    action = CredentialProviderTrampolineActivity.ACTION_CREATE_PASSKEY
                }
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQ_CREATE_PASSKEY,
                    intent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val entry = CreateEntry(
                    accountName = accountLabel,
                    pendingIntent = pendingIntent,
                    description = subtitle
                )
                callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(entry)))
            }

            is BeginCreatePasswordCredentialRequest -> {
                val intent = Intent(this, CredentialProviderTrampolineActivity::class.java).apply {
                    `package` = packageName
                    action = CredentialProviderTrampolineActivity.ACTION_CREATE_PASSWORD
                }
                val pendingIntent = PendingIntent.getActivity(
                    this,
                    REQ_CREATE_PASSWORD,
                    intent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
                val entry = CreateEntry(
                    accountName = getString(R.string.app_name),
                    pendingIntent = pendingIntent,
                    description = getString(R.string.password_manager_section_title)
                )
                callback.onResult(BeginCreateCredentialResponse(createEntries = listOf(entry)))
            }

            else -> {
                callback.onError(CreateCredentialUnsupportedException("Unsupported credential type."))
            }
        }
    }

    override fun onBeginGetCredentialRequest(
        request: BeginGetCredentialRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<BeginGetCredentialResponse, GetCredentialException>
    ) {
        val pkOptions = request.beginGetCredentialOptions.filterIsInstance<BeginGetPublicKeyCredentialOption>()
        val pwOptions = request.beginGetCredentialOptions.filterIsInstance<BeginGetPasswordOption>()
        if (pkOptions.isEmpty() && pwOptions.isEmpty()) {
            callback.onError(GetCredentialUnsupportedException("Unsupported credential request."))
            return
        }

        val callingInfo = request.callingAppInfo
        val job = scope.launch {
            val db = BrowserDatabase.getInstance(applicationContext)
            val dao = db.browserDao()
            val store = RoomPasskeyStore(dao)
            val entries = mutableListOf<CredentialEntry>()

            val resolvedOrigin = PrivilegedOriginHelper.resolveCallerOrigin(
                context = applicationContext,
                callingAppInfo = callingInfo
            )
            val originHost = PasskeyWebAuthnProtocol.extractHostFromOrigin(resolvedOrigin.origin)

            // 1. Passkey candidates
            for ((optIdx, option) in pkOptions.withIndex()) {
                val parsed = PasskeyWebAuthnProtocol.parseAssertionRequest(
                    requestJson = option.requestJson,
                    fallbackOrigin = resolvedOrigin.origin
                ) ?: continue
                val allowNorm = parsed.allowCredentialIds
                val matches = store.findByRpId(parsed.rpId).filter { entity ->
                    allowNorm.isEmpty() || allowNorm.contains(
                        PasskeyWebAuthnProtocol.normalizeBase64Url(entity.credentialId)
                    )
                }

                for ((credIdx, passkey) in matches.withIndex()) {
                    val intent = Intent(
                        this@ShiiraCredentialProviderService,
                        CredentialProviderTrampolineActivity::class.java
                    ).apply {
                        `package` = packageName
                        action = CredentialProviderTrampolineActivity.ACTION_GET_PASSKEY
                        putExtra(CredentialProviderTrampolineActivity.EXTRA_CREDENTIAL_ID, passkey.credentialId)
                    }
                    val pi = PendingIntent.getActivity(
                        this@ShiiraCredentialProviderService,
                        REQ_GET_PASSKEY_BASE + optIdx * 200 + credIdx,
                        intent,
                        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                    val lastUsed = (if (passkey.lastUsedAt > 0L) passkey.lastUsedAt else passkey.createdAt)
                        .takeIf { it > 0L }
                        ?.let { Instant.ofEpochMilli(it) }
                    entries.add(
                        PublicKeyCredentialEntry(
                            context = this@ShiiraCredentialProviderService,
                            username = passkey.userName.ifBlank { passkey.rpId },
                            pendingIntent = pi,
                            beginGetPublicKeyCredentialOption = option,
                            displayName = passkey.userDisplayName.ifBlank { passkey.rpName.ifBlank { passkey.rpId } },
                            lastUsedTime = lastUsed
                        )
                    )
                }
            }

            // 2. Password candidates (for privileged browsers like Shiira itself)
            if (pwOptions.isNotEmpty() && originHost.isNotBlank()) {
                val pwCandidates = buildList {
                    val exactHttps = PasswordCrypto.extractOrigin(resolvedOrigin.origin)
                    if (exactHttps.isNotBlank()) addAll(dao.getCredentialsForOrigin(exactHttps))
                    addAll(dao.getCredentialsForOrigin("https://$originHost"))
                    addAll(dao.getCredentialsForOrigin("https://www.$originHost"))
                }.distinctBy { it.id }.take(6)

                for ((optIdx, option) in pwOptions.withIndex()) {
                    val allowedUsers = option.allowedUserIds
                    val filtered = pwCandidates.filter { cred ->
                        allowedUsers.isEmpty() || allowedUsers.contains(cred.username)
                    }
                    for ((pwIdx, cred) in filtered.withIndex()) {
                        val intent = Intent(
                            this@ShiiraCredentialProviderService,
                            CredentialProviderTrampolineActivity::class.java
                        ).apply {
                            `package` = packageName
                            action = CredentialProviderTrampolineActivity.ACTION_GET_PASSWORD
                            putExtra(CredentialProviderTrampolineActivity.EXTRA_PASSWORD_ROW_ID, cred.id)
                        }
                        val pi = PendingIntent.getActivity(
                            this@ShiiraCredentialProviderService,
                            REQ_GET_PASSWORD_BASE + optIdx * 200 + pwIdx,
                            intent,
                            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                        )
                        val hostLabel = cred.origin.removePrefix("https://").removePrefix("http://")
                        entries.add(
                            PasswordCredentialEntry(
                                context = this@ShiiraCredentialProviderService,
                                username = cred.username.ifBlank { hostLabel },
                                pendingIntent = pi,
                                beginGetPasswordOption = option,
                                displayName = hostLabel,
                                lastUsedTime = cred.createdAt.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it) }
                            )
                        )
                    }
                }
            }

            if (entries.isEmpty()) {
                callback.onError(NoCredentialException("No saved passkey or login found for this site."))
            } else {
                callback.onResult(BeginGetCredentialResponse(credentialEntries = entries))
            }
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onClearCredentialStateRequest(
        request: ProviderClearCredentialStateRequest,
        cancellationSignal: CancellationSignal,
        callback: OutcomeReceiver<Void?, ClearCredentialException>
    ) {
        callback.onResult(null)
    }

    companion object {
        private const val REQ_CREATE_PASSKEY = 41001
        private const val REQ_CREATE_PASSWORD = 41002
        private const val REQ_GET_PASSKEY_BASE = 42000
        private const val REQ_GET_PASSWORD_BASE = 44000
    }
}
