package com.asiradnan.asirtasks.auth.network

import android.util.Log
import com.asiradnan.asirtasks.auth.data.TokenManager
import com.asiradnan.asirtasks.auth.models.Tokens
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Authenticator
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route

/**
 * Authenticator that automatically refreshes JWT tokens when a 401 is received.
 * Only clears tokens and signals [onSessionExpired] when the refresh token itself
 * is rejected (400..403 or null response). Transient network or 5xx failures keep
 * existing tokens intact so callers can retry without losing local data.
 */
class TokenAuthenticator(
    private val tokenManager: TokenManager,
    private val onSessionExpired: suspend () -> Unit = {},
    private val logger: (String, Throwable?) -> Unit = { msg, err ->
        if (err != null) Log.w("TokenAuthenticator", msg, err) else Log.w("TokenAuthenticator", msg)
    },
    private val refreshAction: suspend (String) -> Tokens?
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (responseCount(response) >= 3) return null

        synchronized(this) {
            val currentToken = runBlocking { tokenManager.accessToken.first() }
            val failedToken = response.request.header("Authorization")?.removePrefix("Bearer ")

            if (currentToken == null) return null

            // Another thread already refreshed the access token; retry with it.
            if (currentToken != failedToken) {
                return response.request.newBuilder()
                    .header("Authorization", "Bearer $currentToken")
                    .build()
            }

            val refreshToken = runBlocking { tokenManager.refreshToken.first() }
            if (refreshToken == null) {
                runBlocking {
                    tokenManager.clearTokens()
                    onSessionExpired()
                }
                return null
            }

            val newTokens = try {
                runBlocking { refreshAction(refreshToken) }
            } catch (e: retrofit2.HttpException) {
                if (e.code() in 400..403) {
                    logger("Refresh token rejected (${e.code()}). Marking session expired.", null)
                    runBlocking {
                        tokenManager.clearTokens()
                        onSessionExpired()
                    }
                } else {
                    logger("Transient server error during refresh: ${e.code()}", null)
                }
                return null
            } catch (e: Exception) {
                logger("Network error during refresh; preserving tokens for retry", e)
                return null
            }

            return if (newTokens != null) {
                val nextRefreshToken = newTokens.refreshToken ?: refreshToken
                runBlocking {
                    tokenManager.saveTokens(newTokens.accessToken, nextRefreshToken)
                }
                response.request.newBuilder()
                    .header("Authorization", "Bearer ${newTokens.accessToken}")
                    .build()
            } else {
                runBlocking {
                    tokenManager.clearTokens()
                    onSessionExpired()
                }
                null
            }
        }
    }

    private fun responseCount(response: Response?): Int {
        var result = 1
        var current = response
        while (current?.priorResponse != null) {
            result++
            current = current.priorResponse
        }
        return result
    }
}
