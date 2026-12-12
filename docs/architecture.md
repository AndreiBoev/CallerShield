# Архитектура CallerShield

## 1. Обзор и модули системы

CallerShield состоит из нативного Android-клиента (`CallerShieldApp/`, Kotlin + Jetpack Compose + Material Design 3) и вспомогательного HTTP-сервера (`server/`, Python + FastAPI + Playwright).

### Android-клиент (`CallerShieldApp/app/src/main/java/com/example/callershieldapp/`)

| Модуль / класс | Назначение |
|---|---|
| `MainActivity.kt` (`CallerShieldAppRoot`) | Единая точка входа, Material 3 `Scaffold`, 3 вкладки (`Защита`, `История`, `Настройки`), `SnackbarHost`, `BackHandler`, управление разрешениями |
| `ui/screens/ProtectionScreen.kt` | Главный экран: линия состояния `Звонок → Сервер → Бот`, кнопка «Тест поп-апа звонка», быстрая проверка номера, карточка последнего досье |
| `ui/screens/HistoryScreen.kt` | Поиск по истории проверок, очистка с подтверждением, детальная шторка отчёта |
| `ui/screens/SettingsScreen.kt` | Настройки поп-апа («Автопроверка при звонке», «Плавающий поп-ап»), конфигурация веб-сервера, статус всех 5 разрешений, сворачиваемый раздел «Дополнительно» |
| `ui/components/CallerShieldComponents.kt` | Переиспользуемые компоненты: `ShieldMark`, `SignalChainCard`, `RiskBadge`, `ParsedDossierCard`, `DossierDetailSheet`, `PermissionStatusRow` |
| `ui/theme/` (`Color.kt`, `Type.kt`, `Theme.kt`) | Палитра «Пост охраны» (светлая и тёмная темы), семантические роли и табличная моноширинная типографика (`tnum`) |
| `ShieldCallScreeningService.kt` | `CallScreeningService` (Android 10+) — перехватывает входящий номер без блокировки звонка |
| `CallReceiver.kt` | Резервный `BroadcastReceiver` для `ACTION_PHONE_STATE_CHANGED` + генерация уведомления о звонке |
| `IncomingCallCoordinator.kt` | Дедупликация событий звонка (окно 15 с), управление показом поп-апа и запуском автопроверки |
| `CallerOverlayController.kt` | Плавающий оверлей поверх экрана вызова через `WindowManager` (`TYPE_APPLICATION_OVERLAY`), перетаскивание по вертикали, 4 состояния (`loading`, `manual`, `result`, `error`) |
| `CheckActionActivity.kt` | Прозрачная `Activity` для кнопки «Проверить» в системном уведомлении |
| `ServerClient.kt` и `ServerProtocol.kt` | HTTP-клиент (`GET /health`, `POST /api/lookup`), сериализация запросов и разбор ответов без сторонних сетевых библиотек |
| `OsintReportParser.kt` | Чистый парсер древовидных отчётов ботов (ФИО, оператор, регион, теги телефонных книг, счётчик интереса, оценка риска) |
| `TelegramConfig.kt` | Локальное хранение настроек и истории (до 100 записей) в `SharedPreferences` + live-подписка UI |
| `TelegramSender.kt` и `OsintLookup.kt` | Опциональный резервный режим: DEF/MNP-сводка через открытые справочники и отправка через личный Bot API |

### Веб-сервер (`server/`)

| Модуль | Назначение |
|---|---|
| `main.py` | CLI-вход (`--mock`, `--login`, `--serve`), настройка `WindowsProactorEventLoopPolicy` на Windows |
| `app/api.py` | FastAPI-приложение: `GET /health`, `POST /api/lookup`, `GET /api/history`, проверка `X-API-Key` |
| `app/telegram_web.py` | `MockLookupBackend` (синтетические данные для демо) и `TelegramWebBackend` (Playwright + Chromium) |
| `app/parser.py` | Нормализация номера/username, фильтр временных статусов («Идёт поиск…»), очистка `.MessageMeta` и дифф новых сообщений |
| `app/config.py` | Чтение параметров из переменных окружения `CALLERSHIELD_*` |

## 2. Поток данных при входящем звонке

```mermaid
flowchart LR
    Call["Входящий звонок"] --> Screen["ShieldCallScreeningService / CallReceiver"]
    Screen --> Coord["IncomingCallCoordinator (дедупликация)"]
    Coord -->|Поп-ап включён| Overlay["CallerOverlayController (WindowManager)"]
    Coord -->|Автопроверка ON| Client["ServerClient -> POST /api/lookup"]
    Client --> API["FastAPI server/app/api.py"]
    API -->|режим --mock| Mock["MockLookupBackend (синтетический ответ)"]
    API -->|режим --serve| Web["TelegramWebBackend (Playwright -> web.telegram.org)"]
    API --> Client
    Client --> Parser["OsintReportParser.parse()"]
    Parser --> Overlay
    Client --> Store["TelegramConfig (история + UI)"]
```

1. При звонке `ShieldCallScreeningService` (или `CallReceiver`) передаёт номер в `IncomingCallCoordinator`.
2. Координатор сохраняет номер в `IncomingNumberStore`, показывает системное уведомление и открывает плавающий поп-ап через `CallerOverlayController`.
3. Если включена автопроверка (по умолчанию — да), `ServerClient` отправляет `POST /api/lookup` на сервер; если выключена — поп-ап ждёт нажатия кнопки «Проверить номер».
4. Сервер возвращает текстовый отчёт (`MockLookupBackend` в `--mock` или реальный ответ бота из `web.telegram.org/a/` в `--serve`).
5. `OsintReportParser` выделяет ФИО, оператора, регион, теги и риск; поп-ап перестраивается на месте с сохранением позиции на экране, а запись добавляется в историю.

## 3. Ключевое архитектурное решение и его цена

**Решение:** вынести взаимодействие с Telegram OSINT-ботами в отдельный локальный/удалённый веб-мост на `FastAPI + Playwright` (`server/`), вместо интеграции MTProto/TDLib на телефон (требующей регистрации `api_id`/`api_hash` на `my.telegram.org`) или использования одного лишь Bot API (в Telegram бот технически не может писать другому боту).

- **Что получили:**
  - приложение работает с любыми Telegram-ботами без регистрации разработчика на `my.telegram.org` и без прохождения антиспама формы создания приложения;
  - клиент остаётся лёгким, без нативных C++ библиотек TDLib и без необходимости держать сам клиент Telegram на том же телефоне;
  - режим `--mock` позволяет полностью воспроизводить и тестировать сценарий без реального аккаунта Telegram.
- **Цена решения:**
  - для живой работы с ботами требуется запущенный сервер-мост на ПК или собственном сервере и однократный вход в `web.telegram.org` по QR-коду;
  - парсинг DOM веб-клиента (`#telegram-search-input`, `.Message:not(.own) .text-content`) чувствителен к крупным изменениям вёрстки `web.telegram.org/a/`;
  - для локальной разработки и эмулятора разрешён cleartext HTTP (`network_security_config.xml`), поэтому при публикации вне локальной сети сервер нужно выносить за HTTPS-прокси и включать `X-API-Key`.
- **Альтернатива:** в соседней ветке репозитория (`feat/telegram-notification-listener`) реализован полностью автономный вариант на одном телефоне без внешнего сервера — через `NotificationListenerService` + Deep Link `tg://resolve?domain=...` и кэширование `RemoteInput`. Он не требует ПК, но обязывает держать Telegram с включёнными текстовыми уведомлениями на том же устройстве.

Дополнительно в Android-клиенте для поп-апа выбран прямой `WindowManager` на `MainLooper` с нативными View (`CallerOverlayController`) вместо запуска фонового `Service` + `ComposeView`, что исключает падения из-за ограничений фонового запуска сервисов на Android 8–16 и отсутствия `LifecycleOwner`.

## 4. Безопасность и минимальные разрешения

- **Разрешения Android:**
  - `READ_PHONE_STATE` и `READ_CALL_LOG` — определение события звонка и резервное получение номера (Android 10+);
  - `POST_NOTIFICATIONS` — уведомления о звонках и полученных отчётах;
  - `SYSTEM_ALERT_WINDOW` — плавающий поп-ап поверх экрана звонка;
  - `INTERNET` — запросы к настроенному пользователем веб-серверу.
- **Секреты и персональные данные:** никакие токены, API-ключи и реальные персональные данные не хранятся в коде или тестах. Сессия `.telegram_profile`, локальные настройки `local.properties` и сборки `*.apk` исключены через `.gitignore`.
