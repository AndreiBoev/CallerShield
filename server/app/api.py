from __future__ import annotations

import time
from collections import deque
from contextlib import asynccontextmanager
from typing import Any

from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field

from app.config import ServerConfig
from app.parser import normalize_bot_username, normalize_phone
from app.telegram_web import LookupBackend, LookupTimeoutError, NotLoggedInError


class LookupRequest(BaseModel):
    phone: str = Field(..., min_length=1)
    bot_username: str = ""
    timeout_sec: int | None = Field(default=None, ge=5, le=120)


def create_app(backend: LookupBackend, config: ServerConfig) -> FastAPI:
    history: deque[dict[str, Any]] = deque(maxlen=100)

    @asynccontextmanager
    async def lifespan(_app: FastAPI):
        await backend.start()
        try:
            yield
        finally:
            await backend.stop()

    app = FastAPI(title="CallerShield Telegram Web Bridge", lifespan=lifespan)

    def require_api_key(x_api_key: str | None = Header(default=None)) -> None:
        if config.api_key and x_api_key != config.api_key:
            raise HTTPException(status_code=401, detail="Неверный или отсутствующий X-API-Key")

    @app.get("/health", dependencies=[Depends(require_api_key)])
    async def health() -> dict[str, Any]:
        st = await backend.status()
        return {
            "status": "ok",
            "mode": st.get("mode", config.mode),
            "logged_in": bool(st.get("logged_in", False)),
            "default_bot": normalize_bot_username(config.default_bot),
        }

    @app.post("/api/lookup", dependencies=[Depends(require_api_key)])
    async def lookup(req: LookupRequest) -> JSONResponse:
        phone = normalize_phone(req.phone)
        if not phone:
            return JSONResponse(
                status_code=400,
                content={"ok": False, "error": "Некорректный номер телефона (нет цифр)."},
            )

        bot = normalize_bot_username(req.bot_username or config.default_bot)
        if not bot:
            return JSONResponse(
                status_code=400,
                content={"ok": False, "error": "Не указан username OSINT-бота."},
            )

        timeout_sec = req.timeout_sec or config.timeout_sec
        started = time.monotonic()
        try:
            messages = await backend.lookup(phone, bot, timeout_sec)
        except NotLoggedInError as exc:
            return JSONResponse(status_code=503, content={"ok": False, "error": str(exc)})
        except LookupTimeoutError as exc:
            return JSONResponse(status_code=504, content={"ok": False, "error": str(exc)})
        except Exception as exc:
            return JSONResponse(
                status_code=502,
                content={"ok": False, "error": f"Ошибка обращения к Telegram Web: {exc}"},
            )

        elapsed_ms = int((time.monotonic() - started) * 1000)
        report = "\n\n".join(messages)
        st = await backend.status()
        source = str(st.get("mode", config.mode))
        record = {
            "ok": True,
            "phone": phone,
            "bot": bot,
            "source": source,
            "report": report,
            "messages": messages,
            "elapsed_ms": elapsed_ms,
        }
        history.appendleft(record)
        return JSONResponse(status_code=200, content=record)

    @app.get("/api/history", dependencies=[Depends(require_api_key)])
    async def get_history() -> dict[str, Any]:
        return {"items": list(history)}

    return app
