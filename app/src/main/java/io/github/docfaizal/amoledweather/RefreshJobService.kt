package io.github.docfaizal.amoledweather

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import java.util.concurrent.Executors

/**
 * Optional ultra-low-drain background refresh (disabled by default — manual tap only).
 * Uses inexact persisted JobScheduler: NETWORK_TYPE_ANY + battery-not-low, 2h period.
 * Zero wake-locks, zero foreground services, zero exact alarms.
 */
class RefreshJobService : JobService() {
    private val executor = Executors.newSingleThreadExecutor()

    override fun onStartJob(params: JobParameters): Boolean {
        executor.execute {
            val ok = WeatherWidgetProvider.refreshSync(applicationContext)
            jobFinished(params, !ok)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val JOB_ID = 7001
        private const val INTERVAL_MS = 2L * 60L * 60L * 1000L

        fun syncSchedule(context: Context) {
            if (!WeatherStore.isRefresh2hEnabled(context) || WeatherStore.getCity(context) == null) {
                cancel(context)
                return
            }
            val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            val info = JobInfo.Builder(JOB_ID, ComponentName(context, RefreshJobService::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPeriodic(INTERVAL_MS, 30L * 60L * 1000L)
                .setPersisted(true)
                .build()
            js.schedule(info)
        }

        fun cancel(context: Context) {
            val js = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            js.cancel(JOB_ID)
        }
    }
}
