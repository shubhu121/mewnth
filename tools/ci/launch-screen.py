import re
import subprocess
import sys
import xml.etree.ElementTree as ET


def screen():
    try:
        ui = ET.parse(sys.stdin)
    except ET.ParseError:
        return "incomplete UI dump"
    title = ui.find(".//node[@package='android'][@resource-id='android:id/alertTitle']")
    if title is not None:
        wait = ui.find(".//node[@package='android'][@resource-id='android:id/aerr_wait'][@text='Wait'][@clickable='true']")
        if title.get("text") == "System UI isn't responding" and wait is not None:
            bounds = re.fullmatch(r"\[(\d+),(\d+)]\[(\d+),(\d+)]", wait.get("bounds", ""))
            if bounds:
                x, y, right, bottom = map(int, bounds.groups())
                if right > x and bottom > y:
                    subprocess.run(["adb", "shell", "input", "tap", str((x + right) // 2), str((y + bottom) // 2)],
                                   check=True, timeout=10)
                    return "selected Wait on Android System UI"
        return "Android dialog"
    if ui.find(".//node[@package='app.mewnth'][@content-desc='New event']") is not None:
        return "calendar"
    return "app loading" if ui.find(".//node[@package='app.mewnth']") is not None else "another window"


print(screen())
