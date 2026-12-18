# CallerShield — определитель входящих звонков с OSINT-досье

**CallerShield** — нативное Android-приложение (Jetpack Compose + Material Design 3) для идентификации неизвестных входящих звонков и оценки риска в реальном времени.

- **Пользователь:** владелец Android-смартфона, которому нужно за 2–5 секунд во время входящего вызова понять, кто звонит (имя/ФИО, оператор, регион, теги из телефонных книг, счётчик интереса), и при необходимости просмотреть историю проверок позже.
- **Основной сценарий:** при входящем вызове `ShieldCallScreeningService` / `CallReceiver` передают номер в `IncomingCallCoordinator`. Приложение показывает плавающий поп-ап поверх экрана звонка (`CallerOverlayController` через `SYSTEM_ALERT_WINDOW`), от имени авторизованного аккаунта пишет номер OSINT-боту через TDLib (`TelegramUserClient`) и показывает досье прямо во время звонка, сохраняя карточку в локальной истории. Веб-сервер приложением не используется.

## Структура репозитория

```text
CallerShield/
├── README.md                          # Цель, сценарий, среда, сборка, запуск и проверка
├── .gitignore                         # Исключения для ключей, APK, .venv, .telegram_profile и local.properties
├── DESIGN.md                          # Дизайн-система Material 3 и спецификация оверлея
├── PRODUCT.md                         # Продуктовый контекст и ограничения
├── CallerShieldApp/                   # Android-клиент (Kotlin, Jetpack Compose, Material 3)
│   ├── app/src/main/                  # Исходники клиента, манифест и ресурсы
│   └── app/src/test/                  # Unit-тесты (ExampleUnitTest, OsintReportParserTest)
├── server/                            # Веб-сервер моста (Python, FastAPI, Playwright)
│   ├── main.py                        # Точка входа (--mock, --login, --serve)
│   ├── .env.example                   # Пример переменных окружения
│   ├── app/                           # API, конфигурация, парсер и Playwright-бэкенд
│   └── tests/                         # Автотесты сервера (pytest)
├── docs/
│   ├── architecture.md                # Модули, поток данных, спорное архитектурное решение
│   ├── acceptance.md                  # Сценарии ручной приёмки и ошибочные кейсы
│   └── ai-usage.md                    # Применение ИИ и перечень ручных проверок/исправлений
└── demo/
    ├── screenshots/                   # Скриншоты основного сценария, оверлея, ошибки и тёмной темы
    └── test-summary.md                # Дата, среда, команды и результаты автотестов
```

## Поддерживаемая платформа и проверенная среда

- **Android-клиент:** `minSdk = 26` (Android 8.0), `targetSdk = 36`, `compileSdk = 36.1`. TDLib (`tdlib-android` 0.1.3).
- **Инструменты сборки (проверено):**
  - Microsoft OpenJDK `21.0.13.1 LTS` (`gradle/gradle-daemon-jvm.properties`: `toolchainVersion=21`)
  - Gradle `9.2.1` (wrapper), Android Gradle Plugin `9.0.1`, Kotlin `2.0.21`, Compose BOM `2024.09.00`
  - Android SDK `platforms;android-36.1`, `build-tools;36.1.0`
  - Эмулятор: Android Emulator `37.3.10.0`, AVD `CallerShield_API36` (`pixel_7`, Android API 36, `google_apis/x86_64`)
- **Серверная часть (проверено):** Python `3.11.16` (через `uv 0.12.5`), FastAPI `0.166.0`, Uvicorn `0.56.0`, Playwright `1.65.3`.

## Запуск с чистой копии и проверка тестами

На этой ветке приложение не обращается к `server/`. Каталог сервера в репозитории остаётся, но клиент его не вызывает.

### Шаг 1. Сборка и установка Android-приложения

Создайте `CallerShieldApp/local.properties` с путём к вашему Android SDK (файл игнорируется Git):

```properties
sdk.dir=C\:\\Users\\<User>\\AppData\\Local\\Android\\Sdk
```

Соберите отладочный APK и установите на запущенный эмулятор (или устройство по USB):

```powershell
cd CallerShieldApp
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
adb shell pm grant com.example.callershieldapp android.permission.READ_PHONE_STATE
adb shell pm grant com.example.callershieldapp android.permission.READ_CALL_LOG
adb shell pm grant com.example.callershieldapp android.permission.POST_NOTIFICATIONS
adb shell appops set com.example.callershieldapp SYSTEM_ALERT_WINDOW allow
adb shell am start -n com.example.callershieldapp/.MainActivity
```

- В **Настройках** укажите свой `api_id`, `api_hash` и username OSINT-бота, затем войдите по номеру и коду из Telegram. Ключи в код не зашиты.
- Нажмите **«Тест поп-апа звонка»** на вкладке **Защита** — поверх экрана появится плавающая карточка. Досье придёт, когда сессия авторизована и бот ответит.

### Шаг 2. Запуск автоматических тестов

**Android unit-тесты:**
```powershell
cd CallerShieldApp
.\gradlew.bat testDebugUnitTest --no-daemon
```
Ожидаемый результат: `BUILD SUCCESSFUL` (`ExampleUnitTest`, `OsintReportParserTest`).

## Документация и свидетельства проверки

- [Архитектура и модули](docs/architecture.md) — модули клиента, поток звонка и TDLib-сессия.
- [Сценарии приёмки](docs/acceptance.md) — пошаговые ручные сценарии проверки, включая ошибочный и граничный кейсы.
- [Использование ИИ и перепроверка](docs/ai-usage.md) — где применялся ИИ и какие проблемы были выявлены и исправлены вручную.
- [Результаты проверок](demo/test-summary.md) и [скриншоты](demo/screenshots/) — отчёт о прогонах и снимки экранов.
- [Дизайн-система](DESIGN.md) — палитра Material 3, типографика и спецификация плавающего оверлея.

## Известные ограничения и версия сдачи

- **Ветка:** `feature/tdlib-user-session`. Запрос идёт с телефона через пользовательскую сессию TDLib.
- **Ограничения:**
  1. На Android 13+ при установке APK вручную для части системных разрешений может потребоваться «Разрешить ограниченные настройки» в карточке приложения; на эмуляторе `SYSTEM_ALERT_WINDOW` удобно выдаётся через `appops`.
  2. Нужны собственные `api_id` и `api_hash` с my.telegram.org и вход по номеру и коду. Сессия хранится в `filesDir/tdlib`.
  3. На Android-эмуляторе входящий GSM-звонок через `adb emu gsm call` не всегда пробрасывается в `CallScreeningService` из-за отсутствия активной SIM/телефонии образа, поэтому сценарий оверлея дополнительно проверяется кнопкой **«Тест поп-апа звонка»**.
  4. Резервный режим личного Bot API (в разделе «Дополнительно» в настройках) опирается на открытые справочники DEF/MNP и не возвращает ФИО без подключённого OSINT-бота.
