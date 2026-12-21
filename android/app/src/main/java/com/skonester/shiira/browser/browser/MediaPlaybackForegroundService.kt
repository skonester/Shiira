package com.skonester.shiira.browser.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.browser.gecko.GeckoMediaSessionController

/**
 * Play-policy compliant `mediaPlayback` Foreground Service that keeps active browser audio/video
 * playback alive when Shiira moves to the background with Background Media Playback enabled.
 */
class MediaPlaybackForegroundService : Service() {

    @Volatile
    private var hasCalledStartForeground: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        hasCalledStartForeground = false
        isServiceActive = false
        cancelIdleStop()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                cancelIdleStop()
                isServiceActive = false
                ensureForegroundOnceIfNeeded()
                stopForegroundCompat()
                stopSelf()
            }

            else -> {
                val notification = GeckoMediaSessionController.buildNotificationForService(this)
                if (notification != null && GeckoMediaSessionController.hasAnyActiveMediaSession()) {
                    isServiceActive = true
                    promoteToForeground(notification)
                    if (GeckoMediaSessionController.hasActivePlayingMedia()) {
                        cancelIdleStop()
                    } else {
                        scheduleIdleStop(this)
                    }
                } else {
                    cancelIdleStop()
                    isServiceActive = false
                    ensureForegroundOnceIfNeeded()
                    stopForegroundCompat()
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun ensureForegroundOnceIfNeeded() {
        if (!hasCalledStartForeground) {
            val fallback = buildFallbackNotification(this)
            promoteToForeground(fallback)
        }
    }

    private fun buildFallbackNotification(ctx: Context): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.getNotificationChannel(GeckoMediaSessionController.CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        GeckoMediaSessionController.CHANNEL_ID,
                        "Media playback controls",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        setShowBadge(false)
                    }
                )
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
            Notification.Builder(ctx, GeckoMediaSessionController.CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }
        return builder
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle("Shiira")
            .setContentText("Media playback")
            .setContentIntent(contentIntent)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun promoteToForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    GeckoMediaSessionController.NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(GeckoMediaSessionController.NOTIFICATION_ID, notification)
            }
            hasCalledStartForeground = true
        }.onFailure { t ->
            Log.w(TAG, "Unable to promote MediaPlaybackForegroundService to foreground", t)
        }
    }

    private fun stopForegroundCompat() {
        hasCalledStartForeground = false
        runCatching {
            stopForeground(STOP_FOREGROUND_REMOVE)
        }
    }

    companion object {
        private const val TAG = "MediaPlaybackFgs"
        private const val ACTION_SYNC = "com.skonester.shiira.browser.media_fgs.SYNC"
        private const val ACTION_STOP = "com.skonester.shiira.browser.media_fgs.STOP"
        private const val PAUSED_IDLE_TIMEOUT_MS = 10L * 60L * 1000L

        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        private val idleLock = Any()
        private var idleStopRunnable: Runnable? = null

        @Volatile
        internal var isServiceActive: Boolean = false

        private fun cancelIdleStop() {
            synchronized(idleLock) {
                idleStopRunnable?.let { mainHandler.removeCallbacks(it) }
                idleStopRunnable = null
            }
        }

        private fun scheduleIdleStop(context: Context) {
            val appCtx = context.applicationContext
            synchronized(idleLock) {
                idleStopRunnable?.let { mainHandler.removeCallbacks(it) }
                val runnable = Runnable {
                    synchronized(idleLock) { idleStopRunnable = null }
                    if (!GeckoMediaSessionController.hasActivePlayingMedia()) {
                        isServiceActive = false
                        runCatching {
                            appCtx.stopService(Intent(appCtx, MediaPlaybackForegroundService::class.java))
                        }
                    }
                }
                idleStopRunnable = runnable
                mainHandler.postDelayed(runnable, PAUSED_IDLE_TIMEOUT_MS)
            }
        }

        fun syncPlaybackState(
            context: Context,
            isPlaying: Boolean,
            hasActiveSession: Boolean = isPlaying
        ) {
            val appCtx = context.applicationContext
            if (isPlaying) {
                cancelIdleStop()
                runCatching {
                    val intent = Intent(appCtx, MediaPlaybackForegroundService::class.java).apply {
                        action = ACTION_SYNC
                    }
                    ContextCompat.startForegroundService(appCtx, intent)
                    isServiceActive = true
                }.onFailure { t ->
                    Log.w(TAG, "MediaPlaybackForegroundService start skipped", t)
                }
            } else if (hasActiveSession && isServiceActive) {
                // Keep foreground service alive across pause so user can resume from notification
                // or headset/lockscreen in background without Android 12+ FGS start blocks.
                scheduleIdleStop(appCtx)
            } else {
                cancelIdleStop()
                isServiceActive = false
                runCatching {
                    appCtx.stopService(Intent(appCtx, MediaPlaybackForegroundService::class.java))
                }
            }
        }
    }
}
