package com.skonester.shiira.browser.autofill

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserDatabase
import com.skonester.shiira.browser.data.PasswordCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Authenticates the user with device unlock / biometrics before releasing a saved password
 * to another app via Android Autofill (Part C4).
 */
class AutofillAuthActivity : ComponentActivity() {

    private val authLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            releaseCredential()
        } else {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        if (km?.isDeviceSecure != true) {
            releaseCredential()
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = km.createConfirmDeviceCredentialIntent(
            getString(R.string.password_manager_auth_title),
            getString(R.string.password_manager_auth_subtitle)
        )
        if (confirmIntent == null) {
            releaseCredential()
            return
        }
        runCatching { authLauncher.launch(confirmIntent) }.onFailure {
            setResult(Activity.RESULT_CANCELED)
            finish()
        }
    }

    private fun releaseCredential() {
        val credId = intent?.getLongExtra(EXTRA_CREDENTIAL_ID, -1L) ?: -1L
        val usernameId = readAutofillId(EXTRA_USERNAME_ID)
        val passwordId = readAutofillId(EXTRA_PASSWORD_ID)
        if (credId <= 0L) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        lifecycleScope.launch {
            val dataset = withContext(Dispatchers.IO) {
                val dao = BrowserDatabase.getInstance(applicationContext).browserDao()
                val cred = dao.getAllCredentials().first().firstOrNull { it.id == credId }
                    ?: return@withContext null
                val plain = PasswordCrypto.decrypt(cred.passwordCipher, cred.iv)
                    ?: return@withContext null

                val builder = Dataset.Builder()
                if (usernameId != null && cred.username.isNotBlank()) {
                    builder.setValue(usernameId, AutofillValue.forText(cred.username))
                }
                if (passwordId != null) {
                    builder.setValue(passwordId, AutofillValue.forText(plain))
                }
                builder.build()
            }

            if (dataset != null) {
                val reply = Intent().apply {
                    putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset)
                }
                setResult(Activity.RESULT_OK, reply)
            } else {
                setResult(Activity.RESULT_CANCELED)
            }
            finish()
        }
    }

    @Suppress("DEPRECATION")
    private fun readAutofillId(key: String): AutofillId? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent?.getParcelableExtra(key, AutofillId::class.java)
        } else {
            intent?.getParcelableExtra(key)
        }
    }

    companion object {
        const val EXTRA_CREDENTIAL_ID = "extra_autofill_credential_id"
        const val EXTRA_USERNAME_ID = "extra_autofill_username_id"
        const val EXTRA_PASSWORD_ID = "extra_autofill_password_id"
        const val EXTRA_ORIGIN = "extra_autofill_origin"
    }
}
