package com.skonester.shiira.browser

import androidx.compose.ui.graphics.Color
import com.skonester.shiira.browser.ui.components.ChangelogBlock
import com.skonester.shiira.browser.ui.components.ChangelogCategory
import com.skonester.shiira.browser.ui.components.classifyChangelogHeading
import com.skonester.shiira.browser.ui.components.formatInlineChangelogMarkdown
import com.skonester.shiira.browser.ui.components.parseChangelogBlocks
import com.skonester.shiira.browser.updater.RemoteRelease
import com.skonester.shiira.browser.viewmodel.toReleaseAnnouncement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChangelogCatalogFormatterTest {

    @Test
    fun `parseChangelogBlocks parses headings, nested bullets, wrapped lines, and compare links`() {
        val sampleMarkdown = """
            ### Added
            - **Beta Channel**: Added opt-in beta updates in `Settings -> About`.
              - Supports GitHub Releases marked `prerelease: true`.
              - Links [Release Docs](https://github.com/skonester/Shiira) cleanly.

            ### Fixed
            * Fixed ColorOS viewport dimming by keeping `BACKEND_SURFACE_VIEW`
              and disabling `forceDarkAllowed`.

            ---
            **Full Changelog**: https://github.com/skonester/Shiira/compare/v1.0.400...v1.0.401
        """.trimIndent()

        val blocks = parseChangelogBlocks(sampleMarkdown)
        assertEquals(7, blocks.size)

        val h1 = blocks[0] as ChangelogBlock.Heading
        assertEquals("Added", h1.title)
        assertEquals(ChangelogCategory.ADDED, h1.category)

        val b1 = blocks[1] as ChangelogBlock.Bullet
        assertEquals(0, b1.indentLevel)
        assertTrue(b1.text.contains("Settings -> About"))

        val b2 = blocks[2] as ChangelogBlock.Bullet
        assertEquals(1, b2.indentLevel)

        val b3 = blocks[3] as ChangelogBlock.Bullet
        assertEquals(1, b3.indentLevel)

        val h2 = blocks[4] as ChangelogBlock.Heading
        assertEquals("Fixed", h2.title)
        assertEquals(ChangelogCategory.FIXED, h2.category)

        val b4 = blocks[5] as ChangelogBlock.Bullet
        assertEquals(0, b4.indentLevel)
        assertTrue(b4.text.contains("ColorOS viewport dimming"))
        assertTrue(b4.text.contains("forceDarkAllowed"))

        val compare = blocks[6] as ChangelogBlock.CompareLink
        assertEquals("Full Changelog", compare.label)
        assertEquals("https://github.com/skonester/Shiira/compare/v1.0.400...v1.0.401", compare.url)
    }

    @Test
    fun `parseChangelogBlocks joins wrapped continuation lines cleanly`() {
        val sample = """
            ### Fixed
            * Fixed ColorOS viewport dimming with `BACKEND_SURFACE_VIEW`
              and disabled `forceDarkAllowed`.
            **Full Changelog**: https://github.com/skonester/Shiira/compare/v1.0.400...v1.0.401
        """.trimIndent()

        val blocks = parseChangelogBlocks(sample)
        assertEquals(3, blocks.size)

        val heading = blocks[0] as ChangelogBlock.Heading
        assertEquals(ChangelogCategory.FIXED, heading.category)

        val bullet = blocks[1] as ChangelogBlock.Bullet
        assertEquals(0, bullet.indentLevel)
        assertTrue(bullet.text.contains("and disabled `forceDarkAllowed`."))

        val link = blocks[2] as ChangelogBlock.CompareLink
        assertEquals("Full Changelog", link.label)
        assertEquals("https://github.com/skonester/Shiira/compare/v1.0.400...v1.0.401", link.url)
    }

    @Test
    fun `classifyChangelogHeading covers common changelog categories`() {
        assertEquals(ChangelogCategory.ADDED, classifyChangelogHeading("What's New Features"))
        assertEquals(ChangelogCategory.CHANGED, classifyChangelogHeading("Improvements & Changes"))
        assertEquals(ChangelogCategory.FIXED, classifyChangelogHeading("Bug Fixes"))
        assertEquals(ChangelogCategory.SECURITY, classifyChangelogHeading("Privacy & Security"))
        assertEquals(ChangelogCategory.REMOVED, classifyChangelogHeading("Removed Legacy Code"))
        assertEquals(ChangelogCategory.HIGHLIGHTS, classifyChangelogHeading("Release Highlights"))
    }

    @Test
    fun `formatInlineChangelogMarkdown strips raw markers and preserves readable text`() {
        val formatted = formatInlineChangelogMarkdown(
            raw = "Updated **UpdateAvailableSheet** with `CircleShape` via [GitHub](https://github.com/skonester/Shiira).",
            codeBgColor = Color.LightGray,
            codeTextColor = Color.Blue,
            accentColor = Color.Blue
        )
        val plain = formatted.text
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("`"))
        assertFalse(plain.contains("https://github.com"))
        assertTrue(plain.contains("UpdateAvailableSheet"))
        assertTrue(plain.contains("CircleShape"))
        assertTrue(plain.contains("GitHub"))
    }

    @Test
    fun `toReleaseAnnouncement preserves tag and beta metadata for About This Update`() {
        val rel = RemoteRelease(
            versionName = "1.0.405-beta1",
            versionCode = 405,
            apkUrl = "https://example.com/app.apk",
            assetName = "ShiiraBrowser-v1.0.405-beta1-Release.apk",
            isDebugAsset = false,
            sha256Url = null,
            sizeBytes = 85_000_000L,
            releaseNotes = "### Added\n- Compact update sheet",
            publishedAt = "2026-12-18T12:00:00Z",
            releasePageUrl = "https://github.com/skonester/Shiira/releases/tag/v1.0.405-beta1",
            isPrerelease = true
        )
        val announcement = rel.toReleaseAnnouncement()
        assertEquals("v1.0.405-beta1", announcement.tag)
        assertEquals("1.0.405-beta1", announcement.cleanTag)
        assertTrue(announcement.isPrerelease)
        assertTrue(announcement.body.contains("Compact update sheet"))
    }

    @Test
    fun `parseChangelogBlocks parses blockquote banners as Callout and skips comments`() {
        val sample = """
            <!-- internal note -->
            > **Pre-release `v1.0.410`** — Automated build from `main`.
            > Verify on a real device before promoting to stable.

            ### Highlights
            - **Faster GeckoView 162**: Smooth scrolling and updated security patches.
        """.trimIndent()

        val blocks = parseChangelogBlocks(sample)
        assertEquals(3, blocks.size)
        val callout = blocks[0] as ChangelogBlock.Callout
        assertTrue(callout.text.contains("Pre-release"))
        assertTrue(callout.text.contains("promoting to stable"))
        val heading = blocks[1] as ChangelogBlock.Heading
        assertEquals(ChangelogCategory.HIGHLIGHTS, heading.category)
        val bullet = blocks[2] as ChangelogBlock.Bullet
        assertTrue(bullet.text.contains("Faster GeckoView 162"))
    }
}
