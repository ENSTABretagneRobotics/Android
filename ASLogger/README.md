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
USB file transfer. The log header is appended when a recording service starts.
NMEA is created only when the device delivers an NMEA sentence. A location
fix and individual sensors depend on the device and environment; unavailable
sensors are reported in Android's log. Each measurement event writes a row
containing the latest values of the other measurements, so repeated or initial
zero values are expected. The original columns, units, timestamps and NMEA
format are unchanged.

A foreground service and partial wake lock keep recording when the activity
is not visible. The system shows an ongoing recording notification. Force-stop
ASLogger in Android's app settings, or stop it through the system's active
apps interface, to end recording; the service is not automatically restarted
after a stop. Device battery management, GPS availability, free storage and
manufacturer restrictions can still interrupt long sessions. Check the files
before relying on an unattended recording. Write failures are reported in the
recording notification, a toast and Android's log.

## Signing and updates

The checked-in APK is a non-debuggable release build signed with an
automatically generated development key, not the historical release key.
It cannot update an installation signed with another key: back up the log
files and uninstall the old app before installing it. A new build made on a
different machine or GitHub Actions runner normally has a different generated
key and likewise cannot update an existing installation. Keep your own
`~/.android/debug.keystore` securely if you need compatible local updates; do
not commit or publish it. The checked-in APK's signing certificate SHA-256 is
`2d9856fd585d796228bf7ae83636271cbe24ae0ff080e2267ef66badbe100718`.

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
the least disruptive modern storage and foreground-service behavior; this is
not a Google Play publishing configuration.

The `ASLogger APK` GitHub Actions workflow builds and uploads the APK before
running its separate Android 17 emulator job. Artifacts are available from the
workflow run while GitHub retains them. Repository Actions policies may
require an authorized maintainer to approve a run.

The checked-in APK was compiled separately against Android 35 using the
Android 37 prebuilt `aapt2`/D8 tools (37.0.0-2) and a generated development
key, with JDK 17.0.21.1 and apksigner 0.9. The platform jar came from the
[Sable Android platforms mirror](https://github.com/Sable/android-platforms)
and the build tools from the [sdk-build-tools mirror](https://github.com/ag-sdc-ci/prebuilts_host_sdk-build-tools)
at commit `399b0d3d0019f04d8b70b81b9a2298fec1b2c456`, rather than a local
official SDK installation. The APK SHA-256 is
`e7ff89d951b698ae23d7a9e538ddbc76a1c60f804db763ac181bf84d15641a6f`.
The GitHub Actions build is the Gradle path and uses its own key.

## Compatibility and validation

The source compiles against Android 35, and the checked-in APK's signature,
SDK levels and non-debuggable manifest have been inspected. The Gradle build
and installation have not yet been verified. The workflow includes an Android
17 emulator smoke test for installation, permissions, offline GPS and
accelerometer input, background and screen-off recording, force-stop and
append on restart; NMEA, gyroscope and orientation are checked when the
emulator delivers them. The current runs require repository approval before
they can execute; approve the workflow run in GitHub Actions and check its
results. Earlier hosted runs failed during SDK setup and the workflow has
since been corrected. Physical-device operation, multi-hour recording, Android
7–17 and the historical Android 4.1.2 devices have not been verified.
Android 4.1.2 is below this build's minimum SDK.
