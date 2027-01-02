package com.example.aslogger;

import android.Manifest;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.provider.Settings;
import android.util.Log;
import android.view.Menu;
import android.view.View;
import android.widget.TextView;

public class MainActivity extends Activity {
	private static final int REQUEST_PERMISSIONS = 1;
	private static final String PENDING_START = "pendingStart";
	private final Handler handler = new Handler();
	private boolean pendingStart;
	private boolean requestingPermissions;
	private boolean storageDialogVisible;
	private boolean resumed;
	private boolean bound;
	private RecordingService.LocalBinder service;
	private String commandError;
	private TextView statusTextView;
	private final TextView[] values = new TextView[17];
	private static final int[] VALUE_IDS = {
			R.id.systemNanoTimeTextView, R.id.utcMilliTimeTextView, R.id.latitudeTextView,
			R.id.longitudeTextView, R.id.altitudeTextView, R.id.speedTextView, R.id.bearingTextView,
			R.id.azimuthTextView, R.id.pitchTextView, R.id.rollTextView, R.id.gyrxTextView,
			R.id.gyryTextView, R.id.gyrzTextView, R.id.accxTextView, R.id.accyTextView,
			R.id.acczTextView, R.id.nmeaTextView
	};

	private final Runnable refresh = new Runnable() {
		@Override public void run() {
			if (!resumed) return;
			displaySnapshot();
			handler.postDelayed(this, 3000);
		}
	};

	private final ServiceConnection connection = new ServiceConnection() {
		@Override public void onServiceConnected(ComponentName name, IBinder binder) {
			service = (RecordingService.LocalBinder) binder;
			displaySnapshot();
			ensurePermissionsAndStart();
		}
		@Override public void onServiceDisconnected(ComponentName name) {
			service = null;
			statusTextView.setText("Status: Service disconnected");
		}
	};

	@Override protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);
		pendingStart = savedInstanceState == null || savedInstanceState.getBoolean(PENDING_START);
		if (savedInstanceState != null) commandError = savedInstanceState.getString("commandError");
		statusTextView = (TextView) findViewById(R.id.statusTextView);
		for (int i = 0; i < values.length; i++) values[i] = (TextView) findViewById(VALUE_IDS[i]);
		findViewById(R.id.startButton).setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View view) {
				commandError = null;
				pendingStart = true;
				ensurePermissionsAndStart();
			}
		});
		findViewById(R.id.stopButton).setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View view) {
				commandError = null;
				pendingStart = false;
				startService(new Intent(MainActivity.this, RecordingService.class)
						.setAction(RecordingService.STOP));
			}
		});
	}

	@Override protected void onStart() {
		super.onStart();
		bound = bindService(new Intent(this, RecordingService.class), connection, Context.BIND_AUTO_CREATE);
		if (!bound) statusTextView.setText("Status: Unable to connect to recording service");
	}

	@Override protected void onResume() {
		super.onResume();
		resumed = true;
		handler.post(refresh);
		ensurePermissionsAndStart();
	}

	@Override protected void onPause() {
		resumed = false;
		handler.removeCallbacks(refresh);
		super.onPause();
	}

	@Override protected void onStop() {
		if (bound) unbindService(connection);
		bound = false;
		service = null;
		super.onStop();
	}

	@Override protected void onSaveInstanceState(Bundle state) {
		state.putBoolean(PENDING_START, pendingStart);
		state.putString("commandError", commandError);
		super.onSaveInstanceState(state);
	}

	private void displaySnapshot() {
		if (service == null) return;
		RecordingService.Snapshot snapshot = service.snapshot();
		setTextIfChanged(statusTextView, "Status: " + (commandError != null && !snapshot.recording
				? commandError : snapshot.status));
		for (int i = 0; i < values.length; i++) setTextIfChanged(values[i], snapshot.values.get(i));
	}

	private void setTextIfChanged(TextView view, String text) {
		if (!text.contentEquals(view.getText())) view.setText(text);
	}

	private void ensurePermissionsAndStart() {
		if (!pendingStart || !resumed || service == null || requestingPermissions || storageDialogVisible) return;
		if (service.snapshot().recording) {
			pendingStart = false;
			return;
		}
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
		pendingStart = false;
		Intent intent = new Intent(this, RecordingService.class).setAction(RecordingService.START);
		try {
			if (Build.VERSION.SDK_INT >= 26) Api26.startForegroundService(this, intent);
			else startService(intent);
		} catch (IllegalStateException | SecurityException e) {
			Log.e("ASLogger", "Cannot start recording service", e);
			commandError = "Cannot start recording: " + e.getMessage();
			statusTextView.setText("Status: " + commandError);
		}
	}

	@Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
		super.onRequestPermissionsResult(requestCode, permissions, grantResults);
		if (requestCode != REQUEST_PERMISSIONS) return;
		requestingPermissions = false;
		boolean denied = grantResults.length == 0;
		for (int result : grantResults) if (result != PackageManager.PERMISSION_GRANTED) denied = true;
		if (denied) {
			pendingStart = false;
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

	@Override public boolean onCreateOptionsMenu(Menu menu) {
		getMenuInflater().inflate(R.menu.activity_main, menu);
		return true;
	}

	@TargetApi(26)
	private static final class Api26 {
		static void startForegroundService(Context context, Intent intent) {
			context.startForegroundService(intent);
		}
	}
}
