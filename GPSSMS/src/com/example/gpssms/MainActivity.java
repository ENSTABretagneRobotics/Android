package com.example.gpssms;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Timer;
import java.util.TimerTask;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.telephony.SmsManager;
import android.view.Menu;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

public class MainActivity extends Activity {

	private static final int REQUEST_PERMISSIONS = 1;
	private boolean locationUpdatesRegistered;

	private PowerManager powerManager;
	private PowerManager.WakeLock sdwl;
	private PowerManager.WakeLock pwl;

	private LocationManager locationManager;
	private NmeaListenerCompat onNmeaMessageListener;
	private LocationListener locationListener;

	double latitude;
	double longitude;
	double altitude;
	double speed;
	double bearing;

	String phone;
	String sms;
	int period;

	Timer updateTimer;

	TextView phoneTextView;
	TextView smsTextView;
	TextView periodTextView;

	TextView statusTextView;

	TextView latitudeTextView;
	TextView longitudeTextView;
	TextView altitudeTextView;
	TextView speedTextView;
	TextView bearingTextView;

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

		phoneTextView = (TextView) findViewById(R.id.phoneTextView);
		smsTextView = (TextView) findViewById(R.id.smsTextView);
		periodTextView = (TextView) findViewById(R.id.periodTextView);

		statusTextView = (TextView) findViewById(R.id.statusTextView);

		latitudeTextView = (TextView) findViewById(R.id.latitudeTextView);
		longitudeTextView = (TextView) findViewById(R.id.longitudeTextView);
		altitudeTextView = (TextView) findViewById(R.id.altitudeTextView);
		speedTextView = (TextView) findViewById(R.id.speedTextView);
		bearingTextView = (TextView) findViewById(R.id.bearingTextView);

		nmeaTextView = (TextView) findViewById(R.id.nmeaTextView);

		// Get the Location Manager.
		locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		
		// Define a listener that responds to NMEA updates. NMEA is the
		// low-level GPS protocol.
		// Define a listener that responds to location updates.
		locationListener = new LocationListener() {
			public void onLocationChanged(Location location) {
				// Called when a new location is found by the location provider.
				latitude = location.getLatitude();
				longitude = location.getLongitude();
				altitude = location.getAltitude();
				speed = location.getSpeed();
				bearing = location.getBearing();
				latitudeTextView.setText("LAT:" + String.valueOf(latitude));
				longitudeTextView.setText("LON:" + String.valueOf(longitude));
				altitudeTextView.setText("ALT:" + String.valueOf(altitude));
				speedTextView.setText("SOG:" + String.valueOf(speed));
				bearingTextView.setText("COG:" + String.valueOf(bearing));
			}

			public void onStatusChanged(String provider, int status,
					Bundle extras) {
			}

			public void onProviderEnabled(String provider) {
			}

			public void onProviderDisabled(String provider) {
			}
		};

		phone = null;
		sms = null;
		period = 0;

		statusTextView.setText("Status : Waiting for configuration");

		updateTimer = new Timer();
		ensurePermissionsAndStart();
	}

	private boolean hasLocationPermission() {
		return PermissionCompat.hasPermission(this, Manifest.permission.ACCESS_FINE_LOCATION);
	}

	private boolean hasSmsPermission() {
		return PermissionCompat.hasPermission(this, Manifest.permission.SEND_SMS);
	}

	private void ensurePermissionsAndStart() {
		if (!hasLocationPermission() || !hasSmsPermission()) {
			PermissionCompat.requestPermissions(this, new String[] {
					Manifest.permission.ACCESS_FINE_LOCATION,
					Manifest.permission.SEND_SMS
			}, REQUEST_PERMISSIONS);
			return;
		}
		startLocationUpdates();
	}

	private void startLocationUpdates() {
		if (locationUpdatesRegistered || !hasLocationPermission()) {
			return;
		}
		try {
			locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 0,
					0, locationListener);
			locationUpdatesRegistered = true;
			onNmeaMessageListener = NmeaListenerCompat.register(locationManager,
					new NmeaListenerCompat.Callback() {
				public void onNmeaMessage(String nmea, long timestamp) {
					nmeaTextView.setText(nmea);
				}
			});
		} catch (SecurityException e) {
			if (onNmeaMessageListener != null) {
				try {
					onNmeaMessageListener.unregister();
				} catch (SecurityException cleanupError) {
					android.util.Log.w("GPSSMS", "Unable to remove NMEA listener", cleanupError);
				}
				onNmeaMessageListener = null;
			}
			if (locationUpdatesRegistered) {
				try {
					locationManager.removeUpdates(locationListener);
				} catch (SecurityException cleanupError) {
					android.util.Log.w("GPSSMS", "Unable to remove location listener", cleanupError);
				}
				locationUpdatesRegistered = false;
			}
			statusTextView.setText("Status : Location permission required");
			return;
		}
		statusTextView.setText(hasSmsPermission()
				? "Status : Waiting for configuration"
				: "Status : SMS permission required");
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions,
			int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != REQUEST_PERMISSIONS) {
			return;
		}
		if (hasLocationPermission()) {
			startLocationUpdates();
			checkGpsEnabled();
		} else {
			statusTextView.setText("Status : Location permission required");
		}
		if (!hasSmsPermission()) {
			statusTextView.setText("Status : SMS permission required");
		}
	}

	public void updateSMS(View view) {
		// Do something in response to button click.
		EditText phoneEditText = (EditText) findViewById(R.id.phoneEditText);
		EditText smsEditText = (EditText) findViewById(R.id.smsEditText);
		EditText periodEditText = (EditText) findViewById(R.id.periodEditText);
		try {
			phone = phoneEditText.getText().toString();
			sms = smsEditText.getText().toString();
			period = Integer.parseInt(periodEditText.getText().toString());
			if ((phone != null) && (phone.compareTo("") != 0) && (period >= 1)) {
				if (!hasSmsPermission()) {
					statusTextView.setText("Status : SMS permission required");
					updateTimer.cancel();
					updateTimer.purge();
					return;
				}
				phoneTextView.setText("Phone number (" + phone + ")");
				smsTextView.setText("SMS text (" + sms + ")");
				periodTextView.setText("Period in s (" + String.valueOf(period) + ")");
				updateTimer.cancel();
				updateTimer.purge();
				updateTimer = new Timer();
				updateTimer.schedule(new updateTask(new Handler(), this), 0,
						period * 1000);
				statusTextView.setText("Status : Configured");
			} else {
				statusTextView.setText("Status : Bad configuration");
				updateTimer.cancel();
				updateTimer.purge();
			}
		} catch (Exception e) {
			statusTextView.setText("Status : Bad configuration");
			updateTimer.cancel();
			updateTimer.purge();
		}
	}

	public void update() {
		statusTextView.setText("Status : Sending");
		try {
			if (!hasSmsPermission()) {
				statusTextView.setText("Status : SMS permission required");
				return;
			}
			String text = sms + "\nLAT:" + latitude + "\nLON:" + longitude
					+ "\nALT:" + altitude + "\nSOG:" + speed + "\nCOG:"
					+ bearing + "\nDATE:" + getDate() + "\nBAT:"
					+ getBatteryLevel() + "%";
			SmsManager.getDefault().sendTextMessage(phone, null, text, null,
					null);
			statusTextView.setText("Status : Sent on " + getDate());
		} catch (Exception e) {
			statusTextView.setText("Status : Error");
		}
	}

	@Override
	public void onDestroy() {
		super.onDestroy(); // Always call the superclass method first.

		updateTimer.cancel();
		updateTimer.purge();

		if (locationUpdatesRegistered) {
			locationManager.removeUpdates(locationListener);
			onNmeaMessageListener.unregister();
		}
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

		checkGpsEnabled();
	}

	private void checkGpsEnabled() {
		if (hasLocationPermission()
				&& !locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
			enableLocationSettings();
		}
	}

	@Override
	protected void onStop() {
		super.onStop(); // Always call the superclass method first.
	}

	private class updateTask extends TimerTask {
		Handler handler;
		MainActivity ref;

		public updateTask(Handler handler, MainActivity ref) {
			super();
			this.handler = handler;
			this.ref = ref;
		}

		@Override
		public void run() {
			handler.post(new Runnable() {
				@Override
				public void run() {
					ref.update();
				}
			});
		}
	}

	private void enableLocationSettings() {
		Intent settingsIntent = new Intent(
				Settings.ACTION_LOCATION_SOURCE_SETTINGS);
		startActivity(settingsIntent);
	}

	public String getDate() {
		try {
			return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
					.format(Calendar.getInstance().getTime());
		} catch (Exception e) {
			return "Unknown date";
		}
	}

	public int getBatteryLevel() {
		int level = -1;
		int scale = -1;
		try {
			Intent batteryIntent = registerReceiver(null, new IntentFilter(
					Intent.ACTION_BATTERY_CHANGED));
			level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
			scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
		} catch (Exception e) {
			try {
				BatteryManager batteryManager = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
				if (Build.VERSION.SDK_INT < 21) return -1;
				level = BatteryCompat.getCapacity(batteryManager);
				scale = 1;
			} catch (Exception e2) {
				return -1;
			}
		}
		if ((level < 0) || (scale <= 0)) {
			return -1;
		}
		return (int) (level * 100.0 / (double) scale);
	}
}
