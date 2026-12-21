package com.skonester.shiira.browser.data

/**
 * Chrome-compatible CSV credential exporter & multi-manager importer (Part C5).
 *
 * - Exports Chrome columns: `name,url,username,password,note`
 * - Supports encrypted `.csv.enc` export via [RecoveryKeyCrypto] and plain `.csv` export.
 * - Imports exports from **Chrome, Bitwarden, LastPass, and 1Password**, mapping headers
 *   automatically and deduplicating on `origin + username` (keeping the newer entry).
 * - Never logs any imported or exported credential values.
 */
object CredentialCsvCodec {

    data class PlainCredentialRow(
        val name: String = "",
        val origin: String,
        val username: String,
        val password: String,
        val note: String = "",
        val updatedAtMs: Long = System.currentTimeMillis()
    )

    data class ImportSummary(
        val rows: List<PlainCredentialRow>,
        val importedCount: Int,
        val updatedCount: Int,
        val skippedCount: Int,
        val skipReasons: Map<String, Int>
    )

    const val EXPORT_HEADER = "name,url,username,password,note"

    fun exportPlainCsv(rows: List<PlainCredentialRow>): String {
        val sb = StringBuilder()
        sb.appendLine(EXPORT_HEADER)
        for (row in rows) {
            val cleanOrigin = normalizeOrigin(row.origin)
            val label = row.name.ifBlank { cleanOrigin.removePrefix("https://").removePrefix("http://") }
            sb.append(escapeCsv(label)).append(',')
            sb.append(escapeCsv(cleanOrigin)).append(',')
            sb.append(escapeCsv(row.username)).append(',')
            sb.append(escapeCsv(row.password)).append(',')
            sb.append(escapeCsv(row.note)).appendLine()
        }
        return sb.toString()
    }

    fun exportEncryptedCsv(rows: List<PlainCredentialRow>, recoveryWords: List<String>): String {
        return RecoveryKeyCrypto.encryptVaultBlob(exportPlainCsv(rows), recoveryWords)
    }

    fun importEncryptedCsv(blob: String, recoveryWords: List<String>): ImportSummary? {
        val plain = RecoveryKeyCrypto.decryptVaultBlob(blob.trim(), recoveryWords) ?: return null
        return importCsv(plain)
    }

    fun importCsv(
        csvText: String,
        existingKeysToTimestamp: Map<String, Long> = emptyMap(),
        defaultTimestampMs: Long = System.currentTimeMillis()
    ): ImportSummary {
        val records = parseRfc4180(csvText)
        if (records.isEmpty()) {
            return ImportSummary(emptyList(), 0, 0, 0, emptyMap())
        }

        val header = records.first().map { it.trim().lowercase().removePrefix("\uFEFF") }
        val urlIdx = findColumn(header, "url", "login_uri", "website", "uri", "origin")
        val userIdx = findColumn(header, "username", "login_username", "email", "user")
        val passIdx = findColumn(header, "password", "login_password", "pass")
        val nameIdx = findColumn(header, "name", "title", "item", "label")
        val noteIdx = findColumn(header, "note", "notes", "extra", "comment")

        if (urlIdx < 0 || passIdx < 0) {
            return ImportSummary(
                rows = emptyList(),
                importedCount = 0,
                updatedCount = 0,
                skippedCount = (records.size - 1).coerceAtLeast(0),
                skipReasons = mapOf("Missing required url or password column" to (records.size - 1).coerceAtLeast(0))
            )
        }

        val deduped = linkedMapOf<String, PlainCredentialRow>()
        val skipReasons = linkedMapOf<String, Int>()
        var skipped = 0
        var updated = 0

        fun addSkip(reason: String) {
            skipped++
            skipReasons[reason] = (skipReasons[reason] ?: 0) + 1
        }

        for (i in 1 until records.size) {
            val cols = records[i]
            if (cols.all { it.isBlank() }) continue

            val rawUrl = cols.getOrNull(urlIdx)?.trim().orEmpty()
            val rawUser = if (userIdx >= 0) cols.getOrNull(userIdx)?.trim().orEmpty() else ""
            val rawPass = cols.getOrNull(passIdx).orEmpty()
            val rawName = if (nameIdx >= 0) cols.getOrNull(nameIdx)?.trim().orEmpty() else ""
            val rawNote = if (noteIdx >= 0) cols.getOrNull(noteIdx)?.trim().orEmpty() else ""

            val cleanOrigin = normalizeOrigin(rawUrl)
            if (cleanOrigin.isBlank()) {
                addSkip("Invalid or empty URL")
                continue
            }
            if (rawPass.isBlank()) {
                addSkip("Empty password")
                continue
            }

            val key = dedupeKey(cleanOrigin, rawUser)
            val ts = defaultTimestampMs + i // Later rows in the same export win deterministically
            val row = PlainCredentialRow(
                name = rawName,
                origin = cleanOrigin,
                username = rawUser,
                password = rawPass,
                note = rawNote,
                updatedAtMs = ts
            )

            val prevInFile = deduped[key]
            if (prevInFile != null) {
                if (row.updatedAtMs >= prevInFile.updatedAtMs) {
                    deduped[key] = row
                }
                addSkip("Duplicate in file (kept newer)")
                continue
            }

            val existingTs = existingKeysToTimestamp[key]
            if (existingTs != null) {
                if (row.updatedAtMs > existingTs) {
                    deduped[key] = row
                    updated++
                } else {
                    addSkip("Older than saved login")
                }
            } else {
                deduped[key] = row
            }
        }

        val imported = (deduped.size - updated).coerceAtLeast(0)
        return ImportSummary(
            rows = deduped.values.toList(),
            importedCount = imported,
            updatedCount = updated,
            skippedCount = skipped,
            skipReasons = skipReasons
        )
    }

    fun dedupeKey(origin: String, username: String): String =
        "${normalizeOrigin(origin).lowercase()}|${username.trim()}"

    fun normalizeOrigin(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) ||
                trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("android://", ignoreCase = true) -> return ""
            trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
            else -> return ""
        }
        val scheme = withScheme.substringBefore("://").lowercase()
        val afterScheme = withScheme.substringAfter("://")
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#').lowercase()
        if (authority.isBlank() || authority.contains(" ")) return ""
        return "$scheme://$authority"
    }

    private fun findColumn(headers: List<String>, vararg candidates: String): Int {
        for (c in candidates) {
            val idx = headers.indexOfFirst { it == c }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        if (!needsQuotes) return value
        return "\"" + value.replace("\"", "\"\"") + "\""
    }

    internal fun parseRfc4180(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = text.length

        while (i < len) {
            val ch = text[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                    }
                    '\r' -> {
                        if (i + 1 < len && text[i + 1] == '\n') i++
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    '\n' -> {
                        currentRow.add(field.toString())
                        field.setLength(0)
                        rows.add(currentRow.toList())
                        currentRow.clear()
                    }
                    else -> field.append(ch)
                }
            }
            i++
        }
        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString())
            rows.add(currentRow.toList())
        }
        return rows
    }
}
