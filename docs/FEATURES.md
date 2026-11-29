# Feature status (v0.1.0)

- **WORKS**: a named automated test passes on an Android emulator. **Not yet tried on your Redmi 12.**
- **PARTLY**: only part of the feature exists. The notes say which part, and whether it is tested.
- **UNTESTED**: the code is in the app, but nothing proves it works yet. Use [CHECKLIST.md](CHECKLIST.md).
- **NOT BUILT**: not in this version.

Test names in *italics* are checks in [tools/smoke_test.py](../tools/smoke_test.py). Names in `code` are unit tests.
Results for any version are under the repository's **Actions** tab.

## Things Android does not allow

- Ordinary apps can't switch Wi-Fi, hotspot or airplane mode directly. The app opens the settings page instead.
- The app never bypasses the lock screen.

## SPIDER AI list

**70 features:** 4 work, 22 partly built, 13 built but untested, 31 not built.

### Voice

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 1 | Push-to-talk | UNTESTED | The emulator has no microphone. Check on the phone. |
| 2 | Continuous conversation | NOT BUILT |  |
| 3 | Wake word | NOT BUILT |  |
| 4 | Live partial transcript | UNTESTED |  |
| 5 | Reply streaming sentence by sentence | NOT BUILT |  |
| 6 | Barge-in | PARTLY | Tapping Talk interrupts. You can't interrupt by voice. Untested. |
| 7 | English, Hindi, Nepali | PARTLY | Typed command patterns pass unit tests (`english`, `hindi`, `nepali`). Replies are English. Voice depends on your phone. Hindi and Nepali cover fewer commands. |
| 8 | Voice, speed, pitch | PARTLY | Speed, pitch and language. No voice picker. Untested. |
| 9 | Custom voice shortcuts | NOT BUILT |  |

### Brain

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 10 | Streaming AI chat | NOT BUILT | No AI model in this version. It follows fixed command patterns. |
| 11 | AI function-calling loop | NOT BUILT |  |
| 12 | Swappable AI provider | NOT BUILT |  |
| 13 | Conversation context | PARTLY | Only "call him" and "do that again" (unit test `followUps`). |
| 14 | Long-term memory | NOT BUILT |  |
| 15 | Summaries | NOT BUILT |  |
| 16 | Translation | NOT BUILT |  |
| 17 | Writing drafts | NOT BUILT |  |
| 18 | Coding helper | NOT BUILT |  |
| 19 | Questions about the screen | NOT BUILT |  |
| 20 | Text from images (OCR) | NOT BUILT |  |
| 21 | Image understanding | NOT BUILT |  |
| 22 | Web search with sources | PARTLY | Opens a web search. Wikipedia answers show their source. Online answers untested. |

### Phone

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 23 | Open an app | WORKS | Emulator: *open an app by name*. |
| 24 | Call | UNTESTED | Asks you to tap Confirm. Needs a SIM. |
| 25 | Answer, reject, end calls | NOT BUILT |  |
| 26 | Send SMS | UNTESTED | Shows number and text, then waits for Confirm. Needs a SIM. |
| 27 | Read SMS | NOT BUILT |  |
| 28 | Alarm and timer | UNTESTED | Uses your clock app. |
| 29 | Reminders | WORKS | Emulator: *reminder is set*, *reminder notification arrives* (see the latest run). |
| 30 | Flashlight | UNTESTED |  |
| 31 | Volume | WORKS | Emulator: *volume* (checks the reply). |
| 32 | Brightness | UNTESTED |  |
| 33 | Ringer and Do Not Disturb | NOT BUILT |  |
| 34 | Music controls | UNTESTED |  |
| 35 | Maps | UNTESTED |  |
| 36 | Web search and open a link | PARTLY | Search only. No open-a-link command. Untested. |
| 37 | Take a photo | PARTLY | Opens the camera. You press the shutter. Untested. |
| 38 | Calendar | NOT BUILT |  |
| 39 | Find and add contacts | PARTLY | Finds contacts. Can't add them. Untested. |
| 40 | Wi-Fi, Bluetooth, hotspot | PARTLY | Opens the settings page. Android doesn't let ordinary apps flip these switches. Untested. |
| 41 | Battery, storage, network | PARTLY | Battery passes (*battery*). Storage, memory and network are untested. |

### Screen control

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 42 | Read the screen | PARTLY | Emulator: *screen reading says when screen control is off* and *screen reading refuses its own screen*. Reading another app is untested. |
| 43 | Tap by name | UNTESTED | Risky buttons ask first. The confirmation shows the button name only, not the recipient or message. |
| 44 | Scroll and swipe | UNTESTED |  |
| 45 | Type text | UNTESTED | Refuses password, PIN, OTP and card boxes (rules are unit tested). |
| 46 | Back, home, recents, shades | PARTLY | *screen control performs 'go home'* passes. The others are untested. |
| 47 | Screenshot | UNTESTED |  |
| 48 | AI multi-step tasks | NOT BUILT |  |
| 49 | WhatsApp and Telegram | PARTLY | Opens a WhatsApp chat with the text filled in; you press Send. No Telegram. Untested. |
| 50 | Notification reader and summary | PARTLY | Reads up to five. No summary. Untested. |
| 51 | Quick reply | NOT BUILT |  |
| 52 | Clipboard history | NOT BUILT |  |
| 53 | Macros | NOT BUILT |  |
| 54 | Panic stop | PARTLY | Stop button, notification Stop, typed "stop", three taps, shake. It doesn't listen for "stop" while working. The emulator only proves three taps don't crash it; cancelling is untested. |

### Automation

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 55 | Routines | NOT BUILT |  |
| 56 | Schedules | NOT BUILT |  |
| 57 | Triggers | NOT BUILT |  |
| 58 | Action log with undo | PARTLY | Log passes (*activity log lists actions*). No undo. |

### Look

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 59 | 3D orb | NOT BUILT | 2D animated Panda and Spider instead. |
| 60 | Waveform | NOT BUILT |  |
| 61 | Rich result cards | NOT BUILT |  |
| 62 | Dashboard | NOT BUILT |  |
| 63 | Floating bubble | WORKS | Emulator: floats, notification visible, drag and edge snap, long-press menu. |
| 64 | Light, dark, black themes and haptics | PARTLY | Themes built, untested. No haptics. |
| 65 | Widget and Quick Settings tile | PARTLY | Tile only, untested. No widget. |

### Setup and safety

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 66 | Onboarding, health check, permissions | PARTLY | Health check and the Accessibility disclosure pass. Xiaomi steps are untested. No setup wizard. |
| 67 | Confirmation and fingerprint | PARTLY | Emulator: *deleting asks first*, *Cancel keeps the notes*, *Confirm deletes*. Unit tests: `onlyTheShownQuestionCanBeApproved`, `anOldTapCannotApproveANewQuestion`, `yesIsNotACommand`. No fingerprint. |
| 68 | Encrypted keys and pairing | NOT BUILT | This version has no server and stores no keys. |
| 69 | Export, import, diagnostics | PARTLY | Only *delete all my data* (passes). No export, import or crash screen. |
| 70 | Automated build and release APK | PARTLY | Automated build and tests work. The APK is a test (debug) build, not a signed release. |

## PandaPal list

**30 features:** 0 work, 20 partly built, 1 built but untested, 9 not built.

| # | Feature | Status | Notes and proof |
|---|---|---|---|
| 1 | Wake word "Hey Panda" | NOT BUILT | Use the Talk button or tap the character. A Quick Settings tile is built (untested). No headset button. |
| 2 | Speech recognition | UNTESTED | Uses your phone's speech service. Online use is off until you allow it. |
| 3 | Command brain | PARTLY | Fixed patterns, loose matching and two follow-ups pass unit tests. No AI model. |
| 4 | Spoken replies | PARTLY | Speed, pitch and name. No personality setting. Untested. |
| 5 | Questions, jokes, facts | PARTLY | Jokes pass. Wikipedia is untested online. No facts feature. |
| 6 | AI writing | NOT BUILT |  |
| 7 | Open and switch apps | PARTLY | Opening passes. No separate app switcher. |
| 8 | Universal screen control | PARTLY | Only 'go home' is proven. |
| 9 | Screen reader and OCR | PARTLY | Reading is built, untested on other apps. No OCR. |
| 10 | Messaging apps | PARTLY | SMS and WhatsApp only. Untested. |
| 11 | Calls | PARTLY | Place a call and choose between similar names. No answer, speaker, redial or call history. Untested. |
| 12 | Notification reader | PARTLY | Reads on request. No rules or quiet hours. Untested. |
| 13 | System controls | PARTLY | Volume passes. Flashlight, brightness and panels untested. |
| 14 | Camera and media | PARTLY | Opens camera and sends music buttons. Untested. |
| 15 | Alarm, timer, stopwatch, Pomodoro | PARTLY | Alarm and timer only. Untested. |
| 16 | Reminders, calendar, briefing | PARTLY | Reminders only. |
| 17 | Notes and lists | PARTLY | Add, read and delete pass. No sharing. |
| 18 | Routines and builder | NOT BUILT |  |
| 19 | Teach Panda | NOT BUILT |  |
| 20 | Smart and auto reply | NOT BUILT |  |
| 21 | Files, photos, clipboard | NOT BUILT |  |
| 22 | Weather and world clock | PARTLY | Weather is built; the online-off block passes, live forecast untested. No world clock. |
| 23 | News | NOT BUILT |  |
| 24 | Translate and OCR | NOT BUILT |  |
| 25 | Calculator, units, currency | PARTLY | Calculator and units pass. No currency. |
| 26 | Maps and location sharing | PARTLY | Maps only. Untested. |
| 27 | Companion points and games | PARTLY | Moods and tap reactions only. No points or games. |
| 28 | Phone health coach | NOT BUILT | You can ask for battery, storage and memory figures. |
| 29 | Safety centre | PARTLY | Confirmations, blocked apps, activity log. No voice PIN, fingerprint, editable lists, undo or SOS. |
| 30 | Driving mode, widget, tile, shortcuts | PARTLY | Tile only, untested. |
