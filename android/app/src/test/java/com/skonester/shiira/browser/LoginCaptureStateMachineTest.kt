package com.skonester.shiira.browser

import com.skonester.shiira.browser.data.LoginCaptureStateMachine
import com.skonester.shiira.browser.data.LoginCaptureStateMachine.CaptureDecision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginCaptureStateMachineTest {

    @Test
    fun wrongPasswordWithErrorMarkerClearsPendingAndReArms() {
        var now = 1_000L
        val sm = LoginCaptureStateMachine(clockMs = { now })

        val submit1 = sm.onFormSubmitted(
            tabId = "t1",
            origin = "https://example.com",
            submittedUrl = "https://example.com/login",
            username = "alice",
            plainPassword = "wrong-password",
            isNewPasswordField = false,
            neverSaveOrigins = emptySet()
        )
        assertEquals(CaptureDecision.PendingWait, submit1)

        now += 500L
        val failOutcome = sm.evaluatePageOutcome(
            tabId = "t1",
            currentOrigin = "https://example.com",
            currentUrl = "https://example.com/login",
            hasPasswordField = true,
            hasErrorMarker = true
        )
        assertEquals(CaptureDecision.ClearedOnFailure, failOutcome)

        // Second attempt with correct password must succeed and prompt exactly once.
        now += 1_000L
        val submit2 = sm.onFormSubmitted(
            tabId = "t1",
            origin = "https://example.com",
            submittedUrl = "https://example.com/login",
            username = "alice",
            plainPassword = "right-password",
            isNewPasswordField = false,
            neverSaveOrigins = emptySet()
        )
        assertEquals(CaptureDecision.PendingWait, submit2)

        now += 500L
        val okOutcome = sm.evaluatePageOutcome(
            tabId = "t1",
            currentOrigin = "https://example.com",
            currentUrl = "https://example.com/home",
            hasPasswordField = false,
            hasErrorMarker = false
        )
        assertTrue(okOutcome is CaptureDecision.ConfirmedSuccess)
        assertEquals("alice", (okOutcome as CaptureDecision.ConfirmedSuccess).username)
    }

    @Test
    fun crossOriginRedirectNeverConfirmsLoginSuccess() {
        val sm = LoginCaptureStateMachine()
        sm.onFormSubmitted("t1", "https://example.com", "https://example.com/login", "bob", "pw123", false, emptySet())
        val outcome = sm.evaluatePageOutcome(
            tabId = "t1",
            currentOrigin = "https://sso.other.com",
            currentUrl = "https://sso.other.com/step2",
            hasPasswordField = false,
            hasErrorMarker = false
        )
        assertEquals(CaptureDecision.ClearedOnFailure, outcome)
    }

    @Test
    fun newPasswordFieldRequiresNavigationNotJustDomRemoval() {
        val sm = LoginCaptureStateMachine()
        sm.onFormSubmitted("t1", "https://example.com", "https://example.com/signup", "carol", "newpw!", true, emptySet())

        val samePathOutcome = sm.evaluatePageOutcome(
            tabId = "t1",
            currentOrigin = "https://example.com",
            currentUrl = "https://example.com/signup",
            hasPasswordField = false,
            hasErrorMarker = false
        )
        assertEquals(CaptureDecision.PendingWait, samePathOutcome)

        val navigatedOutcome = sm.evaluatePageOutcome(
            tabId = "t1",
            currentOrigin = "https://example.com",
            currentUrl = "https://example.com/welcome",
            hasPasswordField = false,
            hasErrorMarker = false
        )
        assertTrue(navigatedOutcome is CaptureDecision.ConfirmedSuccess)
    }

    @Test
    fun savedOrRejectedHashIsNotPromptedAgainUnlessUndoForgotten() {
        val sm = LoginCaptureStateMachine()
        sm.markSaved("https://example.com", "dave", "secret123")
        assertEquals(
            CaptureDecision.Ignore,
            sm.onFormSubmitted("t1", "https://example.com", "https://example.com/login", "dave", "secret123", false, emptySet())
        )

        sm.forgetUndo("https://example.com", "dave", "secret123")
        assertEquals(
            CaptureDecision.PendingWait,
            sm.onFormSubmitted("t1", "https://example.com", "https://example.com/login", "dave", "secret123", false, emptySet())
        )

        sm.markRejected("https://example.com", "dave", "secret123")
        assertEquals(
            CaptureDecision.Ignore,
            sm.onFormSubmitted("t1", "https://example.com", "https://example.com/login", "dave", "secret123", false, emptySet())
        )
    }

    @Test
    fun neverSaveOriginIsAlwaysIgnored() {
        val sm = LoginCaptureStateMachine()
        val decision = sm.onFormSubmitted(
            tabId = "t1",
            origin = "https://bank.example",
            submittedUrl = "https://bank.example/login",
            username = "eve",
            plainPassword = "pw",
            isNewPasswordField = false,
            neverSaveOrigins = setOf("https://bank.example")
        )
        assertEquals(CaptureDecision.Ignore, decision)
    }
}
