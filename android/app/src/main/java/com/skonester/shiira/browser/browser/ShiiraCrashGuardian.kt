package com.skonester.shiira.browser.browser

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.core.content.edit
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.ui.crash.CrashRecoveryActivity
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.CoroutineContext
import kotlin.system.exitProcess
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Global runtime crash interceptor, safe-boot guard, and persistent diagnostic logger.
 *
 * 1. Captures uncaught exceptions on any thread, persists the full stack trace and root-cause
 *    source file/line to disk, and launches [CrashRecoveryActivity] in an isolated process so the
 *    user gets an actionable recovery screen instead of an opaque "App keeps stopping" dialog.
 * 2. Detects rapid consecutive startup crashes (Safe-Boot Guard) and automatically enables
 *    safe recovery mode on the next launch to prevent crash loops.
 * 3. Records caught non-fatal runtime exceptions (`recordNonFatal`) so developers can inspect
 *    silent background errors inside Developer Tools -> Error Log.
 */
object ShiiraCrashGuardian {

    private const val PREFS_NAME = "shiira_crash_guardian_prefs"
    private const val KEY_LAST_BOOT_MS = "last_boot_start_ms"
    private const val KEY_FAST_CRASH_STREAK = "fast_crash_streak"
    private const val KEY_SAFE_MODE_ACTIVE = "safe_mode_active"
    private const val KEY_SAFE_MODE_WIPE_TABS = "safe_mode_wipe_tabs"

    private const val REPORTS_FILE_NAME = "shiira_crash_reports.json"
    private const val LAST_FATAL_FILE_NAME = "shiira_last_fatal_crash.json"
    private const val MAX_STORED_REPORTS = 35
    private const val FAST_CRASH_WINDOW_MS = 4_500L

    const val EXTRA_CRASH_JSON = "com.skonester.shiira.browser.EXTRA_CRASH_JSON"
    const val EXTRA_IS_PREVIEW = "com.skonester.shiira.browser.EXTRA_IS_PREVIEW"

    private val installed = AtomicBoolean(false)
    private val handlingFatal = AtomicBoolean(false)
    private val idCounter = AtomicLong(System.currentTimeMillis())
    private val ioExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "shiira-crash-io").apply { isDaemon = true }
    }

    @Volatile
    private var appContext: Context? = null

    @Volatile
    var isSafeRecoveryBoot: Boolean = false
        private set

    private val _reportsFlow = MutableStateFlow<List<CrashReportEntry>>(emptyList())
    val reportsFlow: StateFlow<List<CrashReportEntry>> = _reportsFlow.asStateFlow()

    data class CrashReportEntry(
        val id: Long,
        val timestampMs: Long,
        val isFatal: Boolean,
        val tag: String,
        val exceptionClass: String,
        val message: String,
        val primaryLocation: String,
        val threadName: String,
        val appVersion: String,
        val deviceInfo: String,
        val stackTrace: String
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("id", id)
            put("timestampMs", timestampMs)
            put("isFatal", isFatal)
            put("tag", tag)
            put("exceptionClass", exceptionClass)
            put("message", message)
            put("primaryLocation", primaryLocation)
            put("threadName", threadName)
            put("appVersion", appVersion)
            put("deviceInfo", deviceInfo)
            put("stackTrace", stackTrace)
        }

        fun formatFullReport(): String = buildString {
            appendLine("=== SHIIRA BROWSER DIAGNOSTIC REPORT ===")
            appendLine("Severity      : ${if (isFatal) "FATAL UNCAUGHT CRASH" else "NON-FATAL ($tag)"}")
            appendLine("Timestamp     : ${formatFullTimestamp(timestampMs)}")
            appendLine("Location      : $primaryLocation")
            appendLine("Exception     : $exceptionClass")
            appendLine("Message       : ${message.ifBlank { "(no message)" }}")
            appendLine("Thread        : $threadName")
            appendLine("App Version   : $appVersion")
            appendLine("Device & OS   : $deviceInfo")
            appendLine()
            appendLine("--- STACK TRACE ---")
            appendLine(stackTrace.trim())
        }

        companion object {
            fun fromJson(obj: JSONObject): CrashReportEntry = CrashReportEntry(
                id = obj.optLong("id", System.currentTimeMillis()),
                timestampMs = obj.optLong("timestampMs", System.currentTimeMillis()),
                isFatal = obj.optBoolean("isFatal", true),
                tag = obj.optString("tag", "CRASH"),
                exceptionClass = obj.optString("exceptionClass", "UnknownException"),
                message = obj.optString("message", ""),
                primaryLocation = obj.optString("primaryLocation", "Unknown location"),
                threadName = obj.optString("threadName", "main"),
                appVersion = obj.optString(
                    "appVersion",
                    "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
                ),
                deviceInfo = obj.optString("deviceInfo", defaultDeviceInfo()),
                stackTrace = obj.optString("stackTrace", "")
            )
        }
    }

    fun isCrashRecoveryProcess(context: Context): Boolean {
        return runCatching {
            val pid = Process.myPid()
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val procName = am?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
            procName?.endsWith(":crash_recovery") == true
        }.getOrDefault(false)
    }

    fun install(context: Context) {
        val appCtx = context.applicationContext
        appContext = appCtx
        ioExecutor.execute {
            runCatching { loadReportsFromDisk(appCtx, mergeWithInMemory = true) }
        }

        if (!installed.compareAndSet(false, true)) return

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (!handlingFatal.compareAndSet(false, true)) {
                previousHandler?.uncaughtException(thread, throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            try {
                handleUncaughtCrash(appCtx, thread, throwable)
            } catch (_: Throwable) {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
    }

    fun onAppBootStart(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastBoot = prefs.getLong(KEY_LAST_BOOT_MS, 0L)
            val streak = prefs.getInt(KEY_FAST_CRASH_STREAK, 0)
            val explicitSafeMode = prefs.getBoolean(KEY_SAFE_MODE_ACTIVE, false)

            if (explicitSafeMode || streak >= 2) {
                isSafeRecoveryBoot = true
                prefs.edit()
                    .putBoolean(KEY_SAFE_MODE_ACTIVE, false)
                    .putBoolean(KEY_SAFE_MODE_WIPE_TABS, true)
                    .putLong(KEY_LAST_BOOT_MS, now)
                    .apply()
            } else {
                prefs.edit().putLong(KEY_LAST_BOOT_MS, now).apply()
            }
        }
    }

    fun onAppBootHealthy(context: Context) {
        runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putInt(KEY_FAST_CRASH_STREAK, 0)
                .putBoolean(KEY_SAFE_MODE_ACTIVE, false)
                .apply()
        }
    }

    fun consumeSafeRecoveryBootFlag(): Boolean {
        val wasSafe = isSafeRecoveryBoot
        isSafeRecoveryBoot = false
        return wasSafe
    }

    @SuppressLint("ApplySharedPref")
    fun consumeSafeModeWipeTabsFlag(context: Context): Boolean {
        return runCatching {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val shouldWipe = prefs.getBoolean(KEY_SAFE_MODE_WIPE_TABS, false)
            if (shouldWipe) {
                prefs.edit(commit = true) { putBoolean(KEY_SAFE_MODE_WIPE_TABS, false) }
            }
            shouldWipe
        }.getOrDefault(false)
    }

    fun coroutineExceptionHandler(tag: String = "COROUTINE"): CoroutineExceptionHandler =
        CoroutineExceptionHandler { _: CoroutineContext, throwable: Throwable ->
            recordNonFatal(tag, throwable)
        }

    fun recordNonFatal(tag: String, throwable: Throwable, context: Context? = appContext) {
        runCatching {
            val entry = buildReportEntry(
                isFatal = false,
                tag = tag,
                thread = Thread.currentThread(),
                throwable = throwable
            )
            val updated = synchronized(this) {
                val next = (listOf(entry) + _reportsFlow.value).take(MAX_STORED_REPORTS)
                _reportsFlow.value = next
                next
            }
            if (context != null) {
                val appCtx = context.applicationContext
                ioExecutor.execute {
                    saveReportsToDisk(appCtx, updated)
                }
            }
        }
    }

    fun clearAllReports(context: Context? = appContext) {
        synchronized(this) {
            _reportsFlow.value = emptyList()
        }
        val appCtx = context?.applicationContext ?: return
        ioExecutor.execute {
            runCatching {
                File(appCtx.filesDir, REPORTS_FILE_NAME).delete()
                File(appCtx.filesDir, LAST_FATAL_FILE_NAME).delete()
            }
        }
    }

    fun readLastFatalReport(context: Context): CrashReportEntry? {
        return runCatching {
            val file = File(context.applicationContext.filesDir, LAST_FATAL_FILE_NAME)
            if (!file.exists()) return null
            CrashReportEntry.fromJson(JSONObject(file.readText()))
        }.getOrNull()
    }

    fun launchPreviewCrashScreen(context: Context) {
        runCatching {
            val latest = _reportsFlow.value.firstOrNull() ?: createSampleDiagnosticReport()
            val intent = Intent(context, CrashRecoveryActivity::class.java).apply {
                putExtra(EXTRA_CRASH_JSON, latest.toJson().toString())
                putExtra(EXTRA_IS_PREVIEW, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    /**
     * Clears saved open-tab snapshots and temporary cache directories while keeping
     * all user bookmarks, history, downloads, and saved credentials intact.
     */
    fun performSafeModeCleanup(context: Context) {
        runCatching {
            val appCtx = context.applicationContext
            // Clear saved tab snapshot files for all profiles so a corrupt tab/URL cannot crash startup
            appCtx.filesDir.listFiles()?.forEach { file ->
                if (file.name.startsWith("normal_tabs_v1") && file.name.endsWith(".json")) {
                    runCatching { file.delete() }
                }
            }
            com.skonester.shiira.browser.data.BrowserProfileStore.clearAllSavedTabsSync(appCtx)
            // Clear temporary cache directories
            appCtx.cacheDir.listFiles()?.forEach { file ->
                if (file.name == "gecko_print" || file.name.startsWith("temp_")) {
                    runCatching { file.deleteRecursively() }
                }
            }
            val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putBoolean(KEY_SAFE_MODE_ACTIVE, true)
                .putBoolean(KEY_SAFE_MODE_WIPE_TABS, true)
                .putInt(KEY_FAST_CRASH_STREAK, 0)
                .commit()
        }
    }

    fun buildGitHubIssueUrl(report: CrashReportEntry): String {
        val title = "[Crash] ${report.exceptionClass.substringAfterLast('.')} at ${report.primaryLocation}"
        val truncatedStack = report.stackTrace.lines().take(28).joinToString("\n")
        val body = buildString {
            appendLine("### Crash Summary")
            appendLine("- **Severity:** ${if (report.isFatal) "Fatal Crash" else "Non-Fatal Runtime Error (${report.tag})"}")
            appendLine("- **Location:** `${report.primaryLocation}`")
            appendLine("- **Exception:** `${report.exceptionClass}`")
            appendLine("- **Message:** `${report.message.ifBlank { "None" }.take(240)}`")
            appendLine("- **Thread:** `${report.threadName}`")
            appendLine("- **App Version:** `${report.appVersion}`")
            appendLine("- **Device & OS:** `${report.deviceInfo}`")
            appendLine()
            appendLine("### Stack Trace")
            appendLine("```text")
            appendLine(truncatedStack)
            appendLine("```")
        }
        return Uri.parse("https://github.com/skonester/Shiira/issues/new")
            .buildUpon()
            .appendQueryParameter("title", title)
            .appendQueryParameter("body", body)
            .build()
            .toString()
    }

    private fun handleUncaughtCrash(context: Context, thread: Thread, throwable: Throwable) {
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val lastBoot = prefs.getLong(KEY_LAST_BOOT_MS, 0L)
            val streak = if (now - lastBoot in 0..FAST_CRASH_WINDOW_MS) {
                prefs.getInt(KEY_FAST_CRASH_STREAK, 0) + 1
            } else {
                1
            }
            prefs.edit(commit = true) { putInt(KEY_FAST_CRASH_STREAK, streak) }
        }

        val entry = buildReportEntry(
            isFatal = true,
            tag = "FATAL_CRASH",
            thread = thread,
            throwable = throwable
        )

        runCatching {
            File(context.filesDir, LAST_FATAL_FILE_NAME).writeText(entry.toJson().toString())
            val existing = loadReportsFromDisk(context)
            val updated = (listOf(entry) + existing).take(MAX_STORED_REPORTS)
            saveReportsToDisk(context, updated)
        }

        runCatching {
            val recoveryIntent = Intent(context, CrashRecoveryActivity::class.java).apply {
                putExtra(EXTRA_CRASH_JSON, entry.toJson().toString())
                putExtra(EXTRA_IS_PREVIEW, false)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK or
                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }
            context.startActivity(recoveryIntent)
        }

        runCatching { Thread.sleep(120) }
        Process.killProcess(Process.myPid())
        exitProcess(10)
    }

    internal fun buildReportEntry(
        isFatal: Boolean,
        tag: String,
        thread: Thread,
        throwable: Throwable
    ): CrashReportEntry {
        val rootCause = findRootCause(throwable)
        val fullTrace = formatStackTrace(throwable)
        val primaryLoc = extractPrimaryLocation(throwable, rootCause)
        val msg = (rootCause.message ?: throwable.message).orEmpty()

        return CrashReportEntry(
            id = idCounter.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            isFatal = isFatal,
            tag = tag,
            exceptionClass = rootCause.javaClass.name,
            message = msg,
            primaryLocation = primaryLoc,
            threadName = thread.name.ifBlank { "main" },
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceInfo = defaultDeviceInfo(),
            stackTrace = fullTrace
        )
    }

    private fun findRootCause(throwable: Throwable): Throwable {
        var current = throwable
        var depth = 0
        while (current.cause != null && current.cause !== current && depth < 12) {
            current = current.cause!!
            depth++
        }
        return current
    }

    private fun extractPrimaryLocation(top: Throwable, root: Throwable): String {
        val appFrame = root.stackTrace.firstOrNull { it.className.startsWith("com.skonester.shiira.browser") }
            ?: top.stackTrace.firstOrNull { it.className.startsWith("com.skonester.shiira.browser") }
            ?: root.stackTrace.firstOrNull()
            ?: top.stackTrace.firstOrNull()

        if (appFrame == null) return "Unknown source"
        val file = appFrame.fileName ?: appFrame.className.substringAfterLast('.')
        val line = if (appFrame.lineNumber > 0) ":${appFrame.lineNumber}" else ""
        return "$file$line (${appFrame.methodName})"
    }

    private fun formatStackTrace(throwable: Throwable): String {
        val sw = StringWriter(2048)
        val pw = PrintWriter(sw)
        throwable.printStackTrace(pw)
        pw.flush()
        return sw.toString().take(12_000)
    }

    fun formatFullTimestamp(timestampMs: Long): String {
        return runCatching {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date(timestampMs))
        }.getOrDefault("")
    }

    private fun defaultDeviceInfo(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Android" }
        val model = Build.MODEL.orEmpty().ifBlank { "Device" }
        val release = Build.VERSION.RELEASE.orEmpty().ifBlank { "?" }
        return "Android $release (SDK ${Build.VERSION.SDK_INT}) • $manufacturer $model"
    }

    private fun loadReportsFromDisk(
        context: Context,
        mergeWithInMemory: Boolean = false
    ): List<CrashReportEntry> {
        return runCatching {
            val file = File(context.filesDir, REPORTS_FILE_NAME)
            val diskList = if (!file.exists()) {
                emptyList()
            } else {
                val arr = JSONArray(file.readText())
                buildList {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        add(CrashReportEntry.fromJson(obj))
                    }
                }
            }
            synchronized(this) {
                val merged = if (mergeWithInMemory) {
                    val seenIds = HashSet<Long>()
                    (_reportsFlow.value + diskList)
                        .filter { seenIds.add(it.id) }
                        .sortedByDescending { it.timestampMs }
                        .take(MAX_STORED_REPORTS)
                } else {
                    diskList
                }
                _reportsFlow.value = merged
                merged
            }
        }.getOrDefault(emptyList())
    }

    private fun saveReportsToDisk(context: Context, list: List<CrashReportEntry>) {
        runCatching {
            val arr = JSONArray()
            list.take(MAX_STORED_REPORTS).forEach { arr.put(it.toJson()) }
            File(context.filesDir, REPORTS_FILE_NAME).writeText(arr.toString())
        }
    }

    private fun createSampleDiagnosticReport(): CrashReportEntry {
        return CrashReportEntry(
            id = idCounter.incrementAndGet(),
            timestampMs = System.currentTimeMillis(),
            isFatal = false,
            tag = "PREVIEW_DIAGNOSTIC",
            exceptionClass = "com.skonester.shiira.browser.CrashGuardianHealthCheck",
            message = "Crash Guardian is active and monitoring all threads, Room migrations, and DataStore flows.",
            primaryLocation = "ShiiraCrashGuardian.kt:120 (verifyHealth)",
            threadName = "main",
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            deviceInfo = defaultDeviceInfo(),
            stackTrace = """
                com.skonester.shiira.browser.CrashGuardianHealthCheck: Crash Guardian is active and healthy
                    at com.skonester.shiira.browser.browser.ShiiraCrashGuardian.createSampleDiagnosticReport(ShiiraCrashGuardian.kt:120)
                    at com.skonester.shiira.browser.MainActivity.onCreate(MainActivity.kt:40)
            """.trimIndent()
        )
    }
}
