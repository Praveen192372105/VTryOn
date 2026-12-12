package com.example.vtryon.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vtryon.core.common.error.AppError
import com.example.vtryon.core.common.result.AppResult
import com.example.vtryon.domain.usecase.auth.RegisterUseCase
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RegisterViewModel(
    private val registerUseCase: RegisterUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _effect = Channel<RegisterUiEffect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    fun onEvent(event: RegisterUiEvent) {
        when (event) {
            is RegisterUiEvent.NameChanged -> _uiState.update { it.copy(name = event.value, error = null) }
            is RegisterUiEvent.EmailChanged -> _uiState.update { it.copy(email = event.value, error = null) }
            is RegisterUiEvent.PasswordChanged -> _uiState.update { it.copy(password = event.value, error = null) }
            is RegisterUiEvent.ConfirmPasswordChanged -> _uiState.update { it.copy(confirmPassword = event.value, error = null) }
            is RegisterUiEvent.CreateAccountClicked -> executeRegister()
        }
    }

    private fun executeRegister() {
        val current = _uiState.value
        if (current.isLoading) return

        if (current.password != current.confirmPassword) {
            _uiState.update {
                it.copy(error = AppError.ServerMessage("Passwords do not match."))
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (
                val result = registerUseCase(
                    name = current.name,
                    email = current.email,
                    password = current.password
                )
            ) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false) }
                    _effect.send(RegisterUiEffect.NavigateToWorkspace)
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error) }
                }
            }
        }
    }
}
