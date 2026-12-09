package com.asiradnan.asirtasks.worker

import com.asiradnan.asirtasks.auth.data.TokenManager
import com.asiradnan.asirtasks.data.Task
import com.asiradnan.asirtasks.data.TaskDAO
import com.asiradnan.asirtasks.data.UserPreferencesManager
import com.asiradnan.asirtasks.network.AsirTasksApiService
import com.asiradnan.asirtasks.network.NetworkTask
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

class SyncEngineTest {

    @Test
    fun transientRefreshFailure401_retriesAndPreservesAllLocalTasks() = runBlocking {
        val localUnsynced = Task(
            uuid = "local-1",
            name = "Important offline task",
            date = null,
            time = null,
            modificationTime = 1000L,
            isSynced = false
        )
        val dao = InMemoryTaskDao(listOf(localUnsynced))
        val tokenManager =
            FakeTokenManager(access = "still-present-token", refresh = "refresh-token")
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(
            onGetTasks = { throw httpException(401) }
        )

        val outcome = SyncEngine(dao, api, tokenManager, prefs).sync()

        assertEquals(SyncOutcome.RETRY, outcome)
        assertFalse(prefs.sessionExpiredState.value)
        assertEquals(1, dao.getAllTasksSync().size)
        assertEquals("Important offline task", dao.getAllTasksSync().first().name)
    }

    @Test
    fun confirmedExpiredRefreshToken401_marksSessionExpiredWithoutWipingLocalTasks() = runBlocking {
        val localUnsynced = Task(
            uuid = "local-1",
            name = "Offline work that must survive",
            date = null,
            time = null,
            modificationTime = 1000L,
            isSynced = false
        )
        val dao = InMemoryTaskDao(listOf(localUnsynced))
        val tokenManager = FakeTokenManager(access = "expired-token", refresh = "dead-refresh")
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(
            onGetTasks = {
                // Simulates TokenAuthenticator clearing tokens after server rejected refresh token.
                tokenManager.clearTokens()
                throw httpException(401)
            }
        )

        val outcome = SyncEngine(dao, api, tokenManager, prefs).sync()

        assertEquals(SyncOutcome.SESSION_EXPIRED, outcome)
        assertTrue(prefs.sessionExpiredState.value)
        // Local tasks must NEVER be wiped on session expiry.
        assertEquals(1, dao.getAllTasksSync().size)
        assertEquals("Offline work that must survive", dao.getAllTasksSync().first().name)
    }

    @Test
    fun concurrentLocalEditDuringInFlightUpdate_isNotOverwritten() = runBlocking {
        val initial = Task(
            uuid = "t-1",
            name = "Version 1",
            date = null,
            time = null,
            modificationTime = 1000L,
            isSynced = false
        )
        val dao = InMemoryTaskDao(listOf(initial))
        val tokenManager = FakeTokenManager("access", "refresh")
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(
            onGetTasks = {
                listOf(
                    NetworkTask(
                        uuid = "t-1",
                        name = "Old server",
                        date = null,
                        time = null,
                        modificationTime = 500L
                    )
                )
            },
            onUpdateTask = { _, body ->
                // User edits the task locally while HTTP PUT is in flight!
                dao.update(
                    initial.copy(
                        name = "Version 2 (concurrent edit)",
                        modificationTime = 2000L,
                        isSynced = false
                    )
                )
                body
            }
        )

        val outcome = SyncEngine(dao, api, tokenManager, prefs, nowProvider = { 5000L }).sync()

        assertEquals(SyncOutcome.SUCCESS_NEEDS_FOLLOW_UP, outcome)
        assertNull(prefs.lastSyncTimeState.value)
        val stored = dao.getAllTasksSync().single()
        assertEquals("Version 2 (concurrent edit)", stored.name)
        assertEquals(2000L, stored.modificationTime)
        assertFalse(stored.isSynced)
    }

    @Test
    fun concurrentLocalEditDuringCreateWithServerUuidReplacement_migratesEditWithoutDuplicate() =
        runBlocking {
            val localCreated = Task(
                uuid = "local-uuid",
                name = "Draft v1",
                date = null,
                time = null,
                modificationTime = 1000L,
                isSynced = false
            )
            val dao = InMemoryTaskDao(listOf(localCreated))
            val tokenManager = FakeTokenManager("access", "refresh")
            val prefs = FakeUserPreferencesManager()
            val api = FakeApiService(
                onGetTasks = { emptyList() },
                onCreateTask = { body ->
                    // User edits while POST is in flight!
                    dao.update(
                        localCreated.copy(
                            name = "Draft v2",
                            modificationTime = 2000L,
                            isSynced = false
                        )
                    )
                    body.copy(uuid = "server-uuid")
                }
            )

            val outcome = SyncEngine(dao, api, tokenManager, prefs).sync()

            assertEquals(SyncOutcome.SUCCESS_NEEDS_FOLLOW_UP, outcome)
            val all = dao.getAllTasksSync()
            assertEquals(1, all.size)
            assertEquals("server-uuid", all.single().uuid)
            assertEquals("Draft v2", all.single().name)
            assertFalse(all.single().isSynced)
        }

    @Test
    fun concurrentLocalEditDuringRemoteDeletePull_preventsDeletingEditedTask() = runBlocking {
        val syncedTask = Task(
            uuid = "t-1",
            name = "Original",
            date = null,
            time = null,
            modificationTime = 1000L,
            isSynced = true
        )
        val dao = InMemoryTaskDao(listOf(syncedTask))
        val tokenManager = FakeTokenManager("access", "refresh")
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(
            onGetTasks = {
                // Task was deleted remotely, so server returns empty list; meanwhile user edits it locally!
                dao.update(
                    syncedTask.copy(
                        name = "Edited while syncing",
                        modificationTime = 2000L,
                        isSynced = false
                    )
                )
                emptyList()
            }
        )

        val outcome = SyncEngine(dao, api, tokenManager, prefs).sync()

        assertEquals(SyncOutcome.SUCCESS_NEEDS_FOLLOW_UP, outcome)
        val stored = dao.getAllTasksSync().single()
        assertEquals("Edited while syncing", stored.name)
        assertFalse(stored.isSynced)
    }

    @Test
    fun partialPushFailure_commitsSucceededTaskAndReturnsRetryWithoutAdvancingLastSyncTime() =
        runBlocking {
            val taskOk = Task(
                uuid = "ok-1",
                name = "Will succeed",
                date = null,
                time = null,
                modificationTime = 1000L,
                isSynced = false
            )
            val taskFail = Task(
                uuid = "fail-2",
                name = "Will fail",
                date = null,
                time = null,
                modificationTime = 1001L,
                isSynced = false
            )
            val dao = InMemoryTaskDao(listOf(taskOk, taskFail))
            val tokenManager = FakeTokenManager("access", "refresh")
            val prefs = FakeUserPreferencesManager()
            val api = FakeApiService(
                onGetTasks = { emptyList() },
                onCreateTask = { body ->
                    if (body.uuid == "fail-2") throw IOException("Connection reset")
                    body
                }
            )

            val outcome = SyncEngine(dao, api, tokenManager, prefs, nowProvider = { 9999L }).sync()

            assertEquals(SyncOutcome.RETRY, outcome)
            assertNull(prefs.lastSyncTimeState.value)
            val byId = dao.getAllTasksSync().associateBy { it.uuid }
            assertTrue(byId.getValue("ok-1").isSynced)
            assertFalse(byId.getValue("fail-2").isSynced)
        }

    @Test
    fun unauthenticatedSync_skipsWithoutNetworkCalls() = runBlocking {
        var apiCalled = false
        val dao = InMemoryTaskDao(emptyList())
        val tokenManager = FakeTokenManager(access = null, refresh = null)
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(onGetTasks = { apiCalled = true; emptyList() })

        val outcome = SyncEngine(dao, api, tokenManager, prefs).sync()

        assertEquals(SyncOutcome.SKIPPED_UNAUTHENTICATED, outcome)
        assertFalse(apiCalled)
    }

    @Test
    fun cleanFullSync_advancesLastSyncTimeAndReturnsSuccess() = runBlocking {
        val pending = Task(
            uuid = "t-1",
            name = "Sync me",
            date = null,
            time = null,
            modificationTime = 1000L,
            isSynced = false
        )
        val dao = InMemoryTaskDao(listOf(pending))
        val tokenManager = FakeTokenManager("access", "refresh")
        val prefs = FakeUserPreferencesManager()
        val api = FakeApiService(
            onGetTasks = { emptyList() },
            onCreateTask = { it }
        )

        val outcome = SyncEngine(dao, api, tokenManager, prefs, nowProvider = { 12345L }).sync()

        assertEquals(SyncOutcome.SUCCESS, outcome)
        assertEquals(12345L, prefs.lastSyncTimeState.value)
        assertNotNull(dao.getAllTasksSync().singleOrNull { it.uuid == "t-1" && it.isSynced })
    }

    private fun httpException(code: Int): HttpException =
        HttpException(
            Response.error<Any>(
                code,
                "".toResponseBody("application/json".toMediaType())
            )
        )
}

private class InMemoryTaskDao(initial: List<Task>) : TaskDAO {
    private val store = MutableStateFlow(initial.associateBy { it.uuid })

    override fun getAllTasks(): Flow<List<Task>> =
        store.map { map -> map.values.filter { !it.isDeleted } }

    override fun getTask(uuid: String): Flow<Task?> = store.map { it[uuid] }

    override suspend fun getTaskSync(uuid: String): Task? = store.value[uuid]

    override suspend fun insert(task: Task) {
        store.value = store.value + (task.uuid to task)
    }

    override suspend fun upsertAll(tasks: List<Task>) {
        store.value = store.value + tasks.associateBy { it.uuid }
    }

    override suspend fun update(task: Task) {
        store.value = store.value + (task.uuid to task)
    }

    override suspend fun delete(task: Task) {
        store.value = store.value - task.uuid
    }

    override suspend fun deleteAll(tasks: List<Task>) {
        store.value = store.value - tasks.map { it.uuid }.toSet()
    }

    override suspend fun getUnsyncedTasks(): List<Task> = store.value.values.filter { !it.isSynced }

    override fun getUnsyncedTasksCountStream(): Flow<Int> =
        store.map { map -> map.values.count { !it.isSynced } }

    override suspend fun getAllTasksSync(): List<Task> = store.value.values.toList()

    override suspend fun getTasksToDelete(): List<Task> = store.value.values.filter { it.isDeleted }

    override suspend fun clearAllTasks() {
        store.value = emptyMap()
    }
}

private class FakeApiService(
    private val onGetTasks: suspend () -> List<NetworkTask> = { emptyList() },
    private val onCreateTask: suspend (NetworkTask) -> NetworkTask = { it },
    private val onUpdateTask: suspend (String, NetworkTask) -> NetworkTask = { _, t -> t },
    private val onDeleteTask: suspend (String) -> Unit = {}
) : AsirTasksApiService {
    override suspend fun getTasks(): List<NetworkTask> = onGetTasks()
    override suspend fun createTask(task: NetworkTask): NetworkTask = onCreateTask(task)
    override suspend fun updateTask(taskId: String, task: NetworkTask): NetworkTask =
        onUpdateTask(taskId, task)

    override suspend fun deleteTask(taskId: String) = onDeleteTask(taskId)
}

private class FakeTokenManager(access: String?, refresh: String?) : TokenManager {
    private val accessState = MutableStateFlow(access)
    private val refreshState = MutableStateFlow(refresh)
    override val accessToken: Flow<String?> = accessState
    override val refreshToken: Flow<String?> = refreshState

    override suspend fun saveTokens(accessToken: String, refreshToken: String?) {
        accessState.value = accessToken
        if (refreshToken != null) refreshState.value = refreshToken
    }

    override suspend fun clearTokens() {
        accessState.value = null
        refreshState.value = null
    }
}

private class FakeUserPreferencesManager : UserPreferencesManager {
    val lastSyncTimeState = MutableStateFlow<Long?>(null)
    val darkModeState = MutableStateFlow<Boolean?>(null)
    val sessionExpiredState = MutableStateFlow(false)

    override val lastSyncTime: Flow<Long?> = lastSyncTimeState
    override val isDarkMode: Flow<Boolean?> = darkModeState
    override val isSessionExpired: Flow<Boolean> = sessionExpiredState

    override suspend fun saveLastSyncTime(time: Long) {
        lastSyncTimeState.value = time
    }

    override suspend fun clearLastSyncTime() {
        lastSyncTimeState.value = null
    }

    override suspend fun setTheme(isDark: Boolean) {
        darkModeState.value = isDark
    }

    override suspend fun setSessionExpired(expired: Boolean) {
        sessionExpiredState.value = expired
    }
}
