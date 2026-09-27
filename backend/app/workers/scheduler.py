import asyncio
import time

from sqlalchemy import select

from app.core.config import settings
from app.core.logging import configure_logging, get_logger
from app.db.session import AsyncSessionLocal
from app.models.models import Monitor
from app.workers.tasks import check_endpoint

logger = get_logger("app.scheduler")

# Guarda o timestamp (time.monotonic) da última vez que cada monitor foi
# enfileirado, para respeitar o `interval_seconds` individual de cada um
# (suporte a múltiplos intervalos de monitoramento).
_last_run: dict[str, float] = {}


async def _due_monitors(db) -> list[Monitor]:
    monitors = list(await db.scalars(select(Monitor).where(Monitor.is_active.is_(True))))
    now = time.monotonic()
    due: list[Monitor] = []
    seen_ids: set[str] = set()

    for monitor in monitors:
        key = str(monitor.id)
        seen_ids.add(key)
        last = _last_run.get(key)
        if last is None or (now - last) >= monitor.interval_seconds:
            due.append(monitor)
            _last_run[key] = now

    # Evita crescimento indefinido do dict quando monitores são removidos.
    for key in list(_last_run.keys()):
        if key not in seen_ids:
            _last_run.pop(key, None)

    return due


async def schedule_loop(tick_seconds: int | None = None) -> None:
    """Verifica periodicamente quais monitores venceram seu intervalo
    individual (`monitor.interval_seconds`) e enfileira a task de checagem.

    Roda em um "tick" curto e configurável (`SCHEDULER_TICK_SECONDS`) em vez
    de um intervalo fixo único, permitindo que cada monitor tenha sua
    própria frequência de verificação (ex.: um a cada 30s, outro a cada 5
    minutos) sem duplicar filas ou processos.
    """
    tick = tick_seconds or settings.SCHEDULER_TICK_SECONDS
    logger.info("Scheduler iniciado (tick=%ss)", tick)
    while True:
        try:
            async with AsyncSessionLocal() as db:
                due = await _due_monitors(db)
                for monitor in due:
                    await check_endpoint.kiq(str(monitor.id))
                if due:
                    logger.debug("Enfileirados %s monitor(es) nesta rodada", len(due))
        except Exception:  # noqa: BLE001 - o scheduler nunca deve morrer por um erro pontual
            logger.exception("Erro no loop do scheduler")
        await asyncio.sleep(tick)


if __name__ == "__main__":
    configure_logging()
    asyncio.run(schedule_loop())
