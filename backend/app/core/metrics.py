"""Métricas Prometheus para observabilidade da aplicação.

Expostas em `/metrics` (processo da API). O worker/scheduler também
incrementam estes contadores; como rodam em processos separados, o
`registry` local deles não é raspado diretamente pelo Prometheus — mas os
eventos mais importantes (checagens, incidentes, notificações) também ficam
persistidos no banco e são resumidos periodicamente pela API através de
`refresh_monitor_gauges`, então nada se perde.
"""
from prometheus_client import (
    CollectorRegistry,
    Counter,
    Gauge,
    Histogram,
    generate_latest,
    CONTENT_TYPE_LATEST,
)
from sqlalchemy import func, select

registry = CollectorRegistry()

HTTP_REQUESTS_TOTAL = Counter(
    "uptime_http_requests_total",
    "Total de requisições HTTP recebidas pela API",
    ["method", "path", "status_code"],
    registry=registry,
)

HTTP_REQUEST_DURATION_SECONDS = Histogram(
    "uptime_http_request_duration_seconds",
    "Duração das requisições HTTP da API",
    ["method", "path"],
    registry=registry,
)

CHECKS_TOTAL = Counter(
    "uptime_checks_total",
    "Total de checagens de monitores executadas pelo worker",
    ["result"],  # up | down
    registry=registry,
)

CHECK_DURATION_SECONDS = Histogram(
    "uptime_check_duration_seconds",
    "Duração (latência) das checagens HTTP realizadas contra os monitores",
    registry=registry,
    buckets=(0.05, 0.1, 0.25, 0.5, 1, 2.5, 5, 10, 30),
)

INCIDENTS_OPENED_TOTAL = Counter(
    "uptime_incidents_opened_total",
    "Total de incidentes abertos",
    registry=registry,
)

INCIDENTS_RESOLVED_TOTAL = Counter(
    "uptime_incidents_resolved_total",
    "Total de incidentes resolvidos",
    registry=registry,
)

NOTIFICATIONS_SENT_TOTAL = Counter(
    "uptime_notifications_sent_total",
    "Total de notificações de incidente enviadas",
    ["channel", "outcome"],  # webhook|email, success|failure
    registry=registry,
)

MONITORS_UP = Gauge(
    "uptime_monitors_up",
    "Número de monitores ativos cujo último estado é 'up'",
    registry=registry,
)

MONITORS_DOWN = Gauge(
    "uptime_monitors_down",
    "Número de monitores ativos cujo último estado é 'down'",
    registry=registry,
)

MONITORS_PAUSED = Gauge(
    "uptime_monitors_paused",
    "Número de monitores pausados (is_active=false)",
    registry=registry,
)

OPEN_INCIDENTS = Gauge(
    "uptime_open_incidents",
    "Número de incidentes atualmente abertos",
    registry=registry,
)


async def refresh_monitor_gauges(db) -> None:
    """Atualiza os gauges de estado agregando o banco de dados.

    Chamado periodicamente por uma tarefa de background na API (ver
    `app.main`), e também pode ser chamado sob demanda no handler de
    `/metrics` para reduzir a janela de dados desatualizados.
    """
    from app.models.models import Incident, Monitor

    paused = await db.scalar(select(func.count()).where(Monitor.is_active.is_(False)))
    up = await db.scalar(
        select(func.count()).where(Monitor.is_active.is_(True), Monitor.last_status.is_(True))
    )
    down = await db.scalar(
        select(func.count()).where(Monitor.is_active.is_(True), Monitor.last_status.is_(False))
    )
    open_incidents = await db.scalar(select(func.count()).where(Incident.resolved_at.is_(None)))

    MONITORS_PAUSED.set(paused or 0)
    MONITORS_UP.set(up or 0)
    MONITORS_DOWN.set(down or 0)
    OPEN_INCIDENTS.set(open_incidents or 0)


def render_metrics() -> tuple[bytes, str]:
    return generate_latest(registry), CONTENT_TYPE_LATEST
