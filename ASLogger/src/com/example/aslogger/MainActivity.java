package com.example.aslogger;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Menu;
import android.widget.TextView;

public class MainActivity extends Activity {
	private static final int REQUEST_PERMISSIONS = 1;
	private RecorderService recorder;
	private boolean bound;
	private boolean requestingPermissions;
	private boolean storageDialogVisible;
	private boolean checkedGps;
	private PowerManager.WakeLock screenWakeLock;

	private final ServiceConnection connection = new ServiceConnection() {
		@Override public void onServiceConnected(ComponentName name, IBinder binder) {
			recorder = ((RecorderService.LocalBinder) binder).getService();
			recorder.setActivity(MainActivity.this);
		}
		@Override public void onServiceDisconnected(ComponentName name) {
			recorder = null;
		}
	};

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);
		PowerManager powerManager = (PowerManager) getSystemService(Context.POWER_SERVICE);
		screenWakeLock = powerManager.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK, "ASLogger:screen");
		screenWakeLock.acquire();
	}

	@Override
	protected void onResume() {
		super.onResume();
		ensurePermissionsAndStart();
	}

	private void ensurePermissionsAndStart() {
		if (requestingPermissions || storageDialogVisible) return;
		boolean locationGranted = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
		boolean storageGranted = Build.VERSION.SDK_INT >= 30
				|| checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
		if (!locationGranted || !storageGranted) {
			requestingPermissions = true;
			requestPermissions(Build.VERSION.SDK_INT >= 30
					? new String[] { Manifest.permission.ACCESS_FINE_LOCATION }
					: new String[] { Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.WRITE_EXTERNAL_STORAGE },
					REQUEST_PERMISSIONS);
			return;
		}
		if (Build.VERSION.SDK_INT >= 30 && !Environment.isExternalStorageManager()) {
			storageDialogVisible = true;
			new AlertDialog.Builder(this)
					.setMessage("Allow access to all files so ASLogger can append log.txt and nmea.txt in Downloads.")
					.setPositiveButton("Continue", (dialog, which) -> {
						storageDialogVisible = false;
						startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
								Uri.parse("package:" + getPackageName())));
					})
					.setNegativeButton("Close", (dialog, which) -> {
						storageDialogVisible = false;
						finish();
					})
					.setCancelable(false).show();
			return;
		}

		Intent service = new Intent(this, RecorderService.class);
		if (Build.VERSION.SDK_INT >= 26) startForegroundService(service);
		else startService(service);
		if (!bound) bound = bindService(service, connection, Context.BIND_AUTO_CREATE);

		LocationManager locations = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
		if (!checkedGps && !locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
			checkedGps = true;
			startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
		}
	}

	@Override
	public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != REQUEST_PERMISSIONS) return;
		requestingPermissions = false;
		for (int result : grantResults) {
			if (result != PackageManager.PERMISSION_GRANTED) {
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
		}
		ensurePermissionsAndStart();
	}

	void updateMeasurements(RecorderService r) {
		setText(R.id.systemNanoTimeTextView, r.systemNanoTime);
		setText(R.id.utcMilliTimeTextView, r.utcMilliTime);
		setText(R.id.latitudeTextView, r.latitude);
		setText(R.id.longitudeTextView, r.longitude);
		setText(R.id.altitudeTextView, r.altitude);
		setText(R.id.speedTextView, r.speed);
		setText(R.id.bearingTextView, r.bearing);
		setText(R.id.azimuthTextView, r.azimuth);
		setText(R.id.pitchTextView, r.pitch);
		setText(R.id.rollTextView, r.roll);
		setText(R.id.gyrxTextView, r.gyrx);
		setText(R.id.gyryTextView, r.gyry);
		setText(R.id.gyrzTextView, r.gyrz);
		setText(R.id.accxTextView, r.accx);
		setText(R.id.accyTextView, r.accy);
		setText(R.id.acczTextView, r.accz);
		((TextView) findViewById(R.id.nmeaTextView)).setText(r.nmea);
	}

	private void setText(int id, Object value) {
		((TextView) findViewById(id)).setText(String.valueOf(value));
	}

	@Override
	protected void onStop() {
		if (bound) {
			if (recorder != null) recorder.setActivity(null);
			unbindService(connection);
			bound = false;
			recorder = null;
		}
		super.onStop();
	}

	@Override
	protected void onDestroy() {
		if (screenWakeLock != null && screenWakeLock.isHeld()) screenWakeLock.release();
		super.onDestroy();
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu) {
		getMenuInflater().inflate(R.menu.activity_main, menu);
		return true;
	}
}
