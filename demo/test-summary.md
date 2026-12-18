# Отчёт о проверке и тестировании

Отчёт снят с тега `v1.0-demo`. На ветке `feature/tdlib-user-session` каталога `server/` нет, проверка номера идёт через TDLib на телефоне.

- **Дата проверки:** `2026-12-11`
- **Ветка / версия:** `feat/telegram-web-bridge` (тег `v1.0-demo`)
- **Среда:**
  - Windows 10/11 (x64), PowerShell 5.1
  - Microsoft OpenJDK `21.0.13.1 LTS`, Gradle `9.2.1`, AGP `9.0.1`, Kotlin `2.0.21`
  - Android SDK `36.1` (`compileSdk = 36.1`, `minSdk = 24`, `targetSdk = 36`)
  - Android Emulator `37.3.10.0`, AVD `CallerShield_API36` (`pixel_7`, Google APIs Android API 36, `google_apis/x86_64`)
  - Python `3.11.16` (через `uv 0.12.5`), FastAPI `0.166.0`, Playwright `1.65.3`

## 1. Автоматизированные тесты Android

**Команда:**
```powershell
cd c:\WORK\CallerShield\CallerShieldApp
.\gradlew.bat testDebugUnitTest --no-daemon
```

**Результат:** `BUILD SUCCESSFUL` — **11 тестов пройдено, 0 ошибок, 0 пропусков**:
- `com.example.callershieldapp.ExampleUnitTest`: 1 тест (`0` ошибок)
- `com.example.callershieldapp.OsintReportParserTest`: 5 тестов (`0` ошибок) — разбор древовидного отчёта, тегов телефонных книг, счётчика интереса, DEF/MNP-ответа, ошибочного ответа и форматирования номера
- `com.example.callershieldapp.ServerProtocolTest`: 5 тестов (`0` ошибок) — нормализация URL/номера/username, сборка JSON-запроса, разбор ответов `200`, `401`, `502`, `503`, `504`

## 2. Автоматизированные тесты сервера (`server/`)

**Команда:**
```powershell
cd c:\WORK\CallerShield\server
uv run pytest -v
```

**Результат:** **9 passed, 0 failed** (`0.53s`):
- `tests/test_api.py` (4 теста): `/health`, `POST /api/lookup`, `/api/history` в mock-режиме; валидация пустого/некорректного номера (`400`); проверка `X-API-Key` (`401`/`200`); маппинг `NotLoggedInError` → `503` и `LookupTimeoutError` → `504`.
- `tests/test_parser.py` (5 тестов): очистка `.MessageMeta` и `\u00a0`, нормализация телефонов и username, распознавание временных заглушек («Идёт поиск…»), извлечение новых/отредактированных сообщений.

## 3. Проверка на эмуляторе `CallerShield_API36`

Проверена в режиме `--mock` (синтетические данные) и дополнительно подтверждена в живом режиме с подключённой сессией Telegram Web (`@sh433_bot`, `POST /api/lookup` → `200 OK`):
- Главный экран **Защита** с активной цепочкой `Звонок → Сервер → Бот` ([01-protection-main.png](screenshots/01-protection-main.png));
- Плавающий поп-ап поверх домашнего экрана с синтетическим досье ([02-incoming-call-popup.png](screenshots/02-incoming-call-popup.png));
- Вкладка **История** с сохранённой проверкой и поиском ([03-history-screen.png](screenshots/03-history-screen.png));
- Обработка недоступности сервера без падения приложения с кнопкой «Повторить» ([04-error-state.png](screenshots/04-error-state.png));
- Тёмная тема интерфейса ([05-dark-theme.png](screenshots/05-dark-theme.png)) и системный масштаб шрифта `1.3x`.
