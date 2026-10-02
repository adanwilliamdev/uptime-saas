import json
import time
from datetime import datetime, timezone

import httpx
import redis.asyncio as aioredis
from sqlalchemy import desc, select

from app.core.config import settings
from app.core.logging import get_logger
from app.core.metrics import CHECK_DURATION_SECONDS, CHECKS_TOTAL, INCIDENTS_OPENED_TOTAL, INCIDENTS_RESOLVED_TOTAL
from app.db.session import AsyncSessionLocal
from app.models.models import Incident, Monitor, PingLog
from app.services import notification_service
from app.workers.broker import broker

logger = get_logger("app.worker")


async def _publish_incident(payload: dict) -> None:
    r = aioredis.from_url(settings.REDIS_URL, decode_responses=True)
    try:
        await r.publish("incidents", json.dumps(payload, default=str))
    finally:
        await r.close()


async def _perform_http_check(monitor: Monitor) -> tuple[int | None, float, bool, str | None]:
    """Executa a checagem HTTP em si. Isolado para facilitar testes (mockável)."""
    start = time.perf_counter()
    status_code: int | None = None
    error_msg: str | None = None

    try:
        async with httpx.AsyncClient(timeout=monitor.timeout_seconds, follow_redirects=True) as client:
            resp = await client.get(str(monitor.url))
            status_code = resp.status_code
            latency = (time.perf_counter() - start) * 1000
            is_up = status_code == monitor.expected_status_code
    except httpx.RequestError as exc:
        latency = (time.perf_counter() - start) * 1000
        is_up = False
        error_msg = f"{type(exc).__name__}: {exc}"

    return status_code, latency, is_up, error_msg


async def _check_endpoint_impl(monitor_id: str, db) -> None:
    """Lógica de checagem, isolada da task/sessão para facilitar testes
    (permite injetar uma sessão de banco de testes e mockar o HTTP).
    """
    monitor = await db.get(Monitor, monitor_id)
    if not monitor or not monitor.is_active:
        return

    status_code, latency, is_up, error_msg = await _perform_http_check(monitor)

    logger.info(
        "Checagem do monitor %s: %s (status=%s, %.0fms)",
        monitor.name,
        "up" if is_up else "down",
        status_code,
        latency,
        extra={"monitor_id": str(monitor.id), "monitor_name": monitor.name},
    )

    CHECKS_TOTAL.labels(result="up" if is_up else "down").inc()
    CHECK_DURATION_SECONDS.observe(latency / 1000)

    log = PingLog(
        monitor_id=monitor.id,
        status_code=status_code,
        response_time_ms=latency,
        is_up=is_up,
        error_message=error_msg,
    )
    db.add(log)

    monitor.last_checked_at = datetime.now(timezone.utc)

    # --- Identificação real de "offline": exige N falhas/sucessos
    # consecutivos (failure_threshold) antes de mudar o estado
    # consolidado (`last_status`). Isso evita que uma única falha de
    # rede transitória marque o monitor como fora do ar ou abra um
    # incidente por um falso positivo (flapping).
    if is_up:
        monitor.consecutive_failures = 0
        monitor.consecutive_successes += 1
    else:
        monitor.consecutive_successes = 0
        monitor.consecutive_failures += 1

    became_down = (
        not is_up
        and monitor.last_status is not False
        and monitor.consecutive_failures >= monitor.failure_threshold
    )
    # Recuperação é reportada imediatamente (assim que há 1 sucesso),
    # já que o objetivo do threshold é evitar falsos positivos de queda,
    # não atrasar a boa notícia de que o serviço voltou.
    became_up = is_up and monitor.last_status is not True

    if became_down:
        monitor.last_status = False
    elif became_up:
        monitor.last_status = True

    open_incident = await db.scalar(
        select(Incident)
        .where(Incident.monitor_id == monitor.id, Incident.resolved_at.is_(None))
        .order_by(desc(Incident.started_at))
    )

    if became_down and not open_incident:
        incident = Incident(
            monitor_id=monitor.id,
            cause=error_msg or f"HTTP {status_code} (esperado {monitor.expected_status_code})",
        )
        db.add(incident)
        INCIDENTS_OPENED_TOTAL.inc()
        await db.commit()

        logger.warning(
            "Incidente aberto para monitor %s após %s falha(s) consecutiva(s)",
            monitor.name,
            monitor.consecutive_failures,
            extra={"monitor_id": str(monitor.id), "monitor_name": monitor.name},
        )
        await _publish_incident(
            {
                "monitor_id": str(monitor.id),
                "monitor_name": monitor.name,
                "status": "down",
                "cause": incident.cause,
            }
        )
        await notification_service.notify(
            event="opened",
            monitor_name=monitor.name,
            monitor_url=monitor.url,
            webhook_url=monitor.notify_webhook_url,
            email=monitor.notify_email,
            cause=incident.cause,
        )
    elif became_up and open_incident:
        open_incident.resolved_at = datetime.now(timezone.utc)
        INCIDENTS_RESOLVED_TOTAL.inc()
        await db.commit()

        logger.info(
            "Incidente resolvido para monitor %s",
            monitor.name,
            extra={"monitor_id": str(monitor.id), "monitor_name": monitor.name},
        )
        await _publish_incident(
            {
                "monitor_id": str(monitor.id),
                "monitor_name": monitor.name,
                "status": "up",
            }
        )
        await notification_service.notify(
            event="resolved",
            monitor_name=monitor.name,
            monitor_url=monitor.url,
            webhook_url=monitor.notify_webhook_url,
            email=monitor.notify_email,
        )
    else:
        await db.commit()


@broker.task
async def check_endpoint(monitor_id: str) -> None:
    async with AsyncSessionLocal() as db:
        await _check_endpoint_impl(monitor_id, db)
