package com.asiradnan.asirtasks.auth.data

import android.content.Context
import com.asiradnan.asirtasks.auth.models.LoginRequest
import com.asiradnan.asirtasks.auth.network.AuthApiService
import com.asiradnan.asirtasks.data.TaskDAO
import com.asiradnan.asirtasks.data.UserPreferencesManager
import com.asiradnan.asirtasks.util.AlarmScheduler
import com.asiradnan.asirtasks.worker.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface AuthRepository {
    val isLoggedIn: Flow<Boolean>
    suspend fun login(loginRequest: LoginRequest): Result<Unit>
    suspend fun logout()
}

class DefaultAuthRepository(
    private val authApiService: AuthApiService,
    private val tokenManager: TokenManager,
    private val taskDao: TaskDAO,
    private val userPreferencesManager: UserPreferencesManager,
    private val context: Context
) : AuthRepository {
    override val isLoggedIn: Flow<Boolean> =
        tokenManager.accessToken.map { it != null }.distinctUntilChanged()

    override suspend fun login(loginRequest: LoginRequest): Result<Unit> {
        return try {
            val tokens = authApiService.login(loginRequest)
            tokenManager.saveTokens(tokens.accessToken, tokens.refreshToken)
            userPreferencesManager.setSessionExpired(false)
            SyncScheduler.schedulePeriodicSync(context)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    override suspend fun logout() {
        try {
            val alarmScheduler = AlarmScheduler(context)
            val tasks = taskDao.getAllTasksSync()
            tasks.forEach { alarmScheduler.cancelTaskNotification(it) }
        } catch (_: Exception) {
        }
        try {
            SyncScheduler.cancelAllSync(context)
        } catch (_: Exception) {
        }
        taskDao.clearAllTasks()
        userPreferencesManager.clearLastSyncTime()
        userPreferencesManager.setSessionExpired(false)
        tokenManager.clearTokens()
    }
}
