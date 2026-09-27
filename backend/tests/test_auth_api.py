"""Testes de integração da API de autenticação, via httpx.AsyncClient."""
import pytest
from httpx import AsyncClient

pytestmark = pytest.mark.asyncio


async def test_register_cria_usuario(client: AsyncClient):
    resp = await client.post("/auth/register", json={"email": "a@example.com", "password": "12345678"})
    assert resp.status_code == 201
    body = resp.json()
    assert body["email"] == "a@example.com"
    assert "id" in body
    assert "hashed_password" not in body


async def test_register_com_email_duplicado_falha(client: AsyncClient):
    payload = {"email": "dup@example.com", "password": "12345678"}
    first = await client.post("/auth/register", json=payload)
    second = await client.post("/auth/register", json=payload)
    assert first.status_code == 201
    assert second.status_code == 400


async def test_login_com_credenciais_corretas_retorna_token(client: AsyncClient):
    await client.post("/auth/register", json={"email": "login@example.com", "password": "12345678"})
    resp = await client.post("/auth/login", json={"email": "login@example.com", "password": "12345678"})
    assert resp.status_code == 200
    body = resp.json()
    assert body["token_type"] == "bearer"
    assert body["access_token"]


async def test_login_com_senha_errada_retorna_401(client: AsyncClient):
    await client.post("/auth/register", json={"email": "wrong@example.com", "password": "12345678"})
    resp = await client.post("/auth/login", json={"email": "wrong@example.com", "password": "senha-errada"})
    assert resp.status_code == 401


async def test_me_sem_token_retorna_401(client: AsyncClient):
    resp = await client.get("/auth/me")
    assert resp.status_code == 401


async def test_me_com_token_retorna_usuario_autenticado(auth_client: AsyncClient):
    resp = await auth_client.get("/auth/me")
    assert resp.status_code == 200
    assert resp.json()["email"] == "tester@example.com"
