package com.skonester.shiira.browser.arc

import android.graphics.Bitmap
import com.skonester.shiira.browser.data.BrowserTab

/*
 * The sidebar's mini player, after the desktop's mini-player.js: controls for tabs that play
 * something while another page is on screen. The media notification stays as it was.
 */

const val MEDIA_SKIP_MS = 10_000L

/** What a tab plays. Times that end in "At" come from the clock that also runs while the device sleeps. */
data class TabMedia(
    val tabId: String,
    /** Null when the page names nothing. */
    val title: String? = null,
    val artist: String? = null,
    val artwork: Bitmap? = null,
    val isPlaying: Boolean = false,
    /** 0 for a live stream, or while it is not known. */
    val durationMs: Long = 0L,
    val rate: Float = 1f,
    /** Where playback was at [positionAt]. */
    val positionMs: Long = 0L,
    val positionAt: Long = 0L,
    /** When the page last reported a position. */
    val reportedAt: Long = 0L,
    /** When it last started to play. A dismissed player returns when this changes. */
    val startedAt: Long = 0L
) {
    val canSeek: Boolean get() = durationMs > 0L

    fun positionNow(now: Long): Long {
        val moved = if (isPlaying) ((now - positionAt).coerceAtLeast(0L) * rate).toLong() else 0L
        val position = (positionMs + moved).coerceAtLeast(0L)
        return if (canSeek) position.coerceAtMost(durationMs) else position
    }

    /**
     * Continues from [previous]. Pages report a position now and then, not all the time, so when
     * playback only starts or stops, the position is worked out from the last report.
     */
    fun after(previous: TabMedia?, now: Long): TabMedia {
        val starting = isPlaying && previous?.isPlaying != true
        val next = copy(startedAt = if (starting) now else previous?.startedAt ?: 0L)
        return when {
            previous == null || reportedAt != previous.reportedAt -> next.copy(positionAt = now)
            isPlaying != previous.isPlaying -> next.copy(positionMs = previous.positionNow(now), positionAt = now)
            else -> next.copy(positionMs = previous.positionMs, positionAt = previous.positionAt)
        }
    }
}

enum class MediaCommand { PLAY_PAUSE, BACK, FORWARD, MUTE }

/** The players to show: newest first, never for a page that is on screen or a private tab. */
fun miniPlayers(
    media: List<TabMedia>,
    tabs: List<BrowserTab>,
    onScreen: Set<String>,
    dismissed: Map<String, Long>,
    limit: Int = 2
): List<TabMedia> {
    val shown = tabs.filter { !it.isIncognito && it.id !in onScreen }.mapTo(HashSet()) { it.id }
    return media
        .filter { it.tabId in shown && it.startedAt > 0L && dismissed[it.tabId] != it.startedAt }
        .sortedWith(compareByDescending<TabMedia> { it.isPlaying }.thenByDescending { it.startedAt })
        .take(limit)
}

/** 1:05, or 1:02:09 from an hour on. */
fun mediaTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000
    val hours = seconds / 3600
    val rest = "%02d".format(java.util.Locale.ROOT, seconds % 60)
    return if (hours > 0) "$hours:${"%02d".format(java.util.Locale.ROOT, seconds / 60 % 60)}:$rest" else "${seconds / 60}:$rest"
}
