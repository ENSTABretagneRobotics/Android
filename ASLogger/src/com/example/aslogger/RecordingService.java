package com.example.aslogger;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import android.Manifest;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;

public class RecordingService extends Service {
	static final String START = "com.example.aslogger.START";
	static final String STOP = "com.example.aslogger.STOP";
	private static final String TAG = "ASLogger";
	private static final String HEADER = "systemNanoTime (in ns);utcMilliTime (in ms);latitude (in deg);longitude (in deg);altitude (in m);speed (in m/s);bearing (in deg);azimuth (in deg);pitch (in deg);roll (in deg);gyrx (in rad/s);gyry (in rad/s);gyrz (in rad/s);accx (in m/s2);accy (in m/s2);accz (in m/s2);";

	static final class Snapshot {
		final boolean recording;
		final String status;
		final List<String> values;

		Snapshot(boolean recording, String status, String... values) {
			this.recording = recording;
			this.status = status;
			this.values = Collections.unmodifiableList(Arrays.asList(values.clone()));
		}
	}

	final class LocalBinder extends Binder {
		Snapshot snapshot() {
			return RecordingService.this.snapshot();
		}
	}

	private final IBinder binder = new LocalBinder();
	private boolean recording;
	private String status = "Stopped";
	private String issues = "";
	private String writeError;
	private PowerManager.WakeLock wakeLock;
	private LocationManager locationManager;
	private LocationListener locationListener;
	private boolean locationRegistered;
	private NmeaListenerCompat nmeaListener;
	private SensorManager sensorManager;
	private SensorEventListener orientationListener;
	private SensorEventListener gyroscopeListener;
	private SensorEventListener accelerometerListener;
	private long systemNanoTime, utcMilliTime;
	private double latitude, longitude, altitude, speed, bearing;
	private double azimuth, pitch, roll, gyrx, gyry, gyrz, accx, accy, accz;
	private String nmea = "";

	@Override public IBinder onBind(Intent intent) {
		return binder;
	}

	@Override public synchronized int onStartCommand(Intent intent, int flags, int startId) {
		if (intent == null || intent.getAction() == null) return START_NOT_STICKY;
		if (START.equals(intent.getAction())) {
			if (!recording) startRecording(startId);
		} else if (STOP.equals(intent.getAction())) {
			stopRecording();
			stopSelfResult(startId);
		}
		return START_NOT_STICKY;
	}

	private void startRecording(int startId) {
		status = "Starting";
		issues = "";
		writeError = null;
		PendingIntent stopIntent = PendingIntent.getService(this, 0,
				new Intent(this, RecordingService.class).setAction(STOP),
				ServiceNotificationCompat.stopIntentFlags());
		try {
			startForeground(1, ServiceNotificationCompat.create(this, stopIntent));
		} catch (SecurityException | IllegalStateException e) {
			Log.e(TAG, "Cannot start foreground recording", e);
			failStart("Cannot start foreground recording: " + e.getMessage(), startId);
			return;
		}
		if (!PermissionCompat.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
				|| (Build.VERSION.SDK_INT < 30 && !PermissionCompat.hasPermission(
						this, Manifest.permission.WRITE_EXTERNAL_STORAGE))
				|| (Build.VERSION.SDK_INT >= 30 && !AllFilesAccessCompat.isGranted(this))) {
			failStart("Location and storage permissions are required", startId);
			return;
		}
		PowerManager manager = (PowerManager) getSystemService(Context.POWER_SERVICE);
		wakeLock = manager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ASLogger:recording");
		wakeLock.acquire();
		systemNanoTime = 0;
		utcMilliTime = 0;
		latitude = longitude = altitude = speed = bearing = 0;
		azimuth = pitch = roll = gyrx = gyry = gyrz = accx = accy = accz = 0;
		nmea = "";
		if (!appendLine("log.txt", HEADER)) {
			failStart("Cannot write to Downloads: " + writeError, startId);
			return;
		}
		locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
		recording = true;
		try {
			nmeaListener = NmeaListenerCompat.register(locationManager, new NmeaListenerCompat.Callback() {
				@Override public void onNmeaMessage(String sentence, long timestamp) {
					synchronized (RecordingService.this) {
						if (!recording) return;
						nmea = sentence;
						appendLine("nmea.txt", sentence);
					}
				}
			});
			if (!nmeaListener.isRegistered()) addIssue("NMEA listener unavailable");
			locationListener = new LocationListener() {
				@Override public void onLocationChanged(Location location) {
					synchronized (RecordingService.this) {
						if (!recording) return;
						systemNanoTime = System.nanoTime();
						utcMilliTime = location.getTime();
						latitude = location.getLatitude();
						longitude = location.getLongitude();
						altitude = location.getAltitude();
						speed = location.getSpeed();
						bearing = location.getBearing();
						saveToFile();
					}
				}
				@Override public void onStatusChanged(String provider, int state, Bundle extras) {}
				@Override public void onProviderEnabled(String provider) {}
				@Override public void onProviderDisabled(String provider) {}
			};
			locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, locationListener);
			locationRegistered = true;
			orientationListener = sensorListener(Sensor.TYPE_ORIENTATION);
			gyroscopeListener = sensorListener(Sensor.TYPE_GYROSCOPE);
			accelerometerListener = sensorListener(Sensor.TYPE_ACCELEROMETER);
			registerSensor(orientationListener, Sensor.TYPE_ORIENTATION, "orientation");
			registerSensor(gyroscopeListener, Sensor.TYPE_GYROSCOPE, "gyroscope");
			registerSensor(accelerometerListener, Sensor.TYPE_ACCELEROMETER, "accelerometer");
			status = "Recording";
		} catch (SecurityException e) {
			Log.e(TAG, "Permission lost while starting acquisition", e);
			failStart("Cannot start acquisition: " + e.getMessage(), startId);
		} catch (IllegalArgumentException e) {
			Log.e(TAG, "Cannot start acquisition", e);
			failStart("Cannot start acquisition: " + e.getMessage(), startId);
		}
	}

	private SensorEventListener sensorListener(final int type) {
		return new SensorEventListener() {
			@Override public void onSensorChanged(SensorEvent event) {
				synchronized (RecordingService.this) {
					if (!recording) return;
					systemNanoTime = System.nanoTime();
					if (type == Sensor.TYPE_ORIENTATION) {
						azimuth = event.values[0]; pitch = event.values[1]; roll = event.values[2];
					} else if (type == Sensor.TYPE_GYROSCOPE) {
						gyrx = event.values[0]; gyry = event.values[1]; gyrz = event.values[2];
					} else {
						accx = event.values[0]; accy = event.values[1]; accz = event.values[2];
					}
					saveToFile();
				}
			}
			@Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
		};
	}

	private void registerSensor(SensorEventListener listener, int type, String name) {
		Sensor sensor = sensorManager.getDefaultSensor(type);
		if (sensor == null || !sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
			addIssue(name + " sensor unavailable");
		}
	}

	private void addIssue(String issue) {
		Log.w(TAG, issue);
		if (issues.length() != 0) issues += "; ";
		issues += issue;
	}

	private void failStart(String error, int startId) {
		stopRecording();
		status = "Error: " + error;
		stopSelfResult(startId);
	}

	private void stopRecording() {
		recording = false;
		if (sensorManager != null) {
			if (orientationListener != null) sensorManager.unregisterListener(orientationListener);
			if (gyroscopeListener != null) sensorManager.unregisterListener(gyroscopeListener);
			if (accelerometerListener != null) sensorManager.unregisterListener(accelerometerListener);
		}
		try {
			if (locationRegistered) locationManager.removeUpdates(locationListener);
		} catch (SecurityException e) {
			Log.w(TAG, "Unable to remove location listener", e);
		}
		try {
			if (nmeaListener != null) nmeaListener.unregister();
		} catch (SecurityException e) {
			Log.w(TAG, "Unable to remove NMEA listener", e);
		}
		locationRegistered = false;
		nmeaListener = null;
		locationListener = null;
		orientationListener = gyroscopeListener = accelerometerListener = null;
		sensorManager = null;
		locationManager = null;
		if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
		wakeLock = null;
		stopForeground(true);
		status = "Stopped";
	}

	@Override public synchronized void onDestroy() {
		stopRecording();
		super.onDestroy();
	}

	private synchronized Snapshot snapshot() {
		String detail = status;
		if (recording) {
			if (!PermissionCompat.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION))
				detail += " (location permission lost)";
			else if (locationManager != null && !locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
				detail += " (GPS disabled)";
			else if (utcMilliTime == 0) detail += " (waiting for GPS)";
			if (issues.length() != 0) detail += " (" + issues + ")";
			if (writeError != null) detail += " (write error: " + writeError + ")";
		}
		return new Snapshot(recording, detail, String.valueOf(systemNanoTime),
				String.valueOf(utcMilliTime), String.valueOf(latitude), String.valueOf(longitude),
				String.valueOf(altitude), String.valueOf(speed), String.valueOf(bearing),
				String.valueOf(azimuth), String.valueOf(pitch), String.valueOf(roll),
				String.valueOf(gyrx), String.valueOf(gyry), String.valueOf(gyrz),
				String.valueOf(accx), String.valueOf(accy), String.valueOf(accz), nmea);
	}

	private void saveToFile() {
		appendLine("log.txt", systemNanoTime + ";" + utcMilliTime + ";" + latitude + ";"
				+ longitude + ";" + altitude + ";" + speed + ";" + bearing + ";" + azimuth
				+ ";" + pitch + ";" + roll + ";" + gyrx + ";" + gyry + ";" + gyrz + ";"
				+ accx + ";" + accy + ";" + accz + ";");
	}

	private boolean appendLine(String name, String line) {
		File file = new File(AllFilesAccessCompat.getDownloadsDirectory(), name);
		PrintWriter out = null;
		try {
			File parent = file.getParentFile();
			if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory())
				throw new IOException("Unable to create " + parent);
			out = new PrintWriter(new BufferedWriter(new FileWriter(file, true)));
			out.println(line);
			if (out.checkError()) throw new IOException("Unable to write " + file);
			return true;
		} catch (IOException | SecurityException e) {
			if (writeError == null) Log.e(TAG, "Unable to write " + file, e);
			writeError = file + ": " + e.getMessage();
			return false;
		} finally {
			if (out != null) out.close();
		}
	}
}
