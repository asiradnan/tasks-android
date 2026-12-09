package com.asiradnan.asirtasks.auth.network

import com.asiradnan.asirtasks.auth.data.TokenManager
import com.asiradnan.asirtasks.auth.models.Tokens
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import java.io.IOException

class TokenAuthenticatorTest {

    @Test
    fun networkErrorDuringRefresh_preservesTokensAndDoesNotExpireSession() = runBlocking {
        val tokenManager = TestTokenManager("old-access", "valid-refresh")
        var sessionExpiredCalled = false
        val authenticator = TokenAuthenticator(
            tokenManager = tokenManager,
            onSessionExpired = { sessionExpiredCalled = true },
            logger = { _, _ -> },
            refreshAction = { throw IOException("Timeout") }
        )

        val retryRequest = authenticator.authenticate(null, unauthorizedResponse("old-access"))

        assertNull(retryRequest)
        assertFalse(sessionExpiredCalled)
        assertEquals("old-access", tokenManager.accessToken.first())
        assertEquals("valid-refresh", tokenManager.refreshToken.first())
    }

    @Test
    fun server500DuringRefresh_preservesTokensAndDoesNotExpireSession() = runBlocking {
        val tokenManager = TestTokenManager("old-access", "valid-refresh")
        var sessionExpiredCalled = false
        val authenticator = TokenAuthenticator(
            tokenManager = tokenManager,
            onSessionExpired = { sessionExpiredCalled = true },
            logger = { _, _ -> },
            refreshAction = { throw httpException(503) }
        )

        val retryRequest = authenticator.authenticate(null, unauthorizedResponse("old-access"))

        assertNull(retryRequest)
        assertFalse(sessionExpiredCalled)
        assertEquals("old-access", tokenManager.accessToken.first())
    }

    @Test
    fun rejectedRefreshToken401_clearsTokensAndSignalsSessionExpired() = runBlocking {
        val tokenManager = TestTokenManager("old-access", "expired-refresh")
        var sessionExpiredCalled = false
        val authenticator = TokenAuthenticator(
            tokenManager = tokenManager,
            onSessionExpired = { sessionExpiredCalled = true },
            logger = { _, _ -> },
            refreshAction = { throw httpException(401) }
        )

        val retryRequest = authenticator.authenticate(null, unauthorizedResponse("old-access"))

        assertNull(retryRequest)
        assertTrue(sessionExpiredCalled)
        assertNull(tokenManager.accessToken.first())
        assertNull(tokenManager.refreshToken.first())
    }

    @Test
    fun successfulRefresh_savesTokensAndRetriesWithNewBearer() = runBlocking {
        val tokenManager = TestTokenManager("old-access", "old-refresh")
        val authenticator = TokenAuthenticator(
            tokenManager = tokenManager,
            logger = { _, _ -> },
            refreshAction = { Tokens(accessToken = "new-access", refreshToken = "new-refresh") }
        )

        val retryRequest = authenticator.authenticate(null, unauthorizedResponse("old-access"))

        assertNotNull(retryRequest)
        assertEquals("Bearer new-access", retryRequest!!.header("Authorization"))
        assertEquals("new-access", tokenManager.accessToken.first())
        assertEquals("new-refresh", tokenManager.refreshToken.first())
    }

    @Test
    fun alreadyRefreshedByAnotherThread_retriesWithoutCallingRefreshAgain() = runBlocking {
        val tokenManager = TestTokenManager("fresh-access", "refresh")
        var refreshCalls = 0
        val authenticator = TokenAuthenticator(
            tokenManager = tokenManager,
            logger = { _, _ -> },
            refreshAction = {
                refreshCalls++
                Tokens(accessToken = "should-not-run")
            }
        )

        val retryRequest = authenticator.authenticate(null, unauthorizedResponse("stale-access"))

        assertNotNull(retryRequest)
        assertEquals("Bearer fresh-access", retryRequest!!.header("Authorization"))
        assertEquals(0, refreshCalls)
    }

    private fun unauthorizedResponse(bearerToken: String): Response {
        val request = Request.Builder()
            .url("https://tasksbackend.asiradnan.com/api/tasks/")
            .header("Authorization", "Bearer $bearerToken")
            .build()
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(401)
            .message("Unauthorized")
            .build()
    }

    private fun httpException(code: Int): HttpException =
        HttpException(
            retrofit2.Response.error<Any>(
                code,
                "".toResponseBody("application/json".toMediaType())
            )
        )
}

private class TestTokenManager(access: String?, refresh: String?) : TokenManager {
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
