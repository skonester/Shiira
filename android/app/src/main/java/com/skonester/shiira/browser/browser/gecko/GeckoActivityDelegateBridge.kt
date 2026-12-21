package com.skonester.shiira.browser.browser.gecko

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import com.skonester.shiira.browser.R
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime

/**
 * Plain-language categories for WebAuthn / FIDO2 / Credential Manager failures.
 * Mapped from platform exceptions, result codes, and GeckoView error messages so
 * passkey taps never fail silently.
 */
enum class PasskeyErrorKind(val fallbackMessage: String, val isBenignCancel: Boolean = false) {
    SCREEN_LOCK_REQUIRED("Set a screen lock first — passkeys need one."),
    SINGLE_DEVICE_ONLY("This site wants a passkey that stays on one device."),
    NO_CREDENTIAL_FOUND("No passkey for this site on this phone."),
    PERMISSION_DENIED("Shiira isn't allowed to use passkeys on this device yet. Check your Android Passwords & accounts settings."),
    CANCELLED("Passkey sign-in was cancelled.", isBenignCancel = true),
    TIMEOUT("Passkey request timed out. Try again."),
    GENERIC("Couldn't complete the passkey request. Check your screen lock and try again.")
}

class PasskeyCeremonyException(
    val kind: PasskeyErrorKind,
    val userMessage: String = kind.fallbackMessage,
    cause: Throwable? = null
) : RuntimeException(userMessage, cause)

/**
 * Dedicated [GeckoRuntime.ActivityDelegate] bridge enabling WebAuthn / FIDO2 / Credential Manager
 * `PendingIntent` ceremonies inside GeckoView on Android 8.0–16+.
 *
 * - Holds only a [WeakReference] to [Host] so the hosting Activity is never leaked by the singleton
 *   [GeckoRuntime].
 * - Uses request IDs rather than a single mutable slot so sequential or overlapping intents
 *   never clobber one another or leave a [GeckoResult] hanging.
 * - Never initializes `Handler(Looper.getMainLooper())` in an object initializer (keeps JVM tests
 *   clean).
 */
object GeckoActivityDelegateBridge : GeckoRuntime.ActivityDelegate {

    private const val TAG = "GeckoActivityBridge"

    interface Host {
        /**
         * Launches [pendingIntent] via `ActivityResultContracts.StartIntentSenderForResult` and
         * reports back through [GeckoActivityDelegateBridge.onPendingIntentResult] or
         * [GeckoActivityDelegateBridge.onPendingIntentLaunchFailed].
         */
        fun launchGeckoPendingIntent(requestId: Int, pendingIntent: PendingIntent)

        /**
         * Optional plain-language error surface (e.g., snackbar). Called only for actionable
         * failures; silent user cancellations are skipped.
         */
        fun onPasskeyCeremonyError(kind: PasskeyErrorKind, message: String)
    }

    private val nextRequestId = AtomicInteger(1)
    private val pendingResults = ConcurrentHashMap<Int, Pair<WeakReference<Host>, GeckoResult<Intent>>>()

    @Volatile
    private var hostRef: WeakReference<Host>? = null

    fun attach(host: Host) {
        hostRef = WeakReference(host)
    }

    fun detach(host: Host) {
        val current = hostRef?.get()
        if (current === host || current == null) {
            hostRef = null
        }
        val iterator = pendingResults.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            val owner = entry.value.first.get()
            if (owner === host || owner == null) {
                iterator.remove()
                entry.value.second.completeExceptionally(
                    PasskeyCeremonyException(PasskeyErrorKind.CANCELLED)
                )
            }
        }
    }

    override fun onStartActivityForResult(intent: PendingIntent): GeckoResult<Intent> {
        val result = GeckoResult<Intent>()
        val host = hostRef?.get()
        if (host == null) {
            val err = PasskeyCeremonyException(PasskeyErrorKind.GENERIC)
            runCatching { Log.w(TAG, "No attached Host Activity for GeckoView PendingIntent") }
            result.completeExceptionally(err)
            return result
        }

        val requestId = nextRequestId.getAndIncrement()
        pendingResults[requestId] = WeakReference(host) to result
        try {
            host.launchGeckoPendingIntent(requestId, intent)
        } catch (t: Throwable) {
            onPendingIntentLaunchFailed(requestId, t)
        }
        return result
    }

    fun onPendingIntentResult(requestId: Int, resultCode: Int, data: Intent?) {
        val entry = pendingResults.remove(requestId) ?: return
        val (ownerRef, result) = entry
        if (resultCode == Activity.RESULT_OK && data != null) {
            result.complete(data)
            return
        }
        if (resultCode == Activity.RESULT_OK) {
            // Some FIDO2 / Credential Manager callers signal success with an empty Intent payload.
            result.complete(Intent())
            return
        }
        val extraErrorText = extractErrorText(data)
        val kind = if (resultCode == Activity.RESULT_CANCELED && extraErrorText.isNullOrBlank()) {
            PasskeyErrorKind.CANCELLED
        } else {
            classifyPasskeyError(throwable = null, rawMessage = extraErrorText)
        }
        val msg = kind.fallbackMessage
        result.completeExceptionally(PasskeyCeremonyException(kind, msg))
        if (!kind.isBenignCancel) {
            ownerRef.get()?.onPasskeyCeremonyError(kind, msg)
        }
    }

    fun onPendingIntentLaunchFailed(requestId: Int, error: Throwable) {
        val entry = pendingResults.remove(requestId) ?: return
        val (ownerRef, result) = entry
        val kind = classifyPasskeyError(throwable = error, rawMessage = error.message)
        val msg = kind.fallbackMessage
        runCatching { Log.w(TAG, "Failed to launch GeckoView PendingIntent (${kind.name})", error) }
        result.completeExceptionally(PasskeyCeremonyException(kind, msg, error))
        if (!kind.isBenignCancel) {
            ownerRef.get()?.onPasskeyCeremonyError(kind, msg)
        }
    }

    /**
     * Pure JVM classifier mapping platform / GeckoView / FIDO2 / Credential Manager errors into
     * plain-language [PasskeyErrorKind] values.
     */
    fun classifyPasskeyError(
        throwable: Throwable?,
        rawMessage: String? = null
    ): PasskeyErrorKind {
        val combined = buildString {
            if (throwable != null) {
                append(throwable.javaClass.simpleName)
                append(' ')
                if (!throwable.message.isNullOrBlank()) {
                    append(throwable.message)
                    append(' ')
                }
                throwable.cause?.let { cause ->
                    append(cause.javaClass.simpleName)
                    append(' ')
                    if (!cause.message.isNullOrBlank()) {
                        append(cause.message)
                        append(' ')
                    }
                }
            }
            if (!rawMessage.isNullOrBlank()) {
                append(rawMessage)
            }
        }.lowercase()

        return when {
            throwable is SecurityException ||
                combined.contains("credential_manager_set_origin") ||
                combined.contains("securityexception") ||
                combined.contains("caller is not allowed") ||
                combined.contains("missing permission") ->
                PasskeyErrorKind.PERMISSION_DENIED

            combined.contains("screen lock") ||
                combined.contains("lockscreen") ||
                combined.contains("lock screen") ||
                combined.contains("keyguard") ||
                combined.contains("no_screen_lock") ||
                combined.contains("biometric_error_none_enrolled") ||
                combined.contains("device_not_secure") ->
                PasskeyErrorKind.SCREEN_LOCK_REQUIRED

            combined.contains("cancel") ||
                combined.contains("user_canceled") ||
                combined.contains("abort") ->
                PasskeyErrorKind.CANCELLED

            combined.contains("timeout") ||
                combined.contains("timed out") ->
                PasskeyErrorKind.TIMEOUT

            combined.contains("device-bound") ||
                combined.contains("device bound") ||
                combined.contains("single device") ||
                combined.contains("resident") ||
                combined.contains("non-discoverable") ||
                combined.contains("platform authenticator") ||
                combined.contains("authenticator_attachment") ||
                combined.contains("not_supported") && combined.contains("cross-platform") ->
                PasskeyErrorKind.SINGLE_DEVICE_ONLY

            combined.contains("nocredential") ||
                combined.contains("no credential") ||
                combined.contains("no passkey") ||
                combined.contains("no matching") ||
                combined.contains("not found") ||
                combined.contains("notallowederror") ->
                PasskeyErrorKind.NO_CREDENTIAL_FOUND

            else -> PasskeyErrorKind.GENERIC
        }
    }

    fun resolveMessage(context: Context, kind: PasskeyErrorKind): String = when (kind) {
        PasskeyErrorKind.SCREEN_LOCK_REQUIRED -> context.getString(R.string.passkey_error_screen_lock)
        PasskeyErrorKind.SINGLE_DEVICE_ONLY -> context.getString(R.string.passkey_error_single_device)
        PasskeyErrorKind.NO_CREDENTIAL_FOUND -> context.getString(R.string.passkey_error_no_credential)
        PasskeyErrorKind.PERMISSION_DENIED -> context.getString(R.string.passkey_error_permission_missing)
        PasskeyErrorKind.CANCELLED -> context.getString(R.string.passkey_error_cancelled)
        PasskeyErrorKind.TIMEOUT -> context.getString(R.string.passkey_error_timeout)
        PasskeyErrorKind.GENERIC -> context.getString(R.string.passkey_error_generic)
    }

    private fun extractErrorText(data: Intent?): String? {
        if (data == null) return null
        val keys = listOf(
            "FIDO2_ERROR_EXTRA",
            "ERROR_MSG",
            "error_message",
            "android.credentials.provider.extra.EXTRA_CREDENTIAL_EXCEPTION_TYPE",
            "android.credentials.provider.extra.EXTRA_CREDENTIAL_EXCEPTION_MESSAGE"
        )
        for (k in keys) {
            val v = runCatching { data.getStringExtra(k) }.getOrNull()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    internal fun clearForTests() {
        hostRef = null
        pendingResults.clear()
        nextRequestId.set(1)
    }

    internal fun pendingCountForTests(): Int = pendingResults.size
}
