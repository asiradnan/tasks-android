package com.asiradnan.asirtasks.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.asiradnan.asirtasks.AsirTasksApplication
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.network.toEntity
import com.asiradnan.asirtasks.network.toNetwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import java.io.IOException

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        Log.i("SyncWorker", "doWork started")
        val container = (applicationContext as AsirTasksApplication).container
        val taskDao = container.taskDao
        val taskApiService = container.taskApiService
        val alarmScheduler = com.asiradnan.asirtasks.util.AlarmScheduler(applicationContext)

        return withContext(Dispatchers.IO) {
            val token = container.tokenManager.accessToken.first()
            if (token == null) {
                Log.d("SyncWorker", "No access token found, skipping sync.")
                return@withContext Result.failure()
            }
            try {
                // PHASE 1: PULL & COMPARE (Last Write Wins)
                Log.d("SyncWorker", "Fetching remote tasks...")
                val remoteTasks = taskApiService.getTasks()
                Log.d("SyncWorker", "Fetched ${remoteTasks.size} remote tasks")

                val remoteTaskIds = remoteTasks.map { it.uuid }.toSet()

                val localTasks = taskDao.getAllTasksSync()
                val localTasksMap = localTasks.associateBy { it.uuid }
                val finalTasksToUpsert = mutableListOf<Task>()
                val finalTasksToDelete = mutableListOf<Task>()

                for (remoteTask in remoteTasks) {
                    val local = localTasksMap[remoteTask.uuid]
                    if (local == null || (remoteTask.modificationTime > local.modificationTime && local.isSynced)) {
                        finalTasksToUpsert.add(remoteTask.toEntity().copy(isSynced = true))
                    }
                }

                // PHASE 2: PUSH LOCAL CHANGES
                val pendingTasks = taskDao.getUnsyncedTasks()
                Log.d("SyncWorker", "Found ${pendingTasks.size} unsynced tasks to push.")

                for (task in pendingTasks) {
                    if (task.isDeleted) continue
                    try {
                        val networkTask = task.toNetwork()
                        val serverResponse = if (remoteTaskIds.contains(task.uuid)) {
                            taskApiService.updateTask(task.uuid, networkTask)
                        } else {
                            taskApiService.createTask(networkTask)
                        }
                        // Log.d("asiradnan", networkTask.toString())
                        // Log.d("asiradnan", serverResponse.toString())

                        if (task.uuid != serverResponse.uuid) {
                            // Log.d(
                            //     "asiradnan",
                            //     "UUID changed from ${task.uuid} to ${serverResponse.uuid}"
                            // )
                            finalTasksToDelete.add(task)
                        }
                        finalTasksToUpsert.add(serverResponse.toEntity().copy(isSynced = true))
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        if (e is HttpException && (e.code() == 401 || e.code() == 403)) {
                            throw e // Rethrow to trigger outer logout logic
                        }
                        Log.e("SyncWorker", "Failed to sync task ${task.uuid}: ${e.message}")
                    }
                }

                // PHASE 3: PUSH DELETIONS
                val tasksToDelete = taskDao.getTasksToDelete()
                for (task in tasksToDelete) {
                    try {
                        taskApiService.deleteTask(task.uuid)
                        finalTasksToDelete.add(task)
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        if (e is HttpException && (e.code() == 401 || e.code() == 403)) {
                            throw e // Rethrow to trigger outer logout logic
                        }
                        if (e is HttpException && e.code() == 404) {
                            finalTasksToDelete.add(task)
                        }
                        Log.e("SyncWorker", "Failed to delete task ${task.uuid} on server")
                    }
                }

                // PHASE 4: PULL DELETIONS
                for (localTask in localTasks) {
                    if (localTask.isSynced && !remoteTaskIds.contains(localTask.uuid)) {
                        finalTasksToDelete.add(localTask)
                    }
                }

                // Apply all changes in a single transaction
                if (finalTasksToUpsert.isNotEmpty() || finalTasksToDelete.isNotEmpty()) {
                    val uniqueDeletes = finalTasksToDelete.distinctBy { it.uuid }
                    val deleteUuids = uniqueDeletes.map { it.uuid }.toSet()
                    val uniqueUpserts =
                        finalTasksToUpsert.distinctBy { it.uuid }.filter { it.uuid !in deleteUuids }

                    taskDao.applySyncChanges(uniqueUpserts, uniqueDeletes)

                    // Update alarms for synced tasks
                    uniqueUpserts.forEach { alarmScheduler.scheduleTaskNotification(it) }
                    uniqueDeletes.forEach { alarmScheduler.cancelTaskNotification(it) }
                }

                container.userPreferencesManager.saveLastSyncTime(System.currentTimeMillis())

                Result.success()
            } catch (e: CancellationException) {
                Log.d("SyncWorker", "SyncWorker cancelled")
                throw e
            } catch (e: HttpException) {
                Log.e("SyncWorker", "HttpException in sync: ${e.code()}", e)
                if (e.code() == 401) {
                    // Token is truly dead (refresh failed), confirm logout
                    container.authRepository.logout()
                    return@withContext Result.failure()
                }
                if (e.code() == 403) {
                    // Permission denied, but token is valid. DO NOT log out.
                    return@withContext Result.failure()
                }
                Result.retry()
            } catch (e: IOException) {
                Log.e("SyncWorker", "IOException in sync", e)
                Result.retry() // Retry on network errors
            } catch (e: Exception) {
                Log.e("SyncWorker", "Unknown exception in sync", e)
                Result.failure() // Permanent failure for unknown errors
            }
        }
    }
}