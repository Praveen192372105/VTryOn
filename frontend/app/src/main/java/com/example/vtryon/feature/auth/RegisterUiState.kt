package com.example.vtryon.feature.auth

import com.example.vtryon.core.common.error.AppError

enum class RegisterStep {
    DETAILS,
    OTP
}

data class RegisterUiState(
    val step: RegisterStep = RegisterStep.DETAILS,
    val name: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val otp: String = "",
    val resendSecondsRemaining: Int = 0,
    val isLoading: Boolean = false,
    val error: AppError? = null
)

sealed interface RegisterUiEvent {
    data class NameChanged(val value: String) : RegisterUiEvent
    data class EmailChanged(val value: String) : RegisterUiEvent
    data class PasswordChanged(val value: String) : RegisterUiEvent
    data class ConfirmPasswordChanged(val value: String) : RegisterUiEvent
    data class OtpChanged(val value: String) : RegisterUiEvent
    data object SendOtpClicked : RegisterUiEvent
    data object ResendOtpClicked : RegisterUiEvent
    data object VerifyAndRegisterClicked : RegisterUiEvent
    data object ChangeEmailClicked : RegisterUiEvent
}

sealed interface RegisterUiEffect {
    data object NavigateToWorkspace : RegisterUiEffect
    data class ShowToast(val message: String) : RegisterUiEffect
}
