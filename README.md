# Spanda (working name)

A free Android assistant with a floating **Panda** or **Spider**. You tap and talk, or type.
No ads, accounts or analytics.

**Version 0.1.0 is an early test version.** It follows a fixed set of commands. It is not an
AI chatbot, has no wake word, and has only part of the planned features:
see [docs/FEATURES.md](docs/FEATURES.md). It has been tested on Android 13 and 15
**emulators**, not yet on a real phone.

| Panda | Spider |
|---|---|
| ![Panda states](design/preview/panda.png) | ![Spider states](design/preview/spider.png) |

## Install on your phone

You need Android 8 or newer. You don't need a computer.

1. On the phone, open this repository in **Chrome** and sign in to GitHub.
2. Tap **Actions** (it may be under **⋯**; "Desktop site" in Chrome's menu also helps).
3. Open the newest **Android APK** run whose branch is `app-v0.1`.
4. Scroll to **Artifacts** and tap **spanda-debug-apk**. A `.zip` file downloads.
5. Open the **Files** app, tap the zip, and extract it.
6. Tap `spanda-debug.apk`. If asked, allow this app to **install unknown apps**,
   then go back and tap **Install**.
7. If Play Protect warns you, that is because the app is not from the Play Store.
   Only continue with an APK you downloaded from your own repository.

Downloads stay on GitHub for about 90 days. If they have expired, open **Actions**,
**Android APK**, **Run workflow**.

**Updating:** each GitHub build is signed with a new temporary key. Android may refuse to
install a newer APK over an older one. If so, uninstall first. **This deletes your notes,
lists, reminders and settings.**

## First setup

Open Spanda, tap **Open setup and health check**, and switch on only what you want.

| To use | Switch on |
|---|---|
| Voice | Microphone. If voice then says it can't listen fully, go to Settings → **Online speech recognition** |
| Floating character | Notifications and Display over other apps, then the switch on Home |
| Back, home, scroll, tap, type, read screen | Screen control (Accessibility) |
| "Read my notifications" | Notification access |
| Calls and texts by name | Contacts, Phone, SMS |
| Brightness | Modify system settings |
| On-time reminders | Exact alarms |
| Weather and Wikipedia | Settings → **Online weather and Wikipedia** |

**Greyed-out switch / "Restricted setting"** (Android 13 or newer): try the switch once, open
**App info** for Spanda, tap **⋮**, choose **Allow restricted settings**, then try again.

**Redmi / Xiaomi:** follow the extra steps at the bottom of the health check: Autostart,
Battery saver "No restrictions", pop-up windows in the background, and lock Spanda in
Recent apps. The app can't check these, and menu names differ between versions.

## Try these

`what is 15 percent of 800` · `add milk to my shopping list` · `read my shopping list` ·
`remind me in 10 minutes to drink water` · `open YouTube` · `turn on the flashlight` ·
`battery status` · `tell me a joke`

The **Commands** tab lists every command. Screen commands such as `scroll down` work when you
**say** them to the floating character while another app is open.

**To stop anything:** tap **Stop**, use **Stop** in the notification, type "stop",
tap the character three times quickly, or shake the phone.

## Privacy and safety

- Notes, lists, reminders and settings stay on the phone. The activity log records only the
  kind of action, its result and the time.
- Online speech, weather and Wikipedia are **off** until you switch them on. While data is
  being sent, the app shows where it is going.
- Web search, YouTube, maps and WhatsApp commands hand your words to those apps.
  Texts and calls go through your mobile network.
- Calls, SMS and deleting by command need a tap on **Confirm**. Saying or typing "yes" does not count.
  WhatsApp messages are only filled in; you press Send.
- Screen control skips password, PIN, OTP and card boxes, and refuses banking and payment apps
  **that it recognises**. This can't be perfect. Switch Accessibility off before banking if you want to be sure.

## Troubleshooting

| Problem | What to try |
|---|---|
| "App not installed" | Uninstall the old Spanda first, then install again. |
| Voice does nothing or says it can't listen | Allow Microphone. Switch on **Online speech recognition**. Check that your phone has a speech service such as Google, or type instead. |
| No spoken reply | Turn up media volume. Settings → **Test voice**. Add an **offline** voice in the phone's text-to-speech settings. Spanda never uses online voices. |
| Character disappears after a while | Do the Redmi/Xiaomi steps above and allow **No battery restrictions**. |
| "Screen control is off" although you enabled it | Switch it off and on again in Accessibility settings. On Redmi, also set Autostart. |

## For developers

- `android/core`: command patterns, safety rules and character logic (plain Kotlin, unit tested).
- `android/automation`: Accessibility and notification services.
- `android/app`: the app.
- `shared/tools.json`: every allowed tool. A tool not listed there can't run.
- `design/`: colours and character art (see [design/figma-spec.md](design/figma-spec.md)).

**Build:** push to an `app-*` branch, or with JDK 21 and the Android SDK:
`cd android && ./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug`.
CI then installs the APK on Android 13 and 15 emulators and runs `tools/smoke_test.py`.

**Add a phrase:** edit `android/app/src/main/assets/nlu/en.json` (`hi.json`, `ne.json`).
`{slot}` captures words, `[x]` is optional, `(a|b)` is a choice. Earlier rules win.

**Add a language:** add a new file there, list its code in `di/AppModule.kt`, and add unit tests.

**Add a tool:** add it to `shared/tools.json` with an example, add its name to one enum in
`tools/ToolIds.kt`, handle it in that executor, and add phrases. Tests fail if a step is missing.

**Signed release APK:** not set up yet. `app/build.gradle.kts` reads `SPANDA_KEYSTORE`,
`SPANDA_KEYSTORE_PASSWORD`, `SPANDA_KEY_ALIAS` and `SPANDA_KEY_PASSWORD`, but the workflow
does not pass them. Never commit a keystore: this repository is public.

## Libraries and network use

| Library | Licence | Network calls |
|---|---|---|
| AndroidX, Jetpack Compose, Material 3, Room, DataStore, Navigation | Apache-2.0 | None |
| Hilt / Dagger, KSP | Apache-2.0 | None (KSP is build-only) |
| Kotlin, coroutines, serialization | Apache-2.0 | None |
| OkHttp | Apache-2.0 | Only the two services below |
| JUnit 4 (tests only, not in the APK) | EPL-1.0 | None |

| Service (only when you switch it on) | What is sent | Terms |
|---|---|---|
| Open-Meteo | City name, then its coordinates | Free tier is for non-commercial use; data CC BY 4.0 |
| Wikipedia | Your search words | Text is CC BY-SA |

Android's speech and text-to-speech services belong to your phone and have their own privacy terms.
The planned Fredoka and Inter fonts are not bundled; the phone's font is used.
