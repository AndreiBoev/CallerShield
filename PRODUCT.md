# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Individual Android smartphone owners receiving calls from unknown numbers who need to decide within 2–5 seconds whether to answer or reject a call, and later review call-lookup history.

## Product Purpose

CallerShield identifies unknown incoming callers in real time using OSINT lookups via a connected local or remote web bridge (e.g., Telegram Web bot `@sh433_bot`, without requiring `my.telegram.org` app registration) and displays structured caller identity (name, carrier, region, phonebook tags, interest count) directly in a floating pop-up over the incoming call screen, plus a searchable local history.

## Positioning

Combines Android's Call Screening (`ROLE_CALL_SCREENING`) and floating call overlay (`SYSTEM_ALERT_WINDOW`) with a self-hosted Telegram Web OSINT bridge so users receive rich structured caller context during live ringing without needing Telegram MTProto developer API keys.

## Operating Context

Native Android app (Jetpack Compose, Material Design 3, `minSdk = 24` / `targetSdk = 36`) communicating with `server/` (`http://10.0.2.2:8000` on emulator or LAN IP on Wi-Fi). High-stress, one-handed 2–5 second scanning during ringing; calm configuration and history review between calls. Russian UI copy.

## Capabilities and Constraints

- Live incoming-call floating pop-up (`SYSTEM_ALERT_WINDOW`) over the incoming call screen: auto-lookup on incoming call by default with a toggle in Settings (when off, shows compact card with manual «Проверить» action to save bot quota).
- Structured parsing of OSINT bot reports (e.g. `@sh433_bot` tree output: phone, carrier, region, name, DOB/age, phonebook tags, banks/messengers/emails, interest count) into scannable summary + expandable full report.
- Material 3 bottom navigation with 3 destinations: **Защита** (Protection, live status, quick check, and popup preview), **История** (Lookup history and detail sheet), **Настройки** (Server connection, bot username, auto-lookup toggle, permissions, and collapsible «Дополнительно» for optional legacy Bot API DEF/MNP fallback).
- Strict adherence to Material Design 3, system Back, edge-to-edge insets, light & dark themes, 48dp minimum touch targets, and `sp` font scaling (`font_scale 1.3`).

## Evidence on Hand

- Live OSINT report structure from `@sh433_bot` (`├ Телефон`, `├ Оператор`, `├ Регион`, `└ Страна`, `Основные данные`, `ФИО`, `Дата рождения`, `Телефонные книги`, `Мобильный банк`, `Telegram`, `E-mail`, `ИНН`, `Интересовались этим`).
- Working Python FastAPI + Playwright web bridge (`server/`) and booted Android emulator `CallerShield_API36` (`emulator-5554`).

## Product Principles

1. **Glanceable in 2 seconds during a live ring:** lead with caller identity, carrier/region, and key tags; never obscure Answer/Decline controls.
2. **Honest live status:** permissions, overlay readiness, server reachability, and Telegram Web auth state visible at a glance without digging.
3. **Respect user quota & privacy:** configurable auto-lookup toggle, local-only history storage, clear loading/error states.
4. **Native Android craft:** Material 3 color/type/shape roles, tonal surfaces, bottom navigation, edge-to-edge insets, and full light/dark theme parity.
