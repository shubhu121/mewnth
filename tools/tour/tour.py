#!/usr/bin/env python3
"""Walks through Mewnth on a connected emulator and saves screenshots, a recording, and the log.

Usage: tour.py <measure apk> <output folder>
Needs an emulator that allows `adb root`, because it moves the clock to check midnight and reminders.
"""
import datetime
import pathlib
import re
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ElementTree

APK, OUT = sys.argv[1], pathlib.Path(sys.argv[2])
OUT.mkdir(parents=True, exist_ok=True)
PACKAGE = "app.mewnth"
failures = []


def adb(*args, check=False, binary=False, timeout=120):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=timeout)
    if check and result.returncode:
        raise RuntimeError(f"adb {args}: {result.stderr.decode()}")
    return result.stdout if binary else result.stdout.decode(errors="replace") + result.stderr.decode(errors="replace")


def shell(command, **kwargs):
    return adb("shell", command, **kwargs)


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))
    print("shot", name, flush=True)


def nodes():
    for _ in range(4):
        shell("uiautomator dump /sdcard/ui.xml")
        text = adb("exec-out", "cat", "/sdcard/ui.xml")
        try:
            return list(ElementTree.fromstring(text[text.index("<?xml"):]).iter("node"))
        except (ValueError, ElementTree.ParseError):
            time.sleep(1)
    return []


def find(pattern, wait=12):
    end = time.time() + wait
    while time.time() < end:
        for node in nodes():
            if re.fullmatch(pattern, node.get("text") or "") or re.fullmatch(pattern, node.get("content-desc") or ""):
                left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                return (left + right) // 2, (top + bottom) // 2
        time.sleep(0.7)
    raise LookupError(pattern)


def tap(pattern, wait=12):
    x, y = find(pattern, wait)
    shell(f"input tap {x} {y}")
    time.sleep(1.2)


def step(function):
    print("==", function.__name__, flush=True)
    try:
        function()
    except Exception:
        failures.append(function.__name__)
        traceback.print_exc()
        shot(f"failed-{function.__name__}")
        (OUT / f"failed-{function.__name__}.xml").write_text(adb("exec-out", "cat", "/sdcard/ui.xml"))


def open_app(link=None):
    data = f"-a android.intent.action.VIEW -d {link}" if link else ""
    print(shell(f"am start -W {data} -n {PACKAGE}/.android.MainActivity"))
    time.sleep(3)


def fresh_app():
    shell(f"am force-stop {PACKAGE}")
    open_app()


def home():
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2.5)


size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))
WIDTH, HEIGHT = size
today = datetime.date.fromisoformat(shell("date +%F").strip())


def launch():
    adb("install", "-r", APK, check=True)
    open_app()
    shot("app-first-launch")


def write_events():
    for title in ("Dentist", "Lunch with Mia"):
        tap("New event")
        shell("input text " + title.replace(" ", "%s"))
        time.sleep(1)
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        if title == "Dentist":
            shot("app-editor")
        tap("Save")
        time.sleep(1)
    open_app(f"mewnth://day/{today}")
    shot("app-day")
    shell("input keyevent KEYCODE_BACK")


def stickers():
    tap("Stickers")
    x, y = find("(nori|bloom|love)")
    target = find(rf".*\b{12}\b.*")
    shell(f"input swipe {x} {y} {target[0]} {target[1]} 900")
    time.sleep(1.5)
    shot("app-sticker-tray")
    tap("Close")


def turn_pages():
    recording = subprocess.Popen(["adb", "shell", "screenrecord --time-limit 14 --bit-rate 12000000 /sdcard/flip.mp4"])
    time.sleep(1.5)
    middle = HEIGHT // 2
    for _ in range(3):
        shell(f"input swipe {int(WIDTH * 0.85)} {middle} {int(WIDTH * 0.2)} {middle} 260")
        time.sleep(1.3)
    for _ in range(3):
        shell(f"input swipe {int(WIDTH * 0.2)} {middle} {int(WIDTH * 0.85)} {middle} 260")
        time.sleep(1.3)
    recording.wait()
    adb("pull", "/sdcard/flip.mp4", str(OUT / "emulator-flip.mp4"))


def choose_theme(name):
    tap("Themes")
    if name == "Doodle":
        shot("app-theme-picker")
    for direction in (0.2, 0.8):
        for _ in range(5):
            try:
                tap(f"Use {name}", wait=2)
                time.sleep(2)
                return
            except LookupError:
                pass
            y = int(HEIGHT * 0.55)
            shell(f"input swipe {int(WIDTH * (1 - direction))} {y} {int(WIDTH * direction)} {y} 250")
            time.sleep(1.2)
    raise LookupError(f"theme {name}")


def phone_calendar():
    sync = "caller_is_syncadapter=true&account_name=demo&account_type=LOCAL"
    shell(
        f"content insert --uri 'content://com.android.calendar/calendars?{sync}' --bind account_name:s:demo "
        "--bind account_type:s:LOCAL --bind name:s:Family --bind calendar_displayName:s:Family --bind calendar_color:i:-12417548 "
        "--bind calendar_access_level:i:700 --bind ownerAccount:s:demo --bind visible:i:1 --bind sync_events:i:1"
    )
    rows = shell("content query --uri content://com.android.calendar/calendars --projection _id:name")
    calendar = re.findall(r"_id=(\d+), name=Family", rows)[-1]
    start = int(datetime.datetime.combine(today, datetime.time(18), datetime.timezone.utc).timestamp() * 1000)
    shell(
        f"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{calendar} --bind title:s:Movie-night "
        f"--bind dtstart:l:{start} --bind dtend:l:{start + 7_200_000} --bind eventTimezone:s:UTC"
    )
    tap("Settings")
    tap("Calendars on this phone")
    shot("app-calendar-permission")
    tap("(Allow|While using the app)")
    time.sleep(2)
    shot("app-settings")
    shell("input keyevent KEYCODE_BACK")
    open_app(f"mewnth://day/{today}")
    find("Movie-night")
    shot("app-day-with-phone-calendar")
    shell("input keyevent KEYCODE_BACK")


def place_widgets():
    for widget in ("Today", "Upcoming", "Month"):
        shell(f"am start -n {PACKAGE}/.android.PinWidgetActivity --es widget {widget}")
        time.sleep(3)
        if widget == "Today":
            shot("widget-pin-dialog")
        tap("(Add to home screen|Add automatically|ADD AUTOMATICALLY|Add)")
        time.sleep(2)
        shell("input keyevent KEYCODE_BACK")
    home()
    time.sleep(6)
    shot("home-widgets")
    shell(f"input swipe {int(WIDTH * 0.85)} {HEIGHT // 2} {int(WIDTH * 0.15)} {HEIGHT // 2} 250")
    time.sleep(3)
    shot("home-widgets-page-2")


def every_theme():
    for name in ("Doodle", "Meadow", "Peekaboo", "Riso", "Pantry"):
        open_app()
        if name == "Doodle":
            tap("Themes")
            shot("app-theme-picker")
            shell("input keyevent KEYCODE_BACK")
            time.sleep(1)
        else:
            choose_theme(name)
        time.sleep(2)
        shot(f"app-{name.lower()}")
        home()
        time.sleep(4)
        shot(f"home-{name.lower()}")
        shell(f"input swipe {int(WIDTH * 0.85)} {HEIGHT // 2} {int(WIDTH * 0.15)} {HEIGHT // 2} 250")
        time.sleep(2)
        shot(f"home-{name.lower()}-page-2")


def tap_widget_day():
    home()
    x, y = find(".*December.*|.*January.*", wait=6)
    shell(f"input tap {x} {y}")
    time.sleep(4)
    shot("widget-tap-opens-day")
    shell("input keyevent KEYCODE_BACK")


def midnight():
    adb("root")
    time.sleep(3)
    shell("settings put global auto_time 0")
    home()
    shell(f"date {today:%m%d}2359{today:%Y}.40")
    shell("am broadcast -a android.intent.action.TIME_SET")
    time.sleep(8)
    shot("home-before-midnight")
    time.sleep(35)
    print("clock", shell("date"))
    shot("home-after-midnight")


def speed_test():
    """Checks that the on-phone test runs to the end. Its numbers mean nothing on an emulator."""
    shell(f"am start -n {PACKAGE}/.android.TestResultsActivity")
    time.sleep(3)
    shot("speed-test-intro")
    tap("(?i)(Start the test|Run it again)")
    time.sleep(60)
    for _ in range(30):
        time.sleep(5)
        try:
            find("(?i)Run it again", wait=2)
            break
        except LookupError:
            continue
    time.sleep(2)
    shot("speed-test-results")


def report():
    log = adb("logcat", "-d", timeout=200)
    (OUT / "logcat.txt").write_text(log)
    for line in log.splitlines():
        if re.search(r"FATAL EXCEPTION|MewnthPerf|exceeds maximum bitmap|ANR in app.mewnth|GlanceAppWidget.*(rror|xception)", line):
            print(line)
    if "FATAL EXCEPTION" in log and f"Process: {PACKAGE}" in log:
        failures.append("crash")


shell("settings put global window_animation_scale 1")
shell("logcat -G 16M")
for action in (launch, speed_test, write_events, stickers, turn_pages, phone_calendar, place_widgets, every_theme, tap_widget_day, midnight, report):
    step(action)
print("failures:", failures)
sys.exit(1 if failures else 0)
