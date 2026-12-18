package com.oursecretnotes.app.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.oursecretnotes.app.R
import java.util.concurrent.TimeUnit

/** One place that schedules all background jobs. */
object Jobs {
    private const val CHANNEL = "sync"

    /** Refresh the widget right now (e.g. after a push or after we post). */
    fun refreshWidgetNow(context: Context) {
        val req = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("widget-now", ExistingWorkPolicy.REPLACE, req)
    }

    /** Refresh again exactly when the current photo should disappear. */
    fun refreshWidgetAt(context: Context, timeMillis: Long) {
        val delay = (timeMillis - System.currentTimeMillis()).coerceAtLeast(0) + 5_000
        val req = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("photo-expiry", ExistingWorkPolicy.REPLACE, req)
    }

    /** Widget privacy: redraw (back to the lock) when the unlock time runs out. */
    fun relockWidgetAt(context: Context, timeMillis: Long) {
        val delay = (timeMillis - System.currentTimeMillis()).coerceAtLeast(0) + 1_000
        val req = OneTimeWorkRequestBuilder<WidgetSyncWorker>()
            .setInitialDelay(delay, TimeUnit.MILLISECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("widget-relock", ExistingWorkPolicy.REPLACE, req)
    }

    /** Safety net: refresh every 30 minutes even if a push gets lost. */
    fun schedulePeriodic(context: Context) {
        val req = PeriodicWorkRequestBuilder<WidgetSyncWorker>(30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork("widget-periodic", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Tell the partner's phone to refresh. Waits for internet if we're offline. */
    fun notifyPartner(context: Context, pairId: String) {
        val req = OneTimeWorkRequestBuilder<NotifyPartnerWorker>()
            .setInputData(workDataOf(NotifyPartnerWorker.KEY_PAIR to pairId))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueue(req)
    }

    /** After this phone posts something: update our own widget and wake the partner's. */
    fun afterLocalChange(context: Context, pairId: String) {
        refreshWidgetNow(context)
        notifyPartner(context, pairId)
    }

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Syncing", NotificationManager.IMPORTANCE_MIN)
            )
        }
    }

    /** Only used on Android 11 and older, where quick jobs need a brief notification. */
    fun foregroundInfo(context: Context): ForegroundInfo {
        createChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Syncing notes…")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setSilent(true)
            .build()
        return ForegroundInfo(4242, n)
    }
}
