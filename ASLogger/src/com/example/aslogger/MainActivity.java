package com.example.aslogger;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.Menu;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

	private static final int REQUEST_PERMISSIONS = 1;
	private boolean recordingStarted;
	private boolean requestingPermissions;
	private boolean storageDialogVisible;
	private boolean permissionDenied;
	private boolean writeErrorReported;

	private PowerManager powerManager;
	private PowerManager.WakeLock sdwl;
	private PowerManager.WakeLock pwl;

	private LocationManager locationManager;
	private NmeaListenerCompat onNmeaMessageListener;
	private LocationListener locationListener;
	private SensorManager sensorManager;
	private Sensor orientation;
	private SensorEventListener orientationListener;
	private Sensor gyroscope;
	private SensorEventListener gyroscopeListener;
	private Sensor accelerometer;
	private SensorEventListener accelerometerListener;

	long systemNanoTime;

	long utcMilliTime;
	double latitude;
	double longitude;
	double altitude;
	double speed;
	double bearing;

	double azimuth;
	double pitch;
	double roll;

	double gyrx;
	double gyry;
	double gyrz;

	double accx;
	double accy;
	double accz;

	TextView systemNanoTimeTextView;

	TextView utcMilliTimeTextView;
	TextView latitudeTextView;
	TextView longitudeTextView;
	TextView altitudeTextView;
	TextView speedTextView;
	TextView bearingTextView;

	TextView azimuthTextView;
	TextView pitchTextView;
	TextView rollTextView;

	TextView gyrxTextView;
	TextView gyryTextView;
	TextView gyrzTextView;

	TextView accxTextView;
	TextView accyTextView;
	TextView acczTextView;

	TextView nmeaTextView;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);

		// Dim screen and prevent CPU sleep...
		powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
		sdwl = powerManager.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, this
				.getApplication().toString());
		pwl = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, this
				.getApplication().toString());
		sdwl.acquire();
		pwl.acquire();

		systemNanoTimeTextView = (TextView) findViewById(R.id.systemNanoTimeTextView);

		utcMilliTimeTextView = (TextView) findViewById(R.id.utcMilliTimeTextView);
		latitudeTextView = (TextView) findViewById(R.id.latitudeTextView);
		longitudeTextView = (TextView) findViewById(R.id.longitudeTextView);
		altitudeTextView = (TextView) findViewById(R.id.altitudeTextView);
		speedTextView = (TextView) findViewById(R.id.speedTextView);
		bearingTextView = (TextView) findViewById(R.id.bearingTextView);

		azimuthTextView = (TextView) findViewById(R.id.azimuthTextView);
		pitchTextView = (TextView) findViewById(R.id.pitchTextView);
		rollTextView = (TextView) findViewById(R.id.rollTextView);

		gyrxTextView = (TextView) findViewById(R.id.gyrxTextView);
		gyryTextView = (TextView) findViewById(R.id.gyryTextView);
		gyrzTextView = (TextView) findViewById(R.id.gyrzTextView);

		accxTextView = (TextView) findViewById(R.id.accxTextView);
		accyTextView = (TextView) findViewById(R.id.accyTextView);
		acczTextView = (TextView) findViewById(R.id.acczTextView);

		nmeaTextView = (TextView) findViewById(R.id.nmeaTextView);

		locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
	}

	@Override
	protected void onResume() {
		super.onResume();
		ensurePermissionsAndStart();
	}

	private void ensurePermissionsAndStart() {
		if (recordingStarted || requestingPermissions || storageDialogVisible || permissionDenied) return;
		boolean locationGranted = PermissionCompat.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION);
		boolean storageGranted = Build.VERSION.SDK_INT >= 30
				|| PermissionCompat.hasPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE);
		if (!locationGranted || !storageGranted) {
			requestingPermissions = true;
			PermissionCompat.requestPermissions(this, Build.VERSION.SDK_INT >= 30
					? new String[] { Manifest.permission.ACCESS_FINE_LOCATION }
					: new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.WRITE_EXTERNAL_STORAGE },
					REQUEST_PERMISSIONS);
			return;
		}
		if (Build.VERSION.SDK_INT >= 30 && !AllFilesAccessCompat.isGranted(this)) {
			storageDialogVisible = true;
			new AlertDialog.Builder(this)
					.setMessage("Allow access to all files so ASLogger can append log.txt and nmea.txt in Downloads.")
					.setPositiveButton("Continue", (dialog, which) -> {
						storageDialogVisible = false;
						startActivity(AllFilesAccessCompat.createSettingsIntent(this));
					})
					.setNegativeButton("Close", (dialog, which) -> finish())
					.setCancelable(false).show();
			return;
		}
		startRecording();
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != REQUEST_PERMISSIONS) return;
		requestingPermissions = false;
		if (grantResults.length == 0) {
			permissionDenied = true;
		}
		for (int result : grantResults) {
			if (result != PackageManager.PERMISSION_GRANTED) permissionDenied = true;
		}
		if (permissionDenied) {
			new AlertDialog.Builder(this)
					.setMessage("Location and storage permissions are required to record to Downloads.")
					.setPositiveButton("App settings", (dialog, which) -> {
						startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
								Uri.parse("package:" + getPackageName())));
						finish();
					})
					.setNegativeButton("Close", (dialog, which) -> finish())
					.setCancelable(false).show();
			return;
		}
		ensurePermissionsAndStart();
	}

	private void startRecording() {
		recordingStarted = true;
		// Set up file header.

		// Get the directory for the user's public download directory.
		File file = new File(AllFilesAccessCompat.getDownloadsDirectory(), "log.txt");
		appendLine(file, "systemNanoTime (in ns);utcMilliTime (in ms);latitude (in deg);longitude (in deg);altitude (in m);speed (in m/s);bearing (in deg);azimuth (in deg);pitch (in deg);roll (in deg);gyrx (in rad/s);gyry (in rad/s);gyrz (in rad/s);accx (in m/s2);accy (in m/s2);accz (in m/s2);");
		// Define a listener that responds to NMEA updates. NMEA is the
		// low-level GPS protocol.
		onNmeaMessageListener = NmeaListenerCompat.register(locationManager,
				new NmeaListenerCompat.Callback() {
			public void onNmeaMessage(String nmea, long timestamp) {

				// Specific NMEA raw data file.

				// Get the directory for the user's public download directory.
				File file = new File(AllFilesAccessCompat.getDownloadsDirectory(), "nmea.txt");
				appendLine(file, nmea);
				nmeaTextView.setText(nmea);
			}
		});
		if (!onNmeaMessageListener.isRegistered()) {
			Log.w("ASLogger", "Unable to register NMEA listener");
		}

		// Define a listener that responds to location updates.
		locationListener = new LocationListener() {
			public void onLocationChanged(Location location) {
				// Called when a new location is found by the location provider.
				systemNanoTime = System.nanoTime();
				utcMilliTime = location.getTime();
				latitude = location.getLatitude();
				longitude = location.getLongitude();
				altitude = location.getAltitude();
				speed = location.getSpeed();
				bearing = location.getBearing();
				saveToFile();
				systemNanoTimeTextView.setText(String.valueOf(systemNanoTime));
				utcMilliTimeTextView.setText(String.valueOf(utcMilliTime));
				latitudeTextView.setText(String.valueOf(latitude));
				longitudeTextView.setText(String.valueOf(longitude));
				altitudeTextView.setText(String.valueOf(altitude));
				speedTextView.setText(String.valueOf(speed));
				bearingTextView.setText(String.valueOf(bearing));
			}

			public void onStatusChanged(String provider, int status,
					Bundle extras) {
			}

			public void onProviderEnabled(String provider) {
			}

			public void onProviderDisabled(String provider) {
			}
		};

		// Register the listener with the Location Manager to receive location
		// updates from GPS.
		try {
			locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0,
					0, locationListener);
		} catch (SecurityException e) {
			Log.e("ASLogger", "Location permission was revoked while starting GPS updates", e);
			Toast.makeText(this, "Cannot access GPS: " + e.getMessage(), Toast.LENGTH_LONG).show();
		}

		// For 2.2 : TYPE_ORIENTATION (but deprecated and probably replaced by
		// TYPE_ROTATION_VECTOR), TYPE_GYROSCOPE declared but not fully
		// available until 2.3.

		sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
		orientation = sensorManager.getDefaultSensor(Sensor.TYPE_ORIENTATION);
		gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
		accelerometer = sensorManager
				.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);

		// Define a listener that responds to orientation updates.
		orientationListener = new SensorEventListener() {
			public void onSensorChanged(SensorEvent event) {
				systemNanoTime = System.nanoTime();
				azimuth = event.values[0];
				pitch = event.values[1];
				roll = event.values[2];
				saveToFile();
				systemNanoTimeTextView.setText(String.valueOf(systemNanoTime));
				azimuthTextView.setText(String.valueOf(azimuth));
				pitchTextView.setText(String.valueOf(pitch));
				rollTextView.setText(String.valueOf(roll));
			}

			public void onAccuracyChanged(Sensor sensor, int accuracy) {
			}
		};

		sensorManager.registerListener(orientationListener, orientation,
				SensorManager.SENSOR_DELAY_NORMAL);

		// Define a listener that responds to gyroscope updates.
		gyroscopeListener = new SensorEventListener() {
			public void onSensorChanged(SensorEvent event) {
				systemNanoTime = System.nanoTime();
				gyrx = event.values[0];
				gyry = event.values[1];
				gyrz = event.values[2];
				saveToFile();
				systemNanoTimeTextView.setText(String.valueOf(systemNanoTime));
				gyrxTextView.setText(String.valueOf(gyrx));
				gyryTextView.setText(String.valueOf(gyry));
				gyrzTextView.setText(String.valueOf(gyrz));
			}

			public void onAccuracyChanged(Sensor sensor, int accuracy) {
			}
		};

		sensorManager.registerListener(gyroscopeListener, gyroscope,
				SensorManager.SENSOR_DELAY_NORMAL);

		// Define a listener that responds to accelerometer updates.
		accelerometerListener = new SensorEventListener() {
			public void onSensorChanged(SensorEvent event) {
				systemNanoTime = System.nanoTime();
				accx = event.values[0];
				accy = event.values[1];
				accz = event.values[2];
				saveToFile();
				systemNanoTimeTextView.setText(String.valueOf(systemNanoTime));
				accxTextView.setText(String.valueOf(accx));
				accyTextView.setText(String.valueOf(accy));
				acczTextView.setText(String.valueOf(accz));
			}

			public void onAccuracyChanged(Sensor sensor, int accuracy) {
			}
		};

		sensorManager.registerListener(accelerometerListener, accelerometer,
				SensorManager.SENSOR_DELAY_NORMAL);

		if (!locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
			enableLocationSettings();
		}
	}

	@Override
	public void onDestroy() {
		super.onDestroy(); // Always call the superclass method first.

		if (sensorManager != null) {
			sensorManager.unregisterListener(accelerometerListener);
			sensorManager.unregisterListener(gyroscopeListener);
			sensorManager.unregisterListener(orientationListener);
		}
		if (locationListener != null) locationManager.removeUpdates(locationListener);
		if (onNmeaMessageListener != null) onNmeaMessageListener.unregister();
		pwl.release();
		sdwl.release();
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		// Inflate the menu; this adds items to the action bar if it is present.
		getMenuInflater().inflate(R.menu.activity_main, menu);
		return true;
	}

	@Override
	protected void onStart() {
		super.onStart(); // Always call the superclass method first.

		// The activity is either being restarted or started for the first time
		// so this is where we should make sure that GPS is enabled.

		// Check if GPS is enabled.
		if (recordingStarted && !locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
			// Allow the user to enable manually GPS.
			enableLocationSettings();
		}
	}

	@Override
	protected void onStop() {
		super.onStop(); // Always call the superclass method first.
	}

	private void saveToFile() {
		// Get the directory for the user's public download directory.
		File file = new File(AllFilesAccessCompat.getDownloadsDirectory(), "log.txt");
		appendLine(file, systemNanoTime + ";" + utcMilliTime + ";" + latitude
				+ ";" + longitude + ";" + altitude + ";" + speed + ";"
				+ bearing + ";" + azimuth + ";" + pitch + ";" + roll + ";"
				+ gyrx + ";" + gyry + ";" + gyrz + ";" + accx + ";" + accy
				+ ";" + accz + ";");
	}

	private void appendLine(File file, String line) {
		PrintWriter out = null;
		try {
			File parent = file.getParentFile();
			if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory()) {
				throw new IOException("Unable to create " + parent);
			}
			out = new PrintWriter(new BufferedWriter(new FileWriter(file, true)));
			out.println(line);
			if (out.checkError()) throw new IOException("Unable to write " + file);
		} catch (IOException | SecurityException e) {
			if (!writeErrorReported) {
				writeErrorReported = true;
				Log.e("ASLogger", "Unable to write " + file, e);
				Toast.makeText(this, "Cannot write to Downloads: " + e.getMessage(), Toast.LENGTH_LONG).show();
			}
		} finally {
			if (out != null) out.close();
		}
	}

	private void enableLocationSettings() {
		Intent settingsIntent = new Intent(
				Settings.ACTION_LOCATION_SOURCE_SETTINGS);
		startActivity(settingsIntent);
	}
}
