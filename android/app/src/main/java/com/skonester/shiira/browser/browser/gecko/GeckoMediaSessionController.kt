package com.skonester.shiira.browser.browser.gecko

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession as AndroidMediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.arc.MEDIA_SKIP_MS
import com.skonester.shiira.browser.arc.MediaCommand
import com.skonester.shiira.browser.arc.TabMedia
import com.skonester.shiira.browser.browser.MediaPlaybackForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.MediaSession as GeckoMediaSession

/**
 * Bridges Mozilla GeckoView's [GeckoMediaSession.Delegate] per tab to Android's native
 * [AndroidMediaSession], [MediaPlaybackForegroundService], and media notification controls
 * (Play, Pause, Previous, Next, Stop) with zero extra Gradle dependencies.
 */
object GeckoMediaSessionController {

    private const val TAG = "GeckoMediaSessionCtrl"
    private const val DEFAULT_TITLE = "Playing media"
    private const val DEFAULT_ARTIST = "Shiira"
    internal const val CHANNEL_ID = "shiira_gecko_media_playback"
    internal const val NOTIFICATION_ID = 4107

    private const val ACTION_PLAY = "com.skonester.shiira.browser.gecko.media.PLAY"
    private const val ACTION_PAUSE = "com.skonester.shiira.browser.gecko.media.PAUSE"
    private const val ACTION_PREV = "com.skonester.shiira.browser.gecko.media.PREV"
    private const val ACTION_NEXT = "com.skonester.shiira.browser.gecko.media.NEXT"
    private const val ACTION_STOP = "com.skonester.shiira.browser.gecko.media.STOP"

    private data class ActiveMediaState(
        val tabId: String,
        val geckoMediaSession: GeckoMediaSession,
        val title: String = DEFAULT_TITLE,
        val artist: String = DEFAULT_ARTIST,
        val artwork: Bitmap? = null,
        val isPlaying: Boolean = false,
        val positionMs: Long = 0L,
        val durationMs: Long = 0L,
        val playbackRate: Float = 1f,
        val features: Long = 0L,
        val updatedAt: Long = System.currentTimeMillis(),
        val positionAt: Long = 0L
    )

    /** Tells the sidebar's mini player about every change, whichever tab the notification shows. */
    private val sessionsByTab = object : LinkedHashMap<String, ActiveMediaState>() {
        override fun put(key: String, value: ActiveMediaState): ActiveMediaState? =
            super.put(key, value).also { publishMediaLocked() }

        override fun remove(key: String): ActiveMediaState? = super.remove(key).also { publishMediaLocked() }

        override fun clear() {
            super.clear()
            publishMediaLocked()
        }
    }

    private val _tabMedia = MutableStateFlow<List<TabMedia>>(emptyList())

    /** What each tab plays, for controls inside the app. */
    val tabMedia: StateFlow<List<TabMedia>> = _tabMedia.asStateFlow()

    private fun publishMediaLocked() {
        val now = SystemClock.elapsedRealtime()
        val before = _tabMedia.value.associateBy { it.tabId }
        _tabMedia.value = sessionsByTab.values.map { st ->
            TabMedia(
                tabId = st.tabId,
                title = st.title.takeIf { it != DEFAULT_TITLE },
                artist = st.artist.takeIf { it != DEFAULT_ARTIST },
                artwork = st.artwork,
                isPlaying = st.isPlaying,
                durationMs = st.durationMs,
                rate = st.playbackRate,
                positionMs = st.positionMs,
                reportedAt = st.positionAt
            ).after(before[st.tabId], now)
        }
    }

    /** Runs a mini player button for one tab. */
    fun control(tabId: String, command: MediaCommand) {
        val media = _tabMedia.value.firstOrNull { it.tabId == tabId } ?: return
        val session = synchronized(lock) { sessionsByTab[tabId]?.geckoMediaSession } ?: return
        when (command) {
            MediaCommand.PLAY_PAUSE -> runCatching { if (media.isPlaying) session.pause() else session.play() }
            MediaCommand.BACK, MediaCommand.FORWARD -> {
                val step = if (command == MediaCommand.BACK) -MEDIA_SKIP_MS else MEDIA_SKIP_MS
                seek(tabId, media.positionNow(SystemClock.elapsedRealtime()) + step)
            }
            MediaCommand.MUTE -> setMuted(tabId, tabId !in mutedTabs.value)
        }
    }

    /**
     * Tabs the user muted. The engine mutes the tab and not what it plays now, so this lasts until
     * they unmute it or the tab's session ends, also when the page stops playing or changes.
     */
    private val _mutedTabs = MutableStateFlow<Set<String>>(emptySet())
    val mutedTabs: StateFlow<Set<String>> = _mutedTabs.asStateFlow()

    /** Any media session of a muted tab can unmute it again. */
    private val muteHandles = HashMap<String, GeckoMediaSession>()

    fun setMuted(tabId: String, muted: Boolean) {
        synchronized(lock) {
            val session = sessionsByTab[tabId]?.geckoMediaSession ?: muteHandles[tabId] ?: return
            runCatching { session.muteAudio(muted) }.onSuccess {
                if (muted) muteHandles[tabId] = session else muteHandles.remove(tabId)
                _mutedTabs.value = muteHandles.keys.toSet()
            }
        }
    }

    /** The tab's session ended. A new one starts with sound. */
    fun forgetMute(tabId: String) {
        synchronized(lock) {
            if (muteHandles.remove(tabId) != null) _mutedTabs.value = muteHandles.keys.toSet()
        }
    }

    fun seek(tabId: String, positionMs: Long) {
        synchronized(lock) {
            val current = sessionsByTab[tabId] ?: return
            val target = positionMs.coerceIn(0L, current.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE)
            runCatching { current.geckoMediaSession.seekTo(target / 1000.0, false) }.onSuccess {
                sessionsByTab[tabId] = current.copy(positionMs = target, positionAt = SystemClock.elapsedRealtime())
            }
        }
    }

    fun pause(tabId: String) {
        val session = synchronized(lock) { sessionsByTab[tabId]?.geckoMediaSession } ?: return
        runCatching { session.pause() }
    }

    @Volatile
    private var activeTabId: String? = null

    @Volatile
    private var androidMediaSession: AndroidMediaSession? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var receiverRegistered: Boolean = false

    private val lock = Any()

    private fun currentActiveLocked(): ActiveMediaState? {
        val currentId = activeTabId
        if (currentId != null) {
            sessionsByTab[currentId]?.let { return it }
        }
        val fallback = sessionsByTab.values
            .sortedByDescending { (if (it.isPlaying) 1_000_000_000_000L else 0L) + it.updatedAt }
            .firstOrNull()
        activeTabId = fallback?.tabId
        return fallback
    }

    private val controlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val st = synchronized(lock) { currentActiveLocked() } ?: return
            val media = st.geckoMediaSession
            when (intent?.action) {
                ACTION_PLAY -> runCatching { media.play() }
                ACTION_PAUSE -> runCatching { media.pause() }
                ACTION_PREV -> runCatching { media.previousTrack() }
                ACTION_NEXT -> runCatching { media.nextTrack() }
                ACTION_STOP -> {
                    runCatching { media.stop() }
                    clearIfMatches(st.tabId)
                }
            }
        }
    }

    private fun capNotificationBitmap(bitmap: Bitmap): Bitmap? {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val maxEdge = maxOf(bitmap.width, bitmap.height)
        if (maxEdge <= 256) return bitmap
        val scale = 256f / maxEdge.toFloat()
        return runCatching {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        }.getOrNull()
    }

    fun createDelegate(context: Context, tabId: String): GeckoMediaSession.Delegate {
        val appCtx = context.applicationContext
        appContext = appCtx
        return object : GeckoMediaSession.Delegate {

            override fun onActivated(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    val existing = sessionsByTab[tabId]
                    val next = if (existing != null) {
                        existing.copy(
                            geckoMediaSession = mediaSession,
                            updatedAt = System.currentTimeMillis()
                        )
                    } else {
                        ActiveMediaState(
                            tabId = tabId,
                            geckoMediaSession = mediaSession,
                            isPlaying = true
                        )
                    }
                    sessionsByTab[tabId] = next
                    val currentActive = activeTabId?.let { sessionsByTab[it] }
                    if (currentActive == null || !currentActive.isPlaying || currentActive.tabId == tabId) {
                        activeTabId = tabId
                    }
                    ensureSessionAndReceiver(appCtx)
                    syncAndroidSessionAndNotificationLocked()
                }
            }

            override fun onDeactivated(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    removeTabMediaLocked(tabId, mediaSession)
                }
            }

            override fun onMetadata(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                meta: GeckoMediaSession.Metadata
            ) {
                synchronized(lock) {
                    val current = sessionsByTab[tabId]
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    val nextTitle = meta.title?.takeIf { it.isNotBlank() } ?: current.title
                    val nextArtist = meta.artist?.takeIf { it.isNotBlank() }
                        ?: meta.album?.takeIf { it.isNotBlank() }
                        ?: current.artist
                    sessionsByTab[tabId] = current.copy(
                        geckoMediaSession = mediaSession,
                        title = nextTitle,
                        artist = nextArtist,
                        updatedAt = System.currentTimeMillis()
                    )
                    val currentActive = activeTabId?.let { sessionsByTab[it] }
                    if (currentActive == null) {
                        activeTabId = tabId
                    }
                    ensureSessionAndReceiver(appCtx)
                    if (activeTabId == tabId) {
                        syncAndroidSessionAndNotificationLocked()
                    }
                }

                runCatching {
                    meta.artwork?.getBitmap(192)?.accept(
                        { bmp ->
                            val safeBmp = bmp?.let { capNotificationBitmap(it) } ?: return@accept
                            synchronized(lock) {
                                val st = sessionsByTab[tabId] ?: return@synchronized
                                sessionsByTab[tabId] = st.copy(artwork = safeBmp)
                                if (activeTabId == tabId) {
                                    syncAndroidSessionAndNotificationLocked()
                                }
                            }
                        },
                        { _ -> }
                    )
                }
            }

            override fun onFeatures(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                features: Long
            ) {
                synchronized(lock) {
                    val current = sessionsByTab[tabId]
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    sessionsByTab[tabId] = current.copy(
                        geckoMediaSession = mediaSession,
                        features = features
                    )
                    if (activeTabId == tabId) {
                        syncAndroidSessionAndNotificationLocked()
                    }
                }
            }

            override fun onPlay(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    val current = sessionsByTab[tabId]
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    sessionsByTab[tabId] = current.copy(
                        geckoMediaSession = mediaSession,
                        isPlaying = true,
                        updatedAt = System.currentTimeMillis()
                    )
                    activeTabId = tabId
                    ensureSessionAndReceiver(appCtx)
                    syncAndroidSessionAndNotificationLocked()
                }
            }

            override fun onPause(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    val current = sessionsByTab[tabId] ?: return
                    sessionsByTab[tabId] = current.copy(
                        geckoMediaSession = mediaSession,
                        isPlaying = false,
                        updatedAt = System.currentTimeMillis()
                    )
                    if (activeTabId == tabId) {
                        val otherPlaying = sessionsByTab.values.firstOrNull { it.tabId != tabId && it.isPlaying }
                        if (otherPlaying != null) {
                            activeTabId = otherPlaying.tabId
                        }
                    }
                    syncAndroidSessionAndNotificationLocked()
                }
            }

            override fun onStop(session: GeckoSession, mediaSession: GeckoMediaSession) {
                synchronized(lock) {
                    removeTabMediaLocked(tabId, mediaSession)
                }
            }

            override fun onPositionState(
                session: GeckoSession,
                mediaSession: GeckoMediaSession,
                state: GeckoMediaSession.PositionState
            ) {
                synchronized(lock) {
                    val current = sessionsByTab[tabId]
                        ?: ActiveMediaState(tabId = tabId, geckoMediaSession = mediaSession)
                    val durationMs = if (state.duration.isFinite() && state.duration > 0.0) {
                        (state.duration * 1000.0).toLong()
                    } else {
                        current.durationMs
                    }
                    val positionMs = if (state.position.isFinite() && state.position >= 0.0) {
                        (state.position * 1000.0).toLong()
                    } else {
                        current.positionMs
                    }
                    val rate = if (state.playbackRate.isFinite() && state.playbackRate > 0.0) {
                        state.playbackRate.toFloat()
                    } else {
                        1f
                    }
                    sessionsByTab[tabId] = current.copy(
                        durationMs = durationMs,
                        positionMs = positionMs,
                        playbackRate = rate,
                        positionAt = SystemClock.elapsedRealtime()
                    )
                    if (activeTabId == tabId) {
                        syncAndroidSessionAndNotificationLocked()
                    }
                }
            }
        }
    }

    fun isTabPlaying(tabId: String): Boolean = synchronized(lock) {
        sessionsByTab[tabId]?.isPlaying == true
    }

    fun hasActivePlayingMedia(): Boolean = synchronized(lock) {
        sessionsByTab.values.any { it.isPlaying }
    }

    fun hasAnyActiveMediaSession(): Boolean = synchronized(lock) {
        sessionsByTab.isNotEmpty()
    }

    fun pausePlayingSessionsOnBackground() {
        val toPause = synchronized(lock) {
            sessionsByTab.values.filter { it.isPlaying }.toList()
        }
        toPause.forEach { st ->
            runCatching { st.geckoMediaSession.pause() }
        }
        appContext?.let {
            MediaPlaybackForegroundService.syncPlaybackState(
                context = it,
                isPlaying = false,
                hasActiveSession = false
            )
        }
    }

    fun buildNotificationForService(ctx: Context): Notification? = synchronized(lock) {
        val st = currentActiveLocked() ?: return null
        val session = androidMediaSession ?: return null
        buildMediaNotification(ctx, session, st)
    }

    fun clearIfMatches(tabId: String?) {
        if (tabId == null) return
        synchronized(lock) {
            removeTabMediaLocked(tabId, targetSession = null)
        }
    }

    fun clearAll() {
        synchronized(lock) {
            clearLocked()
        }
    }

    private fun removeTabMediaLocked(tabId: String, targetSession: GeckoMediaSession?) {
        val existing = sessionsByTab[tabId] ?: return
        if (targetSession != null && existing.geckoMediaSession !== targetSession) {
            return
        }
        sessionsByTab.remove(tabId)
        if (sessionsByTab.isEmpty()) {
            clearLocked()
            return
        }
        if (activeTabId == tabId) {
            val next = sessionsByTab.values
                .sortedByDescending { (if (it.isPlaying) 1_000_000_000_000L else 0L) + it.updatedAt }
                .firstOrNull()
            activeTabId = next?.tabId
        }
        syncAndroidSessionAndNotificationLocked()
    }

    private fun clearLocked() {
        sessionsByTab.clear()
        activeTabId = null
        runCatching {
            androidMediaSession?.isActive = false
            androidMediaSession?.release()
            androidMediaSession = null
        }
        appContext?.let { ctx ->
            MediaPlaybackForegroundService.syncPlaybackState(
                context = ctx,
                isPlaying = false,
                hasActiveSession = false
            )
            runCatching {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_ID)
            }
            if (receiverRegistered) {
                runCatching { ctx.unregisterReceiver(controlReceiver) }
                receiverRegistered = false
            }
        }
    }

    private fun ensureSessionAndReceiver(ctx: Context) {
        if (!receiverRegistered) {
            runCatching {
                val filter = IntentFilter().apply {
                    addAction(ACTION_PLAY)
                    addAction(ACTION_PAUSE)
                    addAction(ACTION_PREV)
                    addAction(ACTION_NEXT)
                    addAction(ACTION_STOP)
                }
                ContextCompat.registerReceiver(
                    ctx,
                    controlReceiver,
                    filter,
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
            }.onFailure { t ->
                Log.w(TAG, "Failed to register Gecko media control receiver", t)
            }
        }

        if (androidMediaSession == null) {
            runCatching {
                val session = AndroidMediaSession(ctx, "ShiiraGeckoMedia").apply {
                    setCallback(object : AndroidMediaSession.Callback() {
                        override fun onPlay() {
                            val media = synchronized(lock) { currentActiveLocked()?.geckoMediaSession } ?: return
                            runCatching { media.play() }
                        }

                        override fun onPause() {
                            val media = synchronized(lock) { currentActiveLocked()?.geckoMediaSession } ?: return
                            runCatching { media.pause() }
                        }

                        override fun onStop() {
                            val st = synchronized(lock) { currentActiveLocked() }
                            runCatching { st?.geckoMediaSession?.stop() }
                            if (st != null) {
                                clearIfMatches(st.tabId)
                            } else {
                                clearAll()
                            }
                        }

                        override fun onSkipToNext() {
                            val media = synchronized(lock) { currentActiveLocked()?.geckoMediaSession } ?: return
                            runCatching { media.nextTrack() }
                        }

                        override fun onSkipToPrevious() {
                            val media = synchronized(lock) { currentActiveLocked()?.geckoMediaSession } ?: return
                            runCatching { media.previousTrack() }
                        }

                        override fun onSeekTo(pos: Long) {
                            val media = synchronized(lock) { currentActiveLocked()?.geckoMediaSession } ?: return
                            runCatching { media.seekTo(pos / 1000.0, false) }
                        }
                    })
                    isActive = true
                }
                androidMediaSession = session
            }.onFailure { t ->
                Log.w(TAG, "Failed to create Android MediaSession", t)
            }
        }
    }

    private fun syncAndroidSessionAndNotificationLocked() {
        val ctx = appContext ?: return
        val st = currentActiveLocked()
        if (st == null) {
            clearLocked()
            return
        }
        val session = androidMediaSession ?: return

        runCatching {
            val metaBuilder = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, st.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, st.artist)
            if (st.durationMs > 0L) {
                metaBuilder.putLong(MediaMetadata.METADATA_KEY_DURATION, st.durationMs)
            }
            if (st.artwork != null && !st.artwork.isRecycled) {
                metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, st.artwork)
            }
            session.setMetadata(metaBuilder.build())

            var actions = PlaybackState.ACTION_PLAY or
                PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_STOP
            if ((st.features and GeckoMediaSession.Feature.PREVIOUS_TRACK) != 0L) {
                actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
            }
            if ((st.features and GeckoMediaSession.Feature.NEXT_TRACK) != 0L) {
                actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
            }
            if ((st.features and GeckoMediaSession.Feature.SEEK_TO) != 0L) {
                actions = actions or PlaybackState.ACTION_SEEK_TO
            }

            val playbackState = PlaybackState.Builder()
                .setActions(actions)
                .setState(
                    if (st.isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    st.positionMs,
                    if (st.isPlaying) st.playbackRate else 0f
                )
                .build()
            session.setPlaybackState(playbackState)
            session.isActive = true

            val notification = buildMediaNotification(ctx, session, st)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.notify(NOTIFICATION_ID, notification) }
            val anyPlaying = sessionsByTab.values.any { it.isPlaying }
            val hasSession = sessionsByTab.isNotEmpty()
            MediaPlaybackForegroundService.syncPlaybackState(
                context = ctx,
                isPlaying = anyPlaying,
                hasActiveSession = hasSession
            )
        }.onFailure { t ->
            Log.w(TAG, "Failed updating media session/notification", t)
        }
    }

    private fun buildMediaNotification(
        ctx: Context,
        session: AndroidMediaSession,
        st: ActiveMediaState
    ): Notification {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Media playback controls",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Play and pause controls for audio and video playing in GeckoView tabs"
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }

        val contentIntent = PendingIntent.getActivity(
            ctx,
            0,
            Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }

        builder
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle(st.title)
            .setContentText(st.artist)
            .setContentIntent(contentIntent)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(st.isPlaying)

        if (st.artwork != null && !st.artwork.isRecycled) {
            builder.setLargeIcon(st.artwork)
        }

        val compactIndices = mutableListOf<Int>()
        var actionIndex = 0

        if ((st.features and GeckoMediaSession.Feature.PREVIOUS_TRACK) != 0L) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_previous,
                    "Previous",
                    actionPendingIntent(ctx, ACTION_PREV, 1)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        val playPauseAction = if (st.isPlaying) {
            Notification.Action.Builder(
                android.R.drawable.ic_media_pause,
                "Pause",
                actionPendingIntent(ctx, ACTION_PAUSE, 2)
            ).build()
        } else {
            Notification.Action.Builder(
                android.R.drawable.ic_media_play,
                "Play",
                actionPendingIntent(ctx, ACTION_PLAY, 2)
            ).build()
        }
        builder.addAction(playPauseAction)
        compactIndices.add(actionIndex++)

        if ((st.features and GeckoMediaSession.Feature.NEXT_TRACK) != 0L) {
            builder.addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_next,
                    "Next",
                    actionPendingIntent(ctx, ACTION_NEXT, 3)
                ).build()
            )
            compactIndices.add(actionIndex++)
        }

        builder.addAction(
            Notification.Action.Builder(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Stop",
                actionPendingIntent(ctx, ACTION_STOP, 4)
            ).build()
        )
        if (compactIndices.size < 3) {
            compactIndices.add(actionIndex)
        }

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(session.sessionToken)
            .setShowActionsInCompactView(*compactIndices.take(3).toIntArray())
        builder.setStyle(mediaStyle)
        return builder.build()
    }

    private fun actionPendingIntent(ctx: Context, action: String, requestCode: Int): PendingIntent {
        val intent = Intent(action).apply {
            setPackage(ctx.packageName)
        }
        return PendingIntent.getBroadcast(
            ctx,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
