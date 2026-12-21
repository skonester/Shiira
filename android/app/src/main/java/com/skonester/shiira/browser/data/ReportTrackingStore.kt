package com.skonester.shiira.browser.data

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

data class TrackedReportEntry(
    val id: String,
    val followToken: String,
    val title: String,
    val createdAt: Long
)

/**
 * Local store of anonymous follow tokens for reports submitted from this device.
 *
 * Only the SHA-256 hash of [TrackedReportEntry.followToken] is stored server-side,
 * so anonymous users can track status changes and reply without creating an account.
 */
object ReportTrackingStore {

    private const val PREFS_NAME = "shiira_report_tracking"
    private const val KEY_ENTRIES = "tracked_reports_json"
    private const val KEY_NOTIFIED_IDS = "notified_ids_json"
    private const val KEY_LAST_POLL_MS = "last_poll_ms"
    private const val MAX_ENTRIES = 50
    private const val MAX_NOTIFIED_IDS = 120
    const val MIN_POLL_INTERVAL_MS = 6L * 60L * 60L * 1000L

    private val random = SecureRandom()

    fun generateFollowToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadTrackedReports(context: Context): List<TrackedReportEntry> = runCatching {
        val raw = prefs(context).getString(KEY_ENTRIES, null).orEmpty()
        if (raw.isBlank()) return@runCatching emptyList()
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val token = obj.optString("followToken").trim()
                if (id.isEmpty() || token.length < 16) continue
                add(
                    TrackedReportEntry(
                        id = id,
                        followToken = token,
                        title = obj.optString("title").take(120),
                        createdAt = obj.optLong("createdAt", 0L)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun saveTrackedReport(
        context: Context,
        reportId: String,
        followToken: String,
        title: String
    ) {
        val cleanId = reportId.trim()
        if (cleanId.isEmpty() || cleanId == "rep_ignored" || cleanId == "submitted") return
        if (followToken.length < 16) return

        val existing = loadTrackedReports(context).filterNot { it.id == cleanId }
        val updated = (listOf(
            TrackedReportEntry(
                id = cleanId,
                followToken = followToken,
                title = title.trim().take(120),
                createdAt = System.currentTimeMillis()
            )
        ) + existing).take(MAX_ENTRIES)

        val arr = JSONArray()
        updated.forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("followToken", entry.followToken)
                    put("title", entry.title)
                    put("createdAt", entry.createdAt)
                }
            )
        }
        prefs(context).edit().putString(KEY_ENTRIES, arr.toString()).apply()
    }

    fun getFollowTokenFor(context: Context, reportId: String): String? =
        loadTrackedReports(context).firstOrNull { it.id == reportId }?.followToken

    fun getFollowTokens(context: Context): List<String> =
        loadTrackedReports(context).map { it.followToken }.distinct().take(MAX_ENTRIES)

    fun loadNotifiedIds(context: Context): Set<String> = runCatching {
        val raw = prefs(context).getString(KEY_NOTIFIED_IDS, null).orEmpty()
        if (raw.isBlank()) return@runCatching emptySet()
        val arr = JSONArray(raw)
        buildSet {
            for (i in 0 until arr.length()) {
                val id = arr.optString(i).trim()
                if (id.isNotEmpty()) add(id)
            }
        }
    }.getOrDefault(emptySet())

    fun markNotifiedIds(context: Context, ids: Collection<String>) {
        if (ids.isEmpty()) return
        val merged = (loadNotifiedIds(context) + ids).toList().takeLast(MAX_NOTIFIED_IDS)
        val arr = JSONArray()
        merged.forEach { arr.put(it) }
        prefs(context).edit().putString(KEY_NOTIFIED_IDS, arr.toString()).apply()
    }

    fun shouldPollNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean {
        val last = prefs(context).getLong(KEY_LAST_POLL_MS, 0L)
        return (nowMs - last) >= MIN_POLL_INTERVAL_MS
    }

    fun recordPollTimestamp(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_POLL_MS, nowMs).apply()
    }
}
