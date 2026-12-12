from __future__ import annotations

import os
from dataclasses import dataclass


def _env_bool(name: str, default: bool) -> bool:
    raw = os.environ.get(name)
    if raw is None:
        return default
    return raw.strip().lower() in {"1", "true", "yes", "on"}


@dataclass(slots=True)
class ServerConfig:
    """Configuration for the CallerShield Telegram Web bridge server."""

    host: str = os.environ.get("CALLERSHIELD_HOST", "0.0.0.0")
    port: int = int(os.environ.get("CALLERSHIELD_PORT", "8000"))
    default_bot: str = os.environ.get("CALLERSHIELD_DEFAULT_BOT", "sh433_bot")
    api_key: str = os.environ.get("CALLERSHIELD_API_KEY", "")
    profile_dir: str = os.environ.get("CALLERSHIELD_PROFILE_DIR", ".telegram_profile")
    headless: bool = _env_bool("CALLERSHIELD_HEADLESS", False)
    mode: str = os.environ.get("CALLERSHIELD_MODE", "telegram_web")
    timeout_sec: int = int(os.environ.get("CALLERSHIELD_TIMEOUT_SEC", "35"))
