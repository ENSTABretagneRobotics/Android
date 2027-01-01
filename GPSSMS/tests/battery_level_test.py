#!/usr/bin/env python3
"""Exercise the production battery reader with controllable Android API stubs."""

import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[1]

STUBS = {
    "android/annotation/TargetApi.java": """
        package android.annotation;
        public @interface TargetApi { int value(); }
    """,
    "android/content/IntentFilter.java": """
        package android.content;
        public class IntentFilter { public IntentFilter(String action) {} }
    """,
    "android/content/Intent.java": """
        package android.content;
        public class Intent {
            public static final String ACTION_BATTERY_CHANGED = "battery";
            public int level, scale;
            public Intent(int level, int scale) { this.level = level; this.scale = scale; }
            public int getIntExtra(String name, int fallback) {
                return name.equals("level") ? level : scale;
            }
        }
    """,
    "android/content/Context.java": """
        package android.content;
        public abstract class Context {
            public static final String BATTERY_SERVICE = "battery";
            public abstract Intent registerReceiver(Object receiver, IntentFilter filter);
            public abstract Object getSystemService(String service);
        }
    """,
    "android/os/Build.java": """
        package android.os;
        public class Build { public static class VERSION { public static int SDK_INT; } }
    """,
    "android/os/BatteryManager.java": """
        package android.os;
        public class BatteryManager {
            public static final String EXTRA_LEVEL = "level", EXTRA_SCALE = "scale";
            public static final int BATTERY_PROPERTY_CAPACITY = 4;
            public int capacity;
            public boolean fail;
            public int getIntProperty(int property) {
                if (fail) throw new SecurityException("property denied");
                return capacity;
            }
        }
    """,
    "android/util/Log.java": """
        package android.util;
        public class Log {
            public static int w(String tag, String message) { return 0; }
            public static int w(String tag, String message, Throwable e) { return 0; }
        }
    """,
    "com/example/gpssms/BatteryLevelTest.java": """
        package com.example.gpssms;
        import android.content.Context;
        import android.content.Intent;
        import android.content.IntentFilter;
        import android.os.BatteryManager;
        import android.os.Build;

        public class BatteryLevelTest {
            static class FakeContext extends Context {
                Intent intent;
                BatteryManager manager = new BatteryManager();
                boolean broadcastFails, serviceFails;
                int serviceCalls;
                public Intent registerReceiver(Object receiver, IntentFilter filter) {
                    if (broadcastFails) throw new SecurityException("broadcast denied");
                    return intent;
                }
                public Object getSystemService(String name) {
                    serviceCalls++;
                    if (serviceFails) throw new SecurityException("service denied");
                    return manager;
                }
            }
            static void expect(String name, int expected, int actual) {
                if (expected != actual) throw new AssertionError(
                    name + ": expected " + expected + ", got " + actual);
            }
            public static void main(String[] args) {
                FakeContext c = new FakeContext();
                Build.VERSION.SDK_INT = 35;
                c.manager.capacity = 42;
                c.intent = new Intent(0, 100);
                expect("primary zero", 0, BatteryLevel.get(c));
                c.intent = new Intent(100, 100);
                expect("primary full", 100, BatteryLevel.get(c));
                c.intent = new Intent(3, 4);
                expect("primary scaling", 75, BatteryLevel.get(c));
                c.intent = new Intent(Integer.MAX_VALUE, Integer.MAX_VALUE);
                expect("primary large values", 100, BatteryLevel.get(c));
                expect("primary avoids fallback", 0, c.serviceCalls);
                c.intent = null;
                expect("missing broadcast", 42, BatteryLevel.get(c));
                c.intent = new Intent(1, 0);
                expect("zero scale", 42, BatteryLevel.get(c));
                c.intent = new Intent(1, -1);
                expect("negative scale", 42, BatteryLevel.get(c));
                c.intent = new Intent(-1, 100);
                expect("missing level", 42, BatteryLevel.get(c));
                c.intent = new Intent(101, 100);
                expect("level above scale", 42, BatteryLevel.get(c));
                c.broadcastFails = true;
                c.manager.capacity = 0;
                expect("broadcast exception and fallback zero", 0, BatteryLevel.get(c));
                c.manager.capacity = 100;
                expect("fallback full", 100, BatteryLevel.get(c));
                c.manager.capacity = -1;
                expect("both invalid", -1, BatteryLevel.get(c));
                c.manager.capacity = Integer.MIN_VALUE;
                expect("unsupported property", -1, BatteryLevel.get(c));
                c.manager.capacity = 101;
                expect("fallback out of range", -1, BatteryLevel.get(c));
                c.manager.fail = true;
                expect("property denied", -1, BatteryLevel.get(c));
                c.serviceFails = true;
                expect("service denied", -1, BatteryLevel.get(c));
                c.serviceFails = false;
                c.manager = null;
                expect("missing service", -1, BatteryLevel.get(c));
                int calls = c.serviceCalls;
                Build.VERSION.SDK_INT = 7;
                expect("API 7", -1, BatteryLevel.get(c));
                Build.VERSION.SDK_INT = 16;
                expect("API 16", -1, BatteryLevel.get(c));
                Build.VERSION.SDK_INT = 20;
                expect("API 20", -1, BatteryLevel.get(c));
                expect("old APIs avoid service", calls, c.serviceCalls);
                System.out.println("PASS: battery broadcast, fallback, failure and API guard");
            }
        }
    """,
}


def main():
    with tempfile.TemporaryDirectory() as directory:
        root = pathlib.Path(directory)
        paths = []
        for name, source in STUBS.items():
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source)
            paths.append(str(path))
        paths.append(str(ROOT / "src/com/example/gpssms/BatteryLevel.java"))
        subprocess.run(["javac", "-d", str(root), *paths], check=True)
        subprocess.run(["java", "-cp", str(root),
                        "com.example.gpssms.BatteryLevelTest"], check=True)


if __name__ == "__main__":
    main()
