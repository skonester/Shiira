package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.data.BrowserTab

/**
 * A page shown in a panel over the browser: a Peek at a link, or Little Shiira. It has a page of
 * its own but is not one of the open tabs until the user keeps it.
 */
data class PeekPage(
    val kind: Kind,
    /** Never in the tab list while it is only a peek. */
    val tab: BrowserTab,
    /** The tab underneath. Leaving that tab closes the panel. */
    val underTabId: String,
    /** The Space it joins if the user keeps it. */
    val spaceId: String?,
    /** Whether another app opened it, so closing it goes back there. */
    val fromOtherApp: Boolean = false
) {
    enum class Kind { PEEK, LITTLE }

    /** Little Shiira before anything was typed. */
    val isEmpty: Boolean get() = tab.isNewTab
}
