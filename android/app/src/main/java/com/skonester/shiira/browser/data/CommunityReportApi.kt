package com.skonester.shiira.browser.data

import android.os.Build
import androidx.annotation.StringRes
import com.skonester.shiira.browser.BuildConfig
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.sync.SyncApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

enum class CommunityReportKind(val slug: String) {
    BUG("bug"),
    FEATURE("feature")
}

enum class CommunityReportCategory(
    val slug: String,
    @StringRes val labelRes: Int
) {
    GECKOVIEW("geckoview", R.string.report_cat_geckoview),
    EXTENSIONS("extensions", R.string.report_cat_extensions),
    UI_HOME("ui_home", R.string.report_cat_ui_home),
    DOWNLOADS("downloads", R.string.report_cat_downloads),
    PRIVACY_ADBLOCK("privacy_adblock", R.string.report_cat_privacy),
    SYNC_ACCOUNT("sync_account", R.string.report_cat_sync),
    PERFORMANCE("performance", R.string.report_cat_performance),
    OTHER("other", R.string.report_cat_other)
}

data class RemoteReportComment(
    val id: String,
    val authorRole: String,
    val authorLabel: String,
    val body: String,
    val createdAt: Long
)

data class RemoteReportDetail(
    val id: String,
    val kind: String,
    val category: String,
    val title: String,
    val description: String,
    val status: String,
    val fixedInVersion: String,
    val resolutionNote: String,
    val upvotes: Int,
    val commentCount: Int,
    val createdAt: Long,
    val comments: List<RemoteReportComment>,
    val canReply: Boolean
)

data class RemoteReportNotification(
    val id: String,
    val reportId: String,
    val eventType: String,
    val title: String,
    val message: String,
    val newStatus: String,
    val fixedInVersion: String,
    val isRead: Boolean,
    val createdAt: Long
)

data class ReportNotificationsPayload(
    val items: List<RemoteReportNotification>,
    val unreadCount: Int
)

/**
 * Community bug report, feature request, comment thread & notification client.
 *
 * Anonymous users stay 100% anonymous by sending a random client-generated `followToken`
 * (stored server-side only as a SHA-256 hash). Signed-in users may optionally attach their
 * Shiira Accounts Bearer token to receive updates across devices.
 */
object CommunityReportApi {

    // Shiira: reports go to the project's GitHub issues, not Bansify's report server.
    const val PUBLIC_REPORTS_URL = "https://github.com/skonester/Shiira/issues"
    private const val ENDPOINT = "${SyncApi.BASE_URL}/v1/reports"
    private const val NOTIFICATIONS_ENDPOINT = "${SyncApi.BASE_URL}/v1/notifications"

    suspend fun submitAnonymousReport(
        kind: CommunityReportKind,
        category: CommunityReportCategory,
        title: String,
        description: String,
        followToken: String? = null,
        accessToken: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanTitle = title.trim()
            val cleanDescription = description.trim()
            require(cleanTitle.length >= 4) { "Please enter a short title (at least 4 characters)." }
            require(cleanDescription.length >= 10) { "Please add a few details (at least 10 characters)." }

            val releaseLabel = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" }
            val payload = JSONObject().apply {
                put("kind", kind.slug)
                put("category", category.slug)
                put("title", cleanTitle.take(120))
                put("description", cleanDescription.take(2000))
                put("source", "android")
                put("appVersion", BuildConfig.VERSION_NAME)
                put("engineVariant", BuildConfig.ENGINE_VARIANT)
                put("activeEngine", "GECKOVIEW")
                put("androidVersion", "Android $releaseLabel (API ${Build.VERSION.SDK_INT})")
                if (!followToken.isNullOrBlank()) {
                    put("followToken", followToken)
                }
            }

            val connection = openJsonConnection(ENDPOINT, "POST", accessToken, doOutput = true)
            try {
                connection.outputStream.use { out ->
                    out.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
                val (code, json) = readJsonResponse(connection)
                if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                    val serverMsg = json?.optString("message").orEmpty().ifBlank {
                        when (code) {
                            429 -> "Too many reports submitted recently. Please wait a few minutes."
                            409 -> "This report was already submitted recently."
                            else -> "Could not submit report (HTTP $code). Please try again."
                        }
                    }
                    return@withContext Result.failure(IllegalStateException(serverMsg))
                }
                Result.success(json.optString("id", "").ifBlank { "submitted" })
            } finally {
                connection.disconnect()
            }
        } catch (_: UnknownHostException) {
            Result.failure(IOException("No internet connection. Please check your network and try again."))
        } catch (_: SocketTimeoutException) {
            Result.failure(IOException("Connection timed out. Please try again."))
        } catch (e: IOException) {
            Result.failure(IOException("Unable to reach Shiira servers. Please check your connection and try again.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchReportDetail(
        reportId: String,
        followToken: String? = null,
        accessToken: String? = null
    ): Result<RemoteReportDetail> = withContext(Dispatchers.IO) {
        try {
            val connection = openJsonConnection(
                url = "$ENDPOINT/$reportId",
                method = "GET",
                accessToken = accessToken,
                followToken = followToken,
                doOutput = false
            )
            try {
                val (code, json) = readJsonResponse(connection)
                if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                    val msg = json?.optString("message").orEmpty().ifBlank {
                        "Unable to load report (HTTP $code)."
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val r = json.getJSONObject("report")
                val commentsArr = json.optJSONArray("comments") ?: JSONArray()
                val comments = buildList {
                    for (i in 0 until commentsArr.length()) {
                        val c = commentsArr.optJSONObject(i) ?: continue
                        add(
                            RemoteReportComment(
                                id = c.optString("id"),
                                authorRole = c.optString("author_role"),
                                authorLabel = c.optString("author_label").ifBlank { "Reporter" },
                                body = c.optString("body"),
                                createdAt = c.optLong("created_at", 0L)
                            )
                        )
                    }
                }
                Result.success(
                    RemoteReportDetail(
                        id = r.optString("id"),
                        kind = r.optString("kind"),
                        category = r.optString("category"),
                        title = r.optString("title"),
                        description = r.optString("description"),
                        status = r.optString("status", "open"),
                        fixedInVersion = r.optString("fixed_in_version"),
                        resolutionNote = r.optString("resolution_note"),
                        upvotes = r.optInt("upvotes", 0),
                        commentCount = r.optInt("comment_count", comments.size),
                        createdAt = r.optLong("created_at", 0L),
                        comments = comments,
                        canReply = json.optBoolean("canReply", false)
                    )
                )
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun postReporterReply(
        reportId: String,
        body: String,
        followToken: String? = null,
        accessToken: String? = null
    ): Result<RemoteReportComment> = withContext(Dispatchers.IO) {
        try {
            val trimmed = body.trim()
            require(trimmed.length >= 2) { "Reply must be at least 2 characters." }
            val connection = openJsonConnection(
                url = "$ENDPOINT/$reportId/comments",
                method = "POST",
                accessToken = accessToken,
                followToken = followToken,
                doOutput = true
            )
            try {
                val payload = JSONObject().put("body", trimmed.take(1500))
                connection.outputStream.use { out ->
                    out.write(payload.toString().toByteArray(Charsets.UTF_8))
                }
                val (code, json) = readJsonResponse(connection)
                if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                    val msg = json?.optString("message").orEmpty().ifBlank {
                        "Unable to post reply (HTTP $code)."
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val c = json.getJSONObject("comment")
                Result.success(
                    RemoteReportComment(
                        id = c.optString("id"),
                        authorRole = c.optString("author_role", "reporter"),
                        authorLabel = c.optString("author_label", "Reporter"),
                        body = c.optString("body"),
                        createdAt = c.optLong("created_at", System.currentTimeMillis())
                    )
                )
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchNotifications(
        followTokens: List<String>,
        accessToken: String? = null
    ): Result<ReportNotificationsPayload> = withContext(Dispatchers.IO) {
        if (followTokens.isEmpty() && accessToken.isNullOrBlank()) {
            return@withContext Result.success(ReportNotificationsPayload(emptyList(), 0))
        }
        try {
            val connection = openJsonConnection(
                url = NOTIFICATIONS_ENDPOINT,
                method = "GET",
                accessToken = accessToken,
                followTokens = followTokens,
                doOutput = false
            )
            try {
                val (code, json) = readJsonResponse(connection)
                if (code !in 200..299 || json?.optBoolean("ok", false) != true) {
                    return@withContext Result.failure(
                        IllegalStateException(json?.optString("message").orEmpty().ifBlank { "HTTP $code" })
                    )
                }
                val arr = json.optJSONArray("items") ?: JSONArray()
                val items = buildList {
                    for (i in 0 until arr.length()) {
                        val n = arr.optJSONObject(i) ?: continue
                        add(
                            RemoteReportNotification(
                                id = n.optString("id"),
                                reportId = n.optString("report_id"),
                                eventType = n.optString("event_type"),
                                title = n.optString("title"),
                                message = n.optString("message"),
                                newStatus = n.optString("new_status"),
                                fixedInVersion = n.optString("fixed_in_version"),
                                isRead = n.optBoolean("is_read", false),
                                createdAt = n.optLong("created_at", 0L)
                            )
                        )
                    }
                }
                Result.success(
                    ReportNotificationsPayload(
                        items = items,
                        unreadCount = json.optInt("unreadCount", items.count { !it.isRead })
                    )
                )
            } finally {
                connection.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(
        followTokens: List<String>,
        accessToken: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (followTokens.isEmpty() && accessToken.isNullOrBlank()) return@withContext true
        runCatching {
            val connection = openJsonConnection(
                url = "$NOTIFICATIONS_ENDPOINT/read",
                method = "POST",
                accessToken = accessToken,
                followTokens = followTokens,
                doOutput = true
            )
            try {
                connection.outputStream.use { out ->
                    out.write("""{"all":true}""".toByteArray(Charsets.UTF_8))
                }
                connection.responseCode in 200..299
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun openJsonConnection(
        url: String,
        method: String,
        accessToken: String? = null,
        followToken: String? = null,
        followTokens: List<String> = emptyList(),
        doOutput: Boolean
    ): HttpURLConnection {
        UpstreamServices.requireAllowed(url)
        return (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = method
        connectTimeout = 15_000
        readTimeout = 15_000
        instanceFollowRedirects = false
        this.doOutput = doOutput
        setRequestProperty("Accept", "application/json")
        if (doOutput) {
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        if (!accessToken.isNullOrBlank()) {
            setRequestProperty("Authorization", "Bearer $accessToken")
        }
        if (!followToken.isNullOrBlank()) {
            setRequestProperty("X-Report-Follow-Token", followToken)
        }
        if (followTokens.isNotEmpty()) {
            setRequestProperty("X-Report-Follow-Tokens", followTokens.take(50).joinToString(","))
        }
        }
    }

    private fun readJsonResponse(connection: HttpURLConnection): Pair<Int, JSONObject?> {
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val rawBody = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        return code to runCatching { JSONObject(rawBody) }.getOrNull()
    }
}
