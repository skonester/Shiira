package com.skonester.shiira.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.browser.gecko.ExtensionManager
import com.skonester.shiira.browser.browser.gecko.UserscriptManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExtensionsAndUserscriptsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        UserscriptManager.ensureLoaded(context)
        // Clean slate between runs
        UserscriptManager.scripts.value.toList().forEach { script ->
            UserscriptManager.removeScript(context, script.id)
        }
        UserscriptManager.clearStatusMessage()
    }

    @Test
    fun `isDirectXpiInstallUrl supports AMO links and third-party https xpi links only`() {
        assertTrue(
            ExtensionManager.isDirectXpiInstallUrl(
                "https://addons.mozilla.org/firefox/downloads/file/123456/ublock_origin-latest.xpi"
            )
        )
        assertTrue(
            ExtensionManager.isDirectXpiInstallUrl(
                "https://github.com/example/ext/releases/download/v1.2.0/my-addon.xpi?raw=1"
            )
        )
        assertFalse(
            ExtensionManager.isDirectXpiInstallUrl("http://example.com/insecure-addon.xpi")
        )
        assertFalse(
            ExtensionManager.isDirectXpiInstallUrl("https://example.com/chrome-extension.crx")
        )
        assertFalse(
            ExtensionManager.isDirectXpiInstallUrl("https://addons.mozilla.org/en-US/android/addon/ublock-origin/")
        )
    }

    @Test
    fun `isUserscriptUrl detects https user js URLs including query params`() {
        assertTrue(UserscriptManager.isUserscriptUrl("https://greasyfork.org/scripts/123-demo/code/demo.user.js"))
        assertTrue(UserscriptManager.isUserscriptUrl("https://raw.githubusercontent.com/user/repo/main/helper.user.js?token=abc"))
        assertFalse(UserscriptManager.isUserscriptUrl("http://example.com/helper.user.js"))
        assertFalse(UserscriptManager.isUserscriptUrl("https://example.com/app.bundle.js"))
        assertFalse(UserscriptManager.isUserscriptUrl("https://example.com/addon.xpi"))
    }

    @Test
    fun `parseUserscriptMetadata extracts standard UserScript headers and defaults cleanly`() {
        val code = """
            // ==UserScript==
            // @name         Dark Tweaks
            // @namespace    https://shiira.dev/scripts
            // @version      2.4.1
            // @description  Applies dark tweaks cleanly
            // @author       Shiira
            // @match        https://example.com/*
            // @include      *://*.wikipedia.org/*
            // @exclude      https://example.com/login*
            // @run-at       document-start
            // ==/UserScript==
            console.log("hi");
        """.trimIndent()

        val meta = UserscriptManager.parseUserscriptMetadata(code, fallbackName = "fallback")
        assertEquals("Dark Tweaks", meta.name)
        assertEquals("https://shiira.dev/scripts", meta.namespace)
        assertEquals("2.4.1", meta.version)
        assertEquals("Applies dark tweaks cleanly", meta.description)
        assertEquals("Shiira", meta.author)
        assertEquals(listOf("https://example.com/*"), meta.matches)
        assertEquals(listOf("*://*.wikipedia.org/*"), meta.includes)
        assertEquals(listOf("https://example.com/login*"), meta.excludes)
        assertEquals(UserscriptManager.UserscriptRunAt.DOCUMENT_START, meta.runAt)

        val bareMeta = UserscriptManager.parseUserscriptMetadata("alert(1);", fallbackName = "snippet")
        assertEquals("snippet", bareMeta.name)
        assertEquals(listOf("*://*/*"), bareMeta.matches)
        assertEquals(UserscriptManager.UserscriptRunAt.DOCUMENT_END, bareMeta.runAt)
    }

    @Test
    fun `looksBinaryPayload rejects ZIP XPI CRX and NUL payloads while allowing text JS`() {
        assertTrue(UserscriptManager.looksBinaryPayload(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
        assertTrue(UserscriptManager.looksBinaryPayload("Cr24\u0003\u0000".toByteArray()))
        assertTrue(UserscriptManager.looksBinaryPayload(byteArrayOf(0x61, 0x62, 0x00, 0x63)))
        assertFalse(
            UserscriptManager.looksBinaryPayload(
                "// ==UserScript==\n// @name Test\n// ==/UserScript==\nconsole.log('ok');".toByteArray()
            )
        )
    }

    @Test
    fun `UserscriptManager supports save, code update, enable toggle, incognito toggle, and remove`() {
        val initialCode = """
            // ==UserScript==
            // @name        Helper Script
            // @version     1.0
            // @match       https://news.ycombinator.com/*
            // ==/UserScript==
            console.log("v1");
        """.trimIndent()

        var savedId: String? = null
        UserscriptManager.promptAndSaveScript(
            context = context,
            rawCode = initialCode,
            fileName = "helper.user.js",
            requireConfirmation = false
        ) { res ->
            savedId = res.getOrNull()?.id
        }

        val id = savedId
        assertNotNull(id)
        val script = UserscriptManager.scripts.value.firstOrNull { it.id == id }
        assertNotNull(script)
        assertEquals("Helper Script", script!!.name)
        assertTrue(script.enabled)
        assertFalse(script.allowInPrivateBrowsing)
        assertEquals(initialCode, UserscriptManager.readScriptCode(context, id!!))

        UserscriptManager.setEnabled(context, id, false)
        assertFalse(UserscriptManager.scripts.value.first { it.id == id }.enabled)

        UserscriptManager.setAllowedInPrivateBrowsing(context, id, true)
        assertTrue(UserscriptManager.scripts.value.first { it.id == id }.allowInPrivateBrowsing)

        val updatedCode = initialCode.replace("1.0", "1.1").replace("v1", "v2")
        val updateResult = UserscriptManager.updateScriptCode(context, id, updatedCode)
        assertTrue(updateResult.isSuccess)
        assertEquals("1.1", UserscriptManager.scripts.value.first { it.id == id }.version)
        assertEquals(updatedCode, UserscriptManager.readScriptCode(context, id))

        UserscriptManager.removeScript(context, id)
        assertNull(UserscriptManager.scripts.value.firstOrNull { it.id == id })
        assertNull(UserscriptManager.readScriptCode(context, id))
    }
}
