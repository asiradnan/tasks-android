package com.asiradnan.asirtasks.data

import android.content.Context
import android.util.Log
import com.asiradnan.asirtasks.auth.data.TokenManager
import com.asiradnan.asirtasks.util.AlarmScheduler
import com.asiradnan.asirtasks.worker.SyncScheduler
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class DefaultTasksRepository(
    private val taskDao: TaskDAO,
    private val tokenManager: TokenManager,
    private val context: Context
) : TasksRepository {

    private val alarmScheduler = AlarmScheduler(context)

    override fun getAllTasksStream(): Flow<List<Task>> = taskDao.getAllTasks()

    override fun getTaskStream(uuid: String): Flow<Task?> = taskDao.getTask(uuid)

    override fun getUnsyncedTasksCountStream(): Flow<Int> = taskDao.getUnsyncedTasksCountStream()

    override suspend fun addTask(task: Task) {
        val newTask = task.copy(isSynced = false, modificationTime = System.currentTimeMillis())
        taskDao.insert(newTask)
        alarmScheduler.scheduleTaskNotification(newTask)
        refreshTasksFromServer()
    }

    override suspend fun updateTask(task: Task) {
        val updatedTask = task.copy(
            modificationTime = System.currentTimeMillis(),
            isSynced = false
        )
        taskDao.update(updatedTask)
        alarmScheduler.scheduleTaskNotification(updatedTask)
        refreshTasksFromServer()
    }

    override suspend fun deleteTask(task: Task) {
        val deletedTask = task.copy(
            isDeleted = true,
            isSynced = false,
            modificationTime = System.currentTimeMillis()
        )
        taskDao.update(deletedTask)
        alarmScheduler.cancelTaskNotification(deletedTask)
        refreshTasksFromServer()
    }

    override suspend fun markTaskCompletedById(uuid: String): Boolean {
        val existing = taskDao.getTaskSync(uuid) ?: return false
        if (existing.isDeleted || existing.isCompleted) return false
        updateTask(existing.copy(isCompleted = true))
        return true
    }

    override suspend fun refreshTasksFromServer(isUserInitiated: Boolean) {
        try {
            if (tokenManager.accessToken.first() == null) {
                return
            }
            SyncScheduler.enqueueOneTimeSync(context, isUserInitiated = isUserInitiated)
        } catch (e: Exception) {
            Log.e("DefaultTasksRepository", "Failed to enqueue sync", e)
        }
    }
}
