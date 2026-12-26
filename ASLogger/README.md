# ASLogger Android compatibility

## Build and installation

The project uses JDK 17, Android SDK platform 34 and build tools 34.0.0.
Set `ANDROID_HOME` and run `bash build-apk.sh` from this directory. The APK is
`build/outputs/apk/debug/ASLogger-debug.apk`. The checked-in build produced
`bin/ASLogger-debug.apk`, SHA-256
`8f9f4db9e2e0e67ae8b03efcfdd85788c1be965a5aac2e78e4961a6d3c375a35`.
The GitHub Actions workflow uploads the APK as
`ASLogger-debug-apk` immediately after building it. A maintainer may need to
approve a workflow run on the pull request before it starts.

The debug APK is automatically signed with the builder's Android debug key
and is **debuggable**. Debug keys differ between machines and are newly
generated on clean GitHub-hosted runners: an APK from a different build may
not update an installed copy. Android will also reject an update if its key
differs from the original APK's key. Back up the log files and uninstall the
old application before installing a differently signed APK. This build is
intended for direct installation, not Google Play.

Transfer the APK to the phone and open it with a file manager. Android may
ask you to allow that file manager to install unknown apps; disable that
allowance again afterwards if desired. Internet access, a developer account,
root, and USB debugging are not required.

On first launch, grant precise location and, on Android 11 or later, enable
the requested **all files access** in Android settings. This broad access
preserves appending to existing files in the public Downloads directory
without a file picker, including files created by older installations.
On Android 7 through 10, grant the storage permission instead. Enable GPS
when prompted. If access is denied, reopen the application after granting
it in settings.

## Recording and limitations

Recording begins after permissions are granted. The app appends the original
header and semicolon-separated measurements to `Downloads/log.txt` and
NMEA messages, when delivered by Android, to `Downloads/nmea.txt`. The
files can be copied over USB using ordinary file transfer. Sensor rows
contain the most recently received values of the other sensors; their
timestamps and sampling are asynchronous. NMEA availability and individual
sensors depend on the phone and GPS reception. As in the original app,
the NMEA file is created only when the first NMEA message arrives.

The migration retains the Activity and its screen-dim and partial wake locks,
not a foreground service. Android 9 and later restrict background sensor
events; Android can also throttle background location, destroy the Activity,
or restrict long recordings, particularly after switching apps or turning
the screen off. The wake locks consume power.
Keep ASLogger visible for best results; uninterrupted multi-hour or
screen-off recording is **not guaranteed**. Use Android's app settings to
force-stop it when finished; it does not register to start after reboot.

## Compatibility status

The configured minimum SDK is 24 (Android 7), target SDK is 30 (Android 11),
and compile SDK is 34. Target 30 is used to preserve direct file access
and the existing Activity architecture while avoiding the install block
for older target SDKs on current Android. It is not a Google Play target.
The historical 4.1.2 devices are below the configured minimum.

The standalone APK built successfully with Android SDK 34/build-tools 34.0.0,
JDK 17 and APK signing scheme v1-v3. It is signed with an automatically
generated debug keystore. No installation, emulator or physical-device
acquisition test has yet completed in this environment. Permission handling,
file contents, GPS/NMEA, sensors, append behavior, background behavior,
and multi-hour recording remain unverified. The local Gradle build cannot
resolve the Android Gradle Plugin because Google's Maven host is unreachable;
the GitHub Actions runs are awaiting maintainer approval.
