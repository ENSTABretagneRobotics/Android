#!/usr/bin/env python3
"""Exercise the actual GPS and AHRS server APKs on an Android emulator."""

import re
import socket
import struct
import subprocess
import sys
import time
import xml.etree.ElementTree as ET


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


def ui_root():
    result = adb("shell", "uiautomator", "dump", "/sdcard/svc-window.xml", check=False)
    if "dumped to" not in result:
        return None
    xml = adb("shell", "cat", "/sdcard/svc-window.xml", check=False)
    return ET.fromstring(xml[xml.find("<?xml"):]) if "<?xml" in xml else None


def tap_permission():
    root = ui_root()
    if root is None:
        return False
    for node in root.iter():
        value = (node.get("resource-id", "") + " " + node.get("text", "")).lower()
        if "permission_allow_foreground_only_button" in value or "while using the app" in value:
            bounds = list(map(int, re.findall(r"\d+", node.get("bounds", ""))))
            if len(bounds) == 4:
                adb("shell", "input", "tap", str((bounds[0] + bounds[2]) // 2),
                    str((bounds[1] + bounds[3]) // 2))
                return True
    return False


def start(package):
    adb("shell", "am", "start", "-n", package + "/.MainActivity")


def connect(port):
    def attempt():
        try:
            client = socket.create_connection(("127.0.0.1", port), timeout=1)
            client.settimeout(1)
            return client
        except OSError:
            return None
    return wait_for("TCP port %d" % port, attempt)


def receive(client, expected, inject, timeout=45):
    data = b""
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        inject()
        try:
            data += client.recv(65536)
        except socket.timeout:
            pass
        if expected in data:
            print("Received:", expected.decode("ascii").strip(), flush=True)
            return
        time.sleep(1)
    raise AssertionError("Missing %r in TCP data %r" % (expected, data[-2000:]))


def disconnect(client):
    client.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
    client.close()
    time.sleep(2)


def sentence(body):
    checksum = 0
    for char in body:
        checksum ^= ord(char)
    return "$%s*%02X" % (body, checksum)


def inject_gps(longitude, latitude, nmea):
    assert "OK" in adb("emu", "geo", "fix", str(longitude), str(latitude), "12")
    assert "OK" in adb("emu", "geo", "nmea", nmea)


def inject_orientation(values):
    assert "OK" in adb("emu", "sensor", "set", "orientation", values)


def sleep_screen():
    adb("shell", "input", "keyevent", "SLEEP")
    time.sleep(2)
    power = adb("shell", "dumpsys", "power")
    assert "mWakefulness=Asleep" in power or "Display Power: state=OFF" in power


def wake_screen():
    adb("shell", "input", "keyevent", "WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")


def main(gps_apk, ahrs_apk):
    print("Android", adb("shell", "getprop", "ro.build.version.release").strip(), flush=True)
    for apk in (gps_apk, ahrs_apk):
        print(adb("install", apk).strip(), flush=True)
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("forward", "tcp:4001", "tcp:4001")
    adb("forward", "tcp:4007", "tcp:4007")

    gps = "com.example.gpssvcsrv"
    start(gps)
    wait_for("GPS first-launch location permission", tap_permission)
    wait_for("precise GPS permission", lambda: "android.permission.ACCESS_FINE_LOCATION: granted=true"
             in adb("shell", "dumpsys", "package", gps))
    client = connect(4001)
    first = sentence("GPGGA,123519,4822.800,N,00429.400,W,1,08,0.9,12.0,M,0.0,M,,")
    second = sentence("GPGGA,123520,4824.000,N,00428.200,W,1,08,0.9,12.0,M,0.0,M,,")
    third = sentence("GPGGA,123521,4823.400,N,00428.800,W,1,08,0.9,12.0,M,0.0,M,,")
    receive(client, first.encode(), lambda: inject_gps(-4.49, 48.38, first))
    disconnect(client)
    client = connect(4001)
    receive(client, second.encode(), lambda: inject_gps(-4.47, 48.40, second))
    sleep_screen()
    receive(client, third.encode(), lambda: inject_gps(-4.48, 48.39, third))
    wake_screen()
    disconnect(client)
    adb("shell", "am", "force-stop", gps)
    start(gps)
    client = connect(4001)
    assert "android.permission.ACCESS_FINE_LOCATION: granted=true" in adb("shell", "dumpsys", "package", gps)
    receive(client, first.encode(), lambda: inject_gps(-4.49, 48.38, first))
    disconnect(client)
    adb("shell", "am", "force-stop", gps)
    print("GPS: permissions, NMEA TCP, reconnection, screen-off and restart passed", flush=True)

    ahrs = "com.example.ahrssvcsrv"
    start(ahrs)
    client = connect(4007)
    receive(client, b"#YPR=30.00,-20.00,-10.00\r\n", lambda: inject_orientation("30:20:10"))
    disconnect(client)
    client = connect(4007)
    receive(client, b"#YPR=40.00,-25.00,-15.00\r\n", lambda: inject_orientation("40:25:15"))
    sleep_screen()
    receive(client, b"#YPR=50.00,-30.00,-20.00\r\n", lambda: inject_orientation("50:30:20"))
    wake_screen()
    adb("shell", "input", "keyevent", "HOME")
    receive(client, b"#YPR=60.00,-35.00,-25.00\r\n", lambda: inject_orientation("60:35:25"))
    disconnect(client)
    adb("shell", "am", "force-stop", ahrs)
    start(ahrs)
    client = connect(4007)
    receive(client, b"#YPR=70.00,-40.00,-30.00\r\n", lambda: inject_orientation("70:40:30"))
    disconnect(client)
    adb("shell", "am", "force-stop", ahrs)
    print("AHRS: sensor TCP, reconnection, screen-off, background and restart passed", flush=True)


if __name__ == "__main__":
    try:
        main(sys.argv[1], sys.argv[2])
    except Exception:
        print(adb("logcat", "-d", "-t", "500", check=False), file=sys.stderr)
        raise
