package com.specialoccasion.reminder.ui.auth

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.specialoccasion.reminder.data.repository.OccasionRepository
import com.specialoccasion.reminder.data.repository.Resource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class AuthUiState {
    data object Idle : AuthUiState()
    data object Loading : AuthUiState()
    data class Success(val message: String = "") : AuthUiState()
    data class Error(val message: String) : AuthUiState()
}

@HiltViewModel
class AuthViewModel @Inject constructor(
    private val repository: OccasionRepository
) : ViewModel() {

    private val _state = MutableLiveData<AuthUiState>(AuthUiState.Idle)
    val state: LiveData<AuthUiState> = _state

    fun isLoggedIn(): Boolean = repository.isLoggedIn()

    fun login(email: String, password: String) {
        if (email.isBlank() || password.isBlank()) {
            _state.value = AuthUiState.Error("Email and password are required.")
            return
        }
        _state.value = AuthUiState.Loading
        viewModelScope.launch {
            when (val result = repository.login(email.trim(), password)) {
                is Resource.Success -> _state.value = AuthUiState.Success("Login successful")
                is Resource.Error -> _state.value = AuthUiState.Error(result.message)
            }
        }
    }

    fun register(name: String, email: String, password: String) {
        if (name.isBlank() || email.isBlank() || password.length < 6) {
            _state.value = AuthUiState.Error("Enter name, valid email, and password (6+ chars).")
            return
        }
        _state.value = AuthUiState.Loading
        viewModelScope.launch {
            when (val result = repository.register(name.trim(), email.trim(), password)) {
                is Resource.Success -> _state.value = AuthUiState.Success("Account created. Please login.")
                is Resource.Error -> _state.value = AuthUiState.Error(result.message)
            }
        }
    }

    fun forgotPassword(email: String) {
        if (email.isBlank()) {
            _state.value = AuthUiState.Error("Please enter your email address.")
            return
        }
        _state.value = AuthUiState.Loading
        viewModelScope.launch {
            when (val result = repository.forgotPassword(email.trim())) {
                is Resource.Success -> _state.value = AuthUiState.Success(result.data)
                is Resource.Error -> _state.value = AuthUiState.Error(result.message)
            }
        }
    }
}
