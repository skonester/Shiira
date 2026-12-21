package com.skonester.shiira.browser.browser

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Lightweight, non-foreground service whose sole job is receiving [onTaskRemoved] when the user
 * swipes Shiira away from Android Recents so automatic "Clear Data on Exit" runs
 * immediately without requiring a manual Quit button.
 *
 * Only started while the activity is in the foreground AND `clearDataOnExitEnabled` is turned ON.
 */
class ExitCleanupService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Do not let the OS automatically recreate this service if the process dies in background.
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val startedAsync = runCatching {
            if (ExitDataCleaner.isClearOnExitEnabled(applicationContext)) {
                ExitDataCleaner.performExitCleanupFromTaskRemoved(applicationContext) {
                    stopSelf()
                }
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (!startedAsync) {
            stopSelf()
        }
        super.onTaskRemoved(rootIntent)
    }
}
