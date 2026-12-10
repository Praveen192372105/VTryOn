import hashlib
import hmac
import json
import logging
import secrets
import threading
import time
from typing import Dict, Optional, Tuple

from app.core.config import settings
from app.core.exceptions import (
    InvalidOtpError,
    OtpAttemptsExceededError,
    OtpCooldownActiveError,
    OtpExpiredError,
)
from app.core.redis import get_redis_client
from app.core.security import normalize_email

logger = logging.getLogger("vtryon.services.otp")


class RegistrationOtpStore:
    """
    Stores short-lived HMAC-hashed 6-digit registration OTP challenges.
    Uses Redis when reachable and falls back cleanly to a thread-safe in-memory TTL store.
    """

    def __init__(self, key_prefix: str = "vtryon:otp:register"):
        self.key_prefix = key_prefix
        self._lock = threading.Lock()
        self._memory_store: Dict[str, dict] = {}

    def _challenge_key(self, clean_email: str) -> str:
        email_hash = hashlib.sha256(clean_email.encode("utf-8")).hexdigest()
        return f"{self.key_prefix}:{email_hash}"

    @staticmethod
    def _hmac_secret() -> bytes:
        if settings.JWT_SECRET is not None and settings.JWT_SECRET.get_secret_value():
            secret = settings.JWT_SECRET.get_secret_value()
        elif settings.SECRET_KEY:
            secret = settings.SECRET_KEY
        else:
            secret = "vtryon-otp-fallback-secret"
        return secret.encode("utf-8")

    def _hash_otp(self, clean_email: str, otp_code: str) -> str:
        msg = f"{clean_email}:{otp_code}".encode("utf-8")
        return hmac.new(self._hmac_secret(), msg, hashlib.sha256).hexdigest()

    def _get_record(self, key: str) -> Optional[dict]:
        try:
            client = get_redis_client()
            raw = client.get(key)
            if raw is not None:
                return json.loads(raw)
        except Exception:
            pass

        with self._lock:
            record = self._memory_store.get(key)
            if not record:
                return None
            if time.time() > float(record["expires_at"]):
                self._memory_store.pop(key, None)
                return None
            return dict(record)

    def _set_record(self, key: str, record: dict, ttl_seconds: int) -> None:
        payload = json.dumps(record)
        try:
            client = get_redis_client()
            client.setex(key, max(1, int(ttl_seconds)), payload)
        except Exception:
            pass

        with self._lock:
            self._memory_store[key] = dict(record)

    def _delete_record(self, key: str) -> None:
        try:
            client = get_redis_client()
            client.delete(key)
        except Exception:
            pass

        with self._lock:
            self._memory_store.pop(key, None)

    def issue_challenge(self, email: str) -> Tuple[str, int, int]:
        """
        Generate and store a fresh 6-digit OTP challenge for an email address.
        Enforces resend cooldown; returns (otp_code, expires_in_seconds, resend_after_seconds).
        """
        clean_email = normalize_email(email)
        key = self._challenge_key(clean_email)
        now = time.time()

        existing = self._get_record(key)
        if existing is not None:
            cooldown_until = float(existing.get("cooldown_until", 0))
            if cooldown_until > now:
                remaining_cooldown = max(1, int(cooldown_until - now + 0.999))
                raise OtpCooldownActiveError(
                    f"Please wait {remaining_cooldown} seconds before requesting another verification code.",
                    retry_after=remaining_cooldown,
                )

        otp_code = f"{secrets.randbelow(1_000_000):06d}"
        ttl_seconds = max(60, int(settings.OTP_EXPIRE_SECONDS))
        cooldown_seconds = max(1, int(settings.OTP_RESEND_COOLDOWN_SECONDS))

        record = {
            "otp_hash": self._hash_otp(clean_email, otp_code),
            "expires_at": now + ttl_seconds,
            "cooldown_until": now + cooldown_seconds,
            "attempts": 0,
        }
        self._set_record(key, record, ttl_seconds=ttl_seconds)

        logger.info(
            "Issued registration OTP challenge.",
            extra={"event": "auth.otp.issued"},
        )
        return otp_code, ttl_seconds, cooldown_seconds

    def clear_challenge(self, email: str) -> None:
        """Remove an existing OTP challenge (e.g., if email delivery failed)."""
        clean_email = normalize_email(email)
        self._delete_record(self._challenge_key(clean_email))

    def verify_and_consume(self, email: str, otp_code: str) -> None:
        """
        Verify a 6-digit OTP code for the given email and consume it on success.
        Raises OtpExpiredError, OtpAttemptsExceededError, or InvalidOtpError on failure.
        """
        clean_email = normalize_email(email)
        clean_otp = otp_code.strip()
        key = self._challenge_key(clean_email)
        now = time.time()

        record = self._get_record(key)
        if record is None or now > float(record.get("expires_at", 0)):
            self._delete_record(key)
            raise OtpExpiredError("Your verification code has expired or was not found. Please request a new code.")

        max_attempts = max(1, int(settings.OTP_MAX_ATTEMPTS))
        attempts = int(record.get("attempts", 0))
        if attempts >= max_attempts:
            self._delete_record(key)
            raise OtpAttemptsExceededError("Too many incorrect verification attempts. Please request a new code.")

        expected_hash = str(record.get("otp_hash", ""))
        candidate_hash = self._hash_otp(clean_email, clean_otp)

        if not hmac.compare_digest(expected_hash, candidate_hash):
            attempts += 1
            if attempts >= max_attempts:
                self._delete_record(key)
                raise OtpAttemptsExceededError("Too many incorrect verification attempts. Please request a new code.")

            remaining_ttl = max(1, int(float(record["expires_at"]) - now))
            record["attempts"] = attempts
            self._set_record(key, record, ttl_seconds=remaining_ttl)
            raise InvalidOtpError("Invalid verification code. Please check your email and try again.")

        # Valid OTP: consume immediately so it cannot be replayed
        self._delete_record(key)
        logger.info(
            "Verified and consumed registration OTP.",
            extra={"event": "auth.otp.verified"},
        )

    def reset(self) -> None:
        """Clear in-memory OTP state (primarily for unit/integration tests)."""
        with self._lock:
            self._memory_store.clear()


_default_otp_store = RegistrationOtpStore()


def get_otp_store() -> RegistrationOtpStore:
    return _default_otp_store
