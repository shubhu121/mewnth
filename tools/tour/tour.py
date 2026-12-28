#!/usr/bin/env python3
"""Walks through Mewnth on a connected emulator and saves screenshots, a recording, and the log.

Usage: tour.py <apk> <output folder> [older apk]
The APK is tested exactly as given. With an older one, the update from it is tested first.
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
OLDER = sys.argv[3] if len(sys.argv) > 3 else None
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
            found = list(ElementTree.fromstring(text[text.index("<?xml"):]).iter("node"))
        except (ValueError, ElementTree.ParseError):
            time.sleep(1)
            continue
        if not any("isn't responding" in (node.get("text") or "") for node in found):
            return found
        # A slow emulator reports its own apps as stuck. Mewnth's own reports are counted at the end.
        wait = next(node for node in found if node.get("text") == "Wait")
        left, top, right, bottom = map(int, re.findall(r"\d+", wait.get("bounds")))
        shell(f"input tap {(left + right) // 2} {(top + bottom) // 2}")
        time.sleep(3)
    return []


def find(pattern, wait=12, *, description_only=False):
    end = time.time() + wait
    while time.time() < end:
        for node in nodes():
            if re.fullmatch(pattern, node.get("content-desc") or "") or (
                not description_only and re.fullmatch(pattern, node.get("text") or "")
            ):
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


def reinstall():
    """Android restarts an open app by itself after an update, so wait for that before opening it again."""
    adb("install", "-r", APK, check=True)
    time.sleep(12)


def fresh_app():
    shell(f"am force-stop {PACKAGE}")
    open_app()


def home():
    shell("input keyevent KEYCODE_HOME")
    time.sleep(2.5)


size = list(map(int, re.findall(r"\d+", shell("wm size"))[-2:]))
WIDTH, HEIGHT = size
today = datetime.date.fromisoformat(shell("date +%F").strip())


def running():
    return bool(shell(f"pidof {PACKAGE}").strip())


def version():
    return re.findall(r"version(?:Code|Name)=\S+", shell(f"dumpsys package {PACKAGE}"))[:2]


def launch():
    settle()
    if OLDER:
        adb("install", "-r", OLDER, check=True)
        print("older version", version())
        open_app()
        print("older version runs:", running())
        shell("logcat -c")
    adb("install", "-r", APK, check=True)
    print("installed", version())
    open_app()
    time.sleep(4)
    shot("app-first-launch")
    if not running():
        report()
        sys.exit("The app does not stay open")
    find("New event")
    fresh_app()
    shot("app-second-launch")


def update_keeps_events():
    reinstall()
    open_app(f"mewnth://day/{today}")
    find("Dentist, .+", wait=30)
    shot("app-day-after-update")
    shell("input keyevent KEYCODE_BACK")


def settle():
    """A freshly booted phone is busy for minutes, long enough to look like a hung app."""
    for _ in range(60):
        load = float(shell("cat /proc/loadavg").split()[0])
        if load < 3:
            break
        time.sleep(5)
    print("load", load, flush=True)


def write_events():
    for title in ("Dentist", "Lunch with Mia"):
        tap("New event")
        shell("input text " + title.replace(" ", "%s"))
        time.sleep(1)
        if title == "Dentist":
            shot("app-editor")
        tap("Save")
        time.sleep(1)
    open_app(f"mewnth://day/{today}")
    find("Dentist, .+")
    find("Lunch with Mia, .+")
    shot("app-day")
    shell("input keyevent KEYCODE_BACK")


def calendar_views():
    tap(today.strftime("%B"))
    find("Close")
    shot("app-month-chooser")
    tap("Close")
    tap(str(today.year))
    find(f"February {today.year}")
    shot("app-year")
    tap(f"February {today.year}")
    date = r"(?=.*\bFebruary\b)(?=.*\b14\b).*"
    tap(date)
    find("Stickers, " + date)
    shot("app-february-14")
    shell("input keyevent KEYCODE_BACK")
    find("February")
    find(date)
    shot("app-february")
    shell("input keyevent KEYCODE_BACK")
    find(f"February {today.year}")
    shell("input keyevent KEYCODE_BACK")
    find("February")
    tap("Go to today")
    find(today.strftime("%B"))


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
                find(f"Use {name}", wait=2)
                x, y = find(name, description_only=True)
                shell(f"input tap {x} {y}")
                time.sleep(2)
                find("New event")
                return
            except LookupError:
                pass
            y = int(HEIGHT * 0.55)
            shell(f"input swipe {int(WIDTH * (1 - direction))} {y} {int(WIDTH * direction)} {y} 250")
            time.sleep(1.2)
    raise LookupError(f"theme {name}")


def phone_calendar():
    fresh_app()
    sync = "caller_is_syncadapter=true&account_name=demo&account_type=LOCAL"
    shell(
        f"content insert --uri 'content://com.android.calendar/calendars?{sync}' --bind account_name:s:demo "
        "--bind account_type:s:LOCAL --bind name:s:Family --bind calendar_displayName:s:Family --bind calendar_color:i:-12417548 "
        "--bind calendar_access_level:i:700 --bind ownerAccount:s:demo --bind visible:i:1 --bind sync_events:i:1"
    )
    rows = shell("content query --uri content://com.android.calendar/calendars --projection _id:name")
    calendar = re.findall(r"_id=(\d+), name=Family", rows)[-1]
    hour = int(shell("date +%H"))
    start = int(shell("date +%s")) // 3600 * 3_600_000
    if hour >= 22:
        start -= (hour - 21) * 3_600_000
    shell(
        f"content insert --uri content://com.android.calendar/events --bind calendar_id:i:{calendar} --bind title:s:Movie-night "
        f"--bind dtstart:l:{start} --bind dtend:l:{start + 3_600_000} --bind eventTimezone:s:UTC"
    )
    tap("Settings")
    tap("Calendars on this phone")
    shot("app-calendar-permission")
    tap("(?i)(allow|while using the app)")
    time.sleep(2)
    shot("app-settings")
    shell("input keyevent KEYCODE_BACK")
    open_app(f"mewnth://day/{today}")
    find("Movie-night, .*Family.*")
    shot("app-day-with-phone-calendar")
    tap("Movie-night, .*Family.*")
    find("Family")
    tap("Close")
    shell("input keyevent KEYCODE_BACK")


def scroll_to(pattern):
    """Looks further down the list, then back up."""
    for start, end in [(0.8, 0.5)] * 4 + [(0.5, 0.8)] * 8:
        try:
            if HEIGHT * 0.25 < find(pattern, wait=2)[1] < HEIGHT * 0.9:
                return
        except LookupError:
            pass
        shell(f"input swipe {WIDTH // 2} {int(HEIGHT * start)} {WIDTH // 2} {int(HEIGHT * end)} 400")
        time.sleep(1)


def place_widgets():
    """Places the three widgets from the launcher's own list, the way a person does."""
    for title in ("Today", "Coming up", "Month"):
        home()
        # An empty spot: above the dock, right of the one icon, and below the widgets placed so far.
        spot = f"{int(WIDTH * 0.75)} {int(HEIGHT * 0.75)}"
        shell(f"input swipe {spot} {spot} 1500")
        time.sleep(2)
        tap("Widgets")
        time.sleep(2)
        tap("Search")
        shell("input text Mewnth")
        time.sleep(3)
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        tap("Today, Coming up, Month")
        time.sleep(2)
        scroll_to(title)
        tap(title)
        time.sleep(1)
        shot(f"widget-picker-{title.lower().replace(' ', '-')}")
        tap(f"Add {title} widget")
        time.sleep(5)
    home()
    time.sleep(8)
    shot("home-widgets")
    print(shell("dumpsys appwidget | grep -A2 -i 'provider=.*mewnth' | head -20"))


def first_page():
    """The launcher stays on the page a widget was last added to. The other widgets are on the page before it."""
    shell(f"input swipe {int(WIDTH * 0.15)} {int(HEIGHT * 0.75)} {int(WIDTH * 0.85)} {int(HEIGHT * 0.75)} 250")
    time.sleep(2)


def every_theme():
    fresh_app()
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
        first_page()
        shot(f"home-{name.lower()}-page-1")


def tap_widget_day():
    open_app()
    shell(f"input swipe {int(WIDTH * 0.85)} {HEIGHT // 2} {int(WIDTH * 0.2)} {HEIGHT // 2} 260")
    time.sleep(2)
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
    first_page()
    shot("home-after-midnight-page-1")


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
        if re.search(r"FATAL EXCEPTION|Process: app.mewnth|MewnthPerf|exceeds maximum bitmap|ANR in app.mewnth|GlanceAppWidget.*(rror|xception)", line):
            print(line)
    if f"Process: {PACKAGE}" in log:
        failures.append("crash")


shell("settings put global hide_error_dialogs 1")
shell("logcat -G 16M")
actions = [launch, write_events, calendar_views, stickers, update_keeps_events, turn_pages, phone_calendar, place_widgets, every_theme, tap_widget_day, midnight, report]
if "TestResultsActivity" in shell(f"dumpsys package {PACKAGE}"):
    actions.insert(1, speed_test)
for action in actions:
    step(action)
print("failures:", failures)
sys.exit(1 if failures else 0)
