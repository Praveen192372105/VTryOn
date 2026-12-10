package com.example.vtryon.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.vtryon.core.common.error.AppError
import com.example.vtryon.core.common.result.AppResult
import com.example.vtryon.domain.usecase.auth.RegisterUseCase
import com.example.vtryon.domain.usecase.auth.SendRegisterOtpUseCase
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class RegisterViewModel(
    private val sendRegisterOtpUseCase: SendRegisterOtpUseCase,
    private val registerUseCase: RegisterUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegisterUiState())
    val uiState: StateFlow<RegisterUiState> = _uiState.asStateFlow()

    private val _effect = Channel<RegisterUiEffect>(Channel.BUFFERED)
    val effect = _effect.receiveAsFlow()

    private var cooldownJob: Job? = null

    fun onEvent(event: RegisterUiEvent) {
        when (event) {
            is RegisterUiEvent.NameChanged -> _uiState.update { it.copy(name = event.value, error = null) }
            is RegisterUiEvent.EmailChanged -> _uiState.update { it.copy(email = event.value, error = null) }
            is RegisterUiEvent.PasswordChanged -> _uiState.update { it.copy(password = event.value, error = null) }
            is RegisterUiEvent.ConfirmPasswordChanged -> _uiState.update { it.copy(confirmPassword = event.value, error = null) }
            is RegisterUiEvent.OtpChanged -> _uiState.update { it.copy(otp = event.value, error = null) }
            is RegisterUiEvent.SendOtpClicked -> executeSendOtp()
            is RegisterUiEvent.ResendOtpClicked -> executeResendOtp()
            is RegisterUiEvent.VerifyAndRegisterClicked -> executeVerifyAndRegister()
            is RegisterUiEvent.ChangeEmailClicked -> {
                cooldownJob?.cancel()
                _uiState.update {
                    it.copy(
                        step = RegisterStep.DETAILS,
                        otp = "",
                        resendSecondsRemaining = 0,
                        error = null
                    )
                }
            }
        }
    }

    private fun executeSendOtp() {
        val current = _uiState.value
        if (current.isLoading) return

        if (current.password.length < 8) {
            _uiState.update {
                it.copy(error = AppError.ServerMessage("Password must be at least 8 characters."))
            }
            return
        }
        val hasComplexity = current.password.any { it.isLowerCase() } &&
            current.password.any { it.isUpperCase() } &&
            current.password.any { it.isDigit() } &&
            current.password.any { !it.isLetterOrDigit() }
        if (!hasComplexity) {
            _uiState.update {
                it.copy(
                    error = AppError.ServerMessage(
                        "Password must include uppercase, lowercase, number, and special character."
                    )
                )
            }
            return
        }
        if (current.password != current.confirmPassword) {
            _uiState.update {
                it.copy(error = AppError.ServerMessage("Passwords do not match."))
            }
            return
        }

        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (val result = sendRegisterOtpUseCase(current.name, current.email)) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            step = RegisterStep.OTP,
                            otp = ""
                        )
                    }
                    startResendCooldown(result.data)
                    _effect.send(RegisterUiEffect.ShowToast("Verification code sent to ${current.email.trim()}"))
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error) }
                }
            }
        }
    }

    private fun executeResendOtp() {
        val current = _uiState.value
        if (current.isLoading || current.resendSecondsRemaining > 0) return

        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (val result = sendRegisterOtpUseCase(current.name, current.email)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(isLoading = false, otp = "") }
                    startResendCooldown(result.data)
                    _effect.send(RegisterUiEffect.ShowToast("A new verification code was sent."))
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error) }
                }
            }
        }
    }

    private fun executeVerifyAndRegister() {
        val current = _uiState.value
        if (current.isLoading) return

        _uiState.update { it.copy(isLoading = true, error = null) }

        viewModelScope.launch {
            when (
                val result = registerUseCase(
                    name = current.name,
                    email = current.email,
                    password = current.password,
                    otp = current.otp
                )
            ) {
                is AppResult.Success -> {
                    cooldownJob?.cancel()
                    _uiState.update { it.copy(isLoading = false) }
                    _effect.send(RegisterUiEffect.NavigateToWorkspace)
                }
                is AppResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, error = result.error) }
                }
            }
        }
    }

    private fun startResendCooldown(seconds: Int) {
        cooldownJob?.cancel()
        val initial = if (seconds > 0) seconds else 60
        _uiState.update { it.copy(resendSecondsRemaining = initial) }
        cooldownJob = viewModelScope.launch {
            var remaining = initial
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _uiState.update { it.copy(resendSecondsRemaining = remaining) }
            }
        }
    }
}
