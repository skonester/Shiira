package com.skonester.shiira.browser.browser.gecko

import com.skonester.shiira.browser.browser.GeckoEngineController
import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.PasswordCrypto

/**
 * Isolated JavaScript bridge utilities for Mozilla [org.mozilla.geckoview.GeckoSession] tabs.
 *
 * Uses GeckoView DOM script evaluation alongside engine-independent helpers such as
 * [PasswordCrypto.buildFillCredentialJs].
 */
object GeckoJsBridge {

    /**
     * Fills a saved credential ([username], [plainPassword]) into the active login form
     * inside the GeckoView session for [tabId].
     */
    fun fillCredentialInTab(
        tabId: String,
        username: String,
        plainPassword: String
    ): Boolean {
        val managed = GeckoSessionRegistry.getManaged(tabId) ?: return false
        if (!managed.isIncognito) {
            val tabUrl = managed._url.value
            val currentOrigin = PasswordCrypto.extractOrigin(tabUrl)
            if (currentOrigin.startsWith("https://", ignoreCase = true) &&
                EngineCookieSyncBridge.fillCredentialInGecko(tabId, currentOrigin, tabUrl, username, plainPassword)
            ) {
                return true
            }
        }
        val session = managed.session
        val script = PasswordCrypto.buildFillCredentialJs(username, plainPassword).trim()
        if (script.isEmpty()) return false
        return runCatching {
            val jsUri = if (script.startsWith("javascript:", ignoreCase = true)) {
                script
            } else {
                "javascript:(function(){try{$script;}catch(_){}})();"
            }
            session.loadUri(jsUri)
            true
        }.getOrDefault(false)
    }

    /**
     * Returns true when the Resist Fingerprinting DOM normalization script should be evaluated
     * on page completion. Normal browsing relies on native `GeckoRuntimeSettings.setGlobalPrivacyControl`
     * instead of `javascript:` injection so auth flows (such as GitHub login) are not disrupted.
     */
    fun shouldInjectPrivacyDomBridge(settings: BrowserSettings): Boolean =
        settings.javascriptEnabled && settings.geckoResistFingerprinting

    /**
     * Applies the Shiira Resist Fingerprinting DOM hardening script when `geckoResistFingerprinting`
     * and JavaScript are enabled.
     */
    fun injectPrivacyDomHardeningIfEnabled(
        tabId: String,
        isDesktop: Boolean,
        settings: BrowserSettings
    ) {
        if (!shouldInjectPrivacyDomBridge(settings)) return
        val enableGpc = GeckoSessionSettingsMapper.resolveGlobalPrivacyControl(settings)
        val session = GeckoSessionRegistry.getSession(tabId) ?: return
        runCatching {
            val script = GeckoEngineController.buildEngineDomBridgeJs(
                isDesktop = isDesktop,
                resistFingerprinting = true,
                globalPrivacyControl = enableGpc
            ).trim()
            if (script.isNotEmpty()) {
                session.loadUri("javascript:$script")
            }
        }
    }
}
