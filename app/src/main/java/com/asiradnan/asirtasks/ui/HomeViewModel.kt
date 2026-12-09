package com.asiradnan.asirtasks.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.asiradnan.asirtasks.auth.data.AuthRepository
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.data.TasksRepository
import com.asiradnan.asirtasks.data.UserPreferencesManager
import com.asiradnan.asirtasks.util.NetworkConnectivityObserver
import com.asiradnan.asirtasks.util.TaskSection
import com.asiradnan.asirtasks.util.classifyTaskSection
import com.asiradnan.asirtasks.util.todayMidnightMillis
import com.asiradnan.asirtasks.worker.SyncScheduler
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.ZoneId

data class TaskSectionGroup(
    val section: TaskSection,
    val tasks: List<Task>
)

data class HomeUiState(
    val sections: List<TaskSectionGroup> = emptyList(),
    val completedTasks: List<Task> = emptyList(),
    val totalTaskCount: Int = 0,
    val activeTaskCount: Int = 0,
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

data class HomeSnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null
)

/**
 * Pure partitioning helper used by [HomeViewModel] and verified by unit tests.
 */
fun buildHomeUiState(
    allTasks: List<Task>,
    searchQuery: String,
    nowMillis: Long = System.currentTimeMillis(),
    zoneId: ZoneId = ZoneId.systemDefault()
): HomeUiState {
    val trimmedQuery = searchQuery.trim()
    val filtered = if (trimmedQuery.isEmpty()) {
        allTasks
    } else {
        allTasks.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
    }

    val active = filtered.filter { !it.isCompleted }
    val completed = filtered
        .filter { it.isCompleted }
        .sortedByDescending { it.modificationTime }

    val grouped = active.groupBy { task ->
        classifyTaskSection(task.date, task.time, nowMillis, zoneId)
    }

    val orderedSections = listOf(
        TaskSection.OVERDUE,
        TaskSection.TODAY,
        TaskSection.TOMORROW,
        TaskSection.UPCOMING,
        TaskSection.NO_DATE
    ).mapNotNull { section ->
        val items = grouped[section].orEmpty()
        if (items.isNotEmpty()) TaskSectionGroup(section, items) else null
    }

    return HomeUiState(
        sections = orderedSections,
        completedTasks = completed,
        totalTaskCount = allTasks.size,
        activeTaskCount = active.size,
        searchQuery = searchQuery,
        isLoading = false
    )
}

class HomeViewModel(
    private val tasksRepository: TasksRepository,
    private val authRepository: AuthRepository,
    private val userPreferencesManager: UserPreferencesManager,
    private val workManager: WorkManager,
    private val connectivityObserver: NetworkConnectivityObserver
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /**
     * Optimistic in-flight completion overrides keyed by task UUID.
     * Owned by ViewModel so scrolling away or double-tapping never loses a toggle.
     */
    private val _pendingToggleOverrides = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val pendingToggleOverrides: StateFlow<Map<String, Boolean>> =
        _pendingToggleOverrides.asStateFlow()

    private val pendingToggleJobs = mutableMapOf<String, Job>()

    val isRefreshing: StateFlow<Boolean> = combine(
        workManager.getWorkInfosByTagFlow(SyncScheduler.MANUAL_REFRESH_TAG),
        connectivityObserver.isConnected
    ) { infoList, online ->
        online && infoList.any { info ->
            info.state == WorkInfo.State.RUNNING
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
        initialValue = false
    )

    private val _snackbarEvents = MutableSharedFlow<HomeSnackbarEvent>(extraBufferCapacity = 4)
    val snackbarEvents = _snackbarEvents.asSharedFlow()

    val unsyncedCount: StateFlow<Int> = tasksRepository.getUnsyncedTasksCountStream()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
            initialValue = 0
        )

    val isLoggedIn: StateFlow<Boolean> = authRepository.isLoggedIn.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
        false
    )

    val isOnline: StateFlow<Boolean> = connectivityObserver.isConnected

    val isDarkMode: StateFlow<Boolean?> = userPreferencesManager.isDarkMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(TIMEOUT_MILLIS), null)

    val homeUiState: StateFlow<HomeUiState> = combine(
        tasksRepository.getAllTasksStream(),
        _searchQuery
    ) { tasks, query ->
        buildHomeUiState(allTasks = tasks, searchQuery = query)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
        initialValue = HomeUiState(isLoading = true)
    )

    private val isSyncing = workManager
        .getWorkInfosByTagFlow(SyncScheduler.SYNC_TAG)
        .map { infoList ->
            infoList.any { it.state == WorkInfo.State.RUNNING }
        }

    private val authState = combine(
        authRepository.isLoggedIn,
        userPreferencesManager.isSessionExpired
    ) { loggedIn, sessionExpired -> loggedIn to sessionExpired }

    val syncStatus: StateFlow<SyncStatus> = combine(
        authState,
        userPreferencesManager.lastSyncTime,
        isSyncing,
        connectivityObserver.isConnected,
        tasksRepository.getUnsyncedTasksCountStream()
    ) { (loggedIn, sessionExpired), lastSync, syncing, online, pendingCount ->
        when {
            !loggedIn && sessionExpired -> SyncStatus.SessionExpired
            !loggedIn -> SyncStatus.NotLoggedIn
            !online -> SyncStatus.Offline
            syncing -> SyncStatus.Syncing
            pendingCount > 0 -> SyncStatus.Unsynced(pendingCount)
            else -> SyncStatus.Synced(lastSync ?: 0L)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(TIMEOUT_MILLIS),
        initialValue = SyncStatus.Offline
    )

    init {
        viewModelScope.launch {
            authRepository.isLoggedIn.collect { loggedIn ->
                if (loggedIn) {
                    refreshTasks(isUserInitiated = false)
                }
            }
        }
        // Automatically flush pending unsynced tasks when connectivity returns.
        viewModelScope.launch {
            combine(
                connectivityObserver.isConnected,
                authRepository.isLoggedIn,
                tasksRepository.getUnsyncedTasksCountStream()
            ) { online, loggedIn, pending ->
                online && loggedIn && pending > 0
            }
                .distinctUntilChanged()
                .collect { shouldAutoSync ->
                    if (shouldAutoSync) {
                        tasksRepository.refreshTasksFromServer(isUserInitiated = false)
                    }
                }
        }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun clearSearch() {
        _searchQuery.value = ""
    }

    fun refreshTasks(isUserInitiated: Boolean = true) {
        viewModelScope.launch {
            if (isUserInitiated) {
                val loggedIn = authRepository.isLoggedIn.first()
                if (!loggedIn) {
                    _snackbarEvents.emit(
                        HomeSnackbarEvent(message = "Log in to sync tasks across devices")
                    )
                    return@launch
                }
                if (!connectivityObserver.isConnected.value) {
                    _snackbarEvents.emit(HomeSnackbarEvent(message = "No internet connection"))
                    return@launch
                }
            }
            try {
                tasksRepository.refreshTasksFromServer(isUserInitiated = isUserInitiated)
            } catch (e: Exception) {
                _snackbarEvents.emit(
                    HomeSnackbarEvent(message = "Sync failed: ${e.localizedMessage ?: "Unknown error"}")
                )
            }
        }
    }

    fun cancelSync() {
        workManager.cancelUniqueWork(SyncScheduler.ONE_TIME_SYNC_NAME)
    }

    /**
     * Toggles task completion with ViewModel-scoped animation delay so scrolling away
     * never loses the edit and rapid double-taps cancel cleanly.
     */
    fun toggleTaskCompletion(task: Task, isCompleted: Boolean, immediate: Boolean = false) {
        pendingToggleJobs[task.uuid]?.cancel()

        // If user tapped back to the original persisted state before commit, cancel cleanly.
        if (task.isCompleted == isCompleted && !immediate) {
            pendingToggleJobs.remove(task.uuid)
            _pendingToggleOverrides.update { it - task.uuid }
            return
        }

        _pendingToggleOverrides.update { it + (task.uuid to isCompleted) }

        pendingToggleJobs[task.uuid] = viewModelScope.launch {
            if (!immediate) {
                delay(COMPLETION_ANIMATION_DELAY_MS)
            }
            tasksRepository.updateTask(task.copy(isCompleted = isCompleted))
            _pendingToggleOverrides.update { it - task.uuid }
            pendingToggleJobs.remove(task.uuid)

            val label = if (isCompleted) "Task completed" else "Marked incomplete"
            _snackbarEvents.emit(
                HomeSnackbarEvent(
                    message = label,
                    actionLabel = "Undo",
                    onAction = {
                        viewModelScope.launch {
                            tasksRepository.updateTask(task.copy(isCompleted = !isCompleted))
                        }
                    }
                )
            )
        }
    }

    fun quickAddTask(name: String, date: Long?, time: Long?) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val normalizedDate = if (time != null && date == null) todayMidnightMillis() else date
        viewModelScope.launch {
            tasksRepository.addTask(
                Task(
                    name = trimmed,
                    date = normalizedDate,
                    time = time
                )
            )
        }
    }

    fun toggleTheme(currentlyActive: Boolean) {
        viewModelScope.launch {
            userPreferencesManager.setTheme(!currentlyActive)
        }
    }

    fun logout() {
        viewModelScope.launch {
            authRepository.logout()
            _snackbarEvents.emit(HomeSnackbarEvent(message = "Logged out successfully"))
        }
    }

    companion object {
        private const val TIMEOUT_MILLIS = 5_000L
        private const val COMPLETION_ANIMATION_DELAY_MS = 240L
    }
}

sealed class SyncStatus {
    object NotLoggedIn : SyncStatus()
    object SessionExpired : SyncStatus()
    object Syncing : SyncStatus()
    object Offline : SyncStatus()
    data class Unsynced(val count: Int) : SyncStatus()
    data class Synced(val lastSyncTime: Long) : SyncStatus()
}
