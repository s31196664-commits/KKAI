# kkAI Android 基础版 Implementation Plan

> **For agentic workers:** Integrate the isolated build, API and update modules in parallel with the native UI and test the integrated APK.

**Goal:** Build an installable Android version of kkAI for local AI conversations and personas.
**Architecture:** Android platform Views with phone-first liquid-glass surfaces, local versioned state, encrypted API key, bounded file import, HTTP JSON adapters and static update feed.
**Tech Stack:** Android 8+, Java, Android SDK, no third-party runtime libraries.
**Spec:** User-provided 基础版需求清单 and three screenshots; server connection details excluded from the product.

## Global Constraints

- Start on 消息. Navigation is 消息 / 联系人 / 设置, tap and horizontal drag.
- PIN and delete chats independently from deleting personas. User-message operations affect only the paired round.
- API is OpenAI-compatible; updates come from a configurable static feed. No key or deployment secret in APK.
- Light/dark and a custom background; titles, navigation, action rows and sheets share the glass appearance.

## Review Focus

- Regenerating a reply after earlier editing preserves later rounds and uses only preceding context.
- Withdrawing an earlier round removes its user message and corresponding answer only.
- Persisting conversations across process restarts does not retain a plaintext API key.
- Switching tabs/pickers while requests are pending does not change the destination persona.
- Corrupt, older or differently signed APKs must not open the system installer.

## Tasks

- [x] Timeline: add regression assertions for history prefixes, replacement, single-message removal and withdrawal; implement and run plain-JVM test.
- [x] Store/Media: save app state atomically, assign monotonic 00001 persona number, protect secrets with Android Keystore, copy bounded content from the OS; integrate manifest/provider.
- [x] Native shells and forms: launch, tap/drag navigation, search/index, details, persona creation/editing/AI generation, API model fetch, appearance and update settings.
- [x] Chat: keyboard-safe composer, files/photos, asynchronous turn routing, intuitive editing/retry and three draft suggestions.
- [x] Build/verify: signed APK, Java core/API/update checks, install and smoke UI when an Android runtime is available; package app/source and publishing instructions.


Verification: Signed APK v2/v3, 20 timeline checks, 7 API tests, 32 update checks and static feed publication verified. No physical device was connected; the official Android Emulator did not boot on this Windows host.
