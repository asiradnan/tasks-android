package com.asiradnan.asirtasks.worker

import com.asiradnan.asirtasks.auth.data.TokenManager
import com.asiradnan.asirtasks.data.SyncDeleteCandidate
import com.asiradnan.asirtasks.data.SyncUpsertCandidate
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.data.TaskDAO
import com.asiradnan.asirtasks.data.UserPreferencesManager
import com.asiradnan.asirtasks.network.AsirTasksApiService
import com.asiradnan.asirtasks.network.toEntity
import com.asiradnan.asirtasks.network.toNetwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import retrofit2.HttpException
import java.io.IOException

enum class SyncOutcome {
    SUCCESS,
    SUCCESS_NEEDS_FOLLOW_UP,
    SKIPPED_UNAUTHENTICATED,
    RETRY,
    SESSION_EXPIRED,
    FAILURE
}

/**
 * Pure, unit-testable bidirectional sync engine.
 *
 * Guarantees:
 * 1. Never wipes local tasks on 401/session expiry or transient token-refresh failures.
 * 2. Distinguishes transient refresh failures (tokens still present -> RETRY) from confirmed
 *    expired refresh tokens (tokens cleared by TokenAuthenticator -> SESSION_EXPIRED).
 * 3. Uses snapshot + optimistic concurrency commit in Room so edits/deletes made while HTTP
 *    calls are in flight are never overwritten or lost.
 * 4. Tracks partial push/delete failures and returns RETRY instead of silently succeeding.
 */
class SyncEngine(
    private val taskDao: TaskDAO,
    private val taskApiService: AsirTasksApiService,
    private val tokenManager: TokenManager,
    private val userPreferencesManager: UserPreferencesManager,
    private val nowProvider: () -> Long = { System.currentTimeMillis() },
    private val onTasksApplied: (appliedUpserts: List<Task>, appliedDeletes: List<Task>) -> Unit = { _, _ -> },
    private val logError: (String, Throwable?) -> Unit = { _, _ -> }
) {
    suspend fun sync(): SyncOutcome {
        val token = tokenManager.accessToken.first()
        if (token == null) {
            return SyncOutcome.SKIPPED_UNAUTHENTICATED
        }

        return try {
            // Snapshot local DB before network I/O so we can detect concurrent local edits at commit time.
            val localTasksBefore = taskDao.getAllTasksSync()
            val localTasksMap = localTasksBefore.associateBy { it.uuid }

            // PHASE 1: PULL REMOTE TASKS
            val remoteTasks = taskApiService.getTasks()
            val remoteTaskIds = remoteTasks.map { it.uuid }.toSet()

            val upsertCandidates = mutableListOf<SyncUpsertCandidate>()
            val deleteCandidates = mutableListOf<SyncDeleteCandidate>()
            var hasRetryableFailure = false
            var hasPermanentFailure = false

            for (remoteTask in remoteTasks) {
                val local = localTasksMap[remoteTask.uuid]
                if (local == null) {
                    upsertCandidates.add(
                        SyncUpsertCandidate(
                            task = remoteTask.toEntity().copy(isSynced = true),
                            expectedLocalModTime = null
                        )
                    )
                } else if (remoteTask.modificationTime > local.modificationTime && local.isSynced && !local.isDeleted) {
                    upsertCandidates.add(
                        SyncUpsertCandidate(
                            task = remoteTask.toEntity().copy(isSynced = true),
                            expectedLocalModTime = local.modificationTime
                        )
                    )
                }
            }

            // PHASE 2: PUSH PENDING LOCAL CREATES/UPDATES FROM SNAPSHOT
            val pendingTasks = localTasksBefore.filter { !it.isSynced && !it.isDeleted }
            for (task in pendingTasks) {
                try {
                    val networkTask = task.toNetwork()
                    val serverResponse = if (remoteTaskIds.contains(task.uuid)) {
                        taskApiService.updateTask(task.uuid, networkTask)
                    } else {
                        taskApiService.createTask(networkTask)
                    }
                    upsertCandidates.add(
                        SyncUpsertCandidate(
                            task = serverResponse.toEntity().copy(isSynced = true),
                            expectedLocalModTime = task.modificationTime,
                            replacedOldUuid = if (task.uuid != serverResponse.uuid) task.uuid else null
                        )
                    )
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (e is HttpException && e.code() == 401) throw e
                    if (isRetryableError(e)) {
                        hasRetryableFailure = true
                    } else {
                        hasPermanentFailure = true
                    }
                    logError("Failed to sync task ${task.uuid}: ${e.message}", e)
                }
            }

            // PHASE 3: PUSH LOCAL DELETIONS FROM SNAPSHOT
            val tasksToDelete = localTasksBefore.filter { it.isDeleted }
            for (task in tasksToDelete) {
                try {
                    taskApiService.deleteTask(task.uuid)
                    deleteCandidates.add(
                        SyncDeleteCandidate(
                            uuid = task.uuid,
                            expectedLocalModTime = task.modificationTime
                        )
                    )
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    if (e is HttpException && e.code() == 401) throw e
                    if (e is HttpException && e.code() == 404) {
                        deleteCandidates.add(
                            SyncDeleteCandidate(
                                uuid = task.uuid,
                                expectedLocalModTime = task.modificationTime
                            )
                        )
                    } else {
                        if (isRetryableError(e)) {
                            hasRetryableFailure = true
                        } else {
                            hasPermanentFailure = true
                        }
                        logError("Failed to delete task ${task.uuid} on server", e)
                    }
                }
            }

            // PHASE 4: PULL REMOTE DELETIONS
            for (localTask in localTasksBefore) {
                if (localTask.isSynced && !localTask.isDeleted && !remoteTaskIds.contains(localTask.uuid)) {
                    deleteCandidates.add(
                        SyncDeleteCandidate(
                            uuid = localTask.uuid,
                            expectedLocalModTime = localTask.modificationTime
                        )
                    )
                }
            }

            // PHASE 5: ATOMIC CONCURRENCY-SAFE COMMIT
            val applyResult = if (upsertCandidates.isNotEmpty() || deleteCandidates.isNotEmpty()) {
                taskDao.applySyncChangesSafely(upsertCandidates, deleteCandidates).also { result ->
                    if (result.appliedUpserts.isNotEmpty() || result.appliedDeletes.isNotEmpty()) {
                        onTasksApplied(result.appliedUpserts, result.appliedDeletes)
                    }
                }
            } else {
                null
            }

            val hadConcurrentLocalEdits = applyResult?.hadConcurrentLocalEdits == true

            // Only advance lastSyncTime when all pending changes synced cleanly.
            if (!hasRetryableFailure && !hasPermanentFailure && !hadConcurrentLocalEdits) {
                userPreferencesManager.saveLastSyncTime(nowProvider())
            }

            when {
                hasRetryableFailure -> SyncOutcome.RETRY
                hadConcurrentLocalEdits -> SyncOutcome.SUCCESS_NEEDS_FOLLOW_UP
                hasPermanentFailure -> SyncOutcome.FAILURE
                else -> SyncOutcome.SUCCESS
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            logError("HttpException in sync: ${e.code()}", e)
            when (e.code()) {
                401 -> {
                    // TokenAuthenticator clears tokens ONLY when the refresh token itself was
                    // rejected (400..403 / null). If accessToken is still present, the refresh
                    // failed due to a transient network/5xx error -> RETRY without losing data.
                    val tokenStillPresent = tokenManager.accessToken.first() != null
                    if (tokenStillPresent) {
                        SyncOutcome.RETRY
                    } else {
                        // Never wipe local Room tasks on session expiry; preserve them for re-login.
                        userPreferencesManager.setSessionExpired(true)
                        SyncOutcome.SESSION_EXPIRED
                    }
                }

                403 -> SyncOutcome.FAILURE
                408, 429, in 500..599 -> SyncOutcome.RETRY
                else -> SyncOutcome.FAILURE
            }
        } catch (e: IOException) {
            logError("IOException in sync", e)
            SyncOutcome.RETRY
        } catch (e: Exception) {
            logError("Unknown exception in sync", e)
            SyncOutcome.FAILURE
        }
    }

    private fun isRetryableError(e: Exception): Boolean = when (e) {
        is IOException -> true
        is HttpException -> e.code() == 408 || e.code() == 429 || e.code() in 500..599
        else -> false
    }
}
