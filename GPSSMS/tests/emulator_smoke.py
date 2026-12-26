#!/usr/bin/env python3
"""Exercise GPSSMS on an Android emulator without contacting a real phone."""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.example.gpssms"
ACTIVITY = PACKAGE + "/.MainActivity"


def adb(*args, check=True):
    return subprocess.run(["adb", *args], text=True, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, check=check).stdout


def ui_root():
    result = adb("shell", "uiautomator", "dump", "/sdcard/gpssms-window.xml",
                 check=False)
    if "dumped to" not in result:
        return None
    xml = adb("shell", "cat", "/sdcard/gpssms-window.xml", check=False)
    if "<?xml" not in xml:
        return None
    return ET.fromstring(xml[xml.find("<?xml"):])


def ui_text():
    root = ui_root()
    return " ".join(node.get("text", "") for node in root.iter()) if root is not None else ""


def device_state():
    activity = adb("shell", "dumpsys", "activity", "activities", check=False)
    activity = "\n".join(line for line in activity.splitlines()
                         if PACKAGE in line or "mResumedActivity" in line
                         or "topResumedActivity" in line)
    location = adb("shell", "dumpsys", "location", check=False)
    location = "\n".join(line for line in location.splitlines()
                         if any(term in line.lower() for term in
                                ("gps provider", "last location", "last known",
                                 "location[", "provider enabled")))
    return ("Location mode: " + adb("shell", "settings", "get", "secure",
                                    "location_mode", check=False).strip()
            + "\nApp PID: " + adb("shell", "pidof", PACKAGE, check=False).strip()
            + "\nActivity:\n" + activity + "\nLocation:\n" + location)


def tap_ui(*terms):
    root = ui_root()
    if root is None:
        return False
    for node in root.iter():
        value = (node.get("resource-id", "") + " " + node.get("text", "")).lower()
        if node.get("clickable") == "true" and any(
                term.lower() in value for term in terms):
            bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            if len(bounds) == 4:
                adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2),
                    str((bounds[1] + bounds[3]) // 2))
                return True
    return False


def wait_for(description, fn, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = fn()
        if result:
            return result
        time.sleep(1)
    raise AssertionError("Timed out waiting for " + description + "; UI: " + ui_text()
                         + "\nDevice state:\n" + device_state())


def enter_text(resource_id, value):
    root = ui_root()
    for node in root.iter():
        if resource_id in node.get("resource-id", ""):
            bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            if len(bounds) == 4:
                adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2),
                    str((bounds[1] + bounds[3]) // 2))
                adb("shell", "input", "text", value.replace(" ", "%s"))
                adb("shell", "input", "keyevent", "BACK")
                return
    raise AssertionError("Could not find input " + resource_id)


def inject(longitude, latitude):
    print(adb("emu", "geo", "fix", str(longitude), str(latitude), "12").strip(),
          flush=True)


def main(apk):
    print("Android", adb("shell", "getprop", "ro.build.version.release").strip(),
          flush=True)
    print(adb("install", apk).strip(), flush=True)
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("shell", "am", "start", "-n", ACTIVITY)

    wait_for("first-launch location permission",
             lambda: tap_ui("permission_allow_foreground_only_button",
                            "while using the app"))
    wait_for("first-launch SMS permission",
             lambda: tap_ui("permission_allow_button", "allow"))
    for permission in ("android.permission.ACCESS_FINE_LOCATION",
                       "android.permission.SEND_SMS"):
        result = adb("shell", "pm", "check-permission", PACKAGE, permission).strip()
        assert result == "granted", permission + " was not granted: " + result
    wait_for("application startup",
             lambda: "Status : Waiting for configuration" in ui_text())
    initial_ui = ui_text().lower()
    assert "latitude" in initial_ui and "longitude" in initial_ui, \
        "coordinate fields changed before the first injected GPS fix"
    print("First-launch location and SMS permissions granted; coordinate labels remain unchanged before a fix",
          flush=True)

    inject(-4.49, 48.38)
    wait_for("simulated GPS fix", lambda: (
        "LAT:48.38" in ui_text() and "LON:-4.49" in ui_text()))
    print("Offline simulated GPS fix displayed", flush=True)

    adb("shell", "input", "keyevent", "SLEEP")
    time.sleep(2)
    power = adb("shell", "dumpsys", "power")
    assert "mWakefulness=Asleep" in power or "Display Power: state=OFF" in power, \
        "screen did not turn off"
    inject(-4.47, 48.40)
    time.sleep(3)
    adb("shell", "input", "keyevent", "WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    wait_for("GPS update while screen was off", lambda: (
        "LAT:48.4" in ui_text() and "LON:-4.47" in ui_text()))
    print("GPS update observed after screen-off foreground interval", flush=True)

    enter_text("phoneEditText", "5554")
    enter_text("smsEditText", "GPSSMS emulator test")
    enter_text("periodEditText", "3600")
    assert tap_ui("updateButton"), "could not tap Update"
    wait_for("SMS configuration", lambda: "Status : Configured" in ui_text()
             or "Status : Sent on" in ui_text() or "Status : Error" in ui_text())
    time.sleep(3)
    status = ui_text()
    assert ("Status : Sent on" in status or "Status : Error" in status), \
        "SMS attempt did not update the status"
    print("SMS API attempted only to emulator-local number 5554; "
          + ("call returned without exception" if "Status : Sent on" in status
             else "emulator API reported an error")
          + "; network delivery and received content are not tested", flush=True)

    adb("shell", "am", "force-stop", PACKAGE)
    time.sleep(2)
    adb("shell", "am", "start", "-n", ACTIVITY)
    wait_for("restart without permission prompts",
             lambda: "Status : Waiting for configuration" in ui_text())
    assert "permission_allow" not in ui_text().lower(), "permission prompt repeated"
    inject(-4.46, 48.41)
    wait_for("GPS after restart", lambda: (
        "LAT:48.41" in ui_text() and "LON:-4.46" in ui_text()))
    adb("shell", "am", "force-stop", PACKAGE)
    print("PASS: normal install, first-launch permissions, GPS before/after fix, "
          "screen-off foreground, emulator-only SMS attempt, stop and restart",
          flush=True)


if __name__ == "__main__":
    try:
        main(sys.argv[1])
    except Exception:
        print(adb("logcat", "-d", "-t", "500", check=False), file=sys.stderr)
        raise
