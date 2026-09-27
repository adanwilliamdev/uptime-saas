import uuid
from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, Depends, HTTPException, Query
from sqlalchemy import desc, func, select
from sqlalchemy.ext.asyncio import AsyncSession

from app.api.deps import get_current_user
from app.db.session import get_db
from app.models.models import Incident, Monitor, PingLog, User
from app.schemas.schemas import (
    HistoryBucket,
    IncidentOut,
    MonitorCreate,
    MonitorHistory,
    MonitorOut,
    MonitorUpdate,
    PingLogOut,
)

router = APIRouter(prefix="/monitors", tags=["monitors"])


async def _get_owned_monitor(db: AsyncSession, monitor_id: uuid.UUID, user: User) -> Monitor:
    monitor = await db.get(Monitor, monitor_id)
    if not monitor or monitor.user_id != user.id:
        raise HTTPException(404, "Monitor não encontrado")
    return monitor


@router.get("", response_model=list[MonitorOut])
async def list_monitors(
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    rows = await db.scalars(
        select(Monitor).where(Monitor.user_id == current.id).order_by(Monitor.created_at.desc())
    )
    return list(rows)


@router.post("", response_model=MonitorOut, status_code=201)
async def create_monitor(
    data: MonitorCreate,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    payload = data.model_dump()
    payload["url"] = str(data.url)
    if payload.get("notify_webhook_url"):
        payload["notify_webhook_url"] = str(data.notify_webhook_url)
    monitor = Monitor(user_id=current.id, **payload)
    db.add(monitor)
    await db.commit()
    await db.refresh(monitor)
    return monitor


@router.patch("/{monitor_id}", response_model=MonitorOut)
async def update_monitor(
    monitor_id: uuid.UUID,
    data: MonitorUpdate,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    monitor = await _get_owned_monitor(db, monitor_id, current)

    for field, value in data.model_dump(exclude_unset=True).items():
        if field in ("url", "notify_webhook_url") and value is not None:
            value = str(getattr(data, field))
        setattr(monitor, field, value)

    await db.commit()
    await db.refresh(monitor)
    return monitor


@router.delete("/{monitor_id}", status_code=204)
async def delete_monitor(
    monitor_id: uuid.UUID,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    monitor = await _get_owned_monitor(db, monitor_id, current)
    await db.delete(monitor)
    await db.commit()


@router.get("/{monitor_id}/logs", response_model=list[PingLogOut])
async def get_logs(
    monitor_id: uuid.UUID,
    hours: int = 24,
    limit: int = 500,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    await _get_owned_monitor(db, monitor_id, current)

    since = datetime.now(timezone.utc) - timedelta(hours=hours)
    rows = await db.scalars(
        select(PingLog)
        .where(PingLog.monitor_id == monitor_id, PingLog.created_at >= since)
        .order_by(desc(PingLog.created_at))
        .limit(limit)
    )
    return list(rows)


@router.get("/{monitor_id}/uptime")
async def get_uptime(
    monitor_id: uuid.UUID,
    days: int = 7,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    await _get_owned_monitor(db, monitor_id, current)

    since = datetime.now(timezone.utc) - timedelta(days=days)
    total = await db.scalar(
        select(func.count()).where(PingLog.monitor_id == monitor_id, PingLog.created_at >= since)
    )
    up = await db.scalar(
        select(func.count()).where(
            PingLog.monitor_id == monitor_id,
            PingLog.created_at >= since,
            PingLog.is_up.is_(True),
        )
    )
    avg_latency = await db.scalar(
        select(func.avg(PingLog.response_time_ms)).where(
            PingLog.monitor_id == monitor_id,
            PingLog.created_at >= since,
            PingLog.is_up.is_(True),
        )
    )

    uptime_pct = (up / total * 100) if total else 0.0
    return {
        "monitor_id": str(monitor_id),
        "window_days": days,
        "total_checks": total or 0,
        "successful_checks": up or 0,
        "uptime_percent": round(uptime_pct, 3),
        "avg_latency_ms": round(float(avg_latency or 0.0), 2),
    }


@router.get("/{monitor_id}/history", response_model=MonitorHistory)
async def get_history(
    monitor_id: uuid.UUID,
    hours: int = Query(default=24, ge=1, le=24 * 30),
    bucket_minutes: int = Query(default=60, ge=1, le=1440),
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    """Série histórica agregada em intervalos (buckets), pronta para
    alimentar gráficos de disponibilidade e latência no frontend.
    """
    await _get_owned_monitor(db, monitor_id, current)

    since = datetime.now(timezone.utc) - timedelta(hours=hours)
    rows = await db.execute(
        select(PingLog.created_at, PingLog.is_up, PingLog.response_time_ms)
        .where(PingLog.monitor_id == monitor_id, PingLog.created_at >= since)
        .order_by(PingLog.created_at.asc())
    )
    logs = rows.all()

    bucket_delta = timedelta(minutes=bucket_minutes)
    buckets: dict[datetime, list] = {}

    for created_at, is_up, response_time_ms in logs:
        if created_at.tzinfo is None:
            created_at = created_at.replace(tzinfo=timezone.utc)
        elapsed = created_at - since
        bucket_index = int(elapsed / bucket_delta)
        bucket_start = since + bucket_index * bucket_delta
        buckets.setdefault(bucket_start, []).append((is_up, response_time_ms))

    result: list[HistoryBucket] = []
    for bucket_start in sorted(buckets.keys()):
        entries = buckets[bucket_start]
        total = len(entries)
        up_count = sum(1 for is_up, _ in entries if is_up)
        latencies = sorted(rt for is_up, rt in entries if is_up)
        avg_latency = sum(latencies) / len(latencies) if latencies else 0.0
        p95_latency = latencies[int(len(latencies) * 0.95) - 1] if latencies else 0.0

        result.append(
            HistoryBucket(
                bucket_start=bucket_start,
                total_checks=total,
                up_checks=up_count,
                uptime_percent=round((up_count / total * 100) if total else 0.0, 2),
                avg_latency_ms=round(avg_latency, 2),
                p95_latency_ms=round(p95_latency, 2),
            )
        )

    return MonitorHistory(
        monitor_id=monitor_id,
        bucket_minutes=bucket_minutes,
        window_hours=hours,
        buckets=result,
    )


@router.get("/{monitor_id}/incidents", response_model=list[IncidentOut])
async def get_incidents(
    monitor_id: uuid.UUID,
    limit: int = 50,
    db: AsyncSession = Depends(get_db),
    current: User = Depends(get_current_user),
):
    await _get_owned_monitor(db, monitor_id, current)
    rows = await db.scalars(
        select(Incident)
        .where(Incident.monitor_id == monitor_id)
        .order_by(desc(Incident.started_at))
        .limit(limit)
    )
    return list(rows)
