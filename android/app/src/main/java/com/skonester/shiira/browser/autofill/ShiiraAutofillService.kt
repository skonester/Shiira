package com.skonester.shiira.browser.autofill

import android.app.PendingIntent
import android.content.Intent
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveInfo
import android.service.autofill.SaveRequest
import android.widget.RemoteViews
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.CredentialEntity
import com.skonester.shiira.browser.data.PasswordCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * System-wide Android AutofillService (Part C4).
 *
 * Works independently of whether Shiira is set as the default browser.
 * Plaintext passwords are **never** placed into unauthenticated `FillResponse` datasets;
 * selecting a suggestion launches [AutofillAuthActivity] behind device unlock / biometric auth.
 * Only Shiira and the browsers in [TrustedBrowsers] are served.
 */
class ShiiraAutofillService : AutofillService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback
    ) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess(null)
            return
        }
        // Any app can claim to show any website, so only believe browsers we can identify.
        if (!TrustedBrowsers.isTrusted(this, structure.activityComponent?.packageName)) {
            callback.onSuccess(null)
            return
        }
        val parsed = parseLoginForm(structure)
        val site = parsed.site
        if (site == null || (parsed.passwordId == null && parsed.usernameId == null)) {
            callback.onSuccess(null)
            return
        }

        val job = scope.launch {
            val db = BrowserDatabase.getInstance(applicationContext)
            val dao = db.browserDao()
            val matches = mutableListOf<CredentialEntity>()
            for (origin in site.originsToOffer()) {
                matches.addAll(dao.getCredentialsForOrigin(origin))
            }

            if (matches.isEmpty()) {
                // Still offer SaveInfo when a login form is detected on an HTTPS/domain page.
                val saveInfo = buildSaveInfo(parsed)
                if (saveInfo != null) {
                    callback.onSuccess(FillResponse.Builder().setSaveInfo(saveInfo).build())
                } else {
                    callback.onSuccess(null)
                }
                return@launch
            }

            val responseBuilder = FillResponse.Builder()
            val topMatches = matches.distinctBy { it.id }.take(5)
            for ((index, cred) in topMatches.withIndex()) {
                val label = cred.username.ifBlank {
                    cred.origin.removePrefix("https://").removePrefix("http://")
                }
                val subtitle = cred.origin.removePrefix("https://").removePrefix("http://")
                val presentation = buildPresentation(label, subtitle)

                val authIntent = Intent(this@ShiiraAutofillService, AutofillAuthActivity::class.java).apply {
                    putExtra(AutofillAuthActivity.EXTRA_CREDENTIAL_ID, cred.id)
                    putExtra(AutofillAuthActivity.EXTRA_USERNAME_ID, parsed.usernameId)
                    putExtra(AutofillAuthActivity.EXTRA_PASSWORD_ID, parsed.passwordId)
                    putExtra(AutofillAuthActivity.EXTRA_ORIGIN, cred.origin)
                }
                val pi = PendingIntent.getActivity(
                    this@ShiiraAutofillService,
                    REQ_AUTOFILL_BASE + index,
                    authIntent,
                    PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )

                val dsBuilder = Dataset.Builder(presentation)
                parsed.usernameId?.let { dsBuilder.setValue(it, null) }
                parsed.passwordId?.let { dsBuilder.setValue(it, null) }
                dsBuilder.setAuthentication(pi.intentSender)
                responseBuilder.addDataset(dsBuilder.build())
            }

            buildSaveInfo(parsed)?.let { responseBuilder.setSaveInfo(it) }
            callback.onSuccess(responseBuilder.build())
        }
        cancellationSignal.setOnCancelListener { job.cancel() }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        val structure = request.fillContexts.lastOrNull()?.structure
        if (structure == null) {
            callback.onSuccess()
            return
        }
        if (!TrustedBrowsers.isTrusted(this, structure.activityComponent?.packageName)) {
            callback.onSuccess()
            return
        }
        val parsed = parseLoginForm(structure)
        val site = parsed.site
        val password = parsed.passwordValue
        if (site == null || password.isNullOrBlank()) {
            callback.onSuccess()
            return
        }
        val origin = PasswordCrypto.extractOrigin(site.originToSave())
        if (origin.isBlank()) {
            callback.onSuccess()
            return
        }
        val username = parsed.usernameValue.orEmpty().trim()

        scope.launch {
            runCatching {
                val encrypted = PasswordCrypto.encrypt(password)
                val dao = BrowserDatabase.getInstance(applicationContext).browserDao()
                val existing = dao.getCredentialByOriginAndUsername(origin, username)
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
                            username = username,
                            passwordCipher = encrypted.cipherBase64,
                            iv = encrypted.ivBase64
                        )
                    )
                }
            }
            callback.onSuccess()
        }
    }

    private fun buildSaveInfo(parsed: ParsedForm): SaveInfo? {
        val pwId = parsed.passwordId ?: return null
        val required = if (parsed.usernameId != null) {
            arrayOf(parsed.usernameId, pwId)
        } else {
            arrayOf(pwId)
        }
        return SaveInfo.Builder(SaveInfo.SAVE_DATA_TYPE_PASSWORD, required).build()
    }

    private fun buildPresentation(title: String, subtitle: String): RemoteViews {
        return RemoteViews(packageName, android.R.layout.simple_list_item_2).apply {
            setTextViewText(android.R.id.text1, title)
            setTextViewText(android.R.id.text2, "${getString(R.string.app_name)} · $subtitle")
        }
    }

    companion object {
        private const val REQ_AUTOFILL_BASE = 51000
    }
}
