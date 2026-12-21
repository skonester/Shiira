package com.skonester.shiira.browser

import android.app.Application
import android.content.res.Configuration
import com.skonester.shiira.browser.browser.ShiiraCrashGuardian
import com.skonester.shiira.browser.browser.gecko.GeckoRuntimeProvider
import com.skonester.shiira.browser.browser.gecko.GeckoSessionRegistry

class ShiiraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!ShiiraCrashGuardian.isCrashRecoveryProcess(this)) {
            ShiiraCrashGuardian.install(this)
            ShiiraCrashGuardian.onAppBootStart(this)
            runCatching { com.skonester.shiira.browser.browser.FaviconCache.init(this) }
            runCatching { com.skonester.shiira.browser.browser.ExitDataCleaner.runColdStartCleanupIfNeeded(this) }
            // Shiira: report replies lived on Bansify's servers; keep the job unscheduled.
            runCatching { com.skonester.shiira.browser.browser.ReportReplyCheckJobService.syncSchedule(this, false) }
            // Reconnect to paired devices only if the user turned device sharing on.
            runCatching { com.skonester.shiira.browser.devices.ShiiraDevices.startIfEnabled(this) }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!ShiiraCrashGuardian.isCrashRecoveryProcess(this)) {
            runCatching { GeckoRuntimeProvider.onConfigurationChanged(newConfig) }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (GeckoRuntimeProvider.isInitialized) {
            runCatching { GeckoSessionRegistry.onTrimMemory(level) }
        }
    }
}
