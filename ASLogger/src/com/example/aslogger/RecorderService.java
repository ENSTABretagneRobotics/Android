package com.example.aslogger;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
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
import android.location.OnNmeaMessageListener;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import android.widget.Toast;

public class RecorderService extends Service {
	private static final String TAG = "ASLogger";
	private static final String CHANNEL = "recording";
	private final IBinder binder = new LocalBinder();
	private MainActivity activity;
	private LocationManager locationManager;
	private SensorManager sensorManager;
	private PowerManager.WakeLock wakeLock;
	private NotificationManager notifications;
	private boolean started;
	private boolean writeErrorReported;

	long systemNanoTime;
	long utcMilliTime;
	double latitude, longitude, altitude, speed, bearing;
	double azimuth, pitch, roll;
	double gyrx, gyry, gyrz;
	double accx, accy, accz;
	String nmea = "";

	public class LocalBinder extends Binder {
		RecorderService getService() { return RecorderService.this; }
	}

	void setActivity(MainActivity activity) {
		this.activity = activity;
		if (activity != null) activity.updateMeasurements(this);
	}

	private void updateDisplay() {
		if (activity != null) activity.updateMeasurements(this);
	}

	private final OnNmeaMessageListener nmeaListener = new OnNmeaMessageListener() {
		@Override
		public void onNmeaMessage(String message, long timestamp) {
			appendLine("nmea.txt", message);
			nmea = message;
			updateDisplay();
		}
	};

	private final LocationListener locationListener = new LocationListener() {
		@Override
		public void onLocationChanged(Location location) {
			systemNanoTime = System.nanoTime();
			utcMilliTime = location.getTime();
			latitude = location.getLatitude();
			longitude = location.getLongitude();
			altitude = location.getAltitude();
			speed = location.getSpeed();
			bearing = location.getBearing();
			saveToFile();
			updateDisplay();
		}
		@Override public void onStatusChanged(String provider, int status, Bundle extras) { }
		@Override public void onProviderEnabled(String provider) { }
		@Override public void onProviderDisabled(String provider) { }
	};

	private final SensorEventListener orientationListener = new SensorEventListener() {
		@Override public void onSensorChanged(SensorEvent event) {
			systemNanoTime = System.nanoTime();
			azimuth = event.values[0];
			pitch = event.values[1];
			roll = event.values[2];
			saveToFile();
			updateDisplay();
		}
		@Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
	};

	private final SensorEventListener gyroscopeListener = new SensorEventListener() {
		@Override public void onSensorChanged(SensorEvent event) {
			systemNanoTime = System.nanoTime();
			gyrx = event.values[0];
			gyry = event.values[1];
			gyrz = event.values[2];
			saveToFile();
			updateDisplay();
		}
		@Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
	};

	private final SensorEventListener accelerometerListener = new SensorEventListener() {
		@Override public void onSensorChanged(SensorEvent event) {
			systemNanoTime = System.nanoTime();
			accx = event.values[0];
			accy = event.values[1];
			accz = event.values[2];
			saveToFile();
			updateDisplay();
		}
		@Override public void onAccuracyChanged(Sensor sensor, int accuracy) { }
	};

	@Override
	public int onStartCommand(Intent intent, int flags, int startId) {
		if (started) return START_NOT_STICKY;
		started = true;

		notifications = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
		if (Build.VERSION.SDK_INT >= 26) {
			notifications.createNotificationChannel(new NotificationChannel(CHANNEL,
					"ASLogger recording", NotificationManager.IMPORTANCE_LOW));
		}
		startForeground(1, recordingNotification("Recording to Downloads"));

		PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
		wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ASLogger:recording");
		wakeLock.acquire();

		appendLine("log.txt", "systemNanoTime (in ns);utcMilliTime (in ms);latitude (in deg);longitude (in deg);altitude (in m);speed (in m/s);bearing (in deg);azimuth (in deg);pitch (in deg);roll (in deg);gyrx (in rad/s);gyry (in rad/s);gyrz (in rad/s);accx (in m/s2);accy (in m/s2);accz (in m/s2);");
		locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
		try {
			if (!locationManager.addNmeaListener(nmeaListener)) {
				Log.w(TAG, "NMEA listener could not be registered");
			}
			locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0, 0, locationListener);
		} catch (SecurityException e) {
			Log.e(TAG, "Location permission is required", e);
			Toast.makeText(this, "Location permission is required; recording stopped", Toast.LENGTH_LONG).show();
			started = false;
			stopForeground(true);
			if (wakeLock.isHeld()) wakeLock.release();
			stopSelf();
			return START_NOT_STICKY;
		}
		registerSensor(Sensor.TYPE_ORIENTATION, orientationListener);
		registerSensor(Sensor.TYPE_GYROSCOPE, gyroscopeListener);
		registerSensor(Sensor.TYPE_ACCELEROMETER, accelerometerListener);
		return START_NOT_STICKY;
	}

	private Notification recordingNotification(String text) {
		Intent open = new Intent(this, MainActivity.class);
		PendingIntent pending = PendingIntent.getActivity(this, 0, open,
				PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
		Notification.Builder builder = Build.VERSION.SDK_INT >= 26
				? new Notification.Builder(this, CHANNEL) : new Notification.Builder(this);
		return builder.setSmallIcon(R.drawable.ic_launcher)
				.setContentTitle("ASLogger recording")
				.setContentText(text)
				.setContentIntent(pending).setOngoing(true).build();
	}

	private void registerSensor(int type, SensorEventListener listener) {
		Sensor sensor = sensorManager.getDefaultSensor(type);
		if (sensor == null || !sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
			Log.w(TAG, "Sensor unavailable: " + type);
		}
	}

	@Override public IBinder onBind(Intent intent) { return binder; }

	@Override
	public void onDestroy() {
		if (sensorManager != null) {
			sensorManager.unregisterListener(orientationListener);
			sensorManager.unregisterListener(gyroscopeListener);
			sensorManager.unregisterListener(accelerometerListener);
		}
		if (locationManager != null) {
			locationManager.removeUpdates(locationListener);
			locationManager.removeNmeaListener(nmeaListener);
		}
		if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
		super.onDestroy();
	}

	private void saveToFile() {
		appendLine("log.txt", systemNanoTime + ";" + utcMilliTime + ";" + latitude
				+ ";" + longitude + ";" + altitude + ";" + speed + ";"
				+ bearing + ";" + azimuth + ";" + pitch + ";" + roll + ";"
				+ gyrx + ";" + gyry + ";" + gyrz + ";" + accx + ";" + accy
				+ ";" + accz + ";");
	}

	private void appendLine(String filename, String line) {
		File file = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), filename);
		try (PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(file, true)))) {
			out.println(line);
			if (out.checkError()) throw new IOException("Unable to write " + file);
		} catch (IOException | SecurityException e) {
			if (!writeErrorReported) {
				writeErrorReported = true;
				Log.e(TAG, "Unable to write " + file, e);
				notifications.notify(1, recordingNotification("Write error in Downloads; check storage"));
				Toast.makeText(this, "Cannot write to Downloads: " + e.getMessage(), Toast.LENGTH_LONG).show();
			}
		}
	}
}
