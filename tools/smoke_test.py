#!/usr/bin/env python3
"""Uses the installed debug app on an emulator through adb and reports PASS or FAIL per check.

An emulator is not a Redmi 12: it has no real microphone, SIM, flashlight or MIUI.
Usage: smoke_test.py path/to/app.apk
"""
import pathlib
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "app.spanda.assistant"
ACTIVITY = f"{PACKAGE}/app.spanda.ui.MainActivity"
ACCESSIBILITY = f"{PACKAGE}/app.spanda.automation.SpandaAccessibilityService"
ROOT = pathlib.Path(__file__).resolve().parents[1]

results: list[tuple[str, bool]] = []
# Set after a failed command so that left-over text cannot spoil the next one.
reset_needed = [False]
# Problems that did not stop a check but must not go unnoticed.
warnings: list[str] = []


def adb(*args: str, timeout: int = 90) -> str:
    done = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=timeout, errors="replace")
    return done.stdout + done.stderr


def shell(command: str) -> str:
    return adb("shell", command)


def dump() -> list[ET.Element]:
    for _ in range(4):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml")
        text = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            return list(ET.fromstring(text).iter("node"))
        except ET.ParseError:
            time.sleep(2)
    return []


def label(node: ET.Element) -> str:
    return f"{node.get('text', '')} {node.get('content-desc', '')}".strip()


def screen_text(nodes: list[ET.Element]) -> str:
    return " | ".join(filter(None, map(label, nodes)))


def center(node: ET.Element) -> tuple[int, int]:
    x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", node.get("bounds", "[0,0][0,0]")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def screen_size() -> tuple[int, int]:
    width, height = re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1]
    return int(width), int(height)


def density() -> float:
    return int(re.findall(r"\d+", shell("wm density"))[-1]) / 160


def keyboard_open() -> bool:
    return "mInputShown=true" in shell("dumpsys input_method")


def close_keyboard() -> None:
    """Back closes an open keyboard. Only used while our own app is in front."""
    if keyboard_open() and PACKAGE in focus():
        shell("input keyevent 4")
        time.sleep(1.5)


def swipe_page(up: bool) -> None:
    close_keyboard()
    width, height = screen_size()
    start, end = (0.70, 0.35) if up else (0.35, 0.70)
    shell(f"input swipe {width // 20} {int(height * start)} {width // 20} {int(height * end)} 250")
    time.sleep(0.8)


def top() -> None:
    for _ in range(3):
        swipe_page(up=False)


def find(match, scrolls: int = 5, last: bool = False) -> ET.Element | None:
    """Looks on the current screen, scrolling down if needed."""
    for _ in range(scrolls + 1):
        found = [n for n in dump() if match(n)]
        if found:
            return found[-1] if last else found[0]
        swipe_page(up=True)
    return None


def tap(node: ET.Element) -> None:
    x, y = center(node)
    shell(f"input tap {x} {y}")
    time.sleep(1.2)


def tap_text(text: str, scrolls: int = 5, last: bool = False) -> bool:
    node = find(lambda n: n.get("text") == text, scrolls, last)
    if node is None:
        return False
    tap(node)
    return True


def wait_for(pattern: str, seconds: int = 20) -> bool:
    """True when the pattern appears anywhere on the current screen, scrolling both ways."""
    end = time.time() + seconds
    step = 0
    # Look first, then work down the page and back up. Always finish at least one trip.
    while step < 14 or time.time() < end:
        if re.search(pattern, screen_text(dump()), re.IGNORECASE):
            return True
        swipe_page(up=step % 12 < 6)
        step += 1
    return False


def check(name: str, ok: bool) -> bool:
    results.append((name, ok))
    print(f"{'PASS' if ok else 'FAIL'}: {name}", flush=True)
    if not ok:
        print("      screen now shows:", screen_text(dump())[:1500], flush=True)
        print("      focus:", focus(), flush=True)
    return ok


def focus() -> str:
    lines = re.findall(r"mCurrentFocus=.*|topResumedActivity=.*", shell("dumpsys window; dumpsys activity activities"))
    return " ".join(lines)[:400]


def launch() -> None:
    shell(f"am start -W -n {ACTIVITY}")
    time.sleep(3)


def go_home_tab() -> None:
    launch()
    tap_text("Home", scrolls=0, last=True)
    top()


def type_command(text: str) -> ET.Element | None:
    """Types into the Home screen box. Returns the Send button, found with the keyboard open."""
    if reset_needed[0]:
        shell(f"am force-stop {PACKAGE}")
        reset_needed[0] = False
    go_home_tab()
    field = find(lambda n: n.get("class") == "android.widget.EditText")
    if field is None:
        return None
    tap(field)
    # Like a person, wait for the keyboard. Letters sent while it is opening can be lost.
    for _ in range(10):
        if keyboard_open():
            break
        time.sleep(1)
    time.sleep(2)
    sent = send_letters(text)
    got = wait_for_box(text)
    if got != text:
        print(f"      typing stopped early: the box has '{got}' instead of '{text}'", flush=True)
        report_typing(sent)
        if not got or not text.startswith(got):
            return None
        # One more go for the missing end, reported as a warning so that it stays visible.
        send_letters(text[len(got):])
        if wait_for_box(text) != text:
            return None
        warnings.append(f"typing needed a second go: '{text}' stopped after '{got}'")
    # The Send button must be reachable while the keyboard is open, as it is for a person.
    buttons = [n for n in dump() if n.get("text") == "Send"]
    return buttons[0] if buttons else None


def send_letters(text: str) -> str:
    """Types in short pieces. Android drops a key press that is 10 seconds old, and a slow
    emulator can take longer than that to work through a whole sentence sent in one go."""
    said = []
    for start in range(0, len(text), 6):
        piece = text[start:start + 6].replace(" ", "%s")
        said.append(shell(f"input text '{piece}'").strip())
    return " ".join(filter(None, said))


def wait_for_box(text: str) -> str:
    """Slow emulators deliver letters late. Returns what the box holds after waiting."""
    got = ""
    for _ in range(8):
        boxes = [n for n in dump() if n.get("class") == "android.widget.EditText"]
        got = boxes[0].get("text", "") if boxes else ""
        if got == text:
            break
        time.sleep(1)
    return got


def report_typing(sent: str) -> None:
    boxes = [n for n in dump() if n.get("class") == "android.widget.EditText"]
    print("      input said:", sent or "(nothing)")
    print("      box focused:", boxes[0].get("focused") if boxes else "no box", "keyboard open:", keyboard_open())
    wanted = re.compile(r"InputDispatcher|InputManager|[Dd]ropp|ANR in|Skipped \d+ frames|RemoteInputConnection")
    for line in [x for x in adb("logcat", "-d", "-t", "1500").splitlines() if wanted.search(x)][-20:]:
        print("      log:", line[:300])
    sys.stdout.flush()


def command(text: str) -> bool:
    """Types a command and presses Send."""
    button = type_command(text)
    if button is None:
        return False
    tap(button)
    return True


def says(name: str, text: str, expected: str) -> bool:
    ok = check(f"{name} ('{text}')", command(text) and wait_for(expected))
    reset_needed[0] = not ok
    return ok


def send_with_screen_control(text: str) -> bool:
    """Reading the screen from the test switches other accessibility services off. So the
    command is typed first, screen control is switched on, and Send is pressed by position."""
    shell("settings delete secure enabled_accessibility_services")
    button = type_command(text)
    if button is None:
        return False
    shell(f"settings put secure enabled_accessibility_services {ACCESSIBILITY}")
    shell("settings put secure accessibility_enabled 1")
    time.sleep(8)
    x, y = center(button)
    shell(f"input tap {x} {y}")
    time.sleep(5)
    return True


def print_accessibility() -> None:
    found = re.findall(r".*(?:Bound|Enabled|Binding|Crashed) services.*", shell("dumpsys accessibility"))
    print("      accessibility:", " ".join(found)[:600])


def overlay_frames() -> list[tuple[int, int, int, int]]:
    """Screen rectangles of our windows that float over other apps."""
    frames = []
    for block in re.split(r"\n(?=\s*Window #\d+ )", shell("dumpsys window windows")):
        if PACKAGE not in block.split("\n")[0] or "APPLICATION_OVERLAY" not in block:
            continue
        found = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", block)
        if found:
            frames.append(tuple(map(int, found.groups())))
    return frames


def character_frame() -> tuple[int, int, int, int] | None:
    size = round(72 * density())
    for frame in overlay_frames():
        if abs((frame[2] - frame[0]) - size) <= 2 and abs((frame[3] - frame[1]) - size) <= 2:
            return frame
    return None


def crashes() -> str:
    log = adb("logcat", "-d", "-b", "crash")
    return log if PACKAGE in log else ""


def run_checks(apk: str) -> None:
    print(adb("install", "-r", apk, timeout=240).strip())
    sdk = int(shell("getprop ro.build.version.sdk").strip())
    print("Android API level", sdk, "screen", screen_size(), "density", density())
    adb("logcat", "-c")
    adb("logcat", "-b", "crash", "-c")

    launch()
    check("app starts and shows the Home screen", wait_for(r"\bTalk\b") and not crashes())

    says("calculator", "what is 15 percent of 800", r"answer is 120")
    says("unit conversion", "convert 10 km to miles", r"is 6\.2\d* mi")
    strings = ET.parse(ROOT / "android/app/src/main/res/values/strings.xml").getroot()
    jokes = [i.text.replace("\\'", "'") for i in strings.find("string-array").findall("item")]
    says("offline joke", "tell me a joke", "|".join(re.escape(j[:30]) for j in jokes))
    says("time", "what time is it", r"It.s \d")
    says("battery", "battery status", r"Battery is at \d+ percent")
    says("add to shopping list", "add milk to my shopping list", r"Added milk to your shopping list")
    says("read shopping list", "read my shopping list", r"\| milk\b")
    says("save a note", "take a note water the plants", r"Note saved")
    says("deleting asks first", "delete my notes", r"Delete\?.*Cancel.*|Cancel.*Delete\?")
    check("Cancel keeps the notes", tap_text("Cancel", scrolls=0) and wait_for(r"Nothing was done"))
    says("note is still there", "read my notes", r"\| water the plants")
    says("a second delete request asks again", "delete my notes", r"Delete\?")
    check("Confirm deletes", tap_text("Confirm", scrolls=0) and wait_for(r"\| Deleted\."))
    says("weather is blocked while online features are off", "weather in Kathmandu",
         r"Online features are off")
    says("volume", "volume up", r"Media volume is \d+ percent")
    says("screen reading says when screen control is off", "read my screen", r"Screen control is off")
    says("unknown request is admitted", "make me a sandwich", r"don.t understand")

    check("open an app by name", command("open settings") and (time.sleep(3) or "com.android.settings" in focus()))
    shell("input keyevent 3")

    go_home_tab()
    for tab, expected in [("Commands", "What you can say"), ("History", "Activity log"),
                          ("Settings", "Privacy and online")]:
        check(f"{tab} tab opens", tap_text(tab, scrolls=0, last=True) and wait_for(expected))
        top()
    tap_text("Settings", scrolls=0, last=True)
    top()
    check("health check opens", tap_text("Open setup and health check") and wait_for("Setup and health check"))
    top()
    shown = find(lambda n: "Screen control (Accessibility)" in label(n))
    disclosure = False
    if shown is not None:
        title_y = center(shown)[1]
        swipe_page(up=True)
        nodes = dump()
        title = [n for n in nodes if "Screen control (Accessibility)" in label(n)]
        title_y = center(title[0])[1] if title else 0
        buttons = [n for n in nodes if n.get("text") == "Fix" and center(n)[1] > title_y]
        if buttons:
            tap(min(buttons, key=lambda n: center(n)[1]))
            disclosure = "I agree, open settings" in screen_text(dump())
    check("accessibility shows its disclosure first", disclosure)
    tap_text("Not now", scrolls=0)

    # Floating character.
    shell(f"pm grant {PACKAGE} android.permission.POST_NOTIFICATIONS")
    shell(f"pm grant {PACKAGE} android.permission.RECORD_AUDIO")
    shell(f"appops set {PACKAGE} SYSTEM_ALERT_WINDOW allow")
    go_home_tab()
    switched = tap_text("Show Panda over other apps")
    time.sleep(4)
    services = shell(f"dumpsys activity services {PACKAGE}")
    check("floating service runs in the foreground",
          switched and "OverlayService" in services and "isForeground=true" in services and not crashes())
    shell("input keyevent 3")
    time.sleep(3)
    frame = character_frame()
    check("character floats over the home screen", frame is not None)
    check("its notification is visible", "Spanda is floating" in shell("dumpsys notification --noredact"))
    if frame:
        x, y = (frame[0] + frame[2]) // 2, (frame[1] + frame[3]) // 2
        shell(f"input swipe {x} {y} {screen_size()[0] // 5} {y + 200} 600")
        time.sleep(2)
        moved = character_frame()
        check("dragging moves it and it snaps to the left edge", moved is not None and moved[0] <= 2)
        if moved:
            x, y = (moved[0] + moved[2]) // 2, (moved[1] + moved[3]) // 2
            before = len(overlay_frames())
            shell(f"input swipe {x} {y} {x} {y} 1200")
            time.sleep(2)
            check("long press opens the menu", len(overlay_frames()) > before and not crashes())
            width, height = screen_size()
            shell(f"input tap {width // 2} {height // 2}")
            time.sleep(1.5)
            shell(f"input tap {x} {y}")
            time.sleep(2.5)
            check("a tap answers with a speech bubble or listens",
                  (len(overlay_frames()) > 1 or "app.spanda" in focus()) and not crashes())
            shell(f"input tap {x} {y}; input tap {x} {y}; input tap {x} {y}")
            time.sleep(2)
            check("three taps do not crash it", not crashes())

    # Reminder delivered while the app is in the background.
    shell(f"appops set {PACKAGE} SCHEDULE_EXACT_ALARM allow")
    says("reminder is set", "remind me in 1 minute to drink water", r"I.ll remind you at")
    shell("input keyevent 3")
    time.sleep(80)
    check("reminder notification arrives", "drink water" in shell("dumpsys notification --noredact"))

    # Screen control. Only global actions and the own-screen refusal can be checked from here.
    sent = send_with_screen_control("go home")
    if not check("screen control performs 'go home'", sent and PACKAGE not in focus()):
        print_accessibility()
    sent = send_with_screen_control("read my screen")
    if not check("screen reading refuses its own screen", sent and wait_for(r"my own screen")):
        print_accessibility()

    # History shows only action names.
    go_home_tab()
    tap_text("History", scrolls=0, last=True)
    check("activity log lists actions", wait_for(r"Calculator, done"))

    go_home_tab()
    tap_text("Settings", scrolls=0, last=True)
    pressed = tap_text("Delete all my data", scrolls=8) and tap_text("Delete", scrolls=0)
    time.sleep(3)
    tap_text("History", scrolls=0, last=True)
    check("delete all my data empties history", pressed and wait_for(r"You have no notes") and wait_for(r"Nothing yet"))

    check("no crash during the whole run", not crashes())


def main() -> int:
    try:
        run_checks(sys.argv[1])
    finally:
        report = crashes()
        if report:
            print("---- crash log ----")
            print(report[-8000:])
        failed = [name for name, ok in results if not ok]
        print(f"\n{len(results) - len(failed)} of {len(results)} checks passed")
        for name in failed:
            print("  failed:", name)
        for warning in warnings:
            print(f"::warning::{warning}")
    return 1 if failed or not results else 0


if __name__ == "__main__":
    sys.exit(main())
