package com.skonester.shiira.browser.browser.gecko

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages user-imported `.user.js` / `.js` Userscripts stored locally in `filesDir/userscripts/`
 * and dispatches enabled scripts to [EngineCookieSyncBridge] for isolated execution inside
 * Mozilla GeckoView tabs.
 */
object UserscriptManager {

    private const val TAG = "UserscriptManager"
    private const val STORE_DIR_NAME = "userscripts"
    private const val INDEX_FILE_NAME = "index.json"
    private const val MAX_SCRIPT_BYTES = 2L * 1024L * 1024L // 2 MB per script

    enum class UserscriptRunAt(val geckoValue: String, val label: String) {
        DOCUMENT_START("document_start", "Document start"),
        DOCUMENT_END("document_end", "Document end"),
        DOCUMENT_IDLE("document_idle", "Document idle");

        companion object {
            fun fromDirective(raw: String?): UserscriptRunAt {
                return when (raw?.trim()?.lowercase(Locale.US)) {
                    "document-start", "document_start" -> DOCUMENT_START
                    "document-idle", "document_idle" -> DOCUMENT_IDLE
                    else -> DOCUMENT_END
                }
            }
        }
    }

    data class InstalledUserscript(
        val id: String,
        val name: String,
        val namespace: String = "",
        val version: String = "1.0",
        val description: String = "",
        val author: String = "",
        val matches: List<String> = listOf("*://*/*"),
        val includes: List<String> = emptyList(),
        val excludes: List<String> = emptyList(),
        val runAt: UserscriptRunAt = UserscriptRunAt.DOCUMENT_END,
        val enabled: Boolean = true,
        val allowInPrivateBrowsing: Boolean = false,
        val sourceUrl: String? = null,
        val fileName: String = "",
        val updatedAtMs: Long = System.currentTimeMillis()
    ) {
        fun effectiveRulesSummary(): String {
            val combined = matches + includes
            return when {
                combined.isEmpty() -> "All HTTP/HTTPS sites"
                combined.size == 1 -> combined.first()
                else -> "${combined.first()} (+${combined.size - 1} more)"
            }
        }
    }

    data class ParsedUserscriptMetadata(
        val name: String,
        val namespace: String,
        val version: String,
        val description: String,
        val author: String,
        val matches: List<String>,
        val includes: List<String>,
        val excludes: List<String>,
        val runAt: UserscriptRunAt
    )

    data class PendingUserscriptInstall(
        val metadata: ParsedUserscriptMetadata,
        val code: String,
        val fileName: String,
        val sourceUrl: String?,
        val onConfirm: (allowInIncognito: Boolean) -> Unit,
        val onCancel: () -> Unit,
        val onOpenSourceInTab: (() -> Unit)? = null
    )

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val storeLock = Any()
    private val importInProgress = AtomicBoolean(false)

    @Volatile
    private var appContextRef: Context? = null

    @Volatile
    private var initialized = false

    private val _scripts = MutableStateFlow<List<InstalledUserscript>>(emptyList())
    val scripts: StateFlow<List<InstalledUserscript>> = _scripts.asStateFlow()

    private val _pendingInstallPrompt = MutableStateFlow<PendingUserscriptInstall?>(null)
    val pendingInstallPrompt: StateFlow<PendingUserscriptInstall?> = _pendingInstallPrompt.asStateFlow()

    private val _lastStatusMessage = MutableStateFlow<String?>(null)
    val lastStatusMessage: StateFlow<String?> = _lastStatusMessage.asStateFlow()

    fun isUserscriptUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val clean = url.trim()
        if (!clean.startsWith("https://", ignoreCase = true)) return false
        val path = runCatching { java.net.URI(clean).path }.getOrNull()
            ?: runCatching { Uri.parse(clean)?.path }.getOrNull()
            ?: return false
        return path.lowercase(Locale.US).endsWith(".user.js")
    }

    fun ensureLoaded(context: Context) {
        val appCtx = context.applicationContext
        appContextRef = appCtx
        if (initialized) return
        synchronized(storeLock) {
            if (initialized) return
            val loaded = readIndexFromDisk(appCtx)
            _scripts.value = loaded
            initialized = true
        }
        syncToBridge()
    }

    fun syncToBridge() {
        val ctx = appContextRef ?: return
        val payloads = _scripts.value
            .filter { it.enabled }
            .mapNotNull { script ->
                val code = readScriptCode(ctx, script.id) ?: return@mapNotNull null
                EngineCookieSyncBridge.UserscriptPayload(
                    id = script.id,
                    name = script.name,
                    matches = script.matches,
                    includes = script.includes,
                    excludes = script.excludes,
                    runAt = script.runAt.geckoValue,
                    allowInPrivateBrowsing = script.allowInPrivateBrowsing,
                    code = code
                )
            }
        EngineCookieSyncBridge.updateUserscripts(payloads)
    }

    fun readScriptCode(context: Context, scriptId: String): String? {
        val file = scriptFileForId(context.applicationContext, scriptId)
        if (!file.exists() || !file.isFile) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun clearStatusMessage() {
        _lastStatusMessage.value = null
    }

    fun importFromContentUri(
        context: Context,
        contentUri: Uri,
        onResult: (Result<InstalledUserscript>) -> Unit = {}
    ) {
        if (!importInProgress.compareAndSet(false, true)) {
            onResult(Result.failure(IllegalStateException("Another script import is already in progress.")))
            return
        }
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        ioScope.launch {
            fun fail(msg: String) {
                importInProgress.set(false)
                _lastStatusMessage.value = msg
                mainHandler.post { onResult(Result.failure(IllegalArgumentException(msg))) }
            }
            try {
                val resolver = appCtx.contentResolver
                var displayName = "userscript.user.js"
                var reportedSize = -1L
                resolver.query(contentUri, null, null, null, null)?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (cursor.moveToFirst()) {
                        if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) reportedSize = cursor.getLong(sizeIdx)
                    }
                }
                val lowerName = displayName.lowercase(Locale.US)
                if (lowerName.endsWith(".crx")) {
                    fail("Chrome (.crx) extensions are not supported. Use a Firefox (.xpi) add-on or a .user.js userscript.")
                    return@launch
                }
                if (lowerName.endsWith(".xpi")) {
                    fail("This looks like a Firefox .xpi extension. Use 'Import .xpi File' to install it.")
                    return@launch
                }
                if (reportedSize > MAX_SCRIPT_BYTES) {
                    fail("Userscript is too large (maximum 2 MB).")
                    return@launch
                }
                val stream = resolver.openInputStream(contentUri)
                if (stream == null) {
                    fail("Could not read selected script file.")
                    return@launch
                }
                val bytes = stream.use { input -> readBoundedBytes(input, MAX_SCRIPT_BYTES) }
                if (bytes == null) {
                    fail("Userscript exceeds the 2 MB size limit.")
                    return@launch
                }
                if (bytes.isEmpty()) {
                    fail("Selected script file is empty.")
                    return@launch
                }
                if (looksBinaryPayload(bytes)) {
                    fail("Selected file is binary or an archive, not a valid JavaScript (.user.js) userscript.")
                    return@launch
                }
                val code = bytes.toString(Charsets.UTF_8)
                importInProgress.set(false)
                promptAndSaveScript(
                    context = appCtx,
                    rawCode = code,
                    fileName = displayName,
                    sourceUrl = null,
                    requireConfirmation = true,
                    onOpenSourceInTab = null,
                    onResult = onResult
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Failed importing userscript from $contentUri", t)
                fail(t.message ?: "Failed to read userscript file.")
            }
        }
    }

    fun installFromUrl(
        context: Context,
        url: String,
        onOpenSourceInTab: (() -> Unit)? = null,
        onResult: (Result<InstalledUserscript>) -> Unit = {}
    ) {
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("https://", ignoreCase = true)) {
            val msg = "Userscript URLs must use HTTPS."
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        if (!importInProgress.compareAndSet(false, true)) {
            onResult(Result.failure(IllegalStateException("Another script download is already in progress.")))
            return
        }
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        ioScope.launch {
            fun fail(msg: String) {
                importInProgress.set(false)
                _lastStatusMessage.value = msg
                mainHandler.post { onResult(Result.failure(IllegalStateException(msg))) }
            }
            try {
                val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                }
                try {
                    if (conn.responseCode !in 200..299) {
                        fail("Could not fetch userscript (HTTP ${conn.responseCode}).")
                        return@launch
                    }
                    val bytes = conn.inputStream.use { readBoundedBytes(it, MAX_SCRIPT_BYTES) }
                    if (bytes == null || bytes.isEmpty()) {
                        fail("Downloaded userscript is empty or exceeds 2 MB.")
                        return@launch
                    }
                    if (looksBinaryPayload(bytes)) {
                        fail("Downloaded file is not a valid text userscript.")
                        return@launch
                    }
                    val fileName = Uri.parse(cleanUrl).lastPathSegment
                        ?.takeIf { it.isNotBlank() }
                        ?: "userscript.user.js"
                    importInProgress.set(false)
                    promptAndSaveScript(
                        context = appCtx,
                        rawCode = bytes.toString(Charsets.UTF_8),
                        fileName = fileName,
                        sourceUrl = cleanUrl,
                        requireConfirmation = true,
                        onOpenSourceInTab = onOpenSourceInTab,
                        onResult = onResult
                    )
                } finally {
                    conn.disconnect()
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Failed downloading userscript $cleanUrl", t)
                fail(t.message ?: "Failed to download userscript.")
            }
        }
    }

    fun promptAndSaveScript(
        context: Context,
        rawCode: String,
        fileName: String = "custom.user.js",
        sourceUrl: String? = null,
        requireConfirmation: Boolean = true,
        onOpenSourceInTab: (() -> Unit)? = null,
        onResult: (Result<InstalledUserscript>) -> Unit = {}
    ) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val trimmed = rawCode.trim()
        if (trimmed.isBlank()) {
            val msg = "Script code cannot be empty."
            _lastStatusMessage.value = msg
            onResult(Result.failure(IllegalArgumentException(msg)))
            return
        }
        val fallbackName = fileName
            .removeSuffix(".user.js")
            .removeSuffix(".js")
            .ifBlank { "Custom Userscript" }
        val meta = parseUserscriptMetadata(rawCode, fallbackName = fallbackName)

        fun commitSave(allowInIncognito: Boolean) {
            val saved = saveParsedScript(
                context = appCtx,
                meta = meta,
                code = rawCode,
                fileName = fileName,
                sourceUrl = sourceUrl,
                allowInIncognito = allowInIncognito
            )
            _lastStatusMessage.value = "Installed userscript: ${saved.name}"
            onResult(Result.success(saved))
        }

        if (!requireConfirmation) {
            commitSave(allowInIncognito = false)
            return
        }

        mainHandler.post {
            _pendingInstallPrompt.value = PendingUserscriptInstall(
                metadata = meta,
                code = rawCode,
                fileName = fileName,
                sourceUrl = sourceUrl,
                onConfirm = { allowInIncognito ->
                    _pendingInstallPrompt.value = null
                    commitSave(allowInIncognito = allowInIncognito)
                },
                onCancel = {
                    _pendingInstallPrompt.value = null
                    onResult(Result.failure(IllegalStateException("Userscript installation cancelled.")))
                },
                onOpenSourceInTab = onOpenSourceInTab?.let { opener ->
                    {
                        _pendingInstallPrompt.value = null
                        opener()
                    }
                }
            )
        }
    }

    fun updateScriptCode(
        context: Context,
        scriptId: String,
        newCode: String
    ): Result<InstalledUserscript> {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        if (newCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Script code cannot be empty."))
        }
        if (newCode.toByteArray(Charsets.UTF_8).size > MAX_SCRIPT_BYTES) {
            return Result.failure(IllegalArgumentException("Userscript exceeds 2 MB limit."))
        }
        val updated: InstalledUserscript
        synchronized(storeLock) {
            val current = _scripts.value
            val existing = current.firstOrNull { it.id == scriptId }
                ?: return Result.failure(IllegalArgumentException("Userscript not found."))
            val meta = parseUserscriptMetadata(newCode, fallbackName = existing.name)
            updated = existing.copy(
                name = meta.name,
                namespace = meta.namespace,
                version = meta.version,
                description = meta.description,
                author = meta.author,
                matches = meta.matches,
                includes = meta.includes,
                excludes = meta.excludes,
                runAt = meta.runAt,
                updatedAtMs = System.currentTimeMillis()
            )
            scriptFileForId(appCtx, existing.id).writeText(newCode, Charsets.UTF_8)
            val next = current.map { if (it.id == scriptId) updated else it }
            writeIndexToDisk(appCtx, next)
            _scripts.value = next
        }
        syncToBridge()
        _lastStatusMessage.value = "Updated userscript: ${updated.name}"
        return Result.success(updated)
    }

    fun setEnabled(context: Context, scriptId: String, enabled: Boolean) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        synchronized(storeLock) {
            val next = _scripts.value.map { script ->
                if (script.id == scriptId) script.copy(enabled = enabled) else script
            }
            writeIndexToDisk(appCtx, next)
            _scripts.value = next
        }
        syncToBridge()
    }

    fun setAllowedInPrivateBrowsing(context: Context, scriptId: String, allowed: Boolean) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        synchronized(storeLock) {
            val next = _scripts.value.map { script ->
                if (script.id == scriptId) script.copy(allowInPrivateBrowsing = allowed) else script
            }
            writeIndexToDisk(appCtx, next)
            _scripts.value = next
        }
        syncToBridge()
    }

    fun removeScript(context: Context, scriptId: String) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        var removedName: String? = null
        synchronized(storeLock) {
            val current = _scripts.value
            val target = current.firstOrNull { it.id == scriptId }
            removedName = target?.name
            val next = current.filterNot { it.id == scriptId }
            runCatching { scriptFileForId(appCtx, scriptId).delete() }
            writeIndexToDisk(appCtx, next)
            _scripts.value = next
        }
        syncToBridge()
        removedName?.let { _lastStatusMessage.value = "Removed userscript: $it" }
    }

    /**
     * Parses a standard `==UserScript== ... ==/UserScript==` metadata block.
     * Falls back to matching all HTTP(S) URLs and `document_end` when omitted.
     */
    fun parseUserscriptMetadata(
        code: String,
        fallbackName: String = "Custom Userscript"
    ): ParsedUserscriptMetadata {
        var name = fallbackName.ifBlank { "Custom Userscript" }
        var namespace = ""
        var version = "1.0"
        var description = ""
        var author = ""
        val matches = mutableListOf<String>()
        val includes = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        var runAt = UserscriptRunAt.DOCUMENT_END

        val headerRegex = Regex(
            pattern = """//\s*==UserScript==([\s\S]*?)//\s*==/UserScript=="""
        )
        val headerMatch = headerRegex.find(code)
        if (headerMatch != null) {
            val lines = headerMatch.groupValues[1].lines()
            val directiveRegex = Regex("""^\s*//\s*@([A-Za-z0-9_-]+)\s+(.+?)\s*$""")
            for (line in lines) {
                val m = directiveRegex.find(line) ?: continue
                val key = m.groupValues[1].lowercase(Locale.US)
                val value = m.groupValues[2].trim()
                if (value.isBlank()) continue
                when (key) {
                    "name" -> name = value
                    "namespace" -> namespace = value
                    "version" -> version = value
                    "description" -> description = value
                    "author" -> author = value
                    "match" -> matches.add(value)
                    "include" -> includes.add(value)
                    "exclude", "exclude-match" -> excludes.add(value)
                    "run-at" -> runAt = UserscriptRunAt.fromDirective(value)
                }
            }
        }

        val normalizedMatches = if (matches.isEmpty() && includes.isEmpty()) {
            listOf("*://*/*")
        } else {
            matches.distinct()
        }

        return ParsedUserscriptMetadata(
            name = name,
            namespace = namespace,
            version = version,
            description = description,
            author = author,
            matches = normalizedMatches,
            includes = includes.distinct(),
            excludes = excludes.distinct(),
            runAt = runAt
        )
    }

    internal fun looksBinaryPayload(bytes: ByteArray): Boolean {
        if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) return true // ZIP / XPI
        if (bytes.size >= 4 &&
            bytes[0] == 0x43.toByte() &&
            bytes[1] == 0x72.toByte() &&
            bytes[2] == 0x32.toByte() &&
            bytes[3] == 0x34.toByte()
        ) {
            return true // CRX
        }
        val sampleLen = bytes.size.coerceAtMost(2048)
        for (i in 0 until sampleLen) {
            if (bytes[i] == 0.toByte()) return true
        }
        return false
    }

    private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Long): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun saveParsedScript(
        context: Context,
        meta: ParsedUserscriptMetadata,
        code: String,
        fileName: String,
        sourceUrl: String?,
        allowInIncognito: Boolean
    ): InstalledUserscript {
        val saved: InstalledUserscript
        synchronized(storeLock) {
            val current = _scripts.value
            val existing = current.firstOrNull {
                it.name.equals(meta.name, ignoreCase = true) &&
                    it.namespace == meta.namespace
            }
            val scriptId = existing?.id ?: "us_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            saved = InstalledUserscript(
                id = scriptId,
                name = meta.name,
                namespace = meta.namespace,
                version = meta.version,
                description = meta.description,
                author = meta.author,
                matches = meta.matches,
                includes = meta.includes,
                excludes = meta.excludes,
                runAt = meta.runAt,
                enabled = true,
                allowInPrivateBrowsing = existing?.allowInPrivateBrowsing ?: allowInIncognito,
                sourceUrl = sourceUrl ?: existing?.sourceUrl,
                fileName = fileName,
                updatedAtMs = System.currentTimeMillis()
            )
            scriptFileForId(context, scriptId).writeText(code, Charsets.UTF_8)
            val next = if (existing != null) {
                current.map { if (it.id == scriptId) saved else it }
            } else {
                current + saved
            }
            writeIndexToDisk(context, next)
            _scripts.value = next
        }
        syncToBridge()
        return saved
    }

    private fun storeDir(context: Context): File =
        File(context.filesDir, STORE_DIR_NAME).apply { mkdirs() }

    private fun scriptFileForId(context: Context, scriptId: String): File {
        val safeId = scriptId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(storeDir(context), "$safeId.user.js")
    }

    private fun readIndexFromDisk(context: Context): List<InstalledUserscript> {
        val indexFile = File(storeDir(context), INDEX_FILE_NAME)
        if (!indexFile.exists() || !indexFile.isFile) return emptyList()
        return runCatching {
            val raw = indexFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").trim()
                    val name = obj.optString("name").trim()
                    if (id.isBlank() || name.isBlank()) continue
                    if (!scriptFileForId(context, id).exists()) continue
                    add(
                        InstalledUserscript(
                            id = id,
                            name = name,
                            namespace = obj.optString("namespace"),
                            version = obj.optString("version", "1.0"),
                            description = obj.optString("description"),
                            author = obj.optString("author"),
                            matches = jsonArrayToList(obj.optJSONArray("matches")).ifEmpty { listOf("*://*/*") },
                            includes = jsonArrayToList(obj.optJSONArray("includes")),
                            excludes = jsonArrayToList(obj.optJSONArray("excludes")),
                            runAt = UserscriptRunAt.fromDirective(obj.optString("runAt")),
                            enabled = obj.optBoolean("enabled", true),
                            allowInPrivateBrowsing = obj.optBoolean("allowInPrivateBrowsing", false),
                            sourceUrl = obj.optString("sourceUrl").takeIf { it.isNotBlank() },
                            fileName = obj.optString("fileName"),
                            updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis())
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeIndexToDisk(context: Context, list: List<InstalledUserscript>) {
        runCatching {
            val arr = JSONArray()
            list.forEach { script ->
                arr.put(
                    JSONObject().apply {
                        put("id", script.id)
                        put("name", script.name)
                        put("namespace", script.namespace)
                        put("version", script.version)
                        put("description", script.description)
                        put("author", script.author)
                        put("matches", JSONArray(script.matches))
                        put("includes", JSONArray(script.includes))
                        put("excludes", JSONArray(script.excludes))
                        put("runAt", script.runAt.geckoValue)
                        put("enabled", script.enabled)
                        put("allowInPrivateBrowsing", script.allowInPrivateBrowsing)
                        put("sourceUrl", script.sourceUrl.orEmpty())
                        put("fileName", script.fileName)
                        put("updatedAtMs", script.updatedAtMs)
                    }
                )
            }
            val dir = storeDir(context)
            val tmp = File(dir, "$INDEX_FILE_NAME.tmp")
            val dest = File(dir, INDEX_FILE_NAME)
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(dest)) {
                dest.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }.onFailure { t ->
            Log.w(TAG, "Failed writing userscript index", t)
        }
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i)?.trim()?.takeIf { it.isNotBlank() }?.let { add(it) }
            }
        }
    }
}
