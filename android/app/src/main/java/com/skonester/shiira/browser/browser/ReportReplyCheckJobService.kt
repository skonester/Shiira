package com.skonester.shiira.browser.browser

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.skonester.shiira.browser.data.CommunityReportApi
import com.skonester.shiira.browser.data.ReportTrackingStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Optional, zero-Firebase periodic checker for community report status updates and
 * Shiira Team replies. Runs via Android's built-in JobScheduler only when the user
 * explicitly turns on background report checks (default OFF).
 */
class ReportReplyCheckJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val tokens = ReportTrackingStore.getFollowTokens(applicationContext)
        if (tokens.isEmpty()) {
            return false
        }
        activeJob?.cancel()
        activeJob = scope.launch {
            var shouldRetry = false
            try {
                CommunityReportApi.fetchNotifications(followTokens = tokens)
                    .onSuccess { payload ->
                        ReportTrackingStore.recordPollTimestamp(applicationContext)
                        ReportNotificationHelper.notifyNewUpdates(applicationContext, payload.items)
                    }
                    .onFailure {
                        shouldRetry = true
                    }
            } catch (_: CancellationException) {
                shouldRetry = true
            } finally {
                activeJob = null
                jobFinished(params, shouldRetry)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        activeJob?.cancel()
        activeJob = null
        return true
    }

    override fun onDestroy() {
        activeJob?.cancel()
        activeJob = null
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val JOB_ID = 42_100
        private const val INTERVAL_MS = 6L * 60L * 60L * 1000L // 6 hours

        fun syncSchedule(context: Context, enabled: Boolean) {
            val scheduler = context.applicationContext
                .getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
                ?: return
            if (!enabled) {
                runCatching { scheduler.cancel(JOB_ID) }
                return
            }
            val alreadyScheduled = runCatching {
                scheduler.allPendingJobs.any { it.id == JOB_ID }
            }.getOrDefault(false)
            if (alreadyScheduled) return

            val component = ComponentName(context.applicationContext, ReportReplyCheckJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL_MS)
                .setPersisted(false)
                .build()
            runCatching { scheduler.schedule(jobInfo) }
        }
    }
}
