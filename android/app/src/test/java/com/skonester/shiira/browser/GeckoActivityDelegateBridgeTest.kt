package com.skonester.shiira.browser

import android.app.Activity
import android.app.PendingIntent
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.gecko.GeckoActivityDelegateBridge
import com.skonester.shiira.browser.browser.gecko.PasskeyCeremonyException
import com.skonester.shiira.browser.browser.gecko.PasskeyErrorKind
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class GeckoActivityDelegateBridgeTest {

    private class FakeHost(
        var onLaunch: ((Int, PendingIntent) -> Unit)? = null
    ) : GeckoActivityDelegateBridge.Host {
        val launchedRequestIds = mutableListOf<Int>()
        val reportedErrors = mutableListOf<Pair<PasskeyErrorKind, String>>()

        override fun launchGeckoPendingIntent(requestId: Int, pendingIntent: PendingIntent) {
            launchedRequestIds.add(requestId)
            onLaunch?.invoke(requestId, pendingIntent)
        }

        override fun onPasskeyCeremonyError(kind: PasskeyErrorKind, message: String) {
            reportedErrors.add(kind to message)
        }
    }

    private fun dummyPendingIntent(): PendingIntent {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        return PendingIntent.getActivity(
            ctx,
            100,
            Intent("com.skonester.shiira.browser.TEST_PASSKEY"),
            PendingIntent.FLAG_IMMUTABLE
        )
    }

    @Before
    fun setUp() {
        GeckoActivityDelegateBridge.clearForTests()
    }

    @After
    fun tearDown() {
        GeckoActivityDelegateBridge.clearForTests()
    }

    @Test
    fun `onStartActivityForResult completes GeckoResult on RESULT_OK`() {
        val host = FakeHost()
        GeckoActivityDelegateBridge.attach(host)

        val result = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        assertEquals(1, host.launchedRequestIds.size)
        val reqId = host.launchedRequestIds.single()

        var receivedIntent: Intent? = null
        var receivedError: Throwable? = null
        result.accept(
            { receivedIntent = it },
            { receivedError = it }
        )

        val payload = Intent().putExtra("assertion", "ok")
        GeckoActivityDelegateBridge.onPendingIntentResult(reqId, Activity.RESULT_OK, payload)
        shadowOf(Looper.getMainLooper()).idle()

        assertNull(receivedError)
        assertNotNull(receivedIntent)
        assertEquals("ok", receivedIntent?.getStringExtra("assertion"))
        assertTrue(host.reportedErrors.isEmpty())
        assertEquals(0, GeckoActivityDelegateBridge.pendingCountForTests())
    }

    @Test
    fun `RESULT_CANCELED without error completes cleanly and does not spam snackbar`() {
        val host = FakeHost()
        GeckoActivityDelegateBridge.attach(host)

        val result = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        val reqId = host.launchedRequestIds.single()

        var receivedError: Throwable? = null
        result.accept({}, { receivedError = it })

        GeckoActivityDelegateBridge.onPendingIntentResult(reqId, Activity.RESULT_CANCELED, null)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(receivedError is PasskeyCeremonyException)
        assertEquals(PasskeyErrorKind.CANCELLED, (receivedError as PasskeyCeremonyException).kind)
        assertTrue(host.reportedErrors.isEmpty())
        assertEquals(0, GeckoActivityDelegateBridge.pendingCountForTests())
    }

    @Test
    fun `missing attached host fails fast without hanging`() {
        val result = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        var receivedError: Throwable? = null
        result.accept({}, { receivedError = it })
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(receivedError is PasskeyCeremonyException)
        assertEquals(PasskeyErrorKind.GENERIC, (receivedError as PasskeyCeremonyException).kind)
        assertEquals(0, GeckoActivityDelegateBridge.pendingCountForTests())
    }

    @Test
    fun `SecurityException on launch maps to plain-language permission error`() {
        val host = FakeHost(onLaunch = { _, _ ->
            throw SecurityException("Missing android.permission.CREDENTIAL_MANAGER_SET_ORIGIN")
        })
        GeckoActivityDelegateBridge.attach(host)

        val result = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        var receivedError: Throwable? = null
        result.accept({}, { receivedError = it })
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(receivedError is PasskeyCeremonyException)
        assertEquals(PasskeyErrorKind.PERMISSION_DENIED, (receivedError as PasskeyCeremonyException).kind)
        assertEquals(1, host.reportedErrors.size)
        assertEquals(PasskeyErrorKind.PERMISSION_DENIED, host.reportedErrors.single().first)
    }

    @Test
    fun `detach cancels only pending requests owned by detached host`() {
        val oldHost = FakeHost()
        GeckoActivityDelegateBridge.attach(oldHost)
        val oldResult = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        var oldError: Throwable? = null
        oldResult.accept({}, { oldError = it })

        val newHost = FakeHost()
        GeckoActivityDelegateBridge.attach(newHost)
        val newResult = GeckoActivityDelegateBridge.onStartActivityForResult(dummyPendingIntent())
        var newOk = false
        newResult.accept({ newOk = true }, {})

        GeckoActivityDelegateBridge.detach(oldHost)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(oldError is PasskeyCeremonyException)
        assertEquals(1, GeckoActivityDelegateBridge.pendingCountForTests())

        GeckoActivityDelegateBridge.onPendingIntentResult(
            newHost.launchedRequestIds.single(),
            Activity.RESULT_OK,
            Intent()
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(newOk)
        assertEquals(0, GeckoActivityDelegateBridge.pendingCountForTests())
    }

    @Test
    fun `classifyPasskeyError maps common WebAuthn and FIDO2 failures to friendly kinds`() {
        assertEquals(
            PasskeyErrorKind.SCREEN_LOCK_REQUIRED,
            GeckoActivityDelegateBridge.classifyPasskeyError(null, "DEVICE_NOT_SECURE: no screen lock")
        )
        assertEquals(
            PasskeyErrorKind.SINGLE_DEVICE_ONLY,
            GeckoActivityDelegateBridge.classifyPasskeyError(null, "Site requires device-bound passkey")
        )
        assertEquals(
            PasskeyErrorKind.NO_CREDENTIAL_FOUND,
            GeckoActivityDelegateBridge.classifyPasskeyError(null, "NoCredentialException: no matching credential")
        )
        assertEquals(
            PasskeyErrorKind.TIMEOUT,
            GeckoActivityDelegateBridge.classifyPasskeyError(null, "Passkey ceremony timed out")
        )
        assertEquals(
            PasskeyErrorKind.CANCELLED,
            GeckoActivityDelegateBridge.classifyPasskeyError(null, "USER_CANCELED")
        )
        assertEquals(
            PasskeyErrorKind.PERMISSION_DENIED,
            GeckoActivityDelegateBridge.classifyPasskeyError(SecurityException("denied"))
        )
    }
}
