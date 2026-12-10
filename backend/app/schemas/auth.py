from typing import Optional
from pydantic import EmailStr, Field, field_validator

from app.schemas.common import BaseSchema
from app.schemas.user import UserProfileResponse


class SendRegisterOtpRequest(BaseSchema):
    """
    Request payload to send a 6-digit email verification OTP for registration.
    """
    email: EmailStr = Field(..., description="Target email address for OTP delivery")
    name: Optional[str] = Field(default=None, max_length=100, description="Optional user name for email greeting")

    @field_validator("email")
    @classmethod
    def normalize_email(cls, v: str) -> str:
        return v.strip().lower()

    @field_validator("name")
    @classmethod
    def trim_optional_name(cls, v: Optional[str]) -> Optional[str]:
        if v is None:
            return None
        cleaned = v.strip()
        return cleaned or None


class SendRegisterOtpResponse(BaseSchema):
    """
    Response payload returned after dispatching a registration OTP email.
    """
    email: str = Field(..., description="Normalized email address that received the OTP")
    expires_in_seconds: int = Field(..., description="OTP validity duration in seconds")
    resend_after_seconds: int = Field(..., description="Minimum wait time before resending OTP")
    message: str = Field(..., description="Human-readable confirmation message")


class RegisterRequest(BaseSchema):
    """
    User registration payload contract.
    Enforces string trimming, valid email syntax, password bounds, and optional 6-digit OTP.
    """
    name: str = Field(..., min_length=1, max_length=100, description="Full name of user")
    email: EmailStr = Field(..., description="Valid unique email address")
    password: str = Field(..., min_length=8, max_length=128, description="Plaintext password")
    otp: Optional[str] = Field(
        default=None,
        min_length=6,
        max_length=6,
        description="6-digit email verification OTP sent to the registration email",
    )

    @field_validator("name")
    @classmethod
    def trim_name(cls, v: str) -> str:
        cleaned = v.strip()
        if not cleaned:
            raise ValueError("Name cannot be empty or only whitespace")
        return cleaned

    @field_validator("email")
    @classmethod
    def normalize_email(cls, v: str) -> str:
        return v.strip().lower()

    @field_validator("password")
    @classmethod
    def validate_password_complexity(cls, v: str) -> str:
        has_lower = any(c.islower() for c in v)
        has_upper = any(c.isupper() for c in v)
        has_digit = any(c.isdigit() for c in v)
        has_special = any(not c.isalnum() for c in v)
        if not (has_lower and has_upper and has_digit and has_special):
            raise ValueError(
                "Password must include uppercase, lowercase, number, and special character"
            )
        return v

    @field_validator("otp")
    @classmethod
    def validate_otp(cls, v: Optional[str]) -> Optional[str]:
        if v is None:
            return None
        cleaned = v.strip()
        if len(cleaned) != 6 or not cleaned.isdigit():
            raise ValueError("OTP must be a 6-digit numeric code")
        return cleaned


class LoginRequest(BaseSchema):
    """
    User login credential payload contract.
    """
    email: EmailStr = Field(..., description="User email address")
    password: str = Field(..., min_length=1, max_length=128, description="User password")

    @field_validator("email")
    @classmethod
    def normalize_email(cls, v: str) -> str:
        return v.strip().lower()


class RefreshTokenRequest(BaseSchema):
    """
    Session refresh token request payload contract.
    """
    refresh_token: str = Field(..., min_length=10, description="Valid refresh token string")


class LogoutRequest(BaseSchema):
    """
    Session logout request payload contract.
    """
    refresh_token: str = Field(..., min_length=10, description="Active refresh token to revoke")


class LogoutResponse(BaseSchema):
    """
    Session logout acknowledgment payload contract.
    """
    message: str = Field(default="Session successfully terminated.", description="Logout status message")


class TokenResponse(BaseSchema):
    """
    Authentication token envelope returned on successful login or session refresh.
    """
    access_token: str = Field(..., description="JWT access token")
    token_type: str = Field(default="bearer", description="Token type (bearer)")
    expires_in: int = Field(..., description="Access token expiration duration in seconds")
    refresh_token: Optional[str] = Field(default=None, description="Optional rotated refresh token")
    user: UserProfileResponse = Field(..., description="Authenticated user profile")


class AuthSessionData(BaseSchema):
    """Internal session representation for token generation."""
    session_id: str
    user_id: int
    public_id: str
    email: str
