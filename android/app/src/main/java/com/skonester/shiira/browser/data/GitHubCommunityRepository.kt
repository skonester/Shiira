package com.skonester.shiira.browser.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.skonester.shiira.browser.BuildConfig
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Public GitHub profile metadata for a Shiira creator.
 */
data class GitHubUserProfile(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val bio: String,
    val htmlUrl: String,
    val publicRepos: Int,
    val followers: Int
)

/**
 * Ranked repository contributor entry derived from GitHub REST API `/contributors`.
 */
data class ContributorRankEntry(
    val rank: Int,
    val login: String,
    val avatarUrl: String,
    val contributions: Int,
    val htmlUrl: String,
    val isCreator: Boolean,
    val isManager: Boolean = false
)

/**
 * Ranked GitHub issue reporter aggregated from repository issues (pull requests excluded).
 */
data class IssueReporterRankEntry(
    val rank: Int,
    val login: String,
    val avatarUrl: String,
    val htmlUrl: String,
    val issuesCreated: Int,
    val openIssues: Int,
    val closedIssues: Int,
    val commentsReceived: Int,
    val isCreator: Boolean,
    val isManager: Boolean = false
)

/**
 * Individual repository issue ranked by discussion activity (comment count).
 */
data class TopDiscussedIssue(
    val number: Int,
    val title: String,
    val authorLogin: String,
    val authorAvatarUrl: String,
    val commentsCount: Int,
    val isOpen: Boolean,
    val htmlUrl: String
)

/**
 * Combined community leaderboard snapshot shown on `CommunityCreditsScreen`.
 */
data class GitHubCommunitySnapshot(
    val creator: GitHubUserProfile?,
    val manager: GitHubUserProfile?,
    val contributors: List<ContributorRankEntry>,
    val topIssueReporters: List<IssueReporterRankEntry>,
    val topDiscussedIssues: List<TopDiscussedIssue>,
    val totalIssuesCount: Int,
    val totalCommentsCount: Int,
    val fetchedAtMs: Long
)

/**
 * Fetches, parses, ranks, and caches live community leaderboard data directly from
 * public GitHub REST APIs (`BansifyOfficial` and `PawanGothwaad` creators,
 * and `skonester/Shiira` contributors & issue reporters).
 */
object GitHubCommunityRepository {

    const val CREATOR_USERNAME = "BansifyOfficial"
    const val CREATOR_PROFILE_URL = "https://github.com/$CREATOR_USERNAME"
    const val MANAGER_USERNAME = "PawanGothwaad"
    const val MANAGER_DISPLAY_NAME = "Pawan Kumar Meena"
    const val MANAGER_PROFILE_URL = "https://github.com/$MANAGER_USERNAME"
    const val REPO_SLUG = "skonester/Shiira"
    const val REPO_URL = "https://github.com/$REPO_SLUG"
    const val ISSUES_URL = "https://github.com/$REPO_SLUG/issues"

    private const val CREATOR_API_URL = "https://api.github.com/users/$CREATOR_USERNAME"
    private const val MANAGER_API_URL = "https://api.github.com/users/$MANAGER_USERNAME"
    private const val CONTRIBUTORS_API_URL = "https://api.github.com/repos/$REPO_SLUG/contributors?per_page=30"
    private const val ISSUES_API_URL = "https://api.github.com/repos/$REPO_SLUG/issues?state=all&per_page=100"

    private const val PREFS_NAME = "shiira_github_community_cache_v2"
    private const val KEY_CREATOR_JSON = "creator_json"
    private const val KEY_MANAGER_JSON = "manager_json"
    private const val KEY_CONTRIBUTORS_JSON = "contributors_json"
    private const val KEY_ISSUES_JSON = "issues_json"
    private const val KEY_FETCHED_AT = "fetched_at_ms"
    private const val CACHE_TTL_MS = 15 * 60 * 1000L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadCachedSnapshot(context: Context): GitHubCommunitySnapshot? = runCatching {
        val sp = prefs(context)
        val fetchedAt = sp.getLong(KEY_FETCHED_AT, 0L)
        if (fetchedAt <= 0L) return null
        val creatorJson = sp.getString(KEY_CREATOR_JSON, null)
        val managerJson = sp.getString(KEY_MANAGER_JSON, null)
        val contributorsJson = sp.getString(KEY_CONTRIBUTORS_JSON, null)
        val issuesJson = sp.getString(KEY_ISSUES_JSON, null)
        if (creatorJson.isNullOrBlank() &&
            managerJson.isNullOrBlank() &&
            contributorsJson.isNullOrBlank() &&
            issuesJson.isNullOrBlank()
        ) {
            return null
        }
        buildSnapshotFromRawJson(
            creatorJson = creatorJson,
            managerJson = managerJson,
            contributorsJson = contributorsJson,
            issuesJson = issuesJson,
            fetchedAtMs = fetchedAt
        )
    }.getOrNull()

    suspend fun fetchCommunitySnapshot(
        context: Context,
        forceRefresh: Boolean = false
    ): Result<GitHubCommunitySnapshot> = withContext(Dispatchers.IO) {
        val cached = loadCachedSnapshot(context)
        val now = System.currentTimeMillis()
        if (!forceRefresh && cached != null && (now - cached.fetchedAtMs) < CACHE_TTL_MS) {
            return@withContext Result.success(cached)
        }

        val sp = prefs(context)
        val creatorResult = runCatching { httpGetJson(CREATOR_API_URL) }
        val managerResult = runCatching { httpGetJson(MANAGER_API_URL) }
        val contributorsResult = runCatching { httpGetJson(CONTRIBUTORS_API_URL) }
        val issuesResult = runCatching { httpGetJson(ISSUES_API_URL) }

        val anyFreshSuccess = creatorResult.isSuccess ||
            managerResult.isSuccess ||
            contributorsResult.isSuccess ||
            issuesResult.isSuccess
        if (!anyFreshSuccess) {
            if (cached != null) {
                return@withContext Result.success(cached)
            }
            val firstError = creatorResult.exceptionOrNull()
                ?: managerResult.exceptionOrNull()
                ?: contributorsResult.exceptionOrNull()
                ?: issuesResult.exceptionOrNull()
            return@withContext Result.failure(
                firstError ?: IllegalStateException("Unable to load GitHub community data.")
            )
        }

        val creatorRaw = creatorResult.getOrNull() ?: sp.getString(KEY_CREATOR_JSON, null)
        val managerRaw = managerResult.getOrNull() ?: sp.getString(KEY_MANAGER_JSON, null)
        val contributorsRaw = contributorsResult.getOrNull() ?: sp.getString(KEY_CONTRIBUTORS_JSON, null)
        val issuesRaw = issuesResult.getOrNull() ?: sp.getString(KEY_ISSUES_JSON, null)

        sp.edit {
            if (creatorResult.isSuccess) putString(KEY_CREATOR_JSON, creatorRaw)
            if (managerResult.isSuccess) putString(KEY_MANAGER_JSON, managerRaw)
            if (contributorsResult.isSuccess) putString(KEY_CONTRIBUTORS_JSON, contributorsRaw)
            if (issuesResult.isSuccess) putString(KEY_ISSUES_JSON, issuesRaw)
            putLong(KEY_FETCHED_AT, now)
        }

        Result.success(
            buildSnapshotFromRawJson(
                creatorJson = creatorRaw,
                managerJson = managerRaw,
                contributorsJson = contributorsRaw,
                issuesJson = issuesRaw,
                fetchedAtMs = now
            )
        )
    }

    private fun httpGetJson(endpoint: String): String {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "ShiiraBrowser/${BuildConfig.VERSION_NAME} (+$REPO_URL)")
        }
        return try {
            val code = conn.responseCode
            if (code == 403 && conn.getHeaderField("X-RateLimit-Remaining") == "0") {
                throw IllegalStateException("GitHub API rate limit reached. Try again in a few minutes.")
            }
            if (code !in 200..299) {
                throw IllegalStateException("GitHub returned HTTP $code.")
            }
            BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal fun buildSnapshotFromRawJson(
        creatorJson: String?,
        managerJson: String?,
        contributorsJson: String?,
        issuesJson: String?,
        fetchedAtMs: Long
    ): GitHubCommunitySnapshot {
        val creator = creatorJson?.takeIf { it.isNotBlank() }?.let { parseCreatorProfile(it) }
        val manager = managerJson?.takeIf { it.isNotBlank() }?.let {
            parseCreatorProfile(it, defaultName = MANAGER_DISPLAY_NAME, defaultUrl = MANAGER_PROFILE_URL)
        }
        val contributors = contributorsJson?.takeIf { it.isNotBlank() }?.let { parseContributors(it) }.orEmpty()
        val parsedIssues = issuesJson?.takeIf { it.isNotBlank() }?.let { parseIssuesSummary(it) }
            ?: ParsedIssuesSummary(emptyList(), emptyList(), 0, 0)

        return GitHubCommunitySnapshot(
            creator = creator,
            manager = manager,
            contributors = contributors,
            topIssueReporters = parsedIssues.reporters,
            topDiscussedIssues = parsedIssues.topIssues,
            totalIssuesCount = parsedIssues.totalIssues,
            totalCommentsCount = parsedIssues.totalComments,
            fetchedAtMs = fetchedAtMs
        )
    }

    internal fun parseCreatorProfile(
        rawJson: String,
        defaultName: String? = null,
        defaultUrl: String = CREATOR_PROFILE_URL
    ): GitHubUserProfile? = runCatching {
        val obj = JSONObject(rawJson)
        val login = obj.optString("login", "").trim()
        if (login.isEmpty()) return null
        val displayName = obj.optString("name", "").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            ?: defaultName
            ?: login
        val bio = obj.optString("bio", "").trim()
            .takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
            .orEmpty()
        GitHubUserProfile(
            login = login,
            name = displayName,
            avatarUrl = obj.optString("avatar_url", "").trim(),
            bio = bio,
            htmlUrl = obj.optString("html_url", defaultUrl).trim().ifBlank { defaultUrl },
            publicRepos = obj.optInt("public_repos", 0).coerceAtLeast(0),
            followers = obj.optInt("followers", 0).coerceAtLeast(0)
        )
    }.getOrNull()

    internal fun parseContributors(rawJsonArray: String): List<ContributorRankEntry> = runCatching {
        val arr = JSONArray(rawJsonArray)
        val rawList = mutableListOf<ContributorRankEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val login = obj.optString("login", "").trim()
            if (login.isEmpty()) continue
            val type = obj.optString("type", "User")
            if (type.equals("Bot", ignoreCase = true) || login.endsWith("[bot]", ignoreCase = true)) {
                continue
            }
            val contributions = obj.optInt("contributions", 0).coerceAtLeast(0)
            rawList.add(
                ContributorRankEntry(
                    rank = 0,
                    login = login,
                    avatarUrl = obj.optString("avatar_url", "").trim(),
                    contributions = contributions,
                    htmlUrl = obj.optString("html_url", "https://github.com/$login").trim()
                        .ifBlank { "https://github.com/$login" },
                    isCreator = login.equals(CREATOR_USERNAME, ignoreCase = true),
                    isManager = login.equals(MANAGER_USERNAME, ignoreCase = true)
                )
            )
        }
        rawList
            .sortedWith(
                compareByDescending<ContributorRankEntry> { it.contributions }
                    .thenByDescending { it.isCreator }
                    .thenByDescending { it.isManager }
                    .thenBy { it.login.lowercase() }
            )
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }.getOrDefault(emptyList())

    internal data class ParsedIssuesSummary(
        val reporters: List<IssueReporterRankEntry>,
        val topIssues: List<TopDiscussedIssue>,
        val totalIssues: Int,
        val totalComments: Int
    )

    private class ReporterAccumulator(
        val login: String,
        var avatarUrl: String,
        var htmlUrl: String,
        var issuesCreated: Int = 0,
        var openIssues: Int = 0,
        var closedIssues: Int = 0,
        var commentsReceived: Int = 0
    )

    internal fun parseIssuesSummary(rawJsonArray: String): ParsedIssuesSummary = runCatching {
        val arr = JSONArray(rawJsonArray)
        val byUser = linkedMapOf<String, ReporterAccumulator>()
        val issueItems = mutableListOf<TopDiscussedIssue>()
        var totalIssues = 0
        var totalComments = 0

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            // GitHub's /issues endpoint includes pull requests; exclude them so only real issues rank.
            if (obj.has("pull_request") && !obj.isNull("pull_request")) continue

            val number = obj.optInt("number", 0)
            val title = obj.optString("title", "").trim()
            if (number <= 0 || title.isEmpty()) continue

            val state = obj.optString("state", "open").lowercase()
            val isOpen = state == "open"
            val commentsCount = obj.optInt("comments", 0).coerceAtLeast(0)
            val htmlUrl = obj.optString("html_url", "$ISSUES_URL/$number").trim()
                .ifBlank { "$ISSUES_URL/$number" }

            val userObj = obj.optJSONObject("user")
            val login = userObj?.optString("login", "").orEmpty().trim()
            val avatarUrl = userObj?.optString("avatar_url", "").orEmpty().trim()
            val userHtmlUrl = userObj?.optString("html_url", "https://github.com/$login").orEmpty().trim()
                .ifBlank { if (login.isNotBlank()) "https://github.com/$login" else ISSUES_URL }

            totalIssues++
            totalComments += commentsCount

            if (login.isNotBlank() && !login.endsWith("[bot]", ignoreCase = true)) {
                val key = login.lowercase()
                val acc = byUser.getOrPut(key) {
                    ReporterAccumulator(
                        login = login,
                        avatarUrl = avatarUrl,
                        htmlUrl = userHtmlUrl
                    )
                }
                if (acc.avatarUrl.isBlank() && avatarUrl.isNotBlank()) {
                    acc.avatarUrl = avatarUrl
                }
                acc.issuesCreated++
                if (isOpen) acc.openIssues++ else acc.closedIssues++
                acc.commentsReceived += commentsCount
            }

            issueItems.add(
                TopDiscussedIssue(
                    number = number,
                    title = title,
                    authorLogin = login.ifBlank { "community" },
                    authorAvatarUrl = avatarUrl,
                    commentsCount = commentsCount,
                    isOpen = isOpen,
                    htmlUrl = htmlUrl
                )
            )
        }

        val rankedReporters = byUser.values
            .sortedWith(
                compareByDescending<ReporterAccumulator> { it.issuesCreated }
                    .thenByDescending { it.commentsReceived }
                    .thenBy { it.login.lowercase() }
            )
            .mapIndexed { idx, acc ->
                IssueReporterRankEntry(
                    rank = idx + 1,
                    login = acc.login,
                    avatarUrl = acc.avatarUrl,
                    htmlUrl = acc.htmlUrl,
                    issuesCreated = acc.issuesCreated,
                    openIssues = acc.openIssues,
                    closedIssues = acc.closedIssues,
                    commentsReceived = acc.commentsReceived,
                    isCreator = acc.login.equals(CREATOR_USERNAME, ignoreCase = true),
                    isManager = acc.login.equals(MANAGER_USERNAME, ignoreCase = true)
                )
            }

        val topDiscussed = issueItems
            .sortedWith(
                compareByDescending<TopDiscussedIssue> { it.commentsCount }
                    .thenByDescending { it.number }
            )
            .take(15)

        ParsedIssuesSummary(
            reporters = rankedReporters,
            topIssues = topDiscussed,
            totalIssues = totalIssues,
            totalComments = totalComments
        )
    }.getOrDefault(ParsedIssuesSummary(emptyList(), emptyList(), 0, 0))
}
