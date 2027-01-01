#!/usr/bin/env python3
"""Exercise the production SMS timer with failing battery services on the JVM."""

import pathlib
import subprocess
import tempfile

from battery_level_test import ROOT, STUBS


ANDROID_STUBS = {
    "android/Manifest.java": """
        package android;
        public class Manifest { public static class permission {
            public static final String SEND_SMS = "sms", ACCESS_FINE_LOCATION = "location";
        }}
    """,
    "android/app/Activity.java": """
        package android.app;
        import android.content.Context;
        import android.content.Intent;
        import android.content.IntentFilter;
        import android.os.Bundle;
        import android.view.Menu;
        import android.view.MenuInflater;
        import android.view.View;
        import java.util.HashMap;
        import java.util.Map;
        public class Activity extends Context {
            private final Map<Integer, View> views = new HashMap<Integer, View>();
            protected void onCreate(Bundle state) {}
            protected void onStart() {}
            protected void onStop() {}
            public void onDestroy() {}
            public void onRequestPermissionsResult(int code, String[] p, int[] r) {}
            public boolean onCreateOptionsMenu(Menu menu) { return false; }
            public void setContentView(int id) {}
            public View findViewById(int id) { return views.get(id); }
            public void setView(int id, View view) { views.put(id, view); }
            public Object getApplication() { return this; }
            public MenuInflater getMenuInflater() { return new MenuInflater(); }
            public void startActivity(Intent intent) {}
            public Intent registerReceiver(Object receiver, IntentFilter filter) { return null; }
            public Object getSystemService(String service) { return null; }
        }
    """,
    "android/location/Location.java": """
        package android.location;
        public class Location {
            public double getLatitude() { return 0; }
            public double getLongitude() { return 0; }
            public double getAltitude() { return 0; }
            public float getSpeed() { return 0; }
            public float getBearing() { return 0; }
        }
    """,
    "android/location/LocationListener.java": """
        package android.location;
        import android.os.Bundle;
        public interface LocationListener {
            void onLocationChanged(Location location);
            void onStatusChanged(String provider, int status, Bundle extras);
            void onProviderEnabled(String provider);
            void onProviderDisabled(String provider);
        }
    """,
    "android/location/LocationManager.java": """
        package android.location;
        public class LocationManager {
            public static final String GPS_PROVIDER = "gps";
            public void requestLocationUpdates(String p, long t, float d, LocationListener l) {}
            public void removeUpdates(LocationListener listener) {}
            public boolean isProviderEnabled(String provider) { return true; }
        }
    """,
    "android/os/Bundle.java": """
        package android.os;
        public class Bundle {}
    """,
    "android/os/Handler.java": """
        package android.os;
        public class Handler {
            public boolean post(Runnable runnable) { runnable.run(); return true; }
        }
    """,
    "android/os/PowerManager.java": """
        package android.os;
        public class PowerManager {
            public static final int SCREEN_DIM_WAKE_LOCK = 1, PARTIAL_WAKE_LOCK = 2;
            public WakeLock newWakeLock(int flags, String tag) { return new WakeLock(); }
            public static class WakeLock {
                public void acquire() {}
                public void release() {}
            }
        }
    """,
    "android/provider/Settings.java": """
        package android.provider;
        public class Settings {
            public static final String ACTION_LOCATION_SOURCE_SETTINGS = "location";
        }
    """,
    "android/telephony/SmsManager.java": """
        package android.telephony;
        import java.util.ArrayList;
        import java.util.Collections;
        import java.util.List;
        import java.util.concurrent.CountDownLatch;
        public class SmsManager {
            public static final List<String> messages =
                    Collections.synchronizedList(new ArrayList<String>());
            public static final CountDownLatch sent = new CountDownLatch(3);
            public static SmsManager getDefault() { return new SmsManager(); }
            public void sendTextMessage(String phone, String sc, String text,
                    Object sentIntent, Object deliveryIntent) {
                messages.add(phone + "|" + text);
                sent.countDown();
            }
        }
    """,
    "android/view/View.java": """
        package android.view;
        public class View {}
    """,
    "android/view/Menu.java": """
        package android.view;
        public interface Menu {}
    """,
    "android/view/MenuInflater.java": """
        package android.view;
        public class MenuInflater { public void inflate(int id, Menu menu) {} }
    """,
    "android/widget/TextView.java": """
        package android.widget;
        import android.view.View;
        public class TextView extends View {
            private String text = "";
            public void setText(String value) { text = value; }
            public CharSequence getText() { return text; }
        }
    """,
    "android/widget/EditText.java": """
        package android.widget;
        public class EditText extends TextView {}
    """,
    "com/example/gpssms/PermissionCompat.java": """
        package com.example.gpssms;
        import android.app.Activity;
        import android.content.Context;
        final class PermissionCompat {
            static boolean hasPermission(Context c, String p) { return true; }
            static void requestPermissions(Activity a, String[] p, int code) {}
        }
    """,
    "com/example/gpssms/NmeaListenerCompat.java": """
        package com.example.gpssms;
        import android.location.LocationManager;
        final class NmeaListenerCompat {
            interface Callback { void onNmeaMessage(String nmea, long timestamp); }
            static NmeaListenerCompat register(LocationManager m, Callback c) {
                return new NmeaListenerCompat();
            }
            boolean isRegistered() { return true; }
            void unregister() {}
        }
    """,
    "com/example/gpssms/R.java": """
        package com.example.gpssms;
        public final class R {
            public static final class layout { public static final int activity_main = 1; }
            public static final class menu { public static final int activity_main = 2; }
            public static final class id {
                public static final int phoneTextView = 1, smsTextView = 2,
                    periodTextView = 3, statusTextView = 4, latitudeTextView = 5,
                    longitudeTextView = 6, altitudeTextView = 7, speedTextView = 8,
                    bearingTextView = 9, nmeaTextView = 10, phoneEditText = 11,
                    smsEditText = 12, periodEditText = 13;
            }
        }
    """,
    "com/example/gpssms/SmsBatteryFailureTest.java": """
        package com.example.gpssms;
        import android.content.Intent;
        import android.content.IntentFilter;
        import android.os.Build;
        import android.telephony.SmsManager;
        import android.widget.EditText;
        import android.widget.TextView;
        import java.util.Timer;
        import java.util.concurrent.TimeUnit;

        public class SmsBatteryFailureTest {
            static class FailingActivity extends MainActivity {
                int broadcastAttempts, fallbackAttempts;
                public Intent registerReceiver(Object receiver, IntentFilter filter) {
                    broadcastAttempts++;
                    throw new SecurityException("broadcast denied");
                }
                public Object getSystemService(String service) {
                    fallbackAttempts++;
                    throw new SecurityException("battery service denied");
                }
            }
            static EditText input(String value) {
                EditText view = new EditText();
                view.setText(value);
                return view;
            }
            public static void main(String[] args) throws Exception {
                Build.VERSION.SDK_INT = 35;
                FailingActivity activity = new FailingActivity();
                activity.phoneTextView = new TextView();
                activity.smsTextView = new TextView();
                activity.periodTextView = new TextView();
                activity.statusTextView = new TextView();
                activity.setView(R.id.phoneEditText, input("5554"));
                activity.setView(R.id.smsEditText, input("Position"));
                activity.setView(R.id.periodEditText, input("1"));
                activity.latitude = 48.0;
                activity.longitude = -4.0;
                activity.altitude = 12.0;
                activity.speed = 3.0;
                activity.bearing = 5.0;
                activity.updateTimer = new Timer();
                try {
                    activity.updateSMS(null);
                    if (!SmsManager.sent.await(6, TimeUnit.SECONDS)) {
                        throw new AssertionError("periodic SMS calls stopped: "
                                + SmsManager.messages.size());
                    }
                    synchronized (SmsManager.messages) {
                        for (String message : SmsManager.messages) {
                            if (!message.matches("5554\\\\|Position\\\\nLAT:48\\\\.0\\\\nLON:-4\\\\.0"
                                    + "\\\\nALT:12\\\\.0\\\\nSOG:3\\\\.0\\\\nCOG:5\\\\.0"
                                    + "\\\\nDATE:[0-9]{4}-[0-9]{2}-[0-9]{2} "
                                    + "[0-9]{2}:[0-9]{2}:[0-9]{2}\\\\nBAT:-1%")) {
                                throw new AssertionError("unexpected SMS: " + message);
                            }
                        }
                    }
                    if (activity.broadcastAttempts < 3 || activity.fallbackAttempts < 3) {
                        throw new AssertionError("battery failures not exercised repeatedly");
                    }
                    System.out.println("PASS: repeated SMS calls and format with both battery sources failing");
                } finally {
                    activity.updateTimer.cancel();
                }
            }
        }
    """,
}


def main():
    with tempfile.TemporaryDirectory() as directory:
        root = pathlib.Path(directory)
        sources = dict(STUBS)
        sources.update(ANDROID_STUBS)
        sources["android/content/Context.java"] = sources["android/content/Context.java"].replace(
            'public static final String BATTERY_SERVICE = "battery";',
            'public static final String BATTERY_SERVICE = "battery", '
            'POWER_SERVICE = "power", LOCATION_SERVICE = "location";')
        sources["android/content/Intent.java"] = sources["android/content/Intent.java"].replace(
            "public Intent(int level, int scale)",
            "public Intent(String action) {} public Intent(int level, int scale)")
        paths = []
        for name, source in sources.items():
            path = root / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_text(source)
            paths.append(str(path))
        paths.extend(str(ROOT / "src/com/example/gpssms" / name)
                     for name in ("BatteryLevel.java", "MainActivity.java"))
        subprocess.run(["javac", "-d", str(root), *paths], check=True)
        subprocess.run(["java", "-cp", str(root),
                        "com.example.gpssms.SmsBatteryFailureTest"], check=True, timeout=15)


if __name__ == "__main__":
    main()
