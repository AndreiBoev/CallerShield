# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

Android phone owners who want to check an unfamiliar caller during ringing or review an incoming call later. Users can opt in to checking saved contacts.

## Product Purpose

CallerShield gives users a way to send a phone number to a configured Telegram bot from a live call notification, call history, or manual entry. The app shows call status while the phone rings and keeps a local record of incoming calls and missed calls for later review.

## Positioning

A native Android caller lookup app that uses Android Call Screening and a TDLib session on the phone. The user decides which number to send and when. The current Android client communicates with Telegram directly using the user's Telegram session and application credentials.

## Operating Context

Kotlin, Jetpack Compose, and Material Design 3 with Russian interface text. The main screen serves both a quick response to a call and slower setup or history review between calls. The client targets Android SDK 36, compiles against SDK 36.1, and supports installation from API 26. The call screening role and contact setting are available from Android 10.

## Capabilities and Constraints

- One active incoming-call notification with a manual «Проверить» action. It clears when ringing ends. A missed call creates or increments a separate notification for that number. The same number can have an incoming and a missed notification at the same time.
- Up to 47 missed-call cards are shown individually. When space runs out, a summary opens the full local list. Android call-state events can make a rejected call look like a missed one. Ambiguous changes, such as call waiting, do not increase the missed count.
- Local incoming-call history with the latest three entries on Home and up to 100 entries in the full list. Each entry can be checked independently and shows the number, time, and known outcome.
- «Проверять номера контактов» is off by default. When enabled with contacts access, known contacts can appear in notifications and history, with the contact's display name shown under the number in history.
- Manual lookup and Telegram account setup share international phone input. The field recognizes a typed country code, formats as the user types, cleans pasted numbers, and offers a searchable country picker. Faint zero placeholders show available positions and are excluded from the value sent.
- Users supply a Telegram `api_id`, `api_hash`, and the bot username. The current UI confirms that a reply arrived. Call history stays in the app's local database.

## Evidence on Hand

- The Android client built successfully with lint and JVM tests for call lifecycle and international phone input.
- The main app was installed on an HONOR 200 Pro with Android 16. The country picker and progressive number formatting were checked in both manual lookup and Telegram account setup.
- The `server/`, `demo/`, `docs/`, and `DESIGN.md` files supplied by the prior web-bridge version remain available as reference for that implementation.

## Product Principles

1. **Keep the call controls clear.** Show a concise native notification while ringing and let the user choose whether to check it.
2. **Use the number the user can see.** A call, history row, or manual field supplies its own number to the check action.
3. **Keep local history predictable.** Preserve previous missed calls across new calls and group repeat misses by number. Record only calls whose numbers the app can establish.
4. **Honor the user's contact setting.** Request contacts access when needed and use that setting for history and notification eligibility.
5. **Use native Android controls.** Keep Material 3 components, accessible touch targets, system Back, and support for light and dark themes.
