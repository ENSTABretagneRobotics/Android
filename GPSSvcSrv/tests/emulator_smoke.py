#!/usr/bin/env python3
"""Exercise the actual GPS and AHRS server APKs on an Android emulator."""

import re
import socket
import struct
import subprocess
import sys
import time
import traceback
import xml.etree.ElementTree as ET


def adb(*args, check=True):
    return subprocess.run(["adb", *args], text=True, stdout=subprocess.PIPE,
                          stderr=subprocess.STDOUT, check=check, timeout=15).stdout


def wait_for(description, fn, timeout=60):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        result = fn()
        if result is not None and result is not False:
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


def slide(to_right):
    root = wait_for("slide control", ui_root)
    for node in root.iter():
        if node.get("resource-id", "").endswith(":id/seekBar1"):
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds", "")))
            adb("shell", "input", "swipe", str((x1 + x2) // 2), str((y1 + y2) // 2),
                str(x2 - 2 if to_right else x1 + 2), str((y1 + y2) // 2), "1000")
            return
    raise AssertionError("Slide control not found")


def stopped(package, service):
    return service not in adb("shell", "dumpsys", "activity", "services", package)


def connect(port):
    def attempt():
        try:
            client = socket.create_connection(("127.0.0.1", port), timeout=1)
            client.settimeout(0.5)
            try:
                if not client.recv(1, socket.MSG_PEEK):
                    client.close()
                    return None
            except socket.timeout:
                pass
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
            chunk = client.recv(65536)
            if not chunk:
                raise AssertionError("TCP connection closed before receiving %r" % expected)
            data += chunk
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


def wait_closed(client):
    client.settimeout(0.5)
    deadline = time.monotonic() + 5
    while time.monotonic() < deadline:
        try:
            if not client.recv(65536):
                return
        except ConnectionResetError:
            return
        except socket.timeout:
            pass
    raise AssertionError("TCP client remained open after service stop")


def sentence(body):
    checksum = 0
    for char in body:
        checksum ^= ord(char)
    return "$%s*%02X" % (body, checksum)


def inject_gps(longitude, latitude, nmea):
    assert "OK" in adb("emu", "geo", "fix", str(longitude), str(latitude), "12")
    assert "OK" in adb("emu", "geo", "nmea", nmea)


def location_delivered(package, latitude, longitude):
    location = adb("shell", "dumpsys", "location", check=False)
    match = re.search(r"last location=Location\[gps (-?\d+\.\d+),(-?\d+\.\d+)", location)
    return (match is not None and abs(float(match.group(1)) - latitude) < 0.0001
            and abs(float(match.group(2)) - longitude) < 0.0001
            and "gps provider delivered location[" in location and package in location)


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


def test_gps():
    gps = "com.example.gpssvcsrv"
    start(gps)
    wait_for("GPS first-launch location permission", tap_permission)
    wait_for("precise GPS permission", lambda: "android.permission.ACCESS_FINE_LOCATION: granted=true"
             in adb("shell", "dumpsys", "package", gps))
    client = connect(4001)
    first = sentence("GPGGA,123519,4822.800,N,00429.400,W,1,08,0.9,12.0,M,0.0,M,,")
    second = sentence("GPGGA,123520,4824.000,N,00428.200,W,1,08,0.9,12.0,M,0.0,M,,")
    third = sentence("GPGGA,123521,4823.400,N,00428.800,W,1,08,0.9,12.0,M,0.0,M,,")
    fourth = sentence("GPGGA,123522,4824.600,N,00427.600,W,1,08,0.9,12.0,M,0.0,M,,")
    receive(client, first.encode(), lambda: inject_gps(-4.49, 48.38, first))
    wait_for("first GPS fix delivered to service", lambda: location_delivered(gps, 48.38, -4.49))
    disconnect(client)
    client = connect(4001)
    receive(client, second.encode(), lambda: inject_gps(-4.47, 48.40, second))
    wait_for("changed GPS fix delivered to service", lambda: location_delivered(gps, 48.40, -4.47))
    sleep_screen()
    receive(client, third.encode(), lambda: inject_gps(-4.48, 48.39, third))
    wake_screen()
    adb("shell", "input", "keyevent", "HOME")
    receive(client, fourth.encode(), lambda: inject_gps(-4.46, 48.41, fourth))
    disconnect(client)
    start(gps)
    slide(False)
    wait_for("GPS service stop", lambda: stopped(gps, "GPSSvcSrv"))
    slide(True)
    client = connect(4001)
    receive(client, first.encode(), lambda: inject_gps(-4.49, 48.38, first))
    disconnect(client)
    adb("shell", "am", "force-stop", gps)
    start(gps)
    client = connect(4001)
    assert "android.permission.ACCESS_FINE_LOCATION: granted=true" in adb("shell", "dumpsys", "package", gps)
    receive(client, first.encode(), lambda: inject_gps(-4.49, 48.38, first))
    disconnect(client)
    adb("shell", "am", "force-stop", gps)
    print("GPS: permissions, NMEA TCP, reconnection, screen-off, background and restart passed", flush=True)


def test_ahrs():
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
    start(ahrs)
    slide(False)
    wait_for("AHRS service stop", lambda: stopped(ahrs, "AHRSSvcSrv"))
    slide(True)
    client = connect(4007)
    receive(client, b"#YPR=70.00,-40.00,-30.00\r\n", lambda: inject_orientation("70:40:30"))
    disconnect(client)
    adb("shell", "am", "force-stop", ahrs)
    start(ahrs)
    client = connect(4007)
    receive(client, b"#YPR=70.00,-40.00,-30.00\r\n", lambda: inject_orientation("70:40:30"))
    disconnect(client)
    adb("shell", "am", "force-stop", ahrs)
    print("AHRS: sensor TCP, reconnection, screen-off, background and restart passed", flush=True)


def test_shutdown(package, service, port, expected, inject):
    adb("logcat", "-c")
    start(package)

    def logs():
        return adb("logcat", "-d", "-s", service + ":D", "System.out:I", "*:S")

    def count(text):
        return logs().count(text)

    def worker_threads():
        pid = adb("shell", "pidof", package, check=False).strip()
        if not pid:
            return []
        assert pid.isdecimal(), "unexpected PID: " + pid
        result = subprocess.run(
            ["adb", "shell",
             "for f in /proc/%s/task/*/comm; do cat \"$f\" || exit 1; done" % pid],
            text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=15)
        if result.returncode != 0:
            print(service + ": thread inspection unavailable: " + result.stdout.strip(), flush=True)
            return None
        return [name for name in result.stdout.splitlines()
                if name.startswith(service + " net")]

    inspect_threads = False

    def wait_listening(previous):
        wait_for(service + " waiting for incoming client",
                 lambda: count("Waiting for TCP client") > previous, timeout=10)
        if inspect_threads:
            threads = worker_threads()
            assert threads is not None and len(threads) == 1, \
                "expected exactly one network thread: %r" % threads

    def stop(previous_exits):
        started = time.monotonic()
        slide(False)
        wait_for(service + " stop and worker exit",
                 lambda: stopped(package, service)
                 and count("Network thread exited") > previous_exits, timeout=5)
        if inspect_threads:
            wait_for(service + " worker thread termination",
                     lambda: worker_threads() == [], timeout=5)
            print(service + ": no network thread remains", flush=True)
        elapsed = time.monotonic() - started
        assert elapsed < 7, "slow stop: %.2fs" % elapsed
        print(service + " stopped in %.2fs" % elapsed, flush=True)

    wait_listening(0)
    threads = worker_threads()
    assert threads is None or len(threads) <= 1, "multiple network threads: %r" % threads
    inspect_threads = threads is not None and len(threads) == 1
    print(service + ": live worker thread inspection " +
          ("available" if inspect_threads else "unavailable"), flush=True)
    stop(0)

    for mode in ("active", "nonreading"):
        previous_waits = count("Waiting for TCP client")
        previous_exits = count("Network thread exited")
        slide(True)
        wait_listening(previous_waits)
        client = connect(port)
        receive(client, expected, inject)
        if mode == "nonreading":
            # ADB forwarding buffers data, so this does not prove a blocked write.
            time.sleep(2)
        stop(previous_exits)
        wait_closed(client)
        client.close()
        print(service + " stopped with " + mode + " client", flush=True)

    for cycle in range(3):
        previous_waits = count("Waiting for TCP client")
        previous_exits = count("Network thread exited")
        slide(True)
        wait_listening(previous_waits)
        stop(previous_exits)
        print(service + " rapid stop/start cycle " + str(cycle + 1), flush=True)

    for cycle in range(3):
        previous_waits = count("Waiting for TCP client")
        previous_exits = count("Network thread exited")
        slide(True)
        wait_listening(previous_waits)
        previous_waits = count("Waiting for TCP client")
        slide(False)
        slide(True)
        wait_listening(previous_waits)
        wait_for(service + " previous worker exit",
                 lambda: count("Network thread exited") > previous_exits, timeout=5)
        stop(count("Network thread exited"))
        print(service + " immediate restart cycle " + str(cycle + 1), flush=True)

    previous_waits = count("Waiting for TCP client")
    slide(True)
    wait_listening(previous_waits)
    client = connect(port)
    receive(client, expected, inject)
    stop(count("Network thread exited"))
    wait_closed(client)
    client.close()
    output = logs()
    assert "Address already in use" not in output, output
    assert output.count("Network thread exited") == output.count(service + " service started"), output
    print(service + ": worker exit logs, restart and TCP data passed", flush=True)


def main(gps_apk, ahrs_apk):
    print("Android", adb("shell", "getprop", "ro.build.version.release").strip(), flush=True)
    for apk in (gps_apk, ahrs_apk):
        print(adb("install", apk).strip(), flush=True)
    adb("shell", "svc", "wifi", "disable")
    adb("shell", "svc", "data", "disable")
    adb("forward", "tcp:4001", "tcp:4001")
    adb("forward", "tcp:4007", "tcp:4007")
    failures = []
    for name, package, test in (
            ("GPS", "com.example.gpssvcsrv", test_gps),
            ("AHRS", "com.example.ahrssvcsrv", test_ahrs),
            ("GPS shutdown", "com.example.gpssvcsrv",
             lambda: test_shutdown("com.example.gpssvcsrv", "GPSSvcSrv", 4001,
                                   sentence("GPGGA,123519,4822.800,N,00429.400,W,1,08,0.9,12.0,M,0.0,M,,").encode(),
                                   lambda: inject_gps(-4.49, 48.38, sentence("GPGGA,123519,4822.800,N,00429.400,W,1,08,0.9,12.0,M,0.0,M,,")))),
            ("AHRS shutdown", "com.example.ahrssvcsrv",
             lambda: test_shutdown("com.example.ahrssvcsrv", "AHRSSvcSrv", 4007,
                                   b"#YPR=30.00,-20.00,-10.00\r\n",
                                   lambda: inject_orientation("30:20:10")))):
        try:
            test()
        except Exception:
            traceback.print_exc()
            print("Services:", adb("shell", "dumpsys", "activity", "services", package, check=False), flush=True)
            print("Location:", adb("shell", "dumpsys", "location", check=False), flush=True)
            print("Sensors:", adb("shell", "dumpsys", "sensorservice", check=False), flush=True)
            print(adb("logcat", "-d", "-t", "1500", check=False), flush=True)
            failures.append(name)
        finally:
            adb("shell", "am", "force-stop", package)
            wake_screen()
    if failures:
        raise AssertionError("Tests failed: " + ", ".join(failures))


if __name__ == "__main__":
    try:
        main(sys.argv[1], sys.argv[2])
    except Exception:
        print(adb("logcat", "-d", "-t", "500", check=False), file=sys.stderr)
        raise
