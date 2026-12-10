package com.example.vtryon.data.remote.auth.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginRequestDto(
    val email: String,
    val password: String
)

@Serializable
data class SendRegisterOtpRequestDto(
    val email: String,
    val name: String? = null
)

@Serializable
data class SendRegisterOtpResponseDto(
    val email: String,
    @SerialName("expires_in_seconds")
    val expiresInSeconds: Int,
    @SerialName("resend_after_seconds")
    val resendAfterSeconds: Int,
    val message: String
)

@Serializable
data class RegisterRequestDto(
    val name: String,
    val email: String,
    val password: String,
    val otp: String? = null
)

@Serializable
data class UserDto(
    @SerialName("id")
    val id: String? = null,
    @SerialName("public_id")
    val rawPublicId: String? = null,
    val email: String = "",
    val name: String = "",
    @SerialName("avatar_url")
    val avatarUrl: String? = null
) {
    val publicId: String
        get() = rawPublicId ?: id ?: ""
}

@Serializable
data class TokenResponseDto(
    @SerialName("access_token")
    val accessToken: String,
    @SerialName("token_type")
    val tokenType: String = "bearer",
    @SerialName("expires_in")
    val expiresIn: Int,
    @SerialName("refresh_token")
    val refreshToken: String? = null,
    val user: UserDto
)
