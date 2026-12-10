import html
import logging
import smtplib
import ssl
from email.message import EmailMessage
from typing import Optional, Protocol

from app.core.config import settings
from app.core.exceptions import EmailDeliveryFailedError, EmailNotConfiguredError

logger = logging.getLogger("vtryon.services.email")


class EmailSender(Protocol):
    """Protocol for transactional email delivery providers."""

    def send_registration_otp(
        self,
        *,
        recipient_email: str,
        otp_code: str,
        recipient_name: Optional[str] = None,
        expires_minutes: int = 10,
    ) -> None:
        ...


class SmtpEmailSender:
    """
    Production SMTP email sender using Python standard library smtplib and EmailMessage.
    Reads configuration dynamically from centralized Settings.
    """

    def send_registration_otp(
        self,
        *,
        recipient_email: str,
        otp_code: str,
        recipient_name: Optional[str] = None,
        expires_minutes: int = 10,
    ) -> None:
        if not settings.is_smtp_configured:
            logger.warning(
                "Registration OTP email skipped: SMTP is not configured.",
                extra={"event": "email.smtp.not_configured"},
            )
            raise EmailNotConfiguredError(
                "Email delivery is not configured on the server. "
                "Please set SMTP_HOST, SMTP_USERNAME, SMTP_PASSWORD, and SMTP_FROM_EMAIL in backend/.env."
            )

        host = (settings.SMTP_HOST or "").strip()
        port = int(settings.SMTP_PORT)
        username = (settings.SMTP_USERNAME or "").strip() or None
        password = (
            settings.SMTP_PASSWORD.get_secret_value()
            if settings.SMTP_PASSWORD is not None
            else None
        )
        sender_email = (settings.SMTP_FROM_EMAIL or username or "").strip()
        sender_name = (settings.SMTP_FROM_NAME or "V Try-On").strip()

        display_name = recipient_name.strip() if recipient_name and recipient_name.strip() else "there"
        safe_display_name = html.escape(display_name)
        safe_otp = html.escape(otp_code)

        msg = EmailMessage()
        msg["Subject"] = f"{otp_code} is your V Try-On verification code"
        msg["From"] = f"{sender_name} <{sender_email}>"
        msg["To"] = recipient_email

        plain_body = (
            f"Hi {display_name},\n\n"
            f"Use the verification code below to create your V Try-On account:\n\n"
            f"    {otp_code}\n\n"
            f"This code expires in {expires_minutes} minutes. "
            f"If you did not request this code, you can safely ignore this email.\n\n"
            f"— V Try-On"
        )
        html_body = (
            "<!DOCTYPE html>"
            "<html><body style=\"font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; "
            "background-color: #f6f6f7; padding: 24px; color: #111827;\">"
            "<div style=\"max-width: 480px; margin: 0 auto; background: #ffffff; border-radius: 12px; "
            "padding: 32px; border: 1px solid #e5e7eb;\">"
            "<p style=\"font-size: 12px; letter-spacing: 0.14em; text-transform: uppercase; color: #6b7280; margin: 0 0 8px;\">"
            "V TRY-ON</p>"
            "<h1 style=\"font-size: 20px; font-weight: 600; margin: 0 0 16px;\">Verify your email address</h1>"
            f"<p style=\"font-size: 14px; line-height: 1.6; color: #374151; margin: 0 0 20px;\">"
            f"Hi {safe_display_name}, enter this 6-digit verification code to finish creating your V Try-On account:</p>"
            f"<div style=\"background: #f3f4f6; border-radius: 8px; padding: 16px; text-align: center; "
            f"font-size: 28px; font-weight: 700; letter-spacing: 0.35em; color: #111827; margin: 0 0 20px;\">"
            f"{safe_otp}</div>"
            f"<p style=\"font-size: 13px; line-height: 1.5; color: #6b7280; margin: 0;\">"
            f"This code expires in {expires_minutes} minutes. If you did not request an account, you can safely ignore this email.</p>"
            "</div></body></html>"
        )

        msg.set_content(plain_body)
        msg.add_alternative(html_body, subtype="html")

        try:
            tls_context = ssl.create_default_context()
            use_ssl = bool(settings.SMTP_USE_SSL or port == 465)

            if use_ssl:
                with smtplib.SMTP_SSL(
                    host,
                    port,
                    timeout=settings.SMTP_TIMEOUT_SECONDS,
                    context=tls_context,
                ) as server:
                    if username and password:
                        server.login(username, password)
                    server.send_message(msg)
            else:
                with smtplib.SMTP(
                    host,
                    port,
                    timeout=settings.SMTP_TIMEOUT_SECONDS,
                ) as server:
                    server.ehlo()
                    if settings.SMTP_USE_TLS:
                        server.starttls(context=tls_context)
                        server.ehlo()
                    if username and password:
                        server.login(username, password)
                    server.send_message(msg)

            logger.info(
                "Registration OTP email dispatched via SMTP.",
                extra={"event": "email.otp.sent"},
            )
        except EmailNotConfiguredError:
            raise
        except Exception as exc:
            logger.error(
                f"Failed to dispatch registration OTP email via SMTP: {type(exc).__name__}",
                extra={"event": "email.otp.failed", "error_type": type(exc).__name__},
            )
            raise EmailDeliveryFailedError(
                "We couldn't send the verification code to that email address right now. "
                "Please verify the email address and SMTP configuration, then try again."
            ) from exc


_default_email_sender = SmtpEmailSender()


def get_email_sender() -> EmailSender:
    return _default_email_sender
