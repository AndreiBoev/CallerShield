# Архитектура CallerShield

## 1. Обзор и модули системы

CallerShield — нативный Android-клиент (`CallerShieldApp/`, Kotlin + Jetpack Compose + Material Design 3). Номер уходит OSINT-боту от пользовательской сессии TDLib на самом телефоне.

### Android-клиент (`CallerShieldApp/app/src/main/java/com/example/callershieldapp/`)

| Модуль / класс | Назначение |
|---|---|
| `MainActivity.kt` (`CallerShieldAppRoot`) | Единая точка входа, Material 3 `Scaffold` без нижней навигации, один прокручиваемый экран, `SnackbarHost`, управление разрешениями |
| `ui/screens/ProtectionScreen.kt` | Линия состояния `Звонок → Сессия → Бот`, кнопка «Тест уведомления», быстрая проверка номера |
| `ui/screens/SettingsScreen.kt` | Блок на том же экране: `api_id` / `api_hash`, телефон и код входа, username бота, разрешения |
| `ui/components/CallerShieldComponents.kt` | Переиспользуемые компоненты: `ShieldMark`, `SignalChainCard`, `PermissionStatusRow` |
| `ui/theme/` (`Color.kt`, `Type.kt`, `Theme.kt`) | Палитра «Пост охраны» (светлая и тёмная темы), семантические роли и табличная моноширинная типографика (`tnum`) |
| `ShieldCallScreeningService.kt` | `CallScreeningService` (Android 10+) — перехватывает входящий номер без блокировки звонка |
| `CallReceiver.kt` | Резервный `BroadcastReceiver` для `ACTION_PHONE_STATE_CHANGED` + генерация уведомления о звонке |
| `IncomingCallCoordinator.kt` | Дедупликация событий звонка (окно 15 с) и показ уведомления с кнопкой «Проверить» |
| `CheckActionActivity.kt` | Прозрачная `Activity` для кнопки «Проверить» в системном уведомлении |
| `TelegramUserClient.kt` | TDLib-сессия: вход по номеру и коду, отправка номера боту и сбор ответа |
| `PhoneNumbers.kt` | Нормализация номера к виду `+<цифры>` |
| `OsintReportParser.kt` | Чистый парсер древовидных отчётов ботов (ФИО, оператор, регион, теги телефонных книг, счётчик интереса, оценка риска) |
| `TelegramConfig.kt` | Локальное хранение настроек и истории (до 100 записей) в `SharedPreferences` + live-подписка UI |

## 2. Поток данных при входящем звонке

```mermaid
flowchart LR
    Call["Входящий звонок"] --> Screen["ShieldCallScreeningService / CallReceiver"]
    Screen --> Coord["IncomingCallCoordinator (дедупликация)"]
    Coord --> Note["Уведомление с кнопкой Проверить"]
    Note -->|Нажатие| Client["TelegramUserClient"]
    Client --> Bot["TDLib -> OSINT-бот"]
    Bot --> Client
    Client --> Store["TelegramConfig (история)"]
```

1. При звонке `ShieldCallScreeningService` (или `CallReceiver`) передаёт номер в `IncomingCallCoordinator`.
2. Координатор сохраняет номер и показывает уведомление с одной кнопкой «Проверить».
3. По нажатию `TelegramUserClient` пишет номер боту от авторизованного аккаунта.
4. Когда звонок переходит в `IDLE`, `CallReceiver` снимает уведомление.

## 3. Ключевое архитектурное решение и его цена

**Решение:** писать OSINT-боту с телефона через TDLib от пользовательской сессии (`api_id` / `api_hash` вводятся в настройках, в код не зашиты). Вход — номер, код и при необходимости облачный пароль.

- **Что получили:** запрос не зависит от ПК и веб-сервера; сессия сохраняется в `filesDir/tdlib`.
- **Цена решения:** нужны собственные ключи приложения с my.telegram.org и однократный вход по коду. Бот отвечает обычным сообщением, клиент ждёт его до 45 секунд.

## 4. Безопасность и минимальные разрешения

- **Разрешения Android:**
  - `READ_PHONE_STATE` — событие звонка и момент, когда вызов завершился. Номер на Android 10+ берётся из роли фильтрации звонков;
  - `POST_NOTIFICATIONS` — карточка звонка с кнопкой «Проверить»;
  - `INTERNET` — соединение TDLib с серверами Telegram.
- **Секреты и персональные данные:** никакие токены, API-ключи и реальные персональные данные не хранятся в коде или тестах. Сессия `.telegram_profile`, локальные настройки `local.properties` и сборки `*.apk` исключены через `.gitignore`.
