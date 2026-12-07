package com.asiradnan.asirtasks.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.asiradnan.asirtasks.AsirTasksApplication
import com.asiradnan.asirtasks.util.AlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        Log.i("SyncWorker", "doWork started")
        val container = (applicationContext as AsirTasksApplication).container
        val alarmScheduler = AlarmScheduler(applicationContext)

        val engine = SyncEngine(
            taskDao = container.taskDao,
            taskApiService = container.taskApiService,
            tokenManager = container.tokenManager,
            userPreferencesManager = container.userPreferencesManager,
            onTasksApplied = { appliedUpserts, appliedDeletes ->
                appliedUpserts.forEach { alarmScheduler.scheduleTaskNotification(it) }
                appliedDeletes.forEach { alarmScheduler.cancelTaskNotification(it) }
            },
            logError = { message, error ->
                if (error != null) {
                    Log.e("SyncWorker", message, error)
                } else {
                    Log.e("SyncWorker", message)
                }
            }
        )

        return withContext(Dispatchers.IO) {
            when (engine.sync()) {
                SyncOutcome.SUCCESS,
                SyncOutcome.SKIPPED_UNAUTHENTICATED -> Result.success()

                SyncOutcome.SUCCESS_NEEDS_FOLLOW_UP -> {
                    SyncScheduler.enqueueOneTimeSync(applicationContext, isUserInitiated = false)
                    Result.success()
                }

                SyncOutcome.RETRY -> Result.retry()
                SyncOutcome.SESSION_EXPIRED,
                SyncOutcome.FAILURE -> Result.failure()
            }
        }
    }
}
