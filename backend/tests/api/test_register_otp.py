from typing import List, Optional
from fastapi.testclient import TestClient

from app.api.dependencies import get_email_sender, get_otp_store
from app.main import app
from app.services.otp_store import RegistrationOtpStore


class FakeEmailSender:
    def __init__(self, should_fail: bool = False):
        self.should_fail = should_fail
        self.sent_messages: List[dict] = []

    def send_registration_otp(
        self,
        *,
        recipient_email: str,
        otp_code: str,
        recipient_name: Optional[str] = None,
        expires_minutes: int = 10,
    ) -> None:
        if self.should_fail:
            from app.core.exceptions import EmailDeliveryFailedError

            raise EmailDeliveryFailedError("Simulated SMTP failure")
        self.sent_messages.append(
            {
                "email": recipient_email,
                "otp_code": otp_code,
                "name": recipient_name,
                "expires_minutes": expires_minutes,
            }
        )


def test_send_register_otp_and_create_account_success(client: TestClient):
    otp_store = RegistrationOtpStore(key_prefix="vtryon:otp:test-success")
    otp_store.reset()
    fake_sender = FakeEmailSender()

    app.dependency_overrides[get_otp_store] = lambda: otp_store
    app.dependency_overrides[get_email_sender] = lambda: fake_sender

    # 1. Request OTP
    otp_res = client.post(
        "/api/v1/auth/register/otp",
        json={"name": "Jane Doe", "email": "Jane.Otp@Example.com"},
    )
    assert otp_res.status_code == 200
    otp_body = otp_res.json()
    assert otp_body["success"] is True
    assert otp_body["data"]["email"] == "jane.otp@example.com"
    assert len(fake_sender.sent_messages) == 1
    sent_code = fake_sender.sent_messages[0]["otp_code"]
    assert len(sent_code) == 6
    assert sent_code.isdigit()

    # 2. Register with invalid OTP fails and does not create user
    bad_reg = client.post(
        "/api/v1/auth/register",
        json={
            "name": "Jane Doe",
            "email": "jane.otp@example.com",
            "password": "Password123!",
            "otp": "000000" if sent_code != "000000" else "999999",
        },
    )
    assert bad_reg.status_code == 400
    assert bad_reg.json()["error"]["code"] == "INVALID_OTP"

    # 3. Register with valid OTP succeeds
    reg_res = client.post(
        "/api/v1/auth/register",
        json={
            "name": "Jane Doe",
            "email": "jane.otp@example.com",
            "password": "Password123!",
            "otp": sent_code,
        },
    )
    assert reg_res.status_code == 201
    reg_body = reg_res.json()
    assert reg_body["success"] is True
    assert reg_body["data"]["user"]["email"] == "jane.otp@example.com"
    assert "access_token" in reg_body["data"]


def test_send_register_otp_rejects_existing_email(client: TestClient):
    otp_store = RegistrationOtpStore(key_prefix="vtryon:otp:test-dup")
    otp_store.reset()
    fake_sender = FakeEmailSender()

    app.dependency_overrides[get_otp_store] = lambda: otp_store
    app.dependency_overrides[get_email_sender] = lambda: fake_sender

    # Create user first
    client.post(
        "/api/v1/auth/register",
        json={
            "name": "Existing User",
            "email": "existing_otp@example.com",
            "password": "Password123!",
        },
    )

    res = client.post(
        "/api/v1/auth/register/otp",
        json={"name": "Existing User", "email": "existing_otp@example.com"},
    )
    assert res.status_code == 409
    assert res.json()["error"]["code"] == "EMAIL_ALREADY_REGISTERED"
    assert len(fake_sender.sent_messages) == 0


def test_send_register_otp_cooldown_and_delivery_failure_rollback(client: TestClient):
    otp_store = RegistrationOtpStore(key_prefix="vtryon:otp:test-cooldown")
    otp_store.reset()
    failing_sender = FakeEmailSender(should_fail=True)

    app.dependency_overrides[get_otp_store] = lambda: otp_store
    app.dependency_overrides[get_email_sender] = lambda: failing_sender

    # Delivery failure should NOT leave cooldown active
    fail_res = client.post(
        "/api/v1/auth/register/otp",
        json={"name": "Retry User", "email": "retry_otp@example.com"},
    )
    assert fail_res.status_code == 503
    assert fail_res.json()["error"]["code"] == "EMAIL_DELIVERY_FAILED"

    # Now switch to working sender: retry immediately succeeds
    working_sender = FakeEmailSender(should_fail=False)
    app.dependency_overrides[get_email_sender] = lambda: working_sender

    ok_res = client.post(
        "/api/v1/auth/register/otp",
        json={"name": "Retry User", "email": "retry_otp@example.com"},
    )
    assert ok_res.status_code == 200

    # Immediate second send hits cooldown
    cooldown_res = client.post(
        "/api/v1/auth/register/otp",
        json={"name": "Retry User", "email": "retry_otp@example.com"},
    )
    assert cooldown_res.status_code == 429
    assert cooldown_res.json()["error"]["code"] == "OTP_COOLDOWN_ACTIVE"
