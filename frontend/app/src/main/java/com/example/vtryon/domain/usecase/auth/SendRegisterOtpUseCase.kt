package com.example.vtryon.domain.usecase.auth

import com.example.vtryon.core.common.error.AppError
import com.example.vtryon.core.common.result.AppResult
import com.example.vtryon.domain.repository.AuthRepository

class SendRegisterOtpUseCase(private val authRepository: AuthRepository) {

    suspend operator fun invoke(name: String, email: String): AppResult<Int> {
        val trimmedName = name.trim()
        val trimmedEmail = email.trim()
        if (trimmedName.length < 2) {
            return AppResult.Error(AppError.ServerMessage("Please enter your full name (at least 2 characters)."))
        }
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            return AppResult.Error(AppError.ServerMessage("Please enter a valid email address."))
        }
        return authRepository.sendRegisterOtp(trimmedName, trimmedEmail)
    }
}
