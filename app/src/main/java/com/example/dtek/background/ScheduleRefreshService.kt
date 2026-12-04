package com.example.dtek.background

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.dtek.MainActivity
import com.example.dtek.R
import com.example.dtek.data.DtekStorage
import com.example.dtek.data.ScheduleSource
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ScheduleRefreshService : JobService() {
    private var refresh: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val storage = DtekStorage(applicationContext)
        if (storage.trackedGroups().isEmpty()) return false

        refresh = CoroutineScope(Dispatchers.Main).launch {
            val retry = try {
                val schedules = ScheduleSource().fetch()
                if (storage.compareAndStore(schedules)) ScheduleNotifications.show(this@ScheduleRefreshService)
                false
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("DTEK", "Background schedule refresh failed", error)
                true
            }
            refresh = null
            jobFinished(params, retry)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        refresh?.cancel()
        refresh = null
        return true
    }

    override fun onDestroy() {
        refresh?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 301

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (scheduler.getPendingJob(JOB_ID) != null) return
            val service = ComponentName(context, ScheduleRefreshService::class.java)
            val job = JobInfo.Builder(JOB_ID, service)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPersisted(true)
                .setPeriodic(TimeUnit.MINUTES.toMillis(30))
                .build()
            scheduler.schedule(job)
        }
    }
}

object ScheduleNotifications {
    private const val CHANNEL_ID = "schedule_updates"
    private const val NOTIFICATION_ID = 1

    fun clear(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    fun show(context: Context) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Оновлення графіка", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val openApp = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(context, 0, openApp, PendingIntent.FLAG_IMMUTABLE)
        val body = "Є зміни у збережених графіках на сьогодні або завтра."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_bolt)
            .setContentTitle("Графік відключень оновлено")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setNumber(1)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }
}
