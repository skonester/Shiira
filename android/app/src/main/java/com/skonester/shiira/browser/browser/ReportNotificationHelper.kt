package com.skonester.shiira.browser.browser

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.skonester.shiira.browser.MainActivity
import com.skonester.shiira.browser.R
import com.skonester.shiira.browser.data.RemoteReportNotification
import com.skonester.shiira.browser.data.ReportTrackingStore

/**
 * Posts Android system notifications when a tracked community report receives a status
 * update or an official reply from the Shiira Team.
 */
object ReportNotificationHelper {

    const val CHANNEL_REPORT_UPDATES = "shiira_report_updates"
    private const val BASE_NOTIF_ID = 42_000

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        if (manager.getNotificationChannel(CHANNEL_REPORT_UPDATES) != null) return
        val channel = NotificationChannel(
            CHANNEL_REPORT_UPDATES,
            "Report updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Replies and status updates for bug reports and feature requests you submitted."
        }
        manager.createNotificationChannel(channel)
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun notifyNewUpdates(context: Context, items: List<RemoteReportNotification>) {
        val unread = items.filter { !it.isRead }
        if (unread.isEmpty()) return

        val alreadyNotified = ReportTrackingStore.loadNotifiedIds(context)
        val fresh = unread.filterNot { it.id in alreadyNotified }
        if (fresh.isEmpty()) return

        if (!canPostNotifications(context)) return

        ensureChannel(context)
        val nm = NotificationManagerCompat.from(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            BASE_NOTIF_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val postedIds = mutableListOf<String>()
        fresh.take(3).forEach { notif ->
            val smallIcon = context.applicationInfo.icon.takeIf { it != 0 }
                ?: R.mipmap.ic_launcher
            val built = NotificationCompat.Builder(context, CHANNEL_REPORT_UPDATES)
                .setSmallIcon(smallIcon)
                .setContentTitle(notif.title.ifBlank { "Report updated" })
                .setContentText(notif.message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(notif.message))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()
            val notifId = BASE_NOTIF_ID + (notif.id.hashCode() and 0x7FFF)
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                try {
                    nm.notify(notifId, built)
                    postedIds.add(notif.id)
                } catch (_: SecurityException) {
                    // Permission revoked between check and notify; keep ID unnotified for next check.
                }
            }
        }
        if (postedIds.isNotEmpty()) {
            ReportTrackingStore.markNotifiedIds(context, postedIds)
        }
    }
}
