package com.example.vtryon.domain.usecase.auth

import com.example.vtryon.core.common.error.AppError
import com.example.vtryon.core.common.result.AppResult
import com.example.vtryon.domain.model.User
import com.example.vtryon.domain.repository.AuthRepository

class RegisterUseCase(private val authRepository: AuthRepository) {

    suspend operator fun invoke(
        name: String,
        email: String,
        password: String,
        otp: String
    ): AppResult<User> {
        val trimmedName = name.trim()
        val trimmedEmail = email.trim()
        val trimmedOtp = otp.trim()
        if (trimmedName.length < 2) {
            return AppResult.Error(AppError.ServerMessage("Please enter your full name."))
        }
        if (trimmedEmail.isBlank() || !trimmedEmail.contains("@")) {
            return AppResult.Error(AppError.ServerMessage("Please enter a valid email address."))
        }
        if (password.length < 8) {
            return AppResult.Error(AppError.ServerMessage("Password must be at least 8 characters."))
        }
        val hasComplexity = password.any { it.isLowerCase() } &&
            password.any { it.isUpperCase() } &&
            password.any { it.isDigit() } &&
            password.any { !it.isLetterOrDigit() }
        if (!hasComplexity) {
            return AppResult.Error(
                AppError.ServerMessage(
                    "Password must include uppercase, lowercase, number, and special character."
                )
            )
        }
        if (trimmedOtp.length != 6 || !trimmedOtp.all { it.isDigit() }) {
            return AppResult.Error(AppError.ServerMessage("Enter the 6-digit verification code sent to your email."))
        }
        return authRepository.registerWithOtp(trimmedName, trimmedEmail, password, trimmedOtp)
    }
}
