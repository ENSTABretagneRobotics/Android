# GPSSMS

GPSSMS sends repeated SMS messages containing the current GPS coordinates,
altitude, speed, bearing, local timestamp and battery level. The original
message prefix, labels, units, coordinate convention and scheduling behavior
are preserved. The first message is sent immediately after a valid
destination, text and period are configured; subsequent messages use the
configured interval in seconds. Before the first GPS fix, the original zero
coordinate and measurement values are retained.

## Install and use

Download the `GPSSMS-release-apk` artifact from a successful **GPSSMS APK**
workflow run, extract the APK, then open it with the phone's file manager.
Android may ask you to allow that file manager or browser to install APKs.
No store, account, root access, Internet connection or permanently enabled
USB debugging is required. The standalone APK declares Android 4.1 (API 16)
as its minimum and targets SDK 30; the oldest API is a compatibility target,
not a claim of device testing.

On Android 6 and later, grant precise location and SMS permissions when
prompted. Android 4.1–5.1 grants them at installation. If GPS is off, enable
it in Android's location settings. Enter the destination number, SMS prefix
and period, then tap **Update**. A later launch needs no additional setup
while permissions remain granted. Automatic SMS sends still require
cellular service and may incur carrier charges; avoid entering a real number
in test environments.

The message retains this format:

```text
<configured text>
LAT:<latitude degrees>
LON:<longitude degrees>
ALT:<altitude meters>
SOG:<speed meters/second>
COG:<bearing degrees>
DATE:<local time formatted yyyy-MM-dd HH:mm:ss>
BAT:<battery percentage>%
```

GPSSMS stays an Activity and retains its screen-dim and partial wake locks,
GPS/NMEA listeners, immediate first send, periodic timer and existing UI.
Leave it in the foreground for long sessions, including when the screen is
off. Background operation with another app in front is not guaranteed.
Stopping or force-stopping GPSSMS ends sending; it does not automatically
restart.

## Build and signing

Install JDK 17 and Android SDK platform 35 and build tools 35.0.0, accept
their licenses, set `ANDROID_HOME`, then run:

```sh
cd GPSSMS
./gradlew --no-daemon assembleRelease
```

The APK is `build/outputs/apk/release/GPSSMS-release.apk`. Gradle 8.9 and
Android Gradle Plugin 8.7.3 are pinned; compile SDK is 35, minimum SDK is 16,
and target SDK is 30. The release build is signed automatically with the
machine's Android debug key and is not debuggable. Builds from different
machines or GitHub Actions runners normally have different signing keys, so
they cannot update each other's installations. Uninstall a differently
signed prior build before installing; back up any important data first.

The checked-in [`bin/GPSSMS.apk`](bin/GPSSMS.apk) is the release artifact
from [workflow run 52175680414](https://github.com/ENSTABretagneRobotics/Android/actions/runs/52175680414).
Its SHA-256 is
`e65461d73af7fff330531fcd4939aec2021bae76b449c487e5060f730a72a344`;
APK Signature Schemes v1 and v2 verify with minimum SDK 16. The **GPSSMS
APK** GitHub Actions workflow continues to upload a downloadable APK artifact.

## Verification and limitations

The workflow tests installation and runtime permission prompts on an Android
15 emulator, simulated GPS before and after a fix, screen-off operation with
GPSSMS left in the foreground, and restart without new permission setup.
Automated tests do not configure a destination or send SMS. API 16 support
uses install-time permissions and the legacy NMEA listener, but has not been
tested on an API 16 emulator or physical Android 4.1.2 device.
NMEA uses `GpsStatus.NmeaListener` below API 24 and
`OnNmeaMessageListener` from API 24 onward.

Physical-device GPS reception, SMS submission and delivery through a carrier,
multi-hour operation, manufacturer-specific battery policies and older
Android versions have not been verified by the emulator test.
