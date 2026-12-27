# AHRSSvcSrv

AHRSSvcSrv serves the original Razor-compatible `#YPR=yaw,pitch,roll` lines
to one TCP client at a time on port 4007. It listens on all interfaces.
The existing Android orientation sensor, angle conversions, formatting,
50 ms sending interval, slide control and notification stop action are
retained. A device without the original orientation sensor may not provide
orientation data. Values are degrees with two decimal places and CRLF line
endings: yaw is Android azimuth wrapped to [-180, 180), pitch is negative
Android pitch, and roll is negative Android roll. These original
approximations are not a full coordinate-system transformation, and the
lines do not contain timestamps.

## Install and use

Download and extract `AHRSSvcSrv-release-apk` from a successful **GPS and
AHRS server APKs** workflow run. Copy the APK to the phone and open it with
a file manager. Android may ask permission for that file manager to install
APKs. No store, online account, Internet access, root, or permanently
enabled USB debugging is needed on the phone.

No runtime permission is requested. The app uses Internet permission for
local TCP, foreground-service permission and wake-lock permission. Connect
a client to the phone's LAN address and port 4007. The phone and client
must be able to reach each other on the local network; Internet access is
not required.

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
cd AHRSSvcSrv
./gradlew --no-daemon assembleRelease
```

The output is `build/outputs/apk/release/AHRSSvcSrv-release.apk`. Gradle
8.9, Android Gradle Plugin 8.7.3, compile SDK 35, min SDK 16 and target SDK
30 match the reference migrations. The non-debuggable APK is automatically
signed with the build machine's Android debug key. Different machines or
Actions runners normally use different keys: uninstall a differently
signed version before installing, backing up any important data first.

The checked-in [`bin/AHRSSvcSrv.apk`](bin/AHRSSvcSrv.apk) is the release
artifact from [workflow run 52175680467](https://github.com/ENSTABretagneRobotics/Android/actions/runs/52175680467).
Its SHA-256 is
`6594c2c6c65196e51fc55b88e3b5f3e3238bee0f7b6d56e90cd5a4f44eee84c9`;
APK Signature Schemes v1 and v2 verify with minimum SDK 16. The workflow
continues to upload downloadable APK artifacts before running its emulator job.
Android 15 emulator coverage includes AHRS output formatting and service
stop/restart. API 16 uses the legacy notification builder and existing
orientation sensor without requiring a gyroscope; API 16 installation and
operation have not been verified. Physical sensor behavior, actual
Wi-Fi and multi-hour operation require device testing; emulator port
forwarding is not a Wi-Fi connectivity test. Android 17 local network access
is [implicitly granted](https://developer.android.com/privacy-and-security/local-network-permission)
to apps targeting SDK 36 or lower with Internet permission; Android 17
itself has not been tested here.
