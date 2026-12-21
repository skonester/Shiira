package com.skonester.shiira.browser.data

import java.security.SecureRandom
import kotlin.math.log2

/**
 * Pure-JVM Password Vault helpers for strength estimation, reuse detection, and
 * cryptographically secure password generation (Chrome / Bitwarden parity).
 */
object PasswordVaultHelpers {

    enum class PasswordStrength(val label: String, val score: Float) {
        WEAK("Weak", 0.30f),
        FAIR("Fair", 0.62f),
        STRONG("Strong", 1.0f)
    }

    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#$%^&*-_=+?"
    private val secureRandom = SecureRandom()

    fun evaluateStrength(password: String): PasswordStrength {
        if (password.isBlank()) return PasswordStrength.WEAK
        val hasLower = password.any { it.isLowerCase() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }

        var charsetSize = 0
        if (hasLower) charsetSize += 26
        if (hasUpper) charsetSize += 26
        if (hasDigit) charsetSize += 10
        if (hasSymbol) charsetSize += 28

        val entropyBits = if (charsetSize > 0) password.length * log2(charsetSize.toDouble()) else 0.0
        val varietyCount = listOf(hasLower, hasUpper, hasDigit, hasSymbol).count { it }
        val uniqueChars = password.toSet().size

        return when {
            password.length < 8 || uniqueChars <= 3 || entropyBits < 36.0 -> PasswordStrength.WEAK
            password.length >= 12 && varietyCount >= 3 && entropyBits >= 62.0 -> PasswordStrength.STRONG
            entropyBits >= 46.0 && varietyCount >= 2 -> PasswordStrength.FAIR
            else -> PasswordStrength.WEAK
        }
    }

    fun generateStrongPassword(
        length: Int = 20,
        includeDigits: Boolean = true,
        includeSymbols: Boolean = true
    ): String {
        val safeLen = length.coerceIn(10, 48)
        val pools = mutableListOf(LOWER, UPPER)
        if (includeDigits) pools.add(DIGITS)
        if (includeSymbols) pools.add(SYMBOLS)
        val combined = pools.joinToString("")

        val chars = CharArray(safeLen)
        var idx = 0
        // Guarantee at least one character from every selected pool.
        pools.forEach { pool ->
            if (idx < safeLen) {
                chars[idx++] = pool[secureRandom.nextInt(pool.length)]
            }
        }
        while (idx < safeLen) {
            chars[idx++] = combined[secureRandom.nextInt(combined.length)]
        }
        // Fisher-Yates shuffle using SecureRandom.
        for (i in safeLen - 1 downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    /** Returns IDs of credentials whose plaintext passwords appear more than once. */
    fun findReusedCredentialIds(idToPlainPassword: Map<Long, String>): Set<Long> {
        if (idToPlainPassword.size < 2) return emptySet()
        val bySecret = idToPlainPassword.entries
            .filter { it.value.isNotEmpty() }
            .groupBy { it.value }
        return bySecret.values
            .filter { it.size > 1 }
            .flatten()
            .map { it.key }
            .toSet()
    }

    fun formatCompactDate(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return "Never"
        val diff = (nowMs - timestampMs).coerceAtLeast(0L)
        val minute = 60_000L
        val hour = 60 * minute
        val day = 24 * hour
        return when {
            diff < minute -> "Just now"
            diff < hour -> "${diff / minute}m ago"
            diff < day -> "${diff / hour}h ago"
            diff < 7 * day -> "${diff / day}d ago"
            else -> {
                val cal = java.util.Calendar.getInstance().apply { timeInMillis = timestampMs }
                val months = arrayOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
                val m = months.getOrElse(cal.get(java.util.Calendar.MONTH)) { "" }
                "$m ${cal.get(java.util.Calendar.DAY_OF_MONTH)}, ${cal.get(java.util.Calendar.YEAR)}"
            }
        }
    }
}
