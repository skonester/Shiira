package com.skonester.shiira.browser.feedback

import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.BrowserSettings

/**
 * Explicit-amplitude haptic waveform patterns from docs/03-sound-catalog.md.
 * Predefined OS haptic constants are avoided because OEM skins and disabled system
 * touch-feedback settings often silence them.
 */
enum class HapticPattern(
    val timings: LongArray,
    val amplitudes: IntArray,
    val label: String
) {
    LIGHT(longArrayOf(8L), intArrayOf(60), "Light tap (8 ms)"),
    SELECTION(longArrayOf(12L), intArrayOf(90), "Selection pulse (12 ms)"),
    SUCCESS(longArrayOf(10L, 40L, 14L), intArrayOf(70, 0, 100), "Success double-pulse"),
    WARNING(longArrayOf(14L, 30L, 14L), intArrayOf(90, 0, 90), "Warning alert pulse"),
    ERROR(longArrayOf(18L, 50L, 22L), intArrayOf(120, 0, 120), "Error double-buzz")
}

/**
 * Complete catalogue of every sound Shiira plays (docs/03-sound-catalog.md).
 * Each entry binds directly to its `R.raw.*` resource so R8 resource shrinking never strips it.
 */
enum class SoundEvent(
    val fileName: String,
    val rawResId: Int,
    val minIntervalMs: Long,
    val defaultHaptic: HapticPattern?,
    val displayName: String,
    val description: String
) {
    CLICK(
        fileName = "ui_click",
        rawResId = R.raw.ui_click,
        minIntervalMs = 95L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Touch click",
        description = "Dry 28 ms tap on buttons, rows, switches and menus"
    ),
    SCROLL_PAGE(
        fileName = "ui_scroll",
        rawResId = R.raw.ui_scroll,
        minIntervalMs = 45L,
        defaultHaptic = null,
        displayName = "Page scroll tick",
        description = "Soft 22 ms tick every 120 dp of vertical scroll"
    ),
    SCROLL_HORIZONTAL(
        fileName = "ui_scroll_h",
        rawResId = R.raw.ui_scroll_h,
        minIntervalMs = 45L,
        defaultHaptic = null,
        displayName = "Carousel & strip tick",
        description = "Bright 22 ms tick when swiping horizontal strips"
    ),
    DIAL_TICK(
        fileName = "ui_dial",
        rawResId = R.raw.ui_dial,
        minIntervalMs = 45L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Slider & dial tick",
        description = "Mechanical 18 ms tick when dragging volume, zoom or DPI sliders"
    ),
    TAB_OPEN(
        fileName = "tab_open",
        rawResId = R.raw.tab_open,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Tab opened",
        description = "Soft 60 ms rising note when opening a new tab"
    ),
    TAB_CLOSE(
        fileName = "tab_close",
        rawResId = R.raw.tab_close,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Tab closed",
        description = "Soft 60 ms falling note when closing a tab"
    ),
    BOOKMARK_ADD(
        fileName = "bookmark_add",
        rawResId = R.raw.bookmark_add,
        minIntervalMs = 140L,
        defaultHaptic = HapticPattern.SELECTION,
        displayName = "Bookmark added",
        description = "Warm 95 ms two-note rise when saving a bookmark or reading item"
    ),
    BOOKMARK_REMOVE(
        fileName = "bookmark_remove",
        rawResId = R.raw.bookmark_remove,
        minIntervalMs = 140L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Bookmark removed",
        description = "Single 80 ms low note when removing a bookmark"
    ),
    DOWNLOAD_START(
        fileName = "download_start",
        rawResId = R.raw.download_start,
        minIntervalMs = 150L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Download started",
        description = "Gentle 110 ms confirmation when a file download begins"
    ),
    DOWNLOAD_END(
        fileName = "download_end",
        rawResId = R.raw.download_end,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Download finished",
        description = "Resolved 140 ms two-note chime when a download completes"
    ),
    DOWNLOAD_FAIL(
        fileName = "download_fail",
        rawResId = R.raw.download_fail,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.ERROR,
        displayName = "Download failed",
        description = "Short 160 ms descending cue when a download fails"
    ),
    PULL_ARMED(
        fileName = "pull_armed",
        rawResId = R.raw.pull_armed,
        minIntervalMs = 120L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Pull-to-refresh armed",
        description = "30 ms body tick when pull gesture crosses the refresh threshold"
    ),
    PULL_REFRESH(
        fileName = "pull_refresh",
        rawResId = R.raw.pull_refresh,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.SELECTION,
        displayName = "Page refresh triggered",
        description = "Soft 90 ms rising cue when page reload triggers"
    ),
    PAGE_LOADED(
        fileName = "page_loaded",
        rawResId = R.raw.page_loaded,
        minIntervalMs = 250L,
        defaultHaptic = null,
        displayName = "Page load finished",
        description = "Subtle 50 ms glass note when a web page finishes loading"
    ),
    SIGN_IN_OK(
        fileName = "sign_in_ok",
        rawResId = R.raw.sign_in_ok,
        minIntervalMs = 200L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Sign-in & sync succeeded",
        description = "180 ms three-note major triad on Shiira account sign-in or sync"
    ),
    SIGN_IN_FAIL(
        fileName = "sign_in_fail",
        rawResId = R.raw.sign_in_fail,
        minIntervalMs = 200L,
        defaultHaptic = HapticPattern.ERROR,
        displayName = "Sign-in failed",
        description = "160 ms two-note minor fall when authentication fails"
    ),
    UPDATE_AVAILABLE(
        fileName = "update_available",
        rawResId = R.raw.update_available,
        minIntervalMs = 250L,
        defaultHaptic = HapticPattern.WARNING,
        displayName = "Update available",
        description = "Bright 150 ms informative cue when a new Shiira release is found"
    ),
    UPDATE_READY(
        fileName = "update_ready",
        rawResId = R.raw.update_ready,
        minIntervalMs = 250L,
        defaultHaptic = HapticPattern.SUCCESS,
        displayName = "Update ready to install",
        description = "Resolved 150 ms octave chime when the update APK is verified"
    ),
    PROMPT(
        fileName = "prompt",
        rawResId = R.raw.prompt,
        minIntervalMs = 160L,
        defaultHaptic = HapticPattern.LIGHT,
        displayName = "Permission & security prompt",
        description = "Neutral 70 ms attention note when a site asks for permissions"
    );

    fun isCategoryEnabled(settings: BrowserSettings): Boolean = when (this) {
        CLICK -> settings.soundClick
        SCROLL_PAGE, SCROLL_HORIZONTAL -> settings.soundScroll
        DIAL_TICK -> settings.soundDialTick
        TAB_OPEN, TAB_CLOSE -> settings.soundTabEvents
        BOOKMARK_ADD, BOOKMARK_REMOVE -> settings.soundBookmarkEvents
        DOWNLOAD_START, DOWNLOAD_END, DOWNLOAD_FAIL -> settings.soundDownloadEvents
        PULL_ARMED, PULL_REFRESH -> settings.soundPullRefresh
        PAGE_LOADED -> settings.soundPageLoaded
        SIGN_IN_OK, SIGN_IN_FAIL, UPDATE_AVAILABLE, UPDATE_READY, PROMPT -> settings.soundAccountUpdates
    }
}
