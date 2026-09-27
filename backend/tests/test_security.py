"""Testes unitários de app.core.security (hash de senha e JWT)."""
import time

import pytest
from jose import jwt

from app.core.config import settings
from app.core.security import create_access_token, decode_access_token, hash_password, verify_password


def test_hash_password_gera_hash_diferente_da_senha_original():
    hashed = hash_password("minha-senha-123")
    assert hashed != "minha-senha-123"
    assert hashed.startswith("$2b$")


def test_verify_password_aceita_senha_correta():
    hashed = hash_password("minha-senha-123")
    assert verify_password("minha-senha-123", hashed) is True


def test_verify_password_rejeita_senha_incorreta():
    hashed = hash_password("minha-senha-123")
    assert verify_password("senha-errada", hashed) is False


def test_create_access_token_contem_subject_e_expiracao():
    token = create_access_token(subject="user-123")
    payload = jwt.decode(token, settings.SECRET_KEY, algorithms=[settings.ALGORITHM])
    assert payload["sub"] == "user-123"
    assert "exp" in payload


def test_decode_access_token_roundtrip():
    token = create_access_token(subject="user-abc")
    payload = decode_access_token(token)
    assert payload["sub"] == "user-abc"


def test_decode_access_token_invalido_lanca_erro():
    with pytest.raises(Exception):
        decode_access_token("token-invalido-e-mal-formado")
