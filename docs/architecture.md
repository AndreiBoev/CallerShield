# Архитектура CallerShield

## 1. Обзор и модули системы

На этой ветке CallerShield — нативный Android-клиент (`CallerShieldApp/`, Kotlin + Jetpack Compose + Material Design 3). Номер уходит OSINT-боту от пользовательской сессии TDLib на самом телефоне. Каталог `server/` в репозитории остаётся, клиент его не вызывает.

### Android-клиент (`CallerShieldApp/app/src/main/java/com/example/callershieldapp/`)

| Модуль / класс | Назначение |
|---|---|
| `MainActivity.kt` (`CallerShieldAppRoot`) | Единая точка входа, Material 3 `Scaffold`, 3 вкладки (`Защита`, `История`, `Настройки`), `SnackbarHost`, `BackHandler`, управление разрешениями |
| `ui/screens/ProtectionScreen.kt` | Главный экран: линия состояния `Звонок → Сессия → Бот`, кнопка «Тест поп-апа звонка», быстрая проверка номера, карточка последнего досье |
| `ui/screens/HistoryScreen.kt` | Поиск по истории проверок, очистка с подтверждением, детальная шторка отчёта |
| `ui/screens/SettingsScreen.kt` | Настройки поп-апа, `api_id` / `api_hash`, телефон и код входа, username бота, разрешения, сворачиваемый раздел «Дополнительно» |
| `ui/components/CallerShieldComponents.kt` | Переиспользуемые компоненты: `ShieldMark`, `SignalChainCard`, `RiskBadge`, `ParsedDossierCard`, `DossierDetailSheet`, `PermissionStatusRow` |
| `ui/theme/` (`Color.kt`, `Type.kt`, `Theme.kt`) | Палитра «Пост охраны» (светлая и тёмная темы), семантические роли и табличная моноширинная типографика (`tnum`) |
| `ShieldCallScreeningService.kt` | `CallScreeningService` (Android 10+) — перехватывает входящий номер без блокировки звонка |
| `CallReceiver.kt` | Резервный `BroadcastReceiver` для `ACTION_PHONE_STATE_CHANGED` + генерация уведомления о звонке |
| `IncomingCallCoordinator.kt` | Дедупликация событий звонка (окно 15 с), управление показом поп-апа и запуском автопроверки |
| `CallerOverlayController.kt` | Плавающий оверлей поверх экрана вызова через `WindowManager` (`TYPE_APPLICATION_OVERLAY`), перетаскивание по вертикали, 4 состояния (`loading`, `manual`, `result`, `error`) |
| `CheckActionActivity.kt` | Прозрачная `Activity` для кнопки «Проверить» в системном уведомлении |
| `TelegramUserClient.kt` | TDLib-сессия: вход по номеру и коду, отправка номера боту и сбор ответа |
| `PhoneNumbers.kt` | Нормализация номера к виду `+<цифры>` |
| `OsintReportParser.kt` | Чистый парсер древовидных отчётов ботов (ФИО, оператор, регион, теги телефонных книг, счётчик интереса, оценка риска) |
| `TelegramConfig.kt` | Локальное хранение настроек и истории (до 100 записей) в `SharedPreferences` + live-подписка UI |
| `TelegramSender.kt` и `OsintLookup.kt` | Опциональный резервный режим: DEF/MNP-сводка через открытые справочники и отправка через личный Bot API |

## 2. Поток данных при входящем звонке

```mermaid
flowchart LR
    Call["Входящий звонок"] --> Screen["ShieldCallScreeningService / CallReceiver"]
    Screen --> Coord["IncomingCallCoordinator (дедупликация)"]
    Coord -->|Поп-ап включён| Overlay["CallerOverlayController (WindowManager)"]
    Coord -->|Автопроверка ON| Client["TelegramUserClient"]
    Client --> Bot["TDLib -> OSINT-бот"]
    Bot --> Client
    Client --> Parser["OsintReportParser.parse()"]
    Parser --> Overlay
    Client --> Store["TelegramConfig (история + UI)"]
```

1. При звонке `ShieldCallScreeningService` (или `CallReceiver`) передаёт номер в `IncomingCallCoordinator`.
2. Координатор сохраняет номер в `IncomingNumberStore`, показывает системное уведомление и открывает плавающий поп-ап через `CallerOverlayController`.
3. Если включена автопроверка (по умолчанию — да), `TelegramUserClient` пишет номер боту от авторизованного аккаунта; если выключена — поп-ап ждёт нажатия кнопки «Проверить номер».
4. Ответ бота приходит сообщением в тот же чат и собирается клиентом.
5. `OsintReportParser` выделяет ФИО, оператора, регион, теги и риск; поп-ап перестраивается на месте с сохранением позиции на экране, а запись добавляется в историю.

## 3. Ключевое архитектурное решение и его цена

**Решение:** писать OSINT-боту с телефона через TDLib от пользовательской сессии (`api_id` / `api_hash` вводятся в настройках, в код не зашиты). Вход — номер, код и при необходимости облачный пароль.

- **Что получили:** запрос не зависит от ПК и веб-сервера; сессия сохраняется в `filesDir/tdlib`.
- **Цена решения:** нужны собственные ключи приложения с my.telegram.org и однократный вход по коду. Бот отвечает обычным сообщением, клиент ждёт его до 45 секунд.

Дополнительно в Android-клиенте для поп-апа выбран прямой `WindowManager` на `MainLooper` с нативными View (`CallerOverlayController`) вместо запуска фонового `Service` + `ComposeView`, что исключает падения из-за ограничений фонового запуска сервисов на Android 8–16 и отсутствия `LifecycleOwner`.

## 4. Безопасность и минимальные разрешения

- **Разрешения Android:**
  - `READ_PHONE_STATE` и `READ_CALL_LOG` — определение события звонка и резервное получение номера (Android 10+);
  - `POST_NOTIFICATIONS` — уведомления о звонках и полученных отчётах;
  - `SYSTEM_ALERT_WINDOW` — плавающий поп-ап поверх экрана звонка;
  - `INTERNET` — соединение TDLib с серверами Telegram.
- **Секреты и персональные данные:** никакие токены, API-ключи и реальные персональные данные не хранятся в коде или тестах. Сессия `.telegram_profile`, локальные настройки `local.properties` и сборки `*.apk` исключены через `.gitignore`.
