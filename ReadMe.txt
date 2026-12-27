Description :
_ ASLogger : Enable to use a smartphone as a GPS tracker and AHRS. It records the GPS position, angles, speed, accelerations of the smartphone in Downloads/log.txt. This file can be imported in e.g. Microsoft Excel or in MATLAB and Google Earth using the tools provided in http://www.ensta-bretagne.fr/lebars/ASLogger_processing.zip. The GPS raw data are also recorded in Downloads/nmea.txt.
_ HelloIOIO : Modified version of the official IOIO sample to control 3 servomotors through the IOIO board connected to the smartphone.
_ BuggyTriangle : A buggy equipped with a smartphone and a IOIO board makes autonomously a triangle defined by 3 GPS points (to modify in the source code).
_ CamSvcSrv : Enable to use a smartphone as an IP camera. Transfer smartphone camera images by Wi-Fi. You can use e.g. VLC (if MJPEG is selected in RemoteWebcamMultiSrv.txt) or RemoteWebcamCli to view in realtime the video on another computer of your Wi-Fi network. The configuration file should be put in Downloads/RemoteWebcamMultiSrv.txt on the smartphone (change the encoding and line endings to Linux standards). If your smartphone has several cameras, you might need to change the camera id in the configuration file. Check also the IP settings, disable firewall and antivirus if needed. See https://github.com/ENSTABretagneRobotics/RemoteWebcam for the Windows/Linux computer version. You might need to launch and kill the app 2-3 times before it works... Might not work on some smartphones or versions of Android due to OpenCV incompatibilities. Tested on a Samsung Galaxy S3 Mini with Android 4.1.2.
_ GPSSvcSrv : Enable to use a smartphone as an IP GPS on TCP port 4001. Use e.g. telnet to display raw data.
_ AHRSSvcSrv : Enable to use a smartphone as an IP Razor AHRS on TCP port 4007. Use e.g. telnet to display raw data.
_ IOIOSvcSrv : Enable to use a smartphone with a IOIO board as an IP SSC-32 on TCP port 4004. Use e.g. telnet to send SSC-32 commands (e.g. #0P1500).
_ GPSSMS : Send repeatedly SMS with GPS info. Using SMS Backup & Restore (see http://android.riteshsahu.com/) to export the SMS in sms.xml and GPSSMS2KML (see File_conversions), you can export the trajectory to a KML file to display it in Google Earth.

Some similar applications are also partially available for the HTC HD2 (Windows Mobile 6.5), see http://www.ensta-bretagne.fr/lebars/WindowsMobile65.zip .

Installation :
_ From the smartphone, go to https://github.com/ENSTABretagneRobotics/Android/branches/all, choose a branch and launch the .apk file (in the bin folder of each project). Historical releases and branches remain available.
_ If you do not have Internet on the smartphone, connect it on a USB port of your computer, copy the .apk downloaded from your computer on the smartphone (e.g. in the Downloads folder of your smartphone), and from the smartphone launch the .apk file.
_ The ASLogger, GPSSMS, GPSSvcSrv and AHRSSvcSrv APKs declare API 7 as their minimum and target API 30. API 7 and API 8 are source-level compatibility targets; they do not imply that these devices have been tested. Android 4.1/API 16 and modern Android behavior should be tested separately.
_ Grant location permissions when requested. Android 4.1/API 16 and older receive install-time permissions. Android 6/API 23 and newer receive runtime location/SMS permissions.
_ ASLogger also needs storage permission on Android 6-10 and all-files access on Android 11 and newer. Android 10 and 11 storage compatibility is preserved; API 7 uses install-time external-storage permissions.

ASLogger :
_ Records GPS, NMEA and device orientation/accelerometer/gyroscope data in Downloads/log.txt and Downloads/nmea.txt. The original columns, units, timestamps and append behavior are preserved. nmea.txt is created lazily on the first NMEA sentence and deleted files are recreated.
_ Leave the app in the foreground with the screen off for recording. Device power management can interrupt long sessions.

GPSSMS :
_ Sends repeated SMS after a destination, prefix and period are configured. The message format remains LAT/LON/ALT/SOG/COG/DATE/BAT. Automatic SMS can incur carrier charges. Automated tests do not send real SMS.
_ On Android 2.1/API 7 and Android 2.2/API 8, battery level uses the historical sticky battery broadcast. GPS and NMEA use the legacy GpsStatus listener.

GPSSvcSrv :
_ Runs the existing foreground GPS service and serves raw NMEA on TCP port 4001 to one client at a time. Connect from a client on the same LAN.

AHRSSvcSrv :
_ Runs the existing foreground AHRS service and serves original Razor-compatible #YPR=yaw,pitch,roll lines on TCP port 4007 to one client at a time. Connect from a client on the same LAN.

Build and signing :
_ Install JDK 17 and Android SDK platform 35/build tools 35.0.0, set ANDROID_HOME, then run ./gradlew --no-daemon assembleRelease in each application directory.
_ The build toolchain uses Gradle 8.9 and Android Gradle Plugin 8.7.3. The standalone release APKs are automatically signed with the Android debug key and are not debuggable. Releases signed with a different key cannot update an existing installation; uninstall the differently signed app before installation and preserve any required data.
_ The branch APKs are in ASLogger/bin/ASLogger.apk, GPSSMS/bin/GPSSMS.apk, GPSSvcSrv/bin/GPSSvcSrv.apk and AHRSSvcSrv/bin/AHRSSvcSrv.apk.
_ GitHub Actions builds all four applications in one matrix, including lint and APK manifest/signature/checksum checks. Android 15 emulator smoke tests remain application-specific.
