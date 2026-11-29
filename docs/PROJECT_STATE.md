# Project state

Paste this file at the start of a new chat, **together with the full master prompt**.

## Current step
M0 (design) delivered, **waiting for the owner's OK**. No app code exists yet.

## Blocker
The master prompt arrived cut off inside F5. Still needed: rest of F5, F6-F46, and
sections 9-16 (including 10 brain layers, 11 screens, 13 safety, 14 performance,
16 milestones). Do not invent them.

## The brief so far
- Free, voice-controlled Android assistant; floating Panda or Spider; "Spanda" is a
  working name. Offline-first. Optional Python FastAPI + Gemini Brain Server and
  React + Three.js web console.
- Kotlin, Compose, Material 3, minSdk 26, Hilt, Coroutines/Flow, Room, DataStore.
- Zero budget. No paid APIs, ads, login, analytics, crash SDKs or Firebase.
- Privacy on-device by default; visible notification; show when data is sent.
- One milestone at a time; build, commit, give test steps, stop for "continue".
- Complete files only; no TODOs, stubs or fake data; never claim untested features.

## Setup
| Item | Value |
|---|---|
| Phone | Xiaomi Redmi 12; variant, RAM, OS, Android version, Play services: **unknown** |
| Computer | **unknown** (assume none: GitHub Actions builds the APK) |
| Level | beginner |
| Default character | **unconfirmed**, assumed Panda |
| Languages | English, Hindi, Nepali |
| Brain Server | **unknown** (assume skip for now) |
| Figma | no link given; using fallback spec files |

## Decisions and assumptions (M0)
- Characters are generated from `design/tools/build_characters.py`. Edit the script,
  not the SVG output (unless art moves to Figma).
- Light `primary` is `#2B6E35` for contrast; Bamboo Green is `primaryContainer`.
- Devanagari uses the Android system font (Fredoka and Inter do not cover it).
- The Figma connector was not used; no file was created in the owner's Figma account.
- Page 3 screens are provisional until section 11 arrives.
- The GitHub repo is **public**: never commit keys, `.env` or keystores.

## Pinned versions
None yet. Verify and pin when the Android project is created.

## What is verified
- `python3 design/tools/check_design.py`: 6115 checks, 0 failures (token contrast,
  SVG structure, required layers and states).
- Contact sheets in `design/preview/` were inspected in desktop Chromium.

## Not verified
- Import into Figma; parsing by Android `PathParser`; look and speed on the phone;
  Devanagari layout; any animation.

## Known issues
- Spider raised-leg poses are busy at small sizes; check at 72 dp on the phone.
- None other so far.

## Next step
1. Owner sends the rest of the prompt and the empty setup values.
2. Owner approves or requests design changes.
3. Complete the screens from section 11, then start the next milestone in section 16.
