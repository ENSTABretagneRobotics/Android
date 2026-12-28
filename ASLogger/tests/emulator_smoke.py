#!/usr/bin/env python3
"""Exercise the release APK on a fresh Android emulator."""

import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.example.aslogger"
ACTIVITY = PACKAGE + "/.MainActivity"
LOG = "/sdcard/Download/log.txt"
NMEA = "/sdcard/Download/nmea.txt"


def adb(*args, check=True):
    return subprocess.run(["adb", *args], text=True, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, check=check).stdout


def wait_for(description, fn, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = fn()
        if result:
            return result
        time.sleep(1)
    if ("settings" in description or "prompt" in description
            or "explanation" in description or "Downloads" in description):
        adb("shell", "uiautomator", "dump", "/sdcard/aslogger-window.xml", check=False)
        print("Current UI:", adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False), flush=True)
    raise AssertionError("Timed out waiting for " + description)


def tap_ui(*terms):
    dump = adb("shell", "uiautomator", "dump", "/sdcard/aslogger-window.xml", check=False)
    if "dumped to" not in dump:
        return False
    xml = adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False)
    if "<?xml" not in xml:
        return False
    root = ET.fromstring(xml[xml.find("<?xml"):])
    if any("Pixel Launcher isn't responding" in node.get("text", "") for node in root.iter()):
        for node in root.iter():
            if node.get("resource-id") == "android:id/aerr_close":
                bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
                if len(bounds) == 4:
                    adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2),
                        str((bounds[1] + bounds[3]) // 2))
                    print("Dismissed emulator launcher ANR", flush=True)
                    return False
    for node in root.iter():
        if any(term.lower() in (node.get("resource-id", "") + " "
                               + node.get("text", "")).lower() for term in terms):
            bounds = re.findall(r"\d+", node.get("bounds", ""))
            if len(bounds) == 4:
                x1, y1, x2, y2 = map(int, bounds)
                adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
                return True
    return False


def all_files_access_checked():
    dump = adb("shell", "uiautomator", "dump", "/sdcard/aslogger-window.xml", check=False)
    if "dumped to" not in dump:
        return None
    xml = adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False)
    if "<?xml" not in xml:
        return None
    root = ET.fromstring(xml[xml.find("<?xml"):])
    for node in root.iter():
        text = " ".join(child.get("text", "") for child in node.iter()).lower()
        if node.get("checkable") == "true" and "allow access to manage all files" in text:
            return node.get("checked") == "true"
    return None


def tap_all_files_access():
    dump = adb("shell", "uiautomator", "dump", "/sdcard/aslogger-window.xml", check=False)
    if "dumped to" not in dump:
        return False
    xml = adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False)
    if "<?xml" not in xml:
        return False
    root = ET.fromstring(xml[xml.find("<?xml"):])
    for node in root.iter():
        text = " ".join(child.get("text", "") for child in node.iter()).lower()
        if node.get("checkable") == "true" and "allow access to manage all files" in text:
            bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            if len(bounds) == 4:
                adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2),
                    str((bounds[1] + bounds[3]) // 2))
                return True
    return False


def read_file(path):
    result = subprocess.run(["adb", "exec-out", "cat", path], stdout=subprocess.PIPE,
                            stderr=subprocess.DEVNULL)
    return result.stdout.decode("utf-8", errors="replace") if result.returncode == 0 else ""


def rows(text):
    result = []
    for line in text.splitlines():
        parts = line.split(";")
        if len(parts) == 17 and parts[-1] == "":
            try:
                result.append([float(value) for value in parts[:-1]])
            except ValueError:
                pass
    return result


def inject(longitude, latitude, acceleration):
    print(adb("emu", "geo", "fix", str(longitude), str(latitude), "12").strip(), flush=True)
    print(adb("emu", "sensor", "set", "acceleration", acceleration).strip(), flush=True)


def check_optional_sensor(name, values, column):
    response = adb("emu", "sensor", "set", name, values, check=False)
    print(name + " injection:", response.strip(), flush=True)
    if "OK" not in response:
        print(name + ": emulator did not accept injection", flush=True)
        return
    expected = [float(value) for value in values.split(":")]
    try:
        wait_for(name + " values", lambda: any(
            all(abs(row[column + i] - expected[i]) < 0.2 for i in range(3))
            for row in rows(read_file(LOG))), timeout=15)
        print(name + ": simulated values recorded", flush=True)
    except AssertionError:
        print(name + ": simulated values not observed; delivery is inconclusive", flush=True)
        sensors = adb("shell", "dumpsys", "sensorservice", check=False)
        print("\n".join(line for line in sensors.splitlines()
                        if name.lower() in line.lower())[:4000], flush=True)


def main(apk):
    print(adb("shell", "getprop", "ro.build.version.release").strip(), flush=True)
    print(adb("install", apk).strip(), flush=True)
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("shell", "am", "start", "-n", ACTIVITY)
    wait_for("location permission prompt",
             lambda: tap_ui("permission_allow_foreground_only_button",
                            "permission_allow_button", "while using the app"))
    wait_for("all-files explanation", lambda: tap_ui("Continue"))
    wait_for("all-files settings", lambda: all_files_access_checked() is not None)
    if all_files_access_checked() is False:
        assert tap_all_files_access(), "Unable to toggle all-files access setting"
    wait_for("all-files access", all_files_access_checked)
    adb("shell", "rmdir", "/sdcard/Download")
    adb("shell", "input", "keyevent", "BACK")

    inject(-4.49, 48.38, "1:2:8")
    wait_for("first location", lambda: any(
        abs(row[2] - 48.38) < 0.001 and abs(row[3] + 4.49) < 0.001
        for row in rows(read_file(LOG))))
    wait_for("Downloads directory recreation", lambda: "exists" in adb(
        "shell", "sh", "-c",
        "if [ -d /sdcard/Download ]; then echo exists; fi",
        check=False))
    first = read_file(LOG)
    assert "systemNanoTime (in ns);utcMilliTime (in ms);" in first
    assert any(row[1] > 0 for row in rows(first)), "GPS UTC timestamp missing"
    wait_for("first acceleration", lambda: any(
        abs(row[13] - 1) < 0.2 and abs(row[14] - 2) < 0.2
        for row in rows(read_file(LOG))))
    check_optional_sensor("gyroscope", "0.7:0.8:0.9", 10)
    check_optional_sensor("orientation", "30:20:10", 7)
    sentence = "$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47"
    print("NMEA injection:", adb("emu", "geo", "nmea", sentence, check=False).strip(), flush=True)
    time.sleep(3)

    # Leave ASLogger as the foreground activity while turning off the screen.
    adb("shell", "input", "keyevent", "SLEEP")
    time.sleep(2)
    power = adb("shell", "dumpsys", "power")
    print("Power state after sleep:", "\n".join(
        line.strip() for line in power.splitlines()
        if "mWakefulness=" in line or "Display Power: state=" in line), flush=True)
    assert "mWakefulness=Asleep" in power or "Display Power: state=OFF" in power, "screen did not turn off"
    before_sleep = read_file(LOG)
    inject(-4.47, 48.40, "5:6:5")
    wait_for("screen-off location and acceleration", lambda: any(
        abs(row[2] - 48.40) < 0.001 and abs(row[3] + 4.47) < 0.001
        and abs(row[13] - 5) < 0.2 and abs(row[14] - 6) < 0.2
        for row in rows(read_file(LOG)[len(before_sleep):])))
    after_sleep = read_file(LOG)
    assert after_sleep.startswith(first) and after_sleep.startswith(before_sleep)
    times = [row[0] for row in rows(after_sleep)]
    assert len(times) > 3 and all(a <= b for a, b in zip(times, times[1:])), "non-monotonic system timestamps"

    nmea = read_file(NMEA)
    print("NMEA:", "received %d bytes" % len(nmea) if nmea else "not delivered by emulator", flush=True)
    if nmea:
        assert "$" in nmea, "NMEA file contains no sentence"
        print("Injected sentence:", "observed" if sentence in nmea else "not observed", flush=True)

    adb("shell", "input", "keyevent", "WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    adb("shell", "rm", LOG)
    inject(-4.48, 48.39, "3:4:7")
    recreated = wait_for("log recreation with new measurements", lambda: next(
        (row for row in rows(read_file(LOG))
         if abs(row[2] - 48.39) < 0.001 and abs(row[3] + 4.48) < 0.001
         and abs(row[13] - 3) < 0.2 and abs(row[14] - 4) < 0.2), None))
    assert recreated[0] >= times[-1], "timestamp regressed after log deletion"
    print("Log recreated after deletion with new measurements", flush=True)

    if nmea:
        adb("shell", "rm", NMEA)
        inject(-4.475, 48.395, "3:4:7")
        if sentence in nmea:
            adb("emu", "geo", "nmea", sentence)
            wait_for("NMEA recreation", lambda: sentence in read_file(NMEA), timeout=20)
            print("NMEA recreated after deletion", flush=True)
        else:
            print("NMEA recreation inconclusive: injected sentence was not delivered before deletion", flush=True)

    adb("shell", "am", "force-stop", PACKAGE)
    time.sleep(2)
    stopped = read_file(LOG)
    time.sleep(3)
    assert read_file(LOG) == stopped, "recording continued after force-stop"
    adb("shell", "am", "start", "-n", ACTIVITY)
    wait_for("restart appending another header",
             lambda: read_file(LOG)[len(stopped):].startswith("systemNanoTime (in ns);"))
    inject(-4.46, 48.41, "7:8:4")
    wait_for("recording after restart", lambda: any(
        abs(row[2] - 48.41) < 0.001 and abs(row[3] + 4.46) < 0.001
        for row in rows(read_file(LOG)[len(stopped):])))
    restarted = read_file(LOG)
    assert restarted.startswith(stopped), "restart did not append"
    assert rows(restarted[len(stopped):])[0][0] >= rows(stopped)[-1][0], "timestamp regressed on restart"
    adb("shell", "am", "force-stop", PACKAGE)
    print("PASS: install, permissions, offline, GPS, accelerometer, foreground screen-off, log recreation, stop and append", flush=True)


if __name__ == "__main__":
    try:
        main(sys.argv[1])
    except Exception:
        print(adb("logcat", "-d", "-t", "500", check=False), file=sys.stderr)
        raise
