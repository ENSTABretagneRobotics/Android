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

Usage : 
_ ASLogger starts recording on a fresh launch after permissions are granted. Use Start and Stop to control recording; recording continues in a foreground service when the activity is recreated or the screen is off. Tap its notification to stop. Android or device power management can still interrupt recording.
_ Some apps such as GPSSMS and others might require to disable auto screen rotation, stay on the foreground and leave the screen on to work properly.

Installation :
_ From the smartphone, go to https://github.com/ENSTABretagneRobotics/Android/branches/all, choose an Android version close to the one you have, and launch the .apk file (in the bin folder of each project of this webpage). 
_ If you do not have Internet on the smartphone, connect it on a USB port of your computer, copy the .apk downloaded from your computer on the smartphone (e.g. in the Downloads folder of your smartphone), and from the smartphone launch the .apk file.
_ You might need to uninstall manually any previous versions of the apps.
_ You might need for each app installation to disable "Play Protect", ensure "Unknown Sources"/"Install unknown apps" is disabled for the "Files" app, launch the .apk from it, let the installation process ask to enable "Unknown Sources"/"Install unknown apps", wait for the installation to succeed, then disable back "Unknown Sources"/"Install unknown apps" for Files app, and enable back "Play Protect"...

Developer build information :
_ Install JDK 17 and Android SDK platform 35/build tools 35.0.0, set ANDROID_HOME, then run ./gradlew --no-daemon assembleRelease in an application directory. Gradle 8.9 and Android Gradle Plugin 8.7.3 are used.
