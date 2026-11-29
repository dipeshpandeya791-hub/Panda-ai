# Project state

Paste this file at the start of a new chat, **together with the master prompts**.

## Current step
v0.1.0 test APK is built by GitHub Actions on branch `app-v0.1`. Next: the owner runs
[CHECKLIST.md](CHECKLIST.md) on the phone and reports failures. `main` has not been changed.

## Inputs
- Three prompts: Spanda master prompt (arrived cut off inside F5), PandaPal (30 features),
  SPIDER AI (70 features). Status of the 100 listed features: [FEATURES.md](FEATURES.md).
- Phone: Xiaomi Redmi 12; variant, RAM, Android and MIUI/HyperOS versions **unknown**.
- Beginner; zero budget; languages English, Hindi, Nepali. Default character assumed Panda.

## Decisions
- The offline-first phone app comes first. No Brain Server, web console or AI model yet.
- No Firebase, analytics or crash SDKs.
- Command patterns instead of a downloaded model, to keep the first APK small and testable.
- WhatsApp only fills in the text, so it is medium risk; the person presses Send.
  A risky screen tap confirms the button name, **not** recipient and message. This is
  weaker than the SPIDER confirmation rule.
- Online voices are never used for replies.
- Edit `design/tools/build_characters.py`, not generated art.
- The repository is public: never commit keys, `.env` or keystores.

## Pinned versions (checked 2026-11-29)
AGP 9.5.1 · Gradle 9.9.3 · Kotlin 2.4.21 · KSP 2.3.12 · Hilt 2.60.1 · Compose BOM 2026.11.01 ·
core 1.19.1 · activity 1.13.0 · lifecycle 2.11.1 · savedstate 1.5.0 · navigation 2.10.2 ·
Room 2.8.5 · DataStore 1.3.0 · coroutines 1.11.0 · serialization 1.12.0 · OkHttp 5.3.1 ·
JUnit 4.13.2 · compileSdk 37.1 · targetSdk 37 · minSdk 26 · CI JDK 21, Java target 17.

## Verification
- Unit tests, lint, APK signature check: CI `build` job.
- `tools/smoke_test.py` on Android 13 and 15 emulators: CI `emulator-test` jobs.
- **Nothing is verified on a real phone.** The emulator has no microphone, SIM, flashlight or MIUI.
- A separate AI code review was attempted and did not run (usage limit). The same assistant
  that wrote the code reviewed it.

## Known gaps
- Only one signing key per build, so updates may need an uninstall.
- Dependency licences and versions should be rechecked before any public release.
