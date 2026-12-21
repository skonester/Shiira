package com.skonester.shiira.browser.browser

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Handles background-safe notification actions (swipe dismiss and "Mute site")
 * without triggering Android 12+ notification trampoline restrictions.
 */
class WebNotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val act = intent?.action ?: return
        val key = intent.getStringExtra(WebNotificationManager.EXTRA_NOTIF_KEY)
        when (act) {
            WebNotificationManager.ACTION_DISMISS_WEB_NOTIFICATION -> {
                WebNotificationManager.handleNotificationDismissed(key)
            }
            WebNotificationManager.ACTION_MUTE_SITE_NOTIFICATIONS -> {
                val host = intent.getStringExtra(WebNotificationManager.EXTRA_HOST)
                val androidId = intent.getIntExtra(WebNotificationManager.EXTRA_ANDROID_NOTIF_ID, -1)
                WebNotificationManager.handleMuteSiteAction(context, key, host, androidId)
            }
        }
    }
}
