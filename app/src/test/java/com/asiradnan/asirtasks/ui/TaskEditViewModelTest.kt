package com.asiradnan.asirtasks.ui

import androidx.lifecycle.SavedStateHandle
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.data.TasksRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class TaskEditViewModelTest {

    @Test
    fun saveTaskImmediately_withNoChanges_doesNotTriggerPhantomUpdate() = runBlocking {
        val task = Task(uuid = "t-1", name = "Read only", date = null, time = null)
        val repo = RecordingTasksRepository(task)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TaskEditViewModel(
            savedStateHandle = SavedStateHandle(mapOf("taskId" to "t-1")),
            tasksRepository = repo,
            ioDispatcher = Dispatchers.Unconfined,
            externalScope = scope
        )

        vm.saveTaskImmediately()

        assertEquals(0, repo.updatedTasks.size)
        scope.cancel()
    }

    @Test
    fun deleteAfterPendingEdit_cancelsDebounceAndNeverResurrectsOnCleared() = runBlocking {
        val task = Task(uuid = "t-1", name = "To delete", date = null, time = null)
        val repo = RecordingTasksRepository(task)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TaskEditViewModel(
            savedStateHandle = SavedStateHandle(mapOf("taskId" to "t-1")),
            tasksRepository = repo,
            ioDispatcher = Dispatchers.Unconfined,
            externalScope = scope
        )

        vm.updateUiState(vm.taskUiState.taskDetails.copy(name = "Edited right before delete"))
        vm.deleteTask()

        // Invoke onCleared via reflection to simulate ViewModel teardown right after delete.
        val onClearedMethod = vm.javaClass.getDeclaredMethod("onCleared")
        onClearedMethod.isAccessible = true
        onClearedMethod.invoke(vm)

        // Wait past the 800ms debounce window to ensure nothing resurrects the deleted task.
        delay(950)

        assertEquals(1, repo.deletedTasks.size)
        assertEquals("t-1", repo.deletedTasks.single().uuid)
        assertEquals(0, repo.updatedTasks.size)
        scope.cancel()
    }

    @Test
    fun saveTaskImmediately_afterEdit_persistsOnceAndClearsDirtyState() = runBlocking {
        val task = Task(uuid = "t-1", name = "Initial", date = null, time = null)
        val repo = RecordingTasksRepository(task)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val vm = TaskEditViewModel(
            savedStateHandle = SavedStateHandle(mapOf("taskId" to "t-1")),
            tasksRepository = repo,
            ioDispatcher = Dispatchers.Unconfined,
            externalScope = scope
        )

        vm.updateUiState(vm.taskUiState.taskDetails.copy(name = "Updated"))
        vm.saveTaskImmediately()
        vm.saveTaskImmediately()

        assertEquals(1, repo.updatedTasks.size)
        assertEquals("Updated", repo.updatedTasks.single().name)
        scope.cancel()
    }
}

private class RecordingTasksRepository(initial: Task) : TasksRepository {
    private val tasks = MutableStateFlow(mapOf(initial.uuid to initial))
    val updatedTasks = mutableListOf<Task>()
    val deletedTasks = mutableListOf<Task>()

    override fun getAllTasksStream(): Flow<List<Task>> = tasks.map { it.values.toList() }
    override fun getTaskStream(uuid: String): Flow<Task?> = tasks.map { it[uuid] }
    override fun getUnsyncedTasksCountStream(): Flow<Int> = tasks.map { 0 }
    override suspend fun addTask(task: Task) {}
    override suspend fun updateTask(task: Task) {
        updatedTasks.add(task)
    }

    override suspend fun deleteTask(task: Task) {
        deletedTasks.add(task)
    }

    override suspend fun markTaskCompletedById(uuid: String): Boolean = false
    override suspend fun refreshTasksFromServer(isUserInitiated: Boolean) {}
}
