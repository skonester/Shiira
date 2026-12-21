package com.skonester.shiira.browser.ui.components

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.MediaPlayer
import android.net.Uri
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.gecko.EngineCookieSyncBridge
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry
import com.skonester.shiira.browser.feedback.ShiiraFeedback
import com.skonester.shiira.browser.ui.screens.settings.ShiiraTokens
import com.skonester.shiira.browser.ui.theme.LocalIsDarkBrowserTheme
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * State describing a video stream detected in a tab or opened in the Shiira Native Video Player.
 */
data class DetectedWebVideo(
    val tabId: String,
    val videoUrl: String,
    val title: String
) {
    val isDirectStream: Boolean
        get() = videoUrl.startsWith("http://", ignoreCase = true) ||
            videoUrl.startsWith("https://", ignoreCase = true)
}

private val PLAYBACK_SPEEDS = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)

/**
 * Floating pill badge shown at the bottom-end of a web page when an HTML5 `<video>` element is
 * detected, allowing one-tap launch into the Shiira Native Video Player.
 */
@Composable
fun FloatingNativeVideoPill(
    video: DetectedWebVideo,
    onOpenNativePlayer: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkBrowserTheme.current
    val pastel = ShiiraPastelPalette.Purple
    val pillBg = if (isDark) ShiiraTokens.DarkContainerHigh.copy(alpha = 0.96f) else ShiiraTokens.LightContainer.copy(alpha = 0.96f)
    val pillBorder = if (isDark) pastel.container.copy(alpha = 0.35f) else pastel.onContainer.copy(alpha = 0.18f)
    val badgeBg = if (isDark) ShiiraTokens.DarkPrimary else ShiiraTokens.LightPrimary
    val badgeFg = if (isDark) ShiiraTokens.DarkOnPrimary else ShiiraTokens.LightOnPrimary

    Surface(
        shape = ShiiraTokens.FullShape,
        color = pillBg,
        shadowElevation = 10.dp,
        modifier = modifier
            .border(1.dp, pillBorder, ShiiraTokens.FullShape)
            .testTag("native_video_floating_pill")
    ) {
        Row(
            modifier = Modifier
                .clickable {
                    ShiiraFeedback.click()
                    onOpenNativePlayer()
                }
                .padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.SmartDisplay,
                    contentDescription = null,
                    tint = badgeFg,
                    modifier = Modifier.size(17.dp)
                )
            }
            Text(
                text = stringResource(R.string.native_video_play_pill),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDark) Color.White else Color(0xFF1A1822)
            )
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .clickable {
                        ShiiraFeedback.click()
                        onDismiss()
                    }
                    .testTag("native_video_pill_dismiss"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.cd_native_video_close),
                    tint = if (isDark) Color.White.copy(alpha = 0.7f) else Color.Black.copy(alpha = 0.6f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

/**
 * Full-featured Shiira Native Video Player overlay.
 *
 * Supports two playback modes seamlessly:
 * 1. Direct Media Stream (`http(s)://...mp4/m3u8/webm`): uses Android's hardware-accelerated
 *    `VideoView` / `MediaPlayer` with the active GeckoView User-Agent header.
 * 2. In-Page HTML5 / MSE DOM Video (`shiira://dom-video`): synchronizes Play/Pause, +/-10s seek,
 *    scrub bar, playback speed (0.5x–2.0x), mute toggle, and screen rotation with the underlying
 *    `<video>` element in the active GeckoView session.
 */
@Composable
fun NativeVideoPlayerOverlay(
    title: String,
    directVideoUrl: String?,
    activeTabId: String = "",
    userAgent: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val useDirectVideoView = !directVideoUrl.isNullOrBlank() &&
        (directVideoUrl.startsWith("http://", ignoreCase = true) ||
            directVideoUrl.startsWith("https://", ignoreCase = true))

    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(useDirectVideoView) }
    var isMuted by remember { mutableStateOf(false) }
    var speedIndex by remember { mutableIntStateOf(1) } // 1.0x default
    var currentPosMs by remember { mutableIntStateOf(0) }
    var durationMs by remember { mutableIntStateOf(0) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var isLandscapeLocked by remember { mutableStateOf(false) }

    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }
    var mediaPlayerRef by remember { mutableStateOf<MediaPlayer?>(null) }
    var isMediaPrepared by remember { mutableStateOf(false) }
    var hasPlaybackError by remember { mutableStateOf(false) }

    val playbackSpeed = PLAYBACK_SPEEDS[speedIndex]
    val bridgeScope = rememberCoroutineScope()
    val managedSession = remember(activeTabId) { GeckoSessionRegistry.getManaged(activeTabId) }
    val activeTabIncognito = managedSession?.isIncognito ?: false
    val activePageUrlFlow = remember(managedSession) { managedSession?._url ?: MutableStateFlow("") }
    val activePageUrl by activePageUrlFlow.collectAsStateWithLifecycle()

    fun touchControls() {
        controlsVisible = true
        lastInteractionTick++
    }

    // Auto-hide controls after 4 seconds of inactivity while playing
    LaunchedEffect(controlsVisible, lastInteractionTick, isPlaying, isScrubbing) {
        if (controlsVisible && isPlaying && !isScrubbing) {
            delay(4_000L)
            controlsVisible = false
        }
    }

    // Fallback DOM helper when direct EngineCookieSyncBridge port is unavailable
    fun runGeckoVideoScript(scriptBody: String) {
        if (activeTabId.isBlank()) return
        runCatching {
            GeckoSessionRegistry
                .getSession(activeTabId)
                ?.loadUri("javascript:$scriptBody")
        }
    }

    fun applyDomVideoState(state: EngineCookieSyncBridge.DomVideoState) {
        if (!state.found) return
        isPlaying = !state.paused
        isMuted = state.muted
        if (state.durationMs > 0L) {
            durationMs = state.durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        if (!isScrubbing) {
            currentPosMs = state.currentTimeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        }
        val matchedSpeedIdx = PLAYBACK_SPEEDS.indexOfFirst { abs(it - state.playbackRate) < 0.05f }
        if (matchedSpeedIdx >= 0) {
            speedIndex = matchedSpeedIdx
        }
    }

    DisposableEffect(useDirectVideoView, activeTabId) {
        if (useDirectVideoView) {
            if (EngineCookieSyncBridge.isPortConnected) {
                bridgeScope.launch {
                    EngineCookieSyncBridge.controlDomVideo(
                        tabId = activeTabId,
                        targetUrl = activePageUrl,
                        isIncognito = activeTabIncognito,
                        command = "pause"
                    )
                }
            } else {
                runGeckoVideoScript("(function(){var v=document.querySelector('video');if(v&&!v.paused){v.pause();}})();")
            }
        }
        onDispose {
            isMediaPrepared = false
            val vv = videoViewRef
            videoViewRef = null
            mediaPlayerRef = null
            runCatching {
                vv?.stopPlayback()
            }
            if (isLandscapeLocked) {
                runCatching {
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
        }
    }

    // Poll real VideoView or live DOM <video> state via EngineCookieSyncBridge
    LaunchedEffect(useDirectVideoView, videoViewRef, activeTabId, activePageUrl, activeTabIncognito) {
        while (isActive) {
            if (useDirectVideoView) {
                val vv = videoViewRef
                if (vv != null) {
                    runCatching {
                        isPlaying = vv.isPlaying
                        val dur = vv.duration
                        val pos = vv.currentPosition
                        if (dur > 0) durationMs = dur
                        if (!isScrubbing && pos >= 0) currentPosMs = pos
                    }
                }
                delay(280L)
            } else {
                val domState = EngineCookieSyncBridge.queryDomVideoState(
                    tabId = activeTabId,
                    targetUrl = activePageUrl,
                    isIncognito = activeTabIncognito
                )
                if (domState != null && domState.found) {
                    applyDomVideoState(domState)
                }
                delay(350L)
            }
        }
    }

    fun sendDomCommand(
        command: String,
        deltaMs: Long = 0L,
        positionMs: Long = 0L,
        muted: Boolean = isMuted,
        speed: Float = playbackSpeed,
        fallbackJs: String
    ) {
        bridgeScope.launch {
            val res = EngineCookieSyncBridge.controlDomVideo(
                tabId = activeTabId,
                targetUrl = activePageUrl,
                isIncognito = activeTabIncognito,
                command = command,
                deltaMs = deltaMs,
                positionMs = positionMs,
                muted = muted,
                speed = speed
            )
            if (res != null && res.found) {
                applyDomVideoState(res)
            } else {
                runGeckoVideoScript(fallbackJs)
            }
        }
    }

    fun togglePlayPause() {
        ShiiraFeedback.click()
        touchControls()
        if (useDirectVideoView) {
            val vv = videoViewRef ?: return
            runCatching {
                if (vv.isPlaying) {
                    vv.pause()
                    isPlaying = false
                } else {
                    vv.start()
                    isPlaying = true
                }
            }
        } else {
            val nextPlay = !isPlaying
            isPlaying = nextPlay
            sendDomCommand(
                command = if (nextPlay) "play" else "pause",
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){if($nextPlay)v.play();else v.pause();}})();"
            )
        }
    }

    fun seekByMs(deltaMs: Int) {
        ShiiraFeedback.click()
        touchControls()
        if (useDirectVideoView) {
            val vv = videoViewRef ?: return
            runCatching {
                val target = (vv.currentPosition + deltaMs).coerceIn(0, durationMs.coerceAtLeast(1))
                vv.seekTo(target)
                currentPosMs = target
            }
        } else {
            val deltaSec = deltaMs / 1000.0
            currentPosMs = (currentPosMs + deltaMs).coerceIn(0, durationMs.coerceAtLeast(currentPosMs + deltaMs))
            sendDomCommand(
                command = "seekBy",
                deltaMs = deltaMs.toLong(),
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=Math.max(0,(v.currentTime||0)+($deltaSec));}})();"
            )
        }
    }

    fun seekToFraction(fraction: Float) {
        if (durationMs <= 0) return
        val targetMs = (fraction.coerceIn(0f, 1f) * durationMs).toInt()
        currentPosMs = targetMs
        if (useDirectVideoView) {
            runCatching { videoViewRef?.seekTo(targetMs) }
        } else {
            val targetSec = targetMs / 1000.0
            sendDomCommand(
                command = "seekTo",
                positionMs = targetMs.toLong(),
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.currentTime=$targetSec;}})();"
            )
        }
    }

    fun toggleMute() {
        ShiiraFeedback.click()
        touchControls()
        val nextMuted = !isMuted
        isMuted = nextMuted
        if (useDirectVideoView) {
            runCatching {
                val vol = if (nextMuted) 0f else 1f
                if (isMediaPrepared && !hasPlaybackError) {
                    mediaPlayerRef?.setVolume(vol, vol)
                }
            }
        } else {
            sendDomCommand(
                command = "setMuted",
                muted = nextMuted,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.muted=$nextMuted;}})();"
            )
        }
    }

    fun cyclePlaybackSpeed() {
        ShiiraFeedback.selection()
        touchControls()
        speedIndex = (speedIndex + 1) % PLAYBACK_SPEEDS.size
        val nextSpeed = PLAYBACK_SPEEDS[speedIndex]
        if (useDirectVideoView) {
            runCatching {
                val mp = mediaPlayerRef
                val vv = videoViewRef
                if (mp != null && isMediaPrepared && !hasPlaybackError && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                    val wasPlaying = runCatching { vv?.isPlaying == true }.getOrDefault(isPlaying)
                    mp.playbackParams = mp.playbackParams.setSpeed(nextSpeed)
                    if (!wasPlaying) {
                        runCatching { mp.pause() }
                        isPlaying = false
                    }
                }
            }
        } else {
            sendDomCommand(
                command = "setSpeed",
                speed = nextSpeed,
                fallbackJs = "(function(){var v=document.querySelector('video.html5-main-video')||document.querySelector('video');if(v){v.playbackRate=$nextSpeed;}})();"
            )
        }
    }

    fun toggleOrientation() {
        ShiiraFeedback.click()
        touchControls()
        val nextLandscape = !isLandscapeLocked
        isLandscapeLocked = nextLandscape
        runCatching {
            activity?.requestedOrientation = if (nextLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    BackHandler { onClose() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                controlsVisible = !controlsVisible
                if (controlsVisible) lastInteractionTick++
            }
            .testTag("native_video_player_overlay")
    ) {
        if (useDirectVideoView) {
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        val vv = VideoView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                Gravity.CENTER
                            )
                            val headers = mutableMapOf<String, String>()
                            if (userAgent.isNotBlank()) headers["User-Agent"] = userAgent
                            runCatching {
                                setVideoURI(Uri.parse(directVideoUrl), headers)
                            }.onFailure {
                                runCatching { setVideoURI(Uri.parse(directVideoUrl)) }
                            }
                            setOnPreparedListener { mp ->
                                mediaPlayerRef = mp
                                isMediaPrepared = true
                                hasPlaybackError = false
                                isBuffering = false
                                durationMs = mp.duration.coerceAtLeast(0)
                                mp.isLooping = false
                                val vol = if (isMuted) 0f else 1f
                                runCatching { mp.setVolume(vol, vol) }
                                if (playbackSpeed != 1.0f) {
                                    runCatching { mp.playbackParams = mp.playbackParams.setSpeed(playbackSpeed) }
                                }
                                start()
                                isPlaying = true
                            }
                            setOnInfoListener { _, what, _ ->
                                when (what) {
                                    MediaPlayer.MEDIA_INFO_BUFFERING_START -> isBuffering = true
                                    MediaPlayer.MEDIA_INFO_BUFFERING_END,
                                    MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START -> isBuffering = false
                                }
                                false
                            }
                            setOnCompletionListener {
                                isPlaying = false
                                controlsVisible = true
                            }
                            setOnErrorListener { _, _, _ ->
                                isBuffering = false
                                isPlaying = false
                                isMediaPrepared = false
                                hasPlaybackError = true
                                true
                            }
                        }
                        videoViewRef = vv
                        addView(vv)
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isBuffering) {
            CircularProgressIndicator(
                color = ShiiraTokens.DarkPrimary,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center)
            )
        }

        val inPipMode = activity?.isInPictureInPictureMode == true

        AnimatedVisibility(
            visible = controlsVisible && !inPipMode,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(220)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.22f),
                                Color.Black.copy(alpha = 0.84f)
                            )
                        )
                    )
            ) {
                // Top Bar: Title, Speed Pill, PiP, Mute, Orientation & Close
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ShiiraTokens.DarkPrimary.copy(alpha = 0.24f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SmartDisplay,
                                contentDescription = null,
                                tint = ShiiraTokens.DarkPrimary,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title.ifBlank { stringResource(R.string.native_video_player_title) },
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.native_video_player_title),
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.5.sp,
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = ShiiraTokens.FullShape,
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier
                                .clip(ShiiraTokens.FullShape)
                                .clickable { cyclePlaybackSpeed() }
                                .testTag("native_video_speed_button")
                        ) {
                            Text(
                                text = "${playbackSpeed}x",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O && activity != null) {
                            IconButton(
                                onClick = {
                                    ShiiraFeedback.click()
                                    runCatching {
                                        val params = android.app.PictureInPictureParams.Builder()
                                            .setAspectRatio(android.util.Rational(16, 9))
                                            .build()
                                        activity.enterPictureInPictureMode(params)
                                    }
                                },
                                modifier = Modifier.testTag("native_video_pip_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.OpenInNew,
                                    contentDescription = "Picture-in-Picture",
                                    tint = Color.White
                                )
                            }
                        }

                        IconButton(
                            onClick = { toggleMute() },
                            modifier = Modifier.testTag("native_video_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = stringResource(R.string.cd_native_video_mute),
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = { toggleOrientation() },
                            modifier = Modifier.testTag("native_video_rotate_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ScreenRotation,
                                contentDescription = stringResource(R.string.cd_native_video_rotate),
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = {
                                ShiiraFeedback.click()
                                onClose()
                            },
                            modifier = Modifier.testTag("native_video_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cd_native_video_close),
                                tint = Color.White
                            )
                        }
                    }
                }

                // Center Transport Controls: -10s, Play/Pause, +10s
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable { seekByMs(-10_000) }
                            .testTag("native_video_rewind_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Replay10,
                                contentDescription = stringResource(R.string.cd_native_video_rewind),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ShiiraTokens.DarkPrimary,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .clickable { togglePlayPause() }
                            .testTag("native_video_play_pause_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = stringResource(R.string.cd_native_video_play_pause),
                                tint = ShiiraTokens.DarkOnPrimary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .clickable { seekByMs(10_000) }
                            .testTag("native_video_forward_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Forward10,
                                contentDescription = stringResource(R.string.cd_native_video_forward),
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }

                // Bottom Scrub Bar & Timestamps
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val sliderVal = if (isScrubbing) {
                        scrubFraction
                    } else if (durationMs > 0) {
                        (currentPosMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    Slider(
                        value = sliderVal,
                        onValueChange = { frac ->
                            isScrubbing = true
                            scrubFraction = frac
                            touchControls()
                        },
                        onValueChangeFinished = {
                            seekToFraction(scrubFraction)
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = ShiiraTokens.DarkPrimary,
                            activeTrackColor = ShiiraTokens.DarkPrimary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .testTag("native_video_seek_slider")
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val displayPos = if (isScrubbing && durationMs > 0) {
                            (scrubFraction * durationMs).toInt()
                        } else {
                            currentPosMs
                        }
                        Text(
                            text = formatVideoDurationMs(displayPos),
                            color = Color.White.copy(alpha = 0.88f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = formatVideoDurationMs(durationMs),
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

internal fun formatVideoDurationMs(ms: Int): String {
    if (ms <= 0) return "0:00"
    val totalSeconds = ms / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}
