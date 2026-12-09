package com.asiradnan.asirtasks.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asiradnan.asirtasks.data.TasksRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

class TaskEditViewModel(
    savedStateHandle: SavedStateHandle,
    private val tasksRepository: TasksRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val externalScope: CoroutineScope? = null
) : ViewModel() {

    private val taskId: String = checkNotNull(savedStateHandle["taskId"])
    private val activeScope: CoroutineScope get() = externalScope ?: viewModelScope

    var taskUiState by mutableStateOf(TaskUiState())
        private set

    var isLoaded by mutableStateOf(false)
        private set

    private var initialTaskDetails: TaskDetails? = null
    private var isDeleted = false
    private var saveJob: Job? = null

    init {
        activeScope.launch {
            tasksRepository.getTaskStream(taskId)
                .filterNotNull()
                .first()
                .let { task ->
                    val details = task.toTaskDetails()
                    initialTaskDetails = details
                    taskUiState = TaskUiState(taskDetails = details, isEntryValid = true)
                    isLoaded = true
                }
        }
    }

    val hasUnsavedChanges: Boolean
        get() = !isDeleted && hasPendingChanges()

    private fun hasPendingChanges(): Boolean {
        val initial = initialTaskDetails ?: return false
        return taskUiState.taskDetails != initial
    }

    suspend fun updateTask() {
        if (isDeleted || !hasPendingChanges()) return
        val current = taskUiState.taskDetails
        if (validateInput(current)) {
            tasksRepository.updateTask(current.toTask())
            initialTaskDetails = current
        }
    }

    suspend fun deleteTask() {
        isDeleted = true
        saveJob?.cancel()
        saveJob = null
        val target = (initialTaskDetails ?: taskUiState.taskDetails).copy(uuid = taskId)
        tasksRepository.deleteTask(target.toTask())
    }

    suspend fun saveTaskImmediately() {
        saveJob?.cancel()
        saveJob = null
        if (isDeleted || !hasPendingChanges()) return
        val current = taskUiState.taskDetails
        if (validateInput(current)) {
            tasksRepository.updateTask(current.toTask())
            initialTaskDetails = current
        }
    }

    /**
     * Updates the [taskUiState] with the value provided in the argument and schedules a debounced save.
     */
    fun updateUiState(taskDetails: TaskDetails) {
        if (isDeleted) return
        taskUiState = TaskUiState(
            taskDetails = taskDetails,
            isEntryValid = validateInput(taskDetails)
        )

        saveJob?.cancel()
        if (!hasPendingChanges()) return

        saveJob = activeScope.launch {
            delay(800.milliseconds)
            updateTask()
        }
    }

    override fun onCleared() {
        super.onCleared()
        val hadPendingSave = saveJob?.isActive == true
        saveJob?.cancel()
        saveJob = null
        if (!isDeleted && hadPendingSave && hasPendingChanges() && validateInput(taskUiState.taskDetails)) {
            val taskToSave = taskUiState.taskDetails.toTask()
            CoroutineScope(ioDispatcher).launch {
                tasksRepository.updateTask(taskToSave)
            }
        }
    }

    private fun validateInput(uiState: TaskDetails = taskUiState.taskDetails): Boolean {
        return with(uiState) {
            name.isNotBlank()
        }
    }
}
