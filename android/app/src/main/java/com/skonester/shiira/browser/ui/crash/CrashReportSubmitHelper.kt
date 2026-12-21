package com.skonester.shiira.browser.ui.crash

import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import com.skonester.shiira.browser.data.CommunityReportApi
import com.skonester.shiira.browser.data.CommunityReportCategory
import com.skonester.shiira.browser.data.CommunityReportKind

/**
 * Sanitizes and submits an anonymous crash report directly from the isolated
 * `:crash_recovery` process to the existing Shiira community reports endpoint.
 * Zero third-party SDKs, zero Room/DataStore access, zero URLs/secrets/PII sent.
 */
object CrashReportSubmitHelper {

    private val URL_REGEX = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val SECRET_REGEX = Regex(
        """(bearer|token|password|passwd|secret|apikey|api_key|authorization|cookie|sessionid)\s*[:=]\s*\S+""",
        RegexOption.IGNORE_CASE
    )
    private val TOKEN_BLOB_REGEX = Regex("""[A-Za-z0-9_-]{32,}""")

    fun sanitizeLine(input: String): String {
        return input
            .replace(URL_REGEX, "[url-removed]")
            .replace(EMAIL_REGEX, "[email-removed]")
            .replace(SECRET_REGEX) { "${it.groupValues[1]}=[redacted]" }
            .replace(TOKEN_BLOB_REGEX, "[id-redacted]")
            .trim()
    }

    fun buildSanitizedDescription(report: ShiiraCrashGuardian.CrashReportEntry): String {
        val shortException = report.exceptionClass.substringAfterLast('.').ifBlank { "RuntimeException" }
        val safeMsg = sanitizeLine(report.message).take(260)
        val safeLocation = sanitizeLine(report.primaryLocation).take(140)
        val safeAppFrames = report.stackTrace.lines()
            .filterIndexed { idx, line ->
                idx == 0 ||
                    line.contains("com.skonester.shiira.browser") ||
                    line.trimStart().startsWith("Caused by:")
            }
            .take(18)
            .joinToString("\n") { sanitizeLine(it).take(160) }

        return buildString {
            appendLine("Crash summary (sent anonymously from Crash Guardian)")
            appendLine("Exception: $shortException")
            appendLine("Location: $safeLocation")
            appendLine("Thread: ${report.threadName}")
            if (safeMsg.isNotBlank()) {
                appendLine("Message: $safeMsg")
            }
            if (safeAppFrames.isNotBlank()) {
                appendLine()
                appendLine("Filtered stack frames:")
                append(safeAppFrames)
            }
        }.trim().take(1950)
    }

    fun buildSanitizedTitle(report: ShiiraCrashGuardian.CrashReportEntry): String {
        val shortException = report.exceptionClass.substringAfterLast('.').ifBlank { "RuntimeException" }
        val shortLoc = sanitizeLine(report.primaryLocation).substringAfterLast('/').take(48)
        val raw = if (shortLoc.isNotBlank() && shortLoc != "Unknown source location") {
            "Crash: $shortException ($shortLoc)"
        } else {
            "Crash: $shortException"
        }
        return raw.take(115)
    }

    suspend fun submitAnonymously(report: ShiiraCrashGuardian.CrashReportEntry): Result<String> {
        return CommunityReportApi.submitAnonymousReport(
            kind = CommunityReportKind.BUG,
            category = CommunityReportCategory.PERFORMANCE,
            title = buildSanitizedTitle(report),
            description = buildSanitizedDescription(report)
        )
    }
}
