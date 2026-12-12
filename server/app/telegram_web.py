from __future__ import annotations

import asyncio
import logging
import time
from pathlib import Path
from typing import Protocol

from app.parser import clean_message_text, extract_new_replies, is_placeholder_reply

logger = logging.getLogger(__name__)

TELEGRAM_WEB_URL = "https://web.telegram.org/a/"


class LookupError(RuntimeError):
    """Base error for Telegram lookup failures."""


class NotLoggedInError(LookupError):
    """Raised when Telegram Web session is not authorized."""


class LookupTimeoutError(LookupError):
    """Raised when the bot does not reply within the configured timeout."""


class LookupBackend(Protocol):
    async def start(self) -> None: ...
    async def stop(self) -> None: ...
    async def status(self) -> dict[str, object]: ...
    async def lookup(self, phone: str, bot_username: str, timeout_sec: int) -> list[str]: ...


class MockLookupBackend:
    """In-memory mock backend for offline/emulator testing without Telegram Web login."""

    async def start(self) -> None:
        return None

    async def stop(self) -> None:
        return None

    async def status(self) -> dict[str, object]:
        return {"mode": "mock", "logged_in": True}

    async def lookup(self, phone: str, bot_username: str, timeout_sec: int) -> list[str]:
        await asyncio.sleep(0.05)
        return [
            f"├ Телефон: {phone}\n"
            "├ Оператор: ТестТелеком (демо)\n"
            "├ Регион: Москва\n"
            "└ Страна: Россия\n\n"
            "Основные данные\n"
            "├ ФИО: Тестовый Абонент (демо)\n"
            "├ Дата рождения: 01.01.1990\n"
            "└ Возраст: 36\n\n"
            "Телефонные книги: Курьер доставки, Интернет-магазин, Сервисный звонок, Тестовый контакт и еще 24 имен\n"
            "Интересовались этим: 120"
        ]


class TelegramWebBackend:
    """Playwright-backed Telegram Web A automation without my.telegram.org API keys."""

    def __init__(self, profile_dir: str, headless: bool = False) -> None:
        self._profile_dir = str(Path(profile_dir).resolve())
        self._headless = headless
        self._playwright = None
        self._context = None
        self._page = None
        self._lock = asyncio.Lock()
        self._bot_peer_cache: dict[str, str] = {}
        self._current_bot: str | None = None

    async def start(self) -> None:
        if self._context is not None:
            return
        from playwright.async_api import async_playwright

        Path(self._profile_dir).mkdir(parents=True, exist_ok=True)
        self._playwright = await async_playwright().start()
        self._context = await self._playwright.chromium.launch_persistent_context(
            user_data_dir=self._profile_dir,
            headless=self._headless,
            viewport={"width": 1280, "height": 900},
        )
        self._page = (
            self._context.pages[0]
            if self._context.pages
            else await self._context.new_page()
        )
        await self._page.goto(TELEGRAM_WEB_URL, wait_until="domcontentloaded")
        await self._wait_for_app_ready(timeout_sec=25.0)

    async def stop(self) -> None:
        self._current_bot = None
        if self._context is not None:
            try:
                await self._context.close()
            finally:
                self._context = None
                self._page = None
        if self._playwright is not None:
            try:
                await self._playwright.stop()
            finally:
                self._playwright = None

    async def _wait_for_app_ready(self, timeout_sec: float = 20.0) -> str:
        if self._page is None:
            return "none"
        deadline = time.monotonic() + timeout_sec
        while time.monotonic() < deadline:
            try:
                if await self._page.locator("#auth-qr-form, #auth-phone-number-form").count() > 0:
                    return "login"
                if await self._page.locator("#telegram-search-input, .chat-list, #LeftColumn").count() > 0:
                    return "ready"
            except Exception:
                pass
            await asyncio.sleep(0.4)
        return "timeout"

    async def _is_logged_in(self) -> bool:
        if self._page is None:
            return False
        state = await self._wait_for_app_ready(timeout_sec=10.0)
        return state == "ready"

    async def status(self) -> dict[str, object]:
        logged_in = await self._is_logged_in()
        return {"mode": "telegram_web", "logged_in": logged_in}

    async def login_interactive(self, wait_timeout_sec: int = 300) -> bool:
        """Open headed Chromium to let user scan Telegram Web QR code once."""
        self._headless = False
        await self.start()
        print("\n=== Авторизация в Telegram Web ===")
        print("1. Откройте Telegram на телефоне: Настройки -> Устройства -> Подключить устройство.")
        print("2. Отсканируйте QR-код в открывшемся окне браузера (или войдите по номеру).")
        print(f"Ожидание входа (до {wait_timeout_sec} сек)...")

        deadline = time.monotonic() + wait_timeout_sec
        try:
            while time.monotonic() < deadline:
                if await self._is_logged_in():
                    print("Успешный вход! Сессия сохранена в", self._profile_dir)
                    await asyncio.sleep(2.0)
                    return True
                await asyncio.sleep(1.0)
            print("Таймаут ожидания входа в Telegram Web.")
            return False
        finally:
            await self.stop()

    async def _close_right_column_if_open(self) -> None:
        if self._page is None:
            return
        try:
            close_btn = self._page.locator('#RightColumn button[aria-label="Close"]').first
            if await close_btn.count() > 0 and await close_btn.is_visible():
                await close_btn.click()
                await asyncio.sleep(0.3)
        except Exception:
            pass

    async def _verify_open_chat_username(self, bot_username: str) -> bool:
        """Open chat info panel and check whether the chat handle matches @bot_username."""
        if self._page is None:
            return False
        target_handle = f"@{bot_username}".lower()
        chat_info = self._page.locator(".MiddleHeader .ChatInfo").first
        if await chat_info.count() == 0:
            return False
        await chat_info.click()
        await asyncio.sleep(1.0)
        right_col = self._page.locator("#RightColumn")
        if await right_col.count() == 0:
            return False
        right_text = (await right_col.inner_text()).lower()
        await self._close_right_column_if_open()
        return target_handle in right_text

    async def _clear_search_box(self) -> None:
        if self._page is None:
            return
        try:
            search = self._page.locator("#telegram-search-input").first
            if await search.count() > 0:
                val = await search.input_value()
                if val:
                    await search.click()
                    await self._page.keyboard.press("Control+A")
                    await self._page.keyboard.press("Backspace")
                    await asyncio.sleep(0.2)
        except Exception:
            pass

    async def _open_bot_chat(self, bot_username: str) -> None:
        if self._page is None:
            raise LookupError("Browser page is not initialized")

        normalized = bot_username.lower()
        if self._current_bot == normalized:
            comp = self._page.locator("#editable-message-text").first
            if await comp.count() > 0 and await comp.is_visible():
                return

        search = self._page.locator("#telegram-search-input").first
        await search.wait_for(state="visible", timeout=10_000)
        await search.click()
        await self._page.keyboard.press("Control+A")
        await self._page.keyboard.press("Backspace")
        await self._page.keyboard.type(f"@{bot_username}", delay=20)
        await asyncio.sleep(2.5)

        # Fast path: cached peer_id from previous verified lookup
        cached_peer_id = self._bot_peer_cache.get(normalized)
        if cached_peer_id:
            cached_loc = self._page.locator(
                f'#LeftColumn .ListItem:visible:has([data-peer-id="{cached_peer_id}"])'
            ).first
            if await cached_loc.count() > 0:
                await cached_loc.click()
                await asyncio.sleep(1.0)
                self._current_bot = normalized
                return

        items = await self._page.evaluate("""() => {
            const nodes = Array.from(document.querySelectorAll('#LeftColumn .ListItem'))
                .filter(el => el.offsetParent !== null);
            return nodes.map((el, idx) => ({
                idx,
                text: (el.innerText || '').trim(),
                peerId: el.querySelector('[data-peer-id]')?.getAttribute('data-peer-id') || ''
            }));
        }""")

        if not items:
            await self._clear_search_box()
            raise LookupError(f"Бот @{bot_username} не найден в поиске Telegram Web.")

        # Order candidates: exact @username mention first, then entries with 'bot' subtitle, then others.
        def sort_key(item: dict[str, object]) -> tuple[int, int]:
            txt = str(item.get("text", "")).lower()
            if f"@{normalized}" in txt or normalized in txt:
                return (0, int(item["idx"]))
            if "\nbot" in txt or txt.endswith("bot"):
                return (1, int(item["idx"]))
            return (2, int(item["idx"]))

        ordered = sorted(items, key=sort_key)
        vis_locator = self._page.locator("#LeftColumn .ListItem:visible")

        for cand in ordered[:5]:
            idx = int(cand["idx"])
            peer_id = str(cand.get("peerId", ""))
            await vis_locator.nth(idx).click()
            await asyncio.sleep(1.2)
            if await self._verify_open_chat_username(bot_username):
                if peer_id:
                    self._bot_peer_cache[normalized] = peer_id
                self._current_bot = normalized
                return

            # Re-open search results if needed before checking next candidate
            if await vis_locator.count() == 0:
                await search.click()
                await self._page.keyboard.press("Control+A")
                await self._page.keyboard.press("Backspace")
                await self._page.keyboard.type(f"@{bot_username}", delay=20)
                await asyncio.sleep(2.0)

        await self._clear_search_box()
        raise LookupError(f"Не удалось открыть чат с ботом @{bot_username} в Telegram Web.")

    async def _collect_incoming_texts(self) -> list[str]:
        if self._page is None:
            return []
        raw_items = await self._page.evaluate("""() => {
            const nodes = Array.from(document.querySelectorAll('.Message:not(.own) .text-content'));
            return nodes.slice(-15).map(node => ({
                text: node.innerText || '',
                metas: Array.from(node.querySelectorAll('.MessageMeta, .message-meta')).map(m => m.innerText || '')
            }));
        }""")
        texts: list[str] = []
        for item in raw_items:
            cleaned = clean_message_text(item.get("text", ""), item.get("metas", []))
            if cleaned:
                texts.append(cleaned)
        return texts

    async def _ensure_composer(self):
        if self._page is None:
            raise LookupError("Browser page is not initialized")

        start_btn = self._page.locator(
            "button:has-text('START'), button:has-text('Начать'), button:has-text('Запустить')"
        ).first
        try:
            if await start_btn.count() > 0 and await start_btn.is_visible():
                await start_btn.click()
                await asyncio.sleep(2.0)
        except Exception:
            pass

        selectors = [
            "#editable-message-text",
            '[contenteditable="true"].input-message-input',
            'div[role="textbox"][contenteditable="true"]',
        ]
        for selector in selectors:
            loc = self._page.locator(selector).first
            try:
                await loc.wait_for(state="visible", timeout=8000)
                return loc
            except Exception:
                continue
        raise LookupError("Поле ввода сообщения в чате с ботом не найдено.")

    async def lookup(self, phone: str, bot_username: str, timeout_sec: int) -> list[str]:
        async with self._lock:
            if self._page is None:
                await self.start()
            assert self._page is not None

            if not await self._is_logged_in():
                raise NotLoggedInError(
                    "Сессия Telegram Web не авторизована. Запустите сервер с флагом --login."
                )

            logger.info("Opening chat with @%s", bot_username)
            await self._open_bot_chat(bot_username)

            composer = await self._ensure_composer()
            await asyncio.sleep(0.5)
            before_texts = await self._collect_incoming_texts()

            await composer.click()
            await self._page.keyboard.press("Control+A")
            await self._page.keyboard.press("Backspace")
            await self._page.keyboard.insert_text(phone)
            await asyncio.sleep(0.2)
            await self._page.keyboard.press("Enter")

            deadline = time.monotonic() + timeout_sec
            settle_deadline: float | None = None
            latest_replies: list[str] = []

            while time.monotonic() < deadline:
                await asyncio.sleep(0.5)
                after_texts = await self._collect_incoming_texts()
                new_replies = extract_new_replies(before_texts, after_texts)
                non_placeholders = [r for r in new_replies if not is_placeholder_reply(r)]
                if non_placeholders:
                    latest_replies = non_placeholders
                    if settle_deadline is None:
                        settle_deadline = min(deadline, time.monotonic() + 2.0)
                    elif time.monotonic() >= settle_deadline:
                        return latest_replies
                elif settle_deadline is not None and time.monotonic() >= settle_deadline:
                    return latest_replies

            if latest_replies:
                return latest_replies
            raise LookupTimeoutError(
                f"Бот @{bot_username} не ответил за {timeout_sec} сек."
            )
