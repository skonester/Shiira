package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.browser.gecko.ArcPageBridge

/** Zap in progress: the user taps parts of a page to hide them. */
data class ZapState(
    val tabId: String,
    val origin: String,
    /** The part marked in the page now. */
    val mark: ArcPageBridge.ZapMark? = null,
    /** What has been hidden since Zap started, for Undo. */
    val hidden: List<String> = emptyList()
)
