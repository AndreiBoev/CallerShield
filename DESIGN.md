# CallerShield Design System — Concierge Slate & Signal

- **Platform:** Native Android (Jetpack Compose, Material Design 3, `minSdk = 24` / `targetSdk = 36`)
- **Mode:** `Operate`
- **Direction:** Architectural Concierge Slate & Signal («Пост охраны»)

## 1. Visual World & Color Tokens

Implemented in [Color.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/theme/Color.kt) and [Theme.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/theme/Theme.kt), with full Light and Dark theme parity (`dynamicColor` disabled so the brand palette remains consistent across wallpapers).

| Role | Light | Dark | Usage |
|---|---|---|---|
| `background` | `#EDF2F6` | `#0B161E` | Mineral slate / deep petrol ground |
| `surface` | `#FFFFFF` | `#12222E` | Primary dossier & settings surfaces |
| `surfaceVariant` | `#E0E8EE` | `#1A2E3D` | Tag pills, secondary wells, raw report box |
| `primary` | `#125A7D` | `#79C4EC` | Primary actions, formatted phone numbers |
| `outlineVariant` | `#D8E3EA` | `#243A4A` | Crisp 1dp card & list dividers |
| `heroContainer` | `#102533` | `#0D1D29` | Committed header card (`SignalChainCard`) & overlay header |
| `safeSignal` / `safeContainer` | `#127A56` / `#D9F5E9` | `#56D9AB` / `#103F30` | Active protection & identified low-risk caller |
| `warningSignal` / `warningContainer` | `#9C5D08` / `#FEF0D4` | `#F4C56D` / `#4F340B` | Checking state, missing permissions, caution badge |
| `dangerSignal` / `dangerContainer` | `#C42B3A` / `#FDE3E6` | `#FF8E98` / `#591922` | High interest (`>= 500`), spam keywords, errors |

## 2. Typography & Tabular Data

Implemented in [Type.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/theme/Type.kt) using `sp` units (verified at `font_scale = 1.3`):

- **UI Scale:** `headlineMedium` (`24.sp`), `titleLarge` (`20.sp`), `titleMedium` (`16.sp`), `titleSmall` (`14.sp`), `bodyLarge` (`15.sp`), `bodyMedium` (`14.sp`), `bodySmall` (`12.5.sp`), `labelLarge..Small` (`14.sp`–`11.sp`).
- **Tabular Monospace (`tnum`):** `PhoneMonoStyle` (`16.sp`, `FontFamily.Monospace`, `SemiBold`) and `DataMonoStyle` (`13.sp`, `FontFamily.Monospace`, `Medium`) for phone numbers, timestamps, and overflow/interest counters.

## 3. Navigation Shell & Signature Move

Implemented in [MainActivity.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/MainActivity.kt) and [CallerShieldComponents.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/components/CallerShieldComponents.kt):

- **3-Tab Material 3 `NavigationBar`:**
  1. **Защита** ([ProtectionScreen.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/screens/ProtectionScreen.kt)): `SignalChainCard`, conditional permission alert banner, primary CTA «Тест поп-апа звонка», quick manual number lookup card, and latest `ParsedDossierCard`.
  2. **История** ([HistoryScreen.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/screens/HistoryScreen.kt)): Real-time search across phone numbers, names, and phonebook tags; clear-history confirmation dialog; scrollable `LazyColumn` of `ParsedDossierCard`s opening `DossierDetailSheet` (`ModalBottomSheet`).
  3. **Настройки** ([SettingsScreen.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/screens/SettingsScreen.kt)): Floating overlay & auto-lookup switches, TDLib `api_id` / `api_hash`, phone-code login and bot username, 5 aligned `PermissionStatusRow`s, and a collapsible «Дополнительно» section for the legacy Bot API DEF/MNP fallback.
- **Signature Move (`SignalChainCard`):** Deep petrol-slate header card featuring a bespoke Canvas `ShieldMark` and a 3-node live signal chain (**Звонок → Сессия → Бот**) with fixed-width status cells and semantic status dots.
- **System Integration:** Edge-to-edge layout (`enableEdgeToEdge()`), `SnackbarHost` for transient feedback, and `BackHandler` returning from `История`/`Настройки` to `Защита`.

## 4. Floating Incoming-Call Overlay (`CallerOverlayController`)

Implemented in [CallerOverlayController.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/CallerOverlayController.kt) and [IncomingCallCoordinator.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/IncomingCallCoordinator.kt):

- Attached directly via `WindowManager` (`TYPE_APPLICATION_OVERLAY` / `FLAG_NOT_FOCUSABLE`) at `y = 156dp` below top heads-up call notifications, leaving bottom Answer/Decline dialer buttons unobstructed.
- Vertical drag gesture on the dark slate header lets the user reposition the card at any height; in-place state updates preserve that position.
- Supports 4 states:
  1. **Loading:** Pretty monospace phone number + tinted spinner + «Проверяем…» badge.
  2. **Manual Prompt** (when auto-lookup toggle is OFF): Number + «Проверить номер» button.
  3. **Dossier Result:** Risk badge, primary name, formatted phone, `carrier · region · age/DOB`, up to 3 phonebook tag chips + `+N` overflow badge, «Подробнее / Свернуть» inline scrollable raw report, and «В приложение» button.
  4. **Error:** Concise recovery message + «Повторить» button.
- Touch targets on dismiss (`48x48dp`) and action buttons (`minHeight = 48dp`) follow Android accessibility guidelines.
