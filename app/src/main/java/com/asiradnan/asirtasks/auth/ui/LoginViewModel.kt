package com.asiradnan.asirtasks.auth.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.asiradnan.asirtasks.auth.data.AuthRepository
import com.asiradnan.asirtasks.auth.models.LoginRequest
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.io.IOException

class LoginViewModel(private val authRepository: AuthRepository) : ViewModel() {
    var username by mutableStateOf("")
    var password by mutableStateOf("")
    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)

    private val _loginSucceeded = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val loginSucceeded = _loginSucceeded.asSharedFlow()

    fun login() {
        if (isLoading) return
        val trimmedUsername = username.trim()
        if (trimmedUsername.isEmpty() || password.isEmpty()) return

        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            val result = authRepository.login(LoginRequest(trimmedUsername, password))
            isLoading = false
            if (result.isSuccess) {
                _loginSucceeded.tryEmit(Unit)
            } else {
                val exception = result.exceptionOrNull()
                errorMessage = when (exception) {
                    is IOException -> "No internet connection. Please check your network."
                    else -> "Login failed. Please check your credentials."
                }
            }
        }
    }
}
