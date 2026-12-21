package com.skonester.shiira.browser.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import com.skonester.shiira.browser.data.BrowserSettings
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Zero-latency SoundPool engine modelled after Orion Store (`reference/orion/Sounds.kt`)
 * and `starter/ShiiraSounds.kt`.
 */
object ShiiraSounds {

    internal val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    private val loader = Executors.newSingleThreadExecutor { r ->
        Thread(r, "shiira-sfx-load").apply { isDaemon = true }
    }
    private val player = Executors.newSingleThreadExecutor { r ->
        Thread(r, "shiira-sfx-play").apply {
            isDaemon = true
            priority = Thread.MAX_PRIORITY
        }
    }

    private val lastPlayedAt = AtomicLongArray(SoundEvent.entries.size)
    private val sampleIds = IntArray(SoundEvent.entries.size) { -1 }
    private val ready = ConcurrentHashMap.newKeySet<Int>()

    @Volatile private var pool: SoundPool? = null
    @Volatile private var initialised = false
    @Volatile private var clickSuppressUntil = 0L
    @Volatile private var activeClickStream = 0
    @Volatile private var appContext: Context? = null
    @Volatile var isAppInForeground: Boolean = true

    /** Pure throttle check so unit tests can verify window logic deterministically. */
    fun shouldAllowPlay(lastAtMs: Long, nowMs: Long, minIntervalMs: Long): Boolean {
        if (lastAtMs <= 0L) return true
        return nowMs - lastAtMs >= minIntervalMs
    }

    /** Pure distance-stepping helper so unit tests can verify scroll tick counts. */
    fun countDistanceSteps(deltasPx: List<Float>, stepPx: Float): Int {
        val safeStep = stepPx.coerceAtLeast(1f)
        var acc = 0f
        var ticks = 0
        for (delta in deltasPx) {
            acc += abs(delta)
            while (acc >= safeStep) {
                acc -= safeStep
                ticks++
            }
        }
        return ticks
    }

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        if (isRobolectric || initialised) return
        synchronized(this) {
            if (initialised) return
            initialised = true
        }
        loader.execute {
            runCatching {
                val attributes = AudioAttributes.Builder()
                    // Media usage ensures screen recordings capture UI sounds and volume follows media stream.
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
                val soundPool = SoundPool.Builder()
                    .setMaxStreams(4)
                    .setAudioAttributes(attributes)
                    .build()
                soundPool.setOnLoadCompleteListener { _, sampleId, status ->
                    if (status == 0) ready += sampleId
                }
                pool = soundPool
                SoundEvent.entries.forEach { event ->
                    val resId = event.rawResId
                    if (resId != 0) {
                        sampleIds[event.ordinal] = soundPool.load(app, resId, 1)
                    }
                }
            }
        }
    }

    private fun isScreenInteractive(): Boolean {
        if (!isAppInForeground) return false
        val ctx = appContext ?: return true
        return runCatching {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isInteractive ?: true
        }.getOrDefault(true)
    }

    private fun isSystemTouchSoundsEnabled(): Boolean {
        val ctx = appContext ?: return true
        return runCatching {
            Settings.System.getInt(ctx.contentResolver, Settings.System.SOUND_EFFECTS_ENABLED, 1) != 0
        }.getOrDefault(true)
    }

    /**
     * Plays [event] when enabled, preloaded, and outside its throttle window.
     * When [preview] is true, plays regardless of per-event or master switches so the user
     * can audition any cue in Settings -> Sound & vibration.
     */
    fun play(
        event: SoundEvent,
        settings: BrowserSettings,
        isIncognito: Boolean = false,
        preview: Boolean = false
    ) {
        if (isRobolectric) return
        if (!isScreenInteractive()) return
        if (!preview) {
            if (!settings.soundEnabled) return
            if (isIncognito && !settings.soundInIncognito) return
            if (settings.followSystemTouchSounds && !isSystemTouchSoundsEnabled()) return
            if (!event.isCategoryEnabled(settings)) return
        }

        val rawVol = if (preview) settings.soundVolume.coerceAtLeast(0.45f) else settings.soundVolume
        val vol = rawVol.coerceIn(0f, 1f)
        if (vol <= 0.01f) return

        val soundPool = pool ?: return
        val sampleId = sampleIds[event.ordinal]
        if (sampleId < 0 || sampleId !in ready) return

        val now = SystemClock.elapsedRealtime()
        if (!preview && event == SoundEvent.CLICK && now < clickSuppressUntil) return

        val index = event.ordinal
        val prev = lastPlayedAt.get(index)
        if (!preview && !shouldAllowPlay(prev, now, event.minIntervalMs)) return
        if (!lastPlayedAt.compareAndSet(index, prev, now)) return

        // Suppress trailing click for 150 ms after a distinct event cue so two sounds never collide.
        if (!preview && event !in setOf(
                SoundEvent.CLICK,
                SoundEvent.SCROLL_PAGE,
                SoundEvent.SCROLL_HORIZONTAL,
                SoundEvent.DIAL_TICK
            )
        ) {
            clickSuppressUntil = now + 150L
        }

        val eventGainScale = when (event) {
            SoundEvent.SCROLL_PAGE, SoundEvent.SCROLL_HORIZONTAL -> 0.62f
            SoundEvent.PAGE_LOADED -> 0.52f
            SoundEvent.DIAL_TICK -> 0.78f
            else -> 1.0f
        }
        val gain = (vol.toDouble().pow(1.4).toFloat() * eventGainScale).coerceIn(0.02f, 1f)

        player.execute {
            runCatching {
                if (event == SoundEvent.CLICK || event == SoundEvent.DIAL_TICK) {
                    if (activeClickStream != 0) soundPool.stop(activeClickStream)
                    activeClickStream = soundPool.play(sampleId, gain, gain, 1, 0, 1f)
                } else {
                    if (activeClickStream != 0) {
                        soundPool.stop(activeClickStream)
                        activeClickStream = 0
                    }
                    soundPool.play(sampleId, gain, gain, 2, 0, 1f)
                }
            }
        }
    }

    /** Legacy two-parameter overload matching `starter/ShiiraSounds.kt`. */
    fun play(event: SoundEvent, enabled: Boolean) {
        if (!enabled) return
        play(
            event = event,
            settings = ShiiraFeedback.currentSettings,
            isIncognito = ShiiraFeedback.isIncognitoActive,
            preview = false
        )
    }

    fun release() {
        runCatching { pool?.release() }
        pool = null
        ready.clear()
        initialised = false
    }
}

/**
 * Explicit-amplitude waveform haptic engine modelled after Orion Store (`MainViewModel-haptics.kt`).
 */
object ShiiraHaptics {

    private val isRobolectric = "robolectric".equals(Build.FINGERPRINT, ignoreCase = true)

    private val vibExec = Executors.newSingleThreadExecutor { r ->
        Thread(r, "shiira-haptic").apply { isDaemon = true }
    }

    @Volatile private var vibrator: Vibrator? = null
    @Volatile private var lastVibAt = 0L

    fun init(context: Context) {
        val app = context.applicationContext
        if (vibrator != null) return
        runCatching {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                app.getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                app.getSystemService(Vibrator::class.java)
            }
        }
    }

    fun buzz(
        pattern: HapticPattern,
        settings: BrowserSettings,
        isIncognito: Boolean = false,
        preview: Boolean = false
    ) {
        if (!ShiiraSounds.isAppInForeground) return
        if (!preview) {
            if (!settings.hapticEnabled) return
            if (isIncognito && !settings.soundInIncognito) return
        }
        val now = SystemClock.elapsedRealtime()
        if (!preview && (pattern == HapticPattern.LIGHT || pattern == HapticPattern.SELECTION)) {
            if (now - lastVibAt < 40L) return
        }
        lastVibAt = now

        val vib = vibrator ?: return
        val intensity = (if (preview) settings.hapticIntensity.coerceAtLeast(0.5f) else settings.hapticIntensity)
            .coerceIn(0.15f, 1f)
        val timings = pattern.timings
        val scaledAmps = IntArray(pattern.amplitudes.size) { i ->
            val raw = pattern.amplitudes[i]
            if (raw <= 0) 0 else (raw * intensity).roundToInt().coerceIn(1, 255)
        }

        val action = {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vib.vibrate(VibrationEffect.createWaveform(timings, scaledAmps, -1))
                } else {
                    @Suppress("DEPRECATION")
                    vib.vibrate(timings.sum())
                }
            }
            Unit
        }
        if (isRobolectric) action() else vibExec.execute(action)
    }
}

/**
 * Unified facade used across Shiira's UI and ViewModel layers so any tap, switch,
 * slider, scroll, or browser event triggers synchronized audio and haptic feedback.
 */
object ShiiraFeedback {

    @Volatile var currentSettings: BrowserSettings = BrowserSettings()
    @Volatile var isIncognitoActive: Boolean = false

    fun init(context: Context) {
        ShiiraSounds.init(context)
        ShiiraHaptics.init(context)
    }

    fun updateState(settings: BrowserSettings, isIncognito: Boolean) {
        currentSettings = settings
        isIncognitoActive = isIncognito
    }

    /** Standard discrete touch: plays `CLICK` + `LIGHT` vibration. */
    fun click() {
        ShiiraSounds.play(SoundEvent.CLICK, currentSettings, isIncognitoActive)
        ShiiraHaptics.buzz(HapticPattern.LIGHT, currentSettings, isIncognitoActive)
    }

    /** Toggle / radio / switch selection: plays `CLICK` + `SELECTION` vibration. */
    fun selection() {
        ShiiraSounds.play(SoundEvent.CLICK, currentSettings, isIncognitoActive)
        ShiiraHaptics.buzz(HapticPattern.SELECTION, currentSettings, isIncognitoActive)
    }

    /** Slider or numeric dial adjustment: plays `DIAL_TICK` + `LIGHT` vibration. */
    fun dialTick(settingsOverride: BrowserSettings = currentSettings) {
        ShiiraSounds.play(SoundEvent.DIAL_TICK, settingsOverride, isIncognitoActive)
        ShiiraHaptics.buzz(HapticPattern.LIGHT, settingsOverride, isIncognitoActive)
    }

    /** Plays any semantic [SoundEvent] along with its paired [HapticPattern] (if any). */
    fun event(event: SoundEvent, isIncognito: Boolean = isIncognitoActive) {
        ShiiraSounds.play(event, currentSettings, isIncognito)
        event.defaultHaptic?.let { pattern ->
            ShiiraHaptics.buzz(pattern, currentSettings, isIncognito)
        }
    }

    /** Auditions [event] + its haptic pattern from the Sound & vibration settings screen. */
    fun preview(event: SoundEvent, settingsOverride: BrowserSettings = currentSettings) {
        ShiiraSounds.play(event, settingsOverride, isIncognito = false, preview = true)
        (event.defaultHaptic ?: HapticPattern.LIGHT).let { pattern ->
            ShiiraHaptics.buzz(pattern, settingsOverride, isIncognito = false, preview = true)
        }
    }

    /** Auditions a standalone [HapticPattern] when adjusting vibration intensity in Settings. */
    fun previewHaptic(pattern: HapticPattern, settingsOverride: BrowserSettings = currentSettings) {
        ShiiraHaptics.buzz(pattern, settingsOverride, isIncognito = false, preview = true)
    }
}
