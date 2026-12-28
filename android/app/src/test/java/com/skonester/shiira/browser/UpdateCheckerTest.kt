package com.skonester.shiira.browser

import com.skonester.shiira.browser.updater.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Runs under Robolectric because [UpdateChecker.parseLatestRelease] uses `org.json.JSONObject`,
 * whose methods are stubs that throw in plain JVM unit tests ("Method ... not mocked").
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateCheckerTest {

    @Test
    fun `newer patch version wins`() {
        assertEquals(1, UpdateChecker.compareVersions("1.0.153", "1.0.152"))
        assertEquals(-1, UpdateChecker.compareVersions("1.0.151", "1.0.152"))
    }

    @Test
    fun `equal versions compare to zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0.152", "1.0.152"))
    }

    @Test
    fun `numeric order beats string order`() {
        // "1.0.99" must be older than "1.0.100" even though "99" sorts after "100" as text.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.99", "1.0.100"))
    }

    @Test
    fun `missing segments are treated as zero`() {
        assertEquals(0, UpdateChecker.compareVersions("1.0", "1.0.0"))
        assertEquals(1, UpdateChecker.compareVersions("1.1", "1.0.9"))
    }

    @Test
    fun `pre-release suffix is older than the final release of the same numbers`() {
        // A beta user must still be offered the final 1.0.152.
        assertEquals(-1, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.152", "1.0.152-beta"))
        assertEquals(0, UpdateChecker.compareVersions("1.0.152-beta", "1.0.152-beta"))
        assertEquals(1, UpdateChecker.compareVersions("1.0.153-rc1", "1.0.152-beta"))
    }

    @Test
    fun `parseLatestRelease selects Release APK for release build and Debug APK for debug build and ignores AAB`() {
        val sampleJson = """
            {
              "tag_name": "v1.0.221",
              "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.221",
              "body": "## What's Changed\n- Solid native update checker\n- YouTube ad block improvements",
              "published_at": "2026-12-08T12:00:00Z",
              "assets": [
                {
                  "name": "ShiiraBrowser-v1.0.221-PlayStore.aab",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.221/ShiiraBrowser-v1.0.221-PlayStore.aab",
                  "size": 18000000
                },
                {
                  "name": "ShiiraBrowser-v1.0.221-Debug.apk",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.221/ShiiraBrowser-v1.0.221-Debug.apk",
                  "size": 24000000
                },
                {
                  "name": "ShiiraBrowser-v1.0.221-Release.apk",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.221/ShiiraBrowser-v1.0.221-Release.apk",
                  "size": 16500000
                }
              ]
            }
        """.trimIndent()

        val releaseVariant = UpdateChecker.parseLatestRelease(
            rawJson = sampleJson,
            currentVersion = "1.0.0",
            isDebugBuild = false
        )
        org.junit.Assert.assertNotNull(releaseVariant)
        assertEquals("1.0.221", releaseVariant!!.versionName)
        assertEquals(221, releaseVariant.versionCode)
        assertEquals("ShiiraBrowser-v1.0.221-Release.apk", releaseVariant.assetName)
        assertEquals(false, releaseVariant.isDebugAsset)
        assertEquals(16500000L, releaseVariant.sizeBytes)

        val debugVariant = UpdateChecker.parseLatestRelease(
            rawJson = sampleJson,
            currentVersion = "1.0.0",
            isDebugBuild = true
        )
        org.junit.Assert.assertNotNull(debugVariant)
        assertEquals("1.0.221", debugVariant!!.versionName)
        assertEquals("ShiiraBrowser-v1.0.221-Debug.apk", debugVariant.assetName)
        assertEquals(true, debugVariant.isDebugAsset)
        assertEquals(24000000L, debugVariant.sizeBytes)
        assertEquals(false, debugVariant.isPrerelease)
    }

    @Test
    fun `parseLatestRelease ignores pre-release unless allowPrerelease is true`() {
        val betaJson = """
            {
              "tag_name": "v1.0.225-beta1",
              "prerelease": true,
              "draft": false,
              "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.225-beta1",
              "body": "## Beta\n- Experimental tab pooling",
              "published_at": "2026-12-10T12:00:00Z",
              "assets": [
                {
                  "name": "ShiiraBrowser-v1.0.225-beta1-Release.apk",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.225-beta1/ShiiraBrowser-v1.0.225-beta1-Release.apk",
                  "size": 17000000
                }
              ]
            }
        """.trimIndent()

        val blocked = UpdateChecker.parseLatestRelease(
            rawJson = betaJson,
            currentVersion = "1.0.221",
            isDebugBuild = false,
            allowPrerelease = false
        )
        org.junit.Assert.assertNull(blocked)

        val allowed = UpdateChecker.parseLatestRelease(
            rawJson = betaJson,
            currentVersion = "1.0.221",
            isDebugBuild = false,
            allowPrerelease = true
        )
        org.junit.Assert.assertNotNull(allowed)
        assertEquals("1.0.225-beta1", allowed!!.versionName)
        assertEquals(225, allowed.versionCode)
        assertEquals(true, allowed.isPrerelease)

        val roundTripped = com.skonester.shiira.browser.updater.RemoteRelease.fromJsonString(allowed.toJsonString())
        org.junit.Assert.assertNotNull(roundTripped)
        assertEquals(true, roundTripped!!.isPrerelease)
        assertEquals("1.0.225-beta1", roundTripped.versionName)
    }

    @Test
    fun `parseLatestReleaseFromArray picks highest eligible release respecting beta flag`() {
        val listJson = """
            [
              {
                "tag_name": "v1.0.226-beta1",
                "prerelease": true,
                "draft": false,
                "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.226-beta1",
                "body": "Beta build",
                "published_at": "2026-12-12T12:00:00Z",
                "assets": [
                  {
                    "name": "ShiiraBrowser-v1.0.226-beta1-Release.apk",
                    "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.226-beta1/ShiiraBrowser-v1.0.226-beta1-Release.apk",
                    "size": 17200000
                  }
                ]
              },
              {
                "tag_name": "v1.0.225",
                "prerelease": false,
                "draft": false,
                "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.225",
                "body": "Stable build",
                "published_at": "2026-12-11T12:00:00Z",
                "assets": [
                  {
                    "name": "ShiiraBrowser-v1.0.225-Release.apk",
                    "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.225/ShiiraBrowser-v1.0.225-Release.apk",
                    "size": 17100000
                  }
                ]
              },
              {
                "tag_name": "v1.0.225-beta2",
                "prerelease": true,
                "draft": false,
                "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.0.225-beta2",
                "body": "Older beta",
                "published_at": "2026-12-10T12:00:00Z",
                "assets": [
                  {
                    "name": "ShiiraBrowser-v1.0.225-beta2-Release.apk",
                    "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.0.225-beta2/ShiiraBrowser-v1.0.225-beta2-Release.apk",
                    "size": 17050000
                  }
                ]
              }
            ]
        """.trimIndent()

        val stableOnly = UpdateChecker.parseLatestReleaseFromArray(
            rawJsonArray = listJson,
            currentVersion = "1.0.221",
            isDebugBuild = false,
            allowPrerelease = false
        )
        org.junit.Assert.assertNotNull(stableOnly)
        assertEquals("1.0.225", stableOnly!!.versionName)
        assertEquals(false, stableOnly.isPrerelease)

        val withBeta = UpdateChecker.parseLatestReleaseFromArray(
            rawJsonArray = listJson,
            currentVersion = "1.0.225",
            currentVersionCode = 225,
            isDebugBuild = false,
            allowPrerelease = true
        )
        org.junit.Assert.assertNotNull(withBeta)
        assertEquals("1.0.226-beta1", withBeta!!.versionName)
        assertEquals(true, withBeta.isPrerelease)
    }

    @Test
    fun `finds the universal APK that Shiira releases publish`() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "html_url": "https://github.com/skonester/Shiira/releases/tag/v1.2.0",
              "assets": [
                {
                  "name": "Shiira-1.2.0-arm64.dmg",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.2.0/Shiira-1.2.0-arm64.dmg",
                  "size": 1000
                },
                {
                  "name": "Shiira-1.2.0-android-universal.apk",
                  "browser_download_url": "https://github.com/skonester/Shiira/releases/download/v1.2.0/Shiira-1.2.0-android-universal.apk",
                  "size": 256198811
                }
              ]
            }
        """.trimIndent()

        val update = UpdateChecker.parseLatestRelease(json, currentVersion = "1.1.0", isDebugBuild = false)
        assertEquals("Shiira-1.2.0-android-universal.apk", update!!.assetName)

        // Debug builds are told about the release too, even though it has no debug APK.
        val debug = UpdateChecker.parseLatestRelease(json, currentVersion = "1.1.0", isDebugBuild = true)
        assertEquals("1.2.0", debug!!.versionName)
        assertEquals("https://github.com/skonester/Shiira/releases/tag/v1.2.0", debug.releasePageUrl)

        org.junit.Assert.assertNull(
            UpdateChecker.parseLatestRelease(json, currentVersion = "1.2.0", isDebugBuild = false)
        )
    }
}
