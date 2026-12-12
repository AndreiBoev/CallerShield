from __future__ import annotations

import argparse
import asyncio
import logging
import sys

import uvicorn

from app.api import create_app
from app.config import ServerConfig
from app.parser import normalize_bot_username
from app.telegram_web import MockLookupBackend, TelegramWebBackend


def build_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="CallerShield Telegram Web Bridge Server")
    parser.add_argument(
        "--login",
        action="store_true",
        help="Open Telegram Web in a browser to scan the QR code and persist the session.",
    )
    parser.add_argument(
        "--serve",
        action="store_true",
        help="Run the HTTP API server (default action).",
    )
    parser.add_argument(
        "--mock",
        action="store_true",
        help="Run with a mock OSINT backend (no Telegram Web browser required).",
    )
    parser.add_argument("--host", default=None, help="Bind host (default: 0.0.0.0)")
    parser.add_argument("--port", type=int, default=None, help="Bind port (default: 8000)")
    parser.add_argument("--bot", default=None, help="Default OSINT bot username")
    parser.add_argument("--api-key", default=None, help="Optional X-API-Key secret")
    parser.add_argument("--profile-dir", default=None, help="Chromium user data directory")
    headless_group = parser.add_mutually_exclusive_group()
    headless_group.add_argument("--headless", action="store_true", help="Run Chromium headless")
    headless_group.add_argument("--headed", action="store_true", help="Run Chromium with visible window")
    return parser


def main() -> int:
    logging.basicConfig(
        level=logging.INFO,
        format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
    )
    args = build_arg_parser().parse_args()
    cfg = ServerConfig()
    if args.host is not None:
        cfg.host = args.host
    if args.port is not None:
        cfg.port = args.port
    if args.bot is not None:
        cfg.default_bot = normalize_bot_username(args.bot)
    if args.api_key is not None:
        cfg.api_key = args.api_key
    if args.profile_dir is not None:
        cfg.profile_dir = args.profile_dir
    if args.headless:
        cfg.headless = True
    elif args.headed:
        cfg.headless = False

    if sys.platform == "win32":
        asyncio.set_event_loop_policy(asyncio.WindowsProactorEventLoopPolicy())

    if args.login:
        backend = TelegramWebBackend(profile_dir=cfg.profile_dir, headless=False)
        ok = asyncio.run(backend.login_interactive())
        return 0 if ok else 1

    if args.mock:
        cfg.mode = "mock"
        backend = MockLookupBackend()
    else:
        cfg.mode = "telegram_web"
        backend = TelegramWebBackend(profile_dir=cfg.profile_dir, headless=cfg.headless)

    app = create_app(backend=backend, config=cfg)
    uvicorn.run(app, host=cfg.host, port=cfg.port, loop="asyncio")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
