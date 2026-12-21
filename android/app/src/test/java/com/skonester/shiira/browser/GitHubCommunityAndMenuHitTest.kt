package com.skonester.shiira.browser

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.skonester.shiira.browser.data.GitHubCommunityRepository
import com.skonester.shiira.browser.ui.components.MenuRowHitTarget
import com.skonester.shiira.browser.ui.components.resolveMenuHitKey
import com.skonester.shiira.browser.updater.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GitHubCommunityAndMenuHitTest {

    @Test
    fun parseCreatorAndManagerProfiles_handleDefaultDisplayNameFallback() {
        val creatorRaw = """
            {
              "login": "BansifyOfficial",
              "name": null,
              "avatar_url": "https://avatars.githubusercontent.com/u/1?v=4",
              "bio": null,
              "html_url": "https://github.com/BansifyOfficial",
              "public_repos": 12,
              "followers": 34
            }
        """.trimIndent()
        val managerRaw = """
            {
              "login": "PawanGothwaad",
              "name": "",
              "avatar_url": "https://avatars.githubusercontent.com/u/2?v=4",
              "bio": "Maintainer",
              "html_url": "https://github.com/PawanGothwaad",
              "public_repos": 8,
              "followers": 19
            }
        """.trimIndent()

        val creator = GitHubCommunityRepository.parseCreatorProfile(creatorRaw)
        assertNotNull(creator)
        assertEquals("BansifyOfficial", creator!!.login)
        assertEquals("BansifyOfficial", creator.name)
        assertEquals("", creator.bio)
        assertEquals(12, creator.publicRepos)
        assertEquals(34, creator.followers)

        val manager = GitHubCommunityRepository.parseCreatorProfile(
            managerRaw,
            defaultName = GitHubCommunityRepository.MANAGER_DISPLAY_NAME,
            defaultUrl = GitHubCommunityRepository.MANAGER_PROFILE_URL
        )
        assertNotNull(manager)
        assertEquals("PawanGothwaad", manager!!.login)
        assertEquals("Pawan Kumar Meena", manager.name)
        assertEquals("Maintainer", manager.bio)
    }

    @Test
    fun parseContributors_sortsDescendingExcludesBotsAndFlagsFounderAndManager() {
        val raw = """
            [
              {"login": "dependabot[bot]", "type": "Bot", "contributions": 999, "avatar_url": "", "html_url": ""},
              {"login": "alice", "type": "User", "contributions": 25, "avatar_url": "a", "html_url": "https://github.com/alice"},
              {"login": "BansifyOfficial", "type": "User", "contributions": 140, "avatar_url": "b", "html_url": "https://github.com/BansifyOfficial"},
              {"login": "PawanGothwaad", "type": "User", "contributions": 65, "avatar_url": "c", "html_url": "https://github.com/PawanGothwaad"}
            ]
        """.trimIndent()

        val ranked = GitHubCommunityRepository.parseContributors(raw)
        assertEquals(3, ranked.size)
        assertEquals(1, ranked[0].rank)
        assertEquals("BansifyOfficial", ranked[0].login)
        assertTrue(ranked[0].isCreator)
        assertFalse(ranked[0].isManager)

        assertEquals(2, ranked[1].rank)
        assertEquals("PawanGothwaad", ranked[1].login)
        assertFalse(ranked[1].isCreator)
        assertTrue(ranked[1].isManager)

        assertEquals(3, ranked[2].rank)
        assertEquals("alice", ranked[2].login)
    }

    @Test
    fun parseIssuesSummary_excludesPullRequestsAndRanksReportersAndIssues() {
        val raw = """
            [
              {
                "number": 10,
                "title": "PR should be excluded",
                "state": "open",
                "comments": 99,
                "pull_request": {"url": "https://api.github.com/repos/skonester/Shiira/pulls/10"},
                "user": {"login": "pr-user", "avatar_url": "", "html_url": ""}
              },
              {
                "number": 1,
                "title": "External links",
                "state": "closed",
                "comments": 7,
                "user": {"login": "PawanGothwaad", "avatar_url": "u1", "html_url": "https://github.com/PawanGothwaad"}
              },
              {
                "number": 2,
                "title": "Dark mode dimming",
                "state": "open",
                "comments": 12,
                "user": {"login": "PawanGothwaad", "avatar_url": "u1", "html_url": "https://github.com/PawanGothwaad"}
              },
              {
                "number": 3,
                "title": "Feature request",
                "state": "open",
                "comments": 2,
                "user": {"login": "reporterB", "avatar_url": "u2", "html_url": "https://github.com/reporterB"}
              }
            ]
        """.trimIndent()

        val summary = GitHubCommunityRepository.parseIssuesSummary(raw)
        assertEquals(3, summary.totalIssues)
        assertEquals(21, summary.totalComments)
        assertEquals(2, summary.reporters.size)

        val topReporter = summary.reporters[0]
        assertEquals(1, topReporter.rank)
        assertEquals("PawanGothwaad", topReporter.login)
        assertTrue(topReporter.isManager)
        assertEquals(2, topReporter.issuesCreated)
        assertEquals(1, topReporter.openIssues)
        assertEquals(1, topReporter.closedIssues)
        assertEquals(19, topReporter.commentsReceived)

        assertEquals(2, summary.topIssues[0].number)
        assertEquals(12, summary.topIssues[0].commentsCount)
    }

    @Test
    fun parseReleasesPage_detectsHasMoreFromLinkHeaderAndFiltersDrafts() {
        val raw = """
            [
              {
                "tag_name": "v1.0.410",
                "name": "Shiira 1.0.410",
                "draft": false,
                "prerelease": false,
                "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.410",
                "body": "Release notes"
              },
              {
                "tag_name": "v1.0.409-draft",
                "name": "Draft",
                "draft": true,
                "prerelease": true,
                "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.409-draft",
                "body": "Hidden"
              }
            ]
        """.trimIndent()

        val withNext = UpdateChecker.parseReleasesPage(
            rawJsonArray = raw,
            page = 1,
            perPage = 10,
            linkHeader = "<https://api.github.com/repos/skonester/Shiira/releases?page=2&per_page=10>; rel=\"next\""
        )
        assertEquals(1, withNext.releases.size)
        assertEquals("v1.0.410", withNext.releases[0].tag)
        assertTrue(withNext.hasMore)
        assertEquals(1, withNext.page)

        val lastPage = UpdateChecker.parseReleasesPage(
            rawJsonArray = raw,
            page = 2,
            perPage = 10,
            linkHeader = "<https://api.github.com/repos/skonester/Shiira/releases?page=1&per_page=10>; rel=\"prev\""
        )
        assertFalse(lastPage.hasMore)
        assertEquals(2, lastPage.page)
    }

    @Test
    fun resolveMenuHitKey_respectsExactBoundsAndDisabledRows() {
        val menuBounds = Rect(left = 100f, top = 50f, right = 348f, bottom = 300f)
        val targets = mapOf(
            "menu_new_tab" to MenuRowHitTarget(
                bounds = Rect(100f, 90f, 348f, 134f),
                enabled = true,
                onAction = {}
            ),
            "menu_share" to MenuRowHitTarget(
                bounds = Rect(100f, 140f, 348f, 184f),
                enabled = false,
                onAction = {}
            ),
            "menu_settings" to MenuRowHitTarget(
                bounds = Rect(100f, 200f, 348f, 244f),
                enabled = true,
                onAction = {}
            )
        )

        assertEquals("menu_new_tab", resolveMenuHitKey(Offset(200f, 110f), menuBounds, targets))
        assertEquals("menu_settings", resolveMenuHitKey(Offset(320f, 220f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(99f, 110f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(360f, 220f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 20f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 350f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 137f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 160f), menuBounds, targets))
        assertNull(resolveMenuHitKey(Offset(200f, 110f), null, targets))
    }
}
