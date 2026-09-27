"""Testes do scheduler com suporte a múltiplos intervalos de monitoramento."""
import time

import pytest

from app.models.models import Monitor, User
from app.workers import scheduler

pytestmark = pytest.mark.asyncio


async def _make_monitor(db_session, interval_seconds: int, name: str) -> Monitor:
    user = User(email=f"{name}@example.com", hashed_password="x")
    db_session.add(user)
    await db_session.flush()
    monitor = Monitor(
        user_id=user.id,
        name=name,
        url="https://example.com",
        interval_seconds=interval_seconds,
        is_active=True,
    )
    db_session.add(monitor)
    await db_session.commit()
    await db_session.refresh(monitor)
    return monitor


@pytest.fixture(autouse=True)
def _clear_scheduler_state():
    scheduler._last_run.clear()
    yield
    scheduler._last_run.clear()


async def test_monitor_novo_e_sempre_devido_na_primeira_rodada(db_session):
    fast = await _make_monitor(db_session, 30, "fast")
    slow = await _make_monitor(db_session, 3600, "slow")

    due = await scheduler._due_monitors(db_session)

    assert {m.id for m in due} == {fast.id, slow.id}


async def test_respeita_intervalo_individual_de_cada_monitor(db_session, monkeypatch):
    fast = await _make_monitor(db_session, 10, "fast")
    slow = await _make_monitor(db_session, 3600, "slow")

    base_time = 1_000_000.0
    monkeypatch.setattr(time, "monotonic", lambda: base_time)
    await scheduler._due_monitors(db_session)  # primeira rodada: ambos rodam

    # 15s depois: só o monitor "fast" (intervalo de 10s) deve vencer de novo.
    monkeypatch.setattr(time, "monotonic", lambda: base_time + 15)
    due = await scheduler._due_monitors(db_session)

    assert {m.id for m in due} == {fast.id}


async def test_monitores_pausados_nunca_sao_devidos(db_session):
    monitor = await _make_monitor(db_session, 30, "paused")
    monitor.is_active = False
    await db_session.commit()

    due = await scheduler._due_monitors(db_session)
    assert due == []
