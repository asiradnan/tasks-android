package com.asiradnan.asirtasks.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

data class SyncUpsertCandidate(
    val task: Task,
    val expectedLocalModTime: Long?,
    val replacedOldUuid: String? = null
)

data class SyncDeleteCandidate(
    val uuid: String,
    val expectedLocalModTime: Long
)

data class SyncApplyResult(
    val appliedUpserts: List<Task>,
    val appliedDeletes: List<Task>,
    val hadConcurrentLocalEdits: Boolean
)

@Dao
interface TaskDAO {
    @Query("SELECT * from tasks WHERE isDeleted = 0 ORDER BY date IS NULL ASC, date ASC, time IS NULL DESC, time ASC, modificationTime DESC, uuid ASC")
    fun getAllTasks(): Flow<List<Task>>

    @Query("SELECT * from tasks WHERE uuid = :uuid")
    fun getTask(uuid: String): Flow<Task?>

    @Query("SELECT * from tasks WHERE uuid = :uuid")
    suspend fun getTaskSync(uuid: String): Task?

    @Upsert
    suspend fun insert(task: Task)

    @Upsert
    suspend fun upsertAll(tasks: List<Task>)

    @Update
    suspend fun update(task: Task)

    @Delete
    suspend fun delete(task: Task)

    @Delete
    suspend fun deleteAll(tasks: List<Task>)

    @Transaction
    suspend fun applySyncChanges(upsertList: List<Task>, deleteList: List<Task>) {
        deleteAll(deleteList)
        upsertAll(upsertList)
    }

    /**
     * Atomically applies sync results using optimistic concurrency checks so edits or deletes
     * made by the user while network calls were in flight are never overwritten or lost.
     */
    @Transaction
    suspend fun applySyncChangesSafely(
        upsertCandidates: List<SyncUpsertCandidate>,
        deleteCandidates: List<SyncDeleteCandidate>
    ): SyncApplyResult {
        val currentMap = getAllTasksSync().associateBy { it.uuid }
        val deletesToApply = mutableListOf<Task>()
        val upsertsToApply = mutableListOf<Task>()
        var hadConcurrentLocalEdits = false

        val deletedUuids = mutableSetOf<String>()
        for (candidate in deleteCandidates.distinctBy { it.uuid }) {
            val current = currentMap[candidate.uuid] ?: continue
            if (current.modificationTime == candidate.expectedLocalModTime) {
                deletesToApply.add(current)
                deletedUuids.add(current.uuid)
            } else {
                hadConcurrentLocalEdits = true
            }
        }

        val handledUpsertUuids = mutableSetOf<String>()
        for (candidate in upsertCandidates) {
            val targetUuid = candidate.task.uuid
            if (targetUuid in deletedUuids || !handledUpsertUuids.add(targetUuid)) {
                continue
            }

            val oldUuid = candidate.replacedOldUuid
            if (oldUuid != null && oldUuid != targetUuid) {
                val currentOld = currentMap[oldUuid]
                if (currentOld == null) {
                    hadConcurrentLocalEdits = true
                    continue
                }
                if (currentOld.modificationTime == candidate.expectedLocalModTime && !currentOld.isDeleted) {
                    if (deletedUuids.add(oldUuid)) {
                        deletesToApply.add(currentOld)
                    }
                    upsertsToApply.add(candidate.task)
                } else {
                    // User modified or deleted the locally created task while POST was in flight.
                    // Migrate their latest state to the server-assigned UUID so no edit is lost
                    // and the next sync updates/deletes the server record instead of duplicating it.
                    if (deletedUuids.add(oldUuid)) {
                        deletesToApply.add(currentOld)
                    }
                    upsertsToApply.add(
                        currentOld.copy(
                            uuid = targetUuid,
                            isSynced = false
                        )
                    )
                    hadConcurrentLocalEdits = true
                }
            } else {
                val current = currentMap[targetUuid]
                if (current == null) {
                    if (candidate.expectedLocalModTime == null) {
                        upsertsToApply.add(candidate.task)
                    } else {
                        hadConcurrentLocalEdits = true
                    }
                } else {
                    if (candidate.expectedLocalModTime != null &&
                        current.modificationTime == candidate.expectedLocalModTime &&
                        !current.isDeleted
                    ) {
                        upsertsToApply.add(candidate.task)
                    } else {
                        hadConcurrentLocalEdits = true
                    }
                }
            }
        }

        if (deletesToApply.isNotEmpty()) {
            deleteAll(deletesToApply)
        }
        if (upsertsToApply.isNotEmpty()) {
            upsertAll(upsertsToApply)
        }

        return SyncApplyResult(
            appliedUpserts = upsertsToApply,
            appliedDeletes = deletesToApply,
            hadConcurrentLocalEdits = hadConcurrentLocalEdits
        )
    }

    @Query("SELECT * FROM tasks WHERE isSynced = 0")
    suspend fun getUnsyncedTasks(): List<Task>

    @Query("SELECT COUNT(*) FROM tasks WHERE isSynced = 0")
    fun getUnsyncedTasksCountStream(): Flow<Int>

    @Query("SELECT * FROM tasks")
    suspend fun getAllTasksSync(): List<Task>

    @Query("SELECT * FROM tasks WHERE isDeleted = 1")
    suspend fun getTasksToDelete(): List<Task>

    @Query("DELETE FROM tasks")
    suspend fun clearAllTasks()
}
