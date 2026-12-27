Description :
_ ASLogger : Records a smartphone's GPS position, angles, speed and accelerations in Downloads/log.txt. The file can be imported into Microsoft Excel or MATLAB and displayed in Google Earth with https://www.ensta-bretagne.fr/lebars/ASLogger_processing.zip. Raw GPS data are also saved in Downloads/nmea.txt.
_ HelloIOIO : Modified version of the official IOIO sample to control 3 servomotors through an IOIO board connected to the smartphone.
_ BuggyTriangle : A buggy equipped with a smartphone and an IOIO board autonomously follows a triangle defined by 3 GPS points (to modify in the source code).
_ CamSvcSrv : Transfers smartphone camera images by Wi-Fi for viewing with VLC (select MJPEG in RemoteWebcamMultiSrv.txt) or RemoteWebcamCli. Put RemoteWebcamMultiSrv.txt in Downloads on the smartphone, using Linux text encoding and line endings. If the smartphone has several cameras, change the camera id in the configuration file. Check the IP settings and disable firewall and antivirus if needed. The Windows/Linux computer version is at https://github.com/ENSTABretagneRobotics/RemoteWebcam. CamSvcSrv may need to be launched and stopped more than once and may not work on some devices or Android versions due to OpenCV incompatibilities. Tested on a Samsung Galaxy S3 Mini with Android 4.1.2.
_ GPSSvcSrv : Uses a smartphone as a network GPS receiver on TCP port 4001. A client such as telnet can display the raw GPS data.
_ AHRSSvcSrv : Uses a smartphone as a network Razor AHRS on TCP port 4007. A client such as telnet can display the raw data.
_ IOIOSvcSrv : Uses a smartphone with an IOIO board as an IP SSC-32 on TCP port 4004. A client such as telnet can send SSC-32 commands (e.g. #0P1500).
_ GPSSMS : Repeatedly sends SMS messages with GPS information. Export messages with SMS Backup & Restore (http://android.riteshsahu.com/), then use GPSSMS2KML (see File_conversions) to create a KML trajectory for Google Earth.

Some similar applications are also partially available for the HTC HD2 (Windows Mobile 6.5): http://www.ensta-bretagne.fr/lebars/WindowsMobile65.zip .

Installation and downloads :
_ On the smartphone, open https://github.com/ENSTABretagneRobotics/Android/branches/all, choose the current dev branch for the latest applications or a historical branch for an older release, then open the .apk file in the application's bin folder.
_ If the smartphone has no Internet connection, download the APK on a computer, copy it to the smartphone (e.g. into Downloads) over USB, then open it on the smartphone.
_ Android may ask permission to install apps from the file manager or browser. Allow the installation and grant requested application permissions. Enable GPS/location when using GPS features.

Updating existing installations :
_ An APK signed with a different key cannot update the installed application. Back up important files or settings, uninstall that application, then install the new APK. Uninstalling ASLogger does not remove log.txt or nmea.txt from Downloads.
_ Automatically built APKs may use a different signing key from a previous build. Keep the APK and signing key used for a release if you need to install it again as an update.

Essential usage and compatibility :
_ ASLogger records while it is open. Leave it in the foreground, including when the screen is off, for long recordings. The log file is appended to; nmea.txt is created when GPS NMEA data first arrives. Both files are recreated if deleted while recording.
_ GPSSMS requires a destination phone number, message prefix and sending interval. Automatic SMS messages may incur carrier charges. Do not configure a real destination during testing.
_ GPSSvcSrv and AHRSSvcSrv continue running as foreground services. Connect a client on the phone's local network to port 4001 for GPS data or port 4007 for AHRS data. Internet access is not required, but the phone and client must be able to reach each other.
_ The current APKs were smoke-tested on Android 15. Android 4.1.2 and Android 2.2/2.1 devices have not been tested; older-version compatibility is not guaranteed solely by the APK's declared minimum. Historical releases and branches remain available.

Developer build information :
_ Install JDK 17 and Android SDK platform 35/build tools 35.0.0, set ANDROID_HOME, then run ./gradlew --no-daemon assembleRelease in an application directory. Gradle 8.9 and Android Gradle Plugin 8.7.3 are used.
_ The four current APKs are in ASLogger/bin/ASLogger.apk, GPSSMS/bin/GPSSMS.apk, GPSSvcSrv/bin/GPSSvcSrv.apk and AHRSSvcSrv/bin/AHRSSvcSrv.apk. GitHub Actions builds, signs and publishes downloadable artifacts and runs Android 15 smoke tests.
