package com.specialoccasion.reminder.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.specialoccasion.reminder.data.local.AppDao
import com.specialoccasion.reminder.data.local.SessionManager
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WorkerEntryPoint {
        fun appDao(): AppDao
        fun sessionManager(): SessionManager
    }

    override suspend fun doWork(): Result {
        val entryPoint = EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java
        )
        val userId = entryPoint.sessionManager().getUserId()
        if (userId == -1) return Result.success()

        val hiddenIds = entryPoint.sessionManager().getHiddenEventIds()
        val events = entryPoint.appDao().getAllEvents()
            .filterNot { it.id in hiddenIds }
        val upcoming = ReminderNotificationHelper.filterUpcomingWithinTwoDays(events)
        ReminderNotificationHelper.showUpcomingNotification(applicationContext, upcoming)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "special_occasion_4h_reminder"

        /**
         * Industry-standard background schedule: runs every 4 hours.
         * (Android WorkManager enforces a minimum periodic interval of 15 minutes.)
         */
        fun scheduleEveryFourHours(context: Context) {
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(4, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
