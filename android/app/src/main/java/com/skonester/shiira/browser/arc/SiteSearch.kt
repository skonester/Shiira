package com.skonester.shiira.browser.arc

import com.skonester.shiira.browser.data.BrowserSettings
import com.skonester.shiira.browser.data.SciraScope
import com.skonester.shiira.browser.data.SearchEngine
import java.net.URLEncoder

/*
 * Arc's Tab to Search: name a site in the address bar, then search inside it. Ported from the
 * desktop's site-search.js, itself adapted from YARC's src/shared/site-search.ts
 * (https://github.com/yenebeb/arc-shell, GPL-3.0-or-later). See THIRD_PARTY_NOTICES.
 */

data class SiteSearch(val name: String, val keyword: String, val template: String)

val SITE_SEARCHES: List<SiteSearch> = listOf(
    SiteSearch("Google Drive", "drive.google.com", "https://drive.google.com/drive/search?q=%s"),
    SiteSearch("Gmail", "mail.google.com", "https://mail.google.com/mail/u/0/#search/%s"),
    SiteSearch("Google Maps", "maps.google.com", "https://www.google.com/maps/search/%s"),
    SiteSearch("Google Calendar", "calendar.google.com", "https://calendar.google.com/calendar/u/0/r/search?q=%s"),
    SiteSearch("Google Docs", "docs.google.com", "https://docs.google.com/document/u/0/?q=%s"),
    SiteSearch("Dropbox", "dropbox.com", "https://www.dropbox.com/search/personal?query=%s"),
    SiteSearch("Amazon", "amazon.com", "https://www.amazon.com/s?k=%s"),
    SiteSearch("GitHub", "github.com", "https://github.com/search?q=%s"),
    SiteSearch("Figma", "figma.com", "https://www.figma.com/files/search?q=%s"),
    SiteSearch("X", "x.com", "https://x.com/search?q=%s"),
    SiteSearch("X", "twitter.com", "https://x.com/search?q=%s"),
    SiteSearch("YouTube", "youtube.com", "https://www.youtube.com/results?search_query=%s"),
    SiteSearch("Wikipedia", "wikipedia.org", "https://wikipedia.org/w/index.php?search=%s"),
    SiteSearch("Reddit", "reddit.com", "https://www.reddit.com/search/?q=%s"),
    SiteSearch("SoundCloud", "soundcloud.com", "https://soundcloud.com/search?q=%s"),
    SiteSearch("Asana", "asana.com", "https://app.asana.com/0/search?q=%s"),
    SiteSearch("LinkedIn", "linkedin.com", "https://www.linkedin.com/search/results/all/?keywords=%s"),
    SiteSearch("Apple Music", "music.apple.com", "https://music.apple.com/us/search?term=%s"),
    SiteSearch("Spotify", "spotify.com", "https://open.spotify.com/search/%s"),
    SiteSearch("Google", "google.com", "https://www.google.com/search?q=%s"),
    SiteSearch("Microsoft Bing", "bing.com", "https://www.bing.com/search?q=%s"),
    SiteSearch("DuckDuckGo", "duckduckgo.com", SearchEngine.DUCKDUCKGO.queryUrlTemplate),
    SiteSearch("Ecosia", "ecosia.org", "https://www.ecosia.org/search?q=%s"),
    SiteSearch("Brave", "search.brave.com", SearchEngine.BRAVE.queryUrlTemplate),
    SiteSearch("Scira AI", "scira.ai", SearchEngine.SCIRA.queryUrlTemplate),
    SiteSearch("Qwant", "qwant.com", "https://www.qwant.com/?q=%s"),
    SiteSearch("PrivacyWall", "privacywall.org", "https://www.privacywall.org/search/secure/?q=%s"),
    SiteSearch("Perplexity", "perplexity.ai", "https://www.perplexity.ai/search?q=%s")
)

/** The site the typed text names, by address or by name. */
fun matchSiteSearch(input: String): SiteSearch? {
    val text = input.trim().lowercase()
        .removePrefix("https://").removePrefix("http://").removePrefix("www.").removeSuffix("/")
    if (text.isEmpty()) return null
    val exact = SITE_SEARCHES.firstOrNull { it.keyword == text || it.name.lowercase() == text }
    if (exact != null || text.length < 2) return exact
    return SITE_SEARCHES.firstOrNull { it.keyword.startsWith(text) }
        ?: SITE_SEARCHES.firstOrNull { it.name.lowercase().startsWith(text) }
}

fun siteSearchUrl(site: SiteSearch, query: String, sciraScope: SciraScope = SciraScope.WEB): String {
    val template = if (site.keyword == SearchEngine.SCIRA.domain) {
        BrowserSettings(searchEngine = SearchEngine.SCIRA, sciraScope = sciraScope).effectiveSearchTemplate
    } else {
        site.template
    }
    // Form encoding turns spaces into "+", which means a real plus sign in a path or fragment.
    val encoded = URLEncoder.encode(query.trim(), "UTF-8").replace("+", "%20")
    return template.replace("%s", encoded)
}
