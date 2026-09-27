"""Notificações de incidentes (abertura e resolução).

Suporta dois canais, ambos opcionais e configurados por monitor:

- Webhook genérico (compatível com Slack/Discord: payload com chave "text")
- E-mail via SMTP (se `SMTP_HOST` estiver configurado globalmente)

Falhas ao notificar nunca derrubam a checagem do monitor: são logadas e
contabilizadas em métricas, mas engolidas (fire-and-forget best-effort).
"""
from __future__ import annotations

import asyncio
import smtplib
from email.message import EmailMessage
from typing import Literal

import httpx

from app.core.config import settings
from app.core.logging import get_logger
from app.core.metrics import NOTIFICATIONS_SENT_TOTAL

logger = get_logger("app.notifications")

EventKind = Literal["opened", "resolved"]


def _build_message(monitor_name: str, monitor_url: str, event: EventKind, cause: str | None) -> str:
    if event == "opened":
        return (
            f"🚨 Incidente aberto para \"{monitor_name}\" ({monitor_url})\n"
            f"Motivo: {cause or 'indisponível'}"
        )
    return f"✅ \"{monitor_name}\" ({monitor_url}) voltou a ficar disponível."


async def _send_webhook(url: str, monitor_name: str, monitor_url: str, event: EventKind, cause: str | None) -> None:
    message = _build_message(monitor_name, monitor_url, event, cause)
    payload = {"text": message, "content": message, "event": event, "monitor": monitor_name}
    try:
        async with httpx.AsyncClient(timeout=settings.NOTIFY_HTTP_TIMEOUT_SECONDS) as client:
            resp = await client.post(url, json=payload)
            resp.raise_for_status()
        NOTIFICATIONS_SENT_TOTAL.labels(channel="webhook", outcome="success").inc()
    except Exception as exc:  # noqa: BLE001 - notificação nunca pode quebrar o worker
        NOTIFICATIONS_SENT_TOTAL.labels(channel="webhook", outcome="failure").inc()
        logger.warning("Falha ao enviar webhook de incidente: %s", exc, extra={"monitor_name": monitor_name})


def _send_email_sync(to_addr: str, subject: str, body: str) -> None:
    msg = EmailMessage()
    msg["Subject"] = subject
    msg["From"] = settings.SMTP_FROM or (settings.SMTP_USER or "uptime-saas@localhost")
    msg["To"] = to_addr
    msg.set_content(body)

    with smtplib.SMTP(settings.SMTP_HOST, settings.SMTP_PORT, timeout=settings.NOTIFY_HTTP_TIMEOUT_SECONDS) as smtp:
        if settings.SMTP_USE_TLS:
            smtp.starttls()
        if settings.SMTP_USER and settings.SMTP_PASSWORD:
            smtp.login(settings.SMTP_USER, settings.SMTP_PASSWORD)
        smtp.send_message(msg)


async def _send_email(to_addr: str, monitor_name: str, monitor_url: str, event: EventKind, cause: str | None) -> None:
    if not settings.SMTP_HOST:
        logger.info("SMTP não configurado; notificação por e-mail ignorada.", extra={"monitor_name": monitor_name})
        return

    subject = f"[Uptime] {'Incidente' if event == 'opened' else 'Resolvido'}: {monitor_name}"
    body = _build_message(monitor_name, monitor_url, event, cause)
    try:
        await asyncio.to_thread(_send_email_sync, to_addr, subject, body)
        NOTIFICATIONS_SENT_TOTAL.labels(channel="email", outcome="success").inc()
    except Exception as exc:  # noqa: BLE001
        NOTIFICATIONS_SENT_TOTAL.labels(channel="email", outcome="failure").inc()
        logger.warning("Falha ao enviar e-mail de incidente: %s", exc, extra={"monitor_name": monitor_name})


async def notify(
    *,
    event: EventKind,
    monitor_name: str,
    monitor_url: str,
    webhook_url: str | None,
    email: str | None,
    cause: str | None = None,
) -> None:
    """Dispara as notificações configuradas para o monitor, em paralelo."""
    tasks = []
    if webhook_url:
        tasks.append(_send_webhook(webhook_url, monitor_name, monitor_url, event, cause))
    if email:
        tasks.append(_send_email(email, monitor_name, monitor_url, event, cause))
    if tasks:
        await asyncio.gather(*tasks, return_exceptions=True)
