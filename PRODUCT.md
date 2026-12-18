# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Individual Android smartphone owners receiving calls from unknown numbers who need to decide within 2–5 seconds whether to answer or reject a call, and later review call-lookup history.

## Product Purpose

CallerShield identifies unknown incoming callers in real time. The phone sends the number to an OSINT Telegram bot from the user's own TDLib session and shows structured caller identity (name, carrier, region, phonebook tags, interest count) in a floating pop-up over the incoming call screen, plus a searchable local history.

## Positioning

Combines Android's Call Screening (`ROLE_CALL_SCREENING`) and floating call overlay (`SYSTEM_ALERT_WINDOW`) with an on-device TDLib user session so the phone can message an OSINT bot during live ringing. `api_id` and `api_hash` are entered in Settings and are not hardcoded.

## Operating Context

Native Android app (Jetpack Compose, Material Design 3, `minSdk = 26` / `targetSdk = 36`). On this branch the phone queries the OSINT bot through a TDLib user session. High-stress, one-handed 2–5 second scanning during ringing; calm configuration and history review between calls. Russian UI copy.

## Capabilities and Constraints

- Live incoming-call floating pop-up (`SYSTEM_ALERT_WINDOW`) over the incoming call screen: auto-lookup on incoming call by default with a toggle in Settings (when off, shows compact card with manual «Проверить» action to save bot quota).
- Structured parsing of OSINT bot reports (e.g. `@sh433_bot` tree output: phone, carrier, region, name, DOB/age, phonebook tags, banks/messengers/emails, interest count) into scannable summary + expandable full report.
- Material 3 bottom navigation with 3 destinations: **Защита** (Protection, live status, quick check, and popup preview), **История** (Lookup history and detail sheet), **Настройки** (TDLib `api_id` / `api_hash`, phone-code login, bot username, auto-lookup toggle, permissions, and collapsible «Дополнительно» for optional legacy Bot API DEF/MNP fallback).
- Strict adherence to Material Design 3, system Back, edge-to-edge insets, light & dark themes, 48dp minimum touch targets, and `sp` font scaling (`font_scale 1.3`).

## Evidence on Hand

- Live OSINT report structure from `@sh433_bot` (`├ Телефон`, `├ Оператор`, `├ Регион`, `└ Страна`, `Основные данные`, `ФИО`, `Дата рождения`, `Телефонные книги`, `Мобильный банк`, `Telegram`, `E-mail`, `ИНН`, `Интересовались этим`).
- On-device TDLib session (`TelegramUserClient`) and a booted Android emulator `CallerShield_API36` (`emulator-5554`).

## Product Principles

1. **Glanceable in 2 seconds during a live ring:** lead with caller identity, carrier/region, and key tags; never obscure Answer/Decline controls.
2. **Honest live status:** permissions, overlay readiness, and whether the Telegram session is signed in, visible at a glance without digging.
3. **Respect user quota & privacy:** configurable auto-lookup toggle, local-only history storage, clear loading/error states.
4. **Native Android craft:** Material 3 color/type/shape roles, tonal surfaces, bottom navigation, edge-to-edge insets, and full light/dark theme parity.
