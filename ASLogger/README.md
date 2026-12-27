# ASLogger

ASLogger records GPS, NMEA and the device's orientation, gyroscope and
accelerometer measurements without an Internet connection.

## Install and use

Download [`bin/ASLogger.apk`](bin/ASLogger.apk) from this branch to the phone
and open it with a file manager. Android may ask you to allow that file
manager or browser to install this APK; no account, store, root access or USB
debugging is needed. The APK is non-debuggable and supports Android 7.0
(API 24) and later; actual device compatibility is not guaranteed.

Open ASLogger, grant precise location access, and enable GPS if prompted. On
Android 11 and later, follow the prompt to allow **all files access**. This
broad permission is needed to append to the existing public Downloads files
using their original paths, including files created by another installation.
On Android 7–10, grant the storage permission instead. Once permissions are
granted, later launches need no setup unless permissions have been revoked.

Recording starts automatically. `Download/log.txt` and `Download/nmea.txt`
are append-only and can be retrieved with the phone's file manager or normal
USB file transfer. The log header is appended when recording starts.
NMEA is created only when the device delivers an NMEA sentence. A location
fix and individual sensors depend on the device and environment; unavailable
sensors are reported in Android's log. Each measurement event writes a row
containing the latest values of the other measurements, so repeated or initial
zero values are expected. The original columns, units, timestamps and NMEA
format are unchanged. If a file is deleted while the app runs, the next
corresponding measurement or NMEA message recreates it.

Leave ASLogger in the foreground when recording, including when switching off
the screen. Its original screen and partial wake locks are retained. Recording
while another application is in the foreground is not guaranteed. Force-stop
ASLogger in Android's app settings to end recording. Device battery management,
GPS availability, free storage and manufacturer restrictions can still
interrupt long sessions. Check the files before relying on an unattended
recording. Write failures are reported in a toast and Android's log.

## Signing and updates

The checked-in APK is a non-debuggable release build signed with an
automatically generated development key, not the historical release key.
It cannot update an installation signed with another key: back up the log
files and uninstall the old app before installing it. A new build made on a
different machine or GitHub Actions runner normally has a different generated
key and likewise cannot update an existing installation. Keep your own
`~/.android/debug.keystore` securely if you need compatible local updates; do
not commit or publish it. The checked-in APK's signing certificate SHA-256 is
`e3086a30ccf5194a4829be77865de6724b8b421f39830ac4a9c49921d6cdf28f`.

## Build

Install JDK 17 and Android SDK platform 35 and build tools 35.0.0, accept their
licenses, set `ANDROID_HOME`, then run:

```sh
cd ASLogger
./gradlew --no-daemon assembleRelease
```

The APK is `build/outputs/apk/release/ASLogger-release.apk`. Gradle 8.9 and
Android Gradle Plugin 8.7.3 are pinned; the release build uses the local
automatically generated Android debug signing key but is not debuggable.
`minSdk` is 24, `targetSdk` is 30 and `compileSdk` is 35. The target retains
the least disruptive modern storage behavior; this is not a Google Play
publishing configuration. Only lint's Google Play target-SDK requirement is
disabled for this standalone application.

The `ASLogger APK` GitHub Actions workflow builds and uploads the APK before
running its separate Android 15 emulator job. Artifacts are available from the
workflow run while GitHub retains them. Repository Actions policies may
require an authorized maintainer to approve a run.

## Compatibility and validation

The checked-in APK is the Gradle release artifact tested in
[run 52012094251](https://github.com/ENSTABretagneRobotics/Android/actions/runs/52012094251).
Its SHA-256 is
`f78909fec5470fa7656ee61f64b00fcdd8d0f5e3bc06ac34a505e48568ba842c`;
it uses APK Signature Scheme v2 and is not debuggable.

On an Android 15 emulator the APK installed normally, requested permissions,
recorded offline simulated GPS, NMEA, orientation, gyroscope and accelerometer
values, continued recording with the screen off and ASLogger in the foreground,
recreated both files after deletion, stopped after force-stop, and appended
after restart. This was a short smoke test, not a multi-hour endurance test.
This build has not been tested on physical devices, other Android versions, or
the historical Android 4.1.2 devices. Android 4.1.2 is below the minimum SDK.
