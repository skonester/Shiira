package com.skonester.shiira.browser

import android.app.Activity
import android.app.assist.AssistStructure
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.content.pm.SigningInfo
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.ViewStructure
import androidx.test.core.app.ApplicationProvider
import com.skonester.shiira.browser.autofill.ParsedForm
import com.skonester.shiira.browser.autofill.TrustedBrowsers
import com.skonester.shiira.browser.autofill.WebSite
import com.skonester.shiira.browser.autofill.parseLoginForm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Saved logins must only go to the website and the browser they belong to. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AutofillSafetyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    // --- Which apps are believed ---

    private fun install(name: String, certificate: ByteArray) {
        val signature = Signature(certificate)
        @Suppress("DEPRECATION")
        shadowOf(context.packageManager).installPackage(PackageInfo().apply {
            packageName = name
            signatures = arrayOf(signature)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                signingInfo = SigningInfo().also {
                    shadowOf(it).setSignatures(arrayOf(signature))
                    shadowOf(it).setPastSigningCertificates(arrayOf(signature))
                }
            }
        })
    }

    @Test
    fun `an ordinary app is not believed`() {
        install("com.example.flashlight", byteArrayOf(1, 2, 3))
        assertFalse(TrustedBrowsers.isTrusted(context, "com.example.flashlight"))
        assertFalse(TrustedBrowsers.isTrusted(context, null))
    }

    @Test
    fun `an app using a browser's name with another certificate is not believed`() {
        install("com.android.chrome", byteArrayOf(1, 2, 3))
        assertFalse(TrustedBrowsers.isTrusted(context, "com.android.chrome"))
    }

    @Test
    @Config(sdk = [26])
    fun `the certificate is checked on Android 8 too`() {
        install("com.android.chrome", byteArrayOf(1, 2, 3))
        assertFalse(TrustedBrowsers.isTrusted(context, "com.android.chrome"))
    }

    @Test
    fun `a browser with the expected certificate is accepted`() {
        install("org.example.browser", "abc".toByteArray())
        // SHA-256 of "abc".
        val expected = setOf("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        assertTrue(TrustedBrowsers.signedBy(context.packageManager, "org.example.browser", expected))
    }

    @Test
    @Config(sdk = [26])
    fun `a browser with the expected certificate is accepted on Android 8`() {
        install("org.example.browser", "abc".toByteArray())
        // SHA-256 of "abc".
        val expected = setOf("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
        assertTrue(TrustedBrowsers.signedBy(context.packageManager, "org.example.browser", expected))
    }

    @Test
    fun `a browser that isn't installed is not believed`() {
        assertFalse(TrustedBrowsers.isTrusted(context, "org.mozilla.firefox"))
    }

    @Test
    fun `Shiira itself is believed`() {
        assertTrue(TrustedBrowsers.isTrusted(context, context.packageName))
    }

    // --- Which website a form belongs to ---

    private class Node(
        val site: String? = null,
        val password: Boolean = false,
        val username: Boolean = false,
        val focused: Boolean = false,
        val children: List<Node> = emptyList()
    )

    /** Reports a web page to Android the way a browser does. */
    private class FakeBrowserView(context: Context, private val page: Node) : View(context) {
        private var nextId = 1

        init {
            importantForAutofill = IMPORTANT_FOR_AUTOFILL_YES
        }

        override fun getAutofillType() = AUTOFILL_TYPE_NONE
        override fun onProvideAutofillVirtualStructure(structure: ViewStructure, flags: Int) = fill(structure, page)

        private fun fill(out: ViewStructure, node: Node) {
            node.site?.let(out::setWebDomain)
            if (node.password) out.setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
            if (node.username) out.setInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS)
            out.setFocused(node.focused)
            out.setChildCount(node.children.size)
            node.children.forEachIndexed { index, child ->
                val childOut = out.newChild(index)
                childOut.setAutofillId(autofillId, nextId++)
                fill(childOut, child)
            }
        }
    }

    private fun parse(page: Node): ParsedForm {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        activity.setContentView(FakeBrowserView(activity, page))
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val structure = AssistStructure::class.java
            .getDeclaredConstructor(Activity::class.java, Boolean::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            .apply { isAccessible = true }
            .newInstance(activity, true, 0)
        return parseLoginForm(structure)
    }

    private fun login(site: String?, focused: Boolean = false) = Node(
        site = site,
        children = listOf(Node(username = true, focused = focused), Node(password = true))
    )

    @Test
    fun `a normal login page is recognised`() {
        val form = parse(login("https://bank.example"))
        assertEquals(WebSite("https", "bank.example"), form.site)
        assertTrue(form.usernameId != null && form.passwordId != null)
    }

    @Test
    fun `a form in an embedded frame gets the frame's site, not the page's`() {
        val form = parse(Node("https://bank.example", children = listOf(login("https://ads.example"))))
        assertEquals("ads.example", form.site?.domain)
    }

    @Test
    fun `fields from two websites are never mixed`() {
        val form = parse(
            Node(
                "https://bank.example",
                children = listOf(Node(username = true, focused = true), Node("https://ads.example", children = listOf(Node(password = true))))
            )
        )
        assertEquals("bank.example", form.site?.domain)
        assertTrue(form.usernameId != null)
        assertNull(form.passwordId)
    }

    @Test
    fun `the form being typed in wins`() {
        val form = parse(Node(children = listOf(login("https://ads.example"), login("https://bank.example", focused = true))))
        assertEquals("bank.example", form.site?.domain)
    }

    @Test
    fun `a form with no website has none`() {
        val form = parse(login(null))
        assertTrue(form.passwordId != null)
        assertNull(form.site)
    }

    // --- http and https ---

    @Test
    fun `an https login is not offered to an http page`() {
        assertEquals(listOf("http://bank.example"), WebSite("http", "bank.example").originsToOffer())
        assertEquals("http://bank.example", WebSite("http", "bank.example").originToSave())
    }

    @Test
    fun `an https page, or one with no scheme, gets its https login first`() {
        for (scheme in listOf("https", null)) {
            assertEquals("https://bank.example", WebSite(scheme, "bank.example").originsToOffer().first())
            assertEquals("https://bank.example", WebSite(scheme, "bank.example").originToSave())
        }
    }
}
