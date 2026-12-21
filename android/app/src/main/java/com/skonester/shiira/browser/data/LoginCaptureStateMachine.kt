package com.skonester.shiira.browser.data

import java.security.MessageDigest

/**
 * Pure JVM login-success detection state machine (Part C2).
 *
 * - Stores ONLY origin, username, and a **SHA-256 hash** of the submitted password (never plaintext,
 *   never logged).
 * - Triggers save/update prompt (or silent auto-save when C1 is ON) **only** when:
 *   1. Form was submitted and the URL path changed OR the password field disappeared from DOM.
 *   2. Resulting page reports **no** error markers (`incorrect`, `invalid`, `wrong password`,
 *      `try again`, HTTP 4xx/5xx).
 *   3. Origin remained the **same** (cross-origin redirect is not proof of login success).
 * - **Re-arms on failure**: clears pending submission immediately so the next attempt is evaluated
 *   fresh.
 * - **Never double-prompts** for the same `origin + username + passwordHash` after a save or an
 *   explicit "Never".
 */
class LoginCaptureStateMachine(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val maxPendingAgeMs: Long = 2 * 60_000L
) {
    data class PendingSubmission(
        val tabId: String,
        val origin: String,
        val username: String,
        val passwordHashHex: String,
        val submittedPath: String,
        val isNewPasswordField: Boolean,
        val submittedAtMs: Long
    )

    sealed interface CaptureDecision {
        data object Ignore : CaptureDecision
        data object PendingWait : CaptureDecision
        data object ClearedOnFailure : CaptureDecision
        data class ConfirmedSuccess(
            val origin: String,
            val username: String,
            val isNewPasswordField: Boolean
        ) : CaptureDecision
    }

    private val pendingByTab = mutableMapOf<String, PendingSubmission>()
    private val dismissedHashes = mutableSetOf<String>()
    private val savedHashes = mutableSetOf<String>()

    fun onFormSubmitted(
        tabId: String,
        origin: String,
        submittedUrl: String,
        username: String,
        plainPassword: String,
        isNewPasswordField: Boolean,
        neverSaveOrigins: Set<String>
    ): CaptureDecision {
        val cleanOrigin = origin.trim().lowercase().trimEnd('/')
        if (cleanOrigin.isBlank() || plainPassword.isBlank()) return CaptureDecision.Ignore
        if (neverSaveOrigins.contains(cleanOrigin)) return CaptureDecision.Ignore

        val cleanUser = username.trim()
        val hash = sha256Hex(plainPassword)
        val key = suppressionKey(cleanOrigin, cleanUser, hash)
        if (dismissedHashes.contains(key) || savedHashes.contains(key)) {
            return CaptureDecision.Ignore
        }

        val path = extractPath(submittedUrl)
        pendingByTab[tabId] = PendingSubmission(
            tabId = tabId,
            origin = cleanOrigin,
            username = cleanUser,
            passwordHashHex = hash,
            submittedPath = path,
            isNewPasswordField = isNewPasswordField,
            submittedAtMs = clockMs()
        )
        return CaptureDecision.PendingWait
    }

    fun evaluatePageOutcome(
        tabId: String,
        currentOrigin: String,
        currentUrl: String,
        hasPasswordField: Boolean,
        hasErrorMarker: Boolean,
        httpStatusCode: Int = 200
    ): CaptureDecision {
        val pending = pendingByTab[tabId] ?: return CaptureDecision.Ignore
        val now = clockMs()
        if (now - pending.submittedAtMs > maxPendingAgeMs) {
            pendingByTab.remove(tabId)
            return CaptureDecision.ClearedOnFailure
        }

        val cleanCurrentOrigin = currentOrigin.trim().lowercase().trimEnd('/')
        // Cross-origin redirect is never proof of success.
        if (cleanCurrentOrigin.isNotBlank() && cleanCurrentOrigin != pending.origin) {
            pendingByTab.remove(tabId)
            return CaptureDecision.ClearedOnFailure
        }

        // Failure markers or 4xx/5xx clear pending state so the next attempt is re-armed cleanly.
        if (hasErrorMarker || httpStatusCode >= 400) {
            pendingByTab.remove(tabId)
            return CaptureDecision.ClearedOnFailure
        }

        val currentPath = extractPath(currentUrl)
        val navigated = currentPath != pending.submittedPath
        val fieldDisappeared = !hasPasswordField

        // Registration/new-password forms require explicit navigation to signal success.
        val succeeded = if (pending.isNewPasswordField) {
            navigated
        } else {
            navigated || fieldDisappeared
        }

        if (!succeeded) {
            // Still sitting on the same login form with no error yet — wait.
            return CaptureDecision.PendingWait
        }

        pendingByTab.remove(tabId)
        val key = suppressionKey(pending.origin, pending.username, pending.passwordHashHex)
        if (dismissedHashes.contains(key) || savedHashes.contains(key)) {
            return CaptureDecision.Ignore
        }
        return CaptureDecision.ConfirmedSuccess(
            origin = pending.origin,
            username = pending.username,
            isNewPasswordField = pending.isNewPasswordField
        )
    }

    fun markSaved(origin: String, username: String, plainPassword: String) {
        val key = suppressionKey(origin, username, sha256Hex(plainPassword))
        savedHashes.add(key)
        dismissedHashes.remove(key)
    }

    fun markRejected(origin: String, username: String, plainPassword: String) {
        val key = suppressionKey(origin, username, sha256Hex(plainPassword))
        dismissedHashes.add(key)
    }

    fun forgetUndo(origin: String, username: String, plainPassword: String) {
        val key = suppressionKey(origin, username, sha256Hex(plainPassword))
        savedHashes.remove(key)
    }

    fun clearTab(tabId: String) {
        pendingByTab.remove(tabId)
    }

    private fun suppressionKey(origin: String, username: String, hashHex: String): String =
        "${origin.trim().lowercase().trimEnd('/')}|${username.trim()}|$hashHex"

    companion object {
        val ERROR_MARKERS: List<String> = listOf(
            "incorrect",
            "invalid",
            "wrong password",
            "try again",
            "didn't match",
            "did not match",
            "authentication failed",
            "login failed",
            "sign in failed",
            "invalid credentials"
        )

        fun containsErrorMarker(snippet: String?): Boolean {
            if (snippet.isNullOrBlank()) return false
            val low = snippet.lowercase()
            return ERROR_MARKERS.any { low.contains(it) }
        }

        fun extractPath(url: String): String {
            val withoutScheme = url.substringAfter("://", url)
            val slashIdx = withoutScheme.indexOf('/')
            if (slashIdx < 0) return "/"
            val pathAndQuery = withoutScheme.substring(slashIdx)
            val endIdx = pathAndQuery.indexOfFirst { it == '#' }.takeIf { it >= 0 } ?: pathAndQuery.length
            return pathAndQuery.substring(0, endIdx).ifBlank { "/" }
        }

        fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            val sb = StringBuilder(digest.size * 2)
            for (b in digest) {
                sb.append(String.format("%02x", b))
            }
            return sb.toString()
        }
    }
}
