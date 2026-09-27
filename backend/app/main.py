import asyncio
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import Response

from app.api.v1 import auth, monitors, ws
from app.core.config import settings
from app.core.logging import configure_logging, get_logger
from app.core.metrics import (
    HTTP_REQUEST_DURATION_SECONDS,
    HTTP_REQUESTS_TOTAL,
    refresh_monitor_gauges,
    render_metrics,
)
from app.db.session import AsyncSessionLocal

configure_logging()
logger = get_logger("app.api")

_background_tasks: set[asyncio.Task] = set()


async def _metrics_refresh_loop() -> None:
    while True:
        try:
            async with AsyncSessionLocal() as db:
                await refresh_monitor_gauges(db)
        except Exception:  # noqa: BLE001
            logger.exception("Falha ao atualizar métricas agregadas")
        await asyncio.sleep(settings.METRICS_REFRESH_SECONDS)


@asynccontextmanager
async def lifespan(app: FastAPI):
    task = asyncio.create_task(_metrics_refresh_loop())
    _background_tasks.add(task)
    logger.info("API iniciada")
    yield
    task.cancel()
    logger.info("API finalizada")


app = FastAPI(title="Uptime SaaS API", version="1.1.0", lifespan=lifespan)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["http://localhost:3000"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.middleware("http")
async def observability_middleware(request: Request, call_next):
    """Loga e registra métricas Prometheus para cada requisição HTTP."""
    start = time.perf_counter()
    path = request.url.path
    response = await call_next(request)
    duration = time.perf_counter() - start

    # Usa o template de rota (ex.: /monitors/{monitor_id}) quando disponível,
    # evitando explosão de séries temporais por causa dos IDs.
    route = request.scope.get("route")
    label_path = getattr(route, "path", path)

    HTTP_REQUESTS_TOTAL.labels(
        method=request.method, path=label_path, status_code=str(response.status_code)
    ).inc()
    HTTP_REQUEST_DURATION_SECONDS.labels(method=request.method, path=label_path).observe(duration)

    logger.info(
        "%s %s -> %s (%.1fms)",
        request.method,
        path,
        response.status_code,
        duration * 1000,
        extra={"duration_ms": round(duration * 1000, 2), "status_code": response.status_code},
    )
    return response


app.include_router(auth.router, prefix="/api/v1")
app.include_router(monitors.router, prefix="/api/v1")
app.include_router(ws.router)


@app.get("/health")
async def health():
    return {"status": "ok"}


@app.get("/metrics")
async def metrics():
    body, content_type = render_metrics()
    return Response(content=body, media_type=content_type)
