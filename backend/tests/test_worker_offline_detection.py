"""Testes da lógica de identificação de monitores realmente offline
(debounce anti-flapping), notificações e publicação de eventos.

Usa `respx` para mockar as chamadas HTTP feitas pelo worker aos monitores,
e mocka o Redis/notificações para isolar a lógica de negócio.
"""
from unittest.mock import AsyncMock, patch

import httpx
import pytest
import respx
from sqlalchemy import select

from app.models.models import Incident, Monitor, PingLog, User
from app.workers.tasks import _check_endpoint_impl

pytestmark = pytest.mark.asyncio


async def _make_monitor(db_session, **overrides) -> Monitor:
    user = User(email="worker@example.com", hashed_password="x")
    db_session.add(user)
    await db_session.flush()

    monitor = Monitor(
        user_id=user.id,
        name="serviço-teste",
        url="https://example.com/health",
        interval_seconds=30,
        timeout_seconds=5,
        expected_status_code=200,
        is_active=True,
        failure_threshold=overrides.pop("failure_threshold", 2),
    )
    for key, value in overrides.items():
        setattr(monitor, key, value)
    db_session.add(monitor)
    await db_session.commit()
    await db_session.refresh(monitor)
    return monitor


@pytest.fixture(autouse=True)
def _mock_side_effects():
    """Evita chamadas reais de Redis e de notificação em todos os testes deste módulo."""
    with patch("app.workers.tasks._publish_incident", new=AsyncMock()) as publish, patch(
        "app.services.notification_service.notify", new=AsyncMock()
    ) as notify:
        yield publish, notify


@respx.mock
async def test_uma_unica_falha_nao_abre_incidente_com_threshold_2(db_session):
    monitor = await _make_monitor(db_session, failure_threshold=2)
    respx.get(monitor.url).mock(return_value=httpx.Response(500))

    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.consecutive_failures == 1
    assert monitor.last_status is None  # ainda não é "realmente" offline
    assert monitor.status == "pending"

    incidents = (await db_session.scalars(select(Incident))).all()
    assert len(incidents) == 0


@respx.mock
async def test_falhas_consecutivas_atingindo_threshold_abre_incidente(db_session, _mock_side_effects):
    publish, notify = _mock_side_effects
    monitor = await _make_monitor(db_session, failure_threshold=2)
    respx.get(monitor.url).mock(return_value=httpx.Response(500))

    await _check_endpoint_impl(str(monitor.id), db_session)
    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.consecutive_failures == 2
    assert monitor.last_status is False
    assert monitor.status == "down"

    incidents = (await db_session.scalars(select(Incident))).all()
    assert len(incidents) == 1
    assert incidents[0].resolved_at is None
    notify.assert_awaited_once()
    assert notify.await_args.kwargs["event"] == "opened"


@respx.mock
async def test_recuperacao_apos_incidente_resolve_imediatamente(db_session):
    monitor = await _make_monitor(db_session, failure_threshold=2)
    route = respx.get(monitor.url)

    route.mock(return_value=httpx.Response(500))
    await _check_endpoint_impl(str(monitor.id), db_session)
    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.status == "down"

    route.mock(return_value=httpx.Response(200))
    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.status == "up"
    assert monitor.consecutive_failures == 0

    incidents = (await db_session.scalars(select(Incident))).all()
    assert len(incidents) == 1
    assert incidents[0].resolved_at is not None


@respx.mock
async def test_pings_sao_registrados_mesmo_sem_abrir_incidente(db_session):
    monitor = await _make_monitor(db_session, failure_threshold=3)
    respx.get(monitor.url).mock(return_value=httpx.Response(503))

    await _check_endpoint_impl(str(monitor.id), db_session)

    logs = (await db_session.scalars(select(PingLog).where(PingLog.monitor_id == monitor.id))).all()
    assert len(logs) == 1
    assert logs[0].is_up is False
    assert logs[0].status_code == 503


@respx.mock
async def test_status_code_inesperado_conta_como_falha(db_session):
    monitor = await _make_monitor(db_session, expected_status_code=200, failure_threshold=1)
    respx.get(monitor.url).mock(return_value=httpx.Response(301))

    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.status == "down"


@respx.mock
async def test_erro_de_rede_e_tratado_como_falha_sem_quebrar(db_session):
    monitor = await _make_monitor(db_session, failure_threshold=1)
    respx.get(monitor.url).mock(side_effect=httpx.ConnectError("connection refused"))

    await _check_endpoint_impl(str(monitor.id), db_session)

    await db_session.refresh(monitor)
    assert monitor.status == "down"
    logs = (await db_session.scalars(select(PingLog).where(PingLog.monitor_id == monitor.id))).all()
    assert "ConnectError" in logs[0].error_message


async def test_monitor_pausado_nao_e_checado(db_session):
    monitor = await _make_monitor(db_session, is_active=False)

    await _check_endpoint_impl(str(monitor.id), db_session)

    logs = (await db_session.scalars(select(PingLog).where(PingLog.monitor_id == monitor.id))).all()
    assert len(logs) == 0
    assert monitor.status == "paused"
