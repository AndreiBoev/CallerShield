from __future__ import annotations

from fastapi.testclient import TestClient

from app.api import create_app
from app.config import ServerConfig
from app.telegram_web import LookupTimeoutError, MockLookupBackend, NotLoggedInError


class _NotLoggedInBackend(MockLookupBackend):
    async def status(self) -> dict[str, object]:
        return {"mode": "telegram_web", "logged_in": False}

    async def lookup(self, phone: str, bot_username: str, timeout_sec: int) -> list[str]:
        raise NotLoggedInError("Not logged in")


class _TimeoutBackend(MockLookupBackend):
    async def lookup(self, phone: str, bot_username: str, timeout_sec: int) -> list[str]:
        raise LookupTimeoutError("Timed out")


def test_health_and_lookup_and_history_with_mock():
    cfg = ServerConfig(default_bot="sherlockproject_robot", api_key="", mode="mock")
    with TestClient(create_app(MockLookupBackend(), cfg)) as client:
        h = client.get("/health")
        assert h.status_code == 200
        assert h.json()["logged_in"] is True
        assert h.json()["mode"] == "mock"

        resp = client.post("/api/lookup", json={"phone": "+7 (999) 123-45-67"})
        assert resp.status_code == 200
        data = resp.json()
        assert data["ok"] is True
        assert data["phone"] == "+79991234567"
        assert data["bot"] == "sherlockproject_robot"
        assert "ТестТелеком" in data["report"]

        hist = client.get("/api/history")
        assert hist.status_code == 200
        assert len(hist.json()["items"]) == 1


def test_lookup_rejects_invalid_phone():
    cfg = ServerConfig(default_bot="sherlockproject_robot", api_key="")
    with TestClient(create_app(MockLookupBackend(), cfg)) as client:
        resp = client.post("/api/lookup", json={"phone": "unknown"})
        assert resp.status_code == 400
        assert resp.json()["ok"] is False


def test_api_key_auth():
    cfg = ServerConfig(default_bot="sherlockproject_robot", api_key="secret-123")
    with TestClient(create_app(MockLookupBackend(), cfg)) as client:
        assert client.get("/health").status_code == 401
        assert client.post("/api/lookup", json={"phone": "+79991234567"}).status_code == 401
        ok = client.get("/health", headers={"X-API-Key": "secret-123"})
        assert ok.status_code == 200


def test_not_logged_in_and_timeout_status_codes():
    cfg = ServerConfig(default_bot="sherlockproject_robot", api_key="")
    with TestClient(create_app(_NotLoggedInBackend(), cfg)) as client:
        r503 = client.post("/api/lookup", json={"phone": "+79991234567"})
        assert r503.status_code == 503
        assert r503.json()["ok"] is False

    with TestClient(create_app(_TimeoutBackend(), cfg)) as client:
        r504 = client.post("/api/lookup", json={"phone": "+79991234567"})
        assert r504.status_code == 504
        assert r504.json()["ok"] is False
