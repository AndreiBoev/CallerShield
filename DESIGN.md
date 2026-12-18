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

- **Single screen:** status, quick lookup, and settings scroll together. [ProtectionScreen.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/screens/ProtectionScreen.kt) has `SignalChainCard`, a permission alert, «Тест уведомления», and manual lookup. [SettingsScreen.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/ui/screens/SettingsScreen.kt) continues on the same page with TDLib login and permission rows.
- **Signature Move (`SignalChainCard`):** Deep petrol-slate header card featuring a bespoke Canvas `ShieldMark` and a 3-node live signal chain (**Звонок → Сессия → Бот**) with fixed-width status cells and semantic status dots.
- **System Integration:** Edge-to-edge layout (`enableEdgeToEdge()`) and `SnackbarHost` for transient feedback.

## 4. Incoming-call notification

Implemented in [CallReceiver.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/CallReceiver.kt) and [IncomingCallCoordinator.kt](CallerShieldApp/app/src/main/java/com/example/callershieldapp/IncomingCallCoordinator.kt):

- One high-priority notification while the phone is ringing, with a single «Проверить» action.
- The notification stays until the call ends, then `CallReceiver` cancels it.
