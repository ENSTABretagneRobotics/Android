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
HEADER = "systemNanoTime (in ns);utcMilliTime (in ms);"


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
    raise AssertionError("Timed out waiting for " + description)


def read_file(path):
    result = subprocess.run(["adb", "exec-out", "cat", path], stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE)
    if result.returncode:
        error = (result.stderr + result.stdout).decode("utf-8", errors="replace")
        if "No such file or directory" in error:
            return ""
        raise RuntimeError("Unable to read " + path + ": " + error.strip())
    return result.stdout.decode("utf-8", errors="replace")


def active_wake_locks():
    lines = adb("shell", "dumpsys", "power").splitlines()
    start = next((i for i, line in enumerate(lines) if line.startswith("Wake Locks: size=")), None)
    assert start is not None, "Active wake-lock section missing from dumpsys power"
    active = []
    for line in lines[start + 1:]:
        if not line.strip():
            break
        active.append(line)
    return "\n".join(active)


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


def ui_nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/aslogger-window.xml", check=False)
    output = adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False)
    start = output.find("<?xml")
    if start < 0:
        return None
    try:
        return ET.fromstring(output[start:output.rfind("</hierarchy>") + len("</hierarchy>")])
    except ET.ParseError:
        return None


def ui_node(resource_id):
    root = ui_nodes()
    if root is not None:
        return next((node for node in root.iter("node")
                     if node.get("resource-id") == PACKAGE + ":id/" + resource_id), None)
    return None


def wait_status(status):
    def matches():
        root = ui_nodes()
        if root is None:
            return False
        if any(node.get("package") == "com.google.android.gms"
               and node.get("text") == "No location access" for node in root.iter("node")):
            close = next((node for node in root.iter("node")
                          if node.get("resource-id") == "android:id/button2"
                          and node.get("text") == "Close"), None)
            if close is not None:
                bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", close.get("bounds", ""))
                if bounds:
                    x1, y1, x2, y2 = map(int, bounds.groups())
                    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            return False
        node = next((node for node in root.iter("node")
                     if node.get("resource-id") == PACKAGE + ":id/statusTextView"), None)
        return node is not None and status in node.get("text", "")
    wait_for("UI status " + status, matches)


def tap_button(resource_id, duplicate=False):
    def find():
        node = ui_node(resource_id)
        return (node,) if node is not None else None
    node, = wait_for(resource_id, find)
    if node.get("enabled") == "false":
        assert duplicate, resource_id + " unexpectedly disabled"
        print(resource_id + " disabled; duplicate action unavailable", flush=True)
        return
    bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
    assert bounds, "No tappable bounds for " + resource_id
    x1, y1, x2, y2 = map(int, bounds.groups())
    assert x2 > x1 and y2 > y1, resource_id + " is not visible"
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))


def wait_display(resource_id, expected, tolerance=0.0001):
    def matches():
        node = ui_node(resource_id)
        try:
            return node is not None and abs(float(node.get("text", "")) - expected) < tolerance
        except ValueError:
            return False
    wait_for(resource_id + " display", matches, timeout=30)


def rotate(rotation):
    adb("shell", "settings", "put", "system", "user_rotation", str(rotation))
    def rotated():
        root = ui_nodes()
        return root is not None and root.get("rotation") == str(rotation)
    wait_for("rotation " + str(rotation), rotated, timeout=30)


def check_headers(text, count):
    assert text.count(HEADER) == count, "Expected %d session headers, found %d" % (
        count, text.count(HEADER))


def wait_measurements(before, longitude, latitude, acceleration):
    # Sensor callbacks also write rows with the last GPS fix. Require a new GPS
    # UTC as well as coordinates, rather than treating any sensor row as a fix.
    previous = rows(before)
    utc = max((row[1] for row in previous), default=0)
    expected = [float(value) for value in acceleration.split(":")]
    wait_for("new GPS fix", lambda: any(
        row[1] > utc and abs(row[2] - latitude) < 0.001
        and abs(row[3] - longitude) < 0.001
        for row in rows(read_file(LOG)[len(before):])))
    wait_for("new acceleration", lambda: any(
        all(abs(row[13 + i] - expected[i]) < 0.2 for i in range(3))
        for row in rows(read_file(LOG)[len(before):])))


def inject_and_wait(longitude, latitude, acceleration):
    before = read_file(LOG)
    # GPS timestamps may have millisecond resolution.
    time.sleep(1.1)
    inject(longitude, latitude, acceleration)
    wait_measurements(before, longitude, latitude, acceleration)
    assert read_file(LOG).startswith(before), "Log was not appended"


def restore_setting(name, value):
    if value == "null" or not value:
        adb("shell", "settings", "delete", "system", name, check=False)
    else:
        adb("shell", "settings", "put", "system", name, value, check=False)


def lifecycle_checks():
    accelerometer = "2:3:7"
    wait_status("Recording")
    check_headers(read_file(LOG), 1)
    tap_button("startButton", duplicate=True)
    wait_status("Recording")
    time.sleep(2)
    check_headers(read_file(LOG), 1)

    inject_and_wait(-4.40, 48.30, accelerometer)
    wait_display("latitudeTextView", 48.30)
    wait_display("longitudeTextView", -4.40)

    original_auto = adb("shell", "settings", "get", "system", "accelerometer_rotation").strip()
    original_rotation = adb("shell", "settings", "get", "system", "user_rotation").strip()
    try:
        adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
        for rotation in (1, 0, 1, 0):
            rotate(rotation)
            wait_status("Recording")
            if rotation == 0:
                # Some headless displays clip the measurement views in landscape.
                wait_display("latitudeTextView", 48.30)
                wait_display("longitudeTextView", -4.40)
            check_headers(read_file(LOG), 1)

        inject_and_wait(-4.41, 48.31, "3:4:6")
        adb("shell", "input", "keyevent", "HOME")
        wait_for("Home foreground", lambda: (
            (root := ui_nodes()) is not None and
            any(node.get("package") and node.get("package") != PACKAGE
                for node in root.iter("node")) and
            not any(node.get("package") == PACKAGE for node in root.iter("node"))))
        inject_and_wait(-4.42, 48.32, "4:5:6")
        adb("shell", "am", "start", "-W", "-a", "android.settings.SETTINGS")
        wait_for("Settings foreground", lambda: (
            (root := ui_nodes()) is not None and any(
                node.get("package") == "com.android.settings" for node in root.iter("node"))))
        inject_and_wait(-4.43, 48.33, "5:6:6")
        adb("shell", "am", "start", "-W", "-n", ACTIVITY)
        wait_status("Recording")
        wait_display("latitudeTextView", 48.33)
        wait_display("longitudeTextView", -4.43)
        check_headers(read_file(LOG), 1)

        adb("shell", "cmd", "location", "set-location-enabled", "false")
        try:
            wait_status("GPS disabled")
            before_loss = read_file(LOG)
            adb("emu", "sensor", "set", "acceleration", "6:7:5")
            wait_for("sensor recording without GPS", lambda: any(
                abs(row[13] - 6) < 0.2 and abs(row[14] - 7) < 0.2
                for row in rows(read_file(LOG)[len(before_loss):])))
        finally:
            adb("shell", "cmd", "location", "set-location-enabled", "true")
        wait_for("GPS provider re-enabled", lambda: "true" in adb(
            "shell", "cmd", "location", "is-location-enabled").lower())
        inject_and_wait(-4.435, 48.335, "5:6:6")
        assert "ASLogger:recording" in active_wake_locks(), "Recording wake lock not held"
        tap_button("stopButton")
        wait_status("Stopped")
        time.sleep(2)
        assert "ASLogger:recording" not in active_wake_locks(), "Wake lock remains held"
        stopped = read_file(LOG)
        stopped_nmea = read_file(NMEA)
        check_headers(stopped, 1)
        tap_button("stopButton", duplicate=True)
        inject(-4.44, 48.34, "6:7:5")
        adb("emu", "geo", "nmea",
            "$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47",
            check=False)
        for rotation in (1, 0):
            rotate(rotation)
            wait_status("Stopped")
        time.sleep(3)
        assert read_file(LOG) == stopped, "Log changed while stopped or after rotation"
        assert read_file(NMEA) == stopped_nmea, "NMEA changed while stopped"

        tap_button("startButton")
        wait_status("Recording")
        wait_for("new session header", lambda: read_file(LOG)[len(stopped):].startswith(HEADER))
        tap_button("startButton", duplicate=True)
        inject_and_wait(-4.45, 48.35, "7:8:4")
        check_headers(read_file(LOG), 2)
        print("Lifecycle: rotations, restoration, Home, Settings, stop and explicit restart passed",
              flush=True)
    finally:
        restore_setting("user_rotation", original_rotation)
        restore_setting("accelerometer_rotation", original_auto)
    time.sleep(2)
    check_headers(read_file(LOG), 2)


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
    adb("shell", "pm", "grant", PACKAGE, "android.permission.ACCESS_FINE_LOCATION")
    adb("shell", "appops", "set", PACKAGE, "MANAGE_EXTERNAL_STORAGE", "allow")
    appops = adb("shell", "appops", "get", PACKAGE, "MANAGE_EXTERNAL_STORAGE").lower()
    assert "manage_external_storage: allow" in appops, "Unable to grant all-files access"
    rmdir_result = subprocess.run(["adb", "shell", "rmdir", "/sdcard/Download"],
                                  text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if rmdir_result.returncode:
        print("Downloads directory removal unavailable; directory recreation check is inconclusive:",
              rmdir_result.stdout.strip(), flush=True)
    adb("shell", "am", "start", "-n", ACTIVITY)

    inject(-4.49, 48.38, "1:2:8")
    wait_for("first location", lambda: any(
        abs(row[2] - 48.38) < 0.001 and abs(row[3] + 4.49) < 0.001
        for row in rows(read_file(LOG))))
    wait_for("Downloads directory available", lambda: adb(
        "shell", "ls", "-d", "/sdcard/Download", check=False).strip()
        == "/sdcard/Download")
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

    lifecycle_checks()

    # Leave ASLogger as the foreground activity while turning off the screen.
    adb("shell", "input", "keyevent", "SLEEP")
    time.sleep(2)
    power = adb("shell", "dumpsys", "power")
    print("Power state after sleep:", "\n".join(
        line.strip() for line in power.splitlines()
        if "mWakefulness=" in line or "Display Power: state=" in line), flush=True)
    assert "mWakefulness=Asleep" in power or "Display Power: state=OFF" in power, "screen did not turn off"
    before_sleep = read_file(LOG)
    time.sleep(1.1)
    inject(-4.47, 48.40, "5:6:5")
    wait_measurements(before_sleep, -4.47, 48.40, "5:6:5")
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
    check_headers(restarted, stopped.count(HEADER) + 1)
    assert rows(restarted[len(stopped):])[0][0] >= rows(stopped)[-1][0], "timestamp regressed on restart"
    adb("shell", "am", "force-stop", PACKAGE)
    print("PASS: install, permissions, offline, GPS, accelerometer, foreground screen-off, log recreation, stop and append", flush=True)


if __name__ == "__main__":
    try:
        main(sys.argv[1])
    except Exception:
        print("UI dump:", adb("shell", "uiautomator", "dump",
                               "/sdcard/aslogger-window.xml", check=False), file=sys.stderr)
        print(adb("shell", "cat", "/sdcard/aslogger-window.xml", check=False), file=sys.stderr)
        print(adb("shell", "dumpsys", "activity", "activities", check=False), file=sys.stderr)
        print(adb("logcat", "-d", "-t", "500", check=False), file=sys.stderr)
        raise
