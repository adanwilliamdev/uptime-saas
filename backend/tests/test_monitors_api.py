"""Testes de integração do CRUD de monitores e endpoints de estatísticas."""
import pytest
from httpx import AsyncClient

pytestmark = pytest.mark.asyncio


async def _create_monitor(client: AsyncClient, **overrides) -> dict:
    payload = {
        "name": "api-principal",
        "url": "https://example.com/health",
        "interval_seconds": 30,
        "timeout_seconds": 5,
        "expected_status_code": 200,
    }
    payload.update(overrides)
    resp = await client.post("/monitors", json=payload)
    assert resp.status_code == 201, resp.text
    return resp.json()


async def test_criar_monitor_retorna_status_pending(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client)
    assert monitor["name"] == "api-principal"
    assert monitor["status"] == "pending"  # nunca checado ainda
    assert monitor["last_status"] is None
    assert monitor["failure_threshold"] == 2


async def test_criar_monitor_com_intervalo_customizado(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client, interval_seconds=120)
    assert monitor["interval_seconds"] == 120


async def test_criar_monitor_com_intervalo_abaixo_do_minimo_falha(auth_client: AsyncClient):
    resp = await auth_client.post(
        "/monitors",
        json={"name": "x", "url": "https://example.com", "interval_seconds": 5},
    )
    assert resp.status_code == 422


async def test_listar_monitores_retorna_apenas_do_usuario(client: AsyncClient):
    await client.post("/auth/register", json={"email": "u1@example.com", "password": "12345678"})
    login1 = await client.post("/auth/login", json={"email": "u1@example.com", "password": "12345678"})
    client.headers["Authorization"] = f"Bearer {login1.json()['access_token']}"
    await _create_monitor(client, name="monitor-do-u1")

    await client.post("/auth/register", json={"email": "u2@example.com", "password": "12345678"})
    login2 = await client.post("/auth/login", json={"email": "u2@example.com", "password": "12345678"})
    client.headers["Authorization"] = f"Bearer {login2.json()['access_token']}"

    resp = await client.get("/monitors")
    assert resp.status_code == 200
    assert resp.json() == []


async def test_atualizar_monitor(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client)
    resp = await auth_client.patch(f"/monitors/{monitor['id']}", json={"is_active": False})
    assert resp.status_code == 200
    body = resp.json()
    assert body["is_active"] is False
    assert body["status"] == "paused"


async def test_atualizar_monitor_de_outro_usuario_retorna_404(client: AsyncClient):
    await client.post("/auth/register", json={"email": "owner@example.com", "password": "12345678"})
    login = await client.post("/auth/login", json={"email": "owner@example.com", "password": "12345678"})
    client.headers["Authorization"] = f"Bearer {login.json()['access_token']}"
    monitor = await _create_monitor(client)

    await client.post("/auth/register", json={"email": "intruder@example.com", "password": "12345678"})
    login2 = await client.post("/auth/login", json={"email": "intruder@example.com", "password": "12345678"})
    client.headers["Authorization"] = f"Bearer {login2.json()['access_token']}"

    resp = await client.patch(f"/monitors/{monitor['id']}", json={"is_active": False})
    assert resp.status_code == 404


async def test_deletar_monitor(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client)
    resp = await auth_client.delete(f"/monitors/{monitor['id']}")
    assert resp.status_code == 204

    resp = await auth_client.get("/monitors")
    assert resp.json() == []


async def test_uptime_sem_checagens_retorna_zero(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client)
    resp = await auth_client.get(f"/monitors/{monitor['id']}/uptime")
    assert resp.status_code == 200
    body = resp.json()
    assert body["total_checks"] == 0
    assert body["uptime_percent"] == 0.0


async def test_history_endpoint_retorna_estrutura_de_buckets(auth_client: AsyncClient):
    monitor = await _create_monitor(auth_client)
    resp = await auth_client.get(f"/monitors/{monitor['id']}/history", params={"hours": 6, "bucket_minutes": 30})
    assert resp.status_code == 200
    body = resp.json()
    assert body["bucket_minutes"] == 30
    assert body["window_hours"] == 6
    assert body["buckets"] == []


async def test_monitor_com_webhook_invalido_falha_validacao(auth_client: AsyncClient):
    resp = await auth_client.post(
        "/monitors",
        json={"name": "x", "url": "https://example.com", "notify_webhook_url": "not-a-url"},
    )
    assert resp.status_code == 422
