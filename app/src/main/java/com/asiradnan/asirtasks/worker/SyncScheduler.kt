package com.asiradnan.asirtasks.worker

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object SyncScheduler {
    const val SYNC_TAG = "SyncTag"
    const val ONE_TIME_SYNC_TAG = "OneTimeSyncTag"
    const val PERIODIC_SYNC_TAG = "PeriodicSyncTag"
    const val MANUAL_REFRESH_TAG = "ManualRefreshTag"

    const val ONE_TIME_SYNC_NAME = "OneTimeSync"
    const val PERIODIC_SYNC_NAME = "PeriodicSync"

    private fun connectedConstraints(): Constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    fun schedulePeriodicSync(context: Context) {
        val syncRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
            .addTag(SYNC_TAG)
            .addTag(PERIODIC_SYNC_TAG)
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SYNC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            syncRequest
        )
    }

    /**
     * Enqueues a one-time sync without cancelling any currently running SyncWorker.
     * Deduplicates queued follow-up workers so rapid edits coalesce into a single follow-up sync.
     */
    suspend fun enqueueOneTimeSync(context: Context, isUserInitiated: Boolean = false) {
        val workManager = WorkManager.getInstance(context)
        val existingInfos = withContext(Dispatchers.IO) {
            runCatching {
                workManager.getWorkInfosForUniqueWork(ONE_TIME_SYNC_NAME).get()
            }.getOrDefault(emptyList())
        }

        val hasPendingQueuedWork = existingInfos.any { info ->
            (info.state == WorkInfo.State.ENQUEUED || info.state == WorkInfo.State.BLOCKED) &&
                    (!isUserInitiated || info.tags.contains(MANUAL_REFRESH_TAG))
        }
        if (hasPendingQueuedWork) {
            return
        }

        val oneTimeSyncRequest = OneTimeWorkRequestBuilder<SyncWorker>()
            .addTag(SYNC_TAG)
            .addTag(ONE_TIME_SYNC_TAG)
            .apply {
                if (isUserInitiated) {
                    addTag(MANUAL_REFRESH_TAG)
                }
            }
            .setConstraints(connectedConstraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()

        workManager.enqueueUniqueWork(
            ONE_TIME_SYNC_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            oneTimeSyncRequest
        )
    }

    /**
     * Cancels only the active/queued one-time sync without killing PeriodicSync.
     */
    fun cancelOneTimeSync(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(ONE_TIME_SYNC_NAME)
    }

    /**
     * Cancels all sync work (used on explicit user logout).
     */
    fun cancelAllSync(context: Context) {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(ONE_TIME_SYNC_NAME)
        workManager.cancelUniqueWork(PERIODIC_SYNC_NAME)
    }
}
