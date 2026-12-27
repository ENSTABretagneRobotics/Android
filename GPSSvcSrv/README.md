# GPSSvcSrv

GPSSvcSrv serves the GPS receiver's original NMEA sentences to one TCP
client at a time on port 4001. It listens on all interfaces. It forwards
new sentences as received; it does not invent a position before a fix.
Units, coordinates and timestamps remain those of the receiver's NMEA
sentences.
The existing slide control and notification stop action start and stop the
service.

## Install and use

Download and extract `GPSSvcSrv-release-apk` from a successful **GPS and
AHRS server APKs** workflow run. Copy the APK to the phone and open it with
a file manager. Android may ask permission for that file manager to install
APKs. No store, online account, Internet access, root, or permanently
enabled USB debugging is needed on the phone.

On first launch grant precise location and enable Android location/GPS.
The app also uses Internet permission for local TCP, foreground-service
permission and wake-lock permission. On later launches the location prompt
is not repeated while permission remains granted. Connect a client to the
phone's LAN address and port 4001. The phone and client must be able to
reach each other on the local network; Internet access is not required.

The existing foreground service and partial and screen-dim wake locks are
retained for long-running operation. Android device power management can
still restrict operation. Explicit stop or force-stop does not automatically
restart the service. On stop, the service closes the listening and client
sockets and releases its listeners and wake locks without waiting on the UI
thread. A requested restart waits for the previous network worker to exit.

## Build and signing

Use JDK 17, Android SDK platform 35 and build tools 35.0.0, accept the
licenses, set `ANDROID_HOME`, then run:

```sh
cd GPSSvcSrv
./gradlew --no-daemon assembleRelease
```

The output is `build/outputs/apk/release/GPSSvcSrv-release.apk`. Gradle 8.9,
Android Gradle Plugin 8.7.3, compile SDK 35, min SDK 16 and target SDK 30
match the reference migrations. The non-debuggable APK is automatically
signed with the build machine's Android debug key. Different machines or
Actions runners normally use different keys: uninstall a differently
signed version before installing, backing up any important data first.

The checked-in [`bin/GPSSvcSrv.apk`](bin/GPSSvcSrv.apk) is the release
artifact from [workflow run 52175680467](https://github.com/ENSTABretagneRobotics/Android/actions/runs/52175680467).
Its SHA-256 is
`623da00e3a0a9ccdf4bec79f7b5ddddb63a770ba3405e761d03f36152ced8ff5`;
APK Signature Schemes v1 and v2 verify with minimum SDK 16. The workflow
continues to upload downloadable APK artifacts before running its emulator job.
The Android 15 emulator verifies GPS service startup, NMEA delivery, TCP
formatting and stop/restart behavior. The service retains a legacy NMEA
listener and API 16-compatible notification and permission handling, but API 16
installation and operation have not been verified. NMEA uses
`GpsStatus.NmeaListener` below API 24 and `OnNmeaMessageListener` from API 24
onward. Physical GPS, actual Wi-Fi and
multi-hour operation require device testing; emulator port forwarding is
not a Wi-Fi connectivity test. Android 17 local network access is
[implicitly granted](https://developer.android.com/privacy-and-security/local-network-permission)
to apps targeting SDK 36 or lower with Internet permission; Android 17
itself has not been tested here.
