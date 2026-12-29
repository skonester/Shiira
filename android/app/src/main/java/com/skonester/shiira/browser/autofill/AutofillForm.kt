package com.skonester.shiira.browser.autofill

import android.app.assist.AssistStructure
import android.os.Build
import android.text.InputType
import android.view.View
import android.view.autofill.AutofillId

/** The website a field belongs to. [scheme] is null when the browser doesn't report it. */
internal data class WebSite(val scheme: String?, val domain: String) {

    /** Saved origins that may be offered here. A login saved for https is never offered to an http page. */
    fun originsToOffer(): List<String> =
        if (scheme == "http") listOf("http://$domain") else listOf("https://$domain", "http://$domain")

    /** Where a login entered here is saved. */
    fun originToSave(): String = if (scheme == "http") "http://$domain" else "https://$domain"
}

/** A login form, with every field taken from the same [site]. */
internal data class ParsedForm(
    val site: WebSite? = null,
    val usernameId: AutofillId? = null,
    val passwordId: AutofillId? = null,
    val usernameValue: String? = null,
    val passwordValue: String? = null
)

internal fun parseLoginForm(structure: AssistStructure): ParsedForm {
    val fields = mutableListOf<LoginField>()
    for (i in 0 until structure.windowNodeCount) {
        collectLoginFields(structure.getWindowNodeAt(i).rootViewNode, null, fields)
    }

    // A page can embed frames from other websites, so stay with the site the user is typing in.
    val main = fields.firstOrNull { it.isFocused }
        ?: fields.firstOrNull { it.isPassword }
        ?: fields.firstOrNull()
        ?: return ParsedForm()
    val sameSite = fields.filter { it.site == main.site }
    val password = sameSite.firstOrNull { it.isPassword }
    val username = sameSite.firstOrNull { !it.isPassword }
    return ParsedForm(main.site, username?.id, password?.id, username?.value, password?.value)
}

private class LoginField(
    val id: AutofillId,
    val isPassword: Boolean,
    val isFocused: Boolean,
    val value: String?,
    val site: WebSite?
)

private fun collectLoginFields(
    node: AssistStructure.ViewNode,
    parentSite: WebSite?,
    into: MutableList<LoginField>
) {
    val domain = node.webDomain?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
    val site = if (domain == null) {
        parentSite
    } else {
        val scheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) node.webScheme?.lowercase() else null
        WebSite(scheme ?: parentSite?.takeIf { it.domain == domain }?.scheme, domain)
    }

    val id = node.autofillId
    if (id != null) {
        val isPassword = isPasswordNode(node)
        if (isPassword || isUsernameNode(node)) {
            val value = node.autofillValue?.let { if (it.isText) it.textValue?.toString() else null }
            into.add(LoginField(id, isPassword, node.isFocused, value, site))
        }
    }

    for (i in 0 until node.childCount) {
        collectLoginFields(node.getChildAt(i), site, into)
    }
}

private fun isPasswordNode(node: AssistStructure.ViewNode): Boolean {
    val variation = node.inputType and InputType.TYPE_MASK_VARIATION
    return variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
        variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
        variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
        node.hasHint(View.AUTOFILL_HINT_PASSWORD) ||
        node.hint?.lowercase().orEmpty().contains("password") ||
        node.idEntry?.lowercase().orEmpty().contains("password")
}

private fun isUsernameNode(node: AssistStructure.ViewNode): Boolean {
    val variation = node.inputType and InputType.TYPE_MASK_VARIATION
    val hintText = node.hint?.lowercase().orEmpty()
    val idEntry = node.idEntry?.lowercase().orEmpty()
    return node.hasHint(View.AUTOFILL_HINT_USERNAME) ||
        node.hasHint(View.AUTOFILL_HINT_EMAIL_ADDRESS) ||
        variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS ||
        variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS ||
        hintText.contains("email") ||
        hintText.contains("user") ||
        idEntry.contains("email") ||
        idEntry.contains("user") ||
        idEntry.contains("login")
}

private fun AssistStructure.ViewNode.hasHint(hint: String): Boolean =
    autofillHints?.any { it.contains(hint, ignoreCase = true) } == true
