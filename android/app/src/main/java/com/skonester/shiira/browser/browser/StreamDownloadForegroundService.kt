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
import java.util.concurrent.ConcurrentHashMap

/**
 * Play-policy compliant `dataSync` Foreground Service that keeps active streamed downloads
 * (such as authenticated or blob GeckoView downloads) alive when the user switches apps,
 * displaying live progress and a Cancel action in the notification shade.
 *
 * Intentionally has ZERO GeckoView imports so the foreground service stays lightweight
 * and decoupled from the GeckoRuntime lifecycle.
 */
class StreamDownloadForegroundService : Service() {

    @Volatile
    private var hasCalledStartForeground: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        hasCalledStartForeground = false
        synchronized(serviceStartLock) {
            pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
            pendingStartRunnable = null
            serviceStartRequested = false
        }
        pendingStartCount.set(0)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_SYNC) {
            pendingStartCount.updateAndGet { c -> if (c > 0) c - 1 else 0 }
        }
        when (intent?.action) {
            ACTION_CANCEL -> {
                val downloadId = intent.getLongExtra(EXTRA_DOWNLOAD_ID, -1L)
                if (isValidTrackingId(downloadId)) {
                    activeDownloads.remove(downloadId)
                    onCancelDownloadHandler?.invoke(downloadId)
                }
                refreshForegroundOrStop()
            }

            ACTION_STOP -> {
                refreshForegroundOrStop()
            }

            else -> {
                refreshForegroundOrStop()
            }
        }
        return START_NOT_STICKY
    }

    private fun refreshForegroundOrStop() {
        val entries = activeDownloads.values.toList()
        if (entries.isEmpty()) {
            ensureForegroundOnceIfNeeded()
            stopForegroundCompat()
            stopSelf()
            return
        }
        val notification = buildProgressNotification(this, entries)
        promoteToForeground(notification)
    }

    private fun ensureForegroundOnceIfNeeded() {
        if (!hasCalledStartForeground) {
            val fallback = buildFinishingNotification(this)
            promoteToForeground(fallback)
        }
    }

    private fun buildFinishingNotification(ctx: Context): Notification {
        ensureChannel(ctx)
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(ctx, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(ctx)
        }
        return builder
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Downloads")
            .setContentText("Finishing download…")
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun promoteToForeground(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(FOREGROUND_NOTIF_ID, notification)
            }
            hasCalledStartForeground = true
        }.onFailure { t ->
            Log.w(TAG, "Unable to promote StreamDownloadForegroundService to foreground", t)
        }
    }

    private fun stopForegroundCompat() {
        hasCalledStartForeground = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    companion object {
        private const val TAG = "StreamDownloadFgs"
        private const val CHANNEL_ID = "shiira_stream_downloads"
        private const val FOREGROUND_NOTIF_ID = 4201
        private const val COMPLETION_NOTIF_BASE = 4300
        private const val FGS_PROMOTION_DELAY_MS = 250L

        private const val ACTION_SYNC = "com.skonester.shiira.browser.download.SYNC"
        private const val ACTION_CANCEL = "com.skonester.shiira.browser.download.CANCEL"
        private const val ACTION_STOP = "com.skonester.shiira.browser.download.STOP"
        private const val EXTRA_DOWNLOAD_ID = "download_id"

        data class ActiveEntry(
            val id: Long,
            val fileName: String,
            val progressPercent: Int,
            val indeterminate: Boolean
        )

        private val activeDownloads = ConcurrentHashMap<Long, ActiveEntry>()
        private val pendingStartCount = java.util.concurrent.atomic.AtomicInteger(0)
        private val serviceStartLock = Any()
        private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
        private var pendingStartRunnable: Runnable? = null

        @Volatile
        private var serviceStartRequested: Boolean = false

        @Volatile
        var onCancelDownloadHandler: ((Long) -> Unit)? = null

        private fun isValidTrackingId(downloadId: Long): Boolean = downloadId != 0L && downloadId != -1L

        fun onDownloadStarted(
            context: Context,
            downloadId: Long,
            fileName: String,
            indeterminate: Boolean
        ) {
            if (!isValidTrackingId(downloadId)) return
            activeDownloads[downloadId] = ActiveEntry(
                id = downloadId,
                fileName = fileName,
                progressPercent = 0,
                indeterminate = indeterminate
            )
            val appCtx = context.applicationContext
            ensureChannel(appCtx)
            synchronized(serviceStartLock) {
                if (!serviceStartRequested && pendingStartRunnable == null) {
                    val runnable = Runnable {
                        synchronized(serviceStartLock) {
                            pendingStartRunnable = null
                            if (activeDownloads.isEmpty() || serviceStartRequested) {
                                return@Runnable
                            }
                            serviceStartRequested = true
                            pendingStartCount.incrementAndGet()
                        }
                        runCatching {
                            val intent = Intent(appCtx, StreamDownloadForegroundService::class.java).apply {
                                action = ACTION_SYNC
                            }
                            ContextCompat.startForegroundService(appCtx, intent)
                        }.onFailure { t ->
                            synchronized(serviceStartLock) {
                                serviceStartRequested = false
                            }
                            pendingStartCount.updateAndGet { c -> if (c > 0) c - 1 else 0 }
                            Log.w(TAG, "Foreground service start deferred/denied; posting standard notification", t)
                            postNotificationUpdate(appCtx)
                        }
                    }
                    pendingStartRunnable = runnable
                    mainHandler.postDelayed(runnable, FGS_PROMOTION_DELAY_MS)
                }
            }
        }

        fun onDownloadProgress(
            context: Context,
            downloadId: Long,
            fileName: String,
            progress: Float,
            indeterminate: Boolean
        ) {
            if (!isValidTrackingId(downloadId)) return
            activeDownloads[downloadId] = ActiveEntry(
                id = downloadId,
                fileName = fileName,
                progressPercent = (progress * 100f).toInt().coerceIn(0, 100),
                indeterminate = indeterminate
            )
            if (serviceStartRequested) {
                postNotificationUpdate(context.applicationContext)
            }
        }

        fun onDownloadFinished(
            context: Context,
            downloadId: Long,
            fileName: String,
            success: Boolean,
            cancelled: Boolean,
            notificationsEnabled: Boolean
        ) {
            if (isValidTrackingId(downloadId)) {
                activeDownloads.remove(downloadId)
            }
            val appCtx = context.applicationContext
            var shouldStopService = false
            synchronized(serviceStartLock) {
                if (activeDownloads.isEmpty()) {
                    pendingStartRunnable?.let { mainHandler.removeCallbacks(it) }
                    pendingStartRunnable = null
                    if (serviceStartRequested && pendingStartCount.get() <= 0) {
                        serviceStartRequested = false
                        shouldStopService = true
                    }
                }
            }
            if (activeDownloads.isEmpty()) {
                if (shouldStopService) {
                    runCatching {
                        val stopIntent = Intent(appCtx, StreamDownloadForegroundService::class.java).apply {
                            action = ACTION_STOP
                        }
                        appCtx.stopService(stopIntent)
                    }
                }
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                runCatching { nm?.cancel(FOREGROUND_NOTIF_ID) }
            } else if (serviceStartRequested) {
                postNotificationUpdate(appCtx)
            }

            if (notificationsEnabled && !cancelled) {
                postCompletionNotification(appCtx, downloadId, fileName, success)
            }
        }

        private fun ensureChannel(ctx: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "File downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progress and completion notifications for downloaded files"
                }
                nm.createNotificationChannel(channel)
            }
        }

        private fun postNotificationUpdate(ctx: Context) {
            val entries = activeDownloads.values.toList()
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (entries.isEmpty()) {
                runCatching { nm.cancel(FOREGROUND_NOTIF_ID) }
                return
            }
            ensureChannel(ctx)
            runCatching { nm.notify(FOREGROUND_NOTIF_ID, buildProgressNotification(ctx, entries)) }
        }

        private fun buildProgressNotification(ctx: Context, entries: List<ActiveEntry>): Notification {
            ensureChannel(ctx)
            val primary = entries.first()
            val title = if (entries.size == 1) {
                primary.fileName
            } else {
                "Downloading ${entries.size} files"
            }
            val avgProgress = entries.map { it.progressPercent }.average().toInt().coerceIn(0, 100)
            val allIndeterminate = entries.all { it.indeterminate }
            val subtitle = if (allIndeterminate) {
                "Downloading..."
            } else {
                "$avgProgress% downloaded"
            }

            val openIntent = PendingIntent.getActivity(
                ctx,
                10,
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
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setContentIntent(openIntent)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setProgress(100, avgProgress, allIndeterminate)

            if (entries.size == 1) {
                val requestCode = (primary.id xor (primary.id ushr 32)).toInt()
                val cancelIntent = PendingIntent.getService(
                    ctx,
                    requestCode,
                    Intent(ctx, StreamDownloadForegroundService::class.java).apply {
                        action = ACTION_CANCEL
                        putExtra(EXTRA_DOWNLOAD_ID, primary.id)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(
                    Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        "Cancel",
                        cancelIntent
                    ).build()
                )
            }

            return builder.build()
        }

        private fun postCompletionNotification(
            ctx: Context,
            downloadId: Long,
            fileName: String,
            success: Boolean
        ) {
            ensureChannel(ctx)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val openIntent = PendingIntent.getActivity(
                ctx,
                20,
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
            val notif = builder
                .setSmallIcon(
                    if (success) android.R.drawable.stat_sys_download_done
                    else android.R.drawable.stat_notify_error
                )
                .setContentTitle(if (success) "Download complete" else "Download failed")
                .setContentText(fileName)
                .setContentIntent(openIntent)
                .setAutoCancel(true)
                .build()
            val slot = ((downloadId xor (downloadId ushr 32)) and 0xFFL).toInt()
            val id = COMPLETION_NOTIF_BASE + slot
            runCatching { nm.notify(id, notif) }
        }
    }
}
