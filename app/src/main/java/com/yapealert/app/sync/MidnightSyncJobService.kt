package com.yapealert.app.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.yapealert.app.YapeAlertApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MidnightSyncJobService : JobService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = application as? YapeAlertApp
        if (app == null) {
            jobFinished(params, false)
            return false
        }
        val settings = app.repository.settings.value
        if (!settings.autoSyncMidnightEnabled || settings.remoteConfigUrl.isBlank()) {
            Log.i(TAG, "Midnight sync skipped (disabled or URL blank)")
            jobFinished(params, false)
            return false
        }

        Log.i(TAG, "MIDNIGHT_SYNC_JOB_STARTED")
        runningJob = scope.launch {
            try {
                RemoteConfigSyncManager.syncFromConfiguredUrl(app.repository)
            } finally {
                // Schedule the next midnight run
                scheduleNextMidnight(applicationContext, app.repository.settings.value.autoSyncMidnightEnabled, app.repository.settings.value.remoteConfigUrl)
                jobFinished(params, false)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true // Retry if system interrupted before finishing
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()
    }

    companion object {
        private const val TAG = "YapeMidnightSync"
        private const val JOB_ID = 4200
        private const val FLEX_WINDOW_MS = 30L * 60L * 1000L // 30-min low-battery maintenance window

        fun syncSchedule(context: Context, enabled: Boolean, url: String) {
            if (!enabled || url.isBlank()) {
                scheduleNextMidnight(context, enabled = false, url = "")
            } else if (!isScheduled(context)) {
                scheduleNextMidnight(context, enabled = true, url = url)
            }
        }

        fun scheduleNextMidnight(context: Context, enabled: Boolean, url: String) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (!enabled || url.isBlank()) {
                scheduler.cancel(JOB_ID)
                Log.i(TAG, "Midnight sync job cancelled")
                return
            }

            val delayMs = computeMillisUntilNextMidnight(System.currentTimeMillis())
            val component = ComponentName(context, MidnightSyncJobService::class.java)
            val jobInfo = JobInfo.Builder(JOB_ID, component)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(delayMs)
                .setOverrideDeadline(delayMs + FLEX_WINDOW_MS)
                .setPersisted(true)
                .build()

            val result = scheduler.schedule(jobInfo)
            val nextTime = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
                .format(Date(System.currentTimeMillis() + delayMs))
            Log.i(TAG, "Scheduled midnight sync (result=$result) for ~$nextTime (in ${delayMs / 60000} min)")
        }

        fun computeMillisUntilNextMidnight(nowMs: Long): Long {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                add(Calendar.DAY_OF_YEAR, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 5)
                set(Calendar.MILLISECOND, 0)
            }
            return (cal.timeInMillis - nowMs).coerceAtLeast(60_000L)
        }

        fun isScheduled(context: Context): Boolean {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return false
            return scheduler.getPendingJob(JOB_ID) != null
        }
    }
}
