package com.example.vtryon.feature.auth

import com.example.vtryon.core.common.error.AppError

data class RegisterUiState(
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val isLoading: Boolean = false,
    val error: AppError? = null
)

sealed interface RegisterUiEvent {
    data class NameChanged(val value: String) : RegisterUiEvent
    data class EmailChanged(val value: String) : RegisterUiEvent
    data class PasswordChanged(val value: String) : RegisterUiEvent
    data class ConfirmPasswordChanged(val value: String) : RegisterUiEvent
    data object CreateAccountClicked : RegisterUiEvent
}

sealed interface RegisterUiEffect {
    data object NavigateToWorkspace : RegisterUiEffect
}
