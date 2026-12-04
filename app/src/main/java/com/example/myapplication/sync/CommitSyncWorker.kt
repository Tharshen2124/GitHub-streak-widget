package com.example.myapplication.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.myapplication.data.CommitStreakRepository
import com.example.myapplication.widget.CommitStreakWidget
import java.util.concurrent.TimeUnit

/** Periodically pulls fresh commit counts from GitHub and redraws every placed widget. */
class CommitSyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val outcome = CommitStreakRepository(applicationContext).refresh()
        CommitStreakWidget.pushUpdate(applicationContext)
        return if (outcome.shouldRetry) Result.retry() else Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "commit_streak_sync"

        /** Hourly sync. Safe to call repeatedly: KEEP leaves an existing schedule untouched. */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CommitSyncWorker>(1, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }
    }
}
